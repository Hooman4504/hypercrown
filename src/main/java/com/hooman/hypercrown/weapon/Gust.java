package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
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
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Gale Dancer's sweep: a cone of wind that flings whatever is in it, turns projectiles around (they become the
 * wielder's), and hurts anything it drives into a wall.
 */
public final class Gust {
    private Gust() {}

    public static void sweep(ServerLevel level, ServerPlayer user) {
        WeaponAchievements.feat(user, com.hooman.hypercrown.forge.CrownWeaponKind.GALE_DANCER);
        Vec3 eye = user.getEyePosition(), look = user.getLookAngle();
        DamageSource source = WeaponDamage.source(level, user, WeaponDamage.GALE_DANCER);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        AABB box = new AABB(eye, eye).inflate(WeaponTuning.GUST_RANGE);
        List<LivingEntity> flung = new ArrayList<>();
        for (Entity entity : level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && e != user && !e.isSpectator())) {
            Vec3 center = entity.position().add(0, entity.getBbHeight() / 2, 0);
            if (center.distanceTo(eye) > WeaponTuning.GUST_RANGE || !WeaponTrace.inCone(eye, look, center, WeaponTuning.GUST_HALF_ANGLE)
                    || !WeaponTrace.clearLine(level, eye, center, user)) continue;
            if (entity instanceof Projectile projectile) {
                double speed = Math.max(1, projectile.getDeltaMovement().length());
                projectile.setOwner(user);
                projectile.setDeltaMovement(look.scale(speed * 1.2));
                projectile.hasImpulse = true;
                projectile.hurtMarked = true;
            } else if (entity instanceof LivingEntity living && GemTargeting.canAffect(user, living, false)) {
                GemTargeting.hurt(living, source, WeaponTuning.GUST_DAMAGE * strength, user, budget);
                double fall = 1 - center.distanceTo(eye) / (WeaponTuning.GUST_RANGE * 1.5);
                living.push(look.x * WeaponTuning.GUST_PUSH * fall, Math.max(look.y * WeaponTuning.GUST_PUSH * fall, WeaponTuning.GUST_LIFT), look.z * WeaponTuning.GUST_PUSH * fall);
                living.hurtMarked = true;
                flung.add(living);
            }
        }
        if (!flung.isEmpty()) WeaponTasks.add(new WallWatch(level, user.getUUID(), flung, budget));
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.WIND_SAPPHIRE, eye.add(0, -0.2, 0), look.scale(WeaponTuning.GUST_RANGE),
                (float) WeaponTuning.GUST_RANGE, WeaponTuning.MODE_GUST, 14, level.getRandom().nextLong(), 0, null);
        level.playSound(null, user.blockPosition(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 1.5f, 0.9f);
        level.playSound(null, user.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 1f, 0.7f);
    }

    /** Watches what a gust threw for a moment, for anything that hits a wall hard. */
    private static final class WallWatch implements WeaponTasks.Task {
        private final ServerLevel level;
        private final UUID owner;
        private final List<LivingEntity> flung;
        private final GemTargeting.BossBudget budget;
        private final Map<UUID, Double> lastSpeed = new HashMap<>();
        private int age;

        private WallWatch(ServerLevel level, UUID owner, List<LivingEntity> flung, GemTargeting.BossBudget budget) {
            this.level = level;
            this.owner = owner;
            this.flung = flung;
            this.budget = budget;
        }

        @Override public ServerLevel level() { return level; }

        @Override
        public boolean tick() {
            @Nullable ServerPlayer user = level.getServer().getPlayerList().getPlayer(owner);
            flung.removeIf(entity -> {
                if (!entity.isAlive()) return true;
                double was = lastSpeed.getOrDefault(entity.getUUID(), 0.0);
                lastSpeed.put(entity.getUUID(), entity.getDeltaMovement().horizontalDistance());
                if (!entity.horizontalCollision || was < 0.35) return false;
                GemTargeting.hurt(entity, WeaponDamage.source(level, user, WeaponDamage.GALE_DANCER), WeaponTuning.pick(WeaponTuning.GUST_WALL_DAMAGE, WeaponTuning.GUST_WALL_DAMAGE_LIGHT) * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get(), user, budget);
                GemVisuals.proc(level, CatastropheGem.WIND_SAPPHIRE, entity.position().add(0, entity.getBbHeight() / 2, 0), 1.6f);
                level.playSound(null, BlockPos.containing(entity.position()), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.2f, 0.6f);
                return true;
            });
            return ++age >= WeaponTuning.GUST_WALL_WINDOW || flung.isEmpty();
        }
    }
}
