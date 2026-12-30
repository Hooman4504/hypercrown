package com.hooman.hypercrown.bot;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One round of a fight with a sparring bot, as {@link FightTracker} saw it: each side's numbers, health over time with
 * what happened marked on it, how the round ended, and ({@link #tips}) what to work on. Built on the server, sent to
 * the player's game as NBT for the report screen.
 */
public final class FightReport {
    /** What a mark on the timeline is. */
    public static final int HIT = 0, CRIT = 1, MOVE = 2, ITEM = 3, TOTEM = 4, BLAST = 5, BLOCK = 6;
    /** How the round ended, for the player ({@link #you}). */
    public static final int WON = 0, LOST = 1, ENDED = 2;

    /** One side's numbers. */
    public static final class Side {
        public String name = "";
        public int hits, crits, sprintHits, fullHits, swings, attacks, blocked, shieldsBroken, longestCombo;
        public int gapples, ateInReach, pearls, totems, windCharges, rockets, carts;
        public float damage, melee, ranged, blast, other, fall, chargeSum;
        /** Crown moves used, by their name's lang key. */
        public final Map<String, Integer> moves = new LinkedHashMap<>();
        /** The run of hits going now (not saved). */
        int combo;

        public int misses() { return Math.max(0, swings - attacks); }
        public float fullShare() { return hits == 0 ? 0 : fullHits / (float) hits; }
        public float averageCharge() { return hits == 0 ? 0 : chargeSum / hits; }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("name", name);
            int[] ints = {hits, crits, sprintHits, fullHits, swings, attacks, blocked, shieldsBroken, longestCombo, gapples, ateInReach, pearls,
                    totems, windCharges, rockets, carts};
            t.putIntArray("i", ints);
            ListTag floats = new ListTag();
            for (float f : new float[]{damage, melee, ranged, blast, other, fall, chargeSum}) floats.add(net.minecraft.nbt.FloatTag.valueOf(f));
            t.put("f", floats);
            CompoundTag m = new CompoundTag();
            moves.forEach(m::putInt);
            t.put("moves", m);
            return t;
        }

        static Side load(CompoundTag t) {
            Side s = new Side();
            s.name = t.getString("name");
            int[] i = t.getIntArray("i");
            if (i.length >= 16) {
                s.hits = i[0]; s.crits = i[1]; s.sprintHits = i[2]; s.fullHits = i[3]; s.swings = i[4]; s.attacks = i[5]; s.blocked = i[6];
                s.shieldsBroken = i[7]; s.longestCombo = i[8]; s.gapples = i[9]; s.ateInReach = i[10]; s.pearls = i[11]; s.totems = i[12];
                s.windCharges = i[13]; s.rockets = i[14]; s.carts = i[15];
            }
            ListTag f = t.getList("f", Tag.TAG_FLOAT);
            if (f.size() >= 7) {
                s.damage = f.getFloat(0); s.melee = f.getFloat(1); s.ranged = f.getFloat(2); s.blast = f.getFloat(3); s.other = f.getFloat(4);
                s.fall = f.getFloat(5); s.chargeSum = f.getFloat(6);
            }
            CompoundTag m = t.getCompound("moves");
            for (String key : m.getAllKeys()) s.moves.put(key, m.getInt(key));
            return s;
        }
    }

    /** A point on the health timeline. */
    public record Sample(int tick, float you, float them) {}
    /** Something that happened: by the player (side 0) or the bot (side 1). */
    public record Mark(int tick, int side, int kind) {}

    public final Side you = new Side(), them = new Side();
    public final List<Sample> health = new ArrayList<>();
    public final List<Mark> marks = new ArrayList<>();
    public int ticks, outcome = ENDED;
    public float maxYou = 20, maxThem = 20;
    /** Ticks spent with them within 3.5 blocks (both in reach), 3.5 to 8, and further. */
    public int close, mid, far;
    public String cause = "";

    public Side side(int i) { return i == 0 ? you : them; }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.put("you", you.save());
        t.put("them", them.save());
        t.putInt("ticks", ticks);
        t.putInt("outcome", outcome);
        t.putFloat("maxYou", maxYou);
        t.putFloat("maxThem", maxThem);
        t.putIntArray("range", new int[]{close, mid, far});
        t.putString("cause", cause);
        int[] h = new int[health.size() * 3];
        for (int i = 0; i < health.size(); i++) {
            h[i * 3] = health.get(i).tick();
            h[i * 3 + 1] = Float.floatToIntBits(health.get(i).you());
            h[i * 3 + 2] = Float.floatToIntBits(health.get(i).them());
        }
        t.putIntArray("health", h);
        int[] m = new int[marks.size() * 3];
        for (int i = 0; i < marks.size(); i++) {
            m[i * 3] = marks.get(i).tick();
            m[i * 3 + 1] = marks.get(i).side();
            m[i * 3 + 2] = marks.get(i).kind();
        }
        t.putIntArray("marks", m);
        return t;
    }

    public static FightReport load(CompoundTag t) {
        FightReport r = new FightReport();
        Side you = Side.load(t.getCompound("you")), them = Side.load(t.getCompound("them"));
        copy(you, r.you);
        copy(them, r.them);
        r.ticks = t.getInt("ticks");
        r.outcome = t.getInt("outcome");
        r.maxYou = t.getFloat("maxYou");
        r.maxThem = t.getFloat("maxThem");
        int[] range = t.getIntArray("range");
        if (range.length == 3) { r.close = range[0]; r.mid = range[1]; r.far = range[2]; }
        r.cause = t.getString("cause");
        int[] h = t.getIntArray("health");
        for (int i = 0; i + 2 < h.length; i += 3) r.health.add(new Sample(h[i], Float.intBitsToFloat(h[i + 1]), Float.intBitsToFloat(h[i + 2])));
        int[] m = t.getIntArray("marks");
        for (int i = 0; i + 2 < m.length; i += 3) r.marks.add(new Mark(m[i], m[i + 1], m[i + 2]));
        return r;
    }

    private static void copy(Side from, Side to) {
        CompoundTag t = from.save();
        Side s = Side.load(t);
        to.name = s.name;
        to.hits = s.hits; to.crits = s.crits; to.sprintHits = s.sprintHits; to.fullHits = s.fullHits; to.swings = s.swings; to.attacks = s.attacks;
        to.blocked = s.blocked; to.shieldsBroken = s.shieldsBroken; to.longestCombo = s.longestCombo; to.gapples = s.gapples;
        to.ateInReach = s.ateInReach; to.pearls = s.pearls; to.totems = s.totems; to.windCharges = s.windCharges; to.rockets = s.rockets;
        to.carts = s.carts; to.damage = s.damage; to.melee = s.melee; to.ranged = s.ranged; to.blast = s.blast; to.other = s.other;
        to.fall = s.fall; to.chargeSum = s.chargeSum;
        to.moves.putAll(s.moves);
    }

    /** "1:05". */
    public static String time(int ticks) {
        int seconds = ticks / 20;
        return seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }

    // ------------------------------------------------------------------ what to work on

    private record Tip(int weight, Component text) {}

    /** A line of the report's advice: something to work on, or ({@code good}) something that went well. */
    public record Advice(Component text, boolean good) {}

    /**
     * What went wrong, most important first (up to four), then one thing that went well. Each looks at one habit,
     * with enough of the fight to judge it fairly (no tip on crits after two hits).
     */
    public List<Advice> tips() {
        List<Tip> bad = new ArrayList<>(), good = new ArrayList<>();
        Side y = you, t = them;
        String p = "screen.hypercrown.fight.tip.";
        if (y.hits == 0 && t.hits >= 3)
            bad.add(new Tip(100, Component.translatable(p + "no_hits", t.hits)));
        if (y.hits >= 3 && y.fullShare() < 0.75)
            bad.add(new Tip(90 + Math.round((0.75f - y.fullShare()) * 40), Component.translatable(p + "charge", pct(y.fullShare()))));
        if (y.swings >= 8 && y.misses() > y.swings * 0.35)
            bad.add(new Tip(80, Component.translatable(p + "misses", y.misses(), y.swings)));
        if (t.longestCombo >= 4)
            bad.add(new Tip(75 + t.longestCombo * 2, Component.translatable(p + "combo", t.longestCombo)));
        if (y.hits >= 5 && y.crits < y.hits * 0.2)
            bad.add(new Tip(70, Component.translatable(p + "crits", y.crits, y.hits)));
        if (y.hits >= 5 && y.sprintHits < y.hits * 0.3)
            bad.add(new Tip(65, Component.translatable(p + "sprint", y.sprintHits, y.hits)));
        if (y.ateInReach > 0)
            bad.add(new Tip(72, Component.translatable(p + "ate", y.ateInReach)));
        if (t.blocked >= 3 && y.shieldsBroken == 0)
            bad.add(new Tip(78, Component.translatable(p + "shield", t.blocked)));
        if (y.fall >= 6)
            bad.add(new Tip(60 + Math.round(y.fall), Component.translatable(p + "fall", one(y.fall))));
        if (t.blast >= 8)
            bad.add(new Tip(70 + Math.round(t.blast / 2), Component.translatable(p + "blast", one(t.blast))));
        if (t.other >= 10)
            bad.add(new Tip(68 + Math.round(t.other / 3), Component.translatable(p + "moves", one(t.other), movesList(t))));
        if (t.ranged >= 8)
            bad.add(new Tip(62, Component.translatable(p + "ranged", one(t.ranged))));
        int total = Math.max(1, close + mid + far);
        if (ticks > 200 && far > total * 0.5 && y.damage < t.damage)
            bad.add(new Tip(55, Component.translatable(p + "far", pct(far / (float) total))));
        if (t.totems > 0 && outcome != WON)
            bad.add(new Tip(40, Component.translatable(p + "totem", t.totems)));

        if (y.hits >= 4 && y.fullShare() >= 0.85) good.add(new Tip(60, Component.translatable(p + "good_charge", pct(y.fullShare()))));
        if (y.hits >= 4 && y.crits >= y.hits * 0.4) good.add(new Tip(55, Component.translatable(p + "good_crits", y.crits)));
        if (y.longestCombo >= 4) good.add(new Tip(50 + y.longestCombo, Component.translatable(p + "good_combo", y.longestCombo)));
        if (y.shieldsBroken > 0) good.add(new Tip(45, Component.translatable(p + "good_shield", y.shieldsBroken)));
        if (y.blocked >= 3) good.add(new Tip(44, Component.translatable(p + "good_block", y.blocked)));
        if (outcome == WON) good.add(new Tip(30, Component.translatable(p + "good_won", time(ticks))));

        bad.removeIf(tip -> tip.weight() <= 0);
        bad.sort(Comparator.comparingInt(Tip::weight).reversed());
        good.sort(Comparator.comparingInt(Tip::weight).reversed());
        List<Advice> out = new ArrayList<>();
        for (int i = 0; i < Math.min(4, bad.size()); i++) out.add(new Advice(bad.get(i).text(), false));
        if (bad.isEmpty()) out.add(new Advice(Component.translatable(p + "clean"), true));
        if (!good.isEmpty()) out.add(new Advice(good.get(0).text(), true));
        return out;
    }

    private static int pct(float share) { return Math.round(share * 100); }
    private static String one(float value) { return String.format("%.1f", value); }

    private static Component movesList(Side side) {
        if (side.moves.isEmpty()) return Component.translatable("screen.hypercrown.fight.no_moves");
        net.minecraft.network.chat.MutableComponent list = Component.empty();
        boolean first = true;
        for (Map.Entry<String, Integer> move : side.moves.entrySet()) {
            if (!first) list.append(", ");
            first = false;
            list.append(Component.translatable(move.getKey())).append(" ×" + move.getValue());
        }
        return list;
    }

    public static Component moves(Side side) { return movesList(side); }
}
