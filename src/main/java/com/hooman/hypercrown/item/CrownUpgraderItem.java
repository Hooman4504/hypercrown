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
 * A Crown Upgrader, tier I, II or III: unlocks a crown gem's second, third or fourth move (see {@code CrownMoves}). Each
 * tier is crafted from the one below and dearer materials. It is spent in the Crown Powers screen, which using it while
 * wearing the Hypercrown opens.
 */
public final class CrownUpgraderItem extends Item {
    private final int tier;

    public CrownUpgraderItem(int tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public int tier() { return tier; }

    /** The highest tier shimmers. */
    @Override public boolean isFoil(ItemStack stack) { return tier >= 3; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!CrownHelper.isHypercrown(player)) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.hypercrown.upgrader.wear_crown"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) com.hooman.hypercrown.client.CrownPowersScreen.open();
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hypercrown.crown_upgrader", Component.translatable("tooltip.hypercrown.crown_upgrader.move_" + (tier + 1)))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.hypercrown.crown_upgrader.use").withStyle(ChatFormatting.AQUA));
    }
}
