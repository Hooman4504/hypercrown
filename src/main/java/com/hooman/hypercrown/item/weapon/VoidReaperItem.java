package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.gem.RiftProfile;
import com.hooman.hypercrown.gem.VoidRift;
import com.hooman.hypercrown.item.CrownForgedWeaponItem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A scythe. Use it to hone the edge until it cuts more than air: for a while, each swing tears a small, fast rift in the
 * direction it was aimed. They wound and drag like the Void Emerald's, but leave the ground alone.
 */
public final class VoidReaperItem extends CrownForgedWeaponItem {
    /** Slashes alternate between rising and falling, this many radians off level. */
    private static final double SLASH_ROLL = Math.toRadians(25);
    private static final Map<UUID, Long> NEXT_SLASH = new HashMap<>();
    private static final Map<UUID, Boolean> RISING = new HashMap<>();

    public VoidReaperItem(CrownWeaponKind kind) {
        super(kind, 2);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            stack.set(ModRegistries.SHARPENED_UNTIL.get(), level.getGameTime() + WeaponTuning.SHARPEN_TICKS);
            player.getCooldowns().addCooldown(this, WeaponTuning.SHARPEN_COOLDOWN);
            level.playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 1.2f, 0.7f);
            level.playSound(null, player.blockPosition(), SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.PLAYERS, 1.5f, 0.6f);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        Long until = stack.get(ModRegistries.SHARPENED_UNTIL.get());
        if (until != null && !level.isClientSide && level.getGameTime() >= until) {
            stack.remove(ModRegistries.SHARPENED_UNTIL.get());
            level.playSound(null, entity.blockPosition(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.4f, 1.6f);
        }
    }

    /** Sharpened, it shimmers. */
    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(ModRegistries.SHARPENED_UNTIL.get()) || super.isFoil(stack);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }

    @Override
    public void onSwing(ServerPlayer player, ItemStack stack) {
        if (!stack.has(ModRegistries.SHARPENED_UNTIL.get())) return;
        long now = player.level().getGameTime();
        if (now < NEXT_SLASH.getOrDefault(player.getUUID(), 0L)) return;
        NEXT_SLASH.put(player.getUUID(), now + (long) player.getCurrentItemAttackStrengthDelay() - 2);
        boolean rising = !RISING.getOrDefault(player.getUUID(), false);
        RISING.put(player.getUUID(), rising);
        VoidRift.launch(player.serverLevel(), player, player.getEyePosition().add(0, -0.1, 0), player.getLookAngle(),
                HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get(), 0, RiftProfile.SLASH, rising ? SLASH_ROLL : -SLASH_ROLL);
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.3f, 0.6f);
        player.level().playSound(null, player.blockPosition(), SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 1.2f, 0.7f);
    }
}
