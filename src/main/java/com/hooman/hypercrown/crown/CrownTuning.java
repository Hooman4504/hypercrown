package com.hooman.hypercrown.crown;

/**
 * The crown abilities' numbers, at full resonance (all ten gems; see {@link CrownGems#resonance}). Damage is scaled
 * by resonance and {@code powerScale}, then follows the gem rules: {@code playerDamageFromGems} against players and
 * {@code bossDamageCapPercent} against bosses. The manual reads these same constants.
 */
public final class CrownTuning {
    private CrownTuning() {}

    // Energy Beam (Celestial Sapphire). Its line damage and range are config (beamDamage, beamRange).
    public static final double BEAM_RADIUS = 1.0, BEAM_BLAST_RADIUS = 5.0, BEAM_BLAST_SHARE = 0.5;
    public static final int BEAM_CHARGE_TICKS = 40, BEAM_IGNITE_SECONDS = 5;

    // Crown Nova (Apocalyptic Ruby)
    public static final double NOVA_RADIUS = 10.0, NOVA_DAMAGE = 40.0, NOVA_EDGE_SHARE = 0.5, NOVA_KNOCKBACK = 1.6;
    public static final int NOVA_IGNITE_SECONDS = 4;

    // Blink (Void Emerald). Its range is config (blinkDistance).
    public static final double BLINK_BURST_RADIUS = 4.0, BLINK_BURST_DAMAGE = 12.0;

    // Chain Lightning (Thunder Diamond)
    public static final double CHAIN_DAMAGE = 30.0, CHAIN_FALLOFF = 0.85, CHAIN_RANGE = 28.0, CHAIN_JUMP = 10.0;
    public static final int CHAIN_TARGETS = 6;

    // Permafrost (Frost Topaz)
    public static final double FROST_RADIUS = 12.0, FROST_DAMAGE = 20.0;
    public static final int FROST_SLOW_TICKS = 100;

    // Corona (Solar Opal)
    public static final double CORONA_RADIUS = 6.0, CORONA_DAMAGE = 5.0;
    public static final int CORONA_TICKS = 160, CORONA_INTERVAL = 10, CORONA_IGNITE_SECONDS = 3;

    // Phase Dash (Shadow Amethyst)
    public static final double DASH_LENGTH = 14.0, DASH_WIDTH = 1.5, DASH_DAMAGE = 24.0;
    public static final int DASH_BLIND_TICKS = 40;

    // Black Hole (Void Emerald, move 2): opened this far ahead, it grows for HOLE_GROW_TICKS, pulling from a reach that
    // widens from HOLE_REACH_START to HOLE_REACH_FULL and tearing at what crosses its horizon; past HOLE_BLOCKS_FROM of its
    // growth it tears out blocks too, out to HOLE_SWALLOW_FULL. Full grown, it shudders for HOLE_HOLD_TICKS and collapses.
    public static final double HOLE_DISTANCE = 6.0, HOLE_REACH_START = 5.0, HOLE_REACH_FULL = 18.0, HOLE_CORE_START = 0.4, HOLE_CORE_FULL = 2.6;
    public static final double HOLE_PULL_EDGE = 0.05, HOLE_PULL_CENTER = 0.24, HOLE_DAMAGE = 6.0, HOLE_BLOCKS_FROM = 0.4, HOLE_SWALLOW_FULL = 9.0;
    public static final double HOLE_BLAST_RADIUS = 10.0, HOLE_BLAST_DAMAGE = 36.0, HOLE_SPARE_WEARER = 2.5;
    public static final int HOLE_GROW_TICKS = 240, HOLE_HOLD_TICKS = 20, HOLE_DAMAGE_INTERVAL = 8, HOLE_MAX_BLOCKS = 2500, HOLE_BLOCKS_PER_TICK = 40;
    public static final float HOLE_MAX_HARDNESS = 5f;

    // REAP (Shadow Amethyst, move 4): when the chains on the arms and head come (after the legs, at once), when the reel
    // begins, when they snap (and the blow lands), and how long the whole is drawn for. Its range and share are config.
    public static final int REAP_ARMS_AT = 10, REAP_REEL_AT = 52, REAP_SNAP_AT = 60, REAP_VISUAL_TICKS = 80;

    // Anchor (Tectonic Jade)
    public static final double ANCHOR_QUAKE_RADIUS = 5.0, ANCHOR_QUAKE_DAMAGE = 10.0;

    // Weather Control (Wind Sapphire)
    public static final double TEMPEST_RADIUS = 24.0, TEMPEST_DAMAGE = 16.0;
    public static final int TEMPEST_STRIKES = 5;

    // Time Snare (Time Quartz)
    public static final double SNARE_RADIUS = 12.0;
    public static final int SNARE_TICKS = 120;
}
