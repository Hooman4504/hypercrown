package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: the starter gem this player received (a gem ordinal), or -1 if they received none. The screen reveals it. */
public record StarterGemResultPayload(int gem) implements CustomPacketPayload {
    public static final Type<StarterGemResultPayload> TYPE = new Type<>(HypercrownMod.id("starter_gem_result"));
    public static final StreamCodec<ByteBuf, StarterGemResultPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, p -> p.gem() + 1, gem -> new StarterGemResultPayload(gem - 1));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
