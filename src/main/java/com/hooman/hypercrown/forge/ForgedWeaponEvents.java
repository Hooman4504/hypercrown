package com.hooman.hypercrown.forge;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.item.ForgedWeapon;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;

/** A forged weapon that is destroyed or left to despawn is gone for good, so the world is given the right to forge it again. */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class ForgedWeaponEvents {
    private ForgedWeaponEvents() {}

    @SubscribeEvent
    public static void onFished(net.neoforged.neoforge.event.entity.player.ItemFishedEvent event) {
        com.hooman.hypercrown.item.weapon.StarcasterItem.onFished(event);
    }

    @SubscribeEvent
    public static void onLevelSound(net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition event) {
        com.hooman.hypercrown.item.weapon.VoidReaperItem.onLevelSound(event);
    }

    /** With forgedWeaponsFullPower, a melee forged weapon hits as hard and as fast as it did before the balance pass. */
    @SubscribeEvent
    public static void onAttributes(net.neoforged.neoforge.event.ItemAttributeModifierEvent event) {
        if (!(event.getItemStack().getItem() instanceof ForgedWeapon weapon) || !com.hooman.hypercrown.weapon.WeaponTuning.fullPower()) return;
        CrownWeaponKind kind = weapon.kind();
        if (kind.fullBonusAttackDamage() == kind.bonusAttackDamage() && kind.fullAttackSpeed() == kind.attackSpeed()) return;
        event.replaceModifier(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(net.minecraft.world.item.Item.BASE_ATTACK_DAMAGE_ID,
                        kind.fullBonusAttackDamage() + net.minecraft.world.item.Tiers.NETHERITE.getAttackDamageBonus(),
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND);
        event.replaceModifier(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED,
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(net.minecraft.world.item.Item.BASE_ATTACK_SPEED_ID,
                        kind.fullAttackSpeed(), net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND);
    }

    @SubscribeEvent
    public static void onExpire(ItemExpireEvent event) {
        lost(event.getEntity().level(), event.getEntity().getItem());
    }

    /** Killed, as the void, an explosion or a cactus does it; picking up and unloading remove an item entity in other ways. */
    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof ItemEntity item && entity.getRemovalReason() == Entity.RemovalReason.KILLED)
            lost(event.getLevel(), item.getItem());
    }

    private static void lost(net.minecraft.world.level.Level level, ItemStack stack) {
        if (level instanceof ServerLevel server) NetheriteLimit.lost(server, stack);
        if (!(level instanceof ServerLevel server) || !(stack.getItem() instanceof ForgedWeapon weapon)) return;
        if (!ForgedWeaponRegistry.get(server.getServer()).release(weapon.kind())) return;
        HypercrownMod.LOGGER.info("The {} was destroyed and can be forged again", weapon.kind().kindName());
        server.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.weapon_released", weapon.kind().kindName()), false);
    }
}
