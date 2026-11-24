package com.hooman.hypercrown.omen;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The world's record of omens and relics (saved as {@code hypercrown_omens}): when the next omen comes, the one under
 * way, who is marked, the fallen stars not yet claimed, which pieces of the Old King's Regalia are out in the world,
 * which artifacts came lately, and the soul shards' cooldowns and siphons.
 */
public final class OmenData extends SavedData {
    /** A fallen star waiting to be claimed: its id (also on the artifact), where it lies, what it holds, and when it fell (ms). */
    public record Cache(UUID id, String dim, double x, double y, double z, String item, long fellAt) {}

    /** Health taken from or given to a player by a siphon: + gained, - lost, until a real time (ms). */
    public record Siphon(double health, long until) {}

    /** A marked player, by id and name. */
    public record Mark(UUID id, String name) {}

    /** Seconds (counted while enough players are online) until the next omen; -1 until first scheduled. */
    private long secondsToNext = -1;
    private @Nullable String active;
    private long activeSecondsLeft, activeSeconds;
    private final List<Mark> marked = new ArrayList<>();
    private final List<Cache> caches = new ArrayList<>();
    private int regaliaGiven;
    private final List<String> recentArtifacts = new ArrayList<>();
    private final Map<UUID, Long> soulCooldownUntil = new HashMap<>();
    private final Map<UUID, List<Siphon>> siphons = new HashMap<>();

