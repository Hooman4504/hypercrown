package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.config.HypercrownConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A rift that travels along the aim line, pulling nearby targets in and wounding what it touches. The Void Emerald's
 * cut also swallows the blocks in its path; the Void Reaper's slashes ({@link RiftProfile#SLASH}) leave terrain alone.
 * The path is planned once at launch by testing every block in the rift's bounds against {@link RiftShape}, so it
 * leaves no gaps at any angle and clients know where it will stop. Swallowed blocks are delivered once the rift closes
 * (see {@link HypercrownConfig.VoidRiftDelivery}).
 */
public final class VoidRift {
    /** Blocks whose center is nearer than this to the caster's eye stay put, so the rift never opens under them. */
    private static final double MIN_CUT_DISTANCE = 1.0;
    /** The most blocks shown being pulled in per tick; the rest are swallowed unseen. */
    private static final int DEBRIS_PER_TICK = 10;
    /** A rift gives up waiting for its queued blocks after this long, so its items are never held forever. */
    private static final int MAX_SETTLE_TICKS = 200;
    private static final List<VoidRift> ACTIVE = new ArrayList<>();
    /** A Void Reaper slash starts this far below the eyes. */
    public static final double SLASH_EYE_DROP = 0.1;

    private final ServerLevel level;
    private final UUID owner;
    private final RiftShape shape;
    private final RiftProfile profile;
    private final double length, strength;
    private final GemTerrain.Session terrain;
    private final List<Cell> cells;
    private final GemTerrain.Swallowed swallowed = new GemTerrain.Swallowed();
    private final Set<UUID> struck = new HashSet<>();
    private final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
    private int nextCell, visual;
    private double lead;
    private int age, settling, lingering;
    private boolean closed, stopped;
    private long seed;

    private VoidRift(ServerLevel level, UUID owner, RiftShape shape, Plan plan, double strength, GemTerrain.Session terrain) {
        this.level = level;
        this.owner = owner;
        this.shape = shape;
        this.profile = shape.profile();
        this.length = plan.length;
        this.cells = plan.cells;
        this.strength = strength;
        this.terrain = terrain;
        this.lead = Math.min(profile.start(), plan.length);
    }

    public static void launch(ServerLevel level, ServerPlayer user, Vec3 origin, Vec3 direction, double strength, int flags) {
        launch(level, user, origin, direction, strength, flags, RiftProfile.GEM, 0);
    }

    public static void launch(ServerLevel level, ServerPlayer user, Vec3 origin, Vec3 direction, double strength, int flags,
                              RiftProfile profile, double roll) {
        RiftShape shape = new RiftShape(origin, direction, profile, roll);
        GemTerrain.Session terrain = GemTerrain.begin(level, user);
        Plan plan = plan(level, terrain, shape, profile.length());
        VoidRift rift = new VoidRift(level, user.getUUID(), shape, plan, strength, terrain);
        ACTIVE.add(rift);
        rift.seed = level.getRandom().nextLong();
        rift.visual = rift.show(plan.length, level.getGameTime(), flags);
        if (profile.cutsTerrain())
            level.playSound(null, BlockPos.containing(origin), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 2.5f, 0.5f);
    }

