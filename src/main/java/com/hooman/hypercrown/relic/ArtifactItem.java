package com.hooman.hypercrown.relic;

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

/** One artifact (see {@link Artifact}): used with right-click, and gone once used, except The Second Opinion, which works by being carried. */
public final class ArtifactItem extends Item {
    private final Artifact artifact;

    public ArtifactItem(Properties properties, Artifact artifact) {
        super(properties);
        this.artifact = artifact;
    }

    public Artifact artifact() { return artifact; }

    @Override
    public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Carried, not used: right-clicking it does nothing at all (no swing, no sound), on either side.
        if (artifact == Artifact.THE_SECOND_OPINION) return InteractionResultHolder.pass(stack);
        // The Hyper Enchanted Book opens its three offers; it becomes a book when one is picked.
        if (artifact == Artifact.HYPER_ENCHANTED_BOOK) {
            if (player instanceof ServerPlayer serverPlayer) HyperBook.open(serverPlayer, stack);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResultHolder.success(stack);
        if (!Artifacts.use(serverPlayer, artifact, hand)) return InteractionResultHolder.fail(stack);
        if (!serverPlayer.getAbilities().instabuild) stack.shrink(1);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("artifact.hypercrown." + artifact.id() + ".quote").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("artifact.hypercrown." + artifact.id() + ".does").withStyle(ChatFormatting.GRAY));
        if (stack.has(com.hooman.hypercrown.registry.ModRegistries.STARFALL_CACHE.get()))
            tooltip.add(Component.translatable("tooltip.hypercrown.artifact.fallen").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /** A dropped artifact keeps until someone picks it up. */
    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide && entity.getAge() != -32768) entity.setUnlimitedLifetime();
        return false;
    }
}
