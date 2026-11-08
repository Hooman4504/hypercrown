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
    public static final ModConfigSpec.BooleanValue CROWN_ENABLED, ALLOW_TRANSFER, ALLOW_UNFORGED, KEEP_ON_DEATH,
            CREATIVE_RITUAL_COUNTS, CROWN_CONTEST, RITUAL_NEEDS_DRAGON_KILL, GUARD_DRAGON_EGG;
    public static final ModConfigSpec.IntValue LOGOUT_GRACE_SECONDS, COMBAT_LOG_SECONDS, HOLD_MINUTES_TO_WIN, MIN_OTHER_PLAYERS,
            REVEAL_START_BLOCKS, REVEAL_END_BLOCKS, EGG_REVEAL_BLOCKS;
    public static final ModConfigSpec.BooleanValue CONTEST_BARS;
    public static final ModConfigSpec.DoubleValue PEDESTAL_HOLD_RATE, ASCENSION_COOLDOWN_SCALE;
    public static final ModConfigSpec.IntValue ASCENSION_HOURS;
    public static final ModConfigSpec.BooleanValue NEW_EGG_EACH_SEASON, CHAMPION_TITLES;
    public static final ModConfigSpec.BooleanValue CROWN_WARD;
    public static final ModConfigSpec.DoubleValue WARD_POINTS, WARD_MAX_HIT_SHARE, WARD_SOLO_FACTOR, WARD_FACTOR_PER_PLAYER, WARD_REGEN,
            WARD_FAST_REGEN, WARD_EXPOSED_REDUCTION, WARD_AFTER_EXPOSED;
    public static final ModConfigSpec.IntValue WARD_REGEN_DELAY_SECONDS, WARD_EXPOSED_SECONDS, WARD_ATTACKER_WINDOW_SECONDS, WARD_MAX_PLAYERS;
    public static final ModConfigSpec.IntValue MAX_CROWNS, RITUAL_XP_LEVELS, BLINK_RANGE, BEAM_RANGE, IFRAME_TICKS;
    public static final ModConfigSpec.DoubleValue POWER_SCALE, SPEED_BONUS, DAMAGE_BONUS, DAMAGE_REDUCTION,
            REFLECT_FRACTION, INSTANT_KILL_CHANCE, BEAM_DAMAGE;
    public static final ModConfigSpec.BooleanValue GEMS_ENABLED, STRUCTURE_GEMS_ENABLED, ALLOW_GEMS_IN_SPAWN,
            ALLOW_GEMS_IN_CLAIMED_LAND, GEM_OWNER_BINDING, GEM_ENHANCEMENTS_ENABLED, UNIQUE_FORGED_WEAPONS;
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
        ALLOW_UNFORGED = b.comment("Do crowns from the creative tab / commands (no owner) have powers? Only until a crown is forged in this world.").define("allowUnforgedCrowns", true);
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
        CONTEST_BARS = b.comment("With crownContest: show everyone a bar at the top of the screen with who holds the crown, their progress,",
                "and roughly where the crown and the Dragon Egg are.").define("contestBars", true);
        REVEAL_START_BLOCKS = b.comment("How roughly the holder's position is given when they have just taken the crown, in blocks.")
                .defineInRange("revealStartBlocks", 512, 1, 100_000);
        REVEAL_END_BLOCKS = b.comment("How precisely the holder's position is given near the end of their hold, and a dropped crown's always.")
                .defineInRange("revealEndBlocks", 32, 1, 100_000);
        EGG_REVEAL_BLOCKS = b.comment("How precisely the Dragon Egg's position is given, wherever it is.").defineInRange("eggRevealBlocks", 64, 1, 100_000);
        RITUAL_NEEDS_DRAGON_KILL = b.comment("Must the ritual's player have been at an Ender Dragon kill? The Dragon Egg it consumes is already proof.")
                .define("ritualRequiresDragonKill", false);
        GUARD_DRAGON_EGG = b.comment("The Dragon Egg cannot be stored in containers or item frames, and as a dropped item it cannot be destroyed or despawn.")
                .define("guardDragonEgg", true);
        CREATIVE_RITUAL_COUNTS = b.comment("Does a creative-mode awakening ritual use up the world's crown? If false, it makes an",
                "active test crown that a later survival ritual replaces (the test crown then becomes inert).")
                .define("creativeRitualCountsTowardLimit", false);
        UNIQUE_FORGED_WEAPONS = b.comment("The Crown Forge makes each forged weapon once per world, until the one it made is destroyed.",
                "false lets it make any number of each.").define("uniqueForgedWeapons", true);
        RITUAL_XP_LEVELS = b.comment("XP levels sacrificed in the awakening ritual.").defineInRange("ritualXpLevels", 50, 0, 1000);
        POWER_SCALE = b.comment("Multiplier applied to Hypercrown ability strengths.").defineInRange("powerScale", 1.0, 0.0, 10.0);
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
        COOLDOWN.put(Ability.BLINK, b.defineInRange("blink", 5, 0, 3600));
        COOLDOWN.put(Ability.ANCHOR, b.defineInRange("anchor", 30, 0, 3600));
        COOLDOWN.put(Ability.ENERGY_BEAM, b.defineInRange("energy_beam", 10, 0, 3600));
        COOLDOWN.put(Ability.WEATHER_CONTROL, b.defineInRange("weather_control", 60, 0, 3600));
        COOLDOWN.put(Ability.HYPERSTEP, b.defineInRange("hyperstep", 12, 1, 3600));
        COOLDOWN.put(Ability.HYPERBREAK, b.defineInRange("hyperbreak", 30, 1, 3600));
        COOLDOWN.put(Ability.CROWN_GUARD, b.defineInRange("crown_guard", 35, 1, 3600));
        COOLDOWN.put(Ability.TACTICAL_AWARENESS, b.defineInRange("tactical_awareness", 15, 1, 3600));
        COOLDOWN.put(Ability.PHASE_DASH, b.defineInRange("phase_dash", 18, 0, 3600));
        COOLDOWN.put(Ability.TIME_SNARE, b.defineInRange("time_snare", 30, 0, 3600));
        COOLDOWN.put(Ability.CHAIN_LIGHTNING, b.defineInRange("chain_lightning", 25, 0, 3600));
        COOLDOWN.put(Ability.CROWN_NOVA, b.defineInRange("crown_nova", 35, 0, 3600));
        b.pop();

        b.comment("Ability tuning").push("tuning");
        SPEED_BONUS = b.comment("Hypercrown speed bonus (+3.0 = +300%)").defineInRange("speedBonus", 3.0, 0.0, 20.0);
        DAMAGE_BONUS = b.comment("Hypercrown damage bonus (+5.0 = +500%)").defineInRange("damageBonus", 5.0, 0.0, 100.0);
        DAMAGE_REDUCTION = b.comment("Hypercrown incoming damage reduction fraction").defineInRange("damageReduction", 0.9, 0.0, 1.0);
        REFLECT_FRACTION = b.comment("Hypercrown reflected damage fraction").defineInRange("reflectFraction", 0.5, 0.0, 10.0);
        INSTANT_KILL_CHANCE = b.defineInRange("instantKillChance", 0.01, 0.0, 1.0);
        IFRAME_TICKS = b.comment("Hypercrown invulnerability after being hurt, in ticks").defineInRange("invincibilityTicks", 40, 0, 400);
        BLINK_RANGE = b.defineInRange("blinkRange", 20, 1, 128);
        BEAM_RANGE = b.defineInRange("beamRange", 50, 1, 128);
        BEAM_DAMAGE = b.comment("Hypercrown beam damage at full charge").defineInRange("beamDamage", 60.0, 0.0, 10000.0);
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
        GEM_OWNER_BINDING = b.comment("Bind each catastrophe gem to its first activating player.").define("ownerBinding", true);
        GEM_ENHANCEMENTS_ENABLED = b.comment("Allow the Celestial Focusing Table to make enhanced gems.").define("enhancementsEnabled", true);
        b.pop();

        b.comment("World interaction limits").push("gemWorld");
        ALLOW_GEMS_IN_SPAWN = b.comment("Allow catastrophe gems inside the world spawn protection radius.").define("allowGemsInSpawn", false);
        ALLOW_GEMS_IN_CLAIMED_LAND = b.comment("If false, gem activation posts GemProtectionCheckEvent so a claim integration can block it.",
                "Hypercrown ships no claim-mod integrations; without one, this setting has no effect.").define("allowGemsInClaimedLand", true);
        MAX_CRATER_SIZE = b.comment("Maximum radius of gem-created craters and block clearing (blocks).")
                .defineInRange("maxCraterSize", 25, 1, 25);
        TERRAIN_DAMAGE_MODE = b.comment("OFF: gems never change blocks. NATURAL_ONLY: only blocks in the hypercrown:gem_natural_terrain",
                "tag (plus freezing/melting water, ice and snow). FULL: any breakable non-block-entity block (old behavior).",
                "All modes also require the mobGriefing game rule and pass every chunk through GemProtectionCheckEvent.",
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

        SPEC = b.build();
    }

    public static boolean enabled(Ability a) {
        if (!CROWN_ENABLED.get()) return false;
        return ENABLED.get(a).get();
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
