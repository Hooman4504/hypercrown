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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every block a gem changes goes through a session here. A session checks the mobGriefing rule, the configured
 * {@link TerrainDamageMode}, block hardness, block entities and {@link GemProtection} for each chunk it touches, and
 * counts against {@code maxBlocksPerActivation}. Accepted edits are queued and applied at most
 * {@code maxBlocksPerTick} per tick, so a large effect spreads over several ticks instead of one long spike.
 *
 * <p>An edit is a promise about the block that was there when it was queued, so it is checked again when it is applied
 * (see {@link #conflict}): the block must still be in the state that was queued, and the terrain and protection rules
 * must still allow the change. An edit that fails is skipped, never forced, so nothing a player or the world did in
 * between is overwritten. Edits are never applied to chunks that are not loaded, and are never saved: whatever is
 * still queued when its chunk unloads or the server stops is dropped.
 */
public final class GemTerrain {
    /** Blocks that NATURAL_ONLY mode may break: stone, soil, sand, gravel, deepslate, netherrack and similar. */
    public static final TagKey<Block> NATURAL_TERRAIN = TagKey.create(Registries.BLOCK, HypercrownMod.id("gem_natural_terrain"));

    private static final Map<ServerLevel, Deque<Edit>> QUEUES = new HashMap<>();
    /** Positions this queue has changed since it was last empty, to tell its own knock-on changes from someone else's. */
    private static final Map<ServerLevel, it.unimi.dsi.fastutil.longs.LongSet> APPLIED = new HashMap<>();

    /** Which blocks an edit may change; checked when it is queued and again when it is applied. */
    private enum Rule {
        /** Breaking terrain: any block in FULL mode, otherwise only natural terrain. */
        BREAK,
        /** Breaking any kind of block (the rift, the railgun slug, the black hole). */
        CUT,
        /** A replacement allowed in NATURAL_ONLY mode as well (freezing, melting, fire). */
        SOFT
    }

    /** Why a queued edit was not applied. */
    public enum Conflict { NONE, UNLOADED, CHANGED, RULES, PROTECTED }

    private GemTerrain() {}

    public static Session begin(ServerLevel level, @Nullable ServerPlayer user) {
        return new Session(level, user);
    }

    public static boolean mayAlterTerrain(ServerLevel level) {
        return level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                && HypercrownConfig.TERRAIN_DAMAGE_MODE.get() != TerrainDamageMode.OFF
                && !EarlyGems.active(level.getServer());
    }

    /** Applies queued edits for this level within the per-tick budget. Called once per level per server tick. */
    public static void tick(ServerLevel level) {
        Deque<Edit> queue = QUEUES.get(level);
        if (queue == null || queue.isEmpty()) return;
        int budget = HypercrownConfig.MAX_BLOCKS_PER_TICK.get();
        it.unimi.dsi.fastutil.longs.LongSet applied = APPLIED.computeIfAbsent(level, l -> new it.unimi.dsi.fastutil.longs.LongOpenHashSet());
        // Protection is asked again for each edit; one cache per user keeps that to one question per chunk per tick.
        Map<UUID, GemProtection> protections = new HashMap<>();
        // Skipped edits count against the budget too, so a tick's work is bounded whatever the queue holds.
        while (budget-- > 0 && !queue.isEmpty()) {
            Edit edit = queue.poll();
            if (edit.into != null) edit.into.pending--;
            if (conflict(level, edit, applied, protections) != Conflict.NONE) continue;
            BlockState current = level.getBlockState(edit.pos);
            if (edit.drop) Block.dropResources(current, level, edit.pos);
            if (edit.into != null) edit.into.collect(current, level, edit.pos);
            level.setBlock(edit.pos, edit.replacement, Block.UPDATE_ALL);
            applied.add(edit.pos.asLong());
            if (edit.replacement.is(Blocks.FROSTED_ICE))
                level.scheduleTick(edit.pos, Blocks.FROSTED_ICE, Mth.nextInt(level.getRandom(), 60, 120));
        }
        if (queue.isEmpty()) applied.clear();
    }

    /**
     * Whether a queued edit can still be applied, and if not, why. In order: its chunk must be loaded; the block must
     * be in the exact state that was queued; the terrain rules must still allow it (they can change while it waits);
     * and protection must still allow it for the user who caused it.
     *
     * <p>The one allowance on the state: a block next to one this queue has just changed may have been reshaped by that
     * change (a fence losing a connection, grass losing its snow, leaves counting their distance again). If it is still
     * the same kind of block, that is the queue's own doing and not a conflict. Anywhere else, any difference is.
     */
    private static Conflict conflict(ServerLevel level, Edit edit, it.unimi.dsi.fastutil.longs.LongSet applied, Map<UUID, GemProtection> protections) {
        if (!level.isLoaded(edit.pos)) return Conflict.UNLOADED;
        BlockState current = level.getBlockState(edit.pos);
        if (current != edit.expected && (current.getBlock() != edit.expected.getBlock() || !touches(applied, edit.pos))) return Conflict.CHANGED;
        if (current.hasBlockEntity()) return Conflict.CHANGED;
        if (!mayAlterTerrain(level)) return Conflict.RULES;
        if (edit.rule == Rule.BREAK && HypercrownConfig.TERRAIN_DAMAGE_MODE.get() != TerrainDamageMode.FULL && !current.is(NATURAL_TERRAIN))
            return Conflict.RULES;
        GemProtection protection = protections.computeIfAbsent(edit.user == null ? NOBODY : edit.user,
                id -> new GemProtection(level, edit.user == null ? null : level.getServer().getPlayerList().getPlayer(edit.user)));
        return protection.allows(edit.pos, 0) ? Conflict.NONE : Conflict.PROTECTED;
    }

    private static final UUID NOBODY = new UUID(0, 0);

    private static boolean touches(it.unimi.dsi.fastutil.longs.LongSet applied, BlockPos pos) {
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values())
            if (applied.contains(pos.relative(side).asLong())) return true;
        return false;
    }

    /** Drops every queued edit. Called when the server stops: queued edits are not saved and not replayed. */
    public static void clear() {
        QUEUES.clear();
        APPLIED.clear();
    }

    /** For tests: how many edits are waiting for this level. */
    public static int queued(ServerLevel level) {
        Deque<Edit> queue = QUEUES.get(level);
        return queue == null ? 0 : queue.size();
    }

    private record Edit(BlockPos pos, BlockState expected, BlockState replacement, boolean drop, @Nullable Swallowed into,
                        Rule rule, @Nullable UUID user) {}

    /** Collects the drops of removed blocks in merged stacks, instead of spawning an item for every block. */
    public static final class Swallowed {
        private final List<ItemStack> stacks = new ArrayList<>();
        private int pending;

        /** True when every block queued into this collection has been applied. */
        public boolean settled() { return pending <= 0; }

        /** Returns the collected stacks (which may exceed their max stack size) and empties the collection. */
        public List<ItemStack> take() {
            List<ItemStack> taken = new ArrayList<>(stacks);
            stacks.clear();
            return taken;
        }

        private void collect(BlockState state, ServerLevel level, BlockPos pos) {
            if (!level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) return;
            for (ItemStack drop : Block.getDrops(state, level, pos, null)) add(drop);
        }

        void add(ItemStack drop) {
            for (ItemStack stack : stacks) {
                if (ItemStack.isSameItemSameComponents(stack, drop)) {
                    stack.grow(drop.getCount());
                    return;
                }
            }
            if (!drop.isEmpty()) stacks.add(drop.copy());
        }
    }

    /** One gem activation's view of the terrain: its protection cache and its remaining block budget. */
    public static final class Session {
        private final ServerLevel level;
        private final GemProtection protection;
        private final @Nullable UUID user;
        private final boolean enabled;
        private int remaining;

        private Session(ServerLevel level, @Nullable ServerPlayer user) {
            this.level = level;
            this.user = user == null ? null : user.getUUID();
            this.protection = new GemProtection(level, user);
            this.enabled = mayAlterTerrain(level) && (!(user instanceof com.hooman.hypercrown.bot.SparringBot)
                    || HypercrownConfig.BOT_TERRAIN_DAMAGE.get());
            this.remaining = HypercrownConfig.MAX_BLOCKS_PER_ACTIVATION.get();
        }

        public boolean enabled() { return enabled && remaining > 0; }
        /** Block changes this session has queued so far (counts against maxBlocksPerActivation). */
        public int used() { return HypercrownConfig.MAX_BLOCKS_PER_ACTIVATION.get() - remaining; }
        public GemProtection protection() { return protection; }

        /** True if this session could break the block at {@code pos} (used to stop line effects at hard blocks). */
        public boolean breakable(BlockPos pos, float maxHardness) {
            return cuttable(pos, maxHardness) && (HypercrownConfig.TERRAIN_DAMAGE_MODE.get() == TerrainDamageMode.FULL
                    || level.getBlockState(pos).is(NATURAL_TERRAIN));
        }

        /** Like {@link #breakable}, but for any kind of block: the Void Emerald's rift is not limited to natural terrain. */
        public boolean cuttable(BlockPos pos, float maxHardness) {
            // Looking at a block in an unloaded chunk would load it; an effect never does that.
            if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) return false;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.hasBlockEntity()) return false;
            float hardness = state.getDestroySpeed(level, pos);
            if (hardness < 0 || hardness > maxHardness) return false;
            if (state.is(Blocks.BEDROCK) || state.is(Blocks.BARRIER) || state.is(Blocks.COMMAND_BLOCK)
                    || state.is(Blocks.STRUCTURE_BLOCK) || state.is(Blocks.END_PORTAL_FRAME) || state.is(Blocks.DRAGON_EGG)) return false;
            if (!state.getFluidState().isEmpty() && state.getBlock() == state.getFluidState().createLegacyBlock().getBlock())
                return false; // pure fluid blocks are not "terrain" to break
            return true;
        }

        /** Queues removal of a block (to air). Returns true if accepted. */
        public boolean remove(BlockPos pos, float maxHardness, boolean drop) {
            if (!enabled() || !breakable(pos, maxHardness) || !protection.allows(pos, 0)) return false;
            return queue(pos, level.getBlockState(pos), Blocks.AIR.defaultBlockState(), drop, null, Rule.BREAK);
        }

        /** Like {@link #remove} without drops, but for any kind of block: the railgun slug's own path. */
        public boolean removeAny(BlockPos pos, float maxHardness) {
            if (!enabled() || !cuttable(pos, maxHardness) || !protection.allows(pos, 0)) return false;
            return queue(pos, level.getBlockState(pos), Blocks.AIR.defaultBlockState(), false, null, Rule.CUT);
        }

        /** Queues removal of a block with its drops going {@code into} the collection. Returns true if accepted. */
        public boolean swallow(BlockPos pos, float maxHardness, Swallowed into) {
            if (!enabled() || !cuttable(pos, maxHardness) || !protection.allows(pos, 0)) return false;
            into.pending++;
            return queue(pos, level.getBlockState(pos), Blocks.AIR.defaultBlockState(), false, into, Rule.CUT);
        }

        /**
         * Queues a replacement that is allowed in NATURAL_ONLY mode as well (freezing water, melting ice and snow,
         * placing fire). The caller decides which replacements are allowed.
         */
        public boolean replaceSoft(BlockPos pos, BlockState replacement) {
            if (!enabled() || !level.isInWorldBounds(pos) || !protection.allows(pos, 0)) return false;
            BlockState state = level.getBlockState(pos);
            if (state.hasBlockEntity()) return false;
            return queue(pos, state, replacement, false, null, Rule.SOFT);
        }

        private boolean queue(BlockPos pos, BlockState expected, BlockState replacement, boolean drop, @Nullable Swallowed into, Rule rule) {
            remaining--;
            QUEUES.computeIfAbsent(level, l -> new ArrayDeque<>()).add(new Edit(pos.immutable(), expected, replacement, drop, into, rule, user));
            return true;
        }
    }
}
