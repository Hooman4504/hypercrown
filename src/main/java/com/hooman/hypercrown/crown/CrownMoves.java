package com.hooman.hypercrown.crown;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.gem.CatastropheGem;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/**
 * Each gem's moveset in the Hypercrown: four moves, on the crown's four move keys while the crown is switched to that gem
 * ({@link CrownGems#active}). Each gem's first move is the crown ability it has always given; the others are added here
 * as they are made (see the design sheet), and any still to be made are shown as a work in progress.
 */
public final class CrownMoves {
    private CrownMoves() {}

    /** How many moves a gem has (and how many move keys there are). */
    public static final int COUNT = 4;

    /** The moves after each gem's first, by gem: index 0 here is move 2 (null where it is still to come). */
    private static final Map<CatastropheGem, Ability[]> LATER = new EnumMap<>(CatastropheGem.class);

    static {
        later(CatastropheGem.SHADOW_AMETHYST, Ability.SHADOWSTALK, Ability.SHADOW_SUMMON, Ability.REAP);
        later(CatastropheGem.VOID_EMERALD, Ability.BLACK_HOLE, Ability.POCKET_DIMENSION, null);
        later(CatastropheGem.CELESTIAL_SAPPHIRE, null, Ability.SHOOTING_STAR, null);
    }

    private static void later(CatastropheGem gem, @Nullable Ability second, @Nullable Ability third, @Nullable Ability fourth) {
        LATER.put(gem, new Ability[]{second, third, fourth});
    }

    /** The ability behind one of a gem's moves, or null for a move still to be made. */
    public static @Nullable Ability move(CatastropheGem gem, int slot) {
        if (slot == 0) return CrownGems.grant(gem).active();
        Ability[] later = LATER.get(gem);
        return later == null || slot < 1 || slot > later.length ? null : later[slot - 1];
    }

    /** The gem whose moveset holds this ability among its later moves, or null. */
    static @Nullable CatastropheGem laterSource(Ability ability) {
        for (Map.Entry<CatastropheGem, Ability[]> entry : LATER.entrySet())
            for (Ability later : entry.getValue()) if (later == ability) return entry.getKey();
        return null;
    }

    /** Which move of its gem an ability is (0 to {@link #COUNT} - 1), or -1 if it is none of the crown's. */
    public static int slotOf(Ability ability) {
        CatastropheGem gem = CrownGems.source(ability);
        if (gem == null) return -1;
        for (int i = 0; i < COUNT; i++) if (move(gem, i) == ability) return i;
        return -1;
    }

    /** The name of a move: the ability's, or "work in progress". */
    public static String langKey(CatastropheGem gem, int slot) {
        Ability ability = move(gem, slot);
        return ability == null ? "move.hypercrown.wip" : ability.langKey();
    }
}
