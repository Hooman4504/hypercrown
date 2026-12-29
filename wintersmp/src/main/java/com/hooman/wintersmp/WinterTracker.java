package com.hooman.wintersmp;

import com.hooman.hypercrown.event.CrownHold;
import com.hooman.hypercrown.event.Trackables;
import com.hooman.hypercrown.network.TrackerPayload;
import com.hooman.wintersmp.events.BigEvents;
import com.hooman.wintersmp.events.Dragon;
import com.hooman.wintersmp.events.EventData;
import com.hooman.wintersmp.events.EventKind;
import com.hooman.wintersmp.mace.MaceKind;
import com.hooman.wintersmp.mace.Maces;
import com.hooman.wintersmp.season.Season;
import com.hooman.wintersmp.team.Team;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Winter SMP's cards on the Tracker Tablet. Team tab: your team (each teammate online roughly where, to the nearest
 * 32 blocks, and on the radar when pinned; those offline as such), turncoats, and the betrayal window. World tab: the
 * season, the big event (king of the hill's ring and the lost vault on the radar) and the opening of the End. Relics
 * tab: the named maces.
 */
public final class WinterTracker {
    private WinterTracker() {}

    private static final int COLOR_SEASON = 0xFFB8E6FF, COLOR_EVENT = 0xFFFFB347, COLOR_END = 0xFFD9A6FF, COLOR_WINDOW = 0xFFE0524F,
            COLOR_MACES = 0xFF9FB8C8;

    public static List<TrackerPayload.Card> cards(ServerPlayer viewer) {
        List<TrackerPayload.Card> cards = new ArrayList<>();
        MinecraftServer server = viewer.getServer();
        long now = System.currentTimeMillis();
        EventData events = EventData.get(server);

        com.hooman.wintersmp.honored.Honored.tracker(server,cards);

        // Your team.
        Team team = WinterData.get(server).teamOf(viewer.getUUID());
        if (team != null) {
            int grid = WinterConfig.TEAMMATE_GRID.get();
            List<Component> lines = new ArrayList<>();
            List<TrackerPayload.Spot> spots = new ArrayList<>();
            for (var member : team.members.entrySet()) {
                UUID id = member.getKey();
                if (id.equals(viewer.getUUID())) continue;
                ServerPlayer mate = server.getPlayerList().getPlayer(id);
                Component name = Component.literal(member.getValue() + (id.equals(team.leader) ? " ★" : "")).withStyle(ChatFormatting.WHITE);
                Component where;
                if (mate == null || mate.level().dimension().location().equals(WinterSmp.id("divine_arena"))) where = Component.translatable("tracker.wintersmp.offline").withStyle(ChatFormatting.DARK_GRAY);
                else {
                    long x = CrownHold.rough(mate.getX(), grid), z = CrownHold.rough(mate.getZ(), grid);
                    where = Component.translatable("tracker.wintersmp.near", x, z, CrownHold.dimension(mate.level().dimension())).withStyle(ChatFormatting.GRAY);
                    spots.add(new TrackerPayload.Spot(Component.literal(member.getValue()), mate.level().dimension().location().toString(), (int) x, (int) z, grid));
                }
                lines.add(Component.empty().append(name).append(Component.literal(": ").withStyle(ChatFormatting.DARK_GRAY)).append(where));
            }
            if (lines.isEmpty()) lines.add(Component.translatable("tracker.wintersmp.alone").withStyle(ChatFormatting.GRAY));
            int color = team.color.getColor() == null ? 0xFFFFFF : team.color.getColor();
            cards.add(new TrackerPayload.Card("team", TrackerPayload.TEAM, Component.translatable("tracker.wintersmp.team", team.name), 0xFF000000 | color, lines, spots));
        }

        // Turncoats.
        List<Component> turncoats = new ArrayList<>();
        WinterData teams = WinterData.get(server);
        for (EventData.Turncoat t : events.turncoats.values()) {
            if (t.until() <= now) continue;
            turncoats.add(Component.translatable("tracker.wintersmp.turncoat", t.name(), teams.team(t.from()).label(), teams.team(t.to()).label(),
                    Season.left(t.until() - now)));
        }
        if (!turncoats.isEmpty()) cards.add(new TrackerPayload.Card("turncoats", TrackerPayload.TEAM, Component.translatable("tracker.wintersmp.turncoats"),
                COLOR_WINDOW, turncoats));

        // The betrayal window.
        if (events.windowOpen || events.windowStart > 0) {
            List<Component> lines = new ArrayList<>();
            lines.add(events.windowOpen ? Component.translatable("tracker.wintersmp.window_open", Season.left(events.windowEnd - now))
                    : Component.translatable("tracker.wintersmp.window_next", Season.left(events.windowStart - now)));
            EventData.Offer offer = events.offers.get(viewer.getUUID());
            if (offer != null) lines.add(Component.translatable("tracker.wintersmp.window_offer", teams.team(offer.team()).label(), offer.diamonds())
                    .withStyle(ChatFormatting.GOLD));
            Integer last = events.defectedIn.get(viewer.getUUID());
            if (last != null && last >= events.windowNumber - (events.windowOpen ? 1 : 0))
                lines.add(Component.translatable("tracker.wintersmp.window_barred").withStyle(ChatFormatting.GRAY));
            cards.add(new TrackerPayload.Card("betrayal", TrackerPayload.TEAM, Component.translatable("tracker.wintersmp.window"), COLOR_WINDOW, lines));
        }

        // The season.
        List<Component> season = Season.lines(server, now);
        if (season != null) cards.add(new TrackerPayload.Card("season", TrackerPayload.WORLD, Component.translatable("tracker.wintersmp.season"), COLOR_SEASON, season));

        // The big event.
        EventData.Event event = events.event;
        if (event != null) {
            List<Component> lines = new ArrayList<>();
            List<TrackerPayload.Spot> spots = new ArrayList<>();
            Component name = Component.translatable(event.kind.key());
            switch (event.state) {
                case SCHEDULED -> lines.add(Component.translatable("tracker.wintersmp.event_in", Season.left(event.startsAt - now)));
                case WAITING -> lines.add(Component.translatable("tracker.wintersmp.event_waiting"));
                case RUNNING -> lines.add(Component.translatable("tracker.wintersmp.event_running"));
            }
            if (event.kind == EventKind.KOTH) {
                lines.add(Component.translatable("tracker.wintersmp.koth_at", event.x, event.z));
                spots.add(new TrackerPayload.Spot(name, event.dim, event.x, event.z, 1));
                if (event.state == EventData.State.RUNNING) for (Team t : teams.teams.values())
                    lines.add(Component.empty().append(t.label()).append(": " + com.hooman.wintersmp.combat.Combat.clock(event.score(t.id) * 20)
                            + " / " + com.hooman.wintersmp.combat.Combat.clock(WinterConfig.KOTH_HOLD_SECONDS.get() * 20)));
            } else if (event.kind == EventKind.VAULT && event.state == EventData.State.RUNNING) {
                int grid = BigEvents.vaultGrid();
                long x = CrownHold.rough(event.x, grid), z = CrownHold.rough(event.z, grid);
                lines.add(Component.translatable("tracker.wintersmp.vault_near", x, z, grid));
                spots.add(new TrackerPayload.Spot(name, event.dim, (int) x, (int) z, grid));
            } else if (event.kind == EventKind.RACE && event.state == EventData.State.RUNNING) {
                int need = BigEvents.raceList().size();
                for (Team t : teams.teams.values()) if (!t.members.isEmpty())
                    lines.add(Component.empty().append(t.label()).append(": " + BigEvents.raceProgress(t) + " / " + need));
            }
            cards.add(new TrackerPayload.Card("event", TrackerPayload.WORLD, name, COLOR_EVENT, lines, spots));
        }

        // The opening of the End.
        if (Season.running(server) && now >= Season.opensAt(server, Level.END)) {
            List<Component> lines = new ArrayList<>();
            if (Dragon.waiting(server, now)) lines.add(Component.translatable("tracker.wintersmp.end_waits"));
            else if (!events.dragonDone) {
                lines.add(Component.translatable("tracker.wintersmp.dragon_fight"));
                lines.add(Dragon.shares(server));
            } else {
                var winner = Dragon.ahead(events);
                lines.add(winner == null ? Component.translatable("tracker.wintersmp.dragon_unclaimed")
                        : Component.translatable("tracker.wintersmp.dragon_won", teams.team(winner).label()));
                lines.add(Dragon.shares(server));
            }
            cards.add(new TrackerPayload.Card("end", TrackerPayload.WORLD, Component.translatable("tracker.wintersmp.end_title"), COLOR_END, lines));
        }

        // The named maces.
        List<Component> maces = new ArrayList<>();
        Trackables.Seen seen = Trackables.Seen.get(server);
        for (MaceKind kind : MaceKind.values()) {
            Component name = Component.translatable("item.wintersmp." + kind.id).withStyle(ChatFormatting.WHITE);
            Component what;
            if (!Maces.made(server, kind)) what = Component.translatable("tracker.wintersmp.mace_unwon");
            else if (kind != MaceKind.FINAL_VERDICT && Maces.made(server, MaceKind.FINAL_VERDICT)) what = Component.translatable("tracker.wintersmp.mace_forged");
            else {
                Trackables.Seen.Holder holder = seen.holder(Maces.key(kind));
                what = holder == null ? Component.translatable("tracker.wintersmp.mace_unseen")
                        : now - holder.at() < 15_000 ? Component.translatable("tracker.hypercrown.with", holder.name())
                        : Component.translatable("tracker.hypercrown.had", holder.name(), Trackables.ago(now - holder.at()));
            }
            maces.add(Component.empty().append(name).append(Component.literal(": ").withStyle(ChatFormatting.DARK_GRAY)).append(what.copy().withStyle(ChatFormatting.GRAY)));
        }
        cards.add(new TrackerPayload.Card("maces", TrackerPayload.RELICS, Component.translatable("tracker.wintersmp.maces"), COLOR_MACES, maces));
        return cards;
    }

}
