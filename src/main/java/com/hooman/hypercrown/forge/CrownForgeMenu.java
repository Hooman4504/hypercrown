package com.hooman.hypercrown.forge;

import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.event.CrownWeaponEvents;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.weapon.WeaponAchievements;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Server-backed inventory and result slot for the worn Hypercrown's forge. */
public final class CrownForgeMenu extends AbstractContainerMenu {
    public static final int INPUT_SLOTS = 3;
    public static final int RESULT_SLOT = 3;
    public static final int PLAYER_INVENTORY_START = 4;

    private final SimpleContainer inputs = new SimpleContainer(INPUT_SLOTS);
    private final SimpleContainer result = new SimpleContainer(1);
    private final Player user;

    public CrownForgeMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, null);
    }

    public CrownForgeMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf ignoredData) {
        super(ModRegistries.CROWN_FORGE_MENU.get(), containerId);
        this.user = inventory.player;

        for (int i = 0; i < INPUT_SLOTS; i++) {
            addSlot(new Slot(inputs, i, 26 + i * 22, 44));
        }
        addSlot(new Slot(result, 0, 129, 44) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            /** The server's say: the world may already have made this weapon, which the client cannot know. */
            @Override
            public boolean mayPickup(Player player) {
                CrownWeaponKind recipe = CrownForgeRecipes.find(inputs);
                return player.level().isClientSide || recipe == null || available(player, recipe);
            }

            @Override
            public void onTake(Player player, ItemStack stack) {
                if (!player.level().isClientSide) consumeRecipe(player);
                super.onTake(player, stack);
            }
        });

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9,
                        8 + column * 18, 98 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, 156));
        }

        inputs.addListener(container -> updateResult());
        updateResult();
    }

    private static boolean available(Player player, CrownWeaponKind kind) {
        return !HypercrownConfig.UNIQUE_FORGED_WEAPONS.get() || !ForgedWeaponRegistry.get(player.getServer()).isForged(kind);
    }

    /** The result is the server's to work out, and it shows nothing for a weapon the world has made already. */
    private void updateResult() {
        if (user.level().isClientSide) return;
        CrownWeaponKind recipe = com.hooman.hypercrown.quest.ForgingQuests.enabled() ? null : CrownForgeRecipes.find(inputs);
        boolean taken = recipe != null && !available(user, recipe);
        if (taken && user instanceof ServerPlayer player) {
            ForgedWeaponRegistry.Entry maker = ForgedWeaponRegistry.get(player.getServer()).forger(recipe);
            player.displayClientMessage(Component.translatable("message.hypercrown.weapon_taken", recipe.kindName(), maker == null ? "?" : maker.name()), true);
        }
        result.setItem(0, recipe == null || taken ? ItemStack.EMPTY : recipe.outputStack());
        broadcastChanges();
    }

    private void consumeRecipe(Player player) {
        CrownWeaponKind recipe = CrownForgeRecipes.find(inputs);
        if (recipe == null || com.hooman.hypercrown.quest.ForgingQuests.enabled()) return;
        if (player instanceof ServerPlayer forger) {
            ForgedWeaponRegistry.get(forger.getServer()).claim(recipe, forger.getUUID(), forger.getGameProfile().getName());
            WeaponAchievements.forged(forger, recipe);
            forger.getServer().getPlayerList().broadcastSystemMessage(
                    Component.translatable("message.hypercrown.weapon_forged", forger.getDisplayName(), recipe.kindName()), false);
        }
        for (CrownWeaponEvents.ForgingStage stage : CrownWeaponEvents.ForgingStage.values()) {
            CrownWeaponEvents.triggerEvent(stage, recipe.kindName());
        }
        for (int slot = 0; slot < INPUT_SLOTS; slot++) {
            ItemStack input = inputs.getItem(slot);
            if (!input.isEmpty()) input.shrink(1);
        }
        inputs.setChanged();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;

        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index == RESULT_SLOT) {
            if (!slot.mayPickup(player)) return ItemStack.EMPTY;
            if (!moveItemStackTo(stack, PLAYER_INVENTORY_START, slots.size(), true)) return ItemStack.EMPTY;
            slot.onQuickCraft(stack, original);
            slot.onTake(player, original);
            return original;
        } else if (index >= PLAYER_INVENTORY_START) {
            if (!moveItemStackTo(stack, 0, INPUT_SLOTS, false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, PLAYER_INVENTORY_START, slots.size(), false)) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide) clearContainer(player, inputs);
    }

    @Override
    public boolean stillValid(Player player) {
        if (!player.isAlive()) return false;
        return player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                ? CrownHelper.isCanonicalHypercrown(serverPlayer)
                : CrownHelper.isHypercrown(player) && CrownHelper.isCrownActive(player);
    }
}
