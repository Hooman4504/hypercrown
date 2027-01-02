package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import static net.minecraft.commands.Commands.*;
import static com.hooman.wintersmp.honored.Honored.*;
import static com.hooman.wintersmp.honored.DivineData.*;

@EventBusSubscriber(modid=WinterSmp.MODID)
public final class DivineCommands {
    private DivineCommands() {}

    @SubscribeEvent public static void commands(RegisterCommandsEvent e) {
        Gifts.register(e);
        e.getDispatcher().register(literal("honored")
                .executes(c -> status(c.getSource().getPlayerOrException()))
                .then(literal("give").requires(s -> s.hasPermission(2))
                        .then(argument("player",EntityArgument.player()).executes(c ->
                                testCommand(c.getSource(),EntityArgument.getPlayer(c,"player")))))
                .then(literal("reset").requires(s -> s.hasPermission(2)).executes(c -> testCommand(c.getSource(),null)))
                .then(literal("skip").requires(s -> s.hasPermission(2)).executes(c -> skip(c.getSource())))
                .then(literal("begin").executes(c -> Trials.hasMace(c.getSource().getPlayerOrException()) ? reply(c.getSource(),null,"confirm") : 0)
                        .then(literal("confirm").executes(c -> {
                            var p=c.getSource().getPlayerOrException();
                            if (!Trials.hasMace(p)) return 0;
                            return reply(c.getSource(),Vow.hold(p,DivineData.get(p.server)),"vow.ask");
                        })))
                .then(literal("return").executes(c -> DivineRules.offerReturn(c.getSource().getPlayerOrException())))
                .then(literal("reclaim").executes(c -> DivineRules.reclaim(c.getSource().getPlayerOrException())))
                .then(literal("awaken").executes(c -> {
                    var p=c.getSource().getPlayerOrException();
                    return reply(c.getSource(),start(p, DivineData.get(p.server)),null);
                }))
                .then(literal("offer").executes(c -> {
                    var p=c.getSource().getPlayerOrException();
                    var d=DivineData.get(p.server);
                    String error=Trials.offer(p,d);
                    if ("price".equals(error)) status(p);
                    return reply(c.getSource(),error,null);
                }))
                .then(literal("book").executes(c -> {
                    var p=c.getSource().getPlayerOrException();
                    var d=DivineData.get(p.server);
                    var q=d.quests.get(p.getUUID());
                    if (!p.isAlive() || p.isSpectator() || Vow.by(p,d) || p.containerMenu!=p.inventoryMenu) return 0;
                    boolean ok;
                    if(q==null) {
                        if(!Trials.open(d) || !Trials.hasMace(p) || hasCrown(p) || d.returns.containsKey(p.getUUID())) return 0;
                        ok=QuestBooks.invite(p);
                    } else {
                        if(q.revealAt!=0) return 0;
                        if(!TrialBook.carries(p,q)) q.book=true;
                        TrialBook.deliver(p,d,q);
                        ok=TrialBook.carries(p,q);
                    }
                    p.displayClientMessage(net.minecraft.network.chat.Component.literal(ok?"Check your inventory.":"Free a slot for your book."),true);
                    return ok?1:0;
                }))
                .then(literal("leave").executes(c -> {
                    var p=c.getSource().getPlayerOrException();
                    var d=DivineData.get(p.server);
                    if (!p.getUUID().equals(d.fighter)) return 0;
                    DivineArena.reset(p.server,d,true);
                    return 1;
                })));
        e.getDispatcher().register(literal("winter").requires(s -> s.hasPermission(2))
                .then(literal("honored")
                        .then(literal("skip").executes(c -> skip(c.getSource())))
                        .then(literal("shrine").then(argument("pos",BlockPosArgument.blockPos()).executes(c -> {
                            var s=c.getSource();
                            var d=DivineData.get(s.getServer());
                            var altar=com.hooman.hypercrown.quest.WeaponQuestData.get(s.getServer()).altar();
                            if(altar!=null && s.getServer().overworld().getBlockState(altar.above(22)).is(net.minecraft.world.level.block.Blocks.LODESTONE))
                                return reply(s,"bad_site",null);
                            BlockPos pos=BlockPosArgument.getLoadedBlockPos(c,"pos");
                            if (s.getLevel().dimension()!=Level.OVERWORLD || d.fighter!=null ||
                                    !s.getLevel().getBlockState(pos).isSolidRender(s.getLevel(),pos) ||
                                    !s.getLevel().isEmptyBlock(pos.above()) || !s.getLevel().isEmptyBlock(pos.above(2)))
                                return reply(s,"bad_site",null);
                            d.shrine=pos.immutable();
                            d.setDirty();
                            return reply(s,null,"site");
                        })))
                        .then(literal("return").executes(c -> DivineRules.offerReturn(c.getSource().getPlayerOrException())))
                .then(literal("reclaim").executes(c -> DivineRules.reclaim(c.getSource().getPlayerOrException())))
                .then(literal("awaken").executes(c -> {
                            var s=c.getSource();
                            return reply(s,start(s.getPlayerOrException(),DivineData.get(s.getServer())),null);
                        }))
                        .then(literal("cancel").executes(c -> {
                            var s=c.getSource();
                            var d=DivineData.get(s.getServer());
                            if (d.phase!=Phase.CEREMONY) return reply(s,"inactive",null);
                            cancel(s.getServer(),d);
                            return 1;
                        }))));
    }

