package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> server: the target picked on the crown's map for an ultimate ({@code ability}, an {@code Ability} ordinal): a
 * block's X and Z, and a height when one was typed ({@code hasY}; otherwise the ground there). The server checks it all
 * again.
 */
public record CrownMapTargetPayload(int ability, int x, int z, boolean hasY, int y) implements CustomPacketPayload {
    public static final Type<CrownMapTargetPayload> TYPE = new Type<>(HypercrownMod.id("crown_map_target"));
    public static final StreamCodec<ByteBuf, CrownMapTargetPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CrownMapTargetPayload::ability,
            ByteBufCodecs.INT, CrownMapTargetPayload::x,
            ByteBufCodecs.INT, CrownMapTargetPayload::z,
            ByteBufCodecs.BOOL, CrownMapTargetPayload::hasY,
            ByteBufCodecs.INT, CrownMapTargetPayload::y,
            CrownMapTargetPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
