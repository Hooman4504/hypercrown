package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Where an Event Horizon's Ender Pearl lands: a small burst that hurts and throws back what's near, then a black hole that
 * pulls for a moment and is gone, with no damage of its own and no blocks taken. The shooter is never hurt or pulled; caught
 * in the burst, they're thrown up and away (a rocket jump).
 */
public final class PearlBurst implements WeaponTasks.Task {
    private final ServerLevel level;
    private final UUID owner;
    private final Vec3 center;
    private int age;

    private PearlBurst(ServerLevel level, UUID owner, Vec3 center) {
        this.level = level;
        this.owner = owner;
        this.center = center;
    }

    public static void open(ServerLevel level, @Nullable Entity shooter, Vec3 center) {
        PearlBurst burst = new PearlBurst(level, shooter == null ? new UUID(0, 0) : shooter.getUUID(), center);
        burst.blast(shooter);
        WeaponTasks.add(burst);
    }

    @Override public ServerLevel level() { return level; }

    private void blast(@Nullable Entity shooter) {
        ServerPlayer user = shooter instanceof ServerPlayer player ? player : null;
        DamageSource source = WeaponDamage.source(level, user, WeaponDamage.EVENT_HORIZON);
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get(), radius = WeaponTuning.PEARL_BLAST_RADIUS;
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        for (LivingEntity entity : GemEffects.living(level, center, radius, 32)) {
            if (!GemTargeting.canAffect(level, owner, entity, false)) continue;
            GemTargeting.hurt(entity, source, WeaponTuning.PEARL_BLAST_DAMAGE * strength, user, budget);
            Vec3 away = entity.position().add(0, entity.getBbHeight() / 2, 0).subtract(center);
            away = away.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : away.normalize();
            entity.push(away.x * 0.6, away.y * 0.3 + 0.3, away.z * 0.6);
            entity.hurtMarked = true;
        }
        if (shooter instanceof LivingEntity self) {
            Vec3 jump = launch(center, self.position(), self.getBbHeight());
            if (jump.lengthSqr() > 0) {
                self.push(jump.x, jump.y, jump.z);
                self.hurtMarked = true;
                self.resetFallDistance();
            }
        }
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.SHADOW_AMETHYST, center, null, (float) radius,
                WeaponTuning.MODE_HOLE_BLAST, 16, level.getRandom().nextLong(), 0, null);
        // Drawn smaller than its pull, so it reads as the little hole it is.
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.SHADOW_AMETHYST, center, null, (float) (WeaponTuning.PEARL_HOLE_RADIUS * 0.6),
                WeaponTuning.MODE_HOLE, WeaponTuning.PEARL_HOLE_TICKS, level.getRandom().nextLong(), 0, null);
        level.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.5f, 1.4f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.5f, 0.6f);
    }

    /**
     * How hard the burst throws its own shooter, standing at {@code feet}: away from the burst, mostly upward, strongest at
     * its center and nothing past its edge.
     */
    public static Vec3 launch(Vec3 center, Vec3 feet, double height) {
        Vec3 body = feet.add(0, height * 0.4, 0), away = body.subtract(center);
        double distance = away.length(), radius = WeaponTuning.PEARL_BLAST_RADIUS + 0.5;
        if (distance > radius) return Vec3.ZERO;
        Vec3 dir = distance < 0.05 ? new Vec3(0, 1, 0) : away.scale(1 / distance);
        // Leaning upward: a blast at your feet sends you up, one beside you up and to the side.
        dir = dir.add(0, 0.6, 0).normalize();
        return dir.scale(WeaponTuning.PEARL_JUMP * (1 - 0.5 * distance / radius));
    }

    @Override
    public boolean tick() {
        age++;
        double radius = WeaponTuning.PEARL_HOLE_RADIUS;
        for (Entity entity : level.getEntitiesOfClass(Entity.class, new net.minecraft.world.phys.AABB(center, center).inflate(radius),
                e -> e.isAlive() && !e.isSpectator() && e instanceof LivingEntity)) {
            if (!GemTargeting.canAffect(level, owner, entity, false)) continue;
            Vec3 to = center.subtract(entity.position().add(0, entity.getBbHeight() / 2, 0));
            double distance = to.length();
            if (distance > radius || distance < 0.4) continue;
            double pull = WeaponTuning.HOLE_PULL_EDGE + (WeaponTuning.HOLE_PULL_CENTER - WeaponTuning.HOLE_PULL_EDGE) * (1 - distance / radius);
            Vec3 motion = to.normalize().scale(pull * 0.8);
            entity.push(motion.x, motion.y, motion.z);
            entity.hurtMarked = true;
        }
        if (age < WeaponTuning.PEARL_HOLE_TICKS) return false;
        level.playSound(null, BlockPos.containing(center), SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 1f, 0.7f);
        return true;
    }
}
