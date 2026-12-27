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
 * target. Slam it into any surface in reach to be thrown clear, as a wind charge would throw you; sneak to stay put.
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
        return super.getAttackDamageBonus(target, damage, source) * (float) WeaponTuning.pick(WeaponTuning.HAMMER_SMASH_SCALE, 1.0);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        // Read before the mace's own smash handling, which resets the fall.
        if (attacker instanceof ServerPlayer player && WeaponTuning.fullPower() && MaceItem.canSmashAttack(player))
            TectonicSlam.smash(player.serverLevel(), player, target, com.hooman.hypercrown.ability.ShootingStar.maceFall(player, player.fallDistance));
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        // Further when aimed down, for a slam on the way to the ground. The server reaches a little past the client, so
        // a slam the client saw never fails on a tick's difference in where the player is.
        double reach = (look.y < -0.7 ? WeaponTuning.SLAM_DOWN_REACH : WeaponTuning.SLAM_REACH) + (level.isClientSide ? 0 : 1);
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(reach)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) return InteractionResultHolder.pass(stack);
        // One launch each time off the ground: slams in the air after it still hit, but lift no one (slamming again and
        // again on the way down kept a wielder up for good).
        if (!player.isShiftKeyDown() && !LAUNCHED.contains(player)) {
            launch(player, look);
            if (!grounded(player)) LAUNCHED.add(player);
        }
        player.getCooldowns().addCooldown(this, WeaponTuning.SLAM_COOLDOWN);
        if (level instanceof ServerLevel server && player instanceof ServerPlayer user) {
            TectonicSlam.groundSlam(server, user, hit.getLocation());
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }
        player.swing(hand);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Players who have launched since they last stood on something (on each side, each its own player object). */
    private static final java.util.Set<Player> LAUNCHED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** On the ground, in water or lava, or on a ladder or vine: where a slam may lift them again. */
    static boolean grounded(Player player) {
        return player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable() || player.getAbilities().flying;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (entity instanceof Player player && grounded(player)) LAUNCHED.remove(player);
    }

    /** Whether {@code player} has used up their launch until they land (for tests). */
    public static boolean launched(Player player) {
        return LAUNCHED.contains(player);
    }

    /** Thrown up, and back from the blow as far as it was aimed sideways; runs on both sides so the jump is felt at once. */
    private static void launch(Player player, Vec3 look) {
        Vec3 away = new Vec3(-look.x, 0, -look.z).scale(WeaponTuning.SLAM_PUSH);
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
