package com.hooman.hypercrown.config;

import com.hooman.hypercrown.ability.Ability;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.EnumMap;
import java.util.Map;

/** Server config (world/serverconfig/hypercrown-server.toml). */
public final class HypercrownConfig {
    private static final Map<Ability, ModConfigSpec.BooleanValue> ENABLED = new EnumMap<>(Ability.class);
    private static final Map<Ability, ModConfigSpec.IntValue> COOLDOWN = new EnumMap<>(Ability.class);

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue UNAWAKENED_SOCKETS, AWAKEN_GEMS, CROWN_PASSIVE_LIMIT;
    public static final ModConfigSpec.BooleanValue CROWN_PROGRESSION;
    public static final ModConfigSpec.IntValue GUIDING_LIGHT_SECONDS, GUIDING_LIGHT_SHOT_RANGE;
    public static final ModConfigSpec.DoubleValue GUIDING_LIGHT_REACH;
    public static final ModConfigSpec.BooleanValue SOUL_SHARDS, OMENS, BAD_OMENS;
    public static final ModConfigSpec.IntValue SOUL_COOLDOWN_MINUTES, SOUL_WHISPERS, SOUL_REPAIR_LEVELS, SOUL_SIPHON_MINUTES, SOUL_SIPHON_MAX_HEARTS,
            OMEN_INTERVAL_MINUTES, OMEN_JITTER_MINUTES, OMEN_MIN_PLAYERS, BEQUEST_MIN_PLAYERS, REGALIA_REPAIR_NETHERITE, REGALIA_REPAIR_LEVELS;
    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> DISABLED_OMENS;
    public static final ModConfigSpec.BooleanValue CROWN_ENABLED, ALLOW_TRANSFER, KEEP_ON_DEATH,
            CREATIVE_RITUAL_COUNTS, CROWN_CONTEST, RITUAL_NEEDS_DRAGON_KILL, GUARD_DRAGON_EGG;
    public static final ModConfigSpec.IntValue BOSS_CREDIT_RADIUS, RITUAL_ANNOUNCE_SECONDS;
    public static final ModConfigSpec.IntValue LOGOUT_GRACE_SECONDS, COMBAT_LOG_SECONDS, HOLD_MINUTES_TO_WIN, MIN_OTHER_PLAYERS,
            REVEAL_START_BLOCKS, REVEAL_END_BLOCKS, EGG_REVEAL_BLOCKS;
    public static final ModConfigSpec.BooleanValue CONTEST_BARS, CONTEST_BARS_FOR_EVERYONE;
    public static final ModConfigSpec.DoubleValue PEDESTAL_HOLD_RATE, ASCENSION_COOLDOWN_SCALE;
    public static final ModConfigSpec.IntValue ASCENSION_HOURS;
    public static final ModConfigSpec.BooleanValue NEW_EGG_EACH_SEASON, CHAMPION_TITLES;
    public static final ModConfigSpec.BooleanValue CROWN_WARD;
    public static final ModConfigSpec.BooleanValue GEM_PASSIVES, GEM_ACTIVES, GEM_DEATH_QUALITY_LOSS, STARTER_TIME_QUARTZ, GEM_REMOVE_OLD_DUPLICATES;
    public static final ModConfigSpec.DoubleValue GEM_ACTIVE_COOLDOWN_MULTIPLIER;
    public static final ModConfigSpec.IntValue GEM_REPAIR_LEVELS;
    public static final ModConfigSpec.EnumValue<StarterMode> STARTER_GEM;

    /** How each player gets their first catastrophe gem. */
    public enum StarterMode {
        /** A screen on first join shows every gem; touching the gem reveals, at random, the one the player receives. */
        ROLL,
        /** The server gives one at random on first join, with no screen. */
        RANDOM,
        /** The same screen, but the player picks their gem. */
        PICK,
        /** No starter gems. */
        OFF
    }
    public static final ModConfigSpec.DoubleValue WARD_POINTS, WARD_MAX_HIT_SHARE, WARD_SOLO_FACTOR, WARD_FACTOR_PER_PLAYER, WARD_REGEN,
            WARD_FAST_REGEN, WARD_EXPOSED_REDUCTION, WARD_AFTER_EXPOSED;
    public static final ModConfigSpec.IntValue WARD_REGEN_DELAY_SECONDS, WARD_EXPOSED_SECONDS, WARD_ATTACKER_WINDOW_SECONDS, WARD_MAX_PLAYERS;
    public static final ModConfigSpec.IntValue MAX_CROWNS, RITUAL_XP_LEVELS, BLINK_RANGE, BEAM_RANGE, IFRAME_TICKS;
    public static final ModConfigSpec.IntValue SHADOWSTALK_SECONDS, SHADOWSTALK_COOLDOWN_MAX, SHADOWSTALK_WATCH_RADIUS, ESCAPE_LOCK_SECONDS;
    public static final ModConfigSpec.DoubleValue SHADOWSTALK_STOP_RESISTANCE, REAP_HEALTH_SHARE, EARLY_ULTIMATE_SCALE;
    public static final ModConfigSpec.IntValue REAP_TOTEMS;
    public static final ModConfigSpec.DoubleValue MACE_SMASH_CAP;
    public static final ModConfigSpec.BooleanValue FORGED_WEAPONS_FULL_POWER, BREACH_ONLY_ON_SMASH, UNIQUE_NETHERITE_ARMOR, WEAPON_QUESTS, WEAK_UNTIL_NETHER;
    public static final ModConfigSpec.IntValue REAP_RANGE, SHADOW_SUMMON_MAX_SIZE, SHADOW_SUMMON_REACH, POCKET_GATEWAY_SECONDS, SHOOTING_STAR_SECONDS, REAP_MISS_COOLDOWN, ZERO_HOOK_MISS_COOLDOWN, ZERO_HOOK_WAVE_COOLDOWN, ZERO_HOOK_RANGE;
    public static final ModConfigSpec.IntValue HYPERWARP_LIMIT;
    public static final ModConfigSpec.DoubleValue TRUE_ORBITAL_DAMAGE;
    public static final ModConfigSpec.DoubleValue ATOMIC_DAMAGE;
    public static final ModConfigSpec.DoubleValue OVERDRIVE_DAMAGE;
    /** Shadowstalk's shortest cooldown, in seconds (the same setting as cooldowns.shadowstalk). */
    public static ModConfigSpec.IntValue COOLDOWN_SHADOWSTALK_FALLBACK;
    public static final ModConfigSpec.DoubleValue POWER_SCALE, SPEED_BONUS, DAMAGE_BONUS, DAMAGE_REDUCTION,
            REFLECT_FRACTION, INSTANT_KILL_CHANCE, BEAM_DAMAGE;
    public static final ModConfigSpec.BooleanValue GEMS_ENABLED, STRUCTURE_GEMS_ENABLED, ALLOW_GEMS_IN_SPAWN,
            ALLOW_GEMS_IN_CLAIMED_LAND, GEM_OWNER_BINDING, GEM_ENHANCEMENTS_ENABLED, UNIQUE_FORGED_WEAPONS, SHIELD_ENTITIES,
            FTB_CHUNKS_INTEGRATION, OPAC_INTEGRATION;
    public static final ModConfigSpec.DoubleValue DEEPSLATE_GEM_CHANCE, STRUCTURE_GEM_CHANCE,
            GEM_DAMAGE_MULTIPLIER, PLAYER_DAMAGE_FROM_GEMS;
    public static final ModConfigSpec.IntValue MAX_CRATER_SIZE;
    // Balance pass: targeting, telegraphs, control limits, terrain and acquisition safeguards.
    public static final ModConfigSpec.BooleanValue SPARE_TEAM_AND_PETS, SPARE_VILLAGERS_AND_GOLEMS, RESPECT_FIRE_TICK,
            GEM_WARNINGS, SOLAR_MELTS_GLASS, DEEPSLATE_NATURAL_ONLY;
    public static final ModConfigSpec.DoubleValue BOSS_DAMAGE_CAP_PERCENT, CASTER_DAMAGE_MULTIPLIER, GEM_COOLDOWN_MULTIPLIER,
            CHANNEL_INTERRUPT_DAMAGE;
    public static final ModConfigSpec.IntValue MAX_BLOCKS_PER_TICK, MAX_BLOCKS_PER_ACTIVATION, WARNING_RANGE_BONUS,
            MAX_PROCS_PER_SWING, CONTROL_IMMUNITY_SECONDS, DEEPSLATE_WORLD_CAP_PER_GEM;
    public static final ModConfigSpec.EnumValue<TerrainDamageMode> TERRAIN_DAMAGE_MODE;
    public static final ModConfigSpec.BooleanValue BANS, BAN_VOTES, BAN_ALLOW_MODS, BAN_VOTE_ON_ADMIN_BANS, BAN_EXEMPT_CREATIVE,
            DEATH_DROPS_RESISTANT, DEATH_DROPS_GATHER, CRAFTED_BY;
    public static final ModConfigSpec.BooleanValue BOT_TERRAIN_DAMAGE;
    public static final ModConfigSpec.IntValue BOT_MAX;
    public static final ModConfigSpec.IntValue BAN_VOTE_MINUTES, BAN_MIN_VOTERS, BAN_PROPOSAL_COOLDOWN_HOURS, BAN_RETRY_HOURS,
            BAN_MAX_OPEN_VOTES, BAN_MIN_PLAYTIME_MINUTES, DEATH_DROPS_MINUTES;
    public static final ModConfigSpec.DoubleValue BAN_PASS_SHARE, BAN_TURNOUT_SHARE;
    public static final ModConfigSpec.ConfigValue<java.util.List<? extends Integer>> BAN_DURATIONS;
    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> BAN_PROTECTED;
    public static final ModConfigSpec.EnumValue<VoidRiftDelivery> VOID_RIFT_DELIVERY;

