package com.hooman.wintersmp.events;

import com.hooman.wintersmp.team.TeamId;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Stage 2's state, kept with the world: betrayal windows (when, who defected in which, turncoats, exiles, offers held
 * for defectors), the big event scheduled or under way, prizes, prizes owed to players who were offline, the dragon
 * fight's damage by team, and which named maces have been made.
 */
public final class EventData extends SavedData {
    // ------------------------------------------------------------------ betrayal windows
    /** The next or current window (epoch ms); 0: none set. */
    public long windowStart, windowEnd;
    /** How many windows have opened; the one open now, if any, is this number. */
    public int windowNumber;
    public boolean windowOpen, windowWarned;
    /** The window each player last defected in. */
    public final Map<UUID, Integer> defectedIn = new HashMap<>();
    public record Turncoat(String name, TeamId from, TeamId to, long until) {}
    public final Map<UUID, Turncoat> turncoats = new LinkedHashMap<>();
    /** The window each team's leader last exiled someone in. */
    public final EnumMap<TeamId, Integer> exiledIn = new EnumMap<>(TeamId.class);
    /** Exiled this window, from which team (they may join the other). */
    public final Map<UUID, TeamId> exiled = new HashMap<>();
    /** Diamonds a team has set aside for a player who defects to it this window (taken from its stash; returned if they don't). */
    public record Offer(TeamId team, int diamonds) {}
    public final Map<UUID, Offer> offers = new HashMap<>();

    // ------------------------------------------------------------------ big events
    public enum State { SCHEDULED, WAITING, RUNNING }

    /** The big event scheduled or under way. */
    public static final class Event {
        public final EventKind kind;
        public State state = State.SCHEDULED;
        /** When it starts (epoch ms), when it did, and reminders sent (bits: 1 an hour before, 2 ten minutes before). */
        public long startsAt, startedAt;
        public int reminded;
        public String dim = "minecraft:overworld";
        public int x, y, z;
        /** King of the hill: seconds each team held the ring alone. */
        public final EnumMap<TeamId, Integer> scores = new EnumMap<>(TeamId.class);
        /** Who took part, by name, with how much (seconds in the ring; seconds online in a race). */
        public final Map<UUID, Integer> part = new LinkedHashMap<>();
        public final Map<UUID, String> names = new HashMap<>();

        public Event(EventKind kind) {
            this.kind = kind;
        }

        public int score(TeamId team) {
            return scores.getOrDefault(team, 0);
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("kind", kind.id);
            tag.putString("state", state.name());
            tag.putLong("startsAt", startsAt);
            tag.putLong("startedAt", startedAt);
            tag.putInt("reminded", reminded);
            tag.putString("dim", dim);
            tag.putInt("x", x);
            tag.putInt("y", y);
            tag.putInt("z", z);
            CompoundTag scores = new CompoundTag();
            this.scores.forEach((team, score) -> scores.putInt(team.id(), score));
            tag.put("scores", scores);
            ListTag part = new ListTag();
            this.part.forEach((id, amount) -> {
                CompoundTag one = new CompoundTag();
                one.putUUID("id", id);
                one.putInt("amount", amount);
                one.putString("name", names.getOrDefault(id, "?"));
                part.add(one);
            });
            tag.put("part", part);
            return tag;
        }

        static @Nullable Event load(CompoundTag tag) {
            EventKind kind = EventKind.byId(tag.getString("kind"));
            if (kind == null) return null;
            Event event = new Event(kind);
            try {
                event.state = State.valueOf(tag.getString("state"));
            } catch (IllegalArgumentException unknown) {
                event.state = State.SCHEDULED;
            }
            event.startsAt = tag.getLong("startsAt");
            event.startedAt = tag.getLong("startedAt");
            event.reminded = tag.getInt("reminded");
            event.dim = tag.getString("dim");
            event.x = tag.getInt("x");
            event.y = tag.getInt("y");
            event.z = tag.getInt("z");
            CompoundTag scores = tag.getCompound("scores");
            for (TeamId team : TeamId.values()) if (scores.contains(team.id())) event.scores.put(team, scores.getInt(team.id()));
            for (Tag each : tag.getList("part", Tag.TAG_COMPOUND)) {
                CompoundTag one = (CompoundTag) each;
                event.part.put(one.getUUID("id"), one.getInt("amount"));
                event.names.put(one.getUUID("id"), one.getString("name"));
            }
            return event;
        }
    }

