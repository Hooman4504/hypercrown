package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ManifestPayload(UUID host, BlockPos altar, int tick) implements CustomPacketPayload {
    public static final Type<ManifestPayload> TYPE = new Type<>(WinterSmp.id("manifest"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ManifestPayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ManifestPayload::host, BlockPos.STREAM_CODEC, ManifestPayload::altar,
            ByteBufCodecs.INT, ManifestPayload::tick, ManifestPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
