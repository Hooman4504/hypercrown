package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What only this player sees: how brightly the star over the shrine shines (0 for not at all), and whether the Divine Powers are with them,
 * or else watch them from afar.
 */
public record DivineGuide(BlockPos shrine, float light, boolean powers, boolean watching) implements CustomPacketPayload {
    public static final DivineGuide NONE=new DivineGuide(BlockPos.ZERO,0,false,false);
    public static final Type<DivineGuide> TYPE=new Type<>(WinterSmp.id("divine_guide"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DivineGuide> CODEC=StreamCodec.composite(
            BlockPos.STREAM_CODEC, DivineGuide::shrine, ByteBufCodecs.FLOAT, DivineGuide::light,
            ByteBufCodecs.BOOL, DivineGuide::powers, ByteBufCodecs.BOOL, DivineGuide::watching, DivineGuide::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
