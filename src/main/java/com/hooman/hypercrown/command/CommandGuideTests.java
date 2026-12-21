package com.hooman.hypercrown.command;

import com.hooman.hypercrown.HypercrownMod;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The manual's command pages match the server's real commands: every command it explains exists, and every operator
 * command the mod adds is explained. ({@code /cam} is the client's own and is not on the server.)
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class CommandGuideTests {
    private CommandGuideTests() {}

    private static List<CommandGuide.Row> all() {
        List<CommandGuide.Row> rows = new ArrayList<>(CommandGuide.PLAYERS);
        for (Map.Entry<String, List<CommandGuide.Row>> page : CommandGuide.OPERATORS) rows.addAll(page.getValue());
        rows.removeIf(CommandGuide.Row::heading);
        return rows;
    }

    /** The words of a usage before its first value to give. */
    private static List<String> literals(String usage) {
        List<String> words = new ArrayList<>();
        for (String word : usage.substring(1).split(" ")) {
            if (word.isEmpty() || "<[\"|".chars().anyMatch(c -> word.indexOf(c) >= 0)) break;
            words.add(word);
        }
        return words;
    }

    @GameTest(template = "test_floor")
    public static void manualCommandsAreTheRealOnes(GameTestHelper helper) {
        CommandNode<CommandSourceStack> root = helper.getLevel().getServer().getCommands().getDispatcher().getRoot();
        List<String> ids = new ArrayList<>();
        for (CommandGuide.Row row : all()) {
            helper.assertTrue(!ids.contains(row.id()), "two rows are " + row.id());
            ids.add(row.id());
            helper.assertTrue(CommandGuide.fill(row.usage()).startsWith("/"), "no fill for " + row.usage());
            if (row.usage().startsWith("/cam")) continue;
            CommandNode<CommandSourceStack> node = root;
            for (String word : literals(row.usage())) {
                node = node.getChild(word);
                helper.assertTrue(node != null, "the manual explains " + row.usage() + ", but the server has no '" + word + "' there");
            }
        }

        // Every operator command the mod adds (the second word of /hypercrown, the third of /bans admin) is explained.
        List<String> usages = all().stream().map(CommandGuide.Row::usage).toList();
        for (CommandNode<CommandSourceStack> child : root.getChild("hypercrown").getChildren()) {
            if (!(child instanceof LiteralCommandNode<CommandSourceStack>)) continue;
            String prefix = "/hypercrown " + child.getName();
            helper.assertTrue(usages.stream().anyMatch(u -> u.equals(prefix) || u.startsWith(prefix + " ")), "the manual doesn't explain " + prefix);
        }
        for (CommandNode<CommandSourceStack> child : root.getChild("bans").getChild("admin").getChildren()) {
            String prefix = "/bans admin " + child.getName();
            helper.assertTrue(usages.stream().anyMatch(u -> u.equals(prefix) || u.startsWith(prefix + " ")), "the manual doesn't explain " + prefix);
        }
        helper.assertTrue(usages.contains("/deaths <player>") && root.getChild("deaths").getChild("player") != null, "/deaths <player> is not explained");

        // Filling stops at the first value to give, so the chat box holds what can't be wrong.
        helper.assertTrue(CommandGuide.fill("/hypercrown contest sethold <minutes>").equals("/hypercrown contest sethold "), "fill of sethold");
        helper.assertTrue(CommandGuide.fill("/bans vote <n> yes|no").equals("/bans vote "), "fill of vote");
        helper.assertTrue(CommandGuide.fill("/hypercrown omen status").equals("/hypercrown omen status"), "fill of a whole command");
        helper.succeed();
    }
}