    private static int reply(CommandSourceStack source,String error,String ok) {
        if (error!=null) {
            source.sendFailure(Component.translatable("divine.wintersmp."+error));
            return 0;
        }
        if (ok!=null) source.sendSuccess(() -> msg(ok),false);
        return 1;
    }

    private static int status(ServerPlayer p) {
        var d=DivineData.get(p.server);
        var q=d.quests.get(p.getUUID());
        if (d.phase==Phase.HUNT) p.sendSystemMessage(msg("remaining",Math.max(0,(d.until-System.currentTimeMillis()+59999)/60000),(DivineData.MIN_PLAY_MS-d.playedMs+59999)/60000));
        if (q==null && (d.phase==Phase.HUNT || d.phase==Phase.OPEN && !Trials.hasMace(p))) return 1;
        if (q==null) p.sendSystemMessage(msg(d.phase==Phase.OPEN ? "confirm" : "closed"));
        else if (d.phase==Phase.HUNT) {
            p.sendSystemMessage(msg("grapple", DivineMoves.range(d)));
            p.sendSystemMessage(msg("link"));
            p.sendSystemMessage(msg("pulse", DivineRules.radius(d)));
        }
        else {
            if (d.phase==Phase.READY) p.sendSystemMessage(msg("packing",Math.max(0,(d.packingUntil-System.currentTimeMillis()+59999)/60000)));
            else if (d.phase==Phase.CEREMONY) p.sendSystemMessage(msg("gather",Math.max(0,(Manifestation.GATHER-d.tick+19)/20)));
            else p.sendSystemMessage(msg("stage."+q.trials));
            if (q.explored && q.trials==1) p.sendSystemMessage(msg("found"));
        }
        return 1;
    }
    private static int testCommand(CommandSourceStack source,ServerPlayer target) {
        var d=DivineData.get(source.getServer());
        if(target==null) {
            if(!resetTest(source.getServer(),d)) {
                source.sendFailure(Component.literal("No test hunt to reset. Normal quests are protected."));
                return 0;
            }
            source.sendSuccess(() -> Component.literal("Test hunt reset. Kit gear stays and remaining vault contents return as space opens."),true);
        } else {
            if(!giveTest(target,d)) {
                source.sendFailure(Component.literal("Needs an empty quest season and a living non-spectator without the Hypercrown. Use /honored reset for an existing test hunt." ));
                return 0;
            }
            source.sendSuccess(() -> Component.literal("Started a test hunt with the full kit for "+target.getScoreboardName()),true);
        }
        return 1;
    }

    static boolean giveTest(ServerPlayer p,DivineData d) {
        if(!Trials.open(d) || !d.quests.isEmpty() || d.fighter!=null || d.fallen!=null || d.vault!=null
                || !p.isAlive() || p.isSpectator() || hasCrown(p)) return false;
        p.closeContainer();
        var q=new Entry(java.util.UUID.randomUUID(),net.minecraft.world.item.ItemStack.EMPTY);
        q.trials=5;
        d.chosen=p.getUUID();
        d.quests.put(d.chosen,q);
        d.testHunt=true;
        d.phase=Phase.HUNT;
        d.altar=com.hooman.hypercrown.quest.WeaponQuestData.get(p.server).altar();
        if(d.altar==null) d.altar=p.blockPosition();
        d.tick=Manifestation.END;
        d.until=System.currentTimeMillis()+HUNT_MS;
        d.playedMs=d.previousSample=d.refundA=d.refundB=0;
        d.chainReady=d.secondReady=d.wardReady=0;
        d.previousHolder=null;
        d.returnOfferUntil=0;
        d.weakened=d.rearm=d.pendingKey=false;
        d.clearMoves();
        com.hooman.hypercrown.gem.GemActivationHandler.cancel(p);
        d.vault=new ReliquaryItem.Vault(d);
        DivineKit.fill(p,d.vault);
        DivineKit.equip(p,d,Trials.token(q),ReliquaryItem.key(q));
        d.setDirty();
        sync(d,Manifestation.END+100);
        DivineMoves.status(p,d);
        return true;
    }

    static boolean resetTest(net.minecraft.server.MinecraftServer server,DivineData d) {
        if(!d.testHunt || d.phase!=Phase.HUNT) return false;
        var p=server.getPlayerList().getPlayer(d.chosen);
        if(p!=null) p.closeContainer();
        if(d.fallen!=null) d.fallen.clear(d);
        ReliquaryItem.retire(d);
        sync(d,Manifestation.CLEAR);
        d.quests.remove(d.chosen);
        d.testHunt=false;
        d.phase=Phase.OPEN;
        d.chosen=d.previousHolder=null;
        d.tick=d.returnOfferUntil=0;
        d.until=d.playedMs=d.previousSample=d.packingUntil=0;
        d.clearMoves();
        d.setDirty();
        if(p!=null) reconcile(p,d);
        return true;
    }

    private static int skip(net.minecraft.commands.CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p=source.getPlayerOrException();
        var d=DivineData.get(p.server);
        var q=d.quests.get(p.getUUID());
        if(d.phase!=Phase.OPEN || q==null || q.revealAt!=0 || d.quests.size()!=1
                || d.fighter!=null || Trials.gemSlot(p.getInventory(),q)<0) {
            source.sendFailure(Component.literal("Finish the oath first. Skip requires a solo trial outside the arena with Divinitas."));
            return 0;
        }
        q.owed=0;
        q.trials=4;
        Trials.select(p,d,q);
        return 1;
    }
}
