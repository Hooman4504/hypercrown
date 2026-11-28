package com.hooman.hypercrown.dev;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.network.ModNetwork;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * For operators: {@code /hypercrown moves unlock|lock [players] [gem]} unlocks every move of the gems in a player's worn
 * Hypercrown (or of one gem), or locks them again (back to each gem's first move), without Crown Upgraders.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class CrownMoveCommands {
    private CrownMoveCommands() {}

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hypercrown").requires(source -> source.hasPermission(2))
                .then(Commands.literal("moves")
                        .then(action("unlock", true))
                        .then(action("lock", false))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> action(String name, boolean unlock) {
        return Commands.literal(name)
                .executes(ctx -> run(ctx, List.of(ctx.getSource().getPlayerOrException()), null, unlock))
                .then(Commands.argument("players", EntityArgument.players())
                        .executes(ctx -> run(ctx, EntityArgument.getPlayers(ctx, "players"), null, unlock))
                        .then(Commands.argument("gem", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(Arrays.stream(CatastropheGem.values()).map(CatastropheGem::id), builder))
                                .executes(ctx -> run(ctx, EntityArgument.getPlayers(ctx, "players"), StringArgumentType.getString(ctx, "gem"), unlock))));
    }

    private static int run(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players, String gemId, boolean unlock) throws CommandSyntaxException {
        CatastropheGem only = gemId == null ? null : CatastropheGem.byId(gemId);
        if (gemId != null && only == null) {
            ctx.getSource().sendFailure(Component.translatable("command.hypercrown.moves.no_such_gem", gemId));
            return 0;
        }
        int done = 0;
        for (ServerPlayer player : players) {
            if (!CrownHelper.isHypercrown(player)) {
                ctx.getSource().sendFailure(Component.translatable("command.hypercrown.moves.no_crown", player.getDisplayName()));
                continue;
            }
            ItemStack crown = CrownHelper.wornCrown(player);
            for (CatastropheGem gem : CatastropheGem.values())
                if (only == null || gem == only) CrownMoves.setUnlocked(crown, gem, unlock ? CrownMoves.COUNT - 1 : 0);
            com.hooman.hypercrown.crown.CrownPowers.syncCrown(player);
            ModNetwork.syncTo(player);
            Component what = only == null ? Component.translatable("command.hypercrown.moves.every_gem") : Component.translatable("item.hypercrown." + only.id());
            ctx.getSource().sendSuccess(() -> Component.translatable(unlock ? "command.hypercrown.moves.unlocked" : "command.hypercrown.moves.locked",
                    what, player.getDisplayName()), true);
            done++;
        }
        return done;
    }
}
