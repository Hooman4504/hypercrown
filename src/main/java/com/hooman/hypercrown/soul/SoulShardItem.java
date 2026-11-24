package com.hooman.hypercrown.soul;

import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * A piece of a player, left behind when another player kills them (see {@link SoulShards}). It is a connection to its
 * owner: use it to feel where they are, sneak-use it to take one of their hearts for a while, mend a gem with it at an
 * anvil, or, if it is your own, take it back.
 */
public final class SoulShardItem extends Item {
    public SoulShardItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(CrownOwner owner, int whispers) {
        ItemStack stack = new ItemStack(ModRegistries.SOUL_SHARD.get());
        stack.set(ModRegistries.SOUL_OWNER.get(), owner);
        stack.set(ModRegistries.SOUL_WHISPERS.get(), whispers);
        return stack;
    }

    public static CrownOwner owner(ItemStack stack) {
        return stack.get(ModRegistries.SOUL_OWNER.get());
    }

    public static int whispers(ItemStack stack) {
        return stack.getOrDefault(ModRegistries.SOUL_WHISPERS.get(), 0);
    }

    @Override
    public Component getName(ItemStack stack) {
        CrownOwner owner = owner(stack);
        return owner == null ? super.getName(stack) : Component.translatable("item.hypercrown.soul_shard.of", owner.name());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResultHolder.success(stack);
        boolean used = SoulShards.use(serverPlayer, stack, player.isShiftKeyDown());
        return used ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CrownOwner owner = owner(stack);
        if (owner == null) return;
        tooltip.add(Component.translatable("tooltip.hypercrown.soul_shard.whispers", whispers(stack)).withStyle(ChatFormatting.DARK_AQUA));
        tooltip.add(Component.translatable("tooltip.hypercrown.soul_shard.uses").withStyle(ChatFormatting.GRAY));
    }

    /** A dropped shard keeps until someone picks it up. */
    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide && entity.getAge() != -32768) entity.setUnlimitedLifetime();
        return false;
    }
}
