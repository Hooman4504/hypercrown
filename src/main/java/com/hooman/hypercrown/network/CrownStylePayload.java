package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.crown.CrownStyle;
import com.hooman.hypercrown.registry.ModRegistries;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Client -> server: how the player wants the Hypercrown they are wearing to look (from the Crown Atelier). The server
 * forces every field into range and writes only the crown's style, so nothing a client sends can change what the
 * crown does.
 */
public record CrownStylePayload(CrownStyle style) implements CustomPacketPayload {
    public static final Type<CrownStylePayload> TYPE = new Type<>(HypercrownMod.id("crown_style"));
    public static final StreamCodec<ByteBuf, CrownStylePayload> STREAM_CODEC = CrownStyle.STREAM_CODEC.map(CrownStylePayload::new, CrownStylePayload::style);

    /** Sets the style of the Hypercrown the player is wearing. Does nothing if they aren't wearing one. */
    public static void apply(ServerPlayer player, CrownStyle style) {
        if (!CrownHelper.isHypercrown(player)) return;
        ItemStack crown = CrownHelper.wornCrown(player);
        CrownStyle clean = style.sanitized();
        if (clean.equals(CrownStyle.DEFAULT)) crown.remove(ModRegistries.CROWN_STYLE.get());
        else crown.set(ModRegistries.CROWN_STYLE.get(), clean);
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
