package com.hooman.wintersmp.events;

import com.hooman.wintersmp.WinterConfig;
import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.combat.Combat;
import com.hooman.wintersmp.season.Season;
import com.hooman.wintersmp.team.Team;
import com.hooman.wintersmp.team.TeamId;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The opening of the End. On the End's day it opens only once half of each team is online (with
 * {@code endWaitsForTeams}), so both can go for the dragon. Until the first dragon dies, the damage players deal it is
 * counted by team; when its egg is set on the exit portal, the team that dealt more claims it: the egg goes to that
 * team's player who dealt the most and is online. With no team ahead (or nobody to take it), it stays on the portal.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class Dragon {
    private Dragon() {}

    /** Whether the End is held for the teams: its day has come, but not half of each team. */
    public static boolean waiting(MinecraftServer server, long now) {
        return WinterConfig.END_WAITS_FOR_TEAMS.get() && Season.running(server) && !EventData.get(server).endReady
                && now >= Season.opensAt(server, Level.END);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 200 != 100) return;
        long now = System.currentTimeMillis();
        if (waiting(server, now) && Prizes.halfOnline(server)) open(server);
    }

    public static void open(MinecraftServer server) {
        EventData data = EventData.get(server);
        data.endReady = true;
        data.setDirty();
        Prizes.announce(server, Component.translatable("message.wintersmp.end_event").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof EnderDragon dragon) || !(dragon.level() instanceof ServerLevel level) || level.dimension() != Level.END) return;
        ServerPlayer player = Combat.attacker(event.getSource());
        if (player == null || player.isCreative()) return;
        hit(level.getServer(), player.getUUID(), player.getGameProfile().getName(), event.getNewDamage());
    }

    /** A player dealt the first dragon damage. */
    public static void hit(MinecraftServer server, UUID player, String name, float damage) {
        EventData data = EventData.get(server);
        if (data.dragonDone || damage <= 0) return;
        data.dragonByPlayer.merge(player, damage, Float::sum);
        data.dragonNames.put(player, name);
        Team team = WinterData.get(server).teamOf(player);
        if (team != null) data.dragonDamage.merge(team.id, damage, Float::sum);
        data.setDirty();
    }

    /** The team that dealt the dragon more damage, or null if none is ahead. */
    public static @Nullable TeamId ahead(EventData data) {
        TeamId best = null;
        float top = 0;
        boolean tie = false;
        for (TeamId id : TeamId.values()) {
            float d = data.dragonDamage.getOrDefault(id, 0f);
            if (d > top) { top = d; best = id; tie = false; }
            else if (d == top && d > 0) tie = true;
        }
        return tie ? null : best;
    }

    /** Each team's share of the damage, as "Red 62% · Blue 38%". */
    public static Component shares(MinecraftServer server) {
        EventData data = EventData.get(server);
        float total = 0;
        for (float d : data.dragonDamage.values()) total += d;
        var text = Component.empty();
        boolean first = true;
        for (TeamId id : TeamId.values()) {
            Team team = WinterData.get(server).team(id);
            if (!first) text.append(Component.literal(" · ").withStyle(ChatFormatting.GRAY));
            first = false;
            int pct = total <= 0 ? 0 : Math.round(100 * data.dragonDamage.getOrDefault(id, 0f) / total);
            text.append(team.label()).append(" " + pct + "%");
        }
        return text;
    }

    /** The first dragon's egg was set on the exit portal: the team ahead claims it. */
    public static void eggPlaced(ServerLevel level, BlockPos pos) {
        eggPlaced(level, pos, id -> level.getServer().getPlayerList().getPlayer(id));
    }

    /** The same, with who is online looked up by {@code online}. */
    public static void eggPlaced(ServerLevel level, BlockPos pos, java.util.function.Function<UUID, ServerPlayer> online) {
        MinecraftServer server = level.getServer();
        EventData data = EventData.get(server);
        if (data.dragonDone) return;
        data.dragonDone = true;
        data.setDirty();
        TeamId winner = ahead(data);
        if (winner == null) {
            Prizes.announce(server, Component.translatable("message.wintersmp.egg_unclaimed").withStyle(ChatFormatting.LIGHT_PURPLE));
            return;
        }
        Team team = WinterData.get(server).team(winner);
        List<UUID> order = new ArrayList<>(team.members.keySet());
        order.sort((a, b) -> Float.compare(data.dragonByPlayer.getOrDefault(b, 0f), data.dragonByPlayer.getOrDefault(a, 0f)));
        ServerPlayer taker = null;
        for (UUID id : order) if ((taker = online.apply(id)) != null) break;
        Component shares = shares(server);
        if (taker == null || !level.getBlockState(pos).is(Blocks.DRAGON_EGG)) {
            Prizes.announce(server, Component.translatable("message.wintersmp.egg_claimed_left", team.label(), shares).withStyle(ChatFormatting.LIGHT_PURPLE));
            return;
        }
        level.removeBlock(pos, false);
        Prizes.give(taker, new ItemStack(Items.DRAGON_EGG));
        Prizes.announce(server, Component.translatable("message.wintersmp.egg_claimed", team.label(), shares, taker.getDisplayName())
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
    }
}
