package com.hooman.wintersmp.network;

import com.hooman.wintersmp.auction.Auction;
import com.hooman.wintersmp.combat.CombatLog;
import com.hooman.wintersmp.fairplay.FairPlay;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Payload registration and the server's handlers. Client handlers are in {@code client/WinterClient}. */
public final class WinterNetwork {
    private WinterNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("7");
        r.playToClient(CrownRemark.TYPE,CrownRemark.CODEC,(p,ctx)->ctx.enqueueWork(() ->
                com.hooman.wintersmp.client.WinterClient.crownRemark(p.text())));
        r.playToClient(GiftView.TYPE, GiftView.CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.wintersmp.client.GiftScreen.show(p)));
        r.configurationToClient(ModListRequestPayload.TYPE, ModListRequestPayload.STREAM_CODEC, (p, ctx) -> ctx.reply(ModListPayload.ofThisGame()));
        r.configurationToServer(ModListPayload.TYPE, ModListPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> FairPlay.received(p, ctx)));
        r.playToServer(CameraLeftPayload.TYPE, CameraLeftPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) FairPlay.cameraLeft(player, p.blocks(), p.with());
        }));
        r.playToClient(DivineGuide.TYPE, DivineGuide.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.hooman.wintersmp.client.DivinePowers.receive(p)));
        r.playToClient(DivineSay.TYPE, DivineSay.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.hooman.wintersmp.client.DivineVoice.receive(p)));
        r.playToClient(VowPayload.TYPE, VowPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.hooman.wintersmp.client.VowScene.receive(p)));
        r.playToClient(DivineFx.TYPE, DivineFx.CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.wintersmp.client.DivineEffects.receive(p)));
        r.playToClient(DivineStatus.TYPE, DivineStatus.CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.wintersmp.client.DivineHud.receive(p)));
        r.playToServer(AratixMove.TYPE, AratixMove.CODEC, (move, ctx) -> ctx.enqueueWork(() -> {
            if(ctx.player() instanceof ServerPlayer player)
                com.hooman.wintersmp.honored.Aratix.cast(player,move.dash());
        }));
        r.playToServer(DivineMove.TYPE, DivineMove.CODEC, (move, ctx) -> ctx.enqueueWork(() -> {
            if(!(ctx.player() instanceof ServerPlayer p)) return;
            if(!move.parry()) com.hooman.wintersmp.honored.DivineMoves.strikeWard(p);
            else if(p.isShiftKeyDown())
                com.hooman.wintersmp.honored.DivineMoves.cast(p,true);
        }));
        r.playToClient(JournalPage.TYPE, JournalPage.CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.wintersmp.client.JournalScreen.show(p)));
        r.playToServer(JournalAction.TYPE, JournalAction.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player)
                com.hooman.wintersmp.honored.Journal.act(player,p.action());
        }));
        r.playToClient(ManifestPayload.TYPE, ManifestPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.wintersmp.client.DivineScene.receive(p)));
        r.playToClient(CombatStatePayload.TYPE, CombatStatePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.wintersmp.client.WinterClient.combat(p)));
        r.playToClient(AuctionStatePayload.TYPE, AuctionStatePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                com.hooman.wintersmp.client.WinterClient.auction(p)));
        r.playToClient(OpenAuctionPayload.TYPE, OpenAuctionPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(
                com.hooman.wintersmp.client.WinterClient::openAuction));
        r.playToServer(LeavingPayload.TYPE, LeavingPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) CombatLog.announced(player);
        }));
        r.playToServer(CrashNotePayload.TYPE, CrashNotePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) CombatLog.crashed(player, p.crashedAt());
        }));
        r.playToServer(AuctionActionPayload.TYPE, AuctionActionPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            if(com.hooman.wintersmp.auction.CourtSession.active()) return;
            Component why;
            if (p.bid()) why = Auction.screenBid(player.getServer(), player.getUUID(), p.who(), p.amount());
            else if (com.hooman.wintersmp.WinterData.get(player.getServer()).ledBy(player.getUUID()) != null || player.hasPermissions(2))
                why = Auction.putUp(player.getServer(), p.who());
            else why = Component.translatable("message.wintersmp.auction_not_leader");
            if (why != null) player.displayClientMessage(why.copy().withStyle(ChatFormatting.RED), true);
        }));
    }
}