    /** Where the Void Emerald's rift puts the blocks it swallowed. */
    public enum VoidRiftDelivery {
        /** Teleported to the caster when the rift closes (or left at the rift's end if the caster is gone). */
        TO_CASTER,
        /** Dropped where the rift stopped. */
        AT_RIFT_END
    }

    /** How much terrain catastrophe gems may change. */
    public enum TerrainDamageMode {
        /** Gems never change blocks. */
        OFF,
        /** Only blocks in the hypercrown:gem_natural_terrain tag (stone, dirt, sand...) plus water/ice/snow effects. */
        NATURAL_ONLY,
        /** Any block that is not unbreakable or a block entity (the original behavior). */
        FULL
    }

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("Global / multiplayer settings").push("general");
        CROWN_ENABLED = b.comment("Master switch. false = crown has no powers and cannot be forged.").define("crownEnabled", true);
        MAX_CROWNS = b.comment("Only one Hypercrown may be forged per world (fixed at 1; reserved for future use).").defineInRange("maxCrownsPerWorld", 1, 1, 1);
        ALLOW_TRANSFER = b.comment("If true (and keepOnDeath is false), a player who kills the crown's owner becomes its new owner.",
                "Only the recorded owner can ever use the Hypercrown's powers.").define("allowTransfer", false);
        UNAWAKENED_SOCKETS = b.comment("How many catastrophe gems a crafted Hypercrown holds. Awakening it at the Dragon Egg opens all ten sockets.")
                .defineInRange("unawakenedSockets", 3, 0, 10);
        AWAKEN_GEMS = b.comment("How many gems a Hypercrown must hold before it can be awakened at the Dragon Egg.")
                .defineInRange("gemsToAwaken", 3, 0, 10);
        CROWN_PASSIVE_LIMIT = b.comment("How many of its gems' passives a Hypercrown can have on at once (all ten gems bring 15). Its wearer",
                "chooses which in the Crown Powers screen; until they do, the first ones in the crown's order are on.")
                .defineInRange("crownPassiveLimit", 4, 0, 20);
        CROWN_PROGRESSION = b.comment("Each crown gem's second, third and fourth move must be unlocked in turn with a Crown Upgrader I, II and III",
                "(in the Crown Powers screen). Unlocks belong to the crown. false: every move works as soon as its gem is set.")
                .define("crownProgression", true);
        KEEP_ON_DEATH = b.comment("Hypercrown returns to its owner on respawn instead of dropping (it is then never transferred).",
                "Crowns inside container items (e.g. shulker boxes) still drop.").define("keepOnDeath", true);
        CROWN_CONTEST = b.comment("Server contest rules: the Hypercrown must be worn, cannot be stored in containers, item frames or on mobs,",
                "goes straight to whoever kills its holder, and belongs to whoever picks it up. Replaces keepOnDeath and allowTransfer.")
                .define("crownContest", true);
        LOGOUT_GRACE_SECONDS = b.comment("With crownContest: seconds the crown hangs where its holder logged out before it falls.",
                "Logging back in within that time puts it back on. 0 drops it at once.").defineInRange("logoutGraceSeconds", 30, 0, 600);
        COMBAT_LOG_SECONDS = b.comment("With crownContest: a holder who logs out within this many seconds of fighting another player",
                "drops the crown at once, with no grace.").defineInRange("combatLogSeconds", 15, 0, 600);
        HOLD_MINUTES_TO_WIN = b.comment("With crownContest: minutes of counted holding that win the contest. Time only counts while the",
                "holder is online and wearing the crown, and starts over whenever the crown changes hands or falls.")
                .defineInRange("holdMinutesToWin", 600, 1, 1_000_000);
        MIN_OTHER_PLAYERS = b.comment("With crownContest: the hold time only counts while at least this many other players are online,",
                "so the crown can't be won while everyone else is asleep.").defineInRange("minOtherPlayersOnline", 2, 0, 100);
        PEDESTAL_HOLD_RATE = b.comment("With crownContest: how fast time counts while the crown rests on a pedestal with open sky, compared",
                "with wearing it. 0 means pedestal time doesn't count.").defineInRange("pedestalHoldRate", 0.5, 0.0, 1.0);
        ASCENSION_HOURS = b.comment("With crownContest: real-world hours the winner's ascension lasts before the crown shatters and a new",
                "season starts. While ascended, the winner can't be hurt and their crown's cooldowns are shortened. 0 ends the season at once.")
                .defineInRange("ascensionHours", 72, 0, 24 * 365);
        ASCENSION_COOLDOWN_SCALE = b.comment("Crown ability cooldowns are multiplied by this while their wearer is ascended.")
                .defineInRange("ascensionCooldownScale", 0.25, 0.0, 1.0);
        NEW_EGG_EACH_SEASON = b.comment("When a season ends, set a new Dragon Egg on the End's exit portal for the next crown.")
                .define("newEggEachSeason", true);
        CHAMPION_TITLES = b.comment("Past winners have a crown before their name in chat and the player list.").define("championTitles", true);
        CONTEST_BARS = b.comment("With crownContest: show a bar at the top of the screen with who holds the crown, their progress,",
                "and roughly where the crown and the Dragon Egg are, to players holding a Tracker Tablet (and to the crown's holder).")
                .define("contestBars", true);
        CONTEST_BARS_FOR_EVERYONE = b.comment("With contestBars: show the bars to everyone, tablet or not.")
                .define("contestBarsForEveryone", false);
        REVEAL_START_BLOCKS = b.comment("How roughly the holder's position is given when they have just taken the crown, in blocks.")
                .defineInRange("revealStartBlocks", 512, 1, 100_000);
        REVEAL_END_BLOCKS = b.comment("How precisely the holder's position is given near the end of their hold, and a dropped crown's always.")
                .defineInRange("revealEndBlocks", 32, 1, 100_000);
        EGG_REVEAL_BLOCKS = b.comment("How precisely the Dragon Egg's position is given, wherever it is.").defineInRange("eggRevealBlocks", 64, 1, 100_000);
        BOSS_CREDIT_RADIUS = b.comment("With ritualRequiresDragonKill: who gets credit for the dragon. Every player in its dimension within this many",
                "blocks of it when it dies, whoever struck the last blow.")
                .defineInRange("bossCreditRadius", 128, 1, 10_000);
        RITUAL_ANNOUNCE_SECONDS = b.comment("If above 0, the awakening is announced: the first use of the Hypercrown on the Dragon Egg tells the whole",
                "server and starts this many seconds of waiting, and the same player must use it on the egg again afterwards (within five",
                "minutes) to finish. 0 completes the ritual at once, unannounced until it is done. Creative-mode rituals are never delayed.")
                .defineInRange("ritualAnnounceSeconds", 0, 0, 3600);
        RITUAL_NEEDS_DRAGON_KILL = b.comment("Must the ritual's player have been at an Ender Dragon kill? The Dragon Egg it consumes is already proof.")
                .define("ritualRequiresDragonKill", false);
        GUARD_DRAGON_EGG = b.comment("The Dragon Egg cannot be stored in containers or item frames, and as a dropped item it cannot be destroyed or despawn.")
                .define("guardDragonEgg", true);
        CREATIVE_RITUAL_COUNTS = b.comment("Does a creative-mode awakening ritual use up the world's crown? If false, it makes an",
                "active test crown that a later survival ritual replaces (the test crown then becomes inert).")
                .define("creativeRitualCountsTowardLimit", false);
        UNIQUE_FORGED_WEAPONS = b.comment("The Crown Forge makes each forged weapon once per world, until the one it made is destroyed.",
                "false lets it make any number of each.").define("uniqueForgedWeapons", true);
        FORGED_WEAPONS_FULL_POWER = b.comment("Forged weapons hit like the matching netherite weapon and keep one move each. true gives them back their",
                "first damage (up to 26) and every move: Meltdown, the fireball on hit, Time Collapse, Frostmaw's ice wave, the Tectonic",
                "Breaker's quake, comets and supernovas, the Diamondback's Stages III and IV, and the black hole tearing up blocks.")
                .define("forgedWeaponsFullPower", false);
        BREACH_ONLY_ON_SMASH = b.comment("A mace's Breach cuts through armour only when it smashes (a fall of more than 1.5 blocks). false: on every hit, as in",
                "the game, so a sword swapped for a Breach mace on the tick it hits does about double damage to full netherite.")
                .define("breachOnlyOnSmash", true);
        MACE_SMASH_CAP = b.comment("The most one mace smash takes from a player wearing all four pieces of armour, as a share of their full health (absorption",
                "hearts come off it first). 0.8 leaves 2 of 10 hearts. 1: no limit.").defineInRange("maceSmashCap", 0.8, 0.05, 1);
        WEAPON_QUESTS = b.comment("Forged weapons are made at the Forging Altar by spawn, after their questline (a journey, a gathering and a",
                "deed) and a 60-second ritual, and the Crown Forge no longer makes them. false: the Crown Forge makes them as before.")
                .define("weaponQuests", true);
        UNIQUE_NETHERITE_ARMOR = b.comment("The smithing table makes one netherite helmet, chestplate, leggings and boots per world (the Old King's",
                "Regalia aside). A piece that is destroyed can be made again. false lets it make any number.").define("uniqueNetheriteArmor", true);
        RITUAL_XP_LEVELS = b.comment("XP levels sacrificed in the awakening ritual.").defineInRange("awakeningXpLevels", 30, 0, 1000);
        POWER_SCALE = b.comment("Multiplier applied to Hypercrown ability strengths, on top of the crown's resonance (55% with one gem, 100% with ten).")
                .defineInRange("powerScale", 1.0, 0.0, 10.0);
        b.pop();

