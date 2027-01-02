package com.hooman.wintersmp.team;

import com.hooman.wintersmp.WinterConfig;
import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterSmp;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Who is on which team. Each team is mirrored in a vanilla scoreboard team ({@code wintersmp_red}), which is what puts
 * its colour and a "[Red]" tag on members' names over their heads, in the tab list and in chat. Friendly fire stays on:
 * a team is a label, not a rule.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class Teams {
    private Teams() {}

    public static String scoreboardName(TeamId id) {
        return "wintersmp_" + id.id();
    }

    /** Puts a player on a team (or on none), off any other. */
    public static void assign(MinecraftServer server, UUID player, String name, @Nullable TeamId to) {
        if (to != null && com.hooman.wintersmp.honored.DivineRules.independent(server,player)) return;
        WinterData data = WinterData.get(server);
        Team before=data.teamOf(player);
        for (Team team : data.teams.values()) {
            if (team.id != to && team.members.remove(player) != null && player.equals(team.leader)) {
                team.leader = null;
                team.leaderName = "";
            }
        }
        if (to != null) data.team(to).members.put(player, name);
        data.notices.remove(player);
        data.setDirty();
        sync(server);
        if(to!=null && before!=data.team(to) && !com.hooman.wintersmp.auction.CourtSession.active()) {
            var target=server.getPlayerList().getPlayer(player);
            if(target!=null) {
                String line=before==null?"You’re with "+data.team(to).name+". Keep up.":"Changed sides? I’ll remember that.";
                new com.hooman.wintersmp.network.CrownRemark(line).send(target);
            }
        }
    }

    /** Makes a player a team's leader (and a member of it). The budget is set the first time the team has a leader. */
    public static void lead(MinecraftServer server, UUID player, String name, TeamId id) {
        WinterData data = WinterData.get(server);
        if (com.hooman.wintersmp.honored.DivineRules.independent(server,player)) return;
        Team team = data.team(id);
        boolean first = team.leader == null && team.budget == 0;
        assign(server, player, name, id);
        team.leader = player;
        team.leaderName = name;
        if (first) team.budget = WinterConfig.DEFAULT_BUDGET.get();
        data.setDirty();
        sync(server);
    }

    public static @Nullable Team of(ServerPlayer player) {
        return WinterData.get(player.getServer()).teamOf(player.getUUID());
    }

    public static boolean sameTeam(ServerPlayer a, ServerPlayer b) {
        Team team = of(a);
        return team != null && team.has(b.getUUID());
    }

    /** Brings the scoreboard teams in line with Winter SMP's: names, colours and members. */
    public static void sync(MinecraftServer server) {
        WinterData data = WinterData.get(server);
        Scoreboard board = server.getScoreboard();
        for (Team team : data.teams.values()) {
            String key = scoreboardName(team.id);
            PlayerTeam vanilla = board.getPlayerTeam(key);
            if (vanilla == null) vanilla = board.addPlayerTeam(key);
            vanilla.setDisplayName(team.label());
            vanilla.setColor(team.color);
            vanilla.setPlayerPrefix(Component.literal("[" + team.name + "] ").withStyle(team.color));
            vanilla.setAllowFriendlyFire(true);
            for (String member : java.util.List.copyOf(vanilla.getPlayers())) {
                if (!team.members.containsValue(member)) board.removePlayerFromTeam(member, vanilla);
            }
            for (String member : team.members.values()) {
                if (board.getPlayersTeam(member) != vanilla) board.addPlayerToTeam(member, vanilla);
            }
        }
    }

    /** Keeps a member's name up to date (names can change), tells a player drafted while away, and syncs the board. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        MinecraftServer server = player.getServer();
        WinterData data = WinterData.get(server);
        String name = player.getGameProfile().getName();
        Team team = data.teamOf(player.getUUID());
        if (team != null && !name.equals(team.members.get(player.getUUID()))) {
            team.members.put(player.getUUID(), name);
            if (player.getUUID().equals(team.leader)) team.leaderName = name;
            data.setDirty();
        }
        WinterData.Pick entry = data.picks.get(player.getUUID());
        if (entry != null && !name.equals(entry.name)) {
            entry.name = name;
            data.setDirty();
            com.hooman.wintersmp.auction.Auction.changed(server);
        }
        WinterData.Pick drafted = data.notices.remove(player.getUUID());
        if (drafted != null && team != null && drafted.team == team.id) {
            data.setDirty();
            Team to = data.team(drafted.team);
            player.sendSystemMessage(drafted.price > 0
                    ? Component.translatable("message.wintersmp.drafted_away", to.label(), drafted.price).withStyle(ChatFormatting.GOLD)
                    : Component.translatable("message.wintersmp.placed_away", to.label()).withStyle(ChatFormatting.GOLD));
        }
        sync(server);
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        sync(event.getServer());
    }
}
