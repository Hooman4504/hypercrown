package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.gem.GemTuning;
import com.hooman.hypercrown.gem.Railgun;

/**
 * Balance constants for the forged weapons, in one place like {@link GemTuning}. Damage values are before the
 * {@code gemDamageMultiplier}, {@code playerDamageFromGems} and boss-cap settings. Times are in ticks.
 */
public final class WeaponTuning {
    private WeaponTuning() {}

    // Starcaster: the reeled-in bobber calls down shells, then a lance.
    public static final double CAST_SPEED = 2.4, SHELL_RING = 6, SHELL_RADIUS = 4, SHELL_DAMAGE = 14;
    public static final double LANCE_RADIUS = 9, LANCE_CORE_RADIUS = 4, LANCE_CORE_DAMAGE = 55, LANCE_EDGE_DAMAGE = 25;
    public static final int STRIKE_FUSE = 40, STRIKE_SHELLS = 6, SHELL_CRATER = 2, SHELL_CRATER_DEPTH = 2;
    public static final int LANCE_CRATER = 6, LANCE_CRATER_DEPTH = 3, STAR_COOLDOWN = 400;

    // Apocalypse Blade: every full swing throws a burning arc; a charged slam is a small nuclear blast.
    public static final double BLAZE_RANGE = 7, BLAZE_DAMAGE = 12, BLAZE_HALF_ANGLE = 60;
    public static final double HIT_BLAST_RADIUS = 3.5, HIT_BLAST_DAMAGE = 10;
    public static final double MELTDOWN_REACH = 9, MELTDOWN_CORE_RADIUS = 6, MELTDOWN_RADIUS = 14, MELTDOWN_CORE_DAMAGE = 60, MELTDOWN_EDGE_DAMAGE = 28;
    public static final float MELTDOWN_VISUAL_RADIUS = 20;
    public static final int MELTDOWN_CHARGE = 30, MELTDOWN_CRATER = 7, MELTDOWN_CRATER_DEPTH = 3, MELTDOWN_COOLDOWN = 800, MELTDOWN_VISUAL_TICKS = 320;

    // Void Reaper: sharpened swings cut small, fast rifts that leave terrain alone.
    public static final double SLASH_LENGTH = 24, SLASH_SPEED = 4.5, SLASH_START = 2, SLASH_HALF_WIDTH = 3.4, SLASH_HALF_HEIGHT = 1.0;
    public static final double SLASH_OPEN_DISTANCE = 3, SLASH_DAMAGE = 16, SLASH_PULL_RADIUS = 5, SLASH_PULL = 0.12;
    public static final int SLASH_SCAR_TICKS = 14, SHARPEN_TICKS = 300, SHARPEN_COOLDOWN = 900;

    // Diamondback: diamonds in, four stages of charge, the last as strong as the Thunder Diamond itself.
    /** Charge ticks to reach the stage, diamonds spent, cooldown after firing, and the shot. */
    public record RailStage(int chargeTicks, int diamonds, int cooldown, Railgun.Profile shot) {}

    public static final RailStage[] RAIL_STAGES = {
            // Tap fire: 16 damage is 80% of a zombie's 20 health. No terrain damage.
            new RailStage(0, 1, 10, new Railgun.Profile(64, 0.6, 0, 0, 1, 0, 0, 0, 16, 0, 0, 0, 2.5, 0.25, 0, 0.1, 0f, 0, 26)),
            new RailStage(25, 4, 24, new Railgun.Profile(80, 0.85, 8, 1.2, 3, 0, 0, 2, 34, 12, 0, 0, 3.5, 0.5, 10, 0.3, 6f, 300, 40)),
            new RailStage(55, 10, 50, new Railgun.Profile(90, 1.15, 24, 2, 6, 0.8, 3, 5, 60, 22, 22, 2, 5, 0.8, 18, 0.55, 30f, 1800, 55)),
            new RailStage(90, 20, 100, new Railgun.Profile(GemTuning.THUNDER_RANGE, GemTuning.THUNDER_LINE_RADIUS, GemTuning.THUNDER_BORE_BLOCKS,
                    GemTuning.THUNDER_BORE_RADIUS, GemTuning.THUNDER_FLARE, GemTuning.THUNDER_NODE_SWELL, GemTuning.THUNDER_ENTRY_BLAST,
                    GemTuning.THUNDER_STOP_BLAST, 110, 45, 50, GemTuning.THUNDER_CHAIN_JUMPS, GemTuning.THUNDER_SHOCK_RADIUS,
                    GemTuning.THUNDER_SHOCK_PUSH, GemTuning.THUNDER_SHAKE_RADIUS, GemTuning.THUNDER_RECOIL, GemTuning.THUNDER_MAX_HARDNESS,
                    GemTuning.THUNDER_MAX_BLOCKS, GemTuning.THUNDER_TRAIL_TICKS)),
    };
    public static final float RAIL_SCOPE_FOV = 0.25f;

    // Frostmaw: a full-charge throw entombs its target; riptide works anywhere and rain makes it stronger.
    public static final int FROST_FULL_CHARGE = 24, TOMB_TICKS = 50, FROST_THROW_COOLDOWN = 60;
    public static final float FROST_THROW_DAMAGE = 14, FROST_TOMB_BONUS = 6, FROST_SPIN_DAMAGE = 12;
    public static final float RIPTIDE_STRENGTH = 3.0f, RIPTIDE_RAIN_SCALE = 1.6f;
    public static final int RIPTIDE_SPIN_TICKS = 20, RIPTIDE_RAIN_SPIN_TICKS = 30, FROST_WAVE_RADIUS = 13;
    public static final double FROST_WAVE_DAMAGE = 16, FROST_WAVE_SPEED = 1.0;

