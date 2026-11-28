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
 * Server -> client: what Shadow Summon's shadows hold for the player, named, next out first (for the crown's move
 * panel). Sent with the player's cooldowns.
 */
public record ShadowsPayload(List<Component> names) implements CustomPacketPayload {
    public static final Type<ShadowsPayload> TYPE = new Type<>(HypercrownMod.id("shadows"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShadowsPayload> STREAM_CODEC = StreamCodec.composite(
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(8)), ShadowsPayload::names,
            ShadowsPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
