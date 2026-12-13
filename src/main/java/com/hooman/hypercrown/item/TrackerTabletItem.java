package com.hooman.hypercrown.item;

import com.hooman.hypercrown.event.CrownContest;
import com.hooman.hypercrown.event.CrownHold;
import com.hooman.hypercrown.network.TrackerPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Optional;

/**
 * The Tracker Tablet: a cheap copper slate for those who want to follow the crown contest. Held in either hand, it shows
 * the bars with who holds the crown and roughly where the crown and the Dragon Egg are (otherwise only the holder sees
 * theirs); used, it opens a screen with the same. See {@link CrownHold#seesBars}.
 */
public final class TrackerTabletItem extends Item {
    public TrackerTabletItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            com.hooman.hypercrown.event.Trackables.look(server, System.currentTimeMillis()); // what you carry yourself shows at once
            PacketDistributor.sendToPlayer(server, new TrackerPayload(CrownContest.active(),
                    Optional.ofNullable(CrownHold.trackerCrown()), Optional.ofNullable(CrownHold.trackerEgg()),
                    com.hooman.hypercrown.event.Trackables.cards(server.getServer())));
            level.playSound(null, player.blockPosition(), SoundEvents.UI_LOOM_SELECT_PATTERN, SoundSource.PLAYERS, 0.6f, 1.6f);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hypercrown.tracker_tablet").withStyle(ChatFormatting.GRAY));
    }
}
