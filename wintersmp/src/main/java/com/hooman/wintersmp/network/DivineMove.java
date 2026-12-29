package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Only the selected move travels from the client. The server resolves aim and timing. */
public record DivineMove(boolean parry) implements CustomPacketPayload {
    public static final Type<DivineMove> TYPE=new Type<>(WinterSmp.id("divine_move"));
    public static final StreamCodec<RegistryFriendlyByteBuf,DivineMove> CODEC=StreamCodec.composite(
            ByteBufCodecs.BOOL,DivineMove::parry,DivineMove::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
