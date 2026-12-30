package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client, before joining: which mods do you have? */
public record ModListRequestPayload() implements CustomPacketPayload {
    public static final Type<ModListRequestPayload> TYPE = new Type<>(WinterSmp.id("mod_list_request"));
    public static final StreamCodec<FriendlyByteBuf, ModListRequestPayload> STREAM_CODEC = StreamCodec.unit(new ModListRequestPayload());

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
