package com.hooman.hypercrown.ability;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Every crown ability. Used as the key for config toggles, cooldowns, HUD and lang.
 * NOTE: cooldowns are saved by ordinal, so append new entries at the end.
 */
public enum Ability {
    // Passive
    FLIGHT(false), SPEED(false), WEAPON_MASTERY(false), CRITICAL_MASTERY(false), KNOCKBACK_IMMUNITY(false),
    DAMAGE_REDUCTION(false), ELEMENTAL_IMMUNITY(false), STATUS_IMMUNITY(false), SURVIVAL(false),
    INSTANT_MINING(false), AUTO_SMELT(false), DAMAGE_REFLECTION(false), INSTANT_KILL(false),
    MOB_PACIFICATION(false), INVINCIBILITY_FRAMES(false),
    // Active (keybind)
    BLINK(true), ANCHOR(true), ENERGY_BEAM(true), WEATHER_CONTROL(true),
    HYPERSTEP(true), HYPERBREAK(true), CROWN_GUARD(true), TACTICAL_AWARENESS(true),
    PHASE_DASH(true), TIME_SNARE(true), /** Was Chain Lightning (same place, so saved cooldowns carry over). */ LIGHTNING_RUSH(true), /** Was Crown Nova (same place, so saved cooldowns carry over). */ BACKBLAST(true),
    PERMAFROST(true), CORONA(true),
    // Hypercrown moves beyond each gem's first (see CrownMoves)
    SHADOWSTALK(true), BLACK_HOLE(true), REAP(true), SHADOW_SUMMON(true), POCKET_DIMENSION(true), SHOOTING_STAR(true),
    // Ultimates (a gem's fourth move, where it is one)
    HYPERWARP(true), TRUE_ORBITAL(true),
    // More moves beyond each gem's first
    GUIDING_LIGHT(true), ZERO_HOOK(true), GLACIATE(true), WHITEOUT(true), THIRD_LAW(true), LIFTOFF(true),
    // The Celestial Sapphire's first move since the Energy Beam went to the Thunder Diamond
    STAR_WHEEL(true),
    // The Apocalyptic Ruby's fourth move, an ultimate
    ATOMIC(true),
    // The Thunder Diamond's third move, and its fourth, an ultimate
    SPEEDBLITZ(true), OVERDRIVE(true);
    // NOTE: CrownPlayerData.usedMask keeps a bit per ability in a long: past 64 abilities it needs more.

    public final boolean active;

    Ability(boolean active) { this.active = active; }

    public String key() { return name().toLowerCase(Locale.ROOT); }

    public String langKey() { return "ability.hypercrown." + key(); }

    /** The Crown of Tactics' own abilities; every other one is the Hypercrown's and comes from a gem set in it. */
    public boolean tactical() {
        return this == HYPERSTEP || this == HYPERBREAK || this == CROWN_GUARD || this == TACTICAL_AWARENESS;
    }

    /**
     * The crown's ultimates: moves on cooldowns of hours, which count in real time (see {@code CrownPlayerData}), so time
     * the server is off counts toward them too. Hyperwarp and True Orbital pick their target on the crown's map.
     */
    public boolean ultimate() { return this == HYPERWARP || this == TRUE_ORBITAL || this == WHITEOUT || this == ATOMIC || this == OVERDRIVE; }

    /** The ability saved under a key, including keys of abilities since renamed (Crown Nova is now Backblast, Chain Lightning is Lightning Rush), or null. */
    public static @org.jetbrains.annotations.Nullable Ability byKey(@org.jetbrains.annotations.Nullable String key) {
        if (key == null || key.isEmpty()) return null;
        if (key.equals("crown_nova")) return BACKBLAST;
        if (key.equals("chain_lightning")) return LIGHTNING_RUSH;
        for (Ability ability : values()) if (ability.key().equals(key)) return ability;
        return null;
    }

    public static final List<Ability> ACTIVES = Arrays.stream(values()).filter(a -> a.active).toList();
}
