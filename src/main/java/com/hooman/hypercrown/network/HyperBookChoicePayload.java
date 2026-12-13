package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: the offer picked from a Hyper Enchanted Book (0 to 2), or -1 to draw three new ones. */
public record HyperBookChoicePayload(int choice) implements CustomPacketPayload {
    public static final Type<HyperBookChoicePayload> TYPE = new Type<>(HypercrownMod.id("hyper_book_choice"));
    public static final StreamCodec<FriendlyByteBuf, HyperBookChoicePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, HyperBookChoicePayload::choice, HyperBookChoicePayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
