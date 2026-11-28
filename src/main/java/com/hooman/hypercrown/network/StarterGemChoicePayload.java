package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> server: awaken my starter gem; {@code gem} is the pick (PICK mode) or -1 (ROLL: the server picks). Checked on
 * the server. Or {@link #CLOSED}: the choice was put away without one (it no longer keeps them safe).
 */
public record StarterGemChoicePayload(int gem) implements CustomPacketPayload {
    public static final int CLOSED = -2;

    public static final Type<StarterGemChoicePayload> TYPE = new Type<>(HypercrownMod.id("starter_gem_choice"));
    public static final StreamCodec<ByteBuf, StarterGemChoicePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StarterGemChoicePayload::gem, StarterGemChoicePayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
