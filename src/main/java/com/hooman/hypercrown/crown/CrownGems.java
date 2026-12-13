package com.hooman.hypercrown.crown;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The catastrophe gems set in a Hypercrown, in the crown's order (the order they were set, until its wearer changes
 * it). The crown has no powers of its own: each gem brings its moves ({@link CrownMoves}) and one or two passives, and
 * every gem makes all of them stronger ({@link #resonance}). Up to {@link #passiveLimit} of its gems' passives work at
 * once, those its wearer chose ({@link #passivesOn}); its moves are those of the one gem it is switched to
 * ({@link #active}), as far as they are unlocked ({@link CrownMoves#unlocked}). A crafted crown has a few sockets;
 * awakening it opens all ten. Gems set in a crown belong to the crown, and work for whoever wears it, and so do the
 * passives chosen and the moves unlocked.
 */
public final class CrownGems {
    private CrownGems() {}

    /** One socket: the gem, and whether it was an enhanced gem (its ability then recovers faster). */
    public record Socketed(CatastropheGem gem, boolean enhanced) {
        String encode() { return enhanced ? gem.id() + "+" : gem.id(); }

        static Socketed decode(String text) {
            boolean enhanced = text.endsWith("+");
            CatastropheGem gem = CatastropheGem.byId(enhanced ? text.substring(0, text.length() - 1) : text);
            return gem == null ? null : new Socketed(gem, enhanced);
        }
    }

    /** What one gem gives the crown: its first move, and its passives. */
    public record Grant(Ability active, List<Ability> passives) {}

    private static final Map<CatastropheGem, Grant> GRANTS = new EnumMap<>(CatastropheGem.class);
    private static final Map<Ability, CatastropheGem> SOURCE = new EnumMap<>(Ability.class);

    static {
        grant(CatastropheGem.CELESTIAL_SAPPHIRE, Ability.ENERGY_BEAM, Ability.FLIGHT);
        grant(CatastropheGem.APOCALYPTIC_RUBY, Ability.CROWN_NOVA, Ability.ELEMENTAL_IMMUNITY, Ability.WEAPON_MASTERY);
        grant(CatastropheGem.VOID_EMERALD, Ability.BLINK, Ability.INSTANT_KILL, Ability.INSTANT_MINING);
        grant(CatastropheGem.THUNDER_DIAMOND, Ability.CHAIN_LIGHTNING, Ability.CRITICAL_MASTERY);
        grant(CatastropheGem.FROST_TOPAZ, Ability.PERMAFROST, Ability.STATUS_IMMUNITY, Ability.DAMAGE_REFLECTION);
        grant(CatastropheGem.SOLAR_OPAL, Ability.CORONA, Ability.SURVIVAL, Ability.AUTO_SMELT);
        grant(CatastropheGem.SHADOW_AMETHYST, Ability.PHASE_DASH, Ability.MOB_PACIFICATION);
        grant(CatastropheGem.TECTONIC_JADE, Ability.ANCHOR, Ability.DAMAGE_REDUCTION, Ability.KNOCKBACK_IMMUNITY);
        grant(CatastropheGem.WIND_SAPPHIRE, Ability.WEATHER_CONTROL, Ability.SPEED);
        grant(CatastropheGem.TIME_QUARTZ, Ability.TIME_SNARE, Ability.INVINCIBILITY_FRAMES);
    }

    private static void grant(CatastropheGem gem, Ability active, Ability... passives) {
        GRANTS.put(gem, new Grant(active, List.of(passives)));
        SOURCE.put(active, gem);
        for (Ability passive : passives) SOURCE.put(passive, gem);
    }

    public static Grant grant(CatastropheGem gem) { return GRANTS.get(gem); }

    /** The gem a Hypercrown ability comes from (its first move, a passive, or a later move), or null for one that isn't the Hypercrown's. */
    public static CatastropheGem source(Ability ability) {
        CatastropheGem gem = SOURCE.get(ability);
        return gem != null ? gem : CrownMoves.laterSource(ability);
    }

    /** The crown's gems in its order. A crown from before it held several keeps its one gem. */
    public static List<Socketed> of(ItemStack crown) {
        List<String> saved = crown.get(ModRegistries.CROWN_GEMS.get());
        if (saved == null) {
            CatastropheGem legacy = CatastropheGem.byId(crown.get(ModRegistries.SOCKETED_CATASTROPHE_GEM.get()));
            if (legacy == null || !crown.is(ModRegistries.HYPERCROWN.get())) return List.of();
            return List.of(new Socketed(legacy, Boolean.TRUE.equals(crown.get(ModRegistries.SOCKETED_GEM_ENHANCED.get()))));
        }
        List<Socketed> gems = new ArrayList<>(saved.size());
        for (String text : saved) {
            Socketed socketed = Socketed.decode(text);
            if (socketed != null && gems.stream().noneMatch(other -> other.gem() == socketed.gem())) gems.add(socketed);
        }
        return gems;
    }

    public static int count(ItemStack crown) { return of(crown).size(); }

    public static Socketed find(ItemStack crown, CatastropheGem gem) {
        for (Socketed socketed : of(crown)) if (socketed.gem() == gem) return socketed;
        return null;
    }

    public static boolean has(ItemStack crown, CatastropheGem gem) { return find(crown, gem) != null; }

    /** Sets a gem in the next socket. The caller has already checked {@link #refusal}. */
    public static void add(ItemStack crown, CatastropheGem gem, boolean enhanced) {
        List<String> next = new ArrayList<>();
        for (Socketed socketed : of(crown)) next.add(socketed.encode());
        next.add(new Socketed(gem, enhanced).encode());
        crown.set(ModRegistries.CROWN_GEMS.get(), List.copyOf(next));
        crown.remove(ModRegistries.SOCKETED_CATASTROPHE_GEM.get());
        crown.remove(ModRegistries.SOCKETED_GEM_ENHANCED.get());
        crown.remove(ModRegistries.SOCKETED_GEM_OWNER.get());
    }

    /**
     * The gem the crown is switched to: its moves are on the crown's keys and its aura is about the wearer. The first gem
     * set, until another is chosen (or if the chosen one is no longer in it); null for a crown with none. While the crown
     * is switched to the Hyperswap slot ({@link Hyperswap#on}), the gem whose aura is worn ({@link Hyperswap#auraGem}):
     * the keys are then the slot's own ({@link Hyperswap#moveOn}).
     */
    public static Socketed active(ItemStack crown) {
        List<Socketed> gems = of(crown);
        if (gems.isEmpty()) return null;
        if (Hyperswap.on(crown)) {
            Socketed aura = find(crown, Hyperswap.auraGem(crown));
            return aura != null ? aura : gems.get(0);
        }
        CatastropheGem chosen = CatastropheGem.byId(crown.get(ModRegistries.CROWN_ACTIVE_GEM.get()));
        for (Socketed socketed : gems) if (socketed.gem() == chosen) return socketed;
        return gems.get(0);
    }

    /** Where the active gem is in the crown's order (0 for none); the Hyperswap slot is after the gems (the count). */
    public static int activeIndex(ItemStack crown) {
        if (Hyperswap.on(crown)) return count(crown);
        Socketed active = active(crown);
        return active == null ? 0 : Math.max(0, of(crown).indexOf(active));
    }

    /** Switches the crown to one of its gems (off the Hyperswap slot, if it was on it). Returns false if the gem isn't set in it. */
    public static boolean select(ItemStack crown, CatastropheGem gem) {
        if (!has(crown, gem)) return false;
        crown.set(ModRegistries.CROWN_ACTIVE_GEM.get(), gem.id());
        return true;
    }

    /**
     * The gem {@code steps} places on from the active one, going round (the crown's order), the Hyperswap slot after the
     * last gem if the crown has the module: null for that slot (and for a crown with no gems).
     */
    public static Socketed step(ItemStack crown, int steps) {
        List<Socketed> gems = of(crown);
        if (gems.isEmpty()) return null;
        int slots = gems.size() + (Hyperswap.installed(crown) ? 1 : 0);
        int to = Math.floorMod(activeIndex(crown) + steps, slots);
        return to < gems.size() ? gems.get(to) : null;
    }

    /**
     * Moves one of the crown's gems to another place in its order (clamped to the ends). The order is the crown's own:
     * its studs, its halo's stars and the blades on its wearer's back follow it. Returns false if the gem isn't set in it.
     */
    public static boolean move(ItemStack crown, CatastropheGem gem, int to) {
        List<Socketed> gems = new ArrayList<>(of(crown));
        Socketed moving = find(crown, gem);
        if (moving == null) return false;
        gems.remove(moving);
        gems.add(Math.max(0, Math.min(gems.size(), to)), moving);
        List<String> next = new ArrayList<>();
        for (Socketed socketed : gems) next.add(socketed.encode());
        crown.set(ModRegistries.CROWN_GEMS.get(), List.copyOf(next));
        crown.remove(ModRegistries.SOCKETED_CATASTROPHE_GEM.get());
        crown.remove(ModRegistries.SOCKETED_GEM_ENHANCED.get());
        crown.remove(ModRegistries.SOCKETED_GEM_OWNER.get());
        return true;
    }

    /** Whether the crown has been awakened at the Dragon Egg: it then carries the world's crown record. */
    public static boolean awakened(ItemStack crown) {
        return crown.has(ModRegistries.CROWN_ID.get()) || crown.has(ModRegistries.OWNER.get());
    }

    /** How many gems this crown can hold: a few as crafted, all ten once awakened. */
    public static int capacity(ItemStack crown) {
        int all = CatastropheGem.values().length;
        if (awakened(crown) || !HypercrownConfig.SPEC.isLoaded()) return all;
        return Math.min(all, HypercrownConfig.UNAWAKENED_SOCKETS.get());
    }

    /** The message key for why this gem can't be set in this crown, or null if it can. */
    public static String refusal(ItemStack crown, CatastropheGem gem) {
        if (has(crown, gem)) return "message.hypercrown.crown.gem_already_set";
        if (count(crown) >= capacity(crown))
            return awakened(crown) ? "message.hypercrown.crown.sockets_full" : "message.hypercrown.crown.sockets_full_unawakened";
        return null;
    }

    // ------------------------------------------------------------------ passives

    /** How many of the crown's passives can be on at once ({@code crownPassiveLimit}). */
    public static int passiveLimit() {
        return HypercrownConfig.SPEC.isLoaded() ? HypercrownConfig.CROWN_PASSIVE_LIMIT.get() : 4;
    }

    /** Every passive the crown's gems bring, in the crown's order (each gem's in its own order). */
    public static List<Ability> passives(ItemStack crown) {
        List<Ability> all = new ArrayList<>();
        for (Socketed socketed : of(crown)) all.addAll(grant(socketed.gem()).passives());
        return all;
    }

    /**
     * The crown's passives that are on: those its wearer chose ({@code crown_passives}), or until they choose, the first
     * {@link #passiveLimit} in the crown's order. Never more than the limit, and only passives of gems set in it.
     */
    public static List<Ability> passivesOn(ItemStack crown) {
        int limit = passiveLimit();
        List<Ability> all = passives(crown);
        List<String> chosen = crown.get(ModRegistries.CROWN_PASSIVES.get());
        if (chosen == null) return List.copyOf(all.subList(0, Math.min(limit, all.size())));
        List<Ability> on = new ArrayList<>();
        for (Ability passive : all) if (on.size() < limit && chosen.contains(passive.key())) on.add(passive);
        return on;
    }

    public static boolean passiveOn(ItemStack crown, Ability passive) {
        return passivesOn(crown).contains(passive);
    }

    /** Whether the wearer has chosen this crown's passives (otherwise the first few in its order are on). */
    public static boolean passivesChosen(ItemStack crown) {
        return crown.has(ModRegistries.CROWN_PASSIVES.get());
    }

    /** Sets which of the crown's passives are on. The caller has already checked they are its own and within the limit. */
    public static void choosePassives(ItemStack crown, List<Ability> on) {
        crown.set(ModRegistries.CROWN_PASSIVES.get(), on.stream().map(Ability::key).toList());
    }

    /**
     * How strong the crown's scaled powers are for this many gems: 55% with one, 5% more for each after it, the whole
     * of it with all ten. Abilities that are simply on or off (flight, immunities) don't scale.
     */
    public static double resonance(int gems) {
        if (gems <= 0) return 0;
        return Math.min(1.0, 0.5 + 0.05 * gems);
    }

    public static double resonance(ItemStack crown) { return resonance(count(crown)); }

    /** A gem's colour as 0xRRGGBB, for text and for the glint it leaves on the crown (the same hues its effects use). */
    public static int tint(CatastropheGem gem) {
        return switch (gem) {
            case CELESTIAL_SAPPHIRE -> 0x599EFF;
            case APOCALYPTIC_RUBY -> 0xFF5214;
            case VOID_EMERALD -> 0x8C2EFF;
            case THUNDER_DIAMOND -> 0x73D9FF;
            case FROST_TOPAZ -> 0x8CE0FF;
            case SOLAR_OPAL -> 0xFFB838;
            case SHADOW_AMETHYST -> 0x8026D9;
            case TECTONIC_JADE -> 0x4DE673;
            case WIND_SAPPHIRE -> 0xBFEBFF;
            case TIME_QUARTZ -> 0xD9C7FF;
        };
    }
}
