package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Helioscope's ray, run each tick it is held on. It tightens as it stays on, burning whatever is first along the
 * line of sight. Blocks heat up under it and go when they have taken enough; sand runs to glass and what burns catches
 * fire. Clients draw the same line for themselves from the wielder's view, so the ray needs no packets.
 */
public final class SolarRay {
    private static final Map<UUID, Burn> BURNS = new HashMap<>();
    /** Ticks of heat per point of block hardness, and the least any block takes. */
    private static final int HEAT_PER_HARDNESS = 6, MIN_HEAT = 6;

    private SolarRay() {}

    private static final class Burn {
        private final GemTerrain.Session terrain;
        private final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        private BlockPos block;
        private int heat, focus;

        private Burn(GemTerrain.Session terrain) { this.terrain = terrain; }
    }

    /** True while the sun itself is feeding the lens. */
    public static boolean sunlit(Level level, Player player) {
        return level.isDay() && !level.isRaining() && level.canSeeSky(BlockPos.containing(player.getEyePosition()));
    }

    public static float focus(int ticks) { return Math.min(1f, (float) ticks / WeaponTuning.RAY_FOCUS_TICKS); }

    public static void tick(ServerLevel level, ServerPlayer player) {
        Burn burn = BURNS.computeIfAbsent(player.getUUID(), id -> new Burn(GemTerrain.begin(level, player)));
        burn.focus++;
        Vec3 eye = player.getEyePosition();
        HitResult hit = WeaponTrace.look(player, eye, player.getLookAngle(), WeaponTuning.RAY_RANGE, WeaponTuning.RAY_INFLATE);
        boolean sunlit = sunlit(level, player);
        if (burn.focus % WeaponTuning.RAY_DAMAGE_INTERVAL == 0 && hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity target)
            burnEntity(level, player, target, burn, sunlit);
        if (hit instanceof BlockHitResult blockHit && hit.getType() != HitResult.Type.MISS) burnBlock(level, player, blockHit, burn, sunlit);
        else cool(level, player, burn);
        if (burn.focus % 12 == 0) level.playSound(null, player.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.2f, 1.6f);
    }

    public static void stop(ServerLevel level, ServerPlayer player) {
        Burn burn = BURNS.remove(player.getUUID());
        if (burn != null) cool(level, player, burn);
    }

    private static void burnEntity(ServerLevel level, ServerPlayer player, LivingEntity target, Burn burn, boolean sunlit) {
        if (!GemTargeting.canAffect(player, target, false)) return;
        double min = WeaponTuning.pick(WeaponTuning.RAY_MIN_DAMAGE, WeaponTuning.RAY_MIN_DAMAGE_LIGHT);
        double max = WeaponTuning.pick(WeaponTuning.RAY_MAX_DAMAGE, WeaponTuning.RAY_MAX_DAMAGE_LIGHT);
        double raw = min + (max - min) * focus(burn.focus);
        if (sunlit) raw *= WeaponTuning.RAY_SUNLIT_SCALE;
        target.invulnerableTime = 0;
        DamageSource source = WeaponDamage.source(level, player, WeaponDamage.HELIOSCOPE);
        GemTargeting.hurt(target, source, raw * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get(), player, burn.budget);
        target.igniteForSeconds(6);
        WeaponAchievements.feat(player, com.hooman.hypercrown.forge.CrownWeaponKind.HELIOSCOPE);
    }

    private static void burnBlock(ServerLevel level, ServerPlayer player, BlockHitResult hit, Burn burn, boolean sunlit) {
        BlockPos pos = hit.getBlockPos();
        if (!pos.equals(burn.block)) {
            cool(level, player, burn);
            burn.block = pos;
        }
        BlockState state = level.getBlockState(pos);
        BlockPos side = pos.relative(hit.getDirection());
        boolean fireAllowed = !HypercrownConfig.RESPECT_FIRE_TICK.get() || level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK);
        if (state.isFlammable(level, pos, hit.getDirection()) && fireAllowed && BaseFireBlock.canBePlacedAt(level, side, hit.getDirection().getOpposite())) {
            burn.terrain.replaceSoft(side, BaseFireBlock.getState(level, side));
            return;
        }
        if (!burn.terrain.breakable(pos, WeaponTuning.RAY_MAX_HARDNESS)) return;
        burn.heat += sunlit ? 2 : 1;
        int needed = (int) Math.max(MIN_HEAT, state.getDestroySpeed(level, pos) * HEAT_PER_HARDNESS);
        level.destroyBlockProgress(player.getId(), pos, Math.min(9, burn.heat * 10 / needed));
        if (burn.heat < needed) return;
        cool(level, player, burn);
        if (state.is(Blocks.SAND) || state.is(Blocks.RED_SAND)) burn.terrain.replaceSoft(pos, Blocks.GLASS.defaultBlockState());
        else burn.terrain.remove(pos, WeaponTuning.RAY_MAX_HARDNESS, false);
        level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 1.2f);
    }

    private static void cool(ServerLevel level, ServerPlayer player, Burn burn) {
        if (burn.block != null) level.destroyBlockProgress(player.getId(), burn.block, -1);
        burn.block = null;
        burn.heat = 0;
    }

    public static void forget(UUID player) { BURNS.remove(player); }
}
