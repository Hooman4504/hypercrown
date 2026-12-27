package com.hooman.hypercrown.ban;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.BossEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bans by vote. Any player who has played long enough ({@code minPlaytimeMinutes}) can call a vote to ban an item or a
 * whole mod for one of the lengths on offer, or to lift a ban; one vote per player per {@code proposalCooldownHours},
 * at most {@code maxOpenVotes} open at once, and nothing that just failed a vote can be voted on again for
 * {@code retryHours}. A vote stays open {@code voteMinutes}; it passes with at least {@code passShare} of the votes cast
 * yes and at least as many votes as the larger of {@code minVoters} and {@code turnoutShare} of the players online when
 * it closes. Everyone sees every step: the call in chat with buttons to vote, a bar while it is open, the result, and
 * the board ({@code /bans}). Operators can ban, lift, call off or close a vote at once ({@code /bans admin}).
 *
 * <p>What a ban does is {@link BanEnforcer}'s; this class keeps the record and the votes, and hands both sides a
 * {@link BanBook} of what is banned.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class Bans {
    private Bans() {}

    private static final Map<Integer, ServerBossEvent> BARS = new HashMap<>();
    private static boolean wasEnabled;
    /** For game tests: added to the clock, so a vote or ban can be made to run out. */
    private static long skew;

    public static long now() { return System.currentTimeMillis() + skew; }

    public static void skewClockForTests(long ms) { skew = ms; }

    public static boolean enabled() {
        return HypercrownConfig.SPEC.isLoaded() && HypercrownConfig.BANS.get();
    }

    // ------------------------------------------------------------------ lifecycle

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        rebuild(event.getServer());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        BanBook.setServer(BanBook.EMPTY);
        BARS.values().forEach(ServerBossEvent::removeAllPlayers);
        BARS.clear();
        skew = 0;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (ServerBossEvent bar : BARS.values()) bar.addPlayer(player);
        syncAll(player.getServer());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (ServerBossEvent bar : BARS.values()) bar.removePlayer(player);
        MinecraftServer server = player.getServer();
        if (server != null) server.execute(() -> syncAll(server));
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 == 0) tick(event.getServer());
    }

    /** Once a second: closes votes whose time is up, ends bans that ran out, and moves the vote bars on. */
    public static void tick(MinecraftServer server) {
        BanData data = BanData.get(server);
        long now = now();
        boolean changed = false;
        if (enabled() != wasEnabled) {
            wasEnabled = enabled();
            changed = true;
        }
        for (BanVote vote : List.copyOf(data.votes)) {
            if (vote.closes > now) continue;
            close(server, data, vote);
            changed = true;
        }
        for (Ban ban : List.copyOf(data.bans)) {
            if (!ban.over(now)) continue;
            data.bans.remove(ban);
            data.record(new BanRecord(now, ban.target(), BanRecord.Outcome.EXPIRED, 0, 0, 0, ""));
            announce(server, Component.translatable("ban.hypercrown.announce.expired", name(ban.target())).withStyle(ChatFormatting.GREEN),
                    SoundEvents.AMETHYST_BLOCK_CHIME);
            changed = true;
        }
        if (changed) {
            rebuild(server);
            syncAll(server);
        }
        updateBars(server, data, now);
    }

    /** Rebuilds the server's book of what is banned from the saved record. */
    public static void rebuild(MinecraftServer server) {
        BanBook.setServer(enabled() ? new BanBook(BanData.get(server).bans) : BanBook.EMPTY);
    }

    // ------------------------------------------------------------------ rules

    /** How many votes a vote needs with this many players online. */
    public static int needed(int online) {
        return Math.max(HypercrownConfig.BAN_MIN_VOTERS.get(), (int) Math.ceil(HypercrownConfig.BAN_TURNOUT_SHARE.get() * online - 1e-9));
    }

    /** Whether a vote with this tally passes with this many players online. */
    public static boolean passes(int yes, int no, int online) {
        int cast = yes + no;
        return cast > 0 && cast >= needed(online) && yes >= HypercrownConfig.BAN_PASS_SHARE.get() * cast - 1e-9;
    }

    public static List<Integer> durations() {
        List<Integer> list = new ArrayList<>();
        for (Integer hours : HypercrownConfig.BAN_DURATIONS.get()) if (hours != null && hours >= 0 && !list.contains(hours)) list.add(hours);
        return list;
    }

    /**
     * Whether something is on the never-ban list: a mod by its id, an item by its full id, a tag as #namespace:path. A
     * set or a tag that holds a protected item is protected too (a mod being protected doesn't protect its items).
     */
    public static boolean isProtected(BanTarget target) {
        for (String entry : HypercrownConfig.BAN_PROTECTED.get()) {
            String e = entry.trim();
            if (e.isEmpty()) continue;
            boolean tagEntry = e.startsWith("#"), itemEntry = !tagEntry && e.contains(":");
            switch (target.kind()) {
                case MOD -> { if (!tagEntry && !itemEntry && e.equals(target.id())) return true; }
                case TAG -> {
                    if (tagEntry && e.substring(1).equals(target.id())) return true;
                    if (itemEntry && target.tagItems().stream().anyMatch(item -> BanTarget.item(item).id().equals(e))) return true;
                }
                case ITEM, SET -> {
                    if (itemEntry && target.items().stream().anyMatch(item -> BanTarget.item(item).id().equals(e))) return true;
                }
            }
        }
        return false;
    }

    /** Minutes this player must still play before they can call or cast a vote (0 = they can). */
    public static int playMinutesLeft(ServerPlayer player) {
        int needed = HypercrownConfig.BAN_MIN_PLAYTIME_MINUTES.get();
        if (needed <= 0 || player.hasPermissions(2)) return 0;
        int played = player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) / 1200;
        return Math.max(0, needed - played);
    }

    /** When this player can next call a vote (epoch ms; 0 or the past = now). */
    public static long nextProposal(ServerPlayer player) {
        long last = BanData.get(player.getServer()).lastProposal(player.getUUID());
        return last <= 0 ? 0 : last + HypercrownConfig.BAN_PROPOSAL_COOLDOWN_HOURS.get() * BanText.HOUR;
    }

    // ------------------------------------------------------------------ votes

    /** Why this player can't call this vote, or null if they can. */
    public static @Nullable Component proposalRefusal(ServerPlayer player, BanTarget target, boolean lift, int hours) {
        if (!enabled()) return Component.translatable("ban.hypercrown.refuse.disabled");
        if (!HypercrownConfig.BAN_VOTES.get()) return Component.translatable("ban.hypercrown.refuse.no_votes");
        int minutes = playMinutesLeft(player);
        if (minutes > 0) return Component.translatable("ban.hypercrown.refuse.playtime", minutes);
        if (!target.exists()) return Component.translatable(switch (target.kind()) {
            case TAG -> "ban.hypercrown.refuse.empty_tag";
            case SET -> "ban.hypercrown.refuse.small_set";
            default -> "ban.hypercrown.refuse.unknown";
        }, target.kind() == BanTarget.Kind.TAG ? "#" + target.id() : target.id());
        BanData data = BanData.get(player.getServer());
        long now = now();
        if (lift) {
            Ban ban = data.ban(target);
            if (ban == null) return Component.translatable("ban.hypercrown.refuse.not_banned", name(target));
            if (!ban.byVote() && !HypercrownConfig.BAN_VOTE_ON_ADMIN_BANS.get()) return Component.translatable("ban.hypercrown.refuse.operator_ban", name(target));
        } else {
            if (target.kind() == BanTarget.Kind.MOD && !HypercrownConfig.BAN_ALLOW_MODS.get()) return Component.translatable("ban.hypercrown.refuse.no_mod_votes");
            if (isProtected(target)) return Component.translatable("ban.hypercrown.refuse.protected", name(target));
            Ban already = data.ban(target);
            // A single item, or every item of a set or tag, already banned some other way (alone, in a set, a tag, its mod).
            List<net.minecraft.world.item.Item> covered = target.kind() == BanTarget.Kind.TAG ? target.tagItems() : target.items();
            if (already == null && !covered.isEmpty() && covered.stream().allMatch(item -> BanBook.server().any(item) != null))
                already = BanBook.server().any(covered.get(0));
            if (already != null) return Component.translatable("ban.hypercrown.refuse.already_banned", name(target));
            if (!durations().contains(hours)) return Component.translatable("ban.hypercrown.refuse.duration", BanText.token(hours));
        }
        if (data.voteOn(target) != null) return Component.translatable("ban.hypercrown.refuse.vote_open", name(target));
        if (data.votes.size() >= HypercrownConfig.BAN_MAX_OPEN_VOTES.get())
            return Component.translatable("ban.hypercrown.refuse.too_many", HypercrownConfig.BAN_MAX_OPEN_VOTES.get());
        long next = nextProposal(player);
        if (next > now) return Component.translatable("ban.hypercrown.refuse.cooldown", BanText.left(next - now));
        long retry = data.retryAfter(target);
        if (retry > now) return Component.translatable("ban.hypercrown.refuse.retry", name(target), BanText.left(retry - now));
        return null;
    }

    /** Calls a vote. Returns why it couldn't be called, or null once it is open. */
    public static @Nullable Component propose(ServerPlayer player, BanTarget target, boolean lift, int hours, String reason) {
        return propose(player, target, lift, false, hours, reason);
    }

    /** Calls a vote: to lift a ban, or to ban it from use or ({@code craftOnly}) only from crafting. */
    public static @Nullable Component propose(ServerPlayer player, BanTarget target, boolean lift, boolean craftOnly, int hours, String reason) {
        Component refusal = proposalRefusal(player, target, lift, hours);
        if (refusal != null) return refusal;
        MinecraftServer server = player.getServer();
        BanData data = BanData.get(server);
        long now = now();
        String why = clean(reason);
        BanVote vote = new BanVote(data.nextVoteId++, target, lift, craftOnly, lift ? 0 : hours, player.getUUID(), player.getGameProfile().getName(), why,
                now, now + HypercrownConfig.BAN_VOTE_MINUTES.get() * BanText.MINUTE);
        vote.votes.put(player.getUUID(), true);
        data.votes.add(vote);
        data.lastProposal.put(player.getUUID(), now);
        data.setDirty();

        MutableComponent call = lift
                ? Component.translatable("ban.hypercrown.announce.call_lift", player.getDisplayName(), name(target))
                : Component.translatable(vote.craftOnly ? "ban.hypercrown.announce.call_craft" : "ban.hypercrown.announce.call",
                        player.getDisplayName(), name(target), BanText.length(vote.hours));
        call.withStyle(ChatFormatting.GOLD);
        if (!why.isEmpty()) call.append(Component.literal(" \"" + why + "\"").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        MutableComponent line = Component.literal("⚖ ").withStyle(ChatFormatting.GOLD).append(call).append(Component.literal("  "))
                .append(button("ban.hypercrown.button.yes", "/bans vote " + vote.id + " yes", ChatFormatting.GREEN, "ban.hypercrown.button.yes.hover"))
                .append(Component.literal(" "))
                .append(button("ban.hypercrown.button.no", "/bans vote " + vote.id + " no", ChatFormatting.RED, "ban.hypercrown.button.no.hover"))
                .append(Component.literal(" "))
                .append(button("ban.hypercrown.button.board", "/bans", ChatFormatting.AQUA, "ban.hypercrown.button.board.hover"));
        announce(server, line, SoundEvents.NOTE_BLOCK_BELL.value());
        updateBars(server, data, now);
        syncAll(server);
        return null;
    }

    /** Casts (or changes) a player's vote. Returns why it couldn't, or null. */
    public static @Nullable Component vote(ServerPlayer player, int id, boolean yes) {
        if (!enabled()) return Component.translatable("ban.hypercrown.refuse.disabled");
        BanData data = BanData.get(player.getServer());
        BanVote vote = data.vote(id);
        if (vote == null) return Component.translatable("ban.hypercrown.refuse.no_such_vote");
        int minutes = playMinutesLeft(player);
        if (minutes > 0) return Component.translatable("ban.hypercrown.refuse.playtime", minutes);
        vote.votes.put(player.getUUID(), yes);
        data.setDirty();
        player.displayClientMessage(Component.translatable(yes ? "ban.hypercrown.voted.yes" : "ban.hypercrown.voted.no", name(vote.target))
                .withStyle(yes ? ChatFormatting.GREEN : ChatFormatting.RED), true);
        updateBars(player.getServer(), data, now());
        syncAll(player.getServer());
        return null;
    }

    private static void close(MinecraftServer server, BanData data, BanVote vote) {
        data.votes.remove(vote);
        removeBar(vote.id);
        long now = now();
        int yes = vote.yes(), no = vote.no(), online = server.getPlayerList().getPlayerCount();
        Component tally = Component.translatable("ban.hypercrown.tally", yes, no);
        if (passes(yes, no, online)) {
            if (vote.lift) {
                data.bans.removeIf(ban -> ban.target().equals(vote.target));
                data.record(new BanRecord(now, vote.target, BanRecord.Outcome.LIFTED, 0, yes, no, vote.proposerName));
                announce(server, Component.translatable("ban.hypercrown.announce.lifted", name(vote.target), tally).withStyle(ChatFormatting.GREEN),
                        SoundEvents.AMETHYST_BLOCK_CHIME);
            } else {
                long until = vote.hours <= 0 ? 0 : now + vote.hours * BanText.HOUR;
                data.bans.removeIf(ban -> ban.target().equals(vote.target));
                data.bans.add(new Ban(vote.target, now, until, yes, no, "", vote.reason, vote.craftOnly));
                data.record(new BanRecord(now, vote.target, BanRecord.Outcome.BANNED, vote.hours, yes, no, vote.proposerName, vote.craftOnly));
                announce(server, Component.translatable(vote.craftOnly ? "ban.hypercrown.announce.banned_craft" : "ban.hypercrown.announce.banned",
                                name(vote.target), BanText.length(vote.hours), tally)
                        .withStyle(ChatFormatting.RED), SoundEvents.ANVIL_PLACE);
            }
        } else {
            data.retryAfter.put(vote.target.encode(), now + HypercrownConfig.BAN_RETRY_HOURS.get() * BanText.HOUR);
            data.record(new BanRecord(now, vote.target, vote.lift ? BanRecord.Outcome.STAYS : BanRecord.Outcome.KEPT, vote.hours, yes, no, vote.proposerName,
                    vote.craftOnly));
            int cast = yes + no;
            Component why = cast < needed(online) ? Component.translatable("ban.hypercrown.failed.turnout", cast, needed(online))
                    : Component.translatable("ban.hypercrown.failed.share", Math.round(HypercrownConfig.BAN_PASS_SHARE.get() * 100));
            announce(server, Component.translatable(vote.lift ? "ban.hypercrown.announce.stays" : "ban.hypercrown.announce.kept", name(vote.target), tally, why)
                    .withStyle(ChatFormatting.GRAY), SoundEvents.NOTE_BLOCK_BASS.value());
        }
        data.setDirty();
    }

    // ------------------------------------------------------------------ operators

    /** Bans something at once (replacing any ban on it, and calling off any vote on it). {@code hours} 0 = until lifted. */
    public static void adminBan(MinecraftServer server, BanTarget target, int hours, String reason, String by) {
        adminBan(server, target, hours, reason, by, false);
    }

    /** As above, from use or ({@code craftOnly}) only from crafting. */
    public static void adminBan(MinecraftServer server, BanTarget target, int hours, String reason, String by, boolean craftOnly) {
        BanData data = BanData.get(server);
        BanVote open = data.voteOn(target);
        if (open != null) {
            data.votes.remove(open);
            removeBar(open.id);
        }
        long now = now();
        data.bans.removeIf(ban -> ban.target().equals(target));
        data.bans.add(new Ban(target, now, hours <= 0 ? 0 : now + hours * BanText.HOUR, 0, 0, by, clean(reason), craftOnly));
        data.record(new BanRecord(now, target, BanRecord.Outcome.ADMIN_BANNED, hours, 0, 0, by, craftOnly));
        announce(server, Component.translatable(craftOnly ? "ban.hypercrown.announce.admin_banned_craft" : "ban.hypercrown.announce.admin_banned",
                        by, name(target), BanText.length(hours)).withStyle(ChatFormatting.RED),
                SoundEvents.ANVIL_PLACE);
        rebuild(server);
        syncAll(server);
    }

    /** Lifts a ban at once. Returns false if it wasn't banned. */
    public static boolean adminLift(MinecraftServer server, BanTarget target, String by) {
        BanData data = BanData.get(server);
        if (!data.bans.removeIf(ban -> ban.target().equals(target))) return false;
        BanVote open = data.voteOn(target);
        if (open != null) {
            data.votes.remove(open);
            removeBar(open.id);
        }
        data.record(new BanRecord(now(), target, BanRecord.Outcome.ADMIN_LIFTED, 0, 0, 0, by));
        announce(server, Component.translatable("ban.hypercrown.announce.admin_lifted", by, name(target)).withStyle(ChatFormatting.GREEN),
                SoundEvents.AMETHYST_BLOCK_CHIME);
        rebuild(server);
        syncAll(server);
        return true;
    }

    /** Calls off an open vote. Returns false if there is none with that number. */
    public static boolean cancel(MinecraftServer server, int id, String by) {
        BanData data = BanData.get(server);
        BanVote vote = data.vote(id);
        if (vote == null) return false;
        data.votes.remove(vote);
        removeBar(id);
        data.record(new BanRecord(now(), vote.target, BanRecord.Outcome.CANCELLED, vote.hours, vote.yes(), vote.no(), by));
        announce(server, Component.translatable("ban.hypercrown.announce.cancelled", by, name(vote.target)).withStyle(ChatFormatting.GRAY), null);
        syncAll(server);
        return true;
    }

    /** Closes an open vote now and counts it. Returns false if there is none with that number. */
    public static boolean closeNow(MinecraftServer server, int id) {
        BanData data = BanData.get(server);
        BanVote vote = data.vote(id);
        if (vote == null) return false;
        close(server, data, vote);
        rebuild(server);
        syncAll(server);
        return true;
    }

    // ------------------------------------------------------------------ telling everyone

    public static Component name(BanTarget target) {
        return target.label();
    }

    private static String clean(String reason) {
        String text = reason == null ? "" : reason.replaceAll("[\\p{Cntrl}§]", "").trim();
        return text.length() > 80 ? text.substring(0, 80) : text;
    }

    private static Component button(String key, String command, ChatFormatting color, String hover) {
        return Component.literal("[").append(Component.translatable(key)).append("]").withStyle(style -> style.withColor(color).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable(hover))));
    }

    private static void announce(MinecraftServer server, Component message, @Nullable SoundEvent sound) {
        server.getPlayerList().broadcastSystemMessage(message, false);
        if (sound == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) player.playNotifySound(sound, SoundSource.MASTER, 0.6f, 1f);
    }

    private static void updateBars(MinecraftServer server, BanData data, long now) {
        for (BanVote vote : data.votes) {
            ServerBossEvent bar = BARS.computeIfAbsent(vote.id, id -> {
                ServerBossEvent made = new ServerBossEvent(Component.empty(), vote.lift ? BossEvent.BossBarColor.GREEN : BossEvent.BossBarColor.YELLOW,
                        BossEvent.BossBarOverlay.NOTCHED_10);
                for (ServerPlayer player : server.getPlayerList().getPlayers()) made.addPlayer(player);
                return made;
            });
            Component what = vote.lift ? Component.translatable("ban.hypercrown.bar.lift", name(vote.target))
                    : Component.translatable(vote.craftOnly ? "ban.hypercrown.bar.ban_craft" : "ban.hypercrown.bar.ban", name(vote.target),
                    BanText.length(vote.hours));
            bar.setName(Component.literal("⚖ ").append(what).append(Component.literal("  ·  "))
                    .append(Component.translatable("ban.hypercrown.bar.tally", vote.yes(), vote.no(), needed(server.getPlayerList().getPlayerCount())))
                    .append(Component.literal("  ·  " + BanText.left(vote.closes - now))));
            long span = Math.max(1, vote.closes - vote.opened);
            bar.setProgress(Math.max(0f, Math.min(1f, (vote.closes - now) / (float) span)));
        }
        BARS.keySet().removeIf(id -> {
            if (data.vote(id) != null) return false;
            BARS.get(id).removeAllPlayers();
            return true;
        });
    }

    private static void removeBar(int id) {
        ServerBossEvent bar = BARS.remove(id);
        if (bar != null) bar.removeAllPlayers();
    }

    // ------------------------------------------------------------------ sync

    public static BanState state(ServerPlayer player, boolean open, Component notice) {
        MinecraftServer server = player.getServer();
        BanData data = BanData.get(server);
        int online = server.getPlayerList().getPlayerCount();
        List<BanState.VoteView> votes = new ArrayList<>();
        for (BanVote v : data.votes)
            votes.add(new BanState.VoteView(v.id, v.target, v.lift, v.hours, v.proposerName, v.reason, v.opened, v.closes, v.yes(), v.no(), v.voteOf(player.getUUID()),
                    v.craftOnly));
        BanState.Rules rules = new BanState.Rules(enabled(), HypercrownConfig.BAN_VOTES.get(), HypercrownConfig.BAN_VOTE_MINUTES.get(),
                HypercrownConfig.BAN_PASS_SHARE.get(), HypercrownConfig.BAN_MIN_VOTERS.get(), HypercrownConfig.BAN_TURNOUT_SHARE.get(),
                HypercrownConfig.BAN_PROPOSAL_COOLDOWN_HOURS.get(), HypercrownConfig.BAN_RETRY_HOURS.get(), durations(),
                HypercrownConfig.BAN_ALLOW_MODS.get(), online, needed(online), HypercrownConfig.BAN_VOTE_ON_ADMIN_BANS.get());
        BanState.Me me = new BanState.Me(Math.max(0, nextProposal(player)), playMinutesLeft(player), player.hasPermissions(2));
        return new BanState(now(), enabled() ? data.bans() : List.of(), votes, data.history(), rules, me, notice, open);
    }

    public static void sync(ServerPlayer player, boolean open) {
        sync(player, open, Component.empty());
    }

    /** Sends this player the state, with a line for the board to show (a refusal, or what they just did). */
    public static void sync(ServerPlayer player, boolean open, Component notice) {
        if (player instanceof FakePlayer || player.connection == null) return;
        PacketDistributor.sendToPlayer(player, state(player, open, notice));
    }

    public static void syncAll(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) sync(player, false);
    }

    /** What the board asks for. */
    public static void handle(ServerPlayer player, BanAction action) {
        Component refusal = switch (action.kind()) {
            case VOTE -> vote(player, action.vote(), action.yes());
            case PROPOSE, PROPOSE_CRAFT, LIFT -> {
                BanTarget target = BanTarget.decode(action.target());
                yield target == null ? Component.translatable("ban.hypercrown.refuse.unknown", action.target())
                        : propose(player, target, action.kind() == BanAction.Kind.LIFT, action.kind() == BanAction.Kind.PROPOSE_CRAFT,
                        action.hours(), action.reason());
            }
        };
        if (refusal != null) {
            player.displayClientMessage(refusal.copy().withStyle(ChatFormatting.RED), false);
            sync(player, false, refusal.copy().withStyle(ChatFormatting.RED));
        } else {
            sync(player, false, Component.translatable(action.kind() == BanAction.Kind.VOTE
                    ? (action.yes() ? "ban.hypercrown.notice.voted_yes" : "ban.hypercrown.notice.voted_no") : "ban.hypercrown.notice.called")
                    .withStyle(ChatFormatting.GREEN));
        }
    }
}
