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
    PHASE_DASH(true), TIME_SNARE(true), CHAIN_LIGHTNING(true), CROWN_NOVA(true),
    PERMAFROST(true), CORONA(true),
    // Hypercrown moves beyond each gem's first (see CrownMoves)
    SHADOWSTALK(true), BLACK_HOLE(true), REAP(true), SHADOW_SUMMON(true), POCKET_DIMENSION(true), SHOOTING_STAR(true);
    // NOTE: CrownPlayerData.usedMask keeps a bit per ability in a long: past 64 abilities it needs more.

    public final boolean active;

    Ability(boolean active) { this.active = active; }

    public String key() { return name().toLowerCase(Locale.ROOT); }

    public String langKey() { return "ability.hypercrown." + key(); }

    /** The Crown of Tactics' own abilities; every other one is the Hypercrown's and comes from a gem set in it. */
    public boolean tactical() {
        return this == HYPERSTEP || this == HYPERBREAK || this == CROWN_GUARD || this == TACTICAL_AWARENESS;
    }

    public static final List<Ability> ACTIVES = Arrays.stream(values()).filter(a -> a.active).toList();
}
