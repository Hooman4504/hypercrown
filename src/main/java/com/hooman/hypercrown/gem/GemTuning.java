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
    public static final double ORBITAL_SHOCK_RADIUS = 45, ORBITAL_SHOCK_DAMAGE = 16, ORBITAL_SHOCK_SHOVE = 3;
    public static final int ORBITAL_CRATER = 10, ORBITAL_CRATER_DEPTH = 3, ORBITAL_FIRE_RADIUS = 12;

    // Apocalyptic Ruby: tiered blast.
    public static final double NUKE_CORE_RADIUS = 12, NUKE_MID_RADIUS = 30, NUKE_EDGE_RADIUS = 50;
    public static final double NUKE_CORE_DAMAGE = 180, NUKE_MID_DAMAGE = 90, NUKE_EDGE_DAMAGE = 30;
    public static final int NUKE_WITHER_TICKS = 300, NUKE_SLOW_TICKS = 200, NUKE_CRATER = 18, NUKE_CRATER_DEPTH = 6;

    // Void Emerald: 1 s wind-up, then a horizontal rift travels the line (see RiftShape). Speed is blocks per tick.
    public static final double VOID_LENGTH = 50, VOID_DAMAGE = 120, VOID_SPEED = 1.5, VOID_START = 3;
    public static final double VOID_HALF_WIDTH = 6, VOID_HALF_HEIGHT = 1.75, VOID_OPEN_DISTANCE = 8;
    /** How far the crescent's tips trail behind and droop below its center, as fractions of its half width. */
    public static final double VOID_TIP_SWEEP = 1.45, VOID_TIP_DROOP = 0;
    public static final double VOID_PULL_RADIUS = 9, VOID_PULL = 0.16;
    public static final float VOID_MAX_HARDNESS = 30f;
    public static final int VOID_MAX_BLOCKS = 1800, VOID_SCAR_TICKS = 100, VOID_DEBRIS_TICKS = 14;

    // Thunder Diamond: charged railgun.
    public static final double THUNDER_RANGE = 100, THUNDER_LINE_RADIUS = 1.5, THUNDER_PRIMARY = 70, THUNDER_CHAIN = 40;
    public static final double THUNDER_CHAIN_RANGE = 8, THUNDER_CHAIN_FALLOFF = 0.75;
    public static final int THUNDER_CHAIN_JUMPS = 4, THUNDER_BORE_BLOCKS = 48;
    /** The tunnel (see Railgun): radius, blocks it takes to flare to that size, and the swell at each shock node. */
    public static final double THUNDER_BORE_RADIUS = 3, THUNDER_FLARE = 10, THUNDER_NODE_SPACING = 14, THUNDER_NODE_SWELL = 1.5;
    public static final double THUNDER_ENTRY_BLAST = 5, THUNDER_STOP_BLAST = 8, THUNDER_BLAST = 35;
    public static final double THUNDER_SHOCK_RADIUS = 6, THUNDER_SHOCK_PUSH = 1.1, THUNDER_SHAKE_RADIUS = 28, THUNDER_RECOIL = 0.9;
    public static final float THUNDER_MAX_HARDNESS = 50f;
    public static final int THUNDER_MAX_BLOCKS = 4500, THUNDER_TRAIL_TICKS = 70;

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

    // ------------------------------------------------------------------ offhand passives and abilities (see GemPowers)
    // Ability cooldowns are in seconds, before quality (GemQuality), enhancement (x0.8) and abilityCooldownMultiplier.

    // Celestial Sapphire: Starmark (full-charge melee hits make the target glow) / Guiding Star.
    public static final int STARMARK_TICKS = 80, GUIDE_GLOW_TICKS = 160, GUIDE_SPEED_TICKS = 120, GUIDE_COOLDOWN = 30;
    public static final double GUIDE_RANGE = 24, GUIDE_ALLY_RADIUS = 16;

    // Apocalyptic Ruby: Ember Heart (less fire damage) / Overheat (Strength I and burning hits, then Weakness).
    public static final double EMBER_FIRE_SCALE = 0.75;
    public static final int OVERHEAT_TICKS = 120, OVERHEAT_IGNITE_SECONDS = 3, OVERHEAT_AFTER_TICKS = 80, OVERHEAT_COOLDOWN = 35;

    // Void Emerald: Void Pull (drops and experience drift to you) / Fold (swap places with a target).
    public static final double DRIFT_RADIUS = 6, DRIFT_SPEED = 0.06, FOLD_RANGE = 16;
    public static final int FOLD_COOLDOWN = 25;

    // Thunder Diamond: Static (built by sprinting and hits; Speed I from half charge) / Arc Dash (spends it).
    public static final int STATIC_MAX = 100, STATIC_PER_SECOND = 2, STATIC_PER_HIT = 8, STATIC_DECAY = 1, STATIC_SPEED_AT = 50;
    public static final int ARC_MIN_STATIC = 30, ARC_COOLDOWN = 8, ARC_SLOW_TICKS = 20;
    public static final double ARC_BASE_DISTANCE = 4, ARC_EXTRA_DISTANCE = 8, ARC_BASE_DAMAGE = 2, ARC_EXTRA_DAMAGE = 6, ARC_HIT_RADIUS = 1.5;

    // Frost Topaz: Rime Skin (no powder-snow freezing; melee attackers chilled) / Ice Wall.
    public static final int RIME_CHILL_TICKS = 30, RIME_CHILL_INTERVAL = 60, ICE_WALL_TICKS = 100, ICE_WALL_COOLDOWN = 20;
    public static final int ICE_WALL_WIDTH = 5, ICE_WALL_HEIGHT = 3, ICE_WALL_DISTANCE = 3;

    // Solar Opal: Sunlit (gathers sunlight and mends in the sun) / Radiant Flash (spends it).
    public static final int SUN_STORE_MAX = 100, SUN_PER_SECOND = 2, SUN_HEAL_INTERVAL = 100, FLASH_MIN_SUN = 25, FLASH_BLIND_TICKS = 40;
    public static final int FLASH_IGNITE_SECONDS = 4, FLASH_COOLDOWN = 25;
    public static final double SUN_HEAL = 1, FLASH_RADIUS = 6, FLASH_HEAL_PER_SUN = 1 / 25.0;

    // Shadow Amethyst: Umbral (invisible while sneaking in the dark) / Shadowstep (behind a target, next hit harder).
    public static final int UMBRAL_LIGHT = 7, UMBRAL_REFRESH_TICKS = 30, UMBRAL_LOCKOUT_TICKS = 60, SHADOWSTEP_STRIKE_TICKS = 60;
    public static final int SHADOWSTEP_COOLDOWN = 22;
    public static final double SHADOWSTEP_RANGE = 12, SHADOWSTEP_BONUS = 4;

    // Tectonic Jade: Stoneblood (knockback resistance while standing) / Earthen Bulwark.
    public static final double STONEBLOOD_RESISTANCE = 0.4;
    public static final int BULWARK_TICKS = 80, BULWARK_COOLDOWN = 30;

    // Wind Sapphire: Featherfall (falls count for less) / Updraft.
    public static final double FEATHERFALL_BLOCKS = 6, FEATHERFALL_SCALE = 0.5, UPDRAFT_LIFT = 1.1, UPDRAFT_PUSH_RADIUS = 4, UPDRAFT_PUSH = 0.8;
    public static final int UPDRAFT_SLOW_FALL_TICKS = 60, UPDRAFT_COOLDOWN = 15;

    // Time Quartz: Borrowed Time (crown, gem and ultimate cooldowns 10% shorter) / Moment Anchor (mark a spot, return to it).
    public static final double BORROWED_TIME_SCALE = 0.9, ANCHOR_RANGE = 48;
    public static final int ANCHOR_TICKS = 120, ANCHOR_COOLDOWN = 25;
}
