package com.hooman.hypercrown.item;

import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * An Ender Bundle opened: its 54 slots above the player's inventory. Things can only be taken out, never put in. Its
 * one button, Take all (id {@link #TAKE_ALL}), puts everything back: for its owner, each thing in the inventory slot it
 * came from (armour worn, the hotbar as it was) where that slot is free; anything else wherever there is room. What
 * doesn't fit stays in it. Every change is written back to the bundle in the hand it was opened from, which can't be
 * moved while it is open.
 */
public final class EnderBundleMenu extends AbstractContainerMenu {
    public static final int TAKE_ALL = 0;
    private static final int SIZE = EnderBundleItem.SIZE;

    private final Container contents;
    private final Player player;
    private final InteractionHand hand;
    private final ItemStack bundle;

    /** The client's: filled in by the server. */
    public EnderBundleMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, InteractionHand.values()[buf.readVarInt()]);
    }

    public EnderBundleMenu(int id, Inventory inventory, InteractionHand hand) {
        super(ModRegistries.ENDER_BUNDLE_MENU.get(), id);
        this.player = inventory.player;
        this.hand = hand;
        this.bundle = player.getItemInHand(hand);
        SimpleContainer box = new SimpleContainer(SIZE);
        if (!player.level().isClientSide) {
            List<ItemStack> items = EnderBundleItem.contents(bundle);
            for (int i = 0; i < SIZE; i++) box.setItem(i, items.get(i));
            box.addListener(changed -> save());
        }
        this.contents = box;
        for (int row = 0; row < 6; row++)
            for (int column = 0; column < 9; column++)
                addSlot(new Slot(box, column + row * 9, 8 + column * 18, 18 + row * 18) {
                    @Override public boolean mayPlace(ItemStack stack) { return false; }
                });
        int base = 18 + 6 * 18 + 13;
        for (int row = 0; row < 3; row++)
            for (int column = 0; column < 9; column++)
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, base + row * 18));
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, base + 58));
    }

    private void save() {
        List<ItemStack> items = new ArrayList<>(SIZE);
        for (int i = 0; i < SIZE; i++) items.add(contents.getItem(i));
        EnderBundleItem.setContents(bundle, items);
    }

    /** Whether the player is its owner (or it has none). */
    private boolean owns(Player player) {
        CrownOwner owner = bundle.get(ModRegistries.BUNDLE_OWNER.get());
        return owner == null || owner.id().equals(player.getUUID());
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != TAKE_ALL || player.level().isClientSide) return id == TAKE_ALL;
        takeAll(player.getInventory(), owns(player));
        broadcastChanges();
        return true;
    }

    /** Takes everything out: to the slots they came from (for the owner, where free), then wherever there is room. */
    void takeAll(Inventory inventory, boolean owner) {
        if (owner) {
            for (int i = 0; i < Math.min(SIZE, inventory.getContainerSize()); i++) {
                ItemStack stack = contents.getItem(i);
                if (stack.isEmpty() || !inventory.getItem(i).isEmpty()) continue;
                inventory.setItem(i, stack);
                contents.setItem(i, ItemStack.EMPTY);
            }
        }
        for (int i = 0; i < SIZE; i++) {
            ItemStack stack = contents.getItem(i);
            if (stack.isEmpty()) continue;
            ItemStack moving = stack.copy();
            inventory.add(moving);
            contents.setItem(i, moving);
        }
        save();
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        // The bundle itself stays where it is while it is open.
        if (slotId >= 0 && slotId < slots.size() && slots.get(slotId).getItem() == bundle) return;
        if (type == ClickType.SWAP && player.getInventory().getItem(button) == bundle) return;
        super.clicked(slotId, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index >= SIZE) return ItemStack.EMPTY; // nothing goes in
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (!moveItemStackTo(stack, SIZE, slots.size(), true)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.getItemInHand(hand) == bundle;
    }
}
