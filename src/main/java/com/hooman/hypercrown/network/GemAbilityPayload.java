package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: the gem ability key was pressed. The server reads the offhand itself; nothing in this is trusted. */
public record GemAbilityPayload() implements CustomPacketPayload {
    public static final Type<GemAbilityPayload> TYPE = new Type<>(HypercrownMod.id("gem_ability"));
    public static final GemAbilityPayload INSTANCE = new GemAbilityPayload();
    public static final StreamCodec<ByteBuf, GemAbilityPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
