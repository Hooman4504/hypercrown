package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> client, only to the one warping: what their own screen shows of Hyperwarp. {@link #CRACKING}: space starts
 * cracking about them, for {@code ticks}; {@link #STOPPED}: it was called off (or failed); {@link #WARPED}: they are
 * about to be moved, so the cracked picture shatters away to show where they arrive.
 */
public record HyperwarpPayload(byte phase, int ticks) implements CustomPacketPayload {
    public static final byte CRACKING = 0, STOPPED = 1, WARPED = 2;

    public static final Type<HyperwarpPayload> TYPE = new Type<>(HypercrownMod.id("hyperwarp"));
    public static final StreamCodec<ByteBuf, HyperwarpPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, HyperwarpPayload::phase,
            ByteBufCodecs.VAR_INT, HyperwarpPayload::ticks,
            HyperwarpPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
