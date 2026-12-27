package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: what the attack button did with a forged weapon in hand. Vanilla says nothing about a swing at air. */
public record WeaponInputPayload(Action action) implements CustomPacketPayload {
    public enum Action { SWING, RAIL_CHARGE, RAIL_FIRE, RAIL_CANCEL, HELIO_FLARE, HELIO_FLARE_RELEASE, HELIO_FLARE_CANCEL }

    public static final Type<WeaponInputPayload> TYPE = new Type<>(HypercrownMod.id("weapon_input"));
    public static final StreamCodec<ByteBuf, WeaponInputPayload> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(
            ordinal -> new WeaponInputPayload(Action.values()[Math.floorMod(ordinal, Action.values().length)]),
            payload -> payload.action().ordinal());

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