    // Helioscope: stored sunlight feeds a focused ray.
    public static final int SUN_MAX = 200, SUN_RECHARGE = 13, SUN_EMPTY_COOLDOWN = 100;
    public static final double RAY_RANGE = 96, RAY_INFLATE = 0.3, RAY_MIN_DAMAGE = 3, RAY_MAX_DAMAGE = 9, RAY_SUNLIT_SCALE = 1.5;
    public static final int RAY_FOCUS_TICKS = 60, RAY_DAMAGE_INTERVAL = 4;
    public static final float RAY_MAX_HARDNESS = 30f, HELIO_SCOPE_FOV = 0.4f;

    // Event Horizon: an Ender Pearl-fed guided missile that becomes a black hole. Turn rates are in degrees a tick.
    public static final double ROCKET_LAUNCH_SPEED = 2.2, ROCKET_CRUISE_SPEED = 3.4, ROCKET_BOOST = 0.14, ROCKET_RECOIL = 1.1, ROCKET_TAIL = 1.0;
    public static final double ROCKET_LOOK_TURN = 5, ROCKET_LOCK_TURN = 10, ROCKET_TERMINAL_RANGE = 40, ROCKET_FUSE = 2.5, ROCKET_LOFT_MIN = 24, ROCKET_LOFT = 0.4, ROCKET_LOFT_MAX = 40;
    public static final double HORIZON_LOCK_RANGE = 200, HORIZON_LOCK_INFLATE = 1, HORIZON_LOCK_SLOP = 3;
    public static final float HORIZON_SCOPE_FOV = 0.3f;
    public static final int HORIZON_LOCK_TICKS = 25, HORIZON_LOCK_GRACE = 6, HORIZON_SCOPE_DELAY = 4;
    public static final double HOLE_RADIUS = 16, HOLE_HORIZON = 2.5, HOLE_PULL_EDGE = 0.08, HOLE_PULL_CENTER = 0.34;
    public static final double HOLE_HORIZON_DAMAGE = 7, HOLE_SWALLOW_RADIUS = 13, HOLE_BLAST_RADIUS = 10, HOLE_BLAST_DAMAGE = 34;
    public static final float HOLE_MAX_HARDNESS = 5f;
    public static final int ROCKET_LIFE = 100, HOLE_TICKS = 140, HOLE_MAX_BLOCKS = 3500, HOLE_BLOCKS_PER_TICK = 60, HORIZON_COOLDOWN = 240;

    // Tectonic Breaker: smashes hit far harder than a mace's and shake the ground around them.
    public static final float HAMMER_SMASH_SCALE = 1.75f;
    public static final double SLAM_REACH = 5, SLAM_DOWN_REACH = 9, SLAM_LIFT = 1.25, SLAM_PUSH = 0.9, SLAM_RADIUS = 4, SLAM_DAMAGE = 6;
    public static final double SMASH_MIN_RADIUS = 3, SMASH_MAX_RADIUS = 11, SMASH_RADIUS_PER_BLOCK = 0.35, SMASH_DAMAGE_PER_BLOCK = 1.1, SMASH_MAX_DAMAGE = 44;
    public static final int SLAM_COOLDOWN = 30, SMASH_CRATER_MIN_FALL = 8, SMASH_MAX_CRATER = 6, SMASH_IMPACT_FALL = 16;

    // Gale Dancer: a war fan. Gusts fling and deflect; air steps keep you off the ground.
    public static final double GUST_RANGE = 12, GUST_HALF_ANGLE = 38, GUST_PUSH = 2.2, GUST_LIFT = 0.5, GUST_DAMAGE = 4, GUST_WALL_DAMAGE = 14;
    public static final double AIR_STEP_SPEED = 1.35;
    public static final int GUST_COOLDOWN = 16, AIR_STEPS = 3, AIR_STEP_COOLDOWN = 8, GUST_WALL_WINDOW = 20;
    public static final float FAN_FALL_SCALE = 0.25f;

    // Last Hour: melee hits strike twice; a charged cast makes a sphere of time collapse.
    public static final int ECHO_DELAY = 20, COLLAPSE_CHARGE = 40, COLLAPSE_FUSE = 40, COLLAPSE_COOLDOWN = 1200;
    public static final double COLLAPSE_RANGE = 32, COLLAPSE_RADIUS = 11, COLLAPSE_CORE_DAMAGE = 90, COLLAPSE_EDGE_DAMAGE = 45, COLLAPSE_ARMOR_WEAR = 0.15;
    public static final double FROZEN_HIT_SCALE = 2, ECHO_MAX_BANK = 300;
    public static final float COLLAPSE_MAX_HARDNESS = 50f;

    // Modes of GemVisuals.Kind.WEAPON, sent as radius2 and read per gem.
    public static final int MODE_BLAZE_ARC = 0, MODE_FIREBALL = 1;
    public static final int MODE_HOLE = 0, MODE_HOLE_BLAST = 1, MODE_LAUNCH = 2;
    public static final int MODE_GUST = 0, MODE_AIR_STEP = 1;
    public static final int MODE_CLOCK = 0, MODE_COLLAPSE = 1, MODE_ECHO = 2, MODE_ECHO_STRIKE = 3;
}
