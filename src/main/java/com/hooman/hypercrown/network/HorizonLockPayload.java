package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.joml.Vector3f;

/**
 * Server -> client: what the wielder's Event Horizon seeker sees. An entity id of -1 means the matching position applies.
 * {@code progress} is how far {@code seek} has come toward being locked.
 */
public record HorizonLockPayload(int lockId, Vector3f lockPos, boolean locked, int seekId, Vector3f seekPos, float progress) implements CustomPacketPayload {
    public static final Type<HorizonLockPayload> TYPE = new Type<>(HypercrownMod.id("horizon_lock"));
    public static final StreamCodec<ByteBuf, HorizonLockPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, HorizonLockPayload::lockId,
            ByteBufCodecs.VECTOR3F, HorizonLockPayload::lockPos,
            ByteBufCodecs.BOOL, HorizonLockPayload::locked,
            ByteBufCodecs.VAR_INT, HorizonLockPayload::seekId,
            ByteBufCodecs.VECTOR3F, HorizonLockPayload::seekPos,
            ByteBufCodecs.FLOAT, HorizonLockPayload::progress,
            HorizonLockPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
