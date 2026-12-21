package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.BlockTags;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Helioscope's ray, run each tick it is held on. It tightens as it stays on, burning whatever is first along the
 * line of sight. A three by three spot of blocks heats up under it and each goes when it has taken enough; stone glows
 * to magma on the way, sand runs to glass and what burns catches fire. Clients draw the same line for themselves from the wielder's view, so the ray needs no packets.
 */
public final class SolarRay {
    private static final Map<UUID, Burn> BURNS = new HashMap<>();
    /** Ticks of heat per point of block hardness, and the least any block takes. */
    private static final int HEAT_PER_HARDNESS = 6, MIN_HEAT = 6;

    private SolarRay() {}

    private static final class Burn {
        private final GemTerrain.Session terrain;
        private final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        /** Each block being heated: how hot it is, how hot it must get, and whether it has run to magma yet. */
        private final Map<BlockPos, int[]> heat = new HashMap<>();
        /** Where each of the spot's cracks was last shown, by its place in the spot. */
        private final BlockPos[] cracks = new BlockPos[(2 * WeaponTuning.RAY_SPOT + 1) * (2 * WeaponTuning.RAY_SPOT + 1)];
        private int focus;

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
        else burn.heat.entrySet().removeIf(entry -> (entry.getValue()[0] -= 2) <= 0);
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

    /**
     * The blocks a ray landing on {@code center} through {@code face} heats: the square around it, square to the face,
     * the middle first.
     */
    public static List<BlockPos> spot(BlockPos center, Direction face) {
        Direction.Axis axis = face.getAxis();
        Direction u = axis == Direction.Axis.X ? Direction.UP : Direction.EAST;
        Direction v = axis == Direction.Axis.Z ? Direction.UP : Direction.SOUTH;
        List<BlockPos> out = new ArrayList<>();
        out.add(center);
        int r = WeaponTuning.RAY_SPOT;
        for (int a = -r; a <= r; a++)
            for (int c = -r; c <= r; c++)
                if (a != 0 || c != 0) out.add(center.relative(u, a).relative(v, c));
        return out;
    }

    /** Stone the ray runs to magma on its way to burning through. */
    private static boolean meltsToMagma(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER) || state.is(Blocks.COBBLESTONE)
                || state.is(Blocks.COBBLED_DEEPSLATE) || state.is(Blocks.STONE_BRICKS);
    }

    /**
     * The ray heats a three by three spot where it lands, the middle twice as fast as the rest (and twice again with the
     * sun on the lens). Each block goes once it has taken its fill, which grows with its hardness; stone glows to magma
     * half way, sand runs to glass, and what burns catches fire. Blocks the ray has left cool off again.
     */
    private static void burnBlock(ServerLevel level, ServerPlayer player, BlockHitResult hit, Burn burn, boolean sunlit) {
        BlockPos center = hit.getBlockPos();
        BlockState centerState = level.getBlockState(center);
        BlockPos side = center.relative(hit.getDirection());
        boolean fireAllowed = !HypercrownConfig.RESPECT_FIRE_TICK.get() || level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK);
        if (centerState.isFlammable(level, center, hit.getDirection()) && fireAllowed && BaseFireBlock.canBePlacedAt(level, side, hit.getDirection().getOpposite()))
            burn.terrain.replaceSoft(side, BaseFireBlock.getState(level, side));
        List<BlockPos> spot = spot(center, hit.getDirection());
        Set<BlockPos> lit = new HashSet<>(spot);
        for (int i = 0; i < spot.size(); i++) {
            BlockPos pos = spot.get(i);
            BlockState state = level.getBlockState(pos);
            int[] entry = burn.heat.get(pos);
            if (entry == null) {
                if (!burn.terrain.breakable(pos, WeaponTuning.RAY_MAX_HARDNESS)) continue;
                entry = new int[]{0, (int) Math.max(MIN_HEAT, state.getDestroySpeed(level, pos) * HEAT_PER_HARDNESS), 0};
                burn.heat.put(pos.immutable(), entry);
            }
            entry[0] += (i == 0 ? WeaponTuning.RAY_HEAT : WeaponTuning.RAY_HEAT / 2) * (sunlit ? 2 : 1);
            crack(level, player, burn, i, pos, Math.min(9, entry[0] * 10 / entry[1]));
            if (entry[2] == 0 && entry[0] * 2 >= entry[1] && meltsToMagma(state)) {
                entry[2] = 1;
                burn.terrain.replaceSoft(pos, Blocks.MAGMA_BLOCK.defaultBlockState());
                continue;
            }
            // A block run to magma goes once the change has reached the world.
            if (entry[0] < entry[1] || (entry[2] == 1 && !state.is(Blocks.MAGMA_BLOCK))) continue;
            burn.heat.remove(pos);
            crack(level, player, burn, i, pos, -1);
            if (state.is(Blocks.SAND) || state.is(Blocks.RED_SAND)) burn.terrain.replaceSoft(pos, Blocks.GLASS.defaultBlockState());
            else burn.terrain.remove(pos, WeaponTuning.RAY_MAX_HARDNESS, false);
            level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.PLAYERS, 0.6f, 1.2f);
            level.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.3, 0.3, 0.3, 0);
        }
        // Blocks the ray has moved off cool down.
        burn.heat.entrySet().removeIf(entry -> !lit.contains(entry.getKey()) && (entry.getValue()[0] -= 2) <= 0);
        if (burn.focus % 3 == 0) {
            Vec3 at = hit.getLocation();
            level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 2, 0.25, 0.25, 0.25, 0.02);
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 3, 0.3, 0.3, 0.3, 0.03);
        }
    }

    /** The crack shown on the spot's {@code index}th block: each place in the spot has its own, as a breaker would. */
    private static void crack(ServerLevel level, ServerPlayer player, Burn burn, int index, BlockPos pos, int progress) {
        int id = -(player.getId() * 16 + index + 1);
        BlockPos last = burn.cracks[index];
        if (last != null && !last.equals(pos)) level.destroyBlockProgress(id, last, -1);
        burn.cracks[index] = progress < 0 ? null : pos.immutable();
        level.destroyBlockProgress(id, pos, progress);
    }

    private static void cool(ServerLevel level, ServerPlayer player, Burn burn) {
        for (int i = 0; i < burn.cracks.length; i++) {
            if (burn.cracks[i] != null) level.destroyBlockProgress(-(player.getId() * 16 + i + 1), burn.cracks[i], -1);
            burn.cracks[i] = null;
        }
        burn.heat.clear();
    }

    public static void forget(UUID player) { BURNS.remove(player); }
}
