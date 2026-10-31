package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.config.HypercrownConfig.TerrainDamageMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Every block a gem changes goes through a session here. A session checks the mobGriefing rule, the configured
 * {@link TerrainDamageMode}, block hardness, block entities and {@link GemProtection} for each chunk it touches, and
 * counts against {@code maxBlocksPerActivation}. Accepted edits are queued and applied at most
 * {@code maxBlocksPerTick} per tick, so a large effect spreads over several ticks instead of one long spike.
 */
public final class GemTerrain {
    /** Blocks that NATURAL_ONLY mode may break: stone, soil, sand, gravel, deepslate, netherrack and similar. */
    public static final TagKey<Block> NATURAL_TERRAIN = TagKey.create(Registries.BLOCK, HypercrownMod.id("gem_natural_terrain"));

    private static final Map<ServerLevel, Deque<Edit>> QUEUES = new HashMap<>();

    private GemTerrain() {}

    public static Session begin(ServerLevel level, @Nullable ServerPlayer user) {
        return new Session(level, user);
    }

    public static boolean mayAlterTerrain(ServerLevel level) {
        return level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                && HypercrownConfig.TERRAIN_DAMAGE_MODE.get() != TerrainDamageMode.OFF;
    }

    /** Applies queued edits for this level within the per-tick budget. Called once per level per server tick. */
    public static void tick(ServerLevel level) {
        Deque<Edit> queue = QUEUES.get(level);
        if (queue == null || queue.isEmpty()) return;
        int budget = HypercrownConfig.MAX_BLOCKS_PER_TICK.get();
        while (budget-- > 0 && !queue.isEmpty()) {
            Edit edit = queue.poll();
            if (!level.isLoaded(edit.pos)) continue;
            BlockState current = level.getBlockState(edit.pos);
            if (current.getBlock() != edit.expected.getBlock() || current.hasBlockEntity()) continue; // changed since queued
            if (edit.drop) Block.dropResources(current, level, edit.pos);
            level.setBlock(edit.pos, edit.replacement, Block.UPDATE_ALL);
            if (edit.replacement.is(Blocks.FROSTED_ICE))
                level.scheduleTick(edit.pos, Blocks.FROSTED_ICE, Mth.nextInt(level.getRandom(), 60, 120));
        }
    }

    public static void clear() { QUEUES.clear(); }

    private record Edit(BlockPos pos, BlockState expected, BlockState replacement, boolean drop) {}

    /** One gem activation's view of the terrain: its protection cache and its remaining block budget. */
    public static final class Session {
        private final ServerLevel level;
        private final GemProtection protection;
        private final boolean enabled;
        private int remaining;

        private Session(ServerLevel level, @Nullable ServerPlayer user) {
            this.level = level;
            this.protection = new GemProtection(level, user);
            this.enabled = mayAlterTerrain(level);
            this.remaining = HypercrownConfig.MAX_BLOCKS_PER_ACTIVATION.get();
        }

        public boolean enabled() { return enabled && remaining > 0; }
        /** Block changes this session has queued so far (counts against maxBlocksPerActivation). */
        public int used() { return HypercrownConfig.MAX_BLOCKS_PER_ACTIVATION.get() - remaining; }
        public GemProtection protection() { return protection; }

        /** True if this session could break the block at {@code pos} (used to stop line effects at hard blocks). */
        public boolean breakable(BlockPos pos, float maxHardness) {
            if (!level.isInWorldBounds(pos)) return false;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.hasBlockEntity()) return false;
            float hardness = state.getDestroySpeed(level, pos);
            if (hardness < 0 || hardness > maxHardness) return false;
            if (state.is(Blocks.BEDROCK) || state.is(Blocks.BARRIER) || state.is(Blocks.COMMAND_BLOCK)
                    || state.is(Blocks.STRUCTURE_BLOCK) || state.is(Blocks.END_PORTAL_FRAME)) return false;
            if (!state.getFluidState().isEmpty() && state.getBlock() == state.getFluidState().createLegacyBlock().getBlock())
                return false; // pure fluid blocks are not "terrain" to break
            return HypercrownConfig.TERRAIN_DAMAGE_MODE.get() == TerrainDamageMode.FULL || state.is(NATURAL_TERRAIN);
        }

        /** Queues removal of a block (to air). Returns true if accepted. */
        public boolean remove(BlockPos pos, float maxHardness, boolean drop) {
            if (!enabled() || !breakable(pos, maxHardness) || !protection.allows(pos, 0)) return false;
            return queue(pos, level.getBlockState(pos), Blocks.AIR.defaultBlockState(), drop);
        }

        /**
         * Queues a replacement that is allowed in NATURAL_ONLY mode as well (freezing water, melting ice and snow,
         * placing fire). The caller decides which replacements are allowed.
         */
        public boolean replaceSoft(BlockPos pos, BlockState replacement) {
            if (!enabled() || !level.isInWorldBounds(pos) || !protection.allows(pos, 0)) return false;
            BlockState state = level.getBlockState(pos);
            if (state.hasBlockEntity()) return false;
            return queue(pos, state, replacement, false);
        }

        private boolean queue(BlockPos pos, BlockState expected, BlockState replacement, boolean drop) {
            remaining--;
            QUEUES.computeIfAbsent(level, l -> new ArrayDeque<>()).add(new Edit(pos.immutable(), expected, replacement, drop));
            return true;
        }
    }
}
