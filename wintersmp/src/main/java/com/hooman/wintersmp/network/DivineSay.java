package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * The Divine Powers speak to one player: these lines, one after another, starting {@code delay} ticks from now. Or, not
 * {@code spoken}, something without a voice tells them these, each once the one before has been read.
 */
public record DivineSay(int delay, boolean spoken, List<Component> lines) implements CustomPacketPayload {
    public static final Type<DivineSay> TYPE=new Type<>(WinterSmp.id("divine_say"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DivineSay> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DivineSay::delay,
            ByteBufCodecs.BOOL, DivineSay::spoken,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(16)), DivineSay::lines, DivineSay::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
