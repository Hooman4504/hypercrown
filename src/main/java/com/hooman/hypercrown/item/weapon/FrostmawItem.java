package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.entity.ThrownFrostmaw;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.item.CrownForgedWeaponItem;
import com.hooman.hypercrown.item.ForgedWeapon;
import com.hooman.hypercrown.weapon.FrostPowers;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A trident that takes every trident enchantment. Release to throw: a full-charge throw entombs what it hits. Sneak and
 * release to riptide, which needs no water and goes further in the rain; a riptide down into the ground during rain
 * sets off a ring of ice shards (see {@link FrostPowers}).
 */
public final class FrostmawItem extends TridentItem implements ForgedWeapon {
    private final CrownWeaponKind kind;

    public FrostmawItem(CrownWeaponKind kind) {
        super(CrownWeaponKind.properties().durability(DURABILITY).component(net.minecraft.core.component.DataComponents.TOOL, TridentItem.createToolProperties())
                .attributes(CrownForgedWeaponItem.attributes(kind, 0)));
        this.kind = kind;
    }

    @Override public CrownWeaponKind kind() { return kind; }

    /** Unlike a plain trident, nothing here needs water. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.getDamageValue() >= stack.getMaxDamage() - 1) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!level.isClientSide && getUseDuration(stack, entity) - remaining == WeaponTuning.FROST_FULL_CHARGE)
            level.playSound(null, entity.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.5f, 1.4f);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (!(entity instanceof Player player)) return;
        int charged = getUseDuration(stack, entity) - remaining;
        if (charged < 10 || stack.getDamageValue() >= stack.getMaxDamage() - 1) return;
        float enchanted = EnchantmentHelper.getTridentSpinAttackStrength(stack, player);
        player.awardStat(Stats.ITEM_USED.get(this));
        // The key rather than the crouching pose, which a riptide's spin replaces: riptides chain in the air.
        if (player.isShiftKeyDown()) riptide(stack, level, player, enchanted);
        else throwIt(stack, level, player, charged >= WeaponTuning.FROST_FULL_CHARGE);
    }

    private void throwIt(ItemStack stack, Level level, Player player, boolean fullCharge) {
        Holder<SoundEvent> sound = EnchantmentHelper.pickHighestLevel(stack, EnchantmentEffectComponents.TRIDENT_SOUND).orElse(SoundEvents.TRIDENT_THROW);
        if (level.isClientSide) return;
        stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
        ThrownFrostmaw thrown = new ThrownFrostmaw(level, player, stack, fullCharge);
        thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, 2.5f, 1f);
        if (player.hasInfiniteMaterials()) thrown.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        level.addFreshEntity(thrown);
        level.playSound(null, thrown, sound.value(), SoundSource.PLAYERS, 1f, 1f);
        if (fullCharge) player.getCooldowns().addCooldown(this, WeaponTuning.FROST_THROW_COOLDOWN);
        if (!player.hasInfiniteMaterials()) player.getInventory().removeItem(stack);
    }

    /** Runs on both sides, as vanilla's does, so the launch is felt at once. */
    private void riptide(ItemStack stack, Level level, Player player, float enchanted) {
        if (!level.isClientSide) stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
        float strength = FrostPowers.riptideStrength(player, enchanted);
        boolean storm = FrostPowers.stormy(level, player.blockPosition());
        float yaw = player.getYRot(), pitch = player.getXRot();
        Vec3 push = new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD) * Mth.cos(pitch * Mth.DEG_TO_RAD), -Mth.sin(pitch * Mth.DEG_TO_RAD),
                Mth.cos(yaw * Mth.DEG_TO_RAD) * Mth.cos(pitch * Mth.DEG_TO_RAD)).normalize().scale(strength);
        player.push(push.x, push.y, push.z);
        player.startAutoSpinAttack(storm ? WeaponTuning.RIPTIDE_RAIN_SPIN_TICKS : WeaponTuning.RIPTIDE_SPIN_TICKS, WeaponTuning.FROST_SPIN_DAMAGE, stack);
        if (player instanceof ServerPlayer server) FrostPowers.noteRiptide(server);
        if (player.onGround()) player.move(MoverType.SELF, new Vec3(0, 1.2, 0));
        Holder<SoundEvent> sound = EnchantmentHelper.pickHighestLevel(stack, EnchantmentEffectComponents.TRIDENT_SOUND).orElse(SoundEvents.TRIDENT_RIPTIDE_3);
        level.playSound(null, player, sound.value(), SoundSource.PLAYERS, 1f, 1f);
    }

    @Override public int getEnchantmentValue() { return ENCHANTABILITY; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        appendWeaponTooltip(tooltip);
    }
}