        b.comment("The Hypercrown's ward: its defenses hold until steady damage, above all from several players at once, wears the ward down.",
                "While the ward holds, no single hit can kill the wearer. When it breaks, they are exposed for a few seconds: invulnerability",
                "frames, damage reflection and knockback immunity stop working, and damage reduction drops to exposedDamageReduction.",
                "Ward points are drained by the raw damage of each hit, before reductions.").push("ward");
        CROWN_WARD = b.comment("Use the ward. false restores the crown's original, unbreakable defenses.").define("enabled", true);
        WARD_POINTS = b.comment("The ward's size, in raw damage.").defineInRange("points", 100.0, 1.0, 100_000.0);
        WARD_MAX_HIT_SHARE = b.comment("The most of the ward one hit can drain, as a share of its size, so no single blow breaks it.")
                .defineInRange("maxHitShare", 0.4, 0.01, 1.0);
        WARD_SOLO_FACTOR = b.comment("How much of a hit's raw damage drains the ward when one player (or anything else) is attacking.")
                .defineInRange("soloFactor", 0.5, 0.0, 10.0);
        WARD_FACTOR_PER_PLAYER = b.comment("Added to that for each other player who has hit the wearer recently.").defineInRange("factorPerPlayer", 0.5, 0.0, 10.0);
        WARD_MAX_PLAYERS = b.comment("Players beyond this many don't drain it any faster.").defineInRange("maxPlayers", 4, 1, 100);
        WARD_ATTACKER_WINDOW_SECONDS = b.comment("A player counts as attacking for this long after their last hit.").defineInRange("attackerWindowSeconds", 5, 1, 600);
        WARD_REGEN = b.comment("Ward points restored each second, even while under attack.").defineInRange("regen", 4.0, 0.0, 100_000.0);
        WARD_FAST_REGEN = b.comment("Ward points restored each second once the wearer hasn't been hit for regenDelaySeconds.")
                .defineInRange("fastRegen", 15.0, 0.0, 100_000.0);
        WARD_REGEN_DELAY_SECONDS = b.defineInRange("regenDelaySeconds", 3, 0, 600);
        WARD_EXPOSED_SECONDS = b.comment("How long the wearer stays exposed once the ward breaks.").defineInRange("exposedSeconds", 5, 1, 600);
        WARD_EXPOSED_REDUCTION = b.comment("The crown's damage reduction while exposed, instead of damageReduction.")
                .defineInRange("exposedDamageReduction", 0.25, 0.0, 1.0);
        WARD_AFTER_EXPOSED = b.comment("Share of the ward restored when the exposure ends.").defineInRange("afterExposedShare", 0.4, 0.0, 1.0);
        b.pop();

