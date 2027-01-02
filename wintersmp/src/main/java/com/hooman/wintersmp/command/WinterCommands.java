package com.hooman.wintersmp.command;

import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.auction.Auction;
import com.hooman.wintersmp.combat.CombatLog;
import com.hooman.wintersmp.fairplay.FairPlay;
import com.hooman.wintersmp.network.OpenAuctionPayload;
import com.hooman.wintersmp.season.Season;
import com.hooman.wintersmp.team.Team;
import com.hooman.wintersmp.team.TeamId;
import com.hooman.wintersmp.team.Teams;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ColorArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Commands. For operators: {@code /winter team|auction|season ...} and {@code /combatlog}. For everyone: {@code /auction}
 * (its screen), {@code /bid <amount>} (leaders) and {@code /tc} (team chat, in {@code TeamChat}).
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class WinterCommands {
    private WinterCommands() {}

    private static final SuggestionProvider<CommandSourceStack> TEAMS = (ctx, b) ->
            SharedSuggestionProvider.suggest(Arrays.stream(TeamId.values()).map(TeamId::id), b);

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("winter").requires(s -> s.hasPermission(2))
                .then(Commands.literal("team")
                        .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
                        .then(Commands.literal("join").then(Commands.argument("players", GameProfileArgument.gameProfile())
                                .then(teamArg().executes(ctx -> join(ctx, team(ctx))))))
                        .then(Commands.literal("remove").then(Commands.argument("players", GameProfileArgument.gameProfile())
                                .executes(ctx -> join(ctx, null))))
                        .then(Commands.literal("leader").then(teamArg().then(Commands.argument("player", GameProfileArgument.gameProfile())
                                .executes(WinterCommands::leader))))
                        .then(Commands.literal("name").then(teamArg().then(Commands.argument("name", StringArgumentType.string())
                                .executes(ctx -> rename(ctx, StringArgumentType.getString(ctx, "name"))))))
                        .then(Commands.literal("color").then(teamArg().then(Commands.argument("color", ColorArgument.color())
                                .executes(WinterCommands::recolor)))))
                .then(Commands.literal("auction")
                        .then(Commands.literal("distribute").executes(ctx -> {
                            if(Auction.isOpen() || !com.hooman.wintersmp.auction.CrownHandoff.begin(ctx.getSource().getServer())) {
                                ctx.getSource().sendFailure(Component.literal("Close the auction first, or check whether the handout has already started."));
                                return 0;
                            }
                            return 1;
                        }))
                        .then(Commands.literal("value").then(Commands.argument("players", GameProfileArgument.gameProfile())
                                .then(Commands.argument("value", IntegerArgumentType.integer(0)).executes(WinterCommands::value))))
                        .then(Commands.literal("unlist").then(Commands.argument("players", GameProfileArgument.gameProfile())
                                .executes(WinterCommands::unlist)))
                        .then(Commands.literal("budget").then(teamArg().then(Commands.argument("budget", IntegerArgumentType.integer(0))
                                .executes(WinterCommands::budget))))
                        .then(Commands.literal("open").executes(ctx -> report(ctx.getSource(), Auction.open(ctx.getSource().getServer()))))
                        .then(Commands.literal("close").executes(ctx -> { Auction.close(ctx.getSource().getServer()); return 1; }))
                        .then(Commands.literal("put").then(Commands.argument("player", GameProfileArgument.gameProfile())
                                .executes(ctx -> report(ctx.getSource(), Auction.putUp(ctx.getSource().getServer(), one(ctx, "player").getId())))))
                        .then(Commands.literal("hammer").executes(ctx -> { Auction.hammer(ctx.getSource().getServer()); return 1; }))
                        .then(Commands.literal("cancel").executes(ctx -> { Auction.cancel(ctx.getSource().getServer()); return 1; })))
                .then(Commands.literal("season")
                        .then(Commands.literal("start").executes(ctx -> seasonStart(ctx.getSource())))
                        .then(Commands.literal("stop").executes(ctx -> { Season.stop(ctx.getSource().getServer()); return say(ctx.getSource(), "message.wintersmp.season_stopped"); }))
                        .then(Commands.literal("status").executes(ctx -> seasonStatus(ctx.getSource())))
                        .then(Commands.literal("nether").then(Commands.argument("day", IntegerArgumentType.integer(1, 365))
                                .executes(ctx -> seasonDay(ctx, true))))
                        .then(Commands.literal("end").then(Commands.argument("day", IntegerArgumentType.integer(1, 365))
                                .executes(ctx -> seasonDay(ctx, false))))));
        d.register(Commands.literal("auction").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            Auction.watch(player);
            PacketDistributor.sendToPlayer(player, new OpenAuctionPayload());
            return 1;
        }));
        d.register(Commands.literal("bid").then(Commands.argument("amount", IntegerArgumentType.integer(1)).executes(ctx ->
                report(ctx.getSource(), Auction.bid(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException().getUUID(),
                        IntegerArgumentType.getInteger(ctx, "amount"))))));
        d.register(Commands.literal("combatlog").requires(s -> s.hasPermission(2))
                .executes(ctx -> combatLog(ctx.getSource(), null))
                .then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(ctx -> combatLog(ctx.getSource(), one(ctx, "player")))));
        d.register(Commands.literal("cheatlog").requires(s -> s.hasPermission(2))
                .executes(ctx -> cheatLog(ctx.getSource(), null))
                .then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(ctx -> cheatLog(ctx.getSource(), one(ctx, "player")))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> teamArg() {
        return Commands.argument("team", StringArgumentType.word()).suggests(TEAMS);
    }

    private static TeamId team(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        TeamId id = TeamId.byId(StringArgumentType.getString(ctx, "team"));
        if (id == null) throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.translatable("message.wintersmp.no_such_team")).create();
        return id;
    }

    private static GameProfile one(CommandContext<CommandSourceStack> ctx, String arg) throws CommandSyntaxException {
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, arg);
        return profiles.iterator().next();
    }

    private static int report(CommandSourceStack source, Component why) {
        if (why != null) {
            source.sendFailure(why);
            return 0;
        }
        return 1;
    }

    private static int say(CommandSourceStack source, String key, Object... args) {
        source.sendSuccess(() -> Component.translatable(key, args), true);
        return 1;
    }

    private static int list(CommandSourceStack source) {
        WinterData data = WinterData.get(source.getServer());
        for (Team team : data.teams.values()) {
            source.sendSuccess(() -> Component.translatable("message.wintersmp.team_line", team.label(),
                    team.leader == null ? "-" : team.leaderName, team.budget, String.join(", ", team.members.values())), false);
        }
        int unsold = 0;
        for (WinterData.Pick pick : data.picks.values()) if (!pick.sold()) unsold++;
        int n = unsold;
        source.sendSuccess(() -> Component.translatable("message.wintersmp.team_pool", n, data.picks.size()).withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int join(CommandContext<CommandSourceStack> ctx, TeamId to) throws CommandSyntaxException {
        MinecraftServer server = ctx.getSource().getServer();
        for (GameProfile profile : GameProfileArgument.getGameProfiles(ctx, "players")) {
            if (to != null && com.hooman.wintersmp.honored.DivineRules.independent(server, profile.getId())) {
                ctx.getSource().sendFailure(Component.translatable("divine.wintersmp.independent"));
                continue;
            }
            Teams.assign(server, profile.getId(), profile.getName(), to);
            WinterData.Pick pick = WinterData.get(server).picks.get(profile.getId());
            if (pick != null) { pick.team = to; pick.price = 0; }
            say(ctx.getSource(), to == null ? "message.wintersmp.team_left" : "message.wintersmp.team_joined", profile.getName(),
                    to == null ? "" : WinterData.get(server).team(to).label());
        }
        Auction.changed(server);
        return 1;
    }

    private static int leader(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        TeamId id = team(ctx);
        GameProfile profile = one(ctx, "player");
        MinecraftServer server = ctx.getSource().getServer();
        if (com.hooman.wintersmp.honored.DivineRules.independent(server, profile.getId())) {
            ctx.getSource().sendFailure(Component.translatable("divine.wintersmp.independent"));
            return 0;
        }
        WinterData.get(server).picks.remove(profile.getId()); // leaders aren't up for auction
        Teams.lead(server, profile.getId(), profile.getName(), id);
        Auction.changed(server);
        return say(ctx.getSource(), "message.wintersmp.team_leader", profile.getName(), WinterData.get(server).team(id).label(),
                WinterData.get(server).team(id).budget);
    }

    private static int rename(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        MinecraftServer server = ctx.getSource().getServer();
        Team team = WinterData.get(server).team(team(ctx));
        team.name = name;
        WinterData.get(server).setDirty();
        Teams.sync(server);
        Auction.changed(server);
        return say(ctx.getSource(), "message.wintersmp.team_renamed", team.label());
    }

    private static int recolor(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        MinecraftServer server = ctx.getSource().getServer();
        Team team = WinterData.get(server).team(team(ctx));
        team.color = ColorArgument.getColor(ctx, "color");
        WinterData.get(server).setDirty();
        Teams.sync(server);
        Auction.changed(server);
        return say(ctx.getSource(), "message.wintersmp.team_renamed", team.label());
    }

    private static int value(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        MinecraftServer server = ctx.getSource().getServer();
        WinterData data = WinterData.get(server);
        int value = IntegerArgumentType.getInteger(ctx, "value");
        for (GameProfile profile : GameProfileArgument.getGameProfiles(ctx, "players")) {
            if (data.ledBy(profile.getId()) != null) {
                ctx.getSource().sendFailure(Component.translatable("message.wintersmp.value_leader", profile.getName()));
                continue;
            }
            WinterData.Pick pick = data.picks.get(profile.getId());
            if (pick == null) data.picks.put(profile.getId(), new WinterData.Pick(profile.getName(), value));
            else { pick.value = value; pick.name = profile.getName(); }
            say(ctx.getSource(), "message.wintersmp.value_set", profile.getName(), value);
        }
        data.setDirty();
        Auction.changed(server);
        return 1;
    }

    private static int unlist(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        MinecraftServer server = ctx.getSource().getServer();
        WinterData data = WinterData.get(server);
        for (GameProfile profile : GameProfileArgument.getGameProfiles(ctx, "players")) {
            data.notices.remove(profile.getId());
            if (data.picks.remove(profile.getId()) != null) say(ctx.getSource(), "message.wintersmp.value_removed", profile.getName());
        }
        data.setDirty();
        Auction.changed(server);
        return 1;
    }

    private static int budget(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        MinecraftServer server = ctx.getSource().getServer();
        Team team = WinterData.get(server).team(team(ctx));
        team.budget = IntegerArgumentType.getInteger(ctx, "budget");
        WinterData.get(server).setDirty();
        Auction.changed(server);
        return say(ctx.getSource(), "message.wintersmp.budget_set", team.label(), team.budget);
    }

    private static int seasonStart(CommandSourceStack source) {
        Season.start(source.getServer(), System.currentTimeMillis());
        WinterData data = WinterData.get(source.getServer());
        source.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("message.wintersmp.season_started",
                data.netherDay, data.endDay).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);
        return 1;
    }

    private static int seasonStatus(CommandSourceStack source) {
        List<Component> lines = Season.lines(source.getServer(), System.currentTimeMillis());
        if (lines == null) return say(source, "message.wintersmp.season_none");
        for (Component line : lines) source.sendSuccess(() -> line, false);
        return 1;
    }

    private static int seasonDay(CommandContext<CommandSourceStack> ctx, boolean nether) {
        WinterData data = WinterData.get(ctx.getSource().getServer());
        int day = IntegerArgumentType.getInteger(ctx, "day");
        if (nether) data.netherDay = day; else data.endDay = day;
        data.setDirty();
        return say(ctx.getSource(), nether ? "message.wintersmp.nether_day" : "message.wintersmp.end_day", day);
    }

    private static int cheatLog(CommandSourceStack source, GameProfile who) {
        List<FairPlay.Entry> rows = FairPlay.entries(source.getServer(), who == null ? null : who.getId());
        if (rows.isEmpty()) return say(source, "cheatlog.wintersmp.empty");
        long now = System.currentTimeMillis();
        source.sendSuccess(() -> Component.translatable("cheatlog.wintersmp.header").withStyle(ChatFormatting.GOLD), false);
        for (FairPlay.Entry row : rows) source.sendSuccess(() -> FairPlay.line(row, now), false);
        return rows.size();
    }

    private static int combatLog(CommandSourceStack source, GameProfile who) {
        WinterData data = WinterData.get(source.getServer());
        long now = System.currentTimeMillis();
        List<CombatLog.Entry> rows = new java.util.ArrayList<>();
        for (Map.Entry<UUID, List<CombatLog.Entry>> e : data.combatLog.entrySet()) {
            if (who == null || e.getKey().equals(who.getId())) rows.addAll(e.getValue());
        }
        rows.sort((a, b) -> Long.compare(b.at(), a.at()));
        if (rows.isEmpty()) return say(source, "combatlog.wintersmp.empty");
        source.sendSuccess(() -> Component.translatable("combatlog.wintersmp.header").withStyle(ChatFormatting.GOLD), false);
        for (CombatLog.Entry row : rows.subList(0, Math.min(rows.size(), who == null ? 10 : CombatLog.KEPT))) {
            source.sendSuccess(() -> CombatLog.line(row, now), false);
        }
        return rows.size();
    }
}
