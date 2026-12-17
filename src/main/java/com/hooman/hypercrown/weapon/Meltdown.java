package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.gem.GemVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The Apocalypse Blade's fire: a burning arc on every full swing, a blast on every hit, and a charged nuclear slam. */
public final class Meltdown {
    private Meltdown() {}

    /** A crescent of flame thrown ahead of a full swing, whether or not the blade itself connects. */
    public static void blazingArc(ServerLevel level, ServerPlayer user) {
        Vec3 eye = user.getEyePosition(), look = user.getLookAngle();
        DamageSource source = WeaponDamage.source(level, user, WeaponDamage.APOCALYPSE_BLADE);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        AABB box = new AABB(eye, eye).inflate(WeaponTuning.BLAZE_RANGE);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            Vec3 center = entity.position().add(0, entity.getBbHeight() / 2, 0);
            if (center.distanceTo(eye) > WeaponTuning.BLAZE_RANGE || !WeaponTrace.inCone(eye, look, center, WeaponTuning.BLAZE_HALF_ANGLE)
                    || !GemTargeting.canAffect(user, entity, false) || !WeaponTrace.clearLine(level, eye, center, user)) continue;
            GemTargeting.hurt(entity, source, WeaponTuning.pick(WeaponTuning.BLAZE_DAMAGE, WeaponTuning.BLAZE_DAMAGE_LIGHT) * strength, user, budget);
            entity.igniteForSeconds(6);
        }
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.APOCALYPTIC_RUBY, eye.add(0, -0.3, 0), look.scale(WeaponTuning.BLAZE_RANGE),
                (float) WeaponTuning.BLAZE_RANGE, WeaponTuning.MODE_BLAZE_ARC, 12, level.getRandom().nextLong(), 0, null);
        level.playSound(null, user.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.2f, 0.6f);
    }

    /** The target of a full-charge hit goes up in a small fireball, which burns whatever stands near it. */
    public static void hitBlast(ServerLevel level, ServerPlayer user, LivingEntity target) {
        Vec3 at = target.position().add(0, target.getBbHeight() / 2, 0);
        DamageSource source = WeaponDamage.source(level, user, WeaponDamage.APOCALYPSE_BLADE);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        for (LivingEntity entity : GemEffects.living(level, at, WeaponTuning.HIT_BLAST_RADIUS, 32)) {
            if (!GemTargeting.canAffect(user, entity, false)) continue;
            if (entity != target) GemTargeting.hurt(entity, source, WeaponTuning.HIT_BLAST_DAMAGE * strength, user, budget);
            entity.igniteForSeconds(4);
            Vec3 push = entity.position().subtract(at).normalize().scale(0.45);
            entity.push(push.x, 0.25, push.z);
            entity.hurtMarked = true;
        }
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.APOCALYPTIC_RUBY, at, null, (float) WeaponTuning.HIT_BLAST_RADIUS,
                WeaponTuning.MODE_FIREBALL, 16, level.getRandom().nextLong(), 0, null);
        level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2f, 1.15f);
    }

    /** The charged slam: a small nuclear blast where the blade comes down, which the wielder is thrown back from. */
    public static void slam(ServerLevel level, ServerPlayer user) {
        WeaponAchievements.feat(user, com.hooman.hypercrown.forge.CrownWeaponKind.APOCALYPSE_BLADE);
        Vec3 eye = user.getEyePosition(), look = user.getLookAngle();
        HitResult hit = WeaponTrace.look(user, eye, look, WeaponTuning.MELTDOWN_REACH, 0.5);
        Vec3 center = WeaponTrace.ground(level, hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(WeaponTuning.MELTDOWN_REACH)) : hit.getLocation(), 12);
        DamageSource source = WeaponDamage.source(level, user, WeaponDamage.APOCALYPSE_BLADE);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        for (LivingEntity entity : GemEffects.living(level, center, WeaponTuning.MELTDOWN_RADIUS, 96)) {
            if (!GemTargeting.canAffect(user, entity, true)) continue;
            double distance = entity.position().distanceTo(center);
            double raw = distance <= WeaponTuning.MELTDOWN_CORE_RADIUS ? WeaponTuning.MELTDOWN_CORE_DAMAGE : WeaponTuning.MELTDOWN_EDGE_DAMAGE;
            GemTargeting.hurt(entity, source, raw * strength, user, budget);
            if (entity == user) continue;
            entity.igniteForSeconds(8);
            entity.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 0, false, true));
            Vec3 push = entity.position().subtract(center).normalize().scale(1.1 * (1 - distance / (WeaponTuning.MELTDOWN_RADIUS + 1)));
            entity.push(push.x, 0.5, push.z);
            entity.hurtMarked = true;
        }
        Vec3 back = user.position().subtract(center);
        back = back.lengthSqr() < 0.01 ? look.scale(-1) : back.normalize();
        user.push(back.x * 1.2, 0.8, back.z * 1.2);
        user.hurtMarked = true;
        for (ServerPlayer player : level.players())
            if (player.position().distanceToSqr(center) <= 1600) GemActivationHandler.requestShake(player, 24, 0.9f);
        GemTerrain.Session terrain = GemTerrain.begin(level, user);
        long seed = level.getRandom().nextLong();
        int reached = GemEffects.crater(level, terrain, BlockPos.containing(center), WeaponTuning.MELTDOWN_CRATER, true, WeaponTuning.MELTDOWN_CRATER_DEPTH, seed);
        GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.APOCALYPTIC_RUBY, center, null, WeaponTuning.MELTDOWN_VISUAL_RADIUS, reached,
                WeaponTuning.MELTDOWN_VISUAL_TICKS, seed, GemVisuals.FLAG_GLASS | GemVisuals.FLAG_IMPACT,
                new float[]{WeaponTuning.MELTDOWN_CRATER, WeaponTuning.MELTDOWN_CRATER_DEPTH});
        level.playSound(null, BlockPos.containing(center), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 4f, 0.8f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 6f, 0.5f);
    }
}
