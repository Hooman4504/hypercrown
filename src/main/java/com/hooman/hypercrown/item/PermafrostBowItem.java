package com.hooman.hypercrown.item;

import com.hooman.hypercrown.ability.PermafrostBow;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * The Permafrost Bow ({@link PermafrostBow}): made by the move only, drawn as a bow is, its arrows its own (how many are
 * left, {@code hypercrown:bow_arrows}, shows as its bar). Only the one its maker has out is real: any other melts away the
 * moment it is in an inventory or on the ground.
 */
public class PermafrostBowItem extends Item {
    public PermafrostBowItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.RARE));
    }

    /** Arrows left in this bow. */
    public static int arrows(ItemStack stack) {
        Integer arrows = stack.get(ModRegistries.BOW_ARROWS.get());
        return arrows == null ? 0 : arrows;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || arrows(stack) <= 0) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (entity instanceof ServerPlayer p && PermafrostBow.real(p, stack)) PermafrostBow.drawing(p, getUseDuration(stack, entity) - remaining);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (entity instanceof ServerPlayer p && PermafrostBow.real(p, stack)) PermafrostBow.shoot(p, getUseDuration(stack, entity) - remaining);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (entity instanceof ServerPlayer p) PermafrostBow.check(p, stack);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide) entity.discard();
        return true;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * arrows(stack) / CrownTuning.BOW_ARROWS);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x8FDcFF;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) { return false; }

    @Override
    public boolean isRepairable(ItemStack stack) { return false; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.hypercrown.permafrost_bow.desc").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.hypercrown.permafrost_bow.arrows", arrows(stack), CrownTuning.BOW_ARROWS).withStyle(ChatFormatting.GRAY));
    }
}
