package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: the combat timer and the lunge cooldown, ticks left and their full lengths. */
public record CombatStatePayload(int combat, int combatTotal, int lunge, int lungeTotal) implements CustomPacketPayload {
    public static final Type<CombatStatePayload> TYPE = new Type<>(WinterSmp.id("combat_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CombatStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CombatStatePayload::combat, ByteBufCodecs.VAR_INT, CombatStatePayload::combatTotal,
            ByteBufCodecs.VAR_INT, CombatStatePayload::lunge, ByteBufCodecs.VAR_INT, CombatStatePayload::lungeTotal,
            CombatStatePayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
