package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** Server -> client: this player is owed a starter gem from these (gem ordinals); {@code pick}: they choose it, else it is rolled. */
public record StarterGemOfferPayload(List<Integer> gems, boolean pick) implements CustomPacketPayload {
    public static final Type<StarterGemOfferPayload> TYPE = new Type<>(HypercrownMod.id("starter_gem_offer"));
    public static final StreamCodec<ByteBuf, StarterGemOfferPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), StarterGemOfferPayload::gems,
            ByteBufCodecs.BOOL, StarterGemOfferPayload::pick, StarterGemOfferPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
