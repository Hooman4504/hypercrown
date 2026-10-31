package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.item.CrownForgedWeaponItem;
import com.hooman.hypercrown.item.ForgedWeapon;
import com.hooman.hypercrown.weapon.TectonicSlam;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A mace grown into a war hammer. A falling smash hits far harder than a mace's, and quakes the ground around the
 * target. Slam it into any surface in reach to be thrown clear, as a wind charge would throw you.
 */
public final class TectonicBreakerItem extends MaceItem implements ForgedWeapon {
    private final CrownWeaponKind kind;

    public TectonicBreakerItem(CrownWeaponKind kind) {
        super(CrownWeaponKind.properties().durability(DURABILITY).component(DataComponents.TOOL, MaceItem.createToolProperties())
                .attributes(CrownForgedWeaponItem.attributes(kind, 0)));
        this.kind = kind;
    }

    @Override public CrownWeaponKind kind() { return kind; }

    @Override
    public float getAttackDamageBonus(Entity target, float damage, DamageSource source) {
        return super.getAttackDamageBonus(target, damage, source) * WeaponTuning.HAMMER_SMASH_SCALE;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        // Read before the mace's own smash handling, which resets the fall.
        if (attacker instanceof ServerPlayer player && MaceItem.canSmashAttack(player))
            TectonicSlam.smash(player.serverLevel(), player, target, player.fallDistance);
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Vec3 eye = player.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(WeaponTuning.SLAM_REACH)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) return InteractionResultHolder.pass(stack);
        launch(player, hit.getLocation());
        player.getCooldowns().addCooldown(this, WeaponTuning.SLAM_COOLDOWN);
        if (level instanceof ServerLevel server && player instanceof ServerPlayer user) {
            TectonicSlam.groundSlam(server, user, hit.getLocation());
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }
        player.swing(hand);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Thrown up and away from where the hammer struck; runs on both sides so the jump is felt at once. */
    private static void launch(Player player, Vec3 struck) {
        Vec3 away = player.position().subtract(struck);
        away = away.horizontalDistanceSqr() < 0.01 ? Vec3.ZERO : new Vec3(away.x, 0, away.z).normalize().scale(WeaponTuning.SLAM_PUSH);
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x + away.x, Math.max(motion.y, 0) + WeaponTuning.SLAM_LIFT, motion.z + away.z);
        player.hurtMarked = true;
        player.resetFallDistance();
        // As with a wind charge, falling back to where you started costs nothing.
        player.currentImpulseImpactPos = player.position();
        player.setIgnoreFallDamageFromCurrentImpulse(true);
    }

    @Override public int getEnchantmentValue() { return ENCHANTABILITY; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        appendWeaponTooltip(tooltip);
    }
}
