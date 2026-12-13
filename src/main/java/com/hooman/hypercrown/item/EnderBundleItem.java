package com.hooman.hypercrown.item;

import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The Ender Bundle: a leather pouch around an ender pearl. Carried empty, it catches everything you carry when you die,
 * and it is all that drops (see {@link EnderBundles}). Used, it opens like a chest: take things out one at a time, or
 * all at once, back where they were ({@link EnderBundleMenu}). Nothing can be put back in. Emptied, it is an empty
 * bundle again. Dropped full, it never despawns, can't be destroyed, and floats above the void and on lava.
 */
public final class EnderBundleItem extends Item {
    /** How many things it holds: a slot for each of the player's inventory slots (41), and some to spare. */
    public static final int SIZE = 54;

    public EnderBundleItem(Properties properties) {
        super(properties);
    }

    /** What it holds, slot by slot (slot k is where it was in its owner's inventory, for k up to 40). */
    public static NonNullList<ItemStack> contents(ItemStack bundle) {
        NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ItemContainerContents contents = bundle.get(DataComponents.CONTAINER);
        if (contents != null) contents.copyInto(items);
        return items;
    }

    /** Puts {@code items} in it; with nothing left in it, it is an empty bundle again (no owner). */
    public static void setContents(ItemStack bundle, List<ItemStack> items) {
        if (items.stream().allMatch(ItemStack::isEmpty)) {
            bundle.remove(DataComponents.CONTAINER);
            bundle.remove(ModRegistries.BUNDLE_OWNER.get());
        } else {
            bundle.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        }
    }

    public static boolean isEmpty(ItemStack bundle) {
        ItemContainerContents contents = bundle.get(DataComponents.CONTAINER);
        return contents == null || contents.nonEmptyStream().findAny().isEmpty();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isEmpty(stack)) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.hypercrown.ender_bundle.empty"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (player instanceof ServerPlayer server) {
            CrownOwner owner = stack.get(ModRegistries.BUNDLE_OWNER.get());
            Component title = owner == null ? Component.translatable("item.hypercrown.ender_bundle")
                    : Component.translatable("container.hypercrown.ender_bundle", owner.name());
            server.openMenu(new SimpleMenuProvider((id, inventory, p) -> new EnderBundleMenu(id, inventory, hand), title),
                    buf -> buf.writeVarInt(hand.ordinal()));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return !isEmpty(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (isEmpty(stack)) {
            tooltip.add(Component.translatable("tooltip.hypercrown.ender_bundle.empty").withStyle(ChatFormatting.GRAY));
            return;
        }
        CrownOwner owner = stack.get(ModRegistries.BUNDLE_OWNER.get());
        long count = stack.get(DataComponents.CONTAINER).nonEmptyStream().count();
        tooltip.add(Component.translatable("tooltip.hypercrown.ender_bundle.full", owner == null ? "?" : owner.name(), count)
                .withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.translatable("tooltip.hypercrown.ender_bundle.open").withStyle(ChatFormatting.GRAY));
    }

    /** A bundle on the ground never despawns, can't be hurt, and floats above the void rather than falling out of the world. */
    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (entity.level().isClientSide) return false;
        if (entity.getAge() != -32768) entity.setUnlimitedLifetime();
        if (!entity.isInvulnerable()) entity.setInvulnerable(true);
        int minY = entity.level().getMinBuildHeight();
        if (entity.getY() < minY + 1) {
            entity.setPos(entity.getX(), minY + 1, entity.getZ());
            entity.setDeltaMovement(Vec3.ZERO);
        }
        entity.setNoGravity(entity.getY() < minY + 1.5);
        return false;
    }

    @Override
    public boolean canBeHurtBy(ItemStack stack, DamageSource source) {
        return false;
    }
}
