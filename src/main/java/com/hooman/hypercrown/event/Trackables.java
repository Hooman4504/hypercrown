package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.forge.ForgedWeaponRegistry;
import com.hooman.hypercrown.item.ForgedWeapon;
import com.hooman.hypercrown.network.TrackerPayload;
import com.hooman.hypercrown.omen.Omen;
import com.hooman.hypercrown.omen.OmenData;
import com.hooman.hypercrown.relic.RegaliaItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the Tracker Tablet's screen shows besides the crown and the egg: the omen under way, fallen stars waiting to be
 * claimed, who has each piece of the Old King's Regalia, and which forged weapons the world has made and who carries
 * them. Who carries what is learned by looking over online players' inventories every few seconds, and remembered
 * ({@link Seen}) with when, so a piece whose holder is offline still shows who had it last.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class Trackables {
    private Trackables() {}

    private static final int LOOK_TICKS = 100;
    /** How roughly a fallen star's place is given. */
    static final int STAR_GRID = 64;
    private static final int COLOR_OMEN = 0xFF7FD6FF, COLOR_STARS = 0xFFFFE27A, COLOR_REGALIA = 0xFFC9A5FF, COLOR_WEAPONS = 0xFFFF9C6B;

    /** Who was last seen carrying each tracked thing, and when (epoch ms). Saved with the world. */
    public static final class Seen extends SavedData {
        public record Holder(String name, long at) {}

        private final Map<String, Holder> holders = new HashMap<>();

        public static Seen get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Seen::new, Seen::load, null), "hypercrown_tracker");
        }

        static Seen load(CompoundTag tag, HolderLookup.Provider provider) {
            Seen seen = new Seen();
            CompoundTag all = tag.getCompound("holders");
            for (String key : all.getAllKeys()) {
                CompoundTag one = all.getCompound(key);
                seen.holders.put(key, new Holder(one.getString("name"), one.getLong("at")));
            }
            return seen;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            CompoundTag all = new CompoundTag();
            holders.forEach((key, holder) -> {
                CompoundTag one = new CompoundTag();
                one.putString("name", holder.name());
                one.putLong("at", holder.at());
                all.put(key, one);
            });
            tag.put("holders", all);
            return tag;
        }

        public @Nullable Holder holder(String key) { return holders.get(key); }

        public void saw(String key, String name, long at) {
            Holder before = holders.get(key);
            holders.put(key, new Holder(name, at));
            if (before == null || !before.name().equals(name) || at - before.at() > 60_000) setDirty();
        }

        public void forget(String key) { if (holders.remove(key) != null) setDirty(); }
    }

    public static String regaliaKey(RegaliaItem.Piece piece) { return "regalia:" + piece.id(); }
    public static String weaponKey(CrownWeaponKind kind) { return "weapon:" + kind.id(); }

    /** The key a carried thing is tracked under, or null if it isn't tracked. */
    static @Nullable String key(ItemStack stack) {
        if (stack.getItem() instanceof RegaliaItem regalia) return regaliaKey(regalia.piece());
        if (stack.getItem() instanceof ForgedWeapon weapon) return weaponKey(weapon.kind());
        return null;
    }

    /** Notes what one player carries. */
    public static void look(ServerPlayer player, long now) {
        Seen seen = Seen.get(player.getServer());
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            String key = key(inventory.getItem(i));
            if (key != null) seen.saw(key, player.getGameProfile().getName(), now);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.overworld().getGameTime() % LOOK_TICKS != 0) return;
        long now = System.currentTimeMillis();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) look(player, now);
    }

    // ------------------------------------------------------------------ the cards

    /** Cards another mod adds for one viewer (Winter SMP: their team, the season), shown with Hypercrown's own. */
    @FunctionalInterface
    public interface CardSource {
        List<TrackerPayload.Card> cards(ServerPlayer viewer);
    }

    private static final List<CardSource> SOURCES = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Adds cards to every tablet's screen, worked out for whoever is looking. */
    public static void addSource(CardSource source) {
        SOURCES.add(source);
    }

    /** The card ids a tablet starts with pinned, and how many it can have. */
    public static final List<String> DEFAULT_PINS = List.of("crown", "egg");
    public static final int MAX_PINS = 3;
    private static final int COLOR_CROWN = 0xFFF2C14E, COLOR_EGG = 0xFFB070FF, COLOR_NO_CONTEST = 0xFF3FB8A4;

    /** What one player's tablet shows: the world's cards and other mods' cards for them, in their tabs. */
    public static List<TrackerPayload.Card> cards(ServerPlayer viewer) {
        List<TrackerPayload.Card> cards = new ArrayList<>(contest());
        for (CardSource source : SOURCES) cards.addAll(source.cards(viewer));
        cards.addAll(cards(viewer.getServer()));
        return cards;
    }

    /** The crown's card and the egg's (as their bars say it), or one saying the contest is off. */
    public static List<TrackerPayload.Card> contest() {
        if (!CrownContest.active())
            return List.of(new TrackerPayload.Card("contest_off", TrackerPayload.CONTEST, Component.translatable("screen.hypercrown.tracker.no_contest_title"),
                    COLOR_NO_CONTEST, List.of(Component.translatable("screen.hypercrown.tracker.no_contest"))));
        Component crown = CrownHold.trackerCrown(), egg = CrownHold.trackerEgg();
        TrackerPayload.Spot crownAt = CrownHold.trackerCrownSpot(), eggAt = CrownHold.trackerEggSpot();
        return List.of(
                new TrackerPayload.Card("crown", TrackerPayload.CONTEST, Component.translatable("screen.hypercrown.tracker.crown"), COLOR_CROWN,
                        List.of(crown != null ? crown : Component.translatable("screen.hypercrown.tracker.crown_none")),
                        crownAt == null ? List.of() : List.of(labelled(crownAt, Component.translatable("screen.hypercrown.tracker.crown")))),
                new TrackerPayload.Card("egg", TrackerPayload.CONTEST, Component.translatable("screen.hypercrown.tracker.egg"), COLOR_EGG,
                        List.of(egg != null ? egg : Component.translatable("screen.hypercrown.tracker.egg_none")),
                        eggAt == null ? List.of() : List.of(labelled(eggAt, Component.translatable("screen.hypercrown.tracker.egg")))));
    }

    private static TrackerPayload.Spot labelled(TrackerPayload.Spot spot, Component label) {
        return new TrackerPayload.Spot(label, spot.dim(), spot.x(), spot.z(), spot.grid());
    }

    /** The tablet's cards beyond the crown and the egg. */
    public static List<TrackerPayload.Card> cards(MinecraftServer server) {
        List<TrackerPayload.Card> cards = new ArrayList<>();
        long now = System.currentTimeMillis();
        OmenData omens = OmenData.get(server);
        Seen seen = Seen.get(server);

        // The omen under way.
        String active = omens.active();
        Component omenLine;
        if (active != null) {
            Omen omen = Omen.byId(active);
            omenLine = omen == null ? Component.literal(active)
                    : Component.translatable("tracker.hypercrown.omen", omen.title(), minutes(omens.activeSecondsLeft()));
        } else omenLine = Component.translatable("tracker.hypercrown.omen_none");
        cards.add(new TrackerPayload.Card("omen", TrackerPayload.WORLD, Component.translatable("tracker.hypercrown.omen_title"), COLOR_OMEN, List.of(omenLine)));

        // Fallen stars still waiting.
        List<Component> stars = new ArrayList<>();
        List<TrackerPayload.Spot> starSpots = new ArrayList<>();
        for (OmenData.Cache cache : omens.caches()) {
            if (stars.size() >= 4) break;
            ResourceKey<net.minecraft.world.level.Level> dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(cache.dim()));
            long x = CrownHold.rough(cache.x(), STAR_GRID), z = CrownHold.rough(cache.z(), STAR_GRID);
            stars.add(Component.translatable("tracker.hypercrown.star", x, z, CrownHold.dimension(dim), ago(now - cache.fellAt())));
            starSpots.add(new TrackerPayload.Spot(Component.translatable("tracker.hypercrown.star_label"), cache.dim(), (int) x, (int) z, STAR_GRID));
        }
        if (omens.caches().size() > stars.size()) stars.add(Component.translatable("tracker.hypercrown.more", omens.caches().size() - stars.size()));
        if (stars.isEmpty()) stars.add(Component.translatable("tracker.hypercrown.stars_none"));
        cards.add(new TrackerPayload.Card("stars", TrackerPayload.WORLD, Component.translatable("tracker.hypercrown.stars_title"), COLOR_STARS, stars, starSpots));

        // The Old King's Regalia.
        List<Component> regalia = new ArrayList<>();
        for (RegaliaItem.Piece piece : RegaliaItem.Piece.values()) {
            Component name = Component.translatable("item.hypercrown." + piece.id());
            boolean given = (omens.regaliaGiven() & (1 << piece.ordinal())) != 0;
            regalia.add(line(name, given ? holder(seen.holder(regaliaKey(piece)), now, "tracker.hypercrown.given_unseen")
                    : Component.translatable("tracker.hypercrown.regalia_kept")));
        }
        cards.add(new TrackerPayload.Card("regalia", TrackerPayload.RELICS, Component.translatable("tracker.hypercrown.regalia_title"), COLOR_REGALIA, regalia));

        // Forged weapons: those made, by whom and who has them; then how many are still to be made.
        List<Component> weapons = new ArrayList<>();
        ForgedWeaponRegistry registry = ForgedWeaponRegistry.get(server);
        int unmade = 0;
        for (CrownWeaponKind kind : CrownWeaponKind.values()) {
            ForgedWeaponRegistry.Entry forger = registry.forger(kind);
            if (forger == null) { unmade++; continue; }
            weapons.add(line(kind.outputStack().getHoverName(), Component.translatable("tracker.hypercrown.forged_by", forger.name(),
                    holder(seen.holder(weaponKey(kind)), now, "tracker.hypercrown.unseen"))));
        }
        if (weapons.isEmpty()) weapons.add(Component.translatable("tracker.hypercrown.forged_none"));
        if (unmade > 0) weapons.add(Component.translatable("tracker.hypercrown.unforged", unmade, CrownWeaponKind.values().length)
                .withStyle(ChatFormatting.GRAY));
        cards.add(new TrackerPayload.Card("weapons", TrackerPayload.RELICS, Component.translatable("tracker.hypercrown.weapons_title"), COLOR_WEAPONS, weapons));
        return cards;
    }

    // ------------------------------------------------------------------ pins, and the radar in the offhand

    /** The cards this tablet shows on its radar. */
    public static List<String> pins(ItemStack tablet) {
        List<String> pins = tablet.get(com.hooman.hypercrown.registry.ModRegistries.TRACKER_PINS.get());
        return pins == null ? DEFAULT_PINS : pins;
    }

    /** The tablet in this player's hands (the main hand first), or empty. */
    public static ItemStack tabletInHand(net.minecraft.world.entity.player.Player player) {
        net.minecraft.world.item.Item tablet = com.hooman.hypercrown.registry.ModRegistries.TRACKER_TABLET.get();
        if (player.getMainHandItem().is(tablet)) return player.getMainHandItem();
        return player.getOffhandItem().is(tablet) ? player.getOffhandItem() : ItemStack.EMPTY;
    }

    /** Pins a card to (or takes it off) the radar of the tablet in hand; at most {@link #MAX_PINS}. */
    public static void pin(ServerPlayer player, String card, boolean pinned) {
        ItemStack tablet = tabletInHand(player);
        if (tablet.isEmpty() || card.isEmpty() || card.length() > 64) return;
        List<String> pins = new ArrayList<>(pins(tablet));
        if (pinned == pins.contains(card)) return;
        if (pinned && pins.size() >= MAX_PINS) {
            player.displayClientMessage(Component.translatable("message.hypercrown.tracker.pins_full", MAX_PINS).withStyle(ChatFormatting.RED), true);
            return;
        }
        if (pinned) pins.add(card);
        else pins.remove(card);
        tablet.set(com.hooman.hypercrown.registry.ModRegistries.TRACKER_PINS.get(), List.copyOf(pins));
    }

    /** What the tablet shows this player now; {@code open} opens its screen. */
    public static TrackerPayload payload(ServerPlayer viewer, boolean open) {
        return new TrackerPayload(open, cards(viewer));
    }

    /** Each second, a tablet in the offhand gets what its radar needs. */
    @SubscribeEvent
    public static void onRadarTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.overworld().getGameTime() % 20 != 10) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (player.getOffhandItem().is(com.hooman.hypercrown.registry.ModRegistries.TRACKER_TABLET.get()))
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, payload(player, false));
    }

    private static Component line(Component name, Component what) {
        return Component.empty().append(name.copy().withStyle(ChatFormatting.WHITE)).append(Component.literal(": ").withStyle(ChatFormatting.DARK_GRAY))
                .append(what.copy().withStyle(ChatFormatting.GRAY));
    }

    /** "with Steve", or "Steve had it 2 h ago", or the given text if no one has been seen with it. */
    private static Component holder(@Nullable Seen.Holder holder, long now, String unseenKey) {
        if (holder == null) return Component.translatable(unseenKey);
        if (now - holder.at() < LOOK_TICKS * 50L * 3) return Component.translatable("tracker.hypercrown.with", holder.name());
        return Component.translatable("tracker.hypercrown.had", holder.name(), ago(now - holder.at()));
    }

    /** A rough "how long": minutes, hours or days. */
    public static Component ago(long millis) {
        long minutes = Math.max(0, millis / 60_000);
        if (minutes < 1) return Component.translatable("time.hypercrown.just_now");
        if (minutes < 60) return Component.translatable("time.hypercrown.minutes_ago", minutes);
        if (minutes < 60 * 48) return Component.translatable("time.hypercrown.hours_ago", minutes / 60);
        return Component.translatable("time.hypercrown.days_ago", minutes / 1440);
    }

    private static MutableComponent minutes(long seconds) {
        return Component.translatable("time.hypercrown.minutes", Math.max(1, (seconds + 59) / 60));
    }
}
