package com.hooman.wintersmp.team;

import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterSmp;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Team chat: {@code /tc <message>} sends one message to your team; {@code /tc} alone switches your chat to your team
 * until you use it again (or rejoin).
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class TeamChat {
    private TeamChat() {}

    private static final Set<UUID> TEAM_MODE = new HashSet<>();

    public static boolean inTeamMode(ServerPlayer player) {
        return TEAM_MODE.contains(player.getUUID());
    }

    /** Who hears a team message from this player: their team's members who are online. */
    public static List<ServerPlayer> recipients(ServerPlayer from) {
        List<ServerPlayer> out = new ArrayList<>();
        Team team = Teams.of(from);
        if (team == null) return out;
        MinecraftServer server = from.getServer();
        for (UUID member : team.members.keySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(member);
            if (player != null) out.add(player);
        }
        return out;
    }

    /** Sends a message to the sender's team. False if they have no team. */
    public static boolean send(ServerPlayer from, String text) {
        Team team = Teams.of(from);
        if (team == null) return false;
        Component line = Component.empty()
                .append(Component.literal("[" + team.name + " team] ").withStyle(team.color))
                .append(Component.literal(from.getGameProfile().getName()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(": " + text).withStyle(ChatFormatting.GRAY));
        for (ServerPlayer player : recipients(from)) player.sendSystemMessage(line);
        WinterSmp.LOGGER.info("[team chat, {}] {}: {}", team.name, from.getGameProfile().getName(), text);
        return true;
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("tc")
                .executes(ctx -> toggle(ctx.getSource()))
                .then(Commands.argument("message", StringArgumentType.greedyString())
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            if (!send(player, StringArgumentType.getString(ctx, "message"))) {
                                ctx.getSource().sendFailure(Component.translatable("message.wintersmp.no_team"));
                                return 0;
                            }
                            return 1;
                        })));
    }

    private static int toggle(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (Teams.of(player) == null) {
            source.sendFailure(Component.translatable("message.wintersmp.no_team"));
            return 0;
        }
        boolean on = TEAM_MODE.add(player.getUUID());
        if (!on) TEAM_MODE.remove(player.getUUID());
        source.sendSuccess(() -> Component.translatable(on ? "message.wintersmp.team_chat_on" : "message.wintersmp.team_chat_off")
                .withStyle(ChatFormatting.YELLOW), false);
        return 1;
    }

    /** In team mode, what you type in chat goes to your team instead of everyone. */
    @SubscribeEvent
    public static void onChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (!inTeamMode(player)) return;
        // Never fall back to public chat for a message typed in team mode.
        event.setCanceled(true);
        if (!send(player, event.getRawText())) {
            TEAM_MODE.remove(player.getUUID());
            player.sendSystemMessage(Component.translatable("message.wintersmp.no_team"));
            player.sendSystemMessage(Component.translatable("message.wintersmp.team_chat_off"));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        TEAM_MODE.remove(event.getEntity().getUUID());
    }

    /** For tests. */
    public static void setTeamMode(ServerPlayer player, boolean on) {
        if (on) TEAM_MODE.add(player.getUUID()); else TEAM_MODE.remove(player.getUUID());
    }

    static WinterData data(ServerPlayer player) {
        return WinterData.get(player.getServer());
    }
}
