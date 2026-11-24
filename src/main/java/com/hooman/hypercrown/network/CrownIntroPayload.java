package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: the player has put on a Hypercrown for the first time; play its title sequence. */
public record CrownIntroPayload() implements CustomPacketPayload {
    public static final CrownIntroPayload INSTANCE = new CrownIntroPayload();
    public static final Type<CrownIntroPayload> TYPE = new Type<>(HypercrownMod.id("crown_intro"));
    public static final StreamCodec<ByteBuf, CrownIntroPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