    public @Nullable Event event;
    /** The kinds already held this season (each happens once). */
    public final Set<EventKind> done = new HashSet<>();
    /** What each kind's winners get (set by operators; king of the hill gives the Wind Burst mace if none is set). */
    public final EnumMap<EventKind, List<ItemStack>> prizes = new EnumMap<>(EventKind.class);
    /** Prizes won while offline, handed over on their next join. */
    public final Map<UUID, List<ItemStack>> owed = new HashMap<>();

    // ------------------------------------------------------------------ the opening of the End
    /** The End's day came and half of each team was online: it's open. */
    public boolean endReady;
    /** The first dragon is dead (its damage no longer counted). */
    public boolean dragonDone;
    public final EnumMap<TeamId, Float> dragonDamage = new EnumMap<>(TeamId.class);
    public final Map<UUID, Float> dragonByPlayer = new HashMap<>();
    public final Map<UUID, String> dragonNames = new HashMap<>();

    // ------------------------------------------------------------------ maces
    public final Set<String> macesMade = new HashSet<>();

    private EventData() {}

    public static EventData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(EventData::new, EventData::load, null), "wintersmp_events");
    }

    /** Back to a fresh world's (tests). */
    public void reset() {
        windowStart = windowEnd = 0;
        windowNumber = 0;
        windowOpen = windowWarned = false;
        defectedIn.clear();
        turncoats.clear();
        exiledIn.clear();
        exiled.clear();
        offers.clear();
        event = null;
        done.clear();
        prizes.clear();
        owed.clear();
        endReady = dragonDone = false;
        dragonDamage.clear();
        dragonByPlayer.clear();
        dragonNames.clear();
        macesMade.clear();
        setDirty();
    }

    public static EventData load(CompoundTag tag, HolderLookup.Provider provider) {
        EventData data = new EventData();
        data.windowStart = tag.getLong("windowStart");
        data.windowEnd = tag.getLong("windowEnd");
        data.windowNumber = tag.getInt("windowNumber");
        data.windowOpen = tag.getBoolean("windowOpen");
        data.windowWarned = tag.getBoolean("windowWarned");
        CompoundTag defected = tag.getCompound("defectedIn");
        for (String key : defected.getAllKeys()) data.defectedIn.put(UUID.fromString(key), defected.getInt(key));
        for (Tag each : tag.getList("turncoats", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) each;
            TeamId from = TeamId.byId(one.getString("from")), to = TeamId.byId(one.getString("to"));
            if (from != null && to != null) data.turncoats.put(one.getUUID("id"), new Turncoat(one.getString("name"), from, to, one.getLong("until")));
        }
        CompoundTag exiledIn = tag.getCompound("exiledIn");
        for (TeamId team : TeamId.values()) if (exiledIn.contains(team.id())) data.exiledIn.put(team, exiledIn.getInt(team.id()));
        CompoundTag exiled = tag.getCompound("exiled");
        for (String key : exiled.getAllKeys()) {
            TeamId from = TeamId.byId(exiled.getString(key));
            if (from != null) data.exiled.put(UUID.fromString(key), from);
        }
        for (Tag each : tag.getList("offers", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) each;
            TeamId team = TeamId.byId(one.getString("team"));
            if (team != null) data.offers.put(one.getUUID("id"), new Offer(team, one.getInt("diamonds")));
        }
        if (tag.contains("event")) data.event = Event.load(tag.getCompound("event"));
        for (Tag each : tag.getList("done", Tag.TAG_STRING)) {
            EventKind kind = EventKind.byId(each.getAsString());
            if (kind != null) data.done.add(kind);
        }
        CompoundTag prizes = tag.getCompound("prizes");
        for (EventKind kind : EventKind.values()) if (prizes.contains(kind.id)) data.prizes.put(kind, items(prizes.getList(kind.id, Tag.TAG_COMPOUND), provider));
        CompoundTag owed = tag.getCompound("owed");
        for (String key : owed.getAllKeys()) data.owed.put(UUID.fromString(key), items(owed.getList(key, Tag.TAG_COMPOUND), provider));
        data.endReady = tag.getBoolean("endReady");
        data.dragonDone = tag.getBoolean("dragonDone");
        CompoundTag damage = tag.getCompound("dragonDamage");
        for (TeamId team : TeamId.values()) if (damage.contains(team.id())) data.dragonDamage.put(team, damage.getFloat(team.id()));
        for (Tag each : tag.getList("dragonByPlayer", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) each;
            data.dragonByPlayer.put(one.getUUID("id"), one.getFloat("damage"));
            data.dragonNames.put(one.getUUID("id"), one.getString("name"));
        }
        for (Tag each : tag.getList("macesMade", Tag.TAG_STRING)) data.macesMade.add(each.getAsString());
        return data;
    }

    private static List<ItemStack> items(ListTag list, HolderLookup.Provider provider) {
        List<ItemStack> items = new ArrayList<>();
        for (Tag each : list) {
            ItemStack stack = ItemStack.parseOptional(provider, (CompoundTag) each);
            if (!stack.isEmpty()) items.add(stack);
        }
        return items;
    }

    private static ListTag items(List<ItemStack> items, HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (ItemStack stack : items) if (!stack.isEmpty()) list.add(stack.save(provider));
        return list;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putLong("windowStart", windowStart);
        tag.putLong("windowEnd", windowEnd);
        tag.putInt("windowNumber", windowNumber);
        tag.putBoolean("windowOpen", windowOpen);
        tag.putBoolean("windowWarned", windowWarned);
        CompoundTag defected = new CompoundTag();
        defectedIn.forEach((id, n) -> defected.putInt(id.toString(), n));
        tag.put("defectedIn", defected);
        ListTag turncoats = new ListTag();
        this.turncoats.forEach((id, t) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", id);
            one.putString("name", t.name());
            one.putString("from", t.from().id());
            one.putString("to", t.to().id());
            one.putLong("until", t.until());
            turncoats.add(one);
        });
        tag.put("turncoats", turncoats);
        CompoundTag exiledIn = new CompoundTag();
        this.exiledIn.forEach((team, n) -> exiledIn.putInt(team.id(), n));
        tag.put("exiledIn", exiledIn);
        CompoundTag exiled = new CompoundTag();
        this.exiled.forEach((id, team) -> exiled.putString(id.toString(), team.id()));
        tag.put("exiled", exiled);
        ListTag offers = new ListTag();
        this.offers.forEach((id, offer) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", id);
            one.putString("team", offer.team().id());
            one.putInt("diamonds", offer.diamonds());
            offers.add(one);
        });
        tag.put("offers", offers);
        if (event != null) tag.put("event", event.save());
        ListTag done = new ListTag();
        for (EventKind kind : this.done) done.add(StringTag.valueOf(kind.id));
        tag.put("done", done);
        CompoundTag prizes = new CompoundTag();
        this.prizes.forEach((kind, items) -> prizes.put(kind.id, items(items, provider)));
        tag.put("prizes", prizes);
        CompoundTag owed = new CompoundTag();
        this.owed.forEach((id, items) -> owed.put(id.toString(), items(items, provider)));
        tag.put("owed", owed);
        tag.putBoolean("endReady", endReady);
        tag.putBoolean("dragonDone", dragonDone);
        CompoundTag damage = new CompoundTag();
        dragonDamage.forEach((team, d) -> damage.putFloat(team.id(), d));
        tag.put("dragonDamage", damage);
        ListTag byPlayer = new ListTag();
        dragonByPlayer.forEach((id, d) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", id);
            one.putFloat("damage", d);
            one.putString("name", dragonNames.getOrDefault(id, "?"));
            byPlayer.add(one);
        });
        tag.put("dragonByPlayer", byPlayer);
        ListTag maces = new ListTag();
        for (String mace : macesMade) maces.add(StringTag.valueOf(mace));
        tag.put("macesMade", maces);
        return tag;
    }
}
