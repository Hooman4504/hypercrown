package com.hooman.wintersmp.honored;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A token of the server's quest record. Never grants powers by possession alone. */
public final class DivinityItem extends Item {
    public DivinityItem(Properties properties) { super(properties); }

    @Override public net.minecraft.world.InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level level,
            Player player, net.minecraft.world.InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof net.minecraft.server.level.ServerPlayer p) DivineRules.use(p,stack);
        return net.minecraft.world.InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,
            java.util.List<net.minecraft.network.chat.Component> lines,net.minecraft.world.item.TooltipFlag flag) {
        lines.add(net.minecraft.network.chat.Component.translatable("divine.wintersmp.moves",
                net.minecraft.network.chat.Component.keybind("key.hypercrown.move_1"),
                net.minecraft.network.chat.Component.keybind("key.hypercrown.move_4")).withStyle(net.minecraft.ChatFormatting.GOLD));
    }

    @Override public boolean onDroppedByPlayer(ItemStack stack, Player player) { return DivineRules.preventDrop(player); }
    @Override public boolean canFitInsideContainerItems() { return false; }
}
