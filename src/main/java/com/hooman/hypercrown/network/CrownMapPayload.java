package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> client: open the crown's map to pick a target for an ultimate ({@code ability}, an {@code Ability} ordinal).
 * {@code limit} is how far out from the middle of the world it can reach along X and Z (0: no limit); the player's own
 * respawn point, when they have one in this dimension, is marked on the map ({@code respawn}).
 */
public record CrownMapPayload(int ability, int limit, boolean respawn, int respawnX, int respawnZ) implements CustomPacketPayload {
    public static final Type<CrownMapPayload> TYPE = new Type<>(HypercrownMod.id("crown_map"));
    public static final StreamCodec<ByteBuf, CrownMapPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CrownMapPayload::ability,
            ByteBufCodecs.VAR_INT, CrownMapPayload::limit,
            ByteBufCodecs.BOOL, CrownMapPayload::respawn,
            ByteBufCodecs.VAR_INT, CrownMapPayload::respawnX,
            ByteBufCodecs.VAR_INT, CrownMapPayload::respawnZ,
            CrownMapPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
