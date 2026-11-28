package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> client: what came of a request from the Crown Powers screen (a move unlocked, or why not). Shown in the
 * screen if it is open, on the action bar if not.
 */
public record CrownNoticePayload(Component message) implements CustomPacketPayload {
    public static final Type<CrownNoticePayload> TYPE = new Type<>(HypercrownMod.id("crown_notice"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CrownNoticePayload> STREAM_CODEC = StreamCodec.composite(
            ComponentSerialization.STREAM_CODEC, CrownNoticePayload::message,
            CrownNoticePayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