        b.comment("Enable/disable individual abilities").push("abilities");
        for (Ability a : Ability.values()) ENABLED.put(a, b.define(a.key(), true));
        b.pop();

        b.comment("Active ability cooldowns in seconds").push("cooldowns");
        COOLDOWN.put(Ability.BLINK, b.defineInRange("blink", 6, 0, 3600));
        COOLDOWN.put(Ability.ANCHOR, b.defineInRange("anchor", 30, 0, 3600));
        COOLDOWN.put(Ability.ENERGY_BEAM, b.defineInRange("energy_beam", 12, 0, 3600));
        COOLDOWN.put(Ability.WEATHER_CONTROL, b.defineInRange("weather_control", 60, 0, 3600));
        COOLDOWN.put(Ability.HYPERSTEP, b.defineInRange("hyperstep", 12, 1, 3600));
        COOLDOWN.put(Ability.HYPERBREAK, b.defineInRange("hyperbreak", 30, 1, 3600));
        COOLDOWN.put(Ability.CROWN_GUARD, b.defineInRange("crown_guard", 35, 1, 3600));
        COOLDOWN.put(Ability.TACTICAL_AWARENESS, b.defineInRange("tactical_awareness", 15, 1, 3600));
        COOLDOWN.put(Ability.PHASE_DASH, b.defineInRange("phase_dash", 12, 0, 3600));
        COOLDOWN.put(Ability.TIME_SNARE, b.defineInRange("time_snare", 30, 0, 3600));
        COOLDOWN.put(Ability.LIGHTNING_RUSH, b.comment("Lightning Rush (was Chain Lightning), counted from the end of its run of dashes.").defineInRange("lightning_rush", 15, 0, 3600));
        COOLDOWN.put(Ability.SPEEDBLITZ, b.comment("Counted from when it is switched on.").defineInRange("speedblitz", 40, 0, 3600));
        COOLDOWN.put(Ability.BACKBLAST, b.comment("Backblast (was Crown Nova), counted from when it fires.").defineInRange("backblast", 15, 0, 3600));
        COOLDOWN.put(Ability.THIRD_LAW, b.defineInRange("third_law", 30, 0, 3600));
        COOLDOWN.put(Ability.LIFTOFF, b.comment("Counted from when the target is marked; nothing in reach costs nothing.").defineInRange("liftoff", 60, 0, 3600));
        COOLDOWN.put(Ability.PERMAFROST, b.comment("The Permafrost Bow, counted from when the bow is gone.").defineInRange("permafrost", 20, 0, 3600));
        COOLDOWN.put(Ability.CORONA, b.defineInRange("corona", 40, 0, 3600));
        COOLDOWN.put(Ability.STAR_WHEEL, b.comment("Star Wheel, counted from when its run of throws ends.").defineInRange("star_wheel", 10, 0, 3600));
        COOLDOWN_SHADOWSTALK_FALLBACK = b.comment("Shadowstalk's shortest cooldown, after a moment in the shadows; it grows to",
                "tuning.shadowstalk.cooldownMaxSeconds for a stay of the full length. Counted from when Shadowstalk ends.").defineInRange("shadowstalk", 600, 0, 7200);
        COOLDOWN.put(Ability.SHADOWSTALK, COOLDOWN_SHADOWSTALK_FALLBACK);
        COOLDOWN.put(Ability.BLACK_HOLE, b.comment("Counted from when the black hole opens.").defineInRange("black_hole", 30, 0, 3600));
        COOLDOWN.put(Ability.SHADOW_SUMMON, b.comment("After storing or summoning something (marking a build's corner is free).")
                .defineInRange("shadow_summon", 60, 0, 3600));
        COOLDOWN.put(Ability.POCKET_DIMENSION, b.comment("Counted from when the gateway opens.").defineInRange("pocket_dimension", 120, 0, 3600));
        COOLDOWN.put(Ability.SHOOTING_STAR, b.comment("Counted from when the flight starts.").defineInRange("shooting_star", 900, 0, 7200));
        COOLDOWN.put(Ability.GUIDING_LIGHT, b.comment("Counted from when it starts.").defineInRange("guiding_light", 600, 0, 7200));
        COOLDOWN.put(Ability.ZERO_HOOK, b.comment("Zero Hook's hook (a creature or terrain caught), counted from when it is thrown.").defineInRange("zero_hook", 5, 0, 3600));
        COOLDOWN.put(Ability.GLACIATE, b.comment("Glaciate: counted from when the ice weapon or shield breaks or melts (making one, or",
                "changing its form, is free).").defineInRange("glaciate", 12, 0, 3600));
        ZERO_HOOK_MISS_COOLDOWN = b.comment("Zero Hook's cooldown after a miss (the hook caught nothing), in seconds.").defineInRange("zero_hook_miss", 1, 0, 3600);
        ZERO_HOOK_WAVE_COOLDOWN = b.comment("Zero Hook's wave of ice (sneak and dive onto the ground from up high): a cooldown of its own, in seconds.")
                .defineInRange("zero_hook_wave", 5, 0, 3600);
        REAP_MISS_COOLDOWN = b.comment("REAP's cooldown after a miss (the chains found nothing), in seconds.").defineInRange("reap_miss", 60, 0, 7200);
        COOLDOWN.put(Ability.REAP, b.comment("Spent when the chains take hold, even if Time Quartz's invincibility breaks them.").defineInRange("reap", 900, 0, 7200));
        COOLDOWN.put(Ability.HYPERWARP, b.comment("Counted from the warp, in real time: time the server is off counts too.")
                .defineInRange("hyperwarp", 3600, 0, 86400));
        COOLDOWN.put(Ability.TRUE_ORBITAL, b.comment("Counted from the strike, in real time: time the server is off counts too.")
                .defineInRange("true_orbital", 21600, 0, 86400));
        COOLDOWN.put(Ability.WHITEOUT, b.comment("Counted from the storm's start, in real time: time the server is off counts too.")
                .defineInRange("whiteout", 21600, 0, 86400));
        COOLDOWN.put(Ability.ATOMIC, b.comment("Counted from the start of its charge, in real time: time the server is off counts too.")
                .defineInRange("atomic", 43200, 0, 86400));
        COOLDOWN.put(Ability.OVERDRIVE, b.comment("Counted from when it is switched on, in real time: time the server is off counts too.")
                .defineInRange("overdrive", 21600, 0, 86400));
        b.pop();

