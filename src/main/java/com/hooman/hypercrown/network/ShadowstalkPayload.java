package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> client: the player is in the shadows (Shadowstalk) for {@code ticksLeft} more ticks of {@code total}, or (0)
 * has stepped out. Only ever sent to that player: no one else's game knows they are there.
 */
public record ShadowstalkPayload(int ticksLeft, int total) implements CustomPacketPayload {
    public static final Type<ShadowstalkPayload> TYPE = new Type<>(HypercrownMod.id("shadowstalk"));
    public static final StreamCodec<ByteBuf, ShadowstalkPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShadowstalkPayload::ticksLeft,
            ByteBufCodecs.VAR_INT, ShadowstalkPayload::total,
            ShadowstalkPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
