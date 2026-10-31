package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: a player started or stopped charging a Diamondback, so everyone in range can see the coils light. */
public record WeaponStatePayload(int entityId, boolean charging) implements CustomPacketPayload {
    public static final Type<WeaponStatePayload> TYPE = new Type<>(HypercrownMod.id("weapon_state"));
    public static final StreamCodec<ByteBuf, WeaponStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, WeaponStatePayload::entityId,
            ByteBufCodecs.BOOL, WeaponStatePayload::charging,
            WeaponStatePayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
