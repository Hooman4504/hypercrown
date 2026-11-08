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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The Tectonic Breaker's ground work: a slam that throws its wielder upward, and the quake from a falling smash. */
public final class TectonicSlam {
    private static final int MAX_DEBRIS = GemVisualPayload.MAX_EXTRA / 4;

    private TectonicSlam() {}

    /** The ground takes the hammer: foes close by are knocked away. The wielder's lift is applied by the item. */
    public static void groundSlam(ServerLevel level, ServerPlayer user, Vec3 at) {
        quake(level, user, at, WeaponTuning.SLAM_RADIUS, WeaponTuning.SLAM_DAMAGE, null, 0);
        level.playSound(null, BlockPos.containing(at), SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 1.5f, 0.7f);
    }

    /** A falling smash: the quake's size and damage grow with the fall, and a long enough one breaks the ground. */
    public static void smash(ServerLevel level, ServerPlayer user, LivingEntity target, float fall) {
        double radius = Math.min(WeaponTuning.SMASH_MAX_RADIUS, WeaponTuning.SMASH_MIN_RADIUS + fall * WeaponTuning.SMASH_RADIUS_PER_BLOCK);
        double damage = Math.min(WeaponTuning.SMASH_MAX_DAMAGE, fall * WeaponTuning.SMASH_DAMAGE_PER_BLOCK);
        quake(level, user, target.position(), radius, damage, target, fall);
        level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2f + fall * 0.1f, 0.6f);
    }

    private static void quake(ServerLevel level, ServerPlayer user, Vec3 at, double radius, double damage, LivingEntity spared, float fall) {
        WeaponAchievements.feat(user, com.hooman.hypercrown.forge.CrownWeaponKind.TECTONIC_BREAKER);
        DamageSource source = WeaponDamage.source(level, user, WeaponDamage.TECTONIC_BREAKER);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        for (LivingEntity entity : GemEffects.living(level, at, radius, 64)) {
            if (!GemTargeting.canAffect(user, entity, false)) continue;
            if (entity != spared) GemTargeting.hurt(entity, source, damage * strength, user, budget);
            Vec3 away = entity.position().subtract(at);
            double reach = 1 - Math.min(1, away.length() / (radius + 1));
            away = away.horizontalDistanceSqr() < 0.01 ? Vec3.ZERO : new Vec3(away.x, 0, away.z).normalize();
            entity.push(away.x * (0.5 + reach), 0.35 + 0.5 * reach, away.z * (0.5 + reach));
            entity.hurtMarked = true;
        }
        List<Float> thrown = new ArrayList<>();
        BlockPos center = BlockPos.containing(at);
        for (int i = 0; i < MAX_DEBRIS; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2, distance = Math.sqrt(level.getRandom().nextDouble()) * radius;
            BlockPos column = BlockPos.containing(at.x + Math.cos(angle) * distance, at.y, at.z + Math.sin(angle) * distance);
            for (int y = 1; y >= -3; y--) {
                BlockState state = level.getBlockState(column.offset(0, y, 0));
                if (state.isAir() || !state.blocksMotion()) continue;
                Vec3 offset = Vec3.atCenterOf(column.offset(0, y + 1, 0)).subtract(at);
                thrown.add((float) offset.x); thrown.add((float) offset.y); thrown.add((float) offset.z); thrown.add((float) Block.getId(state));
                break;
            }
        }
        float[] extra = new float[thrown.size()];
        for (int i = 0; i < extra.length; i++) extra[i] = thrown.get(i);
        int crater = fall >= WeaponTuning.SMASH_CRATER_MIN_FALL ? Math.min(WeaponTuning.SMASH_MAX_CRATER, (int) (fall / 5)) : 0;
        if (crater > 0) GemEffects.crater(level, GemTerrain.begin(level, user), center, crater, false, Math.max(2, crater / 2), level.getRandom().nextLong());
        int flags = fall >= WeaponTuning.SMASH_IMPACT_FALL ? GemVisuals.FLAG_IMPACT : 0;
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.TECTONIC_JADE, at, null, (float) radius, 0, 30, level.getRandom().nextLong(), flags, extra);
        double shakeReach = radius + 12;
        float shake = (float) Math.min(1, 0.25 + radius * 0.07);
        for (ServerPlayer player : level.players())
            if (player.position().distanceToSqr(at) <= shakeReach * shakeReach) GemActivationHandler.requestShake(player, 8 + (int) radius, shake);
    }
}
