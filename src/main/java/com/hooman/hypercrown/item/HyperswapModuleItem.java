package com.hooman.hypercrown.item;

import com.hooman.hypercrown.ability.CrownHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * The Hyperswap Module ({@code crown.Hyperswap}): set into a Hypercrown in Crown Powers, it adds a slot to the gem bar
 * whose four keys hold moves of any of the crown's gems. Used while wearing the crown, it opens Crown Powers at that slot.
 */
public final class HyperswapModuleItem extends Item {
    public HyperswapModuleItem(Properties properties) {
        super(properties);
    }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!CrownHelper.isHypercrown(player)) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.hypercrown.upgrader.wear_crown"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) com.hooman.hypercrown.client.CrownPowersScreen.openHyperswap();
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hypercrown.hyperswap_module").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.hypercrown.hyperswap_module.use").withStyle(ChatFormatting.AQUA));
    }
}
