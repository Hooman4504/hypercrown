package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** Server -> client: a Hyper Enchanted Book's offers (each name with its level, and the usual maximum), and what a redraw costs. */
public record HyperBookPayload(List<Component> names, List<Component> usual, int rerollLevels, boolean canReroll) implements CustomPacketPayload {
    public static final Type<HyperBookPayload> TYPE = new Type<>(HypercrownMod.id("hyper_book"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HyperBookPayload> STREAM_CODEC = StreamCodec.composite(
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), HyperBookPayload::names,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), HyperBookPayload::usual,
            ByteBufCodecs.VAR_INT, HyperBookPayload::rerollLevels,
            ByteBufCodecs.BOOL, HyperBookPayload::canReroll,
            HyperBookPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
