package com.hooman.hypercrown.item;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.event.CrownContest;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Death with an Ender Bundle: a player who dies carrying an empty one drops only that, with everything else they carried
 * inside it, each thing in the bundle's slot for the inventory slot it was in (so Take all can put it back). Done once
 * the other death-drop rules have had their say (bound gems, ice weapons), and before drops are gathered and protected.
 * Left loose, as they would be anyway: the Hypercrown (the contest follows it), the Dragon Egg (tracked), the Old King's
 * Regalia, soul shards (the killer's), and anything past the bundle's room. Nothing happens under keepInventory.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class EnderBundles {
    private EnderBundles() {}

    /** Where each thing was in the inventory of a player who just died (by the stack itself), until their drops come. */
    private static final Map<UUID, IdentityHashMap<ItemStack, Integer>> LAYOUT = new HashMap<>();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        IdentityHashMap<ItemStack, Integer> layout = new IdentityHashMap<>();
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) layout.put(stack, i);
        }
        LAYOUT.put(player.getUUID(), layout);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        IdentityHashMap<ItemStack, Integer> layout = LAYOUT.remove(player.getUUID());
        if (player.serverLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        ItemEntity bag = null;
        for (ItemEntity drop : event.getDrops())
            if (drop.getItem().is(ModRegistries.ENDER_BUNDLE.get()) && EnderBundleItem.isEmpty(drop.getItem())) {
                bag = drop;
                break;
            }
        if (bag == null) return;
        if (layout == null) layout = new IdentityHashMap<>();
        NonNullList<ItemStack> items = NonNullList.withSize(EnderBundleItem.SIZE, ItemStack.EMPTY);
        // First, each thing into the slot it came from; then the rest into the slots left.
        java.util.List<ItemEntity> rest = new java.util.ArrayList<>();
        for (Iterator<ItemEntity> it = event.getDrops().iterator(); it.hasNext(); ) {
            ItemEntity drop = it.next();
            if (drop == bag || stays(player, drop.getItem())) continue;
            Integer slot = layout.get(drop.getItem());
            if (slot != null && slot < items.size() && items.get(slot).isEmpty()) {
                items.set(slot, drop.getItem());
                it.remove();
                drop.discard();
            } else rest.add(drop);
        }
        int free = 0;
        for (ItemEntity drop : rest) {
            while (free < items.size() && !items.get(free).isEmpty()) free++;
            if (free >= items.size()) break; // out of room: the rest drop loose
            items.set(free, drop.getItem());
            event.getDrops().remove(drop);
            drop.discard();
        }
        ItemStack full = bag.getItem().copyWithCount(1);
        EnderBundleItem.setContents(full, items);
        full.set(ModRegistries.BUNDLE_OWNER.get(), new CrownOwner(player.getUUID(), player.getGameProfile().getName()));
        bag.setItem(full);
    }

    /** What is left loose rather than going in the bundle (other things follow it where it lies). */
    private static boolean stays(ServerPlayer player, ItemStack stack) {
        return stack.is(ModRegistries.HYPERCROWN.get()) || CrownContest.isWorldCrown(player.getServer(), stack)
                || stack.is(Items.DRAGON_EGG) || stack.is(ModRegistries.SOUL_SHARD.get())
                || stack.getItem() instanceof com.hooman.hypercrown.relic.RegaliaItem;
    }
}
