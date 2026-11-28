package com.hooman.hypercrown.item;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Glaciate;
import com.hooman.hypercrown.crown.CrownTuning;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Glaciate's ice: a hammer, a spear or a shield ({@link Glaciate}). Made by the move only, used once, and only the one its
 * maker has out is real: any other melts away the moment it is in an inventory or on the ground.
 */
public class GlaciateItem extends Item {
    public final Glaciate.Form form;

    private GlaciateItem(Glaciate.Form form, Properties properties) {
        super(properties);
        this.form = form;
    }

    public static GlaciateItem create(Glaciate.Form form) {
        Properties props = new Properties().stacksTo(1).rarity(Rarity.RARE);
        ItemAttributeModifiers.Builder attributes = ItemAttributeModifiers.builder();
        switch (form) {
            case HAMMER -> {
                attributes.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID, CrownTuning.HAMMER_DAMAGE - 1,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
                attributes.add(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_ID, -3.4,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
            }
            case SPEAR -> {
                attributes.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID, CrownTuning.SPEAR_DAMAGE - 1,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
                attributes.add(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.6,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
                attributes.add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(HypercrownMod.id("ice_spear_reach"),
                        CrownTuning.SPEAR_REACH - 3, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
            }
            case SHIELD -> {}
        }
        return new GlaciateItem(form, props.attributes(attributes.build()));
    }

    // ------------------------------------------------------------------ the hammer and the spear

    @Override
    public float getAttackDamageBonus(Entity target, float damage, DamageSource source) {
        if (!(source.getEntity() instanceof ServerPlayer p) || !Glaciate.real(p, p.getMainHandItem())) return 0;
        return switch (form) {
            case HAMMER -> p.isFallFlying() ? 0 : (float) Glaciate.smashBonus(p.fallDistance);
            case SPEAR -> (float) Glaciate.spearBonus(Glaciate.toward(p, target));
            case SHIELD -> 0;
        };
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer p) || !Glaciate.real(p, stack) || form == Glaciate.Form.SHIELD) return false;
        if (form == Glaciate.Form.HAMMER) {
            // As a mace's smash: their fall is spent on the blow, and they stop dropping.
            if (p.fallDistance > 1.5f && !p.isFallFlying()) {
                p.resetFallDistance();
                p.setDeltaMovement(p.getDeltaMovement().with(net.minecraft.core.Direction.Axis.Y, 0.01));
                p.connection.send(new ClientboundSetEntityMotionPacket(p));
            }
            Glaciate.shockwave(p, target.position());
        }
        Glaciate.spend(p);
        return true;
    }

    /** The hammer, used: slammed into the ground at their feet, for the shockwave at once. The spear: held out, as a lance. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (form == Glaciate.Form.SPEAR && hand == InteractionHand.MAIN_HAND) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        if (form != Glaciate.Form.HAMMER) return InteractionResultHolder.pass(stack);
        if (player instanceof ServerPlayer p) {
            if (!Glaciate.real(p, stack)) return InteractionResultHolder.fail(stack);
            Glaciate.shockwave(p, ground(p));
            Glaciate.spend(p);
        }
        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return form == Glaciate.Form.SPEAR ? 72000 : 0;
    }

    @Override
    public net.minecraft.world.item.UseAnim getUseAnimation(ItemStack stack) {
        return net.minecraft.world.item.UseAnim.NONE; // the arm pose is the client's (client.weapon.IceSpearPose)
    }

    /** Held out, each tick: the first thing ahead they are closing on fast enough is struck. */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (form == Glaciate.Form.SPEAR && entity instanceof ServerPlayer p && Glaciate.real(p, stack)) Glaciate.brace(p);
    }

    /** The ground under them: where they stand, or the top of the first block within 4 below. */
    private static Vec3 ground(ServerPlayer p) {
        BlockPos.MutableBlockPos at = p.blockPosition().mutable();
        for (int i = 0; i < 5; i++, at.move(0, -1, 0)) {
            var shape = p.level().getBlockState(at).getCollisionShape(p.level(), at);
            if (!shape.isEmpty()) return new Vec3(p.getX(), at.getY() + shape.max(net.minecraft.core.Direction.Axis.Y), p.getZ());
        }
        return p.position();
    }

    // ------------------------------------------------------------------ only the real one lasts

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (entity instanceof ServerPlayer p) Glaciate.check(p, stack);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide) entity.discard();
        return true;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) { return false; }

    @Override
    public boolean isRepairable(ItemStack stack) { return false; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.hypercrown.ice_" + form.key() + ".desc").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.hypercrown.glaciate.once").withStyle(ChatFormatting.GRAY));
    }
}
