package com.hooman.wintersmp.auction;

import com.hooman.wintersmp.WinterConfig;
import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.network.AuctionStatePayload;
import com.hooman.wintersmp.team.Team;
import com.hooman.wintersmp.team.TeamId;
import com.hooman.wintersmp.team.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The player auction. Operators give each player a value and each leader a budget; while the auction is open, an
 * operator or a leader puts a player up, starting at their value, and the two leaders bid: each bid beats the last by at
 * least the minimum raise, and the clock (30 s) goes back to 15 s on a late bid. When it runs out the highest bid wins
 * and is paid from that team's budget. If neither leader bids, the player goes to the smaller team for nothing. A
 * leader can't bid more than would leave enough, at the lowest value still unsold, for the places their team still has
 * to fill (each team fills half of the players up for auction). Players can be drafted while offline.
 * A lot in progress is not saved: a restart drops it, and the player can be put up again.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class Auction {
    private Auction() {}

    /** The player up for bids. */
    public static final class Lot {
        public final UUID player;
        public final String name;
        public final int value;
        public int bid;
        public @Nullable TeamId bidder;
        public int ticksLeft;

        Lot(UUID player, String name, int value, int ticks) {
            this.player = player;
            this.name = name;
            this.value = value;
            this.ticksLeft = ticks;
        }
    }

    private static boolean open;
    private static @Nullable Lot lot;
    /** Who has the auction's screen open (or has looked at it), to be sent its changes. */
    private static final Set<UUID> WATCHERS = new HashSet<>();

    public static boolean isOpen() {
        return open || CourtSession.active();
    }

    public static @Nullable Lot lot() {
        return lot;
    }

    /** Why the auction can't open now, or null. */
    public static @Nullable Component open(MinecraftServer server) {
        WinterData data = WinterData.get(server);
        for (Team team : data.teams.values()) if (team.leader == null) return Component.translatable("message.wintersmp.auction_no_leader", team.label());
        open = true;
        server.getPlayerList().broadcastSystemMessage(Component.translatable("message.wintersmp.auction_opened").withStyle(ChatFormatting.GOLD), false);
        changed(server);
        return null;
    }

    public static void close(MinecraftServer server) {
        if(open) CrownHandoff.begin(server);
        open = false;
        lot = null;
        server.getPlayerList().broadcastSystemMessage(Component.translatable("message.wintersmp.auction_closed").withStyle(ChatFormatting.GOLD), false);
        changed(server);
        WATCHERS.clear();
    }

    // ------------------------------------------------------------------ the rules

    /** How many drafted players each team ends with: half of everyone up for auction, rounded up. */
    public static int teamSize(WinterData data) {
        return (data.picks.size() + 1) / 2;
    }

    public static int drafted(WinterData data, TeamId team) {
        int n = 0;
        for (WinterData.Pick pick : data.picks.values()) if (pick.team == team) n++;
        return n;
    }

    public static int placesLeft(WinterData data, TeamId team) {
        return Math.max(0, teamSize(data) - drafted(data, team));
    }

    /** The most a team can bid now. Below the lot's opening price (or 0), it can't bid at all. */
    public static int maxBid(WinterData data, TeamId team, @Nullable UUID excluding) {
        int places = placesLeft(data, team);
        if (places <= 0) return 0;
        int cheapest = Integer.MAX_VALUE, others = 0;
        for (Map.Entry<UUID, WinterData.Pick> e : data.picks.entrySet()) {
            if (e.getValue().sold() || e.getKey().equals(excluding)) continue;
            others++;
            cheapest = Math.min(cheapest, e.getValue().value);
        }
        long reserve = others == 0 ? 0 : (long) Math.min(places - 1, others) * cheapest;
        return (int) Math.max(0L, data.team(team).budget - reserve);
    }

    /** The least the next bid can be. */
    public static int minimumBid(Lot lot) {
        return lot.bidder == null ? lot.value : (int) Math.min(Integer.MAX_VALUE, (long) lot.bid + WinterConfig.MIN_RAISE.get());
    }

    /** Puts a player up. Null if it worked, otherwise why not. */
    public static @Nullable Component putUp(MinecraftServer server, UUID player) {
        if (com.hooman.wintersmp.honored.DivineRules.independent(server, player))
            return Component.translatable("divine.wintersmp.independent");
        WinterData data = WinterData.get(server);
        if (!open) return Component.translatable("message.wintersmp.auction_not_open");
        for (Team team : data.teams.values()) if (team.leader == null)
            return Component.translatable("message.wintersmp.auction_no_leader", team.label());
        if (lot != null) return Component.translatable("message.wintersmp.auction_busy", lot.name);
        WinterData.Pick pick = data.picks.get(player);
        if (pick == null) return Component.translatable("message.wintersmp.auction_no_value");
        if (pick.sold()) return Component.translatable("message.wintersmp.auction_sold_already", pick.name, data.team(pick.team).label());
        lot = new Lot(player, pick.name, pick.value, WinterConfig.BID_SECONDS.get() * 20);
        server.getPlayerList().broadcastSystemMessage(Component.translatable("message.wintersmp.auction_up", pick.name, pick.value,
                WinterConfig.BID_SECONDS.get()).withStyle(ChatFormatting.YELLOW), false);
        changed(server);
        return null;
    }

    public static @Nullable Component screenBid(MinecraftServer server, UUID leader, UUID target, int amount) {
        if (lot == null || !lot.player.equals(target))
            return Component.translatable("message.wintersmp.auction_nothing_up");
        return bid(server, leader, amount);
    }

    /** A leader's bid. Null if it stood, otherwise why not. */
    public static @Nullable Component bid(MinecraftServer server, UUID leader, int amount) {
        WinterData data = WinterData.get(server);
        Component rejection = accept(data, lot, leader, amount, WinterConfig.LATE_BID_SECONDS.get() * 20);
        if (rejection != null) return rejection;
        Team team = data.ledBy(leader);
        for (ServerPlayer watcher : watchers(server)) {
            watcher.sendSystemMessage(Component.translatable("message.wintersmp.auction_bid", team.label(), amount, lot.name).withStyle(ChatFormatting.GRAY));
            watcher.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 0.6f, 1.4f);
        }
        changed(server);
        return null;
    }

    static @Nullable Component accept(WinterData data, @Nullable Lot lot, UUID leader, int amount, int lateTicks) {
        Team team = data.ledBy(leader);
        if (team == null) return Component.translatable("message.wintersmp.auction_not_leader");
        if (lot == null) return Component.translatable("message.wintersmp.auction_nothing_up");
        if (lot.bidder == team.id) return Component.translatable("message.wintersmp.auction_already_highest");
        if (placesLeft(data, team.id) <= 0) return Component.translatable("message.wintersmp.auction_full", team.label());
        int least = minimumBid(lot);
        if (amount < least || lot.bidder != null && (long) amount - lot.bid < WinterConfig.MIN_RAISE.get()) return Component.translatable("message.wintersmp.auction_too_low", least);
        int most = maxBid(data, team.id, lot.player);
        if (amount > most) return Component.translatable("message.wintersmp.auction_too_high", most);
        lot.bid = amount;
        lot.bidder = team.id;
        lot.ticksLeft = Math.max(lot.ticksLeft, lateTicks);
        return null;
    }

    // A roster, price or budget edit can invalidate a previously legal bid.
    private static boolean validLot(MinecraftServer server, Lot current) {
        WinterData data = WinterData.get(server);
        WinterData.Pick pick = data.picks.get(current.player);
        return pick != null && !pick.sold() && pick.value == current.value
                && data.ledBy(current.player) == null
                && !com.hooman.wintersmp.honored.DivineRules.independent(server, current.player)
                && data.teams.values().stream().allMatch(t -> t.leader != null)
                && (current.bidder == null || current.bid <= maxBid(data, current.bidder, current.player));
    }

    /** Ends the lot now: to the highest bid, or to the smaller team if no one bid. */
    public static void hammer(MinecraftServer server) {
        if (lot == null) return;
        WinterData data = WinterData.get(server);
        Lot sold = lot;
        lot = null;
        WinterData.Pick pick = data.picks.get(sold.player);
        if (!validLot(server, sold)) {
            changed(server);
            return;
        }
        settle(data, sold, pick);
        TeamId to = pick.team;
        Team team = data.team(to);
        int price = pick.price;
        Teams.assign(server, sold.player, pick.name, to);
        ServerPlayer drafted = server.getPlayerList().getPlayer(sold.player);
        if (drafted == null) data.notices.put(sold.player, pick);
        data.setDirty();
        server.getPlayerList().broadcastSystemMessage((price > 0
                ? Component.translatable("message.wintersmp.auction_won", pick.name, team.label(), price)
                : Component.translatable("message.wintersmp.auction_placed", pick.name, team.label())).withStyle(ChatFormatting.GOLD), false);
        if (drafted != null) drafted.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.MASTER, 0.8f, 1.2f);
        changed(server);
    }

    static void settle(WinterData data, Lot sold, WinterData.Pick pick) {
        TeamId to = sold.bidder;
        int price = sold.bid;
        if (to == null) {
            to = smaller(data);
            price = 0;
        }
        Team team = data.team(to);
        team.budget -= price;
        pick.team = to;
        pick.price = price;
    }

    /** The team with fewer drafted players and room left (on a tie, the one with more money left; then Red). */
    public static TeamId smaller(WinterData data) {
        TeamId best = null;
        for (TeamId id : TeamId.values()) {
            if (placesLeft(data, id) <= 0) continue;
            if (best == null || drafted(data, id) < drafted(data, best)
                    || drafted(data, id) == drafted(data, best) && data.team(id).budget > data.team(best).budget) best = id;
        }
        return best == null ? TeamId.RED : best;
    }

    public static void cancel(MinecraftServer server) {
        lot = null;
        changed(server);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        CrownHandoff.tick(event.getServer());
        CourtSession.tickCourt();
        if (lot == null) return;
        MinecraftServer server = event.getServer();
        if (--lot.ticksLeft <= 0) hammer(server);
        else if (lot.ticksLeft % 20 == 0) changed(server);
    }

    // ------------------------------------------------------------------ who sees it

    public static void watch(ServerPlayer player) {
        WATCHERS.add(player.getUUID());
        PacketDistributor.sendToPlayer(player, state(player));
    }

    private static List<ServerPlayer> watchers(MinecraftServer server) {
        List<ServerPlayer> out = new ArrayList<>();
        WinterData data = WinterData.get(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (WATCHERS.contains(player.getUUID()) || data.ledBy(player.getUUID()) != null) out.add(player);
        }
        return out;
    }

    /** Sends everyone watching what the auction looks like now. */
    public static void changed(MinecraftServer server) {
        if (lot != null && !validLot(server, lot)) lot = null;
        for (ServerPlayer player : watchers(server)) PacketDistributor.sendToPlayer(player, state(player));
    }

    /** The auction as one player sees it (the same for everyone, but for what they may do). */
    public static AuctionStatePayload state(ServerPlayer viewer) {
        MinecraftServer server = viewer.getServer();
        WinterData data = WinterData.get(server);
        return view(data, viewer.getUUID(), viewer.hasPermissions(2), open, lot, WinterConfig.BID_SECONDS.get() * 20);
    }

    static AuctionStatePayload view(WinterData data, UUID viewerId, boolean operator, boolean open, @Nullable Lot lot, int duration) {
        List<AuctionStatePayload.TeamView> teams = new ArrayList<>();
        for (TeamId id : TeamId.values()) {
            Team team = data.team(id);
            List<String> members = new ArrayList<>();
            for (Map.Entry<UUID, WinterData.Pick> e : data.picks.entrySet()) {
                if (e.getValue().team == id) members.add(e.getValue().name + " ($" + e.getValue().price + ")");
            }
            teams.add(new AuctionStatePayload.TeamView(team.name, team.color.getColor() == null ? 0xFFFFFF : team.color.getColor(),
                    team.leaderName, team.budget, maxBid(data, id, lot == null ? null : lot.player), placesLeft(data, id), members));
        }
        List<AuctionStatePayload.PickView> pool = new ArrayList<>();
        data.picks.forEach((uuid, pick) -> {
            if (!pick.sold()) pool.add(new AuctionStatePayload.PickView(uuid, pick.name, pick.value));
        });
        Team led = data.ledBy(viewerId);
        boolean canPut = led != null || operator;
        AuctionStatePayload.LotView lotView = lot == null ? null : new AuctionStatePayload.LotView(lot.player, lot.name, lot.value, lot.bid,
                lot.bidder == null ? -1 : lot.bidder.ordinal(), lot.ticksLeft, duration, minimumBid(lot));
        return new AuctionStatePayload(open, java.util.Optional.ofNullable(lotView), teams, pool,
                led == null ? -1 : led.id.ordinal(), canPut, WinterConfig.MIN_RAISE.get());
    }

    @SubscribeEvent
    public static void onStop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        reset();
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        WATCHERS.remove(event.getEntity().getUUID());
    }

    public static void reset() {
        open = false;
        lot = null;
        WATCHERS.clear();
    }
}
