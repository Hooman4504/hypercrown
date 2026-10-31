package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.entity.SingularityMissile;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.item.ForgedWeapon;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** A shoulder-fired launcher. Each Ender Pearl becomes a missile, and each missile a black hole. */
public final class EventHorizonItem extends Item implements ForgedWeapon {
    private final CrownWeaponKind kind;

    public EventHorizonItem(CrownWeaponKind kind) {
        super(CrownWeaponKind.properties().durability(DURABILITY));
        this.kind = kind;
    }

    @Override public CrownWeaponKind kind() { return kind; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.hasInfiniteMaterials() && !player.getInventory().contains(Items.ENDER_PEARL.getDefaultInstance())) {
            level.playSound(null, player.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.8f, 0.8f);
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            if (!player.hasInfiniteMaterials()) {
                int slot = player.getInventory().findSlotMatchingItem(Items.ENDER_PEARL.getDefaultInstance());
                if (slot >= 0) player.getInventory().removeItem(slot, 1);
            }
            SingularityMissile missile = new SingularityMissile(level, player);
            missile.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, (float) WeaponTuning.ROCKET_SPEED, 0);
            level.addFreshEntity(missile);
            player.getCooldowns().addCooldown(this, WeaponTuning.HORIZON_COOLDOWN);
            stack.hurtAndBreak(4, player, LivingEntity.getSlotForHand(hand));
            player.push(-player.getLookAngle().x * 0.4, 0.05, -player.getLookAngle().z * 0.4);
            player.hurtMarked = true;
            level.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 2f, 0.5f);
            level.playSound(null, player.blockPosition(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 1f, 0.6f);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override public int getEnchantmentValue() { return ENCHANTABILITY; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        appendWeaponTooltip(tooltip);
    }
}
