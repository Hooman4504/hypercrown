package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Server -> client: a gem trade's window as one side sees it (see {@code GemTrades}): who with, the gems they can offer
 * (by inventory slot), which they picked (-1: none), the other's pick, and who has confirmed. {@link #CLOSED} closes it.
 */
public record TradeStatePayload(boolean open, Component other, List<Integer> slots, List<ItemStack> gems, int picked,
                                ItemStack theirs, boolean confirmed, boolean theyConfirmed) implements CustomPacketPayload {
    public static final TradeStatePayload CLOSED = new TradeStatePayload(false, Component.empty(), List.of(), List.of(), -1, ItemStack.EMPTY, false, false);
    public static final Type<TradeStatePayload> TYPE = new Type<>(HypercrownMod.id("trade_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TradeStatePayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeBoolean(p.open);
                ComponentSerialization.STREAM_CODEC.encode(buf, p.other);
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()).encode(buf, p.slots);
                ItemStack.OPTIONAL_LIST_STREAM_CODEC.encode(buf, p.gems);
                buf.writeVarInt(p.picked);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.theirs);
                buf.writeBoolean(p.confirmed);
                buf.writeBoolean(p.theyConfirmed);
            },
            buf -> new TradeStatePayload(buf.readBoolean(), ComponentSerialization.STREAM_CODEC.decode(buf),
                    ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()).decode(buf), ItemStack.OPTIONAL_LIST_STREAM_CODEC.decode(buf),
                    buf.readVarInt(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readBoolean(), buf.readBoolean()));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
