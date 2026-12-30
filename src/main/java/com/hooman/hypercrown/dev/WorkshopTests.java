package com.hooman.hypercrown.dev;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.config.HypercrownConfig;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * The Developer Workshop and the crown's cooldowns. A workspace with config backups (larger than anything a client
 * sends) still reads; the built-in list takes its cooldowns from the config's defaults; a save writes only what the
 * operator changed, judged against what the client received; and loading a world's saved workshop leaves the config
 * alone. Before this, a workshop that couldn't read the server's copy fell back to a list with 0 for every newer
 * ability, and its next save wrote those 0s into the config.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class WorkshopTests {
    private WorkshopTests() {}

    /** The server's copy as it stands: the built-in list, with the config's switches and cooldowns. */
    private static DeveloperWorkspace current() {
        DeveloperWorkspace workspace = DeveloperWorkspace.defaults();
        DeveloperToolService.syncCoreFromSpec(workspace);
        return workspace;
    }

    private static DeveloperWorkspace.AbilityDraft draft(DeveloperWorkspace workspace, Ability ability) {
        return workspace.abilities.stream().filter(d -> d.id.equals(ability.key())).findFirst().orElseThrow();
    }

    private static int configured(Ability ability) {
        return (int) Math.round(draft(current(), ability).cooldownSeconds);
    }

    @GameTest(template = "test_floor", batch = "workshop")
    public static void workshopDefaultsAreTheConfigDefaults(GameTestHelper helper) {
        DeveloperWorkspace defaults = DeveloperWorkspace.defaults();
        for (Ability ability : Ability.values()) {
            double cooldown = draft(defaults, ability).cooldownSeconds;
            helper.assertTrue(cooldown == HypercrownConfig.defaultCooldownSeconds(ability),
                    "the workshop's built-in cooldown for " + ability.key() + " is " + cooldown + ", not the config's " + HypercrownConfig.defaultCooldownSeconds(ability));
        }
        for (Ability ability : List.of(Ability.WHITEOUT, Ability.TRUE_ORBITAL, Ability.ZERO_HOOK, Ability.GLACIATE, Ability.SHADOWSTALK, Ability.BLINK))
            helper.assertTrue(draft(defaults, ability).cooldownSeconds > 0, "the built-in cooldown for " + ability.key() + " is 0");
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "workshop")
    public static void workshopReadsAWorkspaceWithBackups(GameTestHelper helper) {
        DeveloperWorkspace workspace = current();
        String values = "{" + "\"x\":0,".repeat(1_500) + "\"y\":0}";
        for (int i = 0; i < 5; i++) {
            DeveloperWorkspace.ConfigBackup backup = new DeveloperWorkspace.ConfigBackup();
            backup.createdAt = i;
            backup.valuesJson = values;
            workspace.configBackups.add(backup);
        }
        String json = DeveloperWorkspace.GSON.toJson(workspace);
        helper.assertTrue(json.length() > DeveloperWorkspace.MAX_JSON_CHARS, "the test workspace isn't larger than a client's limit: " + json.length());
        boolean refused = false;
        try { DeveloperWorkspace.parse(json); } catch (RuntimeException expected) { refused = true; }
        helper.assertTrue(refused, "a client's save that large was accepted");
        DeveloperWorkspace read = DeveloperWorkspace.parseStored(json);
        helper.assertTrue(read.configBackups.size() == 5, "the backups didn't survive reading");
        for (Ability ability : Ability.values())
            helper.assertTrue(draft(read, ability).cooldownSeconds == draft(workspace, ability).cooldownSeconds, "the cooldown for " + ability.key() + " changed in reading");

        // What a client sends leaves the backups out, and stays well under its limit.
        workspace.configBackups.clear();
        workspace.sentFrom = workspace.coreValues();
        String sent = DeveloperWorkspace.GSON.toJson(workspace);
        helper.assertTrue(sent.length() < DeveloperWorkspace.MAX_JSON_CHARS * 0.9, "a save without backups is near the client's limit: " + sent.length());
        helper.assertTrue(DeveloperWorkspace.parse(sent).sentFrom.size() == workspace.coreValues().size(), "a save's received values didn't come through");
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "workshop")
    public static void workshopSaveWritesOnlyWhatWasChanged(GameTestHelper helper) {
        DeveloperWorkspace server = current();

        // An operator changes one cooldown: that one change, and nothing else.
        DeveloperWorkspace edited = DeveloperWorkspace.parseStored(DeveloperWorkspace.GSON.toJson(server));
        edited.sentFrom = edited.coreValues();
        int hook = configured(Ability.ZERO_HOOK) + 7;
        draft(edited, Ability.ZERO_HOOK).cooldownSeconds = hook;
        List<Map.Entry<ModConfigSpec.ConfigValue<?>, Object>> changes = DeveloperToolService.coreChanges(edited, server);
        helper.assertTrue(changes.size() == 1 && String.join(".", changes.get(0).getKey().getPath()).equals("cooldowns.zero_hook")
                && changes.get(0).getValue().equals(hook), "one edited cooldown made these changes: " + describe(changes));

        // The failure that zeroed the cooldowns: a copy that isn't the server's (every newer ability at 0), saved with
        // nothing changed in it. Judged against what that client had, nothing was changed, so nothing is written.
        DeveloperWorkspace stale = DeveloperWorkspace.defaults();
        for (DeveloperWorkspace.AbilityDraft d : stale.abilities) if (d.core) d.cooldownSeconds = 0;
        stale.sentFrom = stale.coreValues();
        draft(stale, Ability.ZERO_HOOK).cooldownSeconds = hook;
        changes = DeveloperToolService.coreChanges(stale, server);
        helper.assertTrue(changes.size() == 1 && String.join(".", changes.get(0).getKey().getPath()).equals("cooldowns.zero_hook"),
                "a save from a copy that isn't the server's wrote what wasn't changed: " + describe(changes));

        // Settings changed since the client's copy (here Whiteout, in the config tab) aren't put back by its next save.
        DeveloperWorkspace behind = DeveloperWorkspace.parseStored(DeveloperWorkspace.GSON.toJson(server));
        draft(behind, Ability.WHITEOUT).cooldownSeconds = configured(Ability.WHITEOUT) + 100;
        behind.sentFrom = behind.coreValues();
        helper.assertTrue(DeveloperToolService.coreChanges(behind, server).isEmpty(), "a save from an out-of-date copy wrote over a newer setting");

        // An out-of-range cooldown is refused, not clamped or half-written.
        DeveloperWorkspace wrong = DeveloperWorkspace.parseStored(DeveloperWorkspace.GSON.toJson(server));
        wrong.sentFrom = wrong.coreValues();
        draft(wrong, Ability.HYPERSTEP).cooldownSeconds = 0; // its range starts at 1
        boolean refused = false;
        try { DeveloperToolService.coreChanges(wrong, server); } catch (IllegalArgumentException expected) { refused = true; }
        helper.assertTrue(refused, "a cooldown below its range was accepted");

        // Undo and redo send no received values: they're judged against the server's copy.
        DeveloperWorkspace undo = DeveloperWorkspace.parseStored(DeveloperWorkspace.GSON.toJson(server));
        draft(undo, Ability.GLACIATE).cooldownSeconds = configured(Ability.GLACIATE) + 3;
        changes = DeveloperToolService.coreChanges(undo, server);
        helper.assertTrue(changes.size() == 1 && String.join(".", changes.get(0).getKey().getPath()).equals("cooldowns.glaciate"), "an undo's change wasn't found: " + describe(changes));
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "workshop")
    public static void workshopLoadLeavesTheConfigAlone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Path file = DeveloperToolService.workspacePath(server);
        Map<Ability, Integer> before = new java.util.EnumMap<>(Ability.class);
        for (Ability ability : Ability.values()) before.put(ability, configured(ability));
        String kept = null;
        try {
            kept = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
            // A world's saved workshop with every cooldown at 0, as the broken workshop left one.
            DeveloperWorkspace zeroed = DeveloperWorkspace.defaults();
            for (DeveloperWorkspace.AbilityDraft d : zeroed.abilities) if (d.core) d.cooldownSeconds = 0;
            Files.createDirectories(file.getParent());
            Files.writeString(file, DeveloperWorkspace.GSON.toJson(zeroed), StandardCharsets.UTF_8);

            DeveloperToolService.ServerState state = DeveloperToolService.load(server);
            for (Ability ability : Ability.values()) {
                helper.assertTrue(configured(ability) == before.get(ability), "loading a saved workshop changed the config's cooldown for " + ability.key());
                helper.assertTrue(Math.round(draft(state.workspace, ability).cooldownSeconds) == before.get(ability),
                        "the loaded workshop doesn't show the config's cooldown for " + ability.key());
            }
        } catch (java.io.IOException exception) {
            throw new IllegalStateException(exception);
        } finally {
            try {
                if (kept != null) Files.writeString(file, kept, StandardCharsets.UTF_8);
                else Files.deleteIfExists(file);
            } catch (java.io.IOException ignored) { }
        }
        helper.succeed();
    }

    /** The Config tab can set every number, switch, word and choice: each takes its own current value back. */
    /** A world saved by an older version still loads (it is read as a player joins, so failing kicks everyone who tries). */
    @GameTest(template = "test_floor", batch = "workshop")
    public static void workshopLoadsAWorldFromAnOlderVersion(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Path file = DeveloperToolService.workspacePath(server);
        String kept = null;
        try {
            kept = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
            DeveloperWorkspace old = DeveloperWorkspace.defaults();
            // Crown Nova, since replaced; a move added since, missing; one of the operator's own; and one of theirs whose name is now taken.
            DeveloperWorkspace.AbilityDraft nova = draft(old, Ability.BACKBLAST);
            nova.id = "crown_nova";
            old.abilities.removeIf(d -> d.id.equals(Ability.ATOMIC.key()));
            draft(old, Ability.LIFTOFF).core = false;
            DeveloperWorkspace.AbilityDraft own = DeveloperWorkspace.GSON.fromJson(DeveloperWorkspace.GSON.toJson(nova), DeveloperWorkspace.AbilityDraft.class);
            own.id = "my_own_move";
            own.core = false;
            old.abilities.add(own);
            Files.createDirectories(file.getParent());
            Files.writeString(file, DeveloperWorkspace.GSON.toJson(old), StandardCharsets.UTF_8);

            DeveloperWorkspace loaded = DeveloperToolService.load(server).workspace;
            helper.assertTrue(loaded.abilities.stream().noneMatch(d -> d.id.equals("crown_nova")), "Crown Nova is still in the workshop");
            helper.assertTrue(loaded.abilities.stream().anyMatch(d -> d.id.equals("my_own_move") && !d.core), "an operator's own ability was lost");
            for (Ability ability : Ability.values()) helper.assertTrue(draft(loaded, ability).core, ability.key() + " isn't a built-in ability");
        } catch (java.io.IOException exception) {
            throw new IllegalStateException(exception);
        } finally {
            try {
                if (kept != null) Files.writeString(file, kept, StandardCharsets.UTF_8);
                else Files.deleteIfExists(file);
            } catch (java.io.IOException ignored) { }
        }
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "workshop")
    public static void workshopConfigTabTakesEverySetting(GameTestHelper helper) {
        int checked = 0;
        for (Map.Entry<String, ModConfigSpec.ConfigValue<?>> entry : DeveloperToolService.CONFIG_VALUES.entrySet()) {
            ModConfigSpec.ConfigValue<?> config = entry.getValue();
            Object value = config.get();
            if (value instanceof List<?>) continue; // lists are edited in the file
            Class<?> type = DeveloperToolService.valueType(config);
            helper.assertTrue(type != Object.class, entry.getKey() + " has no known type");
            Object decoded = DeveloperToolService.decodeConfigValue(config, DeveloperWorkspace.GSON.toJsonTree(value instanceof Enum<?> e ? e.name() : value));
            helper.assertTrue(value.equals(decoded) && config.getSpec().test(decoded), entry.getKey() + " didn't take its own value: " + value + " came back as " + decoded);
            checked++;
        }
        helper.assertTrue(checked > 100, "only " + checked + " settings were checked");
        helper.succeed();
    }

    private static String describe(List<Map.Entry<ModConfigSpec.ConfigValue<?>, Object>> changes) {
        return changes.stream().map(c -> String.join(".", c.getKey().getPath()) + "=" + c.getValue()).toList().toString();
    }
}
