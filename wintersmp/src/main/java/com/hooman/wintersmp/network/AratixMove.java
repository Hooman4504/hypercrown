package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Only the selected move travels from the client. The server resolves aim and timing. */
public record AratixMove(boolean dash) implements CustomPacketPayload {
    public static final Type<AratixMove> TYPE=new Type<>(WinterSmp.id("aratix_move"));
    public static final StreamCodec<RegistryFriendlyByteBuf,AratixMove> CODEC=StreamCodec.composite(
            ByteBufCodecs.BOOL,AratixMove::dash,AratixMove::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
