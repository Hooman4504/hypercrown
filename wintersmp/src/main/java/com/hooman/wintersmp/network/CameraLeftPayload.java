package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: this game's camera has left its player, by this many blocks, and is this thing instead ("mod: Class", or empty). */
public record CameraLeftPayload(float blocks, String with) implements CustomPacketPayload {
    public static final Type<CameraLeftPayload> TYPE = new Type<>(WinterSmp.id("camera_left"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CameraLeftPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, CameraLeftPayload::blocks, ByteBufCodecs.stringUtf8(256), CameraLeftPayload::with, CameraLeftPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
