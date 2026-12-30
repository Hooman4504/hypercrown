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
        e.getDispatcher().register(literal("honored")
                .executes(c -> status(c.getSource().getPlayerOrException()))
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
                .then(literal("abandon").executes(c -> reply(c.getSource(),null,"abandon_confirm"))
                        .then(literal("confirm").executes(c -> {
                            var p=c.getSource().getPlayerOrException();
                            var d=DivineData.get(p.server);
                            return reply(c.getSource(),d.quests.containsKey(p.getUUID()) && Trials.release(p.server,d,false) ? null : "closed",null);
                        })))
                .then(literal("join").then(argument("team",com.mojang.brigadier.arguments.StringArgumentType.word())
                        .suggests((c,b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                java.util.Arrays.stream(com.hooman.wintersmp.team.TeamId.values()).map(com.hooman.wintersmp.team.TeamId::id),b))
                        .executes(c -> {
                            var p=c.getSource().getPlayerOrException();
                            return reply(c.getSource(),Aftermath.join(p,com.hooman.wintersmp.team.TeamId.byId(
                                    com.mojang.brigadier.arguments.StringArgumentType.getString(c,"team")),DivineData.get(p.server)),null);
                        })))
                .then(literal("keep").executes(c -> {
                    var p=c.getSource().getPlayerOrException();
                    return reply(c.getSource(),Aftermath.openKeepsake(p,DivineData.get(p.server)),null);
                }))
                .then(literal("leave").executes(c -> {
                    var p=c.getSource().getPlayerOrException();
                    var d=DivineData.get(p.server);
                    if (!p.getUUID().equals(d.fighter)) return 0;
                    DivineArena.reset(p.server,d,true);
                    return 1;
                })));
        e.getDispatcher().register(literal("winter").requires(s -> s.hasPermission(2))
                .then(literal("ruin").executes(c -> reply(c.getSource(),null,"ruin.confirm"))
                        .then(literal("confirm").executes(c -> reply(c.getSource(),AltarRuin.build(c.getSource().getServer().overworld()),"ruin.built"))))
                .then(literal("honored")
                        .then(literal("shrine").then(argument("pos",BlockPosArgument.blockPos()).executes(c -> {
                            var s=c.getSource();
                            var d=DivineData.get(s.getServer());
                            BlockPos pos=BlockPosArgument.getLoadedBlockPos(c,"pos");
                            if (s.getLevel().dimension()!=Level.OVERWORLD || d.fighter!=null ||
                                    !s.getLevel().getBlockState(pos).isSolidRender(s.getLevel(),pos) ||
                                    !s.getLevel().isEmptyBlock(pos.above()) || !s.getLevel().isEmptyBlock(pos.above(2)))
                                return reply(s,"bad_site",null);
                            d.shrine=pos.immutable();
                            d.setDirty();
                            return reply(s,null,"site");
                        })))
                        .then(literal("awaken").executes(c -> {
                            var s=c.getSource();
                            return reply(s,hurry(s.getPlayerOrException(),DivineData.get(s.getServer())),"hurried");
                        }))
                        .then(literal("nextday").executes(c -> {
                            var s=c.getSource();
                            return reply(s,Trials.skipWait(DivineData.get(s.getServer())),"skipped");
                        }))
                        .then(literal("end").executes(c -> {
                            var s=c.getSource();
                            return reply(s,Aftermath.callOff(s.getServer(),DivineData.get(s.getServer())) ? null : "no_hunt",null);
                        }))
                        .then(literal("release").executes(c -> {
                            var s=c.getSource();
                            return reply(s,Trials.release(s.getServer(),DivineData.get(s.getServer()),true) ? null : "inactive_trials","released_by");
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
        if (d.phase==Phase.HUNT) p.sendSystemMessage(msg("remaining",Math.max(0,(d.until-System.currentTimeMillis()+59999)/60000),(d.playLeft()+59999)/60000));
        if (q==null && d.phase==Phase.HUNT) return 1;
        if (q==null) p.sendSystemMessage(msg("closed")); // Whether they could answer is for the star to say.
        else if (d.phase==Phase.HUNT) p.sendSystemMessage(msg("pulse", DivineRules.radius(d),DivineRules.cooldown(d)));
        else {
            if (d.phase==Phase.READY) p.sendSystemMessage(msg("packing",Math.max(0,(d.packingUntil-System.currentTimeMillis()+59999)/60000)));
            else if (d.phase==Phase.CEREMONY) p.sendSystemMessage(msg("gather",Math.max(0,(Manifestation.GATHER-d.tick+19)/20)));
            else p.sendSystemMessage(Trials.rested(q) ? msg("trial",q.trials) : msg("tomorrow"));
            if (q.explored && q.trials==1) p.sendSystemMessage(msg("found"));
        }
        return 1;
    }
}
