package com.hooman.wintersmp.fairplay;

import com.hooman.wintersmp.WinterConfig;
import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.network.ModListPayload;
import com.hooman.wintersmp.network.ModListRequestPayload;
import com.mojang.authlib.GameProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Against client-side cheats that show what a player shouldn't see. Before joining, each game sends its list of mods,
 * and one with a blocked mod is refused, told which to remove. While playing, each game checks its own camera
 * ({@code client/CameraLock}) and says so when it has left the player. Both are recorded for operators
 * ({@code /cheatlog}); nobody is punished. All of it is the client's word, so an edited client can lie: this stops the
 * mods people install, not someone who writes their own.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class FairPlay {
    private FairPlay() {}

    public enum Kind {
        CAMERA, MODS;

        public String key() {
            return "cheatlog.wintersmp." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** One line of the record: when (epoch ms), who, what, and how far off the camera was or which mods, and what the camera was. */
    public record Entry(long at, String name, Kind kind, String detail, String with) {
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("at", at);
            tag.putString("name", name);
            tag.putString("kind", kind.name());
            tag.putString("detail", detail);
            tag.putString("with", with);
            return tag;
        }

        public static Entry load(CompoundTag tag) {
            return new Entry(tag.getLong("at"), tag.getString("name"), tag.getString("kind").equals("MODS") ? Kind.MODS : Kind.CAMERA, tag.getString("detail"), tag.getString("with"));
        }
    }

    public static final int KEPT = 20;
    /** The same thing from the same player within this long is one entry. */
    public static final long AGAIN_MS = 60_000;
    private static final String TOLD = "wintersmpToldOfChecks";

    // ------------------------------------------------------------------ the mod check, before joining

    public record AskMods() implements ICustomConfigurationTask {
        public static final ConfigurationTask.Type TYPE = new ConfigurationTask.Type(WinterSmp.id("mods"));

        @Override
        public void run(Consumer<CustomPacketPayload> sender) {
            sender.accept(new ModListRequestPayload());
        }

        @Override
        public Type type() {
            return TYPE;
        }
    }

    /** On the mod bus. */
    public static void onConfigurationTasks(RegisterConfigurationTasksEvent event) {
        event.register(new AskMods());
    }

    /** The answer: on to the game, or refused. */
    public static void received(ModListPayload payload, IPayloadContext ctx) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !(ctx.listener() instanceof ServerConfigurationPacketListenerImpl listener)) return;
        GameProfile who = listener.getOwner();
        List<String> found = blocked(payload.mods(), WinterConfig.BLOCKED_MODS.get());
        if (!found.isEmpty() && !server.getPlayerList().isOp(who) && !server.isSingleplayerOwner(who)) {
            String names = String.join(", ", found);
            record(server, who.getId(), new Entry(System.currentTimeMillis(), who.getName(), Kind.MODS, names, ""));
            ctx.disconnect(Component.translatable("message.wintersmp.blocked_mods", names));
            return;
        }
        ctx.finishCurrentTask(AskMods.TYPE);
    }

    /** The names of the mods whose id is on the list. In the list * stands for anything; case and - or _ don't matter. */
    public static List<String> blocked(List<ModListPayload.Entry> mods, List<? extends String> list) {
        List<Pattern> patterns = new ArrayList<>();
        for (String each : list) {
            if (!each.isBlank()) patterns.add(Pattern.compile(("\\Q" + plain(each) + "\\E").replace("*", "\\E.*\\Q")));
        }
        List<String> out = new ArrayList<>();
        for (ModListPayload.Entry mod : mods) {
            String id = plain(mod.id());
            if (patterns.stream().anyMatch(p -> p.matcher(id).matches())) out.add(mod.name());
        }
        return out;
    }

    private static String plain(String id) {
        return id.trim().toLowerCase(Locale.ROOT).replace('-', '_');
    }

    // ------------------------------------------------------------------ the camera

    /** Who may look from elsewhere: operators, and those who can fly anywhere anyway. */
    public static boolean mayRoam(Player player) {
        return player.hasPermissions(2) || player.isCreative() || player.isSpectator();
    }

    /** Whether this player's camera is held to them, on either side. Alone in their own world, only to try it out. */
    public static boolean locked(Player player, boolean singleplayer) {
        if (!WinterConfig.CAMERA_LOCK.get()) return false;
        return singleplayer ? WinterConfig.CAMERA_LOCK_SINGLEPLAYER.get() && !player.isSpectator() : !mayRoam(player);
    }

    /** This player's game says its camera left them, by this many blocks, and what it looks from if not from them. */
    public static void cameraLeft(ServerPlayer player, float blocks, String with) {
        if (!locked(player, player.getServer().isSingleplayerOwner(player.getGameProfile())) || !Float.isFinite(blocks)) return;
        record(player.getServer(), player.getUUID(), new Entry(System.currentTimeMillis(), player.getGameProfile().getName(),
                Kind.CAMERA, Integer.toString(Math.round(Math.clamp(blocks, 0, 100_000))), with.replaceAll("[^\\w.$: -]", "")));
    }

    // ------------------------------------------------------------------ the record

    public static void record(MinecraftServer server, UUID player, Entry entry) {
        WinterData data = WinterData.get(server);
        List<Entry> entries = data.cheatLog.computeIfAbsent(player, k -> new ArrayList<>());
        for (Entry before : entries) {
            if (before.kind() == entry.kind() && entry.at() - before.at() < AGAIN_MS) return;
        }
        entries.add(entry);
        while (entries.size() > KEPT) entries.remove(0);
        data.setDirty();
        WinterSmp.LOGGER.info("Cheat log: {} ({}): {} {}", entry.name(), player, entry.kind(), entry.detail() + (entry.with().isEmpty() ? "" : " (" + entry.with() + ")"));
        for (ServerPlayer op : server.getPlayerList().getPlayers()) {
            if (op.hasPermissions(2)) op.sendSystemMessage(line(entry, entry.at()));
        }
    }

    /** One line of {@code /cheatlog}. */
    public static MutableComponent line(Entry entry, long now) {
        MutableComponent line = Component.translatable("cheatlog.wintersmp.line", com.hooman.hypercrown.event.Trackables.ago(now - entry.at()),
                Component.literal(entry.name()).withStyle(ChatFormatting.WHITE),
                Component.translatable(entry.kind().key(), entry.detail()).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.GRAY);
        return entry.with().isEmpty() ? line : line.append(" (" + entry.with() + ")");
    }

    /** The newest first, of one player or everyone. */
    public static List<Entry> entries(MinecraftServer server, @org.jetbrains.annotations.Nullable UUID who) {
        List<Entry> rows = new ArrayList<>();
        for (Map.Entry<UUID, List<Entry>> e : WinterData.get(server).cheatLog.entrySet()) {
            if (who == null || e.getKey().equals(who)) rows.addAll(e.getValue());
        }
        rows.sort((a, b) -> Long.compare(b.at(), a.at()));
        return rows.subList(0, Math.min(rows.size(), who == null ? 10 : KEPT));
    }

    /** Everyone is told once, the first time they join, that their mods and camera are checked. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.getServer().isSingleplayer()) return;
        CompoundTag data = player.getPersistentData();
        CompoundTag kept = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (kept.getBoolean(TOLD)) return;
        kept.putBoolean(TOLD, true);
        data.put(Player.PERSISTED_NBT_TAG, kept);
        player.sendSystemMessage(Component.translatable("message.wintersmp.checks").withStyle(ChatFormatting.GRAY));
    }
}