        b.comment("Ability tuning").push("tuning");
        // The strengths below are at full resonance (all ten gems); a crown with fewer gems gets a share (see CrownGems.resonance).
        SPEED_BONUS = b.comment("Hypercrown speed bonus (+3.0 = +300%)").defineInRange("speedBonus", 3.0, 0.0, 20.0);
        DAMAGE_BONUS = b.comment("Hypercrown damage bonus (+5.0 = +500%)").defineInRange("damageBonus", 5.0, 0.0, 100.0);
        DAMAGE_REDUCTION = b.comment("Hypercrown incoming damage reduction fraction").defineInRange("damageReduction", 0.9, 0.0, 1.0);
        REFLECT_FRACTION = b.comment("Hypercrown reflected damage fraction").defineInRange("reflectFraction", 0.5, 0.0, 10.0);
        INSTANT_KILL_CHANCE = b.defineInRange("instantKillChance", 0.01, 0.0, 1.0);
        IFRAME_TICKS = b.comment("Hypercrown invulnerability after being hurt, in ticks").defineInRange("invincibilityTicks", 40, 0, 400);
        BLINK_RANGE = b.comment("How far Blink reaches, in blocks").defineInRange("blinkDistance", 32, 1, 128);
        BEAM_RANGE = b.comment("How far the Energy Beam reaches, in blocks").defineInRange("energyBeamRange", 64, 1, 128);
        BEAM_DAMAGE = b.comment("Energy Beam (the Thunder Diamond's second move) damage along its line at full charge and full resonance.",
                "A new key since it moved from the Celestial Sapphire and was cut from 90, so old configs take the new number.")
                .defineInRange("thunderBeamDamage", 25.0, 0.0, 10000.0);
        b.comment("Shadowstalk (the Shadow Amethyst's second move): unseen, flying through blocks, unable to touch anything.").push("shadowstalk");
        SHADOWSTALK_SECONDS = b.comment("The longest a wearer can stay in the shadows, in seconds.").defineInRange("seconds", 180, 5, 1800);
        SHADOWSTALK_COOLDOWN_MAX = b.comment("The cooldown after a stay of the full length, in seconds (a short stay gets cooldowns.shadowstalk;",
                "longer ones in between).").defineInRange("cooldownMaxSeconds", 1800, 0, 14400);
        SHADOWSTALK_STOP_RESISTANCE = b.comment("Blocks at least this blast resistant can't be passed through: 1200 is obsidian, crying obsidian,",
                "netherite blocks, ancient debris, anvils and respawn anchors. Bedrock and every other unbreakable block always stop it,",
                "as do blocks in claimed land and spawn protection (see gems.allowGemsInClaimedLand and allowGemsInSpawn).")
                .defineInRange("stopResistance", 1200.0, 0.0, 3_600_000.0);
        SHADOWSTALK_WATCH_RADIUS = b.comment("Players within this many blocks of someone in the shadows feel watched (a message and a sound,",
                "not where from). 0 turns it off.").defineInRange("watchRadius", 8, 0, 64);
        b.pop();
        b.comment("REAP (the Shadow Amethyst's fourth move): chains that bind what you are looking at, hold it fast, and snap.").push("reap");
        REAP_RANGE = b.comment("How far REAP reaches, in blocks. It takes exact aim: the player's own outline, nothing in the way.").defineInRange("range", 20, 1, 64);
        REAP_HEALTH_SHARE = b.comment("The share of the health its target has that REAP takes when its chains snap (0.4 = 40%), through armour,",
                "enchantments and effects, after destroying its totems. A share of what is left, so it never kills.",
                "Not scaled by resonance or playerDamageFromGems.").defineInRange("healthShare", 0.4, 0.0, 1.0);
        REAP_TOTEMS = b.comment("How many Totems of Undying REAP destroys when its chains snap, those in hand first. 41 takes every one.")
                .defineInRange("totems", 1, 0, 41);
        b.pop();
        b.comment("Shadow Summon (the Shadow Amethyst's third move): one item, one creature and one build kept in the shadows.").push("shadowSummon");
        SHADOW_SUMMON_MAX_SIZE = b.comment("The largest build it can take, in blocks along each side.").defineInRange("maxSize", 30, 1, 64);
        SHADOW_SUMMON_REACH = b.comment("How far it reaches: the blocks marked for a build, where things are summoned, and (half this) a creature.")
                .defineInRange("reach", 32, 4, 128);
        b.pop();
        b.comment("Pocket Dimension (the Void Emerald's third move): a gateway to the wearer's own pocket dimension, 256 blocks square.").push("pocketDimension");
        POCKET_GATEWAY_SECONDS = b.comment("How long a gateway stays open, in seconds (its owner can close it sooner).").defineInRange("gatewaySeconds", 30, 3, 600);
        b.pop();
        b.comment("Zero Hook (the Frost Topaz's second move): an ice hook on an ice chain.").push("zeroHook");
        ZERO_HOOK_RANGE = b.comment("How far the hook flies, in blocks.").defineInRange("range", 32, 4, 96);
        b.pop();
        b.comment("Shooting Star (the Celestial Sapphire's third move): fast elytra-like flight, with or without an elytra.").push("shootingStar");
        SHOOTING_STAR_SECONDS = b.comment("How long the flight lasts, in seconds (its wearer can end it sooner).").defineInRange("flightSeconds", 60, 5, 600);
        b.pop();
        b.comment("Guiding Light (the Celestial Sapphire's second move): every swing finds its mark, and shots curve onto it.").push("guidingLight");
        GUIDING_LIGHT_SECONDS = b.comment("How long it lasts, in seconds.").defineInRange("seconds", 15, 1, 600);
        GUIDING_LIGHT_REACH = b.comment("How far a guided swing reaches, in blocks (a player's normal reach is 3). The wearer's reach is this",
                "while it lasts, aimed or not.").defineInRange("reach", 4.5, 3.0, 8.0);
        GUIDING_LIGHT_SHOT_RANGE = b.comment("How far off a creature can be for a shot fired while it lasts to curve onto it, in blocks.")
                .defineInRange("shotRange", 64, 4, 256);
        b.pop();
        b.comment("Hyperwarp (the Void Emerald's fourth move, an ultimate): a warp to anywhere picked on the crown's map.").push("hyperwarp");
        HYPERWARP_LIMIT = b.comment("How far out from the middle of the world it reaches, in blocks along X and along Z: it can't take anyone",
                "to a place with an X or a Z further out than this (beyond, they have to travel some other way).")
                .defineInRange("limit", 10000, 16, 30_000_000);
        b.pop();
        b.comment("True Orbital (the Celestial Sapphire's fourth move, an ultimate): a laser from orbit on anywhere picked on the crown's map.").push("trueOrbital");
        TRUE_ORBITAL_DAMAGE = b.comment("The damage to everything in the beam at full resonance, all at once, through armour like a blow: 72 is the least",
                "that kills a player at full health in full Protection IV netherite. Not halved for players by playerDamageFromGems.")
                .defineInRange("damage", 72.0, 0.0, 10000.0);
        b.pop();
        b.comment("ATOMIC (the Apocalyptic Ruby's fourth move, an ultimate): the wearer becomes the bomb.").push("atomic");
        ATOMIC_DAMAGE = b.comment("The damage within 16 blocks at full resonance, fading to nothing at 64, through armour like a blow: 72 is the least",
                "that kills a player at full health in full Protection IV netherite. Not halved for players by playerDamageFromGems.")
                .defineInRange("damage", 72.0, 0.0, 10000.0);
        b.pop();
        b.comment("Overdrive (the Thunder Diamond's fourth move, an ultimate), and the overcharged shot that can end it.").push("overdrive");
        OVERDRIVE_DAMAGE = b.comment("The shot's damage at full resonance, through armour but not Protection. Not halved for players by playerDamageFromGems.")
                .defineInRange("damage", 40.0, 0.0, 10000.0);
        b.pop();
        ESCAPE_LOCK_SECONDS = b.comment("Moves that take a Hypercrown wearer out of a fight (Shadowstalk, Hyperwarp, Anchor's return) can't be used within",
                "this many seconds of hitting, or being hit by, another player. Every hit, either way, starts it again, and logging out doesn't",
                "clear it: a wearer can't slip away just by not being hit for a moment.").defineInRange("escapeLockSeconds", 180, 0, 1800);
        b.pop();

