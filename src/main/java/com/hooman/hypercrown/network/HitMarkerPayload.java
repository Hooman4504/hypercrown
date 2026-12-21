package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> a shooter: something they hit with a gun took damage, or died of it. Drawn as a hit marker on the crosshair. */
public record HitMarkerPayload(boolean kill) implements CustomPacketPayload {
    public static final Type<HitMarkerPayload> TYPE = new Type<>(HypercrownMod.id("hit_marker"));
    public static final StreamCodec<ByteBuf, HitMarkerPayload> STREAM_CODEC = ByteBufCodecs.BOOL.map(HitMarkerPayload::new, HitMarkerPayload::kill);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
