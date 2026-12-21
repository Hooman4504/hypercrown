package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Server -> client: the Tracker Tablet's cards (see {@code Trackables}). Sent with {@code open} when the tablet is used,
 * which opens its screen, and every second without it to a player holding one in their offhand, for the radar drawn on
 * the tablet in their hand.
 */
public record TrackerPayload(boolean open, List<Card> cards) implements CustomPacketPayload {
    /** The tablet's tabs, in order. */
    public static final String CONTEST = "contest", WORLD = "world", RELICS = "relics", TEAM = "team";
    public static final List<String> CATEGORIES = List.of(CONTEST, WORLD, RELICS, TEAM);

    /**
     * A place the radar can show: what it is, in which dimension (its id), and where, given to the nearest {@code grid}
     * blocks (1: exactly).
     */
    public record Spot(Component label, String dim, int x, int z, int grid) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Spot> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC, Spot::label,
                ByteBufCodecs.STRING_UTF8, Spot::dim,
                ByteBufCodecs.VAR_INT, Spot::x,
                ByteBufCodecs.VAR_INT, Spot::z,
                ByteBufCodecs.VAR_INT, Spot::grid,
                Spot::new);
    }

    /**
     * One card: an id (what a pin remembers), its tab, its title, colour and lines, and the places it can show on the
     * radar (none: it can't be pinned).
     */
    public record Card(String id, String category, Component title, int color, List<Component> lines, List<Spot> spots) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Card> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Card::id,
                ByteBufCodecs.STRING_UTF8, Card::category,
                ComponentSerialization.STREAM_CODEC, Card::title,
                ByteBufCodecs.INT, Card::color,
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), Card::lines,
                Spot.STREAM_CODEC.apply(ByteBufCodecs.list()), Card::spots,
                Card::new);

        /** A card with nothing to show on the radar. */
        public Card(String id, String category, Component title, int color, List<Component> lines) {
            this(id, category, title, color, lines, List.of());
        }
    }

    public static final Type<TrackerPayload> TYPE = new Type<>(HypercrownMod.id("tracker"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrackerPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, TrackerPayload::open,
            Card.STREAM_CODEC.apply(ByteBufCodecs.list()), TrackerPayload::cards,
            TrackerPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
