package com.hooman.wintersmp;

import net.neoforged.neoforge.common.ModConfigSpec;

/** The server's settings (per world, in serverconfig/wintersmp-server.toml). */
public final class WinterConfig {
    private WinterConfig() {}

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue COMBAT_SECONDS, LUNGE_COOLDOWN_SECONDS;
    public static final ModConfigSpec.IntValue NETHER_DAY, END_DAY;
    public static final ModConfigSpec.IntValue BID_SECONDS, LATE_BID_SECONDS, MIN_RAISE, DEFAULT_BUDGET;
    public static final ModConfigSpec.IntValue TEAMMATE_GRID;
    public static final ModConfigSpec.BooleanValue BETRAYAL_AUTO;
    public static final ModConfigSpec.IntValue BETRAYAL_EVERY_DAYS, BETRAYAL_MINUTES, BETRAYAL_HOUR, BETRAYAL_WARN_HOURS, TURNCOAT_HOURS;
    public static final ModConfigSpec.IntValue KOTH_RADIUS, KOTH_HOLD_SECONDS, KOTH_LIMIT_MINUTES;
    public static final ModConfigSpec.IntValue VAULT_MIN_DISTANCE, VAULT_MAX_DISTANCE, VAULT_GRID, RACE_LIMIT_HOURS;
    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> RACE_ITEMS;
    public static final ModConfigSpec.BooleanValue END_WAITS_FOR_TEAMS, CAMERA_LOCK, CAMERA_LOCK_SINGLEPLAYER;
    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> BLOCKED_MODS;
    public static final ModConfigSpec.IntValue WIND_BURST_COOLDOWN, DENSITY_COOLDOWN, BREACH_COOLDOWN, VERDICT_COOLDOWN;

