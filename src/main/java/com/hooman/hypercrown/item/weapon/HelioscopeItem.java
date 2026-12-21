package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.item.ForgedWeapon;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.SolarRay;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * A spyglass that gathers sunlight. It stores sun while under open sky, then pours it out as a ray along the line of
 * sight for as long as it is held up and there is sun left. A lens has nothing to wear out, so the bar shows the sun.
 */
public final class HelioscopeItem extends Item implements ForgedWeapon {
    private static final int SUN_INTERVAL = 10, DRAIN_INTERVAL = 5;
    private final CrownWeaponKind kind;

    public HelioscopeItem(CrownWeaponKind kind) {
        super(CrownWeaponKind.properties().component(ModRegistries.SOLAR_CHARGE.get(), WeaponTuning.SUN_MAX));
        this.kind = kind;
    }

    @Override public CrownWeaponKind kind() { return kind; }

    public static int sun(ItemStack stack) {
        return stack.getOrDefault(ModRegistries.SOLAR_CHARGE.get(), 0);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (sun(stack) <= 0) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1f, 1.8f);
        return InteractionResultHolder.consume(stack);
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.SPYGLASS; }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!(level instanceof ServerLevel server) || !(entity instanceof ServerPlayer player)) return;
        // While a flare pours the light out, the held ray gives way to it; the glass stays at the eye.
        if (com.hooman.hypercrown.weapon.HelioFlare.active(player.getUUID())) {
            SolarRay.stop(server, player);
            return;
        }
        SolarRay.tick(server, player);
        if ((getUseDuration(stack, entity) - remaining) % DRAIN_INTERVAL != 0 || player.hasInfiniteMaterials()) return;
        int sun = Math.max(0, sun(stack) - DRAIN_INTERVAL);
        stack.set(ModRegistries.SOLAR_CHARGE.get(), sun);
        if (sun == 0) {
            player.stopUsingItem();
            player.getCooldowns().addCooldown(this, WeaponTuning.SUN_EMPTY_COOLDOWN);
            level.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1f, 1.4f);
        }
    }

    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int count) {
        if (entity.level() instanceof ServerLevel server && entity instanceof ServerPlayer player) SolarRay.stop(server, player);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof Player player) || player.tickCount % SUN_INTERVAL != 0) return;
        if (player.isUsingItem() && player.getUseItem() == stack) return;
        int sun = sun(stack);
        if (sun < WeaponTuning.SUN_MAX && SolarRay.sunlit(level, player))
            stack.set(ModRegistries.SOLAR_CHARGE.get(), Math.min(WeaponTuning.SUN_MAX, sun + WeaponTuning.SUN_RECHARGE));
    }

    @Override public boolean isBarVisible(ItemStack stack) { return sun(stack) < WeaponTuning.SUN_MAX; }
    @Override public int getBarWidth(ItemStack stack) { return Math.round(13f * sun(stack) / WeaponTuning.SUN_MAX); }
    @Override public int getBarColor(ItemStack stack) { return Mth.hsvToRgb(0.08f + 0.06f * sun(stack) / WeaponTuning.SUN_MAX, 0.85f, 1f); }

    /** Sunlight going in and out must not make the lens bob in the hand. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        appendWeaponTooltip(tooltip);
    }
}
