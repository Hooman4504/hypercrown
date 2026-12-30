package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.gem.GemTuning;
import com.hooman.hypercrown.gem.Railgun;

/**
 * Balance constants for the forged weapons, in one place like {@link GemTuning}. Damage values are before the
 * {@code gemDamageMultiplier}, {@code playerDamageFromGems} and boss-cap settings. Times are in ticks.
 */
public final class WeaponTuning {
    private WeaponTuning() {}

    /**
     * Whether the forged weapons have their full power ({@code forgedWeaponsFullPower}): their first damage and every move.
     * Without it each keeps one move that makes it its own, and the numbers marked LIGHT below are used.
     */
    public static boolean fullPower() {
        try {
            return com.hooman.hypercrown.config.HypercrownConfig.FORGED_WEAPONS_FULL_POWER.get();
        } catch (IllegalStateException notLoaded) {
            return false;
        }
    }

    /** {@code full} with full power, {@code light} without. */
    public static double pick(double full, double light) { return fullPower() ? full : light; }
    public static int pick(int full, int light) { return fullPower() ? full : light; }

    // Without full power: Starcaster's star hits this hard, and comes back this slowly.
    public static final double STAR_LIGHT_SCALE = 0.5;
    public static final int STAR_COOLDOWN_LIGHT = 1200;
    // Apocalypse Blade: the flame crescent (no fireball on hit, no Meltdown).
    public static final double BLAZE_DAMAGE_LIGHT = 5;
    // Void Reaper: its rifts' damage, as a share of SLASH_DAMAGE.
    public static final double SLASH_LIGHT_SCALE = 0.5;
    // Diamondback: how many stages it has.
    public static final int RAIL_STAGES_LIGHT = 2;
    // Helioscope: the ray.
    public static final double RAY_MIN_DAMAGE_LIGHT = 3, RAY_MAX_DAMAGE_LIGHT = 7;
    public static final double FLARE_IMPACT_DAMAGE_LIGHT = 11, FLARE_DAMAGE_LIGHT = 7;
    // Event Horizon: the collapse, and the cooldown (the hole takes no blocks).
    public static final double HOLE_BLAST_DAMAGE_LIGHT = 12;
    public static final int HORIZON_COOLDOWN_LIGHT = 1200;
    // Gale Dancer: a target flung into a wall.
    public static final double GUST_WALL_DAMAGE_LIGHT = 6;

    /** How many of the Diamondback's stages can be charged. */
    public static int railStages() { return fullPower() ? RAIL_STAGES.length : RAIL_STAGES_LIGHT; }

    // Starcaster: the reeled-in bobber calls down shells, then a star, whose size is a roll (see StarStrike.Tier).
    public static final double CAST_SPEED = 2.4, SHELL_RADIUS = 4, SHELL_DAMAGE = 14;
    public static final double SHOCK_SPEED = 2.5, SHOCK_LIFT = 0.55;
    /** Chance of a comet and of a supernova, and what each level of Luck of the Sea adds to each. */
    public static final double COMET_CHANCE = 0.27, SUPERNOVA_CHANCE = 0.08, STAR_LUCK_CHANCE = 0.07;
    /** A hooked target stops being followed this long before impact: the last chance to get clear. */
    public static final int STRIKE_COMMIT = 10;
    /** The length of the charge sound at normal pitch. */
    public static final int STAR_CHARGE_TICKS = 40;
    public static final int SHELL_CRATER = 2, SHELL_CRATER_DEPTH = 2, STAR_COOLDOWN = 400;
    public static final int MODE_STAR_SHELL = 0, MODE_STAR_SHOCK = 1;

    // Apocalypse Blade: every full swing throws a burning arc; a charged slam is a small nuclear blast.
    public static final double BLAZE_RANGE = 7, BLAZE_DAMAGE = 12, BLAZE_HALF_ANGLE = 60;
    public static final double HIT_BLAST_RADIUS = 3.5, HIT_BLAST_DAMAGE = 10;
    public static final double MELTDOWN_REACH = 9, MELTDOWN_CORE_RADIUS = 6, MELTDOWN_RADIUS = 14, MELTDOWN_CORE_DAMAGE = 60, MELTDOWN_EDGE_DAMAGE = 28;
    public static final float MELTDOWN_VISUAL_RADIUS = 20;
    public static final int MELTDOWN_CHARGE = 30, MELTDOWN_CRATER = 7, MELTDOWN_CRATER_DEPTH = 3, MELTDOWN_COOLDOWN = 800, MELTDOWN_VISUAL_TICKS = 320;

    // Void Reaper: sharpened swings cut small, fast rifts that leave terrain alone.
    public static final double SLASH_LENGTH = 24, SLASH_SPEED = 4.5, SLASH_START = 2, SLASH_HALF_WIDTH = 3.4, SLASH_HALF_HEIGHT = 1.0;
    public static final double SLASH_OPEN_DISTANCE = 3, SLASH_DAMAGE = 8, SLASH_PULL_RADIUS = 5, SLASH_PULL = 0.12;
    public static final int SLASH_SCAR_TICKS = 14, SHARPEN_TICKS = 600, SHARPEN_COOLDOWN = 1200;
    /** After stepping through a rift, ticks until the scythe can do it again. */
    public static final int RIFT_STEP_COOLDOWN = 30;

