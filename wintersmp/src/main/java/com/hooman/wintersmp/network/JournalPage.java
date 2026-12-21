package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record JournalPage(int stage,String title,String note,String tasks,String route,int action) implements CustomPacketPayload {
    public static final Type<JournalPage> TYPE = new Type<>(WinterSmp.id("journalpage"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JournalPage> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, JournalPage::stage,
            ByteBufCodecs.STRING_UTF8, JournalPage::title,
            ByteBufCodecs.STRING_UTF8, JournalPage::note,
            ByteBufCodecs.STRING_UTF8, JournalPage::tasks,
            ByteBufCodecs.STRING_UTF8, JournalPage::route,
            ByteBufCodecs.INT, JournalPage::action,
            JournalPage::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