    /** Tells clients about the rift, flying to {@code reach}; one started in the past is that far along. */
    private int show(double reach, long startTick, int flags) {
        Vec3 axis = shape.axis(), right = shape.right();
        int travel = (int) Math.ceil(Math.max(0, reach - profile.start()) / profile.speed());
        return GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.VOID_EMERALD, shape.origin(), axis.scale(reach),
                (float) profile.halfWidth(), (float) reach, travel + profile.scarTicks(),
                seed, flags | (profile == RiftProfile.SLASH ? GemVisuals.FLAG_SLASH : 0), new float[]{
                        (float) axis.x, (float) axis.y, (float) axis.z, (float) right.x, (float) right.y, (float) right.z}, startTick);
    }

    /** The newest Void Reaper slash of {@code player}'s that is still flying or still marks where it stopped, or null. */
    public static @Nullable VoidRift latestSlash(ServerPlayer player) {
        for (int i = ACTIVE.size() - 1; i >= 0; i--) {
            VoidRift rift = ACTIVE.get(i);
            if (rift.profile == RiftProfile.SLASH && !rift.stopped && rift.level == player.serverLevel() && rift.owner.equals(player.getUUID())) return rift;
        }
        return null;
    }

    /** The point on the rift's center line {@code back} blocks short of how far it has come. */
    public Vec3 reached(double back) {
        return shape.at(Math.max(0, lead - back));
    }

    public double progress() {
        return lead;
    }

    /** Stops the rift where it is. It wounds nothing further and closes there, in front of anyone watching. */
    public void stop() {
        stopped = true;
        if (lead >= length) return;
        GemVisuals.end(level, visual);
        // Started as long ago as it took to come this far, it arrives as soon as clients draw it and begins to close.
        show(lead, level.getGameTime() - (long) Math.ceil(Math.max(0, lead - profile.start()) / profile.speed()), 0);
    }

    /**
     * Where a rift from {@code shape} stops and which blocks it takes, nearest first. It stops at the first solid
     * block on its center line that it cannot cut (cover is real counterplay), at protected or unloaded land, or when
     * the block budget would run out. Blocks off the center line that it cannot cut are simply left standing.
     */
    static Plan plan(ServerLevel level, GemTerrain.Session terrain, RiftShape shape, double maxLength) {
        boolean cuts = shape.profile().cutsTerrain() && terrain.enabled();
        double length = terrain.protection().allowedLength(shape.origin(), shape.axis(), maxLength, 3);
        for (double t = MIN_CUT_DISTANCE; t <= length; t += 0.25) {
            BlockPos pos = BlockPos.containing(shape.at(t));
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && state.blocksMotion()
                    && !(cuts && terrain.cuttable(pos, GemTuning.VOID_MAX_HARDNESS))) {
                length = t;
                break;
            }
        }
        List<Cell> cells = new ArrayList<>();
        if (cuts) {
            AABB bounds = new AABB(shape.origin(), shape.at(length)).inflate(shape.profile().halfWidth() + 1);
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                    BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) {
                Vec3 center = Vec3.atCenterOf(pos);
                double s = shape.along(center);
                if (s < MIN_CUT_DISTANCE || s > length || !shape.inLens(center, 0, 0)) continue;
                if (terrain.protection().allows(pos, 0) && terrain.cuttable(pos, GemTuning.VOID_MAX_HARDNESS))
                    cells.add(new Cell(pos.immutable(), Math.min(length, shape.arrival(center))));
            }
            cells.sort(Comparator.comparingDouble(Cell::s));
            int limit = Math.min(GemTuning.VOID_MAX_BLOCKS,
                    HypercrownConfig.MAX_BLOCKS_PER_ACTIVATION.get() - terrain.used());
            if (cells.size() > limit) {
                // Out of budget: the rift closes at the last block it can take rather than leaving a patchy tunnel.
                length = limit > 0 ? cells.get(limit - 1).s : Math.min(length, MIN_CUT_DISTANCE);
                cells = new ArrayList<>(cells.subList(0, Math.max(0, limit)));
            }
        }
        return new Plan(length, cells);
    }

    public static void tick(ServerLevel level) {
        Iterator<VoidRift> rifts = ACTIVE.iterator();
        while (rifts.hasNext()) {
            VoidRift rift = rifts.next();
            if (rift.level == level && rift.advance()) rifts.remove();
        }
    }

    /** Server stopping: nothing more is swallowed, and whatever already was is put back in the world. */
    public static void releaseAll() {
        for (VoidRift rift : ACTIVE) rift.deliver();
        ACTIVE.clear();
    }

    /** Returns true once the rift has closed and delivered everything it swallowed. */
    private boolean advance() {
        if (stopped) {
            deliver();
            return true;
        }
        age++;
        if (!closed) {
            double from = age == 1 ? 0 : lead;
            lead = age == 1 ? lead : Math.min(length, lead + profile.speed());
            swallowUpTo(lead);
            strike(from, lead);
            pull();
            if (age % 8 == 1 && profile.cutsTerrain())
                level.playSound(null, BlockPos.containing(shape.at(lead)), SoundEvents.PORTAL_AMBIENT, SoundSource.PLAYERS, 2.0f, 1.7f);
            if (lead >= length) {
                closed = true;
                if (profile.cutsTerrain())
                    level.playSound(null, BlockPos.containing(shape.at(lead)), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 1.5f, 1.6f);
            }
            return false;
        }
        if (!swallowed.settled() && ++settling < MAX_SETTLE_TICKS) return false;
        // A slash can still be stepped through while its scar is there to see.
        if (profile == RiftProfile.SLASH && ++lingering < profile.scarTicks()) return false;
        deliver();
        return true;
    }

    private void swallowUpTo(double s) {
        List<Eaten> eaten = new ArrayList<>();
        while (nextCell < cells.size() && cells.get(nextCell).s <= s) {
            Cell cell = cells.get(nextCell++);
            BlockState state = level.getBlockState(cell.pos);
            if (terrain.swallow(cell.pos, GemTuning.VOID_MAX_HARDNESS, swallowed)) eaten.add(new Eaten(cell.pos, Block.getId(state)));
        }
        if (eaten.isEmpty()) return;
        // An even sample of what was taken this tick is sent as debris, carrying each block's state so clients can
        // draw it after the real block is gone.
        Vec3 center = shape.at(s);
        int shown = Math.min(DEBRIS_PER_TICK, eaten.size());
        float[] extra = new float[shown * 4];
        for (int i = 0; i < shown; i++) {
            Eaten block = eaten.get(i * eaten.size() / shown);
            Vec3 offset = Vec3.atCenterOf(block.pos).subtract(center);
            extra[i * 4] = (float) offset.x; extra[i * 4 + 1] = (float) offset.y; extra[i * 4 + 2] = (float) offset.z;
            extra[i * 4 + 3] = block.stateId;
        }
        GemVisuals.send(level, GemVisuals.Kind.SWALLOW, CatastropheGem.VOID_EMERALD, center, shape.axis().scale(profile.speed()),
                (float) profile.halfWidth(s), 0, GemTuning.VOID_DEBRIS_TICKS, level.getRandom().nextLong(), 0, extra);
    }

    /** Wounds each target once, when the rift's crescent first reaches any part of it. */
    private void strike(double from, double to) {
        double reach = profile.halfWidth() + 2;
        // The box reaches back far enough to cover the trailing tips.
        AABB box = new AABB(shape.at(from - reach), shape.at(to)).inflate(reach);
        ServerPlayer user = ownerPlayer();
        DamageSource source = profile == RiftProfile.SLASH ? com.hooman.hypercrown.weapon.WeaponDamage.source(level, user, com.hooman.hypercrown.weapon.WeaponDamage.VOID_REAPER) : GemTargeting.source(level, user);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            if (struck.contains(entity.getUUID())) continue;
            double halfWidth = entity.getBbWidth() / 2, halfHeight = entity.getBbHeight() / 2;
            Vec3 center = entity.position().add(0, halfHeight, 0);
            if (behind(center)) continue;
            if (shape.along(center) > length + halfWidth || Math.min(length, shape.arrival(center)) > to + halfWidth
                    || !shape.inLens(center, halfWidth, halfHeight)) continue;
            if (!GemTargeting.canAffect(level, owner, entity, false)) continue;
            struck.add(entity.getUUID());
            GemTargeting.hurt(entity, source, profile.damage() * strength, user, budget);
        }
    }

    /**
     * Whether a point is behind where the rift was cast from (the plane through its origin, square to its way): never hit
     * or pulled, however its tips sweep back or its pull reaches, so it can't catch someone standing behind the caster.
     */
    private boolean behind(Vec3 point) {
        return shape.along(point) < 0;
    }

    /** Warped space drags nearby targets in front of where it was cast toward the rift as it passes. */
    private void pull() {
        Vec3 center = shape.at(lead);
        double radius = profile.pullRadius();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius), LivingEntity::isAlive)) {
            double distance = entity.position().distanceTo(center);
            if (behind(entity.position().add(0, entity.getBbHeight() / 2, 0))) continue;
            if (distance > radius || distance < 0.5 || !GemTargeting.canAffect(level, owner, entity, false)) continue;
            Vec3 toward = center.subtract(entity.position()).normalize().scale(profile.pull() * (1 - distance / radius));
            entity.push(toward.x, toward.y * 0.5, toward.z);
            entity.hurtMarked = true;
        }
    }

    private void deliver() {
        List<ItemStack> stacks = swallowed.take();
        if (stacks.isEmpty()) return;
        ServerPlayer user = ownerPlayer();
        boolean toCaster = HypercrownConfig.VOID_RIFT_DELIVERY.get() == HypercrownConfig.VoidRiftDelivery.TO_CASTER
                && user != null && user.isAlive() && user.serverLevel() == level;
        // The rift's center line ends just short of whatever stopped it, so the end point is open space.
        Vec3 where = toCaster ? user.position().add(0, 0.5, 0) : shape.at(Math.max(0, length - 0.5));
        for (ItemStack stack : stacks) {
            while (!stack.isEmpty()) {
                ItemEntity item = new ItemEntity(level, where.x, where.y, where.z, stack.split(stack.getMaxStackSize()),
                        (level.getRandom().nextDouble() - 0.5) * 0.25, 0.2, (level.getRandom().nextDouble() - 0.5) * 0.25);
                if (toCaster) item.setNoPickUpDelay(); else item.setDefaultPickUpDelay();
                level.addFreshEntity(item);
            }
        }
        GemVisuals.proc(level, CatastropheGem.VOID_EMERALD, where, 1.6f);
        level.playSound(null, BlockPos.containing(where), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.2f, 0.7f);
    }

    private @Nullable ServerPlayer ownerPlayer() {
        return level.getServer().getPlayerList().getPlayer(owner);
    }

    record Plan(double length, List<Cell> cells) {}

    /** A block in the path and its distance along the axis. */
    record Cell(BlockPos pos, double s) {}

    private record Eaten(BlockPos pos, int stateId) {}
}