    // Diamondback: diamonds in, four stages of charge, the last as strong as the Thunder Diamond itself.
    /** Charge ticks to reach the stage, diamonds spent, cooldown after firing, and the shot. */
    public record RailStage(int chargeTicks, int diamonds, int cooldown, Railgun.Profile shot) {}

    public static final RailStage[] RAIL_STAGES = {
            // Tap fire: 8 damage, so four quick taps (four diamonds) do a little less than one Stage II shot. No terrain damage.
            new RailStage(0, 1, 10, new Railgun.Profile(64, 0.6, 0, 0, 1, 0, 0, 0, 8, 0, 0, 0, 2.5, 0.25, 0, 0.1, 0f, 0, 26)),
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
    public static final double RAY_RANGE = 96, RAY_INFLATE = 0.3, RAY_MIN_DAMAGE = 4, RAY_MAX_DAMAGE = 12, RAY_SUNLIT_SCALE = 1.5;
    public static final int RAY_FOCUS_TICKS = 60, RAY_DAMAGE_INTERVAL = 4;
    public static final float RAY_MAX_HARDNESS = 30f;
    /** The held ray heats a spot this many blocks out from where it lands (1: three by three), this much a tick at the middle. */
    public static final int RAY_SPOT = 1, RAY_HEAT = 2;
    // The flare (hold attack): a star at the glass that charges for FLARE_CHARGE ticks and then fires on its own, a blast
    // where it lands, then a ray that pours out all the stored light while the button is held, a full reserve lasting
    // FLARE_TICKS.
    public static final int FLARE_CHARGE = 20, FLARE_TICKS = 60, FLARE_INTERVAL = 4, FLARE_COOLDOWN = 80;
    public static final double FLARE_IMPACT_DAMAGE = 18, FLARE_IMPACT_RADIUS = 4, FLARE_CRATER = 1.5, FLARE_DAMAGE = 12, FLARE_WIDTH = 1.0;
    public static final int MODE_FLARE_STAR = 0, MODE_FLARE_BLAST = 1, MODE_FLARE_RAY = 2;

    // Event Horizon: an Ender Pearl-fed guided missile that becomes a black hole. Turn rates are in degrees a tick.
    public static final double ROCKET_LAUNCH_SPEED = 2.2, ROCKET_CRUISE_SPEED = 1.9, ROCKET_BOOST = 0.14, ROCKET_RECOIL = 1.1, ROCKET_TAIL = 1.0;
    public static final double ROCKET_LOOK_TURN = 5, ROCKET_LOCK_TURN = 10, ROCKET_TERMINAL_RANGE = 40, ROCKET_LEAD_MAX = 30, ROCKET_FUSE = 2.5, ROCKET_LOFT_MIN = 24, ROCKET_LOFT = 0.4, ROCKET_LOFT_MAX = 40;
    public static final double HORIZON_LOCK_RANGE = 200, HORIZON_LOCK_INFLATE = 1, HORIZON_LOCK_SLOP = 3;
    public static final float HORIZON_SCOPE_FOV = 0.3f;
    /** Degrees: a creature this close to the sight's center is acquired, and one already being tracked is kept within the wider cone. */
    public static final double HORIZON_ASSIST_CONE = 5, HORIZON_STICKY_CONE = 14;
    public static final int HORIZON_ENTITY_LOCK_TICKS = 12;
    public static final int HORIZON_LOCK_TICKS = 25, HORIZON_LOCK_GRACE = 6, HORIZON_SCOPE_DELAY = 4;
    public static final double HOLE_RADIUS = 16, HOLE_HORIZON = 2.5, HOLE_PULL_EDGE = 0.06, HOLE_PULL_CENTER = .26;
    public static final double HOLE_HORIZON_DAMAGE = 16, HOLE_SWALLOW_RADIUS = 10, HOLE_BLAST_RADIUS = 10, HOLE_BLAST_DAMAGE = 34;
    public static final float HOLE_MAX_HARDNESS = 5f;
    /** Lock warning: ticks between beeps at its slowest, blocks of range per tick of that gap, and the range over which the pitch climbs. */
    public static final int WARNING_SLOWEST = 12;
    public static final double WARNING_RANGE_PER_TICK = 8, WARNING_PITCH_RANGE = 120;
    public static final int ROCKET_LIFE = 100, HOLE_TICKS = 140, HOLE_MAX_BLOCKS = 3500, HOLE_BLOCKS_PER_TICK = 60, HORIZON_COOLDOWN = 240;
    /**
     * The Event Horizon's Ender Pearl round (sneak as you fire, or no missiles left): flies straight, bursts for a little
     * damage, and leaves a black hole that only pulls for a moment. No lock, no terrain. Caught in your own burst, you're
     * thrown up and away unhurt (PEARL_JUMP is the launch speed at the center).
     */
    public static final double PEARL_SPEED = 3.0, PEARL_BLAST_RADIUS = 3, PEARL_BLAST_DAMAGE = 6, PEARL_HOLE_RADIUS = 5, PEARL_JUMP = 1.15;
    public static final int PEARL_HOLE_TICKS = 30, PEARL_COOLDOWN = 40, PEARL_LIFE = 60;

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
    // The Void Emerald's: the crown's Black Hole (growing, closing early, collapsing).
    public static final int MODE_CROWN_HOLE = 0, MODE_CROWN_HOLE_CLOSE = 1, MODE_CROWN_HOLE_BLAST = 2;
    public static final int MODE_CLOCK = 0, MODE_COLLAPSE = 1, MODE_ECHO = 2, MODE_ECHO_STRIKE = 3;
}
