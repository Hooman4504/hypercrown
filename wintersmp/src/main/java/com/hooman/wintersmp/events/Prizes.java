package com.hooman.wintersmp.events;

import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.mace.Maces;
import com.hooman.wintersmp.mace.NamedMaceItem;
import com.hooman.wintersmp.team.Team;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * What the big events share: whether enough of each team is online to start one, telling everyone, and handing prizes
 * to whoever took part on the winning team (the one who did most first; a named mace only if the world hasn't had it).
 * Someone offline gets theirs on their next join.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class Prizes {
    private Prizes() {}

    /** Whether at least half of each team with members is online. */
    public static boolean halfOnline(MinecraftServer server) {
        for (Team team : WinterData.get(server).teams.values()) {
            if (team.members.isEmpty()) continue;
            int online = 0;
            for (UUID id : team.members.keySet()) if (server.getPlayerList().getPlayer(id) != null) online++;
            if (online * 2 < team.members.size()) return false;
        }
        return true;
    }

    public static void announce(MinecraftServer server, Component message) {
        server.getPlayerList().broadcastSystemMessage(message, false);
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            player.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.MASTER, 0.8f, 1.2f);
    }

    /**
     * Hands out the prizes, one at a time round the winners (in order of what they did), and says who got what. A named
     * mace the world already has is left out. Returns what was handed out.
     */
    public static List<ItemStack> handOut(MinecraftServer server, List<UUID> winners, java.util.Map<UUID, String> names, List<ItemStack> prizes) {
        List<ItemStack> given = new ArrayList<>();
        if (winners.isEmpty()) return given;
        EventData data = EventData.get(server);
        int i = 0;
        for (ItemStack prize : prizes) {
            ItemStack stack = prize.copy();
            if (stack.getItem() instanceof NamedMaceItem mace) {
                stack = Maces.make(server, mace.kind());
                if (stack.isEmpty()) continue;
            }
            UUID to = winners.get(i++ % winners.size());
            given.add(stack.copy());
            server.getPlayerList().broadcastSystemMessage(Component.translatable("message.wintersmp.prize_to",
                    names.getOrDefault(to, "?"), stack.getDisplayName()).withStyle(ChatFormatting.GOLD), false);
            ServerPlayer player = server.getPlayerList().getPlayer(to);
            if (player != null) give(player, stack);
            else {
                data.owed.computeIfAbsent(to, k -> new ArrayList<>()).add(stack);
                data.setDirty();
            }
        }
        return given;
    }

    public static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack) && !stack.isEmpty()) player.drop(stack, false);
        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 1f);
    }

    /** "Red", or "no team". */
    public static MutableComponent teamName(Team team) {
        return team == null ? Component.translatable("message.wintersmp.teamless") : team.label();
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        EventData data = EventData.get(player.server);
        List<ItemStack> owed = data.owed.remove(player.getUUID());
        if (owed == null) return;
        data.setDirty();
        player.sendSystemMessage(Component.translatable("message.wintersmp.prize_owed").withStyle(ChatFormatting.GOLD),true);
        for (ItemStack stack : owed) give(player, stack);
    }
}
