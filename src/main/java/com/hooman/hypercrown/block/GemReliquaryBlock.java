package com.hooman.hypercrown.block;

import com.hooman.hypercrown.gem.GemBinding;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The Gem Reliquary: where catastrophe gems are kept when they aren't carried. Like an ender chest, every reliquary
 * opens the same vault of the player using it, and no one else's: 27 places, for catastrophe gems only, and only gems
 * that are theirs or bound to no one. A bound gem may sit here although it can't sit in any other container, since
 * only its owner can ever reach it. The vault is saved with the player, so it survives death, and gems in it are not
 * carried: they lose no quality when their owner dies.
 */
public final class GemReliquaryBlock extends Block {
    public static final int SIZE = 27;
    private static final Component TITLE = Component.translatable("container.hypercrown.gem_reliquary");

    public GemReliquaryBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer serverPlayer) {
            Container vault = serverPlayer.getData(ModRegistries.PLAYER_DATA.get()).reliquary;
            com.hooman.hypercrown.gem.GemDuplicates.audit(serverPlayer); // no copy of a gem is ever shown in the vault
            ContainerLevelAccess access = ContainerLevelAccess.create(level, pos);
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, user) -> new Menu(id, inventory, vault, access), TITLE));
            level.playSound(null, pos, SoundEvents.ENDER_CHEST_OPEN, SoundSource.BLOCKS, 0.6f, 1.3f);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8f, 1.1f);
        }
        return InteractionResult.CONSUME;
    }

    /** Whether this player may put this item in their reliquary: a catastrophe gem, theirs or bound to no one. */
    public static boolean accepts(Player player, ItemStack stack) {
        if (!(stack.getItem() instanceof CatastropheGemItem)) return false;
        return !GemBinding.enabled() || GemBinding.owner(stack) == null || GemBinding.ownedBy(stack, player);
    }

    /** The reliquary's screen: the player's vault above, their inventory below, as a three-row chest. */
    public static final class Menu extends AbstractContainerMenu {
        private final Container vault;
        private final ContainerLevelAccess access;

        public Menu(int id, Inventory inventory, RegistryFriendlyByteBuf ignored) {
            this(id, inventory, new SimpleContainer(SIZE), ContainerLevelAccess.NULL);
        }

        public Menu(int id, Inventory inventory, Container vault, ContainerLevelAccess access) {
            super(ModRegistries.GEM_RELIQUARY_MENU.get(), id);
            this.vault = vault;
            this.access = access;
            Player player = inventory.player;
            vault.startOpen(player);
            for (int row = 0; row < 3; row++)
                for (int column = 0; column < 9; column++)
                    addSlot(new Slot(vault, column + row * 9, 8 + column * 18, 18 + row * 18) {
                        @Override public boolean mayPlace(ItemStack stack) { return accepts(player, stack); }
                    });
            for (int row = 0; row < 3; row++)
                for (int column = 0; column < 9; column++)
                    addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, 84 + row * 18));
            for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, 142));
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            Slot slot = slots.get(index);
            if (!slot.hasItem()) return ItemStack.EMPTY;
            ItemStack stack = slot.getItem();
            ItemStack before = stack.copy();
            if (index < SIZE) {
                if (!moveItemStackTo(stack, SIZE, slots.size(), true)) return ItemStack.EMPTY;
            } else if (!accepts(player, stack) || !moveItemStackTo(stack, 0, SIZE, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
            return before;
        }

        @Override
        public boolean stillValid(Player player) {
            return stillValid(access, player, ModRegistries.GEM_RELIQUARY_BLOCK.get());
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            vault.stopOpen(player);
        }
    }
}
