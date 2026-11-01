package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.item.CrownForgedWeaponItem;
import com.hooman.hypercrown.weapon.Gust;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A war fan: quick in the hand and light on the feet. Use it to sweep a gust ahead of you. In the air, or sneaking, use
 * it to step off the wind itself, up to a few times before you must land. Falls are soft with it in hand.
 */
public final class GaleDancerItem extends CrownForgedWeaponItem {
    private static final String STEPS_USED = "hypercrown_air_steps";

    public GaleDancerItem(CrownWeaponKind kind) {
        super(kind, 0);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown() || !player.onGround()) {
            if (!airStep(level, player)) return InteractionResultHolder.fail(stack);
        } else if (level instanceof ServerLevel server && player instanceof ServerPlayer user) {
            Gust.sweep(server, user);
            player.getCooldowns().addCooldown(this, WeaponTuning.GUST_COOLDOWN);
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }
        player.swing(hand);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Runs on both sides, each counting for itself, so the step happens at once and the count stays honest. */
    private boolean airStep(Level level, Player player) {
        int used = player.getPersistentData().getInt(STEPS_USED);
        if (used >= WeaponTuning.AIR_STEPS) return false;
        player.getPersistentData().putInt(STEPS_USED, used + 1);
        Vec3 look = player.getLookAngle();
        player.setDeltaMovement(look.scale(WeaponTuning.AIR_STEP_SPEED).add(0, 0.25, 0));
        player.hurtMarked = true;
        player.resetFallDistance();
        player.getCooldowns().addCooldown(this, WeaponTuning.AIR_STEP_COOLDOWN);
        if (level instanceof ServerLevel server) {
            GemVisuals.send(server, GemVisuals.Kind.WEAPON, CatastropheGem.WIND_SAPPHIRE, player.position().add(0, 0.9, 0), look,
                    1.8f, WeaponTuning.MODE_AIR_STEP, 12, server.getRandom().nextLong(), 0, null);
            server.playSound(null, player.blockPosition(), SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 1f, 1.2f);
        }
        return true;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (entity.onGround() && entity.getPersistentData().contains(STEPS_USED)) entity.getPersistentData().remove(STEPS_USED);
    }
}
