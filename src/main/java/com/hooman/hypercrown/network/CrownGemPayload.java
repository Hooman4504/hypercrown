package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.gem.CatastropheGem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * Client -> server: the player switched the Hypercrown they are wearing to another of its gems ({@link #SELECT}) or to its
 * Hyperswap slot ({@link #HYPERSWAP}, the gem unused), or moved one of its gems to another place in its order
 * ({@link #MOVE}, to {@code index}). The server checks that the
 * crown is worn and holds the gem, and writes only which gem is active and the order, never which gems it holds.
 */
public record CrownGemPayload(int action, int gem, int index) implements CustomPacketPayload {
    public static final int SELECT = 0, MOVE = 1, HYPERSWAP = 2;
    public static final Type<CrownGemPayload> TYPE = new Type<>(HypercrownMod.id("crown_gem"));
    public static final StreamCodec<ByteBuf, CrownGemPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CrownGemPayload::action, ByteBufCodecs.VAR_INT, CrownGemPayload::gem,
            ByteBufCodecs.VAR_INT, CrownGemPayload::index, CrownGemPayload::new);

    /** Does what the payload asks to the crown the player is wearing. Returns whether anything changed. */
    public static boolean apply(ServerPlayer player, CrownGemPayload payload) {
        if (!CrownHelper.isHypercrown(player)) return false;
        ItemStack crown = CrownHelper.wornCrown(player);
        if (payload.action() == HYPERSWAP) {
            if (!com.hooman.hypercrown.crown.Hyperswap.installed(crown) || com.hooman.hypercrown.crown.Hyperswap.on(crown)) return false;
            if (com.hooman.hypercrown.ability.Shadowstalk.phased(player)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.hypercrown.shadowstalk.no_switch"), true);
                return false;
            }
            if (!com.hooman.hypercrown.crown.Hyperswap.select(crown)) return false;
            com.hooman.hypercrown.ability.ActiveAbilities.dropBeamCharge(player);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.5f, 1.7f);
            return true;
        }
        if (payload.gem() < 0 || payload.gem() >= CatastropheGem.values().length) return false;
        CatastropheGem gem = CatastropheGem.values()[payload.gem()];
        if (!CrownGems.has(crown, gem)) return false;
        return switch (payload.action()) {
            case SELECT -> {
                CrownGems.Socketed before = CrownGems.active(crown);
                if (before != null && before.gem() == gem && !com.hooman.hypercrown.crown.Hyperswap.on(crown)) yield false;
                // In the shadows the crown stays on the gem that put them there (its key brings them out).
                if (com.hooman.hypercrown.ability.Shadowstalk.phased(player)) {
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.hypercrown.shadowstalk.no_switch"), true);
                    yield false;
                }
                CrownGems.select(crown, gem);
                // Switching lets go of a beam being charged on the gem it leaves.
                com.hooman.hypercrown.ability.ActiveAbilities.dropBeamCharge(player);
                player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.5f,
                        1.1f + 0.06f * CrownGems.activeIndex(crown));
                yield true;
            }
            case MOVE -> CrownGems.move(crown, gem, payload.index());
            default -> false;
        };
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