        b.comment("Ultra-rare catastrophe gems").push("gems");
        GEMS_ENABLED = b.comment("Enable gem activation, effects, and deepslate discovery.").define("enableGems", true);
        STRUCTURE_GEMS_ENABLED = b.comment("Enable gem additions to supported structure chest loot tables.").define("enableStructures", true);
        DEEPSLATE_GEM_CHANCE = b.comment("Spawn-rate multiplier (1.0 = 1 in 10,000 per eligible deepslate block for the nine ordinary",
                "gems combined, and 1 in 200,000 for Time Quartz; Fortune has no effect).")
                .defineInRange("deepslateGemChance", 1.0, 0.0, 10000.0);
        DEEPSLATE_NATURAL_ONLY = b.comment("Only naturally generated deepslate can drop gems (blocks placed by players are tracked per chunk).")
                .define("deepslateNaturalOnly", true);
        DEEPSLATE_WORLD_CAP_PER_GEM = b.comment("Maximum deepslate drops of each gem type per world (0 = unlimited). Structure loot is not capped.")
                .defineInRange("deepslateWorldCapPerGem", 3, 0, 10000);
        STRUCTURE_GEM_CHANCE = b.comment("Multiplier applied to each configured structure loot chance.")
                .defineInRange("structureGemChance", 1.0, 0.0, 100.0);
        GEM_DAMAGE_MULTIPLIER = b.comment("Multiplier applied to damage from catastrophe gems.")
                .defineInRange("gemDamageMultiplier", 1.0, 0.0, 100.0);
        PLAYER_DAMAGE_FROM_GEMS = b.comment("Damage multiplier for players struck by a catastrophe gem.")
                .defineInRange("playerDamageFromGems", 0.5, 0.0, 10.0);
        CASTER_DAMAGE_MULTIPLIER = b.comment("Extra multiplier on damage the caster takes from their own Celestial Sapphire or",
                "Apocalyptic Ruby (on top of playerDamageFromGems). Other gems never damage their caster.")
                .defineInRange("casterDamageMultiplier", 0.25, 0.0, 1.0);
        GEM_COOLDOWN_MULTIPLIER = b.comment("Server-wide multiplier on gem activation cooldowns. Effective cooldowns never drop",
                "below half of a gem's base cooldown.").defineInRange("cooldownMultiplier", 1.0, 0.5, 10.0);
        CHANNEL_INTERRUPT_DAMAGE = b.comment("Damage from a single hit that interrupts a channel (Apocalyptic Ruby uses this + 2).",
                "An interrupted channel refunds half of the remaining cooldown. 0 disables interruption.")
                .defineInRange("channelInterruptDamage", 8.0, 0.0, 1000.0);
        BOSS_DAMAGE_CAP_PERCENT = b.comment("Maximum percentage of a boss's max health one gem activation can remove (0 = no cap).",
                "Bosses are entities in the c:bosses tag.").defineInRange("bossDamageCapPercent", 15.0, 0.0, 100.0);
        SPARE_TEAM_AND_PETS = b.comment("Gem effects skip the caster's scoreboard teammates and tamed animals.")
                .define("spareTeamAndPets", true);
        SPARE_VILLAGERS_AND_GOLEMS = b.comment("Gem effects skip villagers, wandering traders, iron and snow golems, and armor stands.")
                .define("spareVillagersAndGolems", true);
        GEM_WARNINGS = b.comment("Warn players inside a gem's area (action bar, sound and ground ring) when it starts channeling.")
                .define("warnings", true);
        WARNING_RANGE_BONUS = b.comment("Players this many blocks beyond a gem's radius are also warned.")
                .defineInRange("warningRangeBonus", 16, 0, 128);
        MAX_PROCS_PER_SWING = b.comment("Maximum gem-sourced on-hit effects (forged weapon and sockets) from one hit.")
                .defineInRange("maxProcsPerSwing", 2, 1, 4);
        CONTROL_IMMUNITY_SECONDS = b.comment("After a gem or forged weapon roots or freezes a target, it is Tempered (immune to further",
                "roots and freezes) for this many seconds.").defineInRange("controlImmunitySeconds", 6, 0, 60);
        GEM_OWNER_BINDING = b.comment("Bind each catastrophe gem to the first player whose ability, ultimate or socketing of it succeeds (starter gems are",
                "bound from the start). A refused, cancelled or interrupted use does not bind it. A bound gem works for no one else, and it",
                "follows its owner: it comes back to them after death, can't be dropped, stored in a container, framed, given to a mob or",
                "picked up by anyone else, and waits for them (saved with the world) while they are offline or their inventory is full.",
                "false: gems are never bound and can be passed around as ordinary items.")
                .define("ownerBinding", true);
        GEM_REMOVE_OLD_DUPLICATES = b.comment("Bound gems are kept to one copy each: a copy left behind (in a grave, a corpse, a restored inventory) is taken",
                "away once the real one has moved on. Gems bound before that existed can't be told apart from a copy, so with this on, if",
                "a player has more than one of the same such gem, all but the best are taken away. Every gem taken away is kept in the",
                "world's save, and an operator can give it back (/hypercrown gems setaside, /hypercrown gems restore).")
                .define("removeOldDuplicates", true);
        GEM_ENHANCEMENTS_ENABLED = b.comment("Allow the Celestial Focusing Table to make enhanced gems.").define("enhancementsEnabled", true);
        GEM_PASSIVES = b.comment("Gems held in the offhand give their passive. false turns every gem passive off.").define("offhandPassives", true);
        GEM_ACTIVES = b.comment("Gems held in the offhand have an ability (the gem ability key). false turns every gem ability off; ultimates are unaffected.")
                .define("offhandAbilities", true);
        GEM_ACTIVE_COOLDOWN_MULTIPLIER = b.comment("Multiplier on gem ability cooldowns (not ultimates, which use cooldownMultiplier).")
                .defineInRange("abilityCooldownMultiplier", 1.0, 0.5, 10.0);
        GEM_DEATH_QUALITY_LOSS = b.comment("A bound gem loses one quality tier each time its owner dies. With ownerBinding off, whoever carries it.")
                .define("deathQualityLoss", true);
        GEM_REPAIR_LEVELS = b.comment("Experience levels an anvil asks for each quality tier restored (one hypercrown:gem_repair_materials item per tier).")
                .defineInRange("repairLevelsPerTier", 8, 0, 100);
        STARTER_GEM = b.comment("How each player gets their first gem, once per player per world. ROLL: a screen on first join lets them read about",
                "every gem, then reveals the one they receive, picked at random. PICK: the same screen, but they choose. RANDOM: given at random on",
                "first join, with no screen. OFF: none. /startergem reopens a closed screen. Starter gems are bound to their player and Pristine.")
                .defineEnum("starterGemMode", StarterMode.ROLL);
        STARTER_TIME_QUARTZ = b.comment("Whether Time Quartz, the rarest gem, can be a starter gem.").define("starterIncludesTimeQuartz", false);
        WEAK_UNTIL_NETHER = b.comment("Until someone first goes into the Nether in this world, gem ultimates hit with earlyUltimateScale of their damage",
                "and gems, forged weapons and the crown change no blocks.").define("weakUntilNether", true);
        EARLY_ULTIMATE_SCALE = b.comment("With weakUntilNether: how hard gem ultimates hit before the Nether is opened (0.5 = half).")
                .defineInRange("earlyUltimateScale", 0.5, 0.0, 1.0);
        b.pop();