    public static OmenData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(OmenData::new, OmenData::load, null), "hypercrown_omens");
    }

    // ------------------------------------------------------------------ omens

    public long secondsToNext() { return secondsToNext; }
    public void setSecondsToNext(long seconds) { secondsToNext = seconds; setDirty(); }
    public @Nullable String active() { return active; }
    public long activeSecondsLeft() { return activeSecondsLeft; }
    public long activeSeconds() { return activeSeconds; }

    public void start(String omen, long seconds) {
        active = omen;
        activeSeconds = activeSecondsLeft = seconds;
        setDirty();
    }

    public void tickActive() {
        if (activeSecondsLeft > 0) { activeSecondsLeft--; setDirty(); }
    }

    public void end() {
        active = null;
        activeSeconds = activeSecondsLeft = 0;
        marked.clear();
        setDirty();
    }

    public List<Mark> marked() { return marked; }
    public void mark(UUID id, String name) { marked.add(new Mark(id, name)); setDirty(); }
    public boolean unmark(UUID id) { boolean removed = marked.removeIf(m -> m.id().equals(id)); if (removed) setDirty(); return removed; }
    public boolean isMarked(UUID id) { return marked.stream().anyMatch(m -> m.id().equals(id)); }

    // ------------------------------------------------------------------ relics

    public List<Cache> caches() { return caches; }
    public void addCache(Cache cache) { caches.add(cache); setDirty(); }
    public @Nullable Cache removeCache(UUID id) {
        for (int i = 0; i < caches.size(); i++) if (caches.get(i).id().equals(id)) { setDirty(); return caches.remove(i); }
        return null;
    }

    public int regaliaGiven() { return regaliaGiven; }
    public void giveRegalia(int piece) { regaliaGiven |= 1 << piece; setDirty(); }
    public void resetRegalia() { regaliaGiven = 0; setDirty(); }

    public List<String> recentArtifacts() { return recentArtifacts; }
    public void artifactGiven(String id) {
        recentArtifacts.remove(id);
        recentArtifacts.add(id);
        while (recentArtifacts.size() > 6) recentArtifacts.remove(0);
        setDirty();
    }

    // ------------------------------------------------------------------ soul shards

    public long soulCooldownUntil(UUID player) { return soulCooldownUntil.getOrDefault(player, 0L); }
    public void setSoulCooldown(UUID player, long until) { soulCooldownUntil.put(player, until); setDirty(); }

    /** This player's siphons still running at {@code now}; expired ones are forgotten. */
    public List<Siphon> siphons(UUID player, long now) {
        List<Siphon> list = siphons.get(player);
        if (list == null) return List.of();
        if (list.removeIf(s -> s.until() <= now)) setDirty();
        if (list.isEmpty()) siphons.remove(player);
        return list == null ? List.of() : list;
    }

    public double siphoned(UUID player, long now) {
        double sum = 0;
        for (Siphon siphon : siphons(player, now)) sum += siphon.health();
        return sum;
    }

    public void addSiphon(UUID player, Siphon siphon) {
        siphons.computeIfAbsent(player, k -> new ArrayList<>()).add(siphon);
        setDirty();
    }

    /** Ends what siphons have taken from this player (health they lost). Returns whether there was any. */
    public boolean clearLosses(UUID player) {
        List<Siphon> list = siphons.get(player);
        if (list == null || !list.removeIf(s -> s.health() < 0)) return false;
        if (list.isEmpty()) siphons.remove(player);
        setDirty();
        return true;
    }

    // ------------------------------------------------------------------ saving

    private static OmenData load(CompoundTag tag, HolderLookup.Provider provider) {
        OmenData d = new OmenData();
        d.secondsToNext = tag.contains("secondsToNext") ? tag.getLong("secondsToNext") : -1;
        if (tag.contains("active")) d.active = tag.getString("active");
        d.activeSecondsLeft = tag.getLong("activeLeft");
        d.activeSeconds = tag.getLong("activeSeconds");
        for (Tag t : tag.getList("marked", Tag.TAG_COMPOUND)) {
            CompoundTag m = (CompoundTag) t;
            if (m.hasUUID("id")) d.marked.add(new Mark(m.getUUID("id"), m.getString("name")));
        }
        for (Tag t : tag.getList("caches", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (c.hasUUID("id")) d.caches.add(new Cache(c.getUUID("id"), c.getString("dim"), c.getDouble("x"), c.getDouble("y"), c.getDouble("z"),
                    c.getString("item"), c.getLong("fellAt")));
        }
        d.regaliaGiven = tag.getInt("regalia");
        for (Tag t : tag.getList("recentArtifacts", Tag.TAG_STRING)) d.recentArtifacts.add(t.getAsString());
        CompoundTag cooldowns = tag.getCompound("soulCooldowns");
        for (String key : cooldowns.getAllKeys()) {
            try { d.soulCooldownUntil.put(UUID.fromString(key), cooldowns.getLong(key)); } catch (IllegalArgumentException ignored) { }
        }
        CompoundTag siphons = tag.getCompound("siphons");
        for (String key : siphons.getAllKeys()) {
            try {
                List<Siphon> list = new ArrayList<>();
                for (Tag t : siphons.getList(key, Tag.TAG_COMPOUND))
                    list.add(new Siphon(((CompoundTag) t).getDouble("health"), ((CompoundTag) t).getLong("until")));
                if (!list.isEmpty()) d.siphons.put(UUID.fromString(key), list);
            } catch (IllegalArgumentException ignored) { }
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putLong("secondsToNext", secondsToNext);
        if (active != null) tag.putString("active", active);
        tag.putLong("activeLeft", activeSecondsLeft);
        tag.putLong("activeSeconds", activeSeconds);
        ListTag marks = new ListTag();
        for (Mark m : marked) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", m.id());
            c.putString("name", m.name());
            marks.add(c);
        }
        tag.put("marked", marks);
        ListTag list = new ListTag();
        for (Cache cache : caches) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", cache.id());
            c.putString("dim", cache.dim());
            c.putDouble("x", cache.x());
            c.putDouble("y", cache.y());
            c.putDouble("z", cache.z());
            c.putString("item", cache.item());
            c.putLong("fellAt", cache.fellAt());
            list.add(c);
        }
        tag.put("caches", list);
        tag.putInt("regalia", regaliaGiven);
        ListTag recent = new ListTag();
        for (String id : recentArtifacts) recent.add(net.minecraft.nbt.StringTag.valueOf(id));
        tag.put("recentArtifacts", recent);
        CompoundTag cooldowns = new CompoundTag();
        soulCooldownUntil.forEach((id, until) -> cooldowns.putLong(id.toString(), until));
        tag.put("soulCooldowns", cooldowns);
        CompoundTag siphonTag = new CompoundTag();
        siphons.forEach((id, entries) -> {
            ListTag l = new ListTag();
            for (Siphon s : entries) {
                CompoundTag c = new CompoundTag();
                c.putDouble("health", s.health());
                c.putLong("until", s.until());
                l.add(c);
            }
            siphonTag.put(id.toString(), l);
        });
        tag.put("siphons", siphonTag);
        return tag;
    }
}
