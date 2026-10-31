package com.hooman.hypercrown.gem;

/**
 * Balance constants for gem activations. Behavior in {@link GemEffects} and the item tooltips both read these,
 * so changing a number here changes the effect and its description together. Damage values are before the
 * {@code gemDamageMultiplier}, {@code playerDamageFromGems} and boss-cap settings.
 */
public final class GemTuning {
    private GemTuning() {}

    public static final double ENHANCED_DAMAGE_SCALE = 1.5;
    public static final double ENHANCED_ZONE_SCALE = 1.25;

    // Celestial Sapphire: designated strike with three zones.
    public static final double ORBITAL_CORE_RADIUS = 6, ORBITAL_MID_RADIUS = 15, ORBITAL_EDGE_RADIUS = 30;
    public static final double ORBITAL_CORE_DAMAGE = 100, ORBITAL_MID_DAMAGE = 55, ORBITAL_EDGE_DAMAGE = 20;
    public static final int ORBITAL_CRATER = 10, ORBITAL_CRATER_DEPTH = 3, ORBITAL_FIRE_RADIUS = 12;

    // Apocalyptic Ruby: tiered blast.
    public static final double NUKE_CORE_RADIUS = 12, NUKE_MID_RADIUS = 30, NUKE_EDGE_RADIUS = 50;
    public static final double NUKE_CORE_DAMAGE = 180, NUKE_MID_DAMAGE = 90, NUKE_EDGE_DAMAGE = 30;
    public static final int NUKE_WITHER_TICKS = 300, NUKE_SLOW_TICKS = 200, NUKE_CRATER = 18, NUKE_CRATER_DEPTH = 6;

    // Void Emerald: 1 s wind-up rift cut.
    public static final double VOID_LENGTH = 50, VOID_HIT_RADIUS = 2.5, VOID_DAMAGE = 120;
    public static final float VOID_MAX_HARDNESS = 30f;
    public static final int VOID_MAX_BLOCKS = 1500;

    // Thunder Diamond: charged railgun.
    public static final double THUNDER_RANGE = 100, THUNDER_LINE_RADIUS = 1.5, THUNDER_PRIMARY = 70, THUNDER_CHAIN = 40;
    public static final double THUNDER_CHAIN_RANGE = 8, THUNDER_CHAIN_FALLOFF = 0.75;
    public static final int THUNDER_CHAIN_JUMPS = 4, THUNDER_BORE_BLOCKS = 8;

    // Frost Topaz: exposure-based chill zone.
    public static final double FROST_RADIUS = 18;
    public static final int FROST_DURATION = 400, FROST_TICKS_PER_LEVEL = 40;

    // Solar Opal: sunlit flare.
    public static final double SOLAR_RADIUS = 28, SOLAR_DAMAGE = 28, SOLAR_UNDEAD_MULTIPLIER = 2;
    public static final int SOLAR_IGNITE_SECONDS = 4, SOLAR_BLIND_TICKS = 80;

    // Shadow Amethyst: gravity well.
    public static final double RIFT_RADIUS = 16, RIFT_PULL_EDGE = 0.10, RIFT_PULL_CENTER = 0.18, RIFT_DAMAGE_PER_SECOND = 2;
    public static final double RIFT_ERODE_RADIUS = 12;
    public static final float RIFT_ERODE_HARDNESS = 5f;
    public static final int RIFT_DURATION = 300, RIFT_ERODE_PER_PULSE = 4;

    // Tectonic Jade: three ground waves.
    public static final double QUAKE_RADIUS = 32, QUAKE_WAVE_DAMAGE = 8, QUAKE_KNOCKBACK = 1.2;
    public static final int QUAKE_WAVES = 3, QUAKE_WAVE_INTERVAL = 20, QUAKE_FISSURES = 20, QUAKE_MAX_BLOCKS = 400;

    // Wind Sapphire: bounded funnel.
    public static final double TORNADO_RADIUS = 8, TORNADO_EYE_RADIUS = 2, TORNADO_LIFT = 0.10, TORNADO_ALLY_RADIUS = 10;
    public static final float TORNADO_MAX_HARDNESS = 3f;
    public static final int TORNADO_HEIGHT = 14, TORNADO_DURATION = 280, TORNADO_BLOCK_INTERVAL = 10, TORNADO_MAX_BLOCKS = 24;
    public static final int TORNADO_SLOW_FALL_TICKS = 60;

    // Time Quartz: stasis.
    public static final double TIME_RADIUS = 24;
    public static final int TIME_DURATION = 120, TIME_AFTER_SLOW_TICKS = 60, TIME_BOSS_SLOW_TICKS = 80;
}