        b.comment("World interaction limits. A protected place is the world's spawn protection radius, or land a protection",
                "integration says is protected from the player. In a protected place, nothing in this mod (gems, forged weapons, crown",
                "abilities) changes blocks, and gems cannot be activated. Damage, knockback and status effects from forged weapons, sockets",
                "and crown abilities are not stopped there unless shieldEntitiesInProtectedAreas is on: like a sword's, they are left to the",
                "server's own PvP and protection rules.").push("gemWorld");
        ALLOW_GEMS_IN_SPAWN = b.comment("true: the world spawn protection radius (server.properties spawn-protection) is not a protected place.",
                "Unlike vanilla spawn protection, operators are not exempt.").define("allowGemsInSpawn", false);
        ALLOW_GEMS_IN_CLAIMED_LAND = b.comment("false: claimed land is a protected place. Hypercrown asks by posting GemProtectionCheckEvent, which is answered by its",
                "optional integrations (below) and by any other mod that listens for it. With no claim mod and no listener, nothing is ever",
                "refused and this setting changes nothing. true: nothing is asked, and claims are ignored.").define("allowGemsInClaimedLand", false);
        SHIELD_ENTITIES = b.comment("true: an entity standing in a protected place cannot be hurt, moved or given an effect by another player's gem, socket,",
                "forged weapon or crown ability. false (default): only blocks and gem activation are protected, as described above.")
                .define("shieldEntitiesInProtectedAreas", false);
        FTB_CHUNKS_INTEGRATION = b.comment("Use FTB Chunks claims when that mod is installed: a chunk is protected from a player its team does not let edit blocks",
                "(or, for shielding entities, attack entities). Has no effect, and needs nothing, when FTB Chunks is not installed.")
                .define("ftbChunksIntegration", true);
        OPAC_INTEGRATION = b.comment("Use Open Parties and Claims when that mod is installed: a chunk is protected from a player its claim does not give access to.",
                "Has no effect, and needs nothing, when the mod is not installed.").define("openPartiesAndClaimsIntegration", true);
        MAX_CRATER_SIZE = b.comment("Maximum radius of gem-created craters and block clearing (blocks).")
                .defineInRange("maxCraterSize", 25, 1, 25);
        TERRAIN_DAMAGE_MODE = b.comment("OFF: gems never change blocks. NATURAL_ONLY: only blocks in the hypercrown:gem_natural_terrain",
                "tag (plus freezing/melting water, ice and snow). FULL: any breakable non-block-entity block (old behavior).",
                "All modes also require the mobGriefing game rule and never change blocks in a protected place (see above).",
                "Each change is checked again when it is applied: it is skipped if the block is no longer what was planned for, or the",
                "rules or protection have changed. Changes still waiting when their chunk unloads or the server stops are dropped.",
                "The Void Emerald's rift returns what it cuts, so NATURAL_ONLY does not limit it to natural blocks.")
                .defineEnum("terrainDamageMode", TerrainDamageMode.NATURAL_ONLY);
        MAX_BLOCKS_PER_TICK = b.comment("Block changes applied per server tick; larger effects are spread over several ticks.")
                .defineInRange("maxBlocksPerTick", 1500, 50, 50000);
        MAX_BLOCKS_PER_ACTIVATION = b.comment("Maximum block changes one gem activation may make.")
                .defineInRange("maxBlocksPerActivation", 6000, 0, 100000);
        VOID_RIFT_DELIVERY = b.comment("Where the Void Emerald's rift puts the blocks it swallows. TO_CASTER: teleported to the caster when it closes.",
                "AT_RIFT_END: dropped where it stopped.")
                .defineEnum("voidRiftDelivery", VoidRiftDelivery.TO_CASTER);
        RESPECT_FIRE_TICK = b.comment("Gem fire placement honors the doFireTick game rule.").define("respectFireTick", true);
        SOLAR_MELTS_GLASS = b.comment("Solar Opal also melts glass and glass panes (it always melts ice and snow).")
                .define("solarMeltsGlass", false);
        b.pop();

        b.comment("Soul shards: what a player leaves behind when another player kills them.").push("soulShards");
        SOUL_SHARDS = b.comment("Players killed by another player drop a soul shard of themselves.").define("enabled", true);
        SOUL_COOLDOWN_MINUTES = b.comment("A player drops at most one shard in this many real minutes, so a friend can't farm them (the Soul Harvest omen ignores it).")
                .defineInRange("cooldownMinutes", 30, 0, 10_000);
        SOUL_WHISPERS = b.comment("How many times a shard can be used to track its owner before it crumbles.").defineInRange("whispers", 3, 1, 100);
        SOUL_REPAIR_LEVELS = b.comment("Levels to repair one gem quality tier at an anvil with another player's shard (instead of a block of diamond).")
                .defineInRange("repairLevels", 3, 0, 100);
        SOUL_SIPHON_MINUTES = b.comment("How long, in real minutes, a heart taken with a siphon stays taken.").defineInRange("siphonMinutes", 60, 1, 10_000);
        SOUL_SIPHON_MAX_HEARTS = b.comment("The most hearts a player can gain, or lose, through siphons at once.").defineInRange("siphonMaxHearts", 3, 0, 10);
        b.pop();

