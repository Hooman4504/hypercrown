package com.hooman.wintersmp.betrayal;

import com.hooman.wintersmp.WinterConfig;
import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.events.EventData;
import com.hooman.wintersmp.events.Prizes;
import com.hooman.wintersmp.season.Season;
import com.hooman.wintersmp.team.Team;
import com.hooman.wintersmp.team.TeamChat;
import com.hooman.wintersmp.team.TeamId;
import com.hooman.wintersmp.team.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Betrayal windows: about an hour every two weeks (announced a day ahead), when players may switch teams.
 * <ul>
 * <li>{@code /defect} moves you to the other team at once. Everyone is told; players who defect to the same team
 * within ten seconds of each other are told of together. You keep what you carry, lose the old team's stash and chat at
 * once, are marked a turncoat for a day (on the tablet and in the tab list), and can't defect in the next window. A
 * leader can't defect.
 * <li>{@code /offer <player> <diamonds>}: a leader sets diamonds aside from their stash for a player on the other team,
 * paid if they defect this window and put back if not.
 * <li>{@code /exile <player>}: a leader puts one member a window off the team. They may join the other team
 * ({@code /defect}) in that window, without being marked; otherwise they stay teamless (no stash, chat or event prizes).
 * </ul>
 * Killing a teammate is never betrayal. Windows open on their own during a season, every {@code everyDays} days at
 * {@code hour}, and operators can open, close or move them.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class Betrayal {
    private Betrayal() {}

    private static final long GROUP_MS = 10_000;
    /** Defections not yet told of, by the team they went to: names, and when the last came. */
    private record Pending(List<Component> names, long last) {}
    private static final Map<TeamId, Pending> PENDING = new LinkedHashMap<>();

    public static boolean open(MinecraftServer server) {
        return EventData.get(server).windowOpen;
    }

    // ------------------------------------------------------------------ windows

    /** The next window after this time, at the set hour, {@code days} on. */
    public static long nextAt(long from, int days) {
        ZonedDateTime at = Instant.ofEpochMilli(from).atZone(ZoneId.systemDefault()).plusDays(days)
                .withHour(WinterConfig.BETRAYAL_HOUR.get()).withMinute(0).withSecond(0).withNano(0);
        return at.toInstant().toEpochMilli();
    }

    /** Sets the next window (it opens on its own then). */
    public static void schedule(MinecraftServer server, long start) {
        EventData data = EventData.get(server);
        data.windowStart = start;
        data.windowEnd = start + WinterConfig.BETRAYAL_MINUTES.get() * 60_000L;
        data.windowWarned = false;
        data.setDirty();
    }

    /** Opens a window now, for {@code minutes}. */
    public static void openNow(MinecraftServer server, long now, int minutes) {
        EventData data = EventData.get(server);
        data.windowStart = now;
        data.windowEnd = now + minutes * 60_000L;
        data.windowWarned = true;
        openWindow(server);
    }

    private static void openWindow(MinecraftServer server) {
        EventData data = EventData.get(server);
        data.windowOpen = true;
        data.windowNumber++;
        data.exiled.clear();
        data.setDirty();
        Prizes.announce(server, Component.translatable("message.wintersmp.window_open",
                Season.left(data.windowEnd - System.currentTimeMillis())).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
    }

    /** Closes the window: offers not taken go back to their stashes; the next is set (during a season, automatically). */
    public static void close(MinecraftServer server, long now) {
        EventData data = EventData.get(server);
        if (!data.windowOpen) return;
        flush(server, Long.MAX_VALUE);
        data.windowOpen = false;
        WinterData teams = WinterData.get(server);
        data.offers.forEach((id, offer) -> giveBack(teams.team(offer.team()), offer.diamonds()));
        data.offers.clear();
        data.exiled.clear();
        if (WinterConfig.BETRAYAL_AUTO.get() && Season.running(server)) schedule(server, nextAt(data.windowStart, WinterConfig.BETRAYAL_EVERY_DAYS.get()));
        else data.windowStart = data.windowEnd = 0;
        data.setDirty();
        Prizes.announce(server, Component.translatable("message.wintersmp.window_closed").withStyle(ChatFormatting.DARK_RED));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 != 5) return;
        tick(server, System.currentTimeMillis());
    }

    public static void tick(MinecraftServer server, long now) {
        EventData data = EventData.get(server);
        flush(server, now);
        // Turncoats' marks run out.
        if (data.turncoats.values().removeIf(t -> t.until() <= now)) {
            data.setDirty();
            refreshNames(server);
        }
        if (data.windowOpen) {
            if (now >= data.windowEnd) close(server, now);
            return;
        }
        if (data.windowStart == 0) {
            long season = WinterData.get(server).seasonStart;
            if (WinterConfig.BETRAYAL_AUTO.get() && season > 0) schedule(server, nextAt(season, WinterConfig.BETRAYAL_EVERY_DAYS.get()));
            return;
        }
        long warn = WinterConfig.BETRAYAL_WARN_HOURS.get() * 3_600_000L;
        if (!data.windowWarned && now >= data.windowStart - warn && now < data.windowStart) {
            data.windowWarned = true;
            data.setDirty();
            Prizes.announce(server, Component.translatable("message.wintersmp.window_soon", Season.left(data.windowStart - now),
                    Season.left(data.windowEnd - data.windowStart)).withStyle(ChatFormatting.DARK_RED));
        }
        if (now >= data.windowStart && now < data.windowEnd) openWindow(server);
        else if (now >= data.windowEnd) schedule(server, nextAt(data.windowStart, WinterConfig.BETRAYAL_EVERY_DAYS.get())); // missed while down
    }

    // ------------------------------------------------------------------ defecting

    /** {@code /defect}: null if done, or why not. */
    public static @Nullable Component defect(ServerPlayer player) {
        if (com.hooman.wintersmp.honored.DivineRules.independent(player.server,player.getUUID()))
            return Component.translatable("divine.wintersmp.independent");
        MinecraftServer server = player.server;
        EventData data = EventData.get(server);
        if (!data.windowOpen) return Component.translatable("message.wintersmp.window_shut");
        WinterData teams = WinterData.get(server);
        UUID id = player.getUUID();
        TeamId exiledFrom = data.exiled.get(id);
        Team from = teams.teamOf(id);
        if (from == null && exiledFrom == null) return Component.translatable("message.wintersmp.defect_no_team");
        if (from != null && id.equals(from.leader)) return Component.translatable("message.wintersmp.defect_leader");
        Integer last = data.defectedIn.get(id);
        if (from != null && last != null && last == data.windowNumber) return Component.translatable("message.wintersmp.defect_twice");
        if (from != null && last != null && last == data.windowNumber - 1) return Component.translatable("message.wintersmp.defect_again");
        Team to = teams.team(from != null ? from.id.other() : exiledFrom.other());
        String name = player.getGameProfile().getName();
        Teams.assign(server, id, name, to.id);
        data.exiled.remove(id);
        TeamChat.setTeamMode(player, false);
        if (from != null && player.containerMenu instanceof ChestMenu menu && menu.getContainer() == from.stash) player.closeContainer();
        EventData.Offer offer = data.offers.remove(id);
        int paid = 0;
        if (offer != null) {
            if (offer.team() == to.id) {
                paid = offer.diamonds();
                for (int left = paid; left > 0; left -= 64) Prizes.give(player, new ItemStack(Items.DIAMOND, Math.min(64, left)));
            } else giveBack(teams.team(offer.team()), offer.diamonds());
        }
        if (from != null) {
            data.defectedIn.put(id, data.windowNumber);
            data.turncoats.put(id, new EventData.Turncoat(name, from.id, to.id, System.currentTimeMillis() + WinterConfig.TURNCOAT_HOURS.get() * 3_600_000L));
            PENDING.merge(to.id, new Pending(new ArrayList<>(List.of(player.getDisplayName())), System.currentTimeMillis()),
                    (a, b) -> { a.names().addAll(b.names()); return new Pending(a.names(), b.last()); });
        } else {
            Prizes.announce(server, Component.translatable("message.wintersmp.exile_joins", player.getDisplayName(), teams.team(exiledFrom).label(), to.label())
                    .withStyle(ChatFormatting.DARK_RED));
        }
        data.setDirty();
        refreshNames(server);
        player.sendSystemMessage(paid > 0 ? Component.translatable("message.wintersmp.defected_paid", to.label(), paid).withStyle(ChatFormatting.GOLD)
                : Component.translatable("message.wintersmp.defected", to.label()).withStyle(ChatFormatting.GOLD));
        return null;
    }

    /** Tells everyone of defections, a group at a time once ten seconds pass without another to the same team. */
    private static void flush(MinecraftServer server, long now) {
        if (PENDING.isEmpty()) return;
        WinterData teams = WinterData.get(server);
        for (var it = PENDING.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (now - e.getValue().last() < GROUP_MS) continue;
            it.remove();
            List<Component> names = e.getValue().names();
            MutableComponent who = Component.empty();
            for (int i = 0; i < names.size(); i++) {
                if (i > 0) who.append(i == names.size() - 1 ? Component.translatable("message.wintersmp.and") : Component.literal(", "));
                who.append(names.get(i));
            }
            Team to = teams.team(e.getKey());
            Prizes.announce(server, Component.translatable(names.size() == 1 ? "message.wintersmp.defection" : "message.wintersmp.defection_group",
                    who, teams.team(to.id.other()).label(), to.label()).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        }
    }

    // ------------------------------------------------------------------ offers and exiles

    /** {@code /offer}: a leader sets diamonds aside for a player on the other team (0 takes the offer back). */
    public static @Nullable Component offer(ServerPlayer leader, UUID target, String targetName, int diamonds) {
        MinecraftServer server = leader.server;
        EventData data = EventData.get(server);
        if (!data.windowOpen) return Component.translatable("message.wintersmp.window_shut");
        WinterData teams = WinterData.get(server);
        Team team = teams.ledBy(leader.getUUID());
        if (team == null) return Component.translatable("message.wintersmp.not_leader");
        Team theirs = teams.teamOf(target);
        if (theirs == null || theirs == team) return Component.translatable("message.wintersmp.offer_not_other", targetName);
        EventData.Offer before = data.offers.remove(target);
        if (before != null) giveBack(teams.team(before.team()), before.diamonds());
        if (diamonds > 0) {
            int have = team.stash.countItem(Items.DIAMOND);
            if (have < diamonds) {
                if (before != null) { takeFrom(teams.team(before.team()), before.diamonds()); data.offers.put(target, before); }
                return Component.translatable("message.wintersmp.offer_short", diamonds, have);
            }
            takeFrom(team, diamonds);
            data.offers.put(target, new EventData.Offer(team.id, diamonds));
            ServerPlayer them = server.getPlayerList().getPlayer(target);
            if (them != null) them.sendSystemMessage(Component.translatable("message.wintersmp.offered", team.label(), diamonds).withStyle(ChatFormatting.GOLD));
        }
        data.setDirty();
        leader.sendSystemMessage(Component.translatable(diamonds > 0 ? "message.wintersmp.offer_made" : "message.wintersmp.offer_withdrawn", targetName, diamonds)
                .withStyle(ChatFormatting.GRAY));
        return null;
    }

    /** {@code /exile}: one member a window, off the team. */
    public static @Nullable Component exile(ServerPlayer leader, UUID target, String targetName) {
        MinecraftServer server = leader.server;
        EventData data = EventData.get(server);
        if (!data.windowOpen) return Component.translatable("message.wintersmp.window_shut");
        WinterData teams = WinterData.get(server);
        Team team = teams.ledBy(leader.getUUID());
        if (team == null) return Component.translatable("message.wintersmp.not_leader");
        if (!team.has(target) || target.equals(team.leader)) return Component.translatable("message.wintersmp.exile_not_member", targetName);
        Integer last = data.exiledIn.get(team.id);
        if (last != null && last == data.windowNumber) return Component.translatable("message.wintersmp.exile_used");
        String name = team.members.getOrDefault(target, targetName);
        Teams.assign(server, target, name, null);
        data.exiledIn.put(team.id, data.windowNumber);
        data.exiled.put(target, team.id);
        data.setDirty();
        ServerPlayer them = server.getPlayerList().getPlayer(target);
        if (them != null) {
            TeamChat.setTeamMode(them, false);
            if (them.containerMenu instanceof ChestMenu menu && menu.getContainer() == team.stash) them.closeContainer();
        }
        Prizes.announce(server, Component.translatable("message.wintersmp.exiled", name, team.label(), teams.team(team.id.other()).label())
                .withStyle(ChatFormatting.DARK_RED));
        return null;
    }

    private static void takeFrom(Team team, int diamonds) {
        for (int i = 0; i < team.stash.getContainerSize() && diamonds > 0; i++) {
            ItemStack stack = team.stash.getItem(i);
            if (!stack.is(Items.DIAMOND)) continue;
            int take = Math.min(diamonds, stack.getCount());
            stack.shrink(take);
            diamonds -= take;
            team.stash.setChanged();
        }
    }

    /** Puts diamonds back in a stash (any that don't fit, a full stash, are lost). */
    private static void giveBack(Team team, int diamonds) {
        while (diamonds > 0) {
            int n = Math.min(64, diamonds);
            ItemStack rest = team.stash.addItem(new ItemStack(Items.DIAMOND, n));
            diamonds -= n - rest.getCount();
            if (!rest.isEmpty()) return;
        }
    }

    // ------------------------------------------------------------------ turncoats in the tab list

    public static boolean turncoat(MinecraftServer server, UUID player) {
        EventData.Turncoat t = EventData.get(server).turncoats.get(player);
        return t != null && t.until() > System.currentTimeMillis();
    }

    private static void refreshNames(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) player.refreshTabListName();
    }

    @SubscribeEvent
    public static void onTabName(PlayerEvent.TabListNameFormat event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !turncoat(player.server, player.getUUID())) return;
        Component base = event.getDisplayName() != null ? event.getDisplayName()
                : net.minecraft.world.scores.PlayerTeam.formatNameForTeam(player.getTeam(), player.getName());
        event.setDisplayName(Component.empty().append(base).append(Component.literal(" ⚑").withStyle(ChatFormatting.DARK_RED)));
    }
}
