package com.hooman.hypercrown.event;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The hook between Hypercrown and land protection. Posted on the NeoForge event bus, on the server, whenever a gem, a
 * forged weapon or a crown ability is about to do something in a place, unless {@code allowGemsInClaimedLand} is true.
 * Cancel it to refuse. Hypercrown's own optional integrations (see {@code com.hooman.hypercrown.protection}) are
 * listeners of this event, and any other mod or server script can add its own.
 *
 * <p>What is being asked is the {@link #action()}:
 * <ul>
 * <li>{@link Action#START_EFFECT}: a gem is being activated with its effect centered on {@link #center()}, reaching
 * {@link #radius()} blocks. Posted once per activation. Refusing stops the activation before anything is spent.</li>
 * <li>{@link Action#EDIT_BLOCKS}: blocks are about to be changed. Posted once per chunk an effect touches, with the
 * center in that chunk, when the change is planned and again when it is applied.</li>
 * <li>{@link Action#HARM_ENTITIES}: an entity standing at {@link #center()} is about to be hurt, moved or given an
 * effect. Only posted when {@code shieldEntitiesInProtectedAreas} is true.</li>
 * </ul>
 *
 * <p>{@link #user()} is the player responsible, or null when they are offline (long effects outlive their user) or
 * there is none. A listener should refuse if any part of the area is protected from that user; {@link #chunks()}
 * lists the chunks the area touches.
 */
public final class GemProtectionCheckEvent extends Event implements ICancellableEvent {
    public enum Action { START_EFFECT, EDIT_BLOCKS, HARM_ENTITIES }

    private final ServerPlayer user;
    private final ServerLevel level;
    private final BlockPos center;
    private final int radius;
    private final Action action;

    public GemProtectionCheckEvent(@Nullable ServerPlayer user, ServerLevel level, BlockPos center, int radius) {
        this(user, level, center, radius, Action.START_EFFECT);
    }

    public GemProtectionCheckEvent(@Nullable ServerPlayer user, ServerLevel level, BlockPos center, int radius, Action action) {
        this.user = user;
        this.level = level;
        this.center = center.immutable();
        this.radius = Math.max(0, radius);
        this.action = action;
    }

    public @Nullable ServerPlayer user() { return user; }
    public ServerLevel level() { return level; }
    public BlockPos center() { return center; }
    public int radius() { return radius; }
    public Action action() { return action; }

    /** Every chunk the square of {@link #radius()} blocks around {@link #center()} touches. */
    public List<ChunkPos> chunks() {
        List<ChunkPos> chunks = new ArrayList<>();
        int minX = SectionPos.blockToSectionCoord(center.getX() - radius), maxX = SectionPos.blockToSectionCoord(center.getX() + radius);
        int minZ = SectionPos.blockToSectionCoord(center.getZ() - radius), maxZ = SectionPos.blockToSectionCoord(center.getZ() + radius);
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) chunks.add(new ChunkPos(x, z));
        return chunks;
    }
}
