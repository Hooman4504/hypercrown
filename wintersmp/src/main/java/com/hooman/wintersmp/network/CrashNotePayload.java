package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server, on joining: when the game last crashed (its newest crash report, epoch ms) since it last said. */
public record CrashNotePayload(long crashedAt) implements CustomPacketPayload {
    public static final Type<CrashNotePayload> TYPE = new Type<>(WinterSmp.id("crash_note"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CrashNotePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, CrashNotePayload::crashedAt, CrashNotePayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
