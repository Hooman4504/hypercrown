package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.item.CrownForgedWeaponItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** A heavy melee weapon with a wind-up: hold use to raise it, release once it is charged to unleash its power. */
public abstract class ChargedMeleeItem extends CrownForgedWeaponItem {
    private final int chargeTicks;

    ChargedMeleeItem(CrownWeaponKind kind, double extraReach, int chargeTicks) {
        super(kind, extraReach);
        this.chargeTicks = chargeTicks;
    }

    abstract void unleash(ServerLevel level, ServerPlayer player);
    abstract int cooldown();

    /** Whether the charged move is there at all: Meltdown and Time Collapse need forgedWeaponsFullPower. */
    public boolean hasChargedMove() { return com.hooman.hypercrown.weapon.WeaponTuning.fullPower(); }

    public int chargeTicks() { return chargeTicks; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!hasChargedMove()) return InteractionResultHolder.pass(player.getItemInHand(hand));
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.SPEAR; }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!level.isClientSide && getUseDuration(stack, entity) - remaining == chargeTicks)
            level.playSound(null, entity.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1f, 0.7f);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (getUseDuration(stack, entity) - remaining < chargeTicks || !hasChargedMove()) return;
        if (entity instanceof ServerPlayer player && level instanceof ServerLevel server) {
            unleash(server, player);
            player.getCooldowns().addCooldown(this, cooldown());
            stack.hurtAndBreak(4, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
            player.swing(player.getUsedItemHand(), true);
        }
    }
}
