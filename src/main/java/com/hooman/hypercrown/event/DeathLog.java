package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Where you died: each player's last {@link #KEPT} deaths (place, dimension, what killed them, when), kept with the
 * world. {@code /deaths} lists your own, newest first, each place clickable to copy; operators can look up anyone's with
 * {@code /deaths <player>}. On respawn, a line in chat says where you died. A death something cancels (The Second
 * Opinion, a totem) isn't one.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class DeathLog extends SavedData {
    public static final int KEPT = 3;

    public record Death(String dim, int x, int y, int z, String cause, long at) {}

    private final Map<UUID, List<Death>> deaths = new HashMap<>();

    public static DeathLog get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(DeathLog::new, DeathLog::load, null), "hypercrown_deaths");
    }

    static DeathLog load(CompoundTag tag, HolderLookup.Provider provider) {
        DeathLog log = new DeathLog();
        CompoundTag all = tag.getCompound("deaths");
        for (String key : all.getAllKeys()) {
            List<Death> list = new ArrayList<>();
            for (Tag t : all.getList(key, Tag.TAG_COMPOUND)) {
                CompoundTag d = (CompoundTag) t;
                list.add(new Death(d.getString("dim"), d.getInt("x"), d.getInt("y"), d.getInt("z"), d.getString("cause"), d.getLong("at")));
            }
            log.deaths.put(UUID.fromString(key), list);
        }
        return log;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag all = new CompoundTag();
        deaths.forEach((id, list) -> {
            ListTag out = new ListTag();
            for (Death death : list) {
                CompoundTag d = new CompoundTag();
                d.putString("dim", death.dim());
                d.putInt("x", death.x());
                d.putInt("y", death.y());
                d.putInt("z", death.z());
                d.putString("cause", death.cause());
                d.putLong("at", death.at());
                out.add(d);
            }
            all.put(id.toString(), out);
        });
        tag.put("deaths", all);
        return tag;
    }

    /** A player's deaths, newest first. */
    public List<Death> of(UUID player) {
        return deaths.getOrDefault(player, List.of());
    }

    public void add(UUID player, Death death) {
        List<Death> list = new ArrayList<>(of(player));
        list.add(0, death);
        while (list.size() > KEPT) list.remove(list.size() - 1);
        deaths.put(player, list);
        setDirty();
    }

    // ------------------------------------------------------------------ recording

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        record(player, player.getCombatTracker().getDeathMessage().getString());
    }

    public static void record(ServerPlayer player, String cause) {
        get(player.getServer()).add(player.getUUID(), new Death(player.level().dimension().location().toString(),
                player.getBlockX(), player.getBlockY(), player.getBlockZ(), cause, System.currentTimeMillis()));
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.isEndConquered() || !(event.getEntity() instanceof ServerPlayer player)) return;
        List<Death> list = get(player.getServer()).of(player.getUUID());
        if (list.isEmpty() || System.currentTimeMillis() - list.get(0).at() > 10 * 60_000) return;
        Death last = list.get(0);
        player.sendSystemMessage(Component.translatable("message.hypercrown.deaths.respawn", place(last), dimension(last))
                .withStyle(ChatFormatting.GRAY));
    }

    // ------------------------------------------------------------------ the command

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("deaths")
                .executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    return list(ctx.getSource(), player.getUUID(), player.getGameProfile().getName(), true);
                })
                .then(Commands.argument("player", GameProfileArgument.gameProfile()).requires(source -> source.hasPermission(2))
                        .executes(DeathLog::listOther)));
    }

    private static int listOther(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<com.mojang.authlib.GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player");
        int shown = 0;
        for (var profile : profiles) shown += list(ctx.getSource(), profile.getId(), profile.getName(), false);
        return shown;
    }

    private static int list(CommandSourceStack source, UUID id, String name, boolean self) {
        List<Death> list = get(source.getServer()).of(id);
        if (list.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(self ? "message.hypercrown.deaths.none" : "message.hypercrown.deaths.none_other", name)
                    .withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(self ? "message.hypercrown.deaths.title" : "message.hypercrown.deaths.title_other", name, list.size())
                .withStyle(ChatFormatting.GOLD), false);
        long now = System.currentTimeMillis();
        for (int i = 0; i < list.size(); i++) {
            Death death = list.get(i);
            int n = i + 1;
            source.sendSuccess(() -> Component.literal(" " + n + ". ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(place(death)).append(Component.literal(" ").append(dimension(death)).withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Trackables.ago(now - death.at()).copy().withStyle(ChatFormatting.GRAY))
                    .append(Component.literal("\n    " + death.cause()).withStyle(ChatFormatting.DARK_GRAY)), false);
        }
        return list.size();
    }

    /** The place, green and clickable: a click puts "x y z" in the clipboard. */
    static MutableComponent place(Death death) {
        String coords = death.x() + " " + death.y() + " " + death.z();
        return Component.literal(coords).withStyle(style -> style.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, coords))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("message.hypercrown.deaths.copy"))));
    }

    static Component dimension(Death death) {
        ResourceLocation id = ResourceLocation.tryParse(death.dim());
        if (id == null) return Component.literal(death.dim());
        return Component.translatable("message.hypercrown.deaths.in", CrownHold.dimension(ResourceKey.create(Registries.DIMENSION, id)));
    }
}
