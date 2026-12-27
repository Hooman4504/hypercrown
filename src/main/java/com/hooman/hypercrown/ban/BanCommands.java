package com.hooman.hypercrown.ban;

import com.hooman.hypercrown.HypercrownMod;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /bans}: opens the board. {@code /bans list}, {@code /bans vote <number> yes|no},
 * {@code /bans propose item <item>|hand|tag <tag>|hotbar|mod <mod> <length> [reason]} (hotbar: the different items in the
 * hotbar, banned together as a set), {@code /bans propose craft ...} (the same, banning it only from crafting: it can
 * still be used), {@code /bans lift item <item>|tag <tag>|mod <mod>|target "<code>" [reason]}.
 * Operators: {@code /bans admin ban|lift|cancel|close|resetcooldowns} ({@code ban craft ...} for a crafting ban).
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class BanCommands {
    private BanCommands() {}

    private static final SuggestionProvider<CommandSourceStack> LENGTHS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(Bans.durations().stream().map(BanText::token), builder);
    private static final SuggestionProvider<CommandSourceStack> ANY_LENGTH = (ctx, builder) ->
            SharedSuggestionProvider.suggest(java.util.List.of("1d", "3d", "7d", "30d", "12h", "permanent"), builder);
    private static final SuggestionProvider<CommandSourceStack> MODS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(ModList.get().getMods().stream().map(m -> m.getModId()), builder);
    private static final SuggestionProvider<CommandSourceStack> BANNED_ITEMS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(BanData.get(ctx.getSource().getServer()).bans().stream()
                    .filter(b -> b.target().kind() == BanTarget.Kind.ITEM).map(b -> b.target().id()), builder);
    private static final SuggestionProvider<CommandSourceStack> BANNED_MODS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(BanData.get(ctx.getSource().getServer()).bans().stream()
                    .filter(b -> b.target().kind() == BanTarget.Kind.MOD).map(b -> b.target().id()), builder);
    private static final SuggestionProvider<CommandSourceStack> TAGS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(ctx.getSource().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ITEM)
                    .getTagNames().map(tag -> tag.location().toString()), builder);
    private static final SuggestionProvider<CommandSourceStack> BANNED_TAGS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(BanData.get(ctx.getSource().getServer()).bans().stream()
                    .filter(b -> b.target().kind() == BanTarget.Kind.TAG).map(b -> b.target().id()), builder);
    /** Any banned thing, as its quoted code ("set:minecraft:mace,minecraft:trident"): how a set is named in a command. */
    private static final SuggestionProvider<CommandSourceStack> BANNED_ANY = (ctx, builder) ->
            SharedSuggestionProvider.suggest(BanData.get(ctx.getSource().getServer()).bans().stream()
                    .map(b -> "\"" + b.target().encode() + "\""), builder);
    private static final SuggestionProvider<CommandSourceStack> VOTES = (ctx, builder) ->
            SharedSuggestionProvider.suggest(BanData.get(ctx.getSource().getServer()).votes().stream().map(v -> String.valueOf(v.id)), builder);

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        CommandBuildContext context = event.getBuildContext();
        event.getDispatcher().register(Commands.literal("bans")
                .executes(ctx -> {
                    Bans.sync(ctx.getSource().getPlayerOrException(), true);
                    return 1;
                })
                .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
                .then(Commands.literal("vote").then(Commands.argument("vote", IntegerArgumentType.integer(1)).suggests(VOTES)
                        .then(Commands.literal("yes").executes(ctx -> vote(ctx, true)))
                        .then(Commands.literal("no").executes(ctx -> vote(ctx, false)))))
                .then(proposeTargets(Commands.literal("propose"), context, false)
                        .then(proposeTargets(Commands.literal("craft"), context, true)))
                .then(Commands.literal("lift")
                        .then(Commands.literal("item").then(withReason(Commands.argument("item", ItemArgument.item(context)).suggests(BANNED_ITEMS),
                                ctx -> BanTarget.item(ItemArgument.getItem(ctx, "item").getItem()), true)))
                        .then(Commands.literal("mod").then(withReason(Commands.argument("mod", StringArgumentType.word()).suggests(BANNED_MODS),
                                ctx -> BanTarget.mod(StringArgumentType.getString(ctx, "mod")), true)))
                        .then(Commands.literal("tag").then(withReason(Commands.argument("tag", ResourceLocationArgument.id()).suggests(BANNED_TAGS),
                                ctx -> BanTarget.tag(ResourceLocationArgument.getId(ctx, "tag")), true)))
                        .then(Commands.literal("target").then(withReason(Commands.argument("target", StringArgumentType.string()).suggests(BANNED_ANY),
                                ctx -> coded(ctx, "target"), true))))
                .then(Commands.literal("admin").requires(s -> s.hasPermission(2))
                        .then(adminTargets(Commands.literal("ban"), context, false)
                                .then(adminTargets(Commands.literal("craft"), context, true)))
                        .then(Commands.literal("lift")
                                .then(Commands.literal("item").then(Commands.argument("item", ItemArgument.item(context)).suggests(BANNED_ITEMS)
                                        .executes(ctx -> adminLift(ctx, BanTarget.item(ItemArgument.getItem(ctx, "item").getItem())))))
                                .then(Commands.literal("mod").then(Commands.argument("mod", StringArgumentType.word()).suggests(BANNED_MODS)
                                        .executes(ctx -> adminLift(ctx, BanTarget.mod(StringArgumentType.getString(ctx, "mod"))))))
                                .then(Commands.literal("tag").then(Commands.argument("tag", ResourceLocationArgument.id()).suggests(BANNED_TAGS)
                                        .executes(ctx -> adminLift(ctx, BanTarget.tag(ResourceLocationArgument.getId(ctx, "tag"))))))
                                .then(Commands.literal("target").then(Commands.argument("target", StringArgumentType.string()).suggests(BANNED_ANY)
                                        .executes(ctx -> adminLift(ctx, coded(ctx, "target"))))))
                        .then(Commands.literal("cancel").then(Commands.argument("vote", IntegerArgumentType.integer(1)).suggests(VOTES)
                                .executes(ctx -> {
                                    boolean done = Bans.cancel(ctx.getSource().getServer(), IntegerArgumentType.getInteger(ctx, "vote"), who(ctx.getSource()));
                                    if (!done) ctx.getSource().sendFailure(Component.translatable("ban.hypercrown.refuse.no_such_vote"));
                                    return done ? 1 : 0;
                                })))
                        .then(Commands.literal("close").then(Commands.argument("vote", IntegerArgumentType.integer(1)).suggests(VOTES)
                                .executes(ctx -> {
                                    boolean done = Bans.closeNow(ctx.getSource().getServer(), IntegerArgumentType.getInteger(ctx, "vote"));
                                    if (!done) ctx.getSource().sendFailure(Component.translatable("ban.hypercrown.refuse.no_such_vote"));
                                    return done ? 1 : 0;
                                })))
                        .then(Commands.literal("resetcooldowns").executes(ctx -> {
                            BanData.get(ctx.getSource().getServer()).clearCooldowns();
                            Bans.syncAll(ctx.getSource().getServer());
                            ctx.getSource().sendSuccess(() -> Component.translatable("ban.hypercrown.cooldowns_reset"), true);
                            return 1;
                        }))));
    }

    /**
     * The things a vote can be called on, under {@code node}: an item, the held item, a tag, the hotbar's items, a mod;
     * each then a length and an optional reason. {@code craftOnly}: a vote to ban it only from crafting.
     */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> proposeTargets(
            com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> node, CommandBuildContext context, boolean craftOnly) {
        return node
                .then(Commands.literal("item").then(Commands.argument("item", ItemArgument.item(context))
                        .then(withReason(Commands.argument("length", StringArgumentType.word()).suggests(LENGTHS),
                                ctx -> BanTarget.item(ItemArgument.getItem(ctx, "item").getItem()), false, craftOnly))))
                .then(Commands.literal("hand").then(withReason(Commands.argument("length", StringArgumentType.word()).suggests(LENGTHS),
                        ctx -> held(ctx.getSource()), false, craftOnly)))
                .then(Commands.literal("tag").then(Commands.argument("tag", ResourceLocationArgument.id()).suggests(TAGS)
                        .then(withReason(Commands.argument("length", StringArgumentType.word()).suggests(LENGTHS),
                                ctx -> BanTarget.tag(ResourceLocationArgument.getId(ctx, "tag")), false, craftOnly))))
                .then(Commands.literal("hotbar").then(withReason(Commands.argument("length", StringArgumentType.word()).suggests(LENGTHS),
                        ctx -> hotbar(ctx.getSource()), false, craftOnly)))
                .then(Commands.literal("mod").then(Commands.argument("mod", StringArgumentType.word()).suggests(MODS)
                        .then(withReason(Commands.argument("length", StringArgumentType.word()).suggests(LENGTHS),
                                ctx -> BanTarget.mod(StringArgumentType.getString(ctx, "mod")), false, craftOnly))));
    }

    /** What an operator can ban at once, under {@code node}, as for votes; the length (default until lifted) and reason optional. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> adminTargets(
            com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> node, CommandBuildContext context, boolean craftOnly) {
        return node
                .then(Commands.literal("item").then(Commands.argument("item", ItemArgument.item(context))
                        .executes(ctx -> adminBan(ctx, BanTarget.item(ItemArgument.getItem(ctx, "item").getItem()), "permanent", "", craftOnly))
                        .then(adminLength(ctx -> BanTarget.item(ItemArgument.getItem(ctx, "item").getItem()), craftOnly))))
                .then(Commands.literal("hand")
                        .executes(ctx -> adminBan(ctx, held(ctx.getSource()), "permanent", "", craftOnly))
                        .then(adminLength(ctx -> held(ctx.getSource()), craftOnly)))
                .then(Commands.literal("mod").then(Commands.argument("mod", StringArgumentType.word()).suggests(MODS)
                        .executes(ctx -> adminBan(ctx, BanTarget.mod(StringArgumentType.getString(ctx, "mod")), "permanent", "", craftOnly))
                        .then(adminLength(ctx -> BanTarget.mod(StringArgumentType.getString(ctx, "mod")), craftOnly))))
                .then(Commands.literal("tag").then(Commands.argument("tag", ResourceLocationArgument.id()).suggests(TAGS)
                        .executes(ctx -> adminBan(ctx, BanTarget.tag(ResourceLocationArgument.getId(ctx, "tag")), "permanent", "", craftOnly))
                        .then(adminLength(ctx -> BanTarget.tag(ResourceLocationArgument.getId(ctx, "tag")), craftOnly))))
                .then(Commands.literal("hotbar")
                        .executes(ctx -> adminBan(ctx, hotbar(ctx.getSource()), "permanent", "", craftOnly))
                        .then(adminLength(ctx -> hotbar(ctx.getSource()), craftOnly)));
    }

    private interface Target {
        BanTarget get(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException;
    }

    /** {@code <argument> [reason]}, calling a vote (or, for {@code lift}, a vote to lift). */
    private static ArgumentBuilder<CommandSourceStack, ?> withReason(ArgumentBuilder<CommandSourceStack, ?> argument, Target target, boolean lift) {
        return withReason(argument, target, lift, false);
    }

    private static ArgumentBuilder<CommandSourceStack, ?> withReason(ArgumentBuilder<CommandSourceStack, ?> argument, Target target, boolean lift,
                                                                     boolean craftOnly) {
        return argument.executes(ctx -> propose(ctx, target.get(ctx), lift, craftOnly, ""))
                .then(Commands.argument("reason", StringArgumentType.greedyString())
                        .executes(ctx -> propose(ctx, target.get(ctx), lift, craftOnly, StringArgumentType.getString(ctx, "reason"))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> adminLength(Target target, boolean craftOnly) {
        return Commands.argument("length", StringArgumentType.word()).suggests(ANY_LENGTH)
                .executes(ctx -> adminBan(ctx, target.get(ctx), StringArgumentType.getString(ctx, "length"), "", craftOnly))
                .then(Commands.argument("reason", StringArgumentType.greedyString())
                        .executes(ctx -> adminBan(ctx, target.get(ctx), StringArgumentType.getString(ctx, "length"),
                                StringArgumentType.getString(ctx, "reason"), craftOnly)));
    }

    private static BanTarget held(CommandSourceStack source) throws CommandSyntaxException {
        ItemStack stack = source.getPlayerOrException().getMainHandItem();
        if (stack.isEmpty()) throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.translatable("ban.hypercrown.refuse.empty_hand")).create();
        return BanTarget.item(stack.getItem());
    }

    /** The different items in the player's hotbar, as a set (one item alone is just that item). */
    private static BanTarget hotbar(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        java.util.List<net.minecraft.world.item.Item> items = new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) items.add(player.getInventory().getItem(i).getItem());
        BanTarget set = BanTarget.set(items);
        if (set == null) throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.translatable("ban.hypercrown.refuse.small_set", "")).create();
        return set;
    }

    private static BanTarget coded(CommandContext<CommandSourceStack> ctx, String argument) throws CommandSyntaxException {
        String text = StringArgumentType.getString(ctx, argument);
        BanTarget target = BanTarget.decode(text);
        if (target == null) throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.translatable("ban.hypercrown.refuse.unknown", text)).create();
        return target;
    }

    private static String who(CommandSourceStack source) {
        return source.getTextName();
    }

    private static int propose(CommandContext<CommandSourceStack> ctx, BanTarget target, boolean lift, boolean craftOnly, String reason)
            throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        int hours = 0;
        if (!lift) {
            hours = BanText.parse(StringArgumentType.getString(ctx, "length"));
            if (hours < 0) {
                ctx.getSource().sendFailure(Component.translatable("ban.hypercrown.refuse.duration", StringArgumentType.getString(ctx, "length")));
                return 0;
            }
        }
        Component refusal = Bans.propose(player, target, lift, craftOnly, hours, reason);
        if (refusal != null) {
            ctx.getSource().sendFailure(refusal);
            return 0;
        }
        return 1;
    }

    private static int vote(CommandContext<CommandSourceStack> ctx, boolean yes) throws CommandSyntaxException {
        Component refusal = Bans.vote(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "vote"), yes);
        if (refusal != null) {
            ctx.getSource().sendFailure(refusal);
            return 0;
        }
        return 1;
    }

    private static int adminBan(CommandContext<CommandSourceStack> ctx, BanTarget target, String length, String reason, boolean craftOnly) {
        int hours = BanText.parse(length);
        if (hours < 0) {
            ctx.getSource().sendFailure(Component.translatable("ban.hypercrown.refuse.duration", length));
            return 0;
        }
        if (!target.exists()) {
            ctx.getSource().sendFailure(Component.translatable("ban.hypercrown.refuse.unknown", target.id()));
            return 0;
        }
        Bans.adminBan(ctx.getSource().getServer(), target, hours, reason, who(ctx.getSource()), craftOnly);
        return 1;
    }

    private static int adminLift(CommandContext<CommandSourceStack> ctx, BanTarget target) {
        if (Bans.adminLift(ctx.getSource().getServer(), target, who(ctx.getSource()))) return 1;
        ctx.getSource().sendFailure(Component.translatable("ban.hypercrown.refuse.not_banned", Bans.name(target)));
        return 0;
    }

    private static int list(CommandSourceStack source) {
        BanData data = BanData.get(source.getServer());
        long now = Bans.now();
        if (data.bans().isEmpty()) source.sendSuccess(() -> Component.translatable("ban.hypercrown.list.none").withStyle(ChatFormatting.GRAY), false);
        else source.sendSuccess(() -> Component.translatable("ban.hypercrown.list.header", data.bans().size()).withStyle(ChatFormatting.GOLD), false);
        for (Ban ban : data.bans()) {
            MutableComponent line = Component.literal(" ⛔ ").withStyle(ChatFormatting.RED).append(Bans.name(ban.target()).copy().withStyle(ChatFormatting.WHITE));
            if (ban.craftOnly()) line.append(Component.literal(" ").append(Component.translatable("ban.hypercrown.craft_only")).withStyle(ChatFormatting.GOLD));
            line
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)).append(BanText.remaining(ban, now).copy().withStyle(ChatFormatting.YELLOW))
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)).append(BanText.source(ban).copy().withStyle(ChatFormatting.GRAY));
            if (!ban.reason().isEmpty()) line.append(Component.literal(" \"" + ban.reason() + "\"").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            source.sendSuccess(() -> line, false);
        }
        for (BanVote vote : data.votes()) {
            Component what = vote.lift ? Component.translatable("ban.hypercrown.bar.lift", Bans.name(vote.target))
                    : Component.translatable(vote.craftOnly ? "ban.hypercrown.bar.ban_craft" : "ban.hypercrown.bar.ban", Bans.name(vote.target),
                    BanText.length(vote.hours));
            source.sendSuccess(() -> Component.literal(" ⚖ #" + vote.id + " ").withStyle(ChatFormatting.GOLD).append(what)
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable("ban.hypercrown.tally", vote.yes(), vote.no()))
                    .append(Component.literal(" · " + BanText.left(vote.closes - now)).withStyle(ChatFormatting.YELLOW)), false);
        }
        return data.bans().size();
    }
}
