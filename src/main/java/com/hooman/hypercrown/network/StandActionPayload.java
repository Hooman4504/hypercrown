package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.item.CatastropheGemItem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server -> clients near a player: the stand of the enhanced gem in their offhand acts (see the client's GemStands).
 * Purely visual; nothing a client does with it matters to the game.
 *
 * @param entity the player's entity id
 * @param action {@link #ABILITY} or {@link #ULTIMATE}
 * @param ticks  how long the action lasts (an ultimate's channel)
 */
public record StandActionPayload(int entity, int action, int ticks) implements CustomPacketPayload {
    public static final int ABILITY = 1, ULTIMATE = 2;
    public static final Type<StandActionPayload> TYPE = new Type<>(HypercrownMod.id("stand_action"));
    public static final StreamCodec<ByteBuf, StandActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StandActionPayload::entity, ByteBufCodecs.VAR_INT, StandActionPayload::action,
            ByteBufCodecs.VAR_INT, StandActionPayload::ticks, StandActionPayload::new);

    /**
     * How long a stand acts out its gem's ultimate: the channel and a little after, and for the Tectonic Jade until its
     * last wave has struck.
     */
    public static int ultimateTicks(com.hooman.hypercrown.gem.CatastropheGem gem) {
        int ticks = gem.channelTicks() + 30;
        if (gem == com.hooman.hypercrown.gem.CatastropheGem.TECTONIC_JADE)
            ticks += com.hooman.hypercrown.gem.GemTuning.QUAKE_WAVE_INTERVAL * (com.hooman.hypercrown.gem.GemTuning.QUAKE_WAVES - 1);
        return ticks;
    }

    /** Tells everyone who can see this player that their stand acts, if they hold an enhanced gem in the offhand. */
    public static void send(ServerPlayer player, int action, int ticks) {
        if (!(player.getOffhandItem().getItem() instanceof CatastropheGemItem gem) || !gem.isEnhanced()) return;
        if (com.hooman.hypercrown.ability.CrownHelper.sealsGems(player)) return;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new StandActionPayload(player.getId(), action, Math.max(10, ticks)));
    }

    /** Tells everyone who can see this player that the aura of their Hypercrown's gem acts (a move was used). */
    public static void sendCrown(ServerPlayer player, int action, int ticks) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new StandActionPayload(player.getId(), action, Math.max(10, ticks)));
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
