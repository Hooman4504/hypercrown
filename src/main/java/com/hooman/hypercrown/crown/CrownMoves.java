package com.hooman.hypercrown.crown;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.world.item.ItemStack;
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
        later(CatastropheGem.VOID_EMERALD, Ability.BLACK_HOLE, Ability.POCKET_DIMENSION, Ability.HYPERWARP);
        later(CatastropheGem.CELESTIAL_SAPPHIRE, Ability.GUIDING_LIGHT, Ability.SHOOTING_STAR, Ability.TRUE_ORBITAL);
        later(CatastropheGem.FROST_TOPAZ, Ability.ZERO_HOOK, Ability.GLACIATE, Ability.WHITEOUT);
        later(CatastropheGem.APOCALYPTIC_RUBY, Ability.THIRD_LAW, Ability.LIFTOFF, Ability.ATOMIC);
        // The Energy Beam was the Celestial Sapphire's first move; it is the Thunder Diamond's second now.
        later(CatastropheGem.THUNDER_DIAMOND, Ability.ENERGY_BEAM, Ability.SPEEDBLITZ, Ability.OVERDRIVE);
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

    // ------------------------------------------------------------------ progression

    /**
     * Whether a gem's later moves have to be unlocked ({@code crownProgression}): each gem's second, third and fourth move
     * in the crown are unlocked in turn with a Crown Upgrader I, II and III. Off, every move works as soon as its gem is set.
     */
    public static boolean progression() {
        return !com.hooman.hypercrown.config.HypercrownConfig.SPEC.isLoaded() || com.hooman.hypercrown.config.HypercrownConfig.CROWN_PROGRESSION.get();
    }

    /** How many of a gem's moves are unlocked in this crown (1 to {@link #COUNT}): its first always is. */
    public static int unlocked(ItemStack crown, CatastropheGem gem) {
        if (!progression()) return COUNT;
        Map<String, Integer> unlocks = crown.get(ModRegistries.CROWN_UNLOCKS.get());
        int later = unlocks == null ? 0 : unlocks.getOrDefault(gem.id(), 0);
        return 1 + Math.max(0, Math.min(COUNT - 1, later));
    }

    /** Whether this move of a gem is unlocked in this crown. */
    public static boolean unlocked(ItemStack crown, CatastropheGem gem, int slot) {
        return slot < unlocked(crown, gem);
    }

    /** Whether a Hypercrown ability is unlocked in this crown (anything that isn't a later move always is). */
    public static boolean unlocked(ItemStack crown, Ability ability) {
        CatastropheGem gem = CrownGems.source(ability);
        if (gem == null) return true;
        int slot = slotOf(ability);
        return slot <= 0 || unlocked(crown, gem, slot);
    }

    /** Sets how many of a gem's later moves are unlocked in this crown (0 to 3). */
    public static void setUnlocked(ItemStack crown, CatastropheGem gem, int later) {
        Map<String, Integer> unlocks = new java.util.HashMap<>(crown.getOrDefault(ModRegistries.CROWN_UNLOCKS.get(), Map.of()));
        int clamped = Math.max(0, Math.min(COUNT - 1, later));
        if (clamped == 0) unlocks.remove(gem.id());
        else unlocks.put(gem.id(), clamped);
        if (unlocks.isEmpty()) crown.remove(ModRegistries.CROWN_UNLOCKS.get());
        else crown.set(ModRegistries.CROWN_UNLOCKS.get(), Map.copyOf(unlocks));
    }

    /** Unlocks every move of every gem in this crown (tests, screenshots, and operators). */
    public static void unlockAll(ItemStack crown) {
        for (CatastropheGem gem : CatastropheGem.values()) setUnlocked(crown, gem, COUNT - 1);
    }

    /** The Crown Upgrader's tier a move needs (its slot: I for the second, II the third, III the fourth); 0 for the first. */
    public static int tier(int slot) {
        return Math.max(0, Math.min(COUNT - 1, slot));
    }
}
