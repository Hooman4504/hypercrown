package com.hooman.hypercrown.block;

import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.forge.CelestialFocusingRecipes;

/**
 * Dedicated altar menu: its recipes are separate from vanilla crafting recipes.
 */
public final class CelestialFocusingTableBlock extends CraftingTableBlock {
    private static final Component CONTAINER_TITLE = Component.translatable("container.hypercrown.celestial_focusing");

    public CelestialFocusingTableBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        ContainerLevelAccess access = ContainerLevelAccess.create(level, pos);
        return new SimpleMenuProvider((containerId, inventory, player) ->
                new FocusingCraftingMenu(containerId, inventory, access), CONTAINER_TITLE);
    }

    public static final class FocusingCraftingMenu extends AbstractContainerMenu {
        public static final int GRID_SIZE = 9;
        public static final int RESULT_SLOT = 9;
        private static final int PLAYER_START = 10;
        private final SimpleContainer grid = new SimpleContainer(GRID_SIZE);
        private final SimpleContainer result = new SimpleContainer(1);
        private final ContainerLevelAccess access;
        private final Player user;

        public FocusingCraftingMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf ignoredData) {
            this(containerId, inventory, ContainerLevelAccess.NULL);
        }

        public FocusingCraftingMenu(int containerId, Inventory inventory, ContainerLevelAccess access) {
            super(ModRegistries.CELESTIAL_FOCUSING_MENU.get(), containerId);
            this.access = access;
            this.user = inventory.player;

            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 3; column++) {
                    addSlot(new Slot(grid, column + row * 3, 30 + column * 18, 24 + row * 18));
                }
            }
            addSlot(new Slot(result, 0, 124, 42) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }

                @Override
                public void onTake(Player player, ItemStack stack) {
                    if (!player.level().isClientSide) consumeRecipe();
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

            grid.addListener(container -> updateResult());
            updateResult();
        }

        private void updateResult() {
            CatastropheGem gem = CelestialFocusingRecipes.find(grid);
            result.setItem(0, gem == null ? ItemStack.EMPTY : enhanced(gem));
            broadcastChanges();
        }

        /**
         * The enhanced gem, keeping what the gems that make it carried: their owner (only gems of one owner, or unbound
         * ones, combine) and the lowest quality among them. Empty if the gems belong to different players, or if any is a
         * copy of a gem rather than the genuine one, or two are copies of one gem (see GemDuplicates). A bound result is a
         * new gem, with an identity of its own.
         */
        private ItemStack enhanced(CatastropheGem gem) {
            ItemStack out = new ItemStack(ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(gem).get());
            com.hooman.hypercrown.item.CrownOwner owner = null;
            com.hooman.hypercrown.gem.GemQuality lowest = com.hooman.hypercrown.gem.GemQuality.PRISTINE;
            var server = user instanceof net.minecraft.server.level.ServerPlayer player ? player.getServer() : null;
            for (int slot = 0; slot < GRID_SIZE; slot++) {
                ItemStack stack = grid.getItem(slot);
                if (!(stack.getItem() instanceof CatastropheGemItem)) continue;
                if (server != null && !com.hooman.hypercrown.gem.GemDuplicates.verified(server, stack)) return ItemStack.EMPTY;
                for (int other = 0; other < slot; other++)
                    if (com.hooman.hypercrown.gem.GemDuplicates.sameGem(stack, grid.getItem(other))) return ItemStack.EMPTY;
                com.hooman.hypercrown.item.CrownOwner other = stack.get(ModRegistries.OWNER.get());
                if (other != null && owner != null && !other.id().equals(owner.id())) return ItemStack.EMPTY;
                if (other != null) owner = other;
                com.hooman.hypercrown.gem.GemQuality quality = com.hooman.hypercrown.gem.GemQuality.of(stack);
                if (quality.tier() < lowest.tier()) lowest = quality;
            }
            if (owner != null) {
                out.set(ModRegistries.OWNER.get(), owner);
                // Recorded in the ledger once it is taken and looked over (a result never taken leaves nothing behind).
                out.set(ModRegistries.GEM_IDENTITY.get(), new com.hooman.hypercrown.gem.GemIdentity(java.util.UUID.randomUUID(),
                        java.util.concurrent.ThreadLocalRandom.current().nextLong() | 1));
            }
            com.hooman.hypercrown.gem.GemQuality.set(out, lowest);
            return out;
        }

        private void consumeRecipe() {
            if (CelestialFocusingRecipes.find(grid) == null) return;
            int gems = 2;
            int gold = 4;
            int stars = 1;
            for (int slot = 0; slot < GRID_SIZE; slot++) {
                ItemStack stack = grid.getItem(slot);
                if (stack.isEmpty()) continue;
                if (stack.getItem() instanceof CatastropheGemItem && gems > 0) {
                    int used = Math.min(gems, stack.getCount());
                    if (user instanceof net.minecraft.server.level.ServerPlayer player)
                        com.hooman.hypercrown.gem.GemDuplicates.spend(player.getServer(), stack);
                    stack.shrink(used);
                    gems -= used;
                } else if (stack.is(net.minecraft.world.item.Items.GOLD_INGOT) && gold > 0) {
                    int used = Math.min(gold, stack.getCount());
                    stack.shrink(used);
                    gold -= used;
                } else if (stack.is(net.minecraft.world.item.Items.NETHER_STAR) && stars > 0) {
                    int used = Math.min(stars, stack.getCount());
                    stack.shrink(used);
                    stars -= used;
                }
            }
            grid.setChanged();
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
            Slot slot = slots.get(index);
            if (!slot.hasItem()) return ItemStack.EMPTY;
            ItemStack stack = slot.getItem();
            ItemStack original = stack.copy();

            if (index == RESULT_SLOT) {
                if (!moveItemStackTo(stack, PLAYER_START, slots.size(), true)) return ItemStack.EMPTY;
                slot.onQuickCraft(stack, original);
                slot.onTake(player, original);
                return original;
            } else if (index >= PLAYER_START) {
                if (!moveItemStackTo(stack, 0, GRID_SIZE, false)) return ItemStack.EMPTY;
            } else if (!moveItemStackTo(stack, PLAYER_START, slots.size(), false)) {
                return ItemStack.EMPTY;
            }

            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
            return original;
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            if (!player.level().isClientSide) clearContainer(player, grid);
        }

        @Override
        public boolean stillValid(Player player) {
            return player.isAlive() && access.evaluate((level, pos) ->
                    level.getBlockState(pos).is(ModRegistries.CELESTIAL_FOCUSING_TABLE_BLOCK.get())
                            && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0,
                    true);
        }
    }
}
