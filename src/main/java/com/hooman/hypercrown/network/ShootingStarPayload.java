package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> client: the player is a shooting star (Shooting Star) for {@code ticksLeft} more ticks, or (0) no longer is.
 * Only ever sent to that player; everyone else sees the flight through its visual.
 */
public record ShootingStarPayload(int ticksLeft) implements CustomPacketPayload {
    public static final Type<ShootingStarPayload> TYPE = new Type<>(HypercrownMod.id("shooting_star"));
    public static final StreamCodec<ByteBuf, ShootingStarPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShootingStarPayload::ticksLeft,
            ShootingStarPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
