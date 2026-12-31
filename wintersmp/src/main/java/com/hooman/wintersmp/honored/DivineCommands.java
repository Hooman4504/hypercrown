package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.commands.CommandSourceStack;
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
                .then(literal("begin").executes(c -> Trials.hasMace(c.getSource().getPlayerOrException()) ? reply(c.getSource(),null,"confirm") : 0)
                        .then(literal("confirm").executes(c -> {
                            var p=c.getSource().getPlayerOrException();
                            if (!Trials.hasMace(p)) return 0;
                            return reply(c.getSource(),Trials.begin(p,DivineData.get(p.server)),"stage.0");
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
                .then(literal("leave").executes(c -> {
                    var p=c.getSource().getPlayerOrException();
                    var d=DivineData.get(p.server);
                    if (!p.getUUID().equals(d.fighter)) return 0;
                    DivineArena.reset(p.server,d,true);
                    return 1;
                })));
        e.getDispatcher().register(literal("winter").requires(s -> s.hasPermission(2))
                .then(literal("honored")
                        .then(literal("skip").executes(c -> {
                            var p=c.getSource().getPlayerOrException();
                            var d=DivineData.get(p.server);
                            var q=d.quests.get(p.getUUID());
                            if(d.phase!=Phase.OPEN || q==null || q.revealAt!=0 || d.quests.size()!=1
                                    || d.fighter!=null || Trials.gemSlot(p.getInventory(),q)<0) {
                                c.getSource().sendFailure(Component.literal("Finish the oath first. Skip requires a solo trial outside the arena with Divinitas."));
                                return 0;
                            }
                            q.owed=0;
                            q.trials=4;
                            Trials.select(p,d,q);
                            return 1;
                        }))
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
}