        b.comment("Omens: random events that come over the server now and then.").push("omens");
        OMENS = b.comment("Have omens at all.").define("enabled", true);
        OMEN_INTERVAL_MINUTES = b.comment("About how many minutes pass between omens. The clock only runs while minPlayers are online.")
                .defineInRange("intervalMinutes", 60, 5, 10_000);
        OMEN_JITTER_MINUTES = b.comment("Each wait is the interval plus or minus up to this many minutes, so omens can't be timed.")
                .defineInRange("jitterMinutes", 20, 0, 10_000);
        OMEN_MIN_PLAYERS = b.comment("Omens only come while at least this many players are online.").defineInRange("minPlayers", 2, 1, 1000);
        BAD_OMENS = b.comment("Bad omens come too: glaring_sun (looking at the sun hurts, for a Minecraft day), powder_kegs (animals blow up),",
                "beasts_turn (animals attack players), leaden_hour (double fall damage) and butterfingers (held items slip out).",
                "With all five on, about 3 omens in 10 are bad. Operators can start any omen with /hypercrown omen start, on or off.")
                .define("badOmens", false);
        DISABLED_OMENS = b.comment("Omens that never come, by id: deep_stirs, soul_harvest, the_marked, quickening, gravity_lapse, golden_hour,",
                "coronation, starfall, kings_bequest, and the bad ones: glaring_sun, powder_kegs, beasts_turn, leaden_hour, butterfingers.").defineListAllowEmpty("disabled", java.util.List.of(), () -> "", o -> o instanceof String);
        BEQUEST_MIN_PLAYERS = b.comment("The King's Bequest only comes while at least this many players who could inherit a piece are online:",
                "alive, in survival or adventure, carrying no piece, and never an heir before. Each player inherits one piece at most, ever;",
                "pieces with no heir wait for a later Bequest.").defineInRange("bequestMinPlayers", 2, 1, 1000);
        REGALIA_REPAIR_NETHERITE = b.comment("Netherite ingots to mend one piece of the Old King's Regalia at an anvil.").defineInRange("regaliaRepairNetherite", 4, 1, 64);
        REGALIA_REPAIR_LEVELS = b.comment("Levels to mend one piece of the Old King's Regalia.").defineInRange("regaliaRepairLevels", 20, 0, 1000);
        b.pop();

        b.comment("Sparring bots (/hypercrown bot): practice opponents that fight like players, with a Hypercrown.").push("sparringBots");
        BOT_TERRAIN_DAMAGE = b.comment("Whether a sparring bot's crown moves can change blocks (craters and the like), under the same rules as a player's.",
                "false: they never do, so practice leaves the ground as it was.").define("terrainDamage", false);
        BOT_MAX = b.comment("The most sparring bots there can be at once.").defineInRange("maxBots", 4, 1, 32);
        b.pop();

        b.comment("Bans: players vote to ban an item, a tag's items, a set of items, or a whole mod, for a while. A banned thing can't be used at all: not",
                "used, eaten, placed, worn, swung or mined with, and its powers (gems, crown moves, forged weapons) stay off.",
                "It can still be crafted, carried, stored and traded. Operators can also ban and lift directly (/bans admin).").push("bans");
        BANS = b.comment("Have bans at all. false lifts nothing, but stops every ban from applying and closes voting.").define("enabled", true);
        BAN_VOTES = b.comment("Players can call votes. false: only operators ban and lift.").define("votes", true);
        BAN_VOTE_MINUTES = b.comment("How long a vote stays open, in real minutes.").defineInRange("voteMinutes", 5, 1, 1440);
        BAN_PASS_SHARE = b.comment("The share of the votes cast that must be yes for a vote to pass (0.6 = at least 60%).")
                .defineInRange("passShare", 0.6, 0.5, 1.0);
        BAN_MIN_VOTERS = b.comment("The fewest votes (yes and no together) a vote needs to count at all.").defineInRange("minVoters", 3, 1, 1000);
        BAN_TURNOUT_SHARE = b.comment("The share of the players online when a vote closes who must have voted (0.5 = half).",
                "A vote needs whichever is more: this or minVoters.").defineInRange("turnoutShare", 0.5, 0.0, 1.0);
        BAN_PROPOSAL_COOLDOWN_HOURS = b.comment("How long, in real hours, a player waits after calling a vote before they can call another.")
                .defineInRange("proposalCooldownHours", 12, 0, 10_000);
        BAN_RETRY_HOURS = b.comment("After a vote on something fails, how long, in real hours, before anyone can call a vote on it again.")
                .defineInRange("retryHours", 12, 0, 10_000);
        BAN_MAX_OPEN_VOTES = b.comment("How many votes can be open at once.").defineInRange("maxOpenVotes", 2, 1, 20);
        BAN_MIN_PLAYTIME_MINUTES = b.comment("How long, in minutes of play on this server, a player must have played to call or cast a vote.")
                .defineInRange("minPlaytimeMinutes", 60, 0, 100_000);
        BAN_DURATIONS = b.comment("The ban lengths players can vote for, in real hours. 0 means until lifted by another vote (or an operator).")
                .defineListAllowEmpty("durations", java.util.List.of(24, 72, 168, 0), () -> 24, o -> o instanceof Integer i && i >= 0);
        BAN_ALLOW_MODS = b.comment("Players can vote to ban a whole mod (every item and block from it).").define("modVotes", true);
        BAN_PROTECTED = b.comment("What can never be banned: mod ids (\"minecraft\" protects only the game as a whole; its items can still",
                "be banned one by one), item ids (\"minecraft:bread\"; a tag or set holding it can't be banned either) or tags (\"#minecraft:logs\").").defineListAllowEmpty("protected",
                java.util.List.of("minecraft", "neoforge", "hypercrown"), () -> "", o -> o instanceof String);
        BAN_VOTE_ON_ADMIN_BANS = b.comment("Players can vote to lift a ban an operator made.").define("votesLiftOperatorBans", false);
        BAN_EXEMPT_CREATIVE = b.comment("Players in creative mode (and spectators) are not held to bans.").define("exemptCreative", true);
        b.pop();

        b.comment("What a player drops when they die.").push("deathDrops");
        DEATH_DROPS_RESISTANT = b.comment("Death drops can't be destroyed by fire, lava, cactus, lightning or explosions, and blasts don't scatter them.",
                "They still fall into the void, and /kill still removes them.").define("resistant", true);
        DEATH_DROPS_GATHER = b.comment("Death drops land in a heap where the player died instead of flying everywhere.").define("gather", true);
        DEATH_DROPS_MINUTES = b.comment("How long death drops last before they despawn, in minutes (vanilla is 5; the game allows at most 27).")
                .defineInRange("lifetimeMinutes", 15, 1, 27);
        b.pop();

        b.comment("Crafted gear remembers who made it.").push("craftedBy");
        CRAFTED_BY = b.comment("Armor, weapons, tools and anything else with durability (and items in the hypercrown:signs_crafter tag)",
                "record the player who crafted them, shown in their tooltip. Repairing in the crafting grid keeps the first maker.").define("enabled", true);
        b.pop();

        SPEC = b.build();
    }

    public static boolean enabled(Ability a) {
        if (!CROWN_ENABLED.get()) return false;
        return ENABLED.get(a).get();
    }

    /** The cooldown this ability ships with, in seconds (its setting's default), or 0 for one with no cooldown setting. */
    public static int defaultCooldownSeconds(Ability a) {
        ModConfigSpec.IntValue v = COOLDOWN.get(a);
        return v == null ? 0 : v.getDefault();
    }

    public static int cooldownTicks(Ability a) {
        ModConfigSpec.IntValue v = COOLDOWN.get(a);
        if (v == null) return 0;
        int configured = v.get() * 20;
        return switch (a) {
            case HYPERSTEP -> Math.max(12 * 20, configured);
            case HYPERBREAK -> Math.max(30 * 20, configured);
            case CROWN_GUARD -> Math.max(35 * 20, configured);
            case TACTICAL_AWARENESS -> Math.max(15 * 20, configured);
            default -> configured;
        };
    }

    public static double scaled(ModConfigSpec.DoubleValue v) { return v.get() * POWER_SCALE.get(); }
    public static double balancedGemStrength(ModConfigSpec.DoubleValue v, double maximum) {
        return Math.min(maximum, v.get()) ;
    }
}
