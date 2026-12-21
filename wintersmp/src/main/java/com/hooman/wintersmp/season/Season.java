package com.hooman.wintersmp.season;

import com.hooman.wintersmp.WinterConfig;
import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterSmp;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The season's schedule. Once a season is started ({@code /winter season start}), the Nether opens on day 4 and the End
 * on day 8, in real days counted from the start (day 1 is the first). Until then portals still light, but nobody and
 * nothing passes through. Before a season is started nothing is held back.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class Season {
    private Season() {}

    public static final long DAY_MS = 24L * 60 * 60 * 1000;

    public static void start(MinecraftServer server, long at) {
        WinterData data = WinterData.get(server);
        data.seasonStart = at;
        data.netherDay = WinterConfig.NETHER_DAY.get();
        data.endDay = WinterConfig.END_DAY.get();
        data.setDirty();
        announced = 0;
    }

    public static void stop(MinecraftServer server) {
        WinterData data = WinterData.get(server);
        data.seasonStart = 0;
        data.setDirty();
    }

    public static boolean running(MinecraftServer server) {
        return WinterData.get(server).seasonStart > 0;
    }

    /** The day of the season (1 on the day it starts), or 0 if none is running. */
    public static int day(MinecraftServer server, long now) {
        long start = WinterData.get(server).seasonStart;
        return start <= 0 ? 0 : (int) ((now - start) / DAY_MS) + 1;
    }

    /** When a dimension opens (epoch ms): 0 if it is open (no season, or not one the schedule holds). */
    public static long opensAt(MinecraftServer server, ResourceKey<Level> dim) {
        WinterData data = WinterData.get(server);
        if (data.seasonStart <= 0) return 0;
        if (dim == Level.NETHER) return data.seasonStart + (data.netherDay - 1) * DAY_MS;
        if (dim == Level.END) return data.seasonStart + (data.endDay - 1) * DAY_MS;
        return 0;
    }

    public static boolean closed(MinecraftServer server, ResourceKey<Level> dim, long now) {
        return now < opensAt(server, dim) || dim == Level.END && com.hooman.wintersmp.events.Dragon.waiting(server, now);
    }

    @SubscribeEvent
    public static void onTravel(EntityTravelToDimensionEvent event) {
        Entity entity = event.getEntity();
        MinecraftServer server = entity.getServer();
        if (server == null) return;
        long now = System.currentTimeMillis();
        if (!closed(server, event.getDimension(), now)) return;
        event.setCanceled(true);
        if (entity instanceof ServerPlayer player && warned(player)) {
            if (event.getDimension() == Level.END && now >= opensAt(server, Level.END)) {
                player.displayClientMessage(Component.translatable("message.wintersmp.end_waits").withStyle(ChatFormatting.LIGHT_PURPLE), true);
                return;
            }
            player.displayClientMessage(Component.translatable(
                    event.getDimension() == Level.NETHER ? "message.wintersmp.nether_closed" : "message.wintersmp.end_closed",
                    left(opensAt(server, event.getDimension()) - now)).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
    }

    private static final java.util.Map<java.util.UUID, Long> WARNED = new java.util.HashMap<>();

    /** At most one message a second while someone stands in a portal. */
    private static boolean warned(Entity entity) {
        long now = System.currentTimeMillis();
        Long last = WARNED.get(entity.getUUID());
        if (last != null && now - last < 1000) return false;
        WARNED.put(entity.getUUID(), now);
        return true;
    }

    /** "2 d 4 h", "5 h 12 min", "8 min". */
    public static MutableComponent left(long millis) {
        long minutes = Math.max(1, (millis + 59_999) / 60_000);
        if (minutes >= 60 * 24) return Component.translatable("time.wintersmp.days_hours", minutes / 1440, (minutes % 1440) / 60);
        if (minutes >= 60) return Component.translatable("time.wintersmp.hours_minutes", minutes / 60, minutes % 60);
        return Component.translatable("time.wintersmp.minutes", minutes);
    }

    private static int announced;

    /** Tells everyone when the Nether or the End opens. */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 100 != 0 || !running(server)) return;
        long now = System.currentTimeMillis();
        int opened = (closed(server, Level.NETHER, now) ? 0 : 1) | (closed(server, Level.END, now) ? 0 : 2);
        if (announced == 0) announced = opened | 4; // what was already open when the server came up isn't news
        int fresh = opened & ~announced;
        if ((fresh & 1) != 0) broadcast(server, "message.wintersmp.nether_open");
        if ((fresh & 2) != 0) broadcast(server, "message.wintersmp.end_open");
        announced |= opened;
    }

    private static void broadcast(MinecraftServer server, String key) {
        server.getPlayerList().broadcastSystemMessage(Component.translatable(key).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), false);
    }

    /** For the tablet: the day, and what is still to open. */
    public static @Nullable java.util.List<Component> lines(MinecraftServer server, long now) {
        if (!running(server)) return null;
        java.util.List<Component> lines = new java.util.ArrayList<>();
        lines.add(Component.translatable("tracker.wintersmp.day", day(server, now)));
        for (ResourceKey<Level> dim : java.util.List.of(Level.NETHER, Level.END)) {
            String name = dim == Level.NETHER ? "tracker.wintersmp.nether" : "tracker.wintersmp.end";
            lines.add(dim == Level.END && now >= opensAt(server, dim) && closed(server, dim, now)
                    ? Component.translatable("tracker.wintersmp.end_waits")
                    : closed(server, dim, now)
                    ? Component.translatable(name + "_in", left(opensAt(server, dim) - now))
                    : Component.translatable(name + "_open"));
        }
        return lines;
    }
}
