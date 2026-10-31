package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.item.ForgedWeapon;
import com.hooman.hypercrown.weapon.StarStrike;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

import java.util.List;

/**
 * An orbital fishing rod. Cast it, and reeling it back in calls a strike down wherever the bobber is. A bobber hooked
 * into something follows it. The vanilla hook entity does the flying and the line, as it would for any rod.
 */
public final class StarcasterItem extends Item implements ForgedWeapon {
    private final CrownWeaponKind kind;

    public StarcasterItem(CrownWeaponKind kind) {
        super(CrownWeaponKind.properties().durability(DURABILITY));
        this.kind = kind;
    }

    @Override public CrownWeaponKind kind() { return kind; }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
        return ItemAbilities.DEFAULT_FISHING_ROD_ACTIONS.contains(ability);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.fishing != null) {
            if (player instanceof ServerPlayer user && level instanceof ServerLevel server) {
                reel(server, user, player.fishing);
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            }
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.NEUTRAL, 1f, 0.6f);
        } else {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.NEUTRAL, 0.5f, 0.4f);
            if (level instanceof ServerLevel) {
                FishingHook hook = new FishingHook(player, level, 0, 0);
                hook.setDeltaMovement(hook.getDeltaMovement().scale(WeaponTuning.CAST_SPEED));
                level.addFreshEntity(hook);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    private void reel(ServerLevel level, ServerPlayer user, FishingHook hook) {
        Entity hooked = hook.getHookedIn();
        StarStrike.call(level, user, hooked != null ? hooked.position() : hook.position(), hooked);
        hook.discard();
        user.getCooldowns().addCooldown(this, WeaponTuning.STAR_COOLDOWN);
    }

    @Override public int getEnchantmentValue() { return ENCHANTABILITY; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        appendWeaponTooltip(tooltip);
    }
}
