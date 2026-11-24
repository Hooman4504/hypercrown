package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.network.GemVisualPayload;
import com.hooman.hypercrown.weapon.WeaponTasks;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Black Hole, the Void Emerald's second move (H while the crown is switched to it). A black hole opens a few blocks in
 * front of the wearer and stays in front of them, following where they go and look, and slowly grows. From the start it
 * drags in creatures, dropped items, experience and shots, and tears at whatever crosses its horizon; once it is grown
 * enough it begins tearing blocks out of the world as well, wherever it is, wider and wider. Full grown, it shudders and
 * collapses in a blast where it is, and spits out what it swallowed.
 *
 * <p>It is held: it stays open while its key is down, and letting go closes it quietly, at once: no blast, and what it
 * took drops where it was. Held to the end, it collapses whether or not the key is still down.
 * The wearer is never pulled; the gem rules decide who else is (teams, pets, villagers, protected places), and blocks
 * follow the mod's terrain rules (mobGriefing, terrainDamageMode, never in a protected place, nothing harder than
 * {@code HOLE_MAX_HARDNESS} or holding a block entity). If its wearer leaves (logs out, dies, changes dimension) it
 * stops where it is and runs on.
 */
public final class CrownBlackHole implements WeaponTasks.Task {
    /** Each wearer's open hole (at most one: its cooldown outlasts it). */
    private static final Map<UUID, CrownBlackHole> OPEN = new HashMap<>();
    private static final int DEBRIS_PER_TICK = GemVisualPayload.MAX_EXTRA / 4, SETTLE_TICKS = 60;
    /** How much of the way to its place in front of the wearer the hole goes each tick: quick, with a little weight. */
    private static final double FOLLOW = 0.3;
    /** Block offsets within reach of the hole's middle, nearest first (shared: the same for every hole). */
    private static final List<BlockPos> OFFSETS = new ArrayList<>();

