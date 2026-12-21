package com.hooman.wintersmp.command;

import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.betrayal.Betrayal;
import com.hooman.wintersmp.events.BigEvents;
import com.hooman.wintersmp.events.Dragon;
import com.hooman.wintersmp.events.EventData;
import com.hooman.wintersmp.events.EventKind;
import com.hooman.wintersmp.mace.MaceKind;
import com.hooman.wintersmp.mace.Maces;
import com.hooman.wintersmp.season.Season;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Stage 2's commands. For everyone: {@code /defect}; for leaders: {@code /offer <player> <diamonds>} and
 * {@code /exile <player>}. For operators: {@code /winter betrayal open|close|next|status}, {@code /winter event
 * koth|race|vault <hours>|start|cancel|status|prize|again}, {@code /winter end open} and {@code /winter mace give|forget|list}.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class StageTwoCommands {
    private StageTwoCommands() {}

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("defect").executes(ctx -> report(ctx.getSource(), Betrayal.defect(ctx.getSource().getPlayerOrException()))));
        d.register(Commands.literal("offer").then(Commands.argument("player", GameProfileArgument.gameProfile())
                .then(Commands.argument("diamonds", IntegerArgumentType.integer(0, 64 * 54)).executes(ctx -> {
                    GameProfile target = one(ctx);
                    return report(ctx.getSource(), Betrayal.offer(ctx.getSource().getPlayerOrException(), target.getId(), target.getName(),
                            IntegerArgumentType.getInteger(ctx, "diamonds")));
                }))));
        d.register(Commands.literal("exile").then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(ctx -> {
            GameProfile target = one(ctx);
            return report(ctx.getSource(), Betrayal.exile(ctx.getSource().getPlayerOrException(), target.getId(), target.getName()));
        })));
        d.register(Commands.literal("winter").requires(s -> s.hasPermission(2))
                .then(Commands.literal("betrayal")
                        .then(Commands.literal("open").executes(ctx -> openWindow(ctx.getSource(), 60))
                                .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 24 * 60))
                                        .executes(ctx -> openWindow(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "minutes")))))
                        .then(Commands.literal("close").executes(ctx -> { Betrayal.close(ctx.getSource().getServer(), System.currentTimeMillis()); return 1; }))
                        .then(Commands.literal("next").then(Commands.argument("hours", DoubleArgumentType.doubleArg(0, 24 * 365)).executes(ctx -> {
                            Betrayal.schedule(ctx.getSource().getServer(), System.currentTimeMillis() + Math.round(DoubleArgumentType.getDouble(ctx, "hours") * 3_600_000));
                            return windowStatus(ctx.getSource());
                        })))
                        .then(Commands.literal("status").executes(ctx -> windowStatus(ctx.getSource()))))
                .then(Commands.literal("event")
                        .then(schedule("koth", EventKind.KOTH))
                        .then(schedule("race", EventKind.RACE))
                        .then(schedule("vault", EventKind.VAULT))
                        .then(Commands.literal("start").executes(ctx -> {
                            EventData.Event e = EventData.get(ctx.getSource().getServer()).event;
                            if (e == null || e.state == EventData.State.RUNNING) return fail(ctx.getSource(), "message.wintersmp.event_none");
                            BigEvents.start(ctx.getSource().getServer(), e, System.currentTimeMillis());
                            return 1;
                        }))
                        .then(Commands.literal("cancel").executes(ctx -> { BigEvents.cancel(ctx.getSource().getServer()); return 1; }))
                        .then(Commands.literal("status").executes(ctx -> eventStatus(ctx.getSource())))
                        .then(Commands.literal("again").then(kindArg().executes(ctx -> {
                            EventData data = EventData.get(ctx.getSource().getServer());
                            data.done.remove(kind(ctx));
                            data.setDirty();
                            return say(ctx.getSource(), "message.wintersmp.event_again", Component.translatable(kind(ctx).key()));
                        })))
                        .then(Commands.literal("prize").then(kindArg()
                                .then(Commands.literal("add").executes(ctx -> prizeAdd(ctx)))
                                .then(Commands.literal("clear").executes(ctx -> {
                                    EventData data = EventData.get(ctx.getSource().getServer());
                                    data.prizes.remove(kind(ctx));
                                    data.setDirty();
                                    return prizeList(ctx);
                                }))
                                .then(Commands.literal("list").executes(ctx -> prizeList(ctx))))))
                .then(Commands.literal("end").then(Commands.literal("open").executes(ctx -> {
                    Dragon.open(ctx.getSource().getServer());
                    return 1;
                })))
                .then(Commands.literal("mace")
                        .then(Commands.literal("give").then(maceArg().then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                            MaceKind kind = mace(ctx);
                            ItemStack stack = Maces.make(ctx.getSource().getServer(), kind);
                            if (stack.isEmpty()) return fail(ctx.getSource(), "message.wintersmp.mace_made", stack(ctx, kind).getHoverName());
                            ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
                            com.hooman.wintersmp.events.Prizes.give(player, stack);
                            return say(ctx.getSource(), "message.wintersmp.mace_given", stack.getHoverName(), player.getDisplayName());
                        }))))
                        .then(Commands.literal("forget").then(maceArg().executes(ctx -> {
                            Maces.forget(ctx.getSource().getServer(), mace(ctx));
                            return say(ctx.getSource(), "message.wintersmp.mace_forgotten", stack(ctx, mace(ctx)).getHoverName());
                        })))
                        .then(Commands.literal("list").executes(ctx -> {
                            for (MaceKind kind : MaceKind.values()) {
                                boolean made = Maces.made(ctx.getSource().getServer(), kind);
                                ctx.getSource().sendSuccess(() -> Component.empty().append(stack(ctx, kind).getHoverName()).append(": ")
                                        .append(Component.translatable(made ? "message.wintersmp.mace_status_made" : "message.wintersmp.mace_status_not")), false);
                            }
                            return 1;
                        }))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> schedule(String name, EventKind kind) {
        return Commands.literal(name).then(Commands.argument("hours", DoubleArgumentType.doubleArg(0, 24 * 60)).executes(ctx -> {
            CommandSourceStack source = ctx.getSource();
            long at = System.currentTimeMillis() + Math.round(DoubleArgumentType.getDouble(ctx, "hours") * 3_600_000);
            return report(source, BigEvents.schedule(source.getServer(), kind, at, source.getLevel().dimension(), BlockPos.containing(source.getPosition())));
        }));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> kindArg() {
        return Commands.argument("kind", StringArgumentType.word())
                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(EventKind.values()).map(k -> k.id), b));
    }

    private static EventKind kind(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        EventKind kind = EventKind.byId(StringArgumentType.getString(ctx, "kind"));
        if (kind == null) throw new SimpleCommandExceptionType(Component.translatable("message.wintersmp.no_such_event")).create();
        return kind;
    }

    private static ArgumentBuilder<CommandSourceStack, ?> maceArg() {
        return Commands.argument("mace", StringArgumentType.word())
                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(MaceKind.values()).map(k -> k.id), b));
    }

    private static MaceKind mace(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        MaceKind kind = MaceKind.byId(StringArgumentType.getString(ctx, "mace"));
        if (kind == null) throw new SimpleCommandExceptionType(Component.translatable("message.wintersmp.no_such_mace")).create();
        return kind;
    }

    private static ItemStack stack(CommandContext<CommandSourceStack> ctx, MaceKind kind) {
        return Maces.stack(kind, ctx.getSource().getServer().registryAccess());
    }

    private static GameProfile one(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return GameProfileArgument.getGameProfiles(ctx, "player").iterator().next();
    }

    private static int report(CommandSourceStack source, Component why) {
        if (why == null) return 1;
        source.sendFailure(why);
        return 0;
    }

    private static int fail(CommandSourceStack source, String key, Object... args) {
        source.sendFailure(Component.translatable(key, args));
        return 0;
    }

    private static int say(CommandSourceStack source, String key, Object... args) {
        source.sendSuccess(() -> Component.translatable(key, args), true);
        return 1;
    }

    private static int openWindow(CommandSourceStack source, int minutes) {
        if (Betrayal.open(source.getServer())) return fail(source, "message.wintersmp.window_already");
        Betrayal.openNow(source.getServer(), System.currentTimeMillis(), minutes);
        return 1;
    }

    private static int windowStatus(CommandSourceStack source) {
        EventData data = EventData.get(source.getServer());
        long now = System.currentTimeMillis();
        Component line = data.windowOpen ? Component.translatable("message.wintersmp.window_status_open", Season.left(data.windowEnd - now))
                : data.windowStart > 0 ? Component.translatable("message.wintersmp.window_status_next", Season.left(data.windowStart - now))
                : Component.translatable("message.wintersmp.window_status_none");
        source.sendSuccess(() -> line, false);
        return 1;
    }

    private static int eventStatus(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        EventData data = EventData.get(server);
        EventData.Event e = data.event;
        long now = System.currentTimeMillis();
        if (e == null) source.sendSuccess(() -> Component.translatable("message.wintersmp.event_status_none"), false);
        else source.sendSuccess(() -> Component.translatable("message.wintersmp.event_status_" + e.state.name().toLowerCase(),
                Component.translatable(e.kind.key()), Season.left(Math.abs(e.startsAt - now)), e.x + ", " + e.z), false);
        List<String> held = new ArrayList<>();
        for (EventKind kind : data.done) held.add(Component.translatable(kind.key()).getString());
        source.sendSuccess(() -> Component.translatable("message.wintersmp.event_status_done", held.isEmpty() ? "-" : String.join(", ", held))
                .withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int prizeAdd(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) return fail(ctx.getSource(), "message.wintersmp.prize_hold");
        EventData data = EventData.get(ctx.getSource().getServer());
        EventKind kind = kind(ctx);
        data.prizes.computeIfAbsent(kind, k -> new ArrayList<>()).add(held.copy());
        data.setDirty();
        return prizeList(ctx);
    }

    private static int prizeList(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        EventKind kind = kind(ctx);
        List<ItemStack> prizes = BigEvents.prizes(ctx.getSource().getServer(), kind);
        var text = Component.translatable("message.wintersmp.prize_list", Component.translatable(kind.key()));
        if (prizes.isEmpty()) text.append(Component.translatable("message.wintersmp.prize_none"));
        for (int i = 0; i < prizes.size(); i++) text.append(i == 0 ? Component.literal(" ") : Component.literal(", ")).append(prizes.get(i).getDisplayName());
        ctx.getSource().sendSuccess(() -> text, false);
        return 1;
    }
}