    public static final ModConfigSpec.BooleanValue HONORED, ONE_TRIAL_A_DAY, ALTAR_RUIN, GEMS_BREAK;
    public static final ModConfigSpec.IntValue TRIAL_IDLE_DAYS, WARNING_MINUTES, HUNT_HOURS, HUNT_ONLINE_HOURS, BOUNTY_RADIUS;
    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> BOUNTY;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("combat");
        COMBAT_SECONDS = b.comment("How long a player is in combat after hitting or being hit by another player. Drives the Elytra lock and the combat-log record.")
                .defineInRange("combatSeconds", 180, 5, 3600);
        LUNGE_COOLDOWN_SECONDS = b.comment("The spear's Lunge (Vanilla Backport) can be used once every this many seconds. 0 for no cooldown.")
                .defineInRange("lungeCooldownSeconds", 8, 0, 600);
        b.pop();
        b.push("season");
        NETHER_DAY = b.comment("The day of the season the Nether opens (day 1 is the day the season starts; real days). Changed in game with /winter season nether <day>; this is what a new season starts with.")
                .defineInRange("netherDay", 4, 1, 365);
        END_DAY = b.comment("The day of the season the End opens.")
                .defineInRange("endDay", 8, 1, 365);
        b.pop();
        b.push("auction");
        BID_SECONDS = b.comment("How long a player is up for bids.").defineInRange("bidSeconds", 30, 5, 600);
        LATE_BID_SECONDS = b.comment("A bid with less than this left puts the clock back to it.").defineInRange("lateBidSeconds", 15, 0, 600);
        MIN_RAISE = b.comment("How much each bid must beat the last by.").defineInRange("minRaise", 10, 1, 100000);
        DEFAULT_BUDGET = b.comment("A team's budget when its leader is first named.").defineInRange("defaultBudget", 1000, 0, 1000000);
        b.pop();
        b.push("teams");
        TEAMMATE_GRID = b.comment("Teammates' places on the Tracker Tablet are rounded to this many blocks.").defineInRange("teammateGrid", 32, 1, 1024);
        b.pop();
        b.push("betrayal");
        BETRAYAL_AUTO = b.comment("Betrayal windows open on their own during a season (operators can always open one with /winter betrayal open).")
                .define("automatic", true);
        BETRAYAL_EVERY_DAYS = b.comment("A window opens every this many days, the first this many days after the season starts.").defineInRange("everyDays", 14, 1, 365);
        BETRAYAL_MINUTES = b.comment("How long a window stays open.").defineInRange("minutes", 60, 1, 24 * 60);
        BETRAYAL_HOUR = b.comment("The hour (server time, 0 to 23) windows open at.").defineInRange("hour", 20, 0, 23);
        BETRAYAL_WARN_HOURS = b.comment("Everyone is told this many hours before a window opens.").defineInRange("warnHours", 24, 0, 24 * 14);
        TURNCOAT_HOURS = b.comment("How long a defector is marked as a turncoat.").defineInRange("turncoatHours", 24, 0, 24 * 30);
        b.pop();
        b.push("events");
        KOTH_RADIUS = b.comment("King of the hill: the ring's radius.").defineInRange("kothRadius", 8, 2, 64);
        KOTH_HOLD_SECONDS = b.comment("King of the hill: how long a team must hold the ring alone to win.").defineInRange("kothHoldSeconds", 600, 10, 7200);
        KOTH_LIMIT_MINUTES = b.comment("King of the hill: past this, the team that held it longer wins.").defineInRange("kothLimitMinutes", 60, 1, 24 * 60);
        VAULT_MIN_DISTANCE = b.comment("The lost vault: how far from spawn it can be buried, at least...").defineInRange("vaultMinDistance", 1000, 0, 100000);
        VAULT_MAX_DISTANCE = b.comment("...and at most.").defineInRange("vaultMaxDistance", 3000, 0, 100000);
        VAULT_GRID = b.comment("The lost vault is shown on the Tracker Tablet to the nearest this many blocks.").defineInRange("vaultGrid", 128, 1, 1024);
        RACE_ITEMS = b.comment("The resource race: what a team must have in its stash at once to win, as \"item count\".")
                .defineListAllowEmpty("raceItems", java.util.List.of("minecraft:heart_of_the_sea 1", "minecraft:totem_of_undying 1",
                        "minecraft:trident 1", "minecraft:wither_skeleton_skull 1", "minecraft:echo_shard 4", "minecraft:sniffer_egg 1",
                        "minecraft:enchanted_golden_apple 1", "minecraft:diamond_block 4"), () -> "minecraft:diamond 1", o -> o instanceof String);
        RACE_LIMIT_HOURS = b.comment("The resource race ends without a winner after this long.").defineInRange("raceLimitHours", 72, 1, 24 * 30);
        END_WAITS_FOR_TEAMS = b.comment("The opening of the End: on its day, the End opens only once half of each team is online, so both can fight the dragon. The team that deals it more damage claims the egg.")
                .define("endWaitsForTeams", true);
        b.pop();
        b.push("maces");
        WIND_BURST_COOLDOWN = b.comment("Seconds after a smash before the Wind Burst mace smashes again (meanwhile it hits as a plain mace).").defineInRange("windBurstCooldown", 0, 0, 3600);
        DENSITY_COOLDOWN = b.comment("The same for the Density mace.").defineInRange("densityCooldown", 60, 0, 3600);
        BREACH_COOLDOWN = b.comment("The same for the Breach mace.").defineInRange("breachCooldown", 60, 0, 3600);
        VERDICT_COOLDOWN = b.comment("The same for The Final Verdict.").defineInRange("verdictCooldown", 20, 0, 3600);
        b.pop();
        b.push("fairplay");
        CAMERA_LOCK = b.comment("No freecam: a player's world is blacked out while their camera isn't at their eyes (or behind them in third person), and operators can see it in /cheatlog. Not for operators, creative or spectators.")
                .define("cameraLock", true);
        CAMERA_LOCK_SINGLEPLAYER = b.comment("To try the camera lock out: it works in singleplayer too, for you as well, operator or creative or not (not in spectator).")
                .define("cameraLockSingleplayer", false);
        BLOCKED_MODS = b.comment("Players with one of these mods can't join (operators can). By mod id; * stands for anything, and - and _ are the same.")
                .defineListAllowEmpty("blockedMods", java.util.List.of("*freecam*", "*xray*", "tweakeroo", "wurst", "meteor-client", "liquidbounce"),
                        () -> "modid", o -> o instanceof String);
        b.pop();
        ALTAR_RUIN = b.comment("A new world builds a ruin round the Forging Altar at spawn. In a world that has its altar already, an operator can build it with /winter ruin.")
                .define("altarRuin", true);
        b.push("honoredOne");
        HONORED = b.comment("The Honored One: once a season, one player with a mace can take on five trials and then be hunted by everyone. Off, no one can start the trials; a hunt already on goes on.")
                .define("enabled", true);
        ONE_TRIAL_A_DAY = b.comment("At most one trial is finished each real day (by the server's clock).").define("oneTrialADay", true);
        TRIAL_IDLE_DAYS = b.comment("Only one player can be on the trials at a time. If they finish none for this many real days they lose their place. The gem they gave is not returned. 0 for never.")
                .defineInRange("idleDays", 7, 0, 365);
        WARNING_MINUTES = b.comment("After the last trial, how long the player alone knows before the hunt begins by itself.").defineInRange("warningMinutes", 30, 1, 24 * 60);
        HUNT_HOURS = b.comment("How long the hunt lasts, in real hours.").defineInRange("huntHours", 48, 1, 24 * 30);
        HUNT_ONLINE_HOURS = b.comment("How many of those hours the Honored One must be online; the hunt goes on until they have been.").defineInRange("onlineHours", 12, 0, 24 * 30);
        BOUNTY = b.comment("What whoever kills the Honored One and their teammates nearby share, as \"item count\".")
                .defineListAllowEmpty("bounty", java.util.List.of("minecraft:netherite_ingot 4", "minecraft:enchanted_golden_apple 2",
                        "minecraft:totem_of_undying 2", "minecraft:diamond_block 8", "minecraft:golden_apple 16", "minecraft:experience_bottle 64"),
                        () -> "minecraft:diamond 1", o -> o instanceof String);
        BOUNTY_RADIUS = b.comment("How near the kill a teammate must be to share it, in blocks.").defineInRange("bountyRadius", 64, 0, 1024);
        GEMS_BREAK = b.comment("A dormant gem carried by someone the Honored One kills breaks, and takes a beacon at the Forging Altar to mend.")
                .define("gemsBreak", false);
        b.pop();
        SPEC = b.build();
    }
}
