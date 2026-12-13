package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: something done in the gem trade window: pick a gem (by inventory slot, -1 for none), confirm, or cancel. */
public record TradeActionPayload(int action, int slot) implements CustomPacketPayload {
    public static final int PICK = 0, CONFIRM = 1, CANCEL = 2;
    public static final Type<TradeActionPayload> TYPE = new Type<>(HypercrownMod.id("trade_action"));
    public static final StreamCodec<FriendlyByteBuf, TradeActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TradeActionPayload::action,
            ByteBufCodecs.VAR_INT, TradeActionPayload::slot,
            TradeActionPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
