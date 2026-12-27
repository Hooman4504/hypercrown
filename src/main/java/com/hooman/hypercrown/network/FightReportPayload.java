package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: a fight report ({@code bot.FightReport}, as NBT), to open on the report screen. */
public record FightReportPayload(CompoundTag report) implements CustomPacketPayload {
    public static final Type<FightReportPayload> TYPE = new Type<>(HypercrownMod.id("fight_report"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FightReportPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.COMPOUND_TAG, FightReportPayload::report,
            FightReportPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
