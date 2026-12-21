package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: open the auction's screen ({@code /auction}). */
public record OpenAuctionPayload() implements CustomPacketPayload {
    public static final Type<OpenAuctionPayload> TYPE = new Type<>(WinterSmp.id("open_auction"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenAuctionPayload> STREAM_CODEC = StreamCodec.unit(new OpenAuctionPayload());

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
