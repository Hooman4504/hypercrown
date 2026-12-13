package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.Optional;

/**
 * Server -> client: what the Tracker Tablet shows when used: the crown's line and the Dragon Egg's (as on their bars;
 * empty when there is nothing to say), whether the crown contest is on at all, and the other cards (the omen, fallen
 * stars, the Regalia, forged weapons; see {@code Trackables}).
 */
public record TrackerPayload(boolean contest, Optional<Component> crown, Optional<Component> egg, List<Card> cards) implements CustomPacketPayload {
    /** One card: its title, its colour, and its lines. */
    public record Card(Component title, int color, List<Component> lines) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Card> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC, Card::title,
                ByteBufCodecs.INT, Card::color,
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), Card::lines,
                Card::new);
    }

    public TrackerPayload(boolean contest, Optional<Component> crown, Optional<Component> egg) {
        this(contest, crown, egg, List.of());
    }

    public static final Type<TrackerPayload> TYPE = new Type<>(HypercrownMod.id("tracker"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrackerPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, TrackerPayload::contest,
            ComponentSerialization.OPTIONAL_STREAM_CODEC, TrackerPayload::crown,
            ComponentSerialization.OPTIONAL_STREAM_CODEC, TrackerPayload::egg,
            Card.STREAM_CODEC.apply(ByteBufCodecs.list()), TrackerPayload::cards,
            TrackerPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
