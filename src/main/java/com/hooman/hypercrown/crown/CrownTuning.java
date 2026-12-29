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


    // Blink (Void Emerald). Its range is config (blinkDistance).
    public static final double BLINK_BURST_RADIUS = 4.0, BLINK_BURST_DAMAGE = 12.0;

    // Lightning Rush (Thunder Diamond, move 1; see ability.LightningRush): up to RUSH_DASHES dashes of RUSH_LENGTH blocks where
    // the wearer looks, within RUSH_WINDOW ticks of the first. Whoever is within RUSH_WIDTH of the way takes RUSH_DAMAGE, and
    // lightning leaps from each to up to RUSH_LEAPS others within RUSH_LEAP blocks, for RUSH_LEAP_DAMAGE.
    public static final double RUSH_LENGTH = 12, RUSH_WIDTH = 1.2, RUSH_DAMAGE = 8, RUSH_LEAP = 7, RUSH_LEAP_DAMAGE = 5;
    public static final int RUSH_DASHES = 3, RUSH_WINDOW = 80, RUSH_LEAPS = 3;

    // Speedblitz (Thunder Diamond, move 3; see ability.Speedblitz). On for BLITZ_TICKS; each hit in a row on one target brings
    // that many afterimages, striking for BLITZ_DAMAGE from ECHO_FIRST ticks on, one every ECHO_EVERY. The count is lost after
    // BLITZ_LAPSE without a hit. Hit BLITZ_HITS is the speedblitz: BLITZ_GATHER ticks as the afterimages surround the target,
    // BLITZ_ZAPS zaps of BLITZ_DAMAGE, one every BLITZ_ZAP_EVERY, and at BLITZ_FINISH_AT a last blow of BLITZ_LAST_DAMAGE that
    // launches it (BLITZ_LAUNCH); the wearer comes out BLITZ_BEHIND blocks behind it.
    public static final double BLITZ_DAMAGE = 1.5, BLITZ_LAST_DAMAGE = 8, BLITZ_LAUNCH = 0.7, BLITZ_BEHIND = 1.5;
    public static final int BLITZ_TICKS = 240, BLITZ_HITS = 6, BLITZ_LAPSE = 60, ECHO_FIRST = 4, ECHO_EVERY = 3, BLITZ_GATHER = 6,
            BLITZ_ZAPS = 12, BLITZ_ZAP_EVERY = 2, BLITZ_FINISH_AT = 34;

    // Overdrive (Thunder Diamond, move 4, an ultimate; see ability.Overdrive). For OVERDRIVE_TICKS, within OVERDRIVE_RADIUS of the
    // wearer, everyone else is OVERDRIVE_SLOW slower and shots not the wearer's fly at OVERDRIVE_SHOTS of their speed; the wearer
    // moves OVERDRIVE_SPEED and attacks OVERDRIVE_ATTACK faster, and what they hit can be hurt again OVERDRIVE_HURT_TICKS later
    // (not the usual 10). The key again: OVERCHARGE_TICKS of charging, slowing to a stop over the first OVERCHARGE_STOP_TICKS
    // and turning at most OVERCHARGE_TURN degrees a tick, then a shot OVERCHARGE_WIDTH out from its line, up to OVERCHARGE_RANGE
    // long (stopped by solid blocks), for tuning.overdrive.damage, that throws whoever it hits back (OVERCHARGE_SHOVE).
    public static final double OVERDRIVE_RADIUS = 20, OVERDRIVE_SLOW = 0.35, OVERDRIVE_SHOTS = 0.5, OVERDRIVE_SPEED = 0.35, OVERDRIVE_ATTACK = 0.5;
    public static final double OVERCHARGE_TURN = 0.9, OVERCHARGE_RANGE = 100, OVERCHARGE_WIDTH = 1.75, OVERCHARGE_SHOVE = 1.6;
    public static final int OVERDRIVE_TICKS = 240, OVERDRIVE_HURT_TICKS = 4, OVERCHARGE_TICKS = 60, OVERCHARGE_STOP_TICKS = 16, OVERBEAM_TICKS = 56;

    // Whiteout (Frost Topaz, move 4, an ultimate; see ability.Whiteout): a blizzard about the wearer, moving with them,
    // WHITEOUT_RADIUS out, for WHITEOUT_TICKS (gathering over the first WHITEOUT_BUILD_TICKS). It hurts no one: inside it,
    // everyone but the wearer and their team sees next to nothing but white. It buries the ground in snow (up to
    // WHITEOUT_SNOW_PER_TICK columns tried a tick) and freezes water; every ICEFALL_INTERVAL ticks ICEFALL_COUNT (or one
    // more) great icicles fall, ICEFALL_FALL_TICKS from the clouds to the ground, mostly near foes, each blasting a crater
    // ICEFALL_CRATER blocks about or standing as a spire of ice (forming first in the storm for ICEFALL_FORM_TICKS, and a
    // spire building up a layer a tick), and throwing what is within ICEFALL_REACH out
    // (ICEFALL_SHOVE), slowed for ICEFALL_SLOW_TICKS. As it ends, everyone still inside freezes in place for
    // WHITEOUT_FREEZE_TICKS.
    public static final double WHITEOUT_RADIUS = 48, ICEFALL_CRATER = 2.5, ICEFALL_REACH = 4, ICEFALL_SHOVE = 0.9;
    public static final int WHITEOUT_TICKS = 600, WHITEOUT_BUILD_TICKS = 60, WHITEOUT_SNOW_PER_TICK = 40, ICEFALL_INTERVAL = 20,
            ICEFALL_COUNT = 2, ICEFALL_FORM_TICKS = 8, ICEFALL_FALL_TICKS = 14, ICEFALL_SLOW_TICKS = 40, WHITEOUT_FREEZE_TICKS = 20;

    // ATOMIC (Apocalyptic Ruby, move 4, an ultimate; see ability.Atomic). For ATOMIC_CHARGE_TICKS the wearer is lifted
    // (ATOMIC_LIFT blocks a tick) and held, creatures and items within ATOMIC_PULL_RADIUS drawn in (ATOMIC_PULL a tick on the
    // ground, ATOMIC_PULL_AIR of it in the air); then ATOMIC_HUSH_TICKS of silence, and the blast: tuning.atomic.damage within
    // ATOMIC_CORE, fading to nothing at ATOMIC_REACH, times ATOMIC_COVER behind solid blocks outside the core, landing as its
    // front passes. The crater is ATOMIC_CRATER blocks about its middle. After it, no crown moves for ATOMIC_SPENT_TICKS.
    public static final double ATOMIC_CORE = 16, ATOMIC_REACH = 64, ATOMIC_COVER = 0.5, ATOMIC_FRONT_SPEED = 4, ATOMIC_SHOVE = 2.2;
    public static final double ATOMIC_PULL_RADIUS = 32, ATOMIC_PULL = 0.05, ATOMIC_PULL_AIR = 0.22, ATOMIC_LIFT = 0.05;
    public static final double ATOMIC_WARNED = 256, ATOMIC_TITLED = 128, ATOMIC_SEEN = 192;
    public static final int ATOMIC_CHARGE_TICKS = 100, ATOMIC_HUSH_TICKS = 16, ATOMIC_CRATER = 12, ATOMIC_CRATER_DEPTH = 7,
            ATOMIC_SPENT_TICKS = 600, ATOMIC_FALL_TICKS = 200, ATOMIC_VISUAL_TICKS = 1300;

    // Permafrost Bow (Frost Topaz, move 1; see ability.PermafrostBow): a bow of ice in the hand they hold, BOW_ARROWS arrows,
    // gone when they are spent or after BOW_TICKS (not while drawn). Let go, it shoots by how long it was held: a shot (one
    // arrow), full in BOW_DRAW_TICKS (weaker and slower before); held BOW_HEAVY_TICKS, a heavy shot of two; held
    // BOW_GREAT_TICKS with all four left, a great shot of all four. Each shot's speed (blocks a tick, at full draw), damage
    // (times the crown's power) and Slowness (amplifier, ticks) below, in that order. An arrow flies at most BOW_FLIGHT_TICKS.
    // Where one lands, fire goes out within BOW_QUENCH_RADIUS; what it hits gliding falls out of the glide and can't glide
    // again for BOW_GROUND_TICKS.
    public static final int BOW_ARROWS = 4, BOW_TICKS = 300, BOW_DRAW_TICKS = 10, BOW_HEAVY_TICKS = 30, BOW_GREAT_TICKS = 80,
            BOW_GROUND_TICKS = 60, BOW_FLIGHT_TICKS = 100;
    public static final double[] BOW_SPEED = {6, 8, 10}, BOW_DAMAGE = {9, 17, 32};
    public static final int[] BOW_ARROWS_USED = {1, 2, 4}, BOW_SLOW_AMPLIFIER = {1, 2, 2}, BOW_SLOW_TICKS = {60, 80, 100};
    public static final double BOW_QUENCH_RADIUS = 6;
    // The great shot's launch and impact: the archer recoils GREAT_RECOIL; what stands within GREAT_LAUNCH_RADIUS ahead of
    // the bow is shoved GREAT_LAUNCH_PUSH along the shot. Where it lands a frost blast: within GREAT_BLAST_RADIUS,
    // GREAT_BLAST_DAMAGE (times the crown's power; not to what the arrow hit, which took the shot), thrown out
    // GREAT_BLAST_PUSH (less toward the edge) and up, and Slowness II for GREAT_BLAST_SLOW_TICKS.
    public static final double GREAT_RECOIL = 0.7, GREAT_LAUNCH_RADIUS = 4, GREAT_LAUNCH_PUSH = 1.1,
            GREAT_BLAST_RADIUS = 5, GREAT_BLAST_DAMAGE = 6, GREAT_BLAST_PUSH = 1.5;
    public static final int GREAT_BLAST_SLOW_TICKS = 60;

    // Zero Hook (Frost Topaz, move 2): the hook flies HOOK_SPEED blocks a tick. A creature it catches takes HOOK_DAMAGE and is
    // pulled over HOOK_PULL_TICKS to HOOK_STOP blocks in front of the wearer; terrain pulls the wearer in at up to
    // HOOK_SELF_SPEED a tick, letting go HOOK_STOP blocks short (or holds them on a swing for up to HOOK_SWING_TICKS). Thrown
    // at least WAVE_DOWN_DEGREES down at the ground WAVE_MIN_DROP or more blocks below, it dives them to the ground; sneaking,
    // they slam: the wave runs out WAVE_RADIUS blocks in WAVE_TICKS: WAVE_DAMAGE, thrown up (WAVE_LIFT a tick), Slowness II
    // for WAVE_SLOW_TICKS. The further the dive fell, the further it reaches (WAVE_RADIUS from WAVE_MIN_DROP up to
    // WAVE_BIG_RADIUS from WAVE_BIG_DROP, always as fast, so a bigger one takes longer) and the bigger its ice grows toward
    // the edge; it hurts most at the middle, WAVE_DAMAGE, down to WAVE_EDGE_DAMAGE at the edge.
    public static final double HOOK_SPEED = 4.0, HOOK_DAMAGE = 8.0, HOOK_STOP = 2.0, HOOK_SELF_SPEED = 2.2;
    public static final int HOOK_PULL_TICKS = 12, HOOK_SELF_TICKS = 60, HOOK_SWING_TICKS = 160;
    // The chain's strain: from HOOK_STRAIN_AFTER ticks into a pull, a tick in which the wearer comes less than
    // HOOK_STRAIN_PROGRESS blocks nearer the hook (caught on a block) adds one; a better tick takes two off. At
    // HOOK_SNAP_STRAIN the chain snaps and lets them go.
    public static final int HOOK_STRAIN_AFTER = 4, HOOK_SNAP_STRAIN = 6;
    public static final double HOOK_STRAIN_PROGRESS = 0.2;
    public static final double WAVE_RADIUS = 8.0, WAVE_BIG_RADIUS = 14.0, WAVE_DAMAGE = 12.0, WAVE_EDGE_DAMAGE = 5.0, WAVE_LIFT = 0.75, WAVE_DOWN_DEGREES = 65, WAVE_MIN_DROP = 2,
            WAVE_BIG_DROP = 24;
    public static final int WAVE_TICKS = 6, WAVE_SLOW_TICKS = 80, WAVE_SLOW_AMPLIFIER = 1;
    // A hold only counts once the key has been down HOOK_HOLD_TICKS (a hook that gets there sooner waits that long before it
    // pulls or swings, hauls or swings a creature down). A slam needs a fall of more than SLAM_MIN_DROP blocks; hooked at
    // the top of the ground that far below but not steeply enough for the dive, it pulls them all the way down and the wave
    // runs out ahead of them, a cone CONE_DEGREES wide reaching CONE_REACH times as far as the ring's.
    public static final int HOOK_HOLD_TICKS = 6;
    public static final double SLAM_MIN_DROP = 5.0, CONE_DEGREES = 60, CONE_REACH = 1.5, CONE_PUSH = 0.9, CONE_LIFT = 0.35;
    // Under the escape lock, terrain only holds them toward a fight: a player they could hurt within LOCK_PLAYER_RANGE of
    // them, with the hook's spot within LOCK_HOOK_RANGE of that player.
    public static final double LOCK_PLAYER_RANGE = 16, LOCK_HOOK_RANGE = 12;
    // Pulled along flat ground (the hook at most SLIDE_LEVEL blocks up or down, SLIDE_MIN_DISTANCE or more away, from the
    // ground), they are pulled flat and slide on as on ice when it lets go, for up to SLIDE_TICKS or until they slow to
    // SLIDE_STOP a tick, sneak or jump.
    public static final double SLIDE_LEVEL = 2.0, SLIDE_MIN_DISTANCE = 8.0, SLIDE_FRICTION = 0.98, SLIDE_STOP = 0.15;
    public static final int SLIDE_TICKS = 60;
    // A creature caught in the air (FLING_AIR blocks or more over the ground) waits CATCH_TICKS on the key: pressed again
    // and held, the hook freezes REEL_FREEZE_TICKS, then reels it in from REEL_START up to REEL_MAX a tick over
    // REEL_RAMP_TICKS, for REEL_TICKS at most. It is drawn toward where the wearer looks (keeping REEL_KEEP of its speed, a
    // pull of REEL_PULL toward that point, REEL_TOP_SPEED at most), and its speed across the chain throws it out (REEL_OUT
    // times that speed squared over the chain's length, a tick); thrown out REEL_SNAP_EXTRA past where it was, the chain
    // snaps. Where they look reaches it REEL_LAG_PER_BLOCK ticks later for every block of chain (a whip: the swing runs out
    // along it, so the further out it is, the later it follows). Driven into the ground at REEL_SLAM_SPEED or more, it
    // slams: an ice burst FLING_RADIUS across, FLING_DAMAGE
    // from FLING_NEAR blocks out plus FLING_PER_BLOCK a block further (FLING_MAX at most), FLING_EDGE_DAMAGE at its edge.
    public static final double FLING_AIR = 1.5, FLING_RADIUS = 3.0, FLING_DAMAGE = 6.0, FLING_NEAR = 4.0, FLING_PER_BLOCK = 0.5,
            FLING_MAX = 14.0, FLING_EDGE_DAMAGE = 4.0;
    public static final int CATCH_TICKS = 10, REEL_FREEZE_TICKS = 6, REEL_RAMP_TICKS = 60, REEL_TICKS = 100;
    public static final double REEL_START = 0.02, REEL_MAX = 0.9, REEL_KEEP = 0.85, REEL_PULL = 0.25, REEL_TOP_SPEED = 3.5,
            REEL_OUT = 1.0, REEL_SNAP_EXTRA = 6.0, REEL_SLAM_SPEED = 0.5, REEL_LAG_PER_BLOCK = 0.4;
    /** How many ticks of the wearer's look the reel keeps, for its lag (enough for the hook's full range). */
    public static final int REEL_LOOKS = 24;
    // Glaciate (Frost Topaz, move 3): an ice hammer, spear or shield, gone after one use or ICE_MELT_TICKS. The hammer hits
    // for HAMMER_DAMAGE plus a mace's bonus for falling onto the target (at most HAMMER_SMASH_MAX), and every hit (or a
    // slam) sets off a shockwave, SHOCK_RADIUS blocks, SHOCK_DAMAGE, thrown up, Slowness II for SHOCK_SLOW_TICKS. The spear
    // reaches SPEAR_REACH blocks and hits for SPEAR_DAMAGE plus SPEAR_SPEED_BONUS for each block a tick the wielder is
    // moving toward the target, SPEAR_MAX at most; held out (right-click), it strikes the first thing ahead within its reach
    // that the wielder is closing on at BRACE_MIN_SPEED blocks a tick or more. The shield takes the next hit.
    public static final int ICE_MELT_TICKS = 600, SHOCK_SLOW_TICKS = 60;
    public static final double HAMMER_DAMAGE = 6, HAMMER_SMASH_MAX = 24, SHOCK_RADIUS = 5, SHOCK_DAMAGE = 6,
            SPEAR_REACH = 5, SPEAR_DAMAGE = 7, SPEAR_SPEED_BONUS = 5, SPEAR_MAX = 25,
            BRACE_MIN_SPEED = 0.25;

    // Corona (Solar Opal)
    public static final double CORONA_RADIUS = 6.0, CORONA_DAMAGE = 5.0;
    public static final int CORONA_TICKS = 160, CORONA_INTERVAL = 10, CORONA_IGNITE_SECONDS = 3;

    // Phase Dash (Shadow Amethyst)
    public static final double DASH_LENGTH = 14.0, DASH_WIDTH = 1.5, DASH_DAMAGE = 24.0;
    public static final int DASH_BLIND_TICKS = 40;

    // Black Hole (Void Emerald, move 2): opened this far ahead, it can be held for HOLE_GROW_TICKS, growing all the while:
    // its singularity from HOLE_CORE_START to HOLE_CORE_FULL across (radius: half a player's height, then a player's), its
    // pull from HOLE_REACH_START to HOLE_REACH_FULL, players pulled HOLE_PLAYER_PULL times as hard. A player falling into it
    // collapses it: HOLE_DAMAGE_PER_SECOND for each second it was held, within HOLE_COLLAPSE_RADIUS. Anything else at the
    // singularity takes HOLE_DAMAGE every HOLE_DAMAGE_INTERVAL ticks.
    public static final double HOLE_DISTANCE = 6.0, HOLE_REACH_START = 6.0, HOLE_REACH_FULL = 40.0, HOLE_CORE_START = 0.45, HOLE_CORE_FULL = 0.9;
    public static final double HOLE_PULL_EDGE = 0.07, HOLE_PULL_CENTER = 0.3, HOLE_PLAYER_PULL = 1.5, HOLE_DAMAGE = 6.0;
    public static final double HOLE_DAMAGE_PER_SECOND = 2.0, HOLE_COLLAPSE_RADIUS = 3.0;
    public static final int HOLE_GROW_TICKS = 300, HOLE_DAMAGE_INTERVAL = 8;

    // REAP (Shadow Amethyst, move 4): when the chains on the arms and head come (after the legs, at once), when the reel
    // begins, when they snap (and the blow lands), and how long the whole is drawn for. Its range and share are config.
    public static final int REAP_ARMS_AT = 10, REAP_REEL_AT = 42, REAP_SNAP_AT = 60, REAP_VISUAL_TICKS = 80;

    // Hyperwarp (Void Emerald, move 4, an ultimate): space cracks about its wearer for WARP_WINDUP_TICKS (held still) while
    // the far end loads, waiting up to WARP_LOAD_TICKS more for it; it lands them on the nearest safe place within
    // WARP_NUDGE blocks of where they chose. Arriving, it throws back what is within WARP_SHOVE_RADIUS and tells everyone
    // within WARP_HEARD blocks who has arrived (the shatter is heard as far). How far out it reaches is config.
    public static final int WARP_WINDUP_TICKS = 60, WARP_LOAD_TICKS = 200, WARP_NUDGE = 16, WARP_HEARD = 256;
    public static final double WARP_SHOVE_RADIUS = 6.0, WARP_SHOVE = 1.6;
    // A grand warp (one at least WARP_GRAND_DISTANCE blocks long, arriving at least WARP_GRAND_AIR blocks up in open air)
    // cracks for WARP_GRAND_WINDUP_TICKS, space cracking at the far end too, heard WARP_RIFT_HEARD blocks off; it opens a
    // hole WARP_HOLE_RADIUS blocks about its middle there, open for WARP_HOLE_TICKS.
    public static final int WARP_GRAND_DISTANCE = 256, WARP_GRAND_AIR = 8, WARP_GRAND_WINDUP_TICKS = 100, WARP_RIFT_HEARD = 320, WARP_HOLE_TICKS = 70;
    public static final double WARP_HOLE_RADIUS = 4.5;

    // True Orbital (Celestial Sapphire, move 4, an ultimate): ORBITAL_CHARGE_TICKS after the target is picked (a column of
    // light rising from the wearer), a beam ORBITAL_BEAM_RADIUS about its middle comes down from the sky and bores down to
    // deepslate, hitting everything in it at once (its damage is config); a crater ORBITAL_CRATER_RADIUS about its middle
    // at the top, up to ORBITAL_FLUNG of its blocks flung out; a shockwave out to ORBITAL_SHOCK_RADIUS, up to
    // ORBITAL_SHOCK_DAMAGE, setting things alight for ORBITAL_BURN_SECONDS. Heard ORBITAL_HEARD blocks off. If the far end
    // isn't loaded by then, it waits up to ORBITAL_LOAD_TICKS more.
    public static final double ORBITAL_BEAM_RADIUS = 2.5, ORBITAL_CRATER_RADIUS = 8.0, ORBITAL_CRATER_DEPTH = 5.0;
    public static final double ORBITAL_SHOCK_RADIUS = 12.0, ORBITAL_SHOCK_DAMAGE = 24.0, ORBITAL_SHOCK_SHOVE = 1.8;
    public static final int ORBITAL_CHARGE_TICKS = 20, ORBITAL_LOAD_TICKS = 200, ORBITAL_FLUNG = 48, ORBITAL_BURN_SECONDS = 6;
    public static final int ORBITAL_HEARD = 512, ORBITAL_VISUAL_TICKS = 160;

    // Guiding Light (Celestial Sapphire, move 2): a swing that would miss hits the creature nearest the crosshair within
    // GUIDE_CONE degrees of where the wearer looks and in sight (its reach is config); shots fired while it lasts curve
    // onto the creature nearest the crosshair within GUIDE_SHOT_CONE degrees, turning GUIDE_TURN of the way each tick
    // (all the way once within GUIDE_LOCK blocks), for at most GUIDE_SHOT_TICKS.
    public static final double GUIDE_CONE = 70, GUIDE_SHOT_CONE = 35, GUIDE_TURN = 0.35, GUIDE_LOCK = 6;
    public static final int GUIDE_SHOT_TICKS = 200;

    // Anchor (Tectonic Jade)
    public static final double ANCHOR_QUAKE_RADIUS = 5.0, ANCHOR_QUAKE_DAMAGE = 10.0;

    // Weather Control (Wind Sapphire)
    public static final double TEMPEST_RADIUS = 24.0, TEMPEST_DAMAGE = 16.0;
    public static final int TEMPEST_STRIKES = 5;

    // Time Snare (Time Quartz)
    public static final double SNARE_RADIUS = 12.0;
    public static final int SNARE_TICKS = 120;

    // Star Wheel (Celestial Sapphire, move 1; ability.StarWheel, entity.StarWheelEntity). A spinning star of energy, two
    // blocks across (tip to tip), thrown flat STAR_RANGE blocks straight out (slowing as it goes) and straight back. What it
    // meets (a creature or a block) it hits for STAR_DAMAGE and bounces off: going out, it goes on out the new way for the
    // rest of its run; coming home, it keeps STAR_BOUNCE of its speed and comes round to the hand. Each creature takes it
    // once a throw. The key pressed while it is out opens a catch window, STAR_CATCH_WINDOW ticks on the first throw and
    // STAR_WINDOW_STEP fewer each throw after (not under STAR_WINDOW_MIN): reaching the thrower inside it, it is struck
    // straight back out where they look, STAR_SPEED_STEP faster than the first throw per throw (1x, 1.5x, 2x, 2.5x) and
    // STAR_DAMAGE_STEP times as hard, up to STAR_THROWS throws. A window that closes first drops it; never pressed, it
    // waits STAR_LINGER ticks at the hand for a late press.
    public static final double STAR_RANGE = 20, STAR_DAMAGE = 8, STAR_DAMAGE_STEP = 1.25, STAR_SPEED_STEP = 0.5, STAR_HIT_RADIUS = 1.0;
    public static final double STAR_KNOCKBACK = 0.4, STAR_FLIGHT_BOOST = 1.0, STAR_BOUNCE = 0.75, STAR_SIZE = 1.0;
    public static final int STAR_OUT_TICKS = 15, STAR_THROWS = 4, STAR_CATCH_WINDOW = 10, STAR_WINDOW_STEP = 2, STAR_WINDOW_MIN = 4, STAR_LINGER = 3, STAR_LIFE = 200;
    // Thrown from a Shooting Star in flight, it is a comet instead: it takes all its thrower's speed (they stop dead in the
    // air) and fires straight where they look at that speed plus COMET_SPEED_ADD (at least COMET_MIN_SPEED blocks a tick),
    // never coming back. On the first creature or block it meets, or COMET_RANGE blocks out, it bursts in a shockwave
    // COMET_REACH blocks out, hitting for COMET_DAMAGE and throwing by COMET_SHOVE (each from the first figure at a standstill
    // to the second at the flight's top speed).
    public static final double COMET_SPEED_ADD = 2.0, COMET_MIN_SPEED = 3.0, COMET_RANGE = 80;
    public static final double COMET_DAMAGE_MIN = 10, COMET_DAMAGE_MAX = 22, COMET_REACH_MIN = 3, COMET_REACH_MAX = 6;
    public static final double COMET_SHOVE_MIN = 0.9, COMET_SHOVE_MAX = 1.8;
}
