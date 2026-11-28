package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> client: Guiding Light lasts {@code ticksLeft} more ticks for this player, or (0) is over. Only ever sent to
 * that player, whose own game then guides their swings; everyone else sees it through its visual.
 */
public record GuidingLightPayload(int ticksLeft) implements CustomPacketPayload {
    public static final Type<GuidingLightPayload> TYPE = new Type<>(HypercrownMod.id("guiding_light"));
    public static final StreamCodec<ByteBuf, GuidingLightPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GuidingLightPayload::ticksLeft,
            GuidingLightPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
