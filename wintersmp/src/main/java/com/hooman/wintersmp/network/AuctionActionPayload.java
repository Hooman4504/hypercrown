package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: from the auction's screen, a bid (amount) or a player put up (who). */
public record AuctionActionPayload(boolean bid, int amount, java.util.UUID who) implements CustomPacketPayload {
    public static final Type<AuctionActionPayload> TYPE = new Type<>(WinterSmp.id("auction_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AuctionActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, AuctionActionPayload::bid, ByteBufCodecs.VAR_INT, AuctionActionPayload::amount,
            UUIDUtil.STREAM_CODEC, AuctionActionPayload::who, AuctionActionPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
