package com.hooman.hypercrown.dev;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.network.ModNetwork;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Collection;
import java.util.List;

/**
 * For testing the moves (operators only): {@code /hypercrown cooldowns clear [players]} ends every cooldown a player
 * has running (crown moves, gems, and the items they carry, forged weapons included); {@code off} turns cooldowns off
 * for them altogether, and the escape lock with them, until {@code on} turns them back on (kept through relogs);
 * {@code /hypercrown cooldowns} alone says which it is.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class CooldownCommands {
    private CooldownCommands() {}

    private interface Action {
        void apply(ServerPlayer player, CrownPlayerData data);
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hypercrown").requires(source -> source.hasPermission(2))
                .then(Commands.literal("cooldowns")
                        .executes(ctx -> status(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException())))
                        .then(action("clear", "cleared", (player, data) -> clear(player, data)))
                        .then(action("off", "off", (player, data) -> {
                            data.noCooldowns = true;
                            clear(player, data);
                        }))
                        .then(action("on", "on", (player, data) -> data.noCooldowns = false))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> action(String name, String message, Action action) {
        return Commands.literal(name)
                .executes(ctx -> run(ctx, List.of(ctx.getSource().getPlayerOrException()), message, action))
                .then(Commands.argument("players", EntityArgument.players())
                        .executes(ctx -> run(ctx, EntityArgument.getPlayers(ctx, "players"), message, action)));
    }

    private static int run(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players, String message, Action action) {
        for (ServerPlayer player : players) {
            action.apply(player, CrownHelper.data(player));
            ModNetwork.syncTo(player);
            ctx.getSource().sendSuccess(() -> Component.translatable("command.hypercrown.cooldowns." + message, player.getDisplayName()), true);
        }
        return players.size();
    }

    private static int status(CommandSourceStack source, Collection<ServerPlayer> players) throws CommandSyntaxException {
        for (ServerPlayer player : players)
            source.sendSuccess(() -> Component.translatable(CrownHelper.data(player).noCooldowns
                    ? "command.hypercrown.cooldowns.status_off" : "command.hypercrown.cooldowns.status_on", player.getDisplayName()), false);
        return players.size();
    }

    /** Ends every cooldown a player has running: crown moves, gems, and the items they carry (and every one of the mod's). */
    public static void clear(ServerPlayer player, CrownPlayerData data) {
        data.clearCooldowns();
        ItemCooldowns cooldowns = player.getCooldowns();
        for (ItemStack stack : player.getInventory().items) if (!stack.isEmpty()) cooldowns.removeCooldown(stack.getItem());
        for (ItemStack stack : player.getInventory().offhand) if (!stack.isEmpty()) cooldowns.removeCooldown(stack.getItem());
        ModRegistries.ITEMS.getEntries().forEach(item -> cooldowns.removeCooldown(item.get()));
    }

    /** With cooldowns off, nothing held stays on cooldown (forged weapons included). */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !CrownHelper.data(player).noCooldowns) return;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = player.getItemInHand(hand);
            if (!held.isEmpty() && player.getCooldowns().isOnCooldown(held.getItem())) player.getCooldowns().removeCooldown(held.getItem());
        }
    }
}
