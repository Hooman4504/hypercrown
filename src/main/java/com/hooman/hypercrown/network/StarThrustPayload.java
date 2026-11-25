package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> server: whether a shooting star's throttle (the sprint key) is held. Sent when it changes; the server ignores
 * it from anyone who isn't flying.
 */
public record StarThrustPayload(boolean held) implements CustomPacketPayload {
    public static final Type<StarThrustPayload> TYPE = new Type<>(HypercrownMod.id("star_thrust"));
    public static final StreamCodec<ByteBuf, StarThrustPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, StarThrustPayload::held,
            StarThrustPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
