package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: a card pinned to (or taken off) the radar of the Tracker Tablet in hand. */
public record TrackerPinPayload(String card, boolean pinned) implements CustomPacketPayload {
    public static final Type<TrackerPinPayload> TYPE = new Type<>(HypercrownMod.id("tracker_pin"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrackerPinPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, TrackerPinPayload::card,
            ByteBufCodecs.BOOL, TrackerPinPayload::pinned,
            TrackerPinPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
