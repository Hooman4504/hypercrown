package com.hooman.wintersmp.combat;

import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterSmp;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * What happened when a player in combat left. No one is punished: moderators read it with {@code /combatlog}. How they
 * left is told apart by what the server sees: the client says so when its player leaves on purpose (the Disconnect
 * button, or closing the game; {@code mixin/client/MinecraftMixin}); a crash leaves a crash report the client mentions on
 * its next join; a cut connection only times out.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class CombatLog {
    private CombatLog() {}

    public enum How {
        ANNOUNCED, CRASHED, TIMED_OUT, CLOSED, KICKED;

        public String key() {
            return "combatlog.wintersmp." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** One leave: when (epoch ms), who (as they were named), how, from whom, with how long the fight had left, and the server's reason. */
    public record Entry(long at, String name, How how, String opponent, int secondsLeft, String reason) {
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("at", at);
            tag.putString("name", name);
            tag.putString("how", how.name());
            tag.putString("opponent", opponent);
            tag.putInt("secondsLeft", secondsLeft);
            tag.putString("reason", reason);
            return tag;
        }

        public static Entry load(CompoundTag tag) {
            How how;
            try { how = How.valueOf(tag.getString("how")); } catch (IllegalArgumentException e) { how = How.CLOSED; }
            return new Entry(tag.getLong("at"), tag.getString("name"), how, tag.getString("opponent"), tag.getInt("secondsLeft"), tag.getString("reason"));
        }

        public Entry as(How changed) {
            return new Entry(at, name, changed, opponent, secondsLeft, reason);
        }
    }

    public static final int KEPT = 20;
    /** How close a crash report must be to a leave to excuse it. */
    public static final long CRASH_WINDOW_MS = 120_000;
    private static final Map<UUID, Long> ANNOUNCED = new HashMap<>();
    private static final Map<UUID, String> REASONS = new HashMap<>();

    /** The client said its player is leaving. */
    public static void announced(ServerPlayer player) {
        ANNOUNCED.put(player.getUUID(), System.currentTimeMillis());
    }

    /** The connection's reason for closing, from {@code ServerGamePacketListenerImpl.onDisconnect}, just before logout. */
    public static void reason(ServerPlayer player, Component reason) {
        String key = reason.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.getKey() : reason.getString();
        REASONS.put(player.getUUID(), key);
    }

    /** How a leave reads, from whether the client announced it and the connection's reason. */
    public static How classify(boolean announced, @Nullable String reason) {
        if (announced) return How.ANNOUNCED;
        if (reason == null) return How.CLOSED;
        if (reason.equals("disconnect.timeout")) return How.TIMED_OUT;
        if (reason.startsWith("multiplayer.disconnect.kicked") || reason.equals("multiplayer.disconnect.server_shutdown")) return How.KICKED;
        return How.CLOSED;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Long at = ANNOUNCED.remove(player.getUUID());
        String reason = REASONS.remove(player.getUUID());
        Combat.Fight fight = Combat.fight(player);
        Lunge.reset(player);
        if (fight == null) return;
        long now = System.currentTimeMillis();
        record(player.getServer(), player.getUUID(), new Entry(now, player.getGameProfile().getName(), classify(at != null && now - at < 10_000, reason), fight.opponent(),
                (Combat.ticksLeft(player) + 19) / 20, reason == null ? "" : reason));
        Combat.forget(player.getUUID());
    }

    public static void record(MinecraftServer server, UUID player, Entry entry) {
        WinterData data = WinterData.get(server);
        List<Entry> entries = data.combatLog.computeIfAbsent(player, k -> new ArrayList<>());
        entries.add(entry);
        while (entries.size() > KEPT) entries.remove(0);
        data.setDirty();
        WinterSmp.LOGGER.info("Combat log: {} left in combat ({}, fighting {}, {} s left)", player, entry.how(), entry.opponent(), entry.secondsLeft());
    }

    /** The client mentions its newest crash report: a leave in combat close to it was a crash. */
    public static void crashed(ServerPlayer player, long crashAt) {
        WinterData data = WinterData.get(player.getServer());
        List<Entry> entries = data.combatLog.get(player.getUUID());
        if (entries == null || entries.isEmpty()) return;
        Entry last = entries.get(entries.size() - 1);
        if (last.how() != How.CRASHED && Math.abs(last.at() - crashAt) <= CRASH_WINDOW_MS) {
            entries.set(entries.size() - 1, last.as(How.CRASHED));
            data.setDirty();
        }
    }

    /** One line of {@code /combatlog}. */
    public static MutableComponent line(Entry entry, long now) {
        return Component.translatable("combatlog.wintersmp.line",
                com.hooman.hypercrown.event.Trackables.ago(now - entry.at()),
                Component.literal(entry.name()).withStyle(ChatFormatting.WHITE),
                Component.translatable(entry.how().key()).withStyle(color(entry.how())),
                entry.opponent(), Combat.clock(entry.secondsLeft() * 20)).withStyle(ChatFormatting.GRAY);
    }

    private static ChatFormatting color(How how) {
        return switch (how) {
            case ANNOUNCED -> ChatFormatting.GOLD;
            case CRASHED -> ChatFormatting.GREEN;
            case TIMED_OUT -> ChatFormatting.YELLOW;
            case CLOSED -> ChatFormatting.RED;
            case KICKED -> ChatFormatting.AQUA;
        };
    }
}
