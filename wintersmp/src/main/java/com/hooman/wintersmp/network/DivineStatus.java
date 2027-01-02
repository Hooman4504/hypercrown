package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Remaining ticks for two independent charges and one secondary ability. */
public record DivineStatus(int firstTicks, int secondTicks, int wardTicks, boolean crimson) implements CustomPacketPayload {
    public static final Type<DivineStatus> TYPE = new Type<>(WinterSmp.id("divine_status"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DivineStatus> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DivineStatus::firstTicks,
            ByteBufCodecs.VAR_INT, DivineStatus::secondTicks,
            ByteBufCodecs.VAR_INT, DivineStatus::wardTicks,
            ByteBufCodecs.BOOL, DivineStatus::crimson, DivineStatus::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void send(ServerPlayer p, int firstTicks, int secondTicks, int wardTicks) {
        PacketDistributor.sendToPlayer(p, new DivineStatus(firstTicks, secondTicks, wardTicks, false));
    }
}
