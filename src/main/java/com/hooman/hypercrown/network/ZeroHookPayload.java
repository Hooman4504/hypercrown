package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> client: Zero Hook has caught terrain (or a boss) and holds the player: {@code mode} 1 pulls them in toward the
 * anchor, letting go {@code length} blocks short; 2 swings them on a chain {@code length} long; 0 lets go. Only sent to
 * that player, whose own game moves them (everyone else sees the chain through its visual).
 */
public record ZeroHookPayload(int mode, double x, double y, double z, float length) implements CustomPacketPayload {
    public static final Type<ZeroHookPayload> TYPE = new Type<>(HypercrownMod.id("zero_hook"));
    public static final StreamCodec<ByteBuf, ZeroHookPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ZeroHookPayload::mode,
            ByteBufCodecs.DOUBLE, ZeroHookPayload::x,
            ByteBufCodecs.DOUBLE, ZeroHookPayload::y,
            ByteBufCodecs.DOUBLE, ZeroHookPayload::z,
            ByteBufCodecs.FLOAT, ZeroHookPayload::length,
            ZeroHookPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
