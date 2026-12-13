package com.hooman.hypercrown.crown;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Hyperswap Module, set into a Hypercrown: it adds a slot to the crown's gem bar, after its gems, that the crown can be
 * switched to like a gem. Its four keys hold whichever moves its wearer put on them in Crown Powers, from any of the
 * crown's gems (each move once, and only moves unlocked in the crown), so moves of different gems can be used without
 * switching. A move is the same move wherever it is used from: one cooldown. On the Hyperswap slot the wearer wears the
 * aura of the gem whose move they used last (until then, that of the move on its first key).
 * <p>
 * All of it is kept on the crown, so it goes with the crown: {@code crown_hyperswap} (present once installed: the four
 * keys' moves by ability key, "" for an empty key), {@code crown_active_gem} set to {@link #ID} while switched to it, and
 * {@code crown_hyperswap_aura} (the gem last used from it).
 */
public final class Hyperswap {
    private Hyperswap() {}

    /** What {@code crown_active_gem} holds while the crown is switched to the Hyperswap slot. */
    public static final String ID = "hyperswap";

    /** Whether a Hyperswap Module is set in this crown. */
    public static boolean installed(ItemStack crown) {
        return crown.has(ModRegistries.CROWN_HYPERSWAP.get());
    }

    /** Sets a module into the crown, its keys empty. The caller has already checked it isn't there already. */
    public static void install(ItemStack crown) {
        crown.set(ModRegistries.CROWN_HYPERSWAP.get(), List.of("", "", "", ""));
    }

    /** Whether the crown is switched to the Hyperswap slot (it must have the module, and a gem to use). */
    public static boolean on(ItemStack crown) {
        return installed(crown) && ID.equals(crown.get(ModRegistries.CROWN_ACTIVE_GEM.get())) && CrownGems.count(crown) > 0;
    }

    /** Switches the crown to the Hyperswap slot. Returns false without the module. */
    public static boolean select(ItemStack crown) {
        if (!installed(crown) || CrownGems.count(crown) == 0) return false;
        crown.set(ModRegistries.CROWN_ACTIVE_GEM.get(), ID);
        return true;
    }

    /** The moves on the Hyperswap slot's four keys (null for an empty key, or one that is no longer the crown's). */
    public static Ability[] keys(ItemStack crown) {
        Ability[] keys = new Ability[CrownMoves.COUNT];
        List<String> saved = crown.get(ModRegistries.CROWN_HYPERSWAP.get());
        if (saved == null) return keys;
        for (int i = 0; i < Math.min(keys.length, saved.size()); i++) {
            Ability ability = byKey(saved.get(i));
            if (assignable(crown, ability)) keys[i] = ability;
        }
        return keys;
    }

    /** The move on one of the Hyperswap slot's keys, or null. */
    public static @Nullable Ability key(ItemStack crown, int slot) {
        return slot < 0 || slot >= CrownMoves.COUNT ? null : keys(crown)[slot];
    }

    /** Which of the Hyperswap slot's keys holds this move, or -1. */
    public static int keyOf(ItemStack crown, Ability ability) {
        Ability[] keys = keys(crown);
        for (int i = 0; i < keys.length; i++) if (keys[i] == ability) return i;
        return -1;
    }

    /**
     * Whether a move can go on a Hyperswap key in this crown: a move of the crown's (made), its gem set in the crown, and
     * unlocked there.
     */
    public static boolean assignable(ItemStack crown, @Nullable Ability ability) {
        if (ability == null || !ability.active || ability.tactical()) return false;
        CatastropheGem gem = CrownGems.source(ability);
        return gem != null && CrownMoves.slotOf(ability) >= 0 && CrownGems.has(crown, gem) && CrownMoves.unlocked(crown, ability);
    }

    /**
     * Puts a move on one of the Hyperswap slot's keys (or clears the key, for null). A move is on one key at most: put on
     * another, it leaves the one it was on. The caller has already checked {@link #assignable}.
     */
    public static void assign(ItemStack crown, int slot, @Nullable Ability ability) {
        List<String> next = new ArrayList<>();
        Ability[] keys = keys(crown);
        for (int i = 0; i < CrownMoves.COUNT; i++) {
            Ability on = i == slot ? ability : keys[i] == ability ? null : keys[i];
            next.add(on == null ? "" : on.key());
        }
        crown.set(ModRegistries.CROWN_HYPERSWAP.get(), List.copyOf(next));
    }

    /**
     * The move on one of the crown's keys right now: the Hyperswap slot's, while the crown is switched to it; otherwise
     * the active gem's move (null for an empty key, a move still to be made, or a crown with no gems).
     */
    public static @Nullable Ability moveOn(ItemStack crown, int slot) {
        if (on(crown)) return key(crown, slot);
        CrownGems.Socketed active = CrownGems.active(crown);
        return active == null ? null : CrownMoves.move(active.gem(), slot);
    }

    /** The key a move of the crown's is on right now (as {@link #moveOn}), or -1 if it is on none. */
    public static int slotOn(ItemStack crown, Ability ability) {
        if (on(crown)) return keyOf(crown, ability);
        return CrownMoves.slotOf(ability);
    }

    /**
     * The gem whose aura the wearer wears on the Hyperswap slot: the gem of the move they used last from it, while that
     * gem is still in the crown; until then, the gem of the move on its first key (or the first filled), or the crown's
     * first gem.
     */
    public static @Nullable CatastropheGem auraGem(ItemStack crown) {
        CatastropheGem last = CatastropheGem.byId(crown.get(ModRegistries.CROWN_HYPERSWAP_AURA.get()));
        if (last != null && CrownGems.has(crown, last)) return last;
        for (Ability ability : keys(crown)) if (ability != null) return CrownGems.source(ability);
        List<CrownGems.Socketed> gems = CrownGems.of(crown);
        return gems.isEmpty() ? null : gems.get(0).gem();
    }

    /** A move was used from the Hyperswap slot: its gem's aura is the one worn now. */
    public static void used(ItemStack crown, Ability ability) {
        CatastropheGem gem = CrownGems.source(ability);
        if (gem == null || !on(crown) || gem.id().equals(crown.get(ModRegistries.CROWN_HYPERSWAP_AURA.get()))) return;
        crown.set(ModRegistries.CROWN_HYPERSWAP_AURA.get(), gem.id());
    }

    private static @Nullable Ability byKey(String key) {
        if (key == null || key.isEmpty()) return null;
        for (Ability ability : Ability.values()) if (ability.key().equals(key)) return ability;
        return null;
    }
}
