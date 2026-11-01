package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.network.GemVisualPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Where an Event Horizon missile lands. Everything loose is dragged in, what crosses the horizon is torn at, and blocks
 * are ripped out and swallowed. When it runs out it collapses in a blast, and spits out what it took.
 */
public final class BlackHole implements WeaponTasks.Task {
    private static final int DAMAGE_INTERVAL = 8, DEBRIS_PER_TICK = GemVisualPayload.MAX_EXTRA / 4;

    private final ServerLevel level;
    private final UUID owner;
    private final Vec3 center;
    private final GemTerrain.Session terrain;
    private final GemTerrain.Swallowed swallowed = new GemTerrain.Swallowed();
    private final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
    /** Every position in reach, nearest first but raggedly, so the hole eats outward without a clean sphere for an edge. */
    private final List<BlockPos> reach = new ArrayList<>();
    private int age, taken, cursor;

    private BlackHole(ServerLevel level, @Nullable Entity shooter, UUID owner, Vec3 center) {
        this.level = level;
        this.owner = owner;
        this.center = center;
        this.terrain = GemTerrain.begin(level, shooter instanceof ServerPlayer player ? player : null);
        planReach();
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.SHADOW_AMETHYST, center, null, (float) WeaponTuning.HOLE_RADIUS,
                WeaponTuning.MODE_HOLE, WeaponTuning.HOLE_TICKS, level.getRandom().nextLong(), 0, null);
        level.playSound(null, BlockPos.containing(center), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 3f, 0.6f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 3f, 0.5f);
    }

    public static void open(ServerLevel level, @Nullable Entity shooter, Vec3 center) {
        WeaponTasks.add(new BlackHole(level, shooter, shooter == null ? new UUID(0, 0) : shooter.getUUID(), center));
    }

    @Override public ServerLevel level() { return level; }

    @Override
    public boolean tick() {
        age++;
        pull();
        swallowBlocks();
        if (age % 30 == 0) level.playSound(null, BlockPos.containing(center), SoundEvents.PORTAL_AMBIENT, SoundSource.PLAYERS, 3f, 0.5f);
        if (age < WeaponTuning.HOLE_TICKS) return false;
        collapse();
        return true;
    }

    private void pull() {
        double radius = WeaponTuning.HOLE_RADIUS;
        ServerPlayer user = user();
        DamageSource source = GemTargeting.source(level, user);
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        AABB box = new AABB(center, center).inflate(radius);
        for (Entity entity : level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator())) {
            boolean living = entity instanceof LivingEntity;
            if (living ? !GemTargeting.canAffect(level, owner, entity, false)
                    : !(entity instanceof ItemEntity || entity instanceof ExperienceOrb || entity instanceof Projectile)) continue;
            Vec3 to = center.subtract(entity.position().add(0, entity.getBbHeight() / 2, 0));
            double distance = to.length();
            if (distance > radius) continue;
            if (distance > 0.3) {
                double pull = WeaponTuning.HOLE_PULL_EDGE + (WeaponTuning.HOLE_PULL_CENTER - WeaponTuning.HOLE_PULL_EDGE) * (1 - distance / radius);
                Vec3 motion = to.normalize().scale(pull);
                entity.push(motion.x, motion.y, motion.z);
                entity.hurtMarked = true;
                entity.resetFallDistance();
            }
            if (entity instanceof LivingEntity target && distance <= WeaponTuning.HOLE_HORIZON && age % DAMAGE_INTERVAL == 0)
                GemTargeting.hurt(target, source, WeaponTuning.HOLE_HORIZON_DAMAGE * strength, user, budget);
        }
    }

    private void planReach() {
        int r = (int) Math.ceil(WeaponTuning.HOLE_SWALLOW_RADIUS);
        BlockPos middle = BlockPos.containing(center);
        Map<BlockPos, Double> order = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-r, -r, -r), middle.offset(r, r, r))) {
            double distance = Math.sqrt(pos.distToCenterSqr(center));
            if (distance <= WeaponTuning.HOLE_SWALLOW_RADIUS) order.put(pos.immutable(), distance + level.getRandom().nextDouble() * 3);
        }
        reach.addAll(order.keySet());
        reach.sort(Comparator.comparingDouble(order::get));
    }

    private void swallowBlocks() {
        if (taken >= WeaponTuning.HOLE_MAX_BLOCKS || !terrain.enabled()) return;
        // The reach widens through the hole's life, and has come to its edge by the time the hole begins to close.
        int due = (int) (reach.size() * Math.min(1.0, age / (WeaponTuning.HOLE_TICKS * 0.85)));
        List<Float> debris = new ArrayList<>();
        int bitten = 0;
        while (cursor < due && bitten < WeaponTuning.HOLE_BLOCKS_PER_TICK && taken < WeaponTuning.HOLE_MAX_BLOCKS) {
            BlockPos pos = reach.get(cursor++);
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !terrain.swallow(pos, WeaponTuning.HOLE_MAX_HARDNESS, swallowed)) continue;
            taken++;
            bitten++;
            if (debris.size() >= DEBRIS_PER_TICK * 4) continue;
            Vec3 offset = Vec3.atCenterOf(pos).subtract(center);
            debris.add((float) offset.x); debris.add((float) offset.y); debris.add((float) offset.z); debris.add((float) Block.getId(state));
        }
        if (debris.isEmpty()) return;
        float[] extra = new float[debris.size()];
        for (int i = 0; i < extra.length; i++) extra[i] = debris.get(i);
        GemVisuals.send(level, GemVisuals.Kind.SWALLOW, CatastropheGem.SHADOW_AMETHYST, center, Vec3.ZERO, 1, 0, 18, level.getRandom().nextLong(), 0, extra);
    }

    private void collapse() {
        ServerPlayer user = user();
        DamageSource source = GemTargeting.source(level, user);
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        for (LivingEntity entity : GemEffects.living(level, center, WeaponTuning.HOLE_BLAST_RADIUS, 64)) {
            if (!GemTargeting.canAffect(level, owner, entity, false)) continue;
            GemTargeting.hurt(entity, source, WeaponTuning.HOLE_BLAST_DAMAGE * strength, user, budget);
            Vec3 away = entity.position().subtract(center);
            away = away.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : away.normalize();
            entity.push(away.x * 1.6, away.y * 0.8 + 0.5, away.z * 1.6);
            entity.hurtMarked = true;
        }
        for (ServerPlayer player : level.players())
            if (player.position().distanceToSqr(center) <= 1024) GemActivationHandler.requestShake(player, 18, 0.7f);
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.SHADOW_AMETHYST, center, null, (float) WeaponTuning.HOLE_BLAST_RADIUS,
                WeaponTuning.MODE_HOLE_BLAST, 30, level.getRandom().nextLong(), GemVisuals.FLAG_IMPACT, null);
        level.playSound(null, BlockPos.containing(center), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 5f, 0.6f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 5f, 0.8f);
        release();
    }

    @Override
    public void release() {
        for (ItemStack stack : swallowed.take()) {
            while (!stack.isEmpty()) {
                ItemEntity item = new ItemEntity(level, center.x, center.y, center.z, stack.split(stack.getMaxStackSize()),
                        (level.getRandom().nextDouble() - 0.5) * 0.8, 0.4, (level.getRandom().nextDouble() - 0.5) * 0.8);
                item.setDefaultPickUpDelay();
                level.addFreshEntity(item);
            }
        }
    }

    private @Nullable ServerPlayer user() {
        return level.getServer().getPlayerList().getPlayer(owner);
    }
}
