package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.fml.ModList;

import java.util.List;

/** Client -> server, before joining: the mods this game has, by id and name (nothing else is sent). */
public record ModListPayload(List<Entry> mods) implements CustomPacketPayload {
    private static final int MOST = 4096, LONGEST = 256;

    public record Entry(String id, String name) {
        static final StreamCodec<FriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(LONGEST), Entry::id, ByteBufCodecs.stringUtf8(LONGEST), Entry::name, Entry::new);
    }

    public static final Type<ModListPayload> TYPE = new Type<>(WinterSmp.id("mod_list"));
    public static final StreamCodec<FriendlyByteBuf, ModListPayload> STREAM_CODEC = StreamCodec.composite(
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list(MOST)), ModListPayload::mods, ModListPayload::new);

    public static ModListPayload ofThisGame() {
        return new ModListPayload(ModList.get().getMods().stream().limit(MOST)
                .map(mod -> new Entry(cut(mod.getModId()), cut(mod.getDisplayName()))).toList());
    }

    private static String cut(String text) {
        return text.length() > LONGEST ? text.substring(0, LONGEST) : text;
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