    static {
        int r = (int) Math.ceil(CrownTuning.HOLE_SWALLOW_FULL) + 1;
        Map<BlockPos, Double> order = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(-r, -r, -r, r, r, r)) {
            double distance = Math.sqrt(pos.distToCenterSqr(0.5, 0.5, 0.5));
            if (distance <= CrownTuning.HOLE_SWALLOW_FULL + 1) order.put(pos.immutable(), distance);
        }
        OFFSETS.addAll(order.keySet());
        OFFSETS.sort(Comparator.comparingDouble(order::get));
    }

    private final ServerLevel level;
    private final UUID owner;
    /** The wearer, followed while they are still here (the player object, so a test's fake wearer is followed too). */
    private final ServerPlayer holder;
    private Vec3 center;
    /** The wearer's crown strength when it opened (it keeps it if they leave). */
    private final double power;
    private final GemTerrain.Session terrain;
    private final GemTerrain.Swallowed swallowed = new GemTerrain.Swallowed();
    private final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
    private final int visual;
    private int age, taken, settling = -1;

    private CrownBlackHole(ServerPlayer wearer, Vec3 center) {
        this.level = wearer.serverLevel();
        this.owner = wearer.getUUID();
        this.holder = wearer;
        this.center = center;
        this.power = CrownHelper.power(wearer);
        this.terrain = GemTerrain.begin(level, wearer);
        this.visual = GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.VOID_EMERALD, center,
                new Vec3(CrownTuning.HOLE_CORE_START, CrownTuning.HOLE_CORE_FULL, CrownTuning.HOLE_GROW_TICKS),
                (float) CrownTuning.HOLE_REACH_FULL, WeaponTuning.MODE_CROWN_HOLE,
                CrownTuning.HOLE_GROW_TICKS + CrownTuning.HOLE_HOLD_TICKS + 10, level.getRandom().nextLong(), 0, null);
        level.playSound(null, BlockPos.containing(center), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 2f, 0.5f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 1f, 0.6f);
    }

    // ------------------------------------------------------------------ the move key

    /** The wearer's hole while it is open (not once it is closing), or null. */
    public static @Nullable CrownBlackHole openFor(UUID wearer) {
        CrownBlackHole hole = OPEN.get(wearer);
        return hole == null || hole.settling >= 0 ? null : hole;
    }

    /** Where a hole belongs for this wearer: a few blocks ahead of their eyes (nearer, short of anything in the way). */
    public static Vec3 inFrontOf(ServerPlayer wearer) {
        Vec3 eye = wearer.getEyePosition(), look = wearer.getLookAngle().normalize();
        Vec3 far = eye.add(look.scale(CrownTuning.HOLE_DISTANCE));
        BlockHitResult hit = wearer.serverLevel().clip(new ClipContext(eye, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, wearer));
        Vec3 center = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().subtract(look.scale(1.5)) : far;
        return center.distanceToSqr(eye) < 4 ? eye.add(look.scale(2)) : center;
    }

    /** Opens a hole a few blocks in front of the wearer. Returns true if it opened. */
    public static boolean cast(ServerPlayer wearer) {
        if (openFor(wearer.getUUID()) != null) return false;
        CrownBlackHole hole = new CrownBlackHole(wearer, inFrontOf(wearer));
        OPEN.put(wearer.getUUID(), hole);
        WeaponTasks.add(hole);
        return true;
    }

    /** Closes the wearer's open hole quietly (no blast). Returns true if there was one. */
    public static boolean cancel(ServerPlayer wearer) {
        CrownBlackHole hole = openFor(wearer.getUUID());
        if (hole == null) return false;
        hole.close(false);
        wearer.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.hypercrown.black_hole.closed"), true);
        return true;
    }

    // ------------------------------------------------------------------ how big it is

    /** How far it has grown, 0 to 1. */
    public double growth() {
        return Mth.clamp(age / (double) CrownTuning.HOLE_GROW_TICKS, 0, 1);
    }

    private double eased() {
        double g = growth();
        return g * g * (3 - 2 * g);
    }

    /** How far it pulls from. */
    public double pullRadius() {
        return Mth.lerp(eased(), CrownTuning.HOLE_REACH_START, CrownTuning.HOLE_REACH_FULL);
    }

    /** Its horizon: what is inside is torn at. */
    public double horizon() {
        return Mth.lerp(eased(), CrownTuning.HOLE_CORE_START, CrownTuning.HOLE_CORE_FULL);
    }

    /** How far it tears out blocks (0 until it is grown enough). */
    public double swallowRadius() {
        double g = growth();
        return g < CrownTuning.HOLE_BLOCKS_FROM ? 0 : CrownTuning.HOLE_SWALLOW_FULL * (g - CrownTuning.HOLE_BLOCKS_FROM) / (1 - CrownTuning.HOLE_BLOCKS_FROM);
    }

    public Vec3 center() { return center; }

    /** Blocks it has torn out so far. */
    public int taken() { return taken; }

    // ------------------------------------------------------------------ each tick

    @Override public ServerLevel level() { return level; }

    @Override
    public boolean tick() {
        if (settling >= 0) {
            // Closed: waits for the last blocks it tore out to land in it, then lets everything go.
            if (swallowed.settled() || ++settling > SETTLE_TICKS) {
                release();
                return true;
            }
            return false;
        }
        age++;
        follow();
        pull();
        swallowBlocks();
        if (age % 30 == 0) level.playSound(null, BlockPos.containing(center), SoundEvents.PORTAL_AMBIENT, SoundSource.PLAYERS,
                1.5f + 2f * (float) growth(), 0.7f - 0.25f * (float) growth());
        if (age == CrownTuning.HOLE_GROW_TICKS) // full grown: it holds a moment, rumbling, before it gives
            level.playSound(null, BlockPos.containing(center), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 4f, 0.5f);
        if (age >= CrownTuning.HOLE_GROW_TICKS + CrownTuning.HOLE_HOLD_TICKS) close(true);
        return false;
    }

    private @Nullable ServerPlayer wearer() {
        return level.getServer().getPlayerList().getPlayer(owner);
    }

    /** Whether the wearer is still here to be followed: alive, in the game, in this world. */
    private boolean following() {
        return holder.isAlive() && !holder.isRemoved() && holder.level() == level && !Shadowstalk.phased(holder);
    }

    /** Moves toward its place in front of the wearer, and tells the clients where it went. */
    private void follow() {
        if (!following()) return;
        Vec3 target = inFrontOf(holder), to = center.add(target.subtract(center).scale(FOLLOW));
        if (to.distanceToSqr(center) < 1e-4) return;
        center = to;
        GemVisuals.move(visual, center);
    }

    private DamageSource source() {
        ServerPlayer wearer = wearer();
        return wearer != null ? wearer.damageSources().indirectMagic(wearer, wearer) : level.damageSources().magic();
    }

    private void pull() {
        double radius = pullRadius(), horizon = horizon();
        // Small, it barely tugs; full grown, it drags as the Event Horizon's does.
        double strength = 0.45 + 0.55 * eased();
        AABB box = new AABB(center, center).inflate(radius);
        DamageSource source = null;
        for (Entity entity : level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator())) {
            if (entity instanceof FireworkRocketEntity rocket && rocket.getOwner() instanceof LivingEntity flier && rocket.distanceToSqr(flier) < 4) {
                level.sendParticles(ParticleTypes.POOF, rocket.getX(), rocket.getY(), rocket.getZ(), 6, 0.2, 0.2, 0.2, 0.02);
                rocket.discard(); // nothing flies out of a black hole
                continue;
            }
            if (entity instanceof Player player && Shadowstalk.phased(player)) continue;
            boolean living = entity instanceof LivingEntity;
            if (living ? !GemTargeting.canAffect(level, owner, entity, false)
                    : !(entity instanceof ItemEntity || entity instanceof ExperienceOrb || entity instanceof Projectile)) continue;
            Vec3 to = center.subtract(entity.position().add(0, entity.getBbHeight() / 2, 0));
            double distance = to.length();
            if (distance > radius) continue;
            if (distance > 0.3) {
                double pull = (CrownTuning.HOLE_PULL_EDGE + (CrownTuning.HOLE_PULL_CENTER - CrownTuning.HOLE_PULL_EDGE) * (1 - distance / radius)) * strength;
                Vec3 motion = to.normalize().scale(pull);
                entity.push(motion.x, motion.y, motion.z);
                if (entity instanceof LivingEntity target) holdBack(target, to, distance, radius);
                entity.hurtMarked = true;
                entity.resetFallDistance();
            }
            if (entity instanceof LivingEntity target && distance <= horizon + target.getBbWidth() / 2
                    && age % CrownTuning.HOLE_DAMAGE_INTERVAL == 0) {
                if (source == null) source = source();
                GemTargeting.hurt(target, source, CrownTuning.HOLE_DAMAGE * power, wearer(), budget);
            }
        }
    }

    /** Whatever carries a creature away from the hole is taken from it (gliding ends): only the pull is left to move it. */
    private static void holdBack(LivingEntity target, Vec3 inward, double distance, double radius) {
        if (target.isFallFlying() && target instanceof Player glider) glider.stopFallFlying();
        Vec3 away = inward.normalize().scale(-1), motion = target.getDeltaMovement();
        double speed = motion.dot(away);
        if (speed <= 0) return;
        target.setDeltaMovement(motion.subtract(away.scale(speed * (1 - 0.5 * distance / radius))));
    }

    private void swallowBlocks() {
        double radius = swallowRadius();
        if (radius <= 0 || taken >= CrownTuning.HOLE_MAX_BLOCKS || !terrain.enabled()) return;
        List<Float> debris = new ArrayList<>();
        int bitten = 0;
        // Around wherever the hole is now, nearest first, out to its present reach (a little ragged): a few dozen a tick.
        BlockPos middle = BlockPos.containing(center);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // The ground its wearer stands on is left alone: it reaches past them, and shouldn't drop them into its own pit.
        Vec3 wearerAt = following() ? holder.position().add(0, 0.9, 0) : null;
        double spare = CrownTuning.HOLE_SPARE_WEARER * CrownTuning.HOLE_SPARE_WEARER;
        for (BlockPos offset : OFFSETS) {
            if (bitten >= CrownTuning.HOLE_BLOCKS_PER_TICK || taken >= CrownTuning.HOLE_MAX_BLOCKS) break;
            pos.setWithOffset(middle, offset);
            double distance = Math.sqrt(pos.distToCenterSqr(center));
            if (distance > radius + 1) break;
            if (distance > radius + Mth.frac(pos.asLong() * 0x9E3779B97F4A7C15L / 1e9)) continue;
            if (wearerAt != null && pos.distToCenterSqr(wearerAt) <= spare) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !terrain.swallow(pos.immutable(), CrownTuning.HOLE_MAX_HARDNESS, swallowed)) continue;
            taken++;
            bitten++;
            if (debris.size() >= DEBRIS_PER_TICK * 4) continue;
            Vec3 fromHole = Vec3.atCenterOf(pos).subtract(center);
            debris.add((float) fromHole.x); debris.add((float) fromHole.y); debris.add((float) fromHole.z); debris.add((float) Block.getId(state));
        }
        if (debris.isEmpty()) return;
        float[] extra = new float[debris.size()];
        for (int i = 0; i < extra.length; i++) extra[i] = debris.get(i);
        GemVisuals.send(level, GemVisuals.Kind.SWALLOW, CatastropheGem.VOID_EMERALD, center, Vec3.ZERO, 1, 0, 18, level.getRandom().nextLong(), 0, extra);
    }

    // ------------------------------------------------------------------ the end

    /** Ends the hole: in a blast if it collapsed, quietly if its wearer closed it. What it took comes out once it settles. */
    private void close(boolean collapse) {
        if (settling >= 0) return;
        settling = 0;
        OPEN.remove(owner, this);
        GemVisuals.end(level, visual);
        if (!collapse) {
            GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.VOID_EMERALD, center, new Vec3(pullRadius(), 0, 0),
                    (float) horizon(), WeaponTuning.MODE_CROWN_HOLE_CLOSE, 14, level.getRandom().nextLong(), 0, null);
            level.playSound(null, BlockPos.containing(center), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.5f, 0.6f);
            return;
        }
        ServerPlayer wearer = wearer();
        DamageSource source = source();
        for (LivingEntity entity : GemEffects.living(level, center, CrownTuning.HOLE_BLAST_RADIUS, 64)) {
            if (!GemTargeting.canAffect(level, owner, entity, false) || entity instanceof Player player && Shadowstalk.phased(player)) continue;
            GemTargeting.hurt(entity, source, CrownTuning.HOLE_BLAST_DAMAGE * power, wearer, budget);
            Vec3 away = entity.position().subtract(center);
            away = away.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : away.normalize();
            entity.push(away.x * 1.6, away.y * 0.8 + 0.5, away.z * 1.6);
            entity.hurtMarked = true;
        }
        for (ServerPlayer player : level.players())
            if (player.position().distanceToSqr(center) <= 1024) GemActivationHandler.requestShake(player, 18, 0.7f);
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.VOID_EMERALD, center, null, (float) CrownTuning.HOLE_BLAST_RADIUS,
                WeaponTuning.MODE_CROWN_HOLE_BLAST, 30, level.getRandom().nextLong(), GemVisuals.FLAG_IMPACT, null);
        level.playSound(null, BlockPos.containing(center), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 5f, 0.6f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 5f, 0.8f);
    }

    /** Spits out everything it swallowed, where it was. */
    @Override
    public void release() {
        OPEN.remove(owner, this);
        for (ItemStack stack : swallowed.take()) {
            while (!stack.isEmpty()) {
                ItemEntity item = new ItemEntity(level, center.x, center.y, center.z, stack.split(stack.getMaxStackSize()),
                        (level.getRandom().nextDouble() - 0.5) * 0.8, 0.4, (level.getRandom().nextDouble() - 0.5) * 0.8);
                item.setDefaultPickUpDelay();
                level.addFreshEntity(item);
            }
        }
    }

    /** Whether this hole has closed (collapsed or been closed) and is only waiting to let go of what it took. */
    public boolean closed() {
        return settling >= 0;
    }
}
