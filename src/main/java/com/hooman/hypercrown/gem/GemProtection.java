package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.event.GemProtectionCheckEvent;
import com.hooman.hypercrown.event.GemProtectionCheckEvent.Action;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The protected-place rules, in one place, for everything in the mod that reaches into the world: gems, forged
 * weapons and crown abilities. A place is protected if it is inside the world's spawn protection (unless
 * {@code allowGemsInSpawn}) or if a listener of {@link GemProtectionCheckEvent} says so (unless
 * {@code allowGemsInClaimedLand}). What that means:
 *
 * <ul>
 * <li><b>Blocks are never changed there.</b> Every block change, whoever makes it, asks {@link #allows} for each chunk
 * it touches, when it is planned and again when it is applied. Effects that travel stop at the boundary
 * ({@link #allowedLength}); blasts check everything they reach ({@link #allowsArea}).</li>
 * <li><b>Gems can't be started there.</b> A gem whose area touches a protected place is refused before anything is
 * spent ({@link #startVerdict}).</li>
 * <li><b>Combat is left to the server's own rules,</b> as it is for a sword: damage, knockback and status effects from
 * forged weapons, sockets and crown abilities are not stopped, and are attributed to their player so that a protection
 * mod's own rules see them. With {@code shieldEntitiesInProtectedAreas}, nothing in a protected place can be hurt,
 * moved or affected by any of them ({@link #shields}).</li>
 * </ul>
 *
 * One instance per effect, so the question is asked at most once per chunk.
 */
public final class GemProtection {
    /** Whether an effect may start, and if not, what protects the place. */
    public enum Verdict { ALLOWED, SPAWN, CLAIM }

    /** From the middle block of a chunk (8), the furthest a question can reach without touching the next chunk. */
    private static final int CHUNK_REACH = 7;

    private final ServerLevel level;
    private final @Nullable ServerPlayer user;
    private final Map<Long, Boolean> claimedChunks = new HashMap<>();

    public GemProtection(ServerLevel level, @Nullable ServerPlayer user) {
        this.level = level;
        this.user = user;
    }

    /** True if blocks may be changed at {@code pos}, keeping {@code margin} blocks away from spawn protection. */
    public boolean allows(BlockPos pos, int margin) {
        if (!level.hasChunkAt(pos)) return false; // never load or generate chunks for an effect
        if (!HypercrownConfig.ALLOW_GEMS_IN_SPAWN.get() && inSpawnProtection(level, Vec3.atCenterOf(pos), margin))
            return false;
        if (HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.get()) return true;
        ChunkPos chunk = new ChunkPos(pos);
        return claimedChunks.computeIfAbsent(chunk.toLong(),
                key -> ask(user, level, chunk.getMiddleBlockPosition(pos.getY()), CHUNK_REACH, Action.EDIT_BLOCKS));
    }

    /** True if blocks may be changed everywhere within {@code radius} of {@code center}: for blasts, which have no path to shorten. */
    public boolean allowsArea(Vec3 center, double radius) {
        int reach = (int) Math.ceil(radius);
        BlockPos middle = BlockPos.containing(center);
        if (!allows(middle, reach)) return false;
        for (int x = SectionPos.blockToSectionCoord(middle.getX() - reach); x <= SectionPos.blockToSectionCoord(middle.getX() + reach); x++)
            for (int z = SectionPos.blockToSectionCoord(middle.getZ() - reach); z <= SectionPos.blockToSectionCoord(middle.getZ() + reach); z++)
                if (!allows(new ChunkPos(x, z).getMiddleBlockPosition(middle.getY()), 0)) return false;
        return true;
    }

    /**
     * Walks a line from {@code start} and returns how far it may travel (at most {@code max}) before the first
     * protected or unloaded point, so line effects stop at the boundary instead of passing through it.
     */
    public double allowedLength(Vec3 start, Vec3 axis, double max, int margin) {
        Vec3 unit = axis.normalize();
        for (double t = 0; t <= max; t += 0.5) {
            if (!allows(BlockPos.containing(start.add(unit.scale(t))), margin)) return Math.max(0, t - 0.5);
        }
        return max;
    }

    /** Whether a gem may be activated with its effect centered on {@code target}, reaching {@code radius} blocks. */
    public static Verdict startVerdict(@Nullable ServerPlayer user, ServerLevel level, Vec3 target, int radius) {
        if (!HypercrownConfig.ALLOW_GEMS_IN_SPAWN.get() && inSpawnProtection(level, target, radius)) return Verdict.SPAWN;
        if (!HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.get() && !ask(user, level, BlockPos.containing(target), radius, Action.START_EFFECT))
            return Verdict.CLAIM;
        return Verdict.ALLOWED;
    }

    private static boolean ask(@Nullable ServerPlayer user, ServerLevel level, BlockPos center, int radius, Action action) {
        GemProtectionCheckEvent event = new GemProtectionCheckEvent(user, level, center, radius, action);
        NeoForge.EVENT_BUS.post(event);
        return !event.isCanceled();
    }

    public static boolean inSpawnProtection(ServerLevel level, Vec3 pos, int radius) {
        if (level != level.getServer().overworld()) return false;
        int configuredRadius = level.getServer().getSpawnProtectionRadius();
        if (configuredRadius <= 0) return false;
        BlockPos spawn = level.getSharedSpawnPos();
        double safeRadius = configuredRadius + radius;
        return Vec3.atCenterOf(spawn).distanceToSqr(pos) <= safeRadius * safeRadius;
    }

    // ------------------------------------------------------------------ shielding entities

    private record ShieldKey(@Nullable UUID user, ResourceKey<Level> dimension, long chunk) {}

    /** Answers for the current server tick only, so a zone that looks at every entity each tick asks once per chunk. */
    private static final Map<ShieldKey, Boolean> SHIELDED = new HashMap<>();
    private static int shieldedTick = -1;

    /**
     * With {@code shieldEntitiesInProtectedAreas}: whether {@code target} stands in a protected place and so can't be
     * hurt, moved or affected by anything {@code user} does with a gem, a forged weapon or a crown ability. Never
     * shields a player from their own effects. Always false with the setting off, which is the default.
     */
    public static boolean shields(@Nullable Entity user, Entity target) {
        if (!HypercrownConfig.SHIELD_ENTITIES.get() || !(target.level() instanceof ServerLevel level)) return false;
        if (user != null && user.getUUID().equals(target.getUUID())) return false;
        if (!HypercrownConfig.ALLOW_GEMS_IN_SPAWN.get() && inSpawnProtection(level, target.position(), 0)) return true;
        if (HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.get()) return false;
        int tick = level.getServer().getTickCount();
        if (tick != shieldedTick) {
            SHIELDED.clear();
            shieldedTick = tick;
        }
        ShieldKey key = new ShieldKey(user == null ? null : user.getUUID(), level.dimension(), new ChunkPos(target.blockPosition()).toLong());
        return SHIELDED.computeIfAbsent(key, k -> !ask(user instanceof ServerPlayer player ? player : null, level, target.blockPosition(), 0, Action.HARM_ENTITIES));
    }
}
