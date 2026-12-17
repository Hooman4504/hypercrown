package com.hooman.hypercrown.forge;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * {@code uniqueNetheriteArmor}: the smithing table makes one netherite helmet, chestplate, leggings and boots per world,
 * to whoever gets there first. The piece it makes is marked ({@link ModRegistries#WORLD_NETHERITE}); when that piece
 * breaks, burns up, falls into the void or despawns, another can be made. Trimming a netherite piece makes nothing new.
 * Kept like the forged weapons, in the overworld's data folder.
 */
public final class NetheriteLimit extends SavedData {
    public record Entry(UUID maker, String name) {}

    private static final Map<Item, String> PIECES = Map.of(Items.NETHERITE_HELMET, "helmet", Items.NETHERITE_CHESTPLATE, "chestplate",
            Items.NETHERITE_LEGGINGS, "leggings", Items.NETHERITE_BOOTS, "boots");

    private final Map<String, Entry> made = new LinkedHashMap<>();

    public static NetheriteLimit get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(NetheriteLimit::new, NetheriteLimit::load, null), "hypercrown_netherite");
    }

    private static NetheriteLimit load(CompoundTag tag, HolderLookup.Provider provider) {
        NetheriteLimit limit = new NetheriteLimit();
        CompoundTag all = tag.getCompound("made");
        for (String piece : all.getAllKeys()) {
            CompoundTag entry = all.getCompound(piece);
            limit.made.put(piece, new Entry(entry.hasUUID("maker") ? entry.getUUID("maker") : new UUID(0, 0), entry.getString("name")));
        }
        return limit;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag all = new CompoundTag();
        made.forEach((piece, entry) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("maker", entry.maker());
            one.putString("name", entry.name());
            all.put(piece, one);
        });
        tag.put("made", all);
        return tag;
    }

    /** "helmet", "chestplate", "leggings" or "boots" for a piece of netherite armour; null for anything else. */
    public static @Nullable String piece(ItemStack stack) {
        return PIECES.get(stack.getItem());
    }

    /** Who made the world's piece, or null if it has none. */
    public @Nullable Entry maker(String piece) { return made.get(piece); }

    /** Frees a piece. False if the world had none recorded. */
    public boolean release(String piece) {
        if (made.remove(piece) == null) return false;
        setDirty();
        return true;
    }

    public Map<String, Entry> all() { return java.util.Collections.unmodifiableMap(made); }

    /** Whether the smithing table turning {@code base} into {@code result} makes a new piece (not trimming one). */
    private static boolean upgrade(ItemStack base, ItemStack result) {
        return piece(result) != null && !base.is(result.getItem());
    }

    /** Marks a smithing table's result as the world's piece when it would be a new one (not a trim). */
    public static void mark(ItemStack base, ItemStack result) {
        boolean unique;
        try { unique = HypercrownConfig.UNIQUE_NETHERITE_ARMOR.get(); } catch (IllegalStateException notLoaded) { return; }
        if (unique && upgrade(base, result)) result.set(ModRegistries.WORLD_NETHERITE.get(), true);
    }

    /** Whether {@code player} may take {@code result} from a smithing table holding {@code base}; tells them why not. */
    public static boolean mayTake(Player player, ItemStack base, ItemStack result) {
        if (!(player instanceof ServerPlayer serverPlayer) || !HypercrownConfig.UNIQUE_NETHERITE_ARMOR.get() || !upgrade(base, result)) return true;
        Entry entry = get(serverPlayer.server).maker(piece(result));
        if (entry == null) return true;
        serverPlayer.displayClientMessage(Component.translatable("message.hypercrown.netherite_taken", result.getHoverName(), entry.name())
                .withStyle(ChatFormatting.RED), true);
        return false;
    }

    /** {@code player} has taken {@code result} from a smithing table that held {@code base}: if it is a new piece, it is the world's. */
    public static void taken(Player player, ItemStack base, ItemStack result) {
        if (!(player instanceof ServerPlayer serverPlayer) || !HypercrownConfig.UNIQUE_NETHERITE_ARMOR.get() || !upgrade(base, result)) return;
        NetheriteLimit limit = get(serverPlayer.server);
        String piece = piece(result);
        if (limit.made.containsKey(piece)) return;
        limit.made.put(piece, new Entry(player.getUUID(), player.getGameProfile().getName()));
        limit.setDirty();
        serverPlayer.server.getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.netherite_made",
                player.getDisplayName(), result.getHoverName()).withStyle(ChatFormatting.GRAY), false);
    }

    /** The world's piece is gone (broken, burned up, in the void, despawned): another can be made. */
    public static void lost(@Nullable ServerLevel level, ItemStack stack) {
        if (level == null || !Boolean.TRUE.equals(stack.get(ModRegistries.WORLD_NETHERITE.get()))) return;
        String piece = piece(stack);
        if (piece == null || !get(level.getServer()).release(piece)) return;
        HypercrownMod.LOGGER.info("The world's netherite {} was destroyed and can be made again", piece);
        level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.netherite_released",
                stack.getHoverName()).withStyle(ChatFormatting.GRAY), false);
    }
}
