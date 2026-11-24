package com.hooman.hypercrown.item;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Who first crafted a piece of gear, and when (epoch ms): set when a player takes it from a crafting grid, shown in its
 * tooltip, and kept for good, through enchanting, smithing (a netherite upgrade keeps it), renaming, repairs at an anvil
 * and repairs in the crafting grid (the result takes the first maker of the pieces). Armor, weapons, tools, anything
 * with durability, and items in the {@code hypercrown:signs_crafter} tag are signed; nothing made without a player
 * (a crafter block) is.
 */
public record CraftedBy(UUID id, String name, long at) {
    public static final Codec<CraftedBy> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(CraftedBy::id),
            Codec.STRING.fieldOf("name").forGetter(CraftedBy::name),
            Codec.LONG.optionalFieldOf("at", 0L).forGetter(CraftedBy::at)
    ).apply(i, CraftedBy::new));

    public static final StreamCodec<ByteBuf, CraftedBy> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, CraftedBy::id,
            ByteBufCodecs.STRING_UTF8, CraftedBy::name,
            ByteBufCodecs.VAR_LONG, CraftedBy::at,
            CraftedBy::new);

    public static final TagKey<Item> SIGNS_CRAFTER = TagKey.create(Registries.ITEM, HypercrownMod.id("signs_crafter"));

    /** Whether crafting this signs it with its maker. */
    public static boolean signs(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(SIGNS_CRAFTER) || stack.isDamageableItem() || stack.getItem() instanceof ArmorItem);
    }

    @EventBusSubscriber(modid = HypercrownMod.MODID)
    public static final class Events {
        private Events() {}

        @SubscribeEvent
        public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
            if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
            sign(player, event.getCrafting(), event.getInventory());
        }
    }

    /**
     * Signs what a player just crafted. Taken by clicking, {@code crafted} is the stack itself; taken by shift-clicking,
     * it is a copy and the stack has already gone into the inventory, so the unsigned one just like it is signed there.
     * Returns the signature, or null if this isn't signed.
     */
    public static @Nullable CraftedBy sign(ServerPlayer player, ItemStack crafted, @Nullable Container grid) {
        if (!HypercrownConfig.SPEC.isLoaded() || !HypercrownConfig.CRAFTED_BY.get() || !signs(crafted)) return null;
        if (crafted.has(ModRegistries.CRAFTED_BY.get())) return crafted.get(ModRegistries.CRAFTED_BY.get());
        CraftedBy signature = grid == null ? null : firstMaker(grid, crafted);
        if (signature == null) signature = new CraftedBy(player.getUUID(), player.getGameProfile().getName(), System.currentTimeMillis());
        ItemStack unsigned = crafted.copy();
        crafted.set(ModRegistries.CRAFTED_BY.get(), signature);
        if (player.containerMenu.getCarried() == crafted) return signature;
        var items = player.getInventory().items;
        for (ItemStack stack : items) if (stack == crafted) return signature;
        for (ItemStack stack : items) {
            if (!stack.has(ModRegistries.CRAFTED_BY.get()) && ItemStack.isSameItemSameComponents(stack, unsigned)) {
                stack.set(ModRegistries.CRAFTED_BY.get(), signature);
                break;
            }
        }
        return signature;
    }

    /** A repair in the grid: the earliest signature among the pieces of the same item. */
    private static @Nullable CraftedBy firstMaker(Container grid, ItemStack crafted) {
        CraftedBy first = null;
        for (int i = 0; i < grid.getContainerSize(); i++) {
            ItemStack piece = grid.getItem(i);
            if (!piece.is(crafted.getItem())) continue;
            CraftedBy maker = piece.get(ModRegistries.CRAFTED_BY.get());
            if (maker != null && (first == null || maker.at() < first.at())) first = maker;
        }
        return first;
    }
}
