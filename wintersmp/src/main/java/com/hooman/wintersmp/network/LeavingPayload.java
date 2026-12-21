package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: "I'm leaving on purpose", sent as the player disconnects or closes the game. */
public record LeavingPayload() implements CustomPacketPayload {
    public static final Type<LeavingPayload> TYPE = new Type<>(WinterSmp.id("leaving"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LeavingPayload> STREAM_CODEC = StreamCodec.unit(new LeavingPayload());

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
