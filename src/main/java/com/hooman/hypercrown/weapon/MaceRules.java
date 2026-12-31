package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.ability.CrownHelper;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * The most one mace smash takes from a fully armoured player ({@code maceSmashCap}, a share of their full health). A
 * smash's damage grows with the fall without end, and with Density and Breach killed from full health in full netherite
 * after some 5 blocks; now it takes nearly everything, but there is a moment to act.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class MaceRules {
    private MaceRules() {}

    /** After armour and enchantments, before absorption hearts (so those are extra). */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDamage(LivingDamageEvent.Pre event) {
        double share = HypercrownConfig.MACE_SMASH_CAP.get();
        if (share >= 1 || !(event.getEntity() instanceof Player player) || !smash(event.getSource()) || !fullyArmoured(player)) return;
        float most = (float) (player.getMaxHealth() * share);
        if (event.getNewDamage() > most) event.setNewDamage(most);
    }

    /** Whether this blow is a mace's smash. */
    private static boolean smash(DamageSource source) {
        return (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)) && source.getDirectEntity() instanceof LivingEntity attacker
                && attacker.getMainHandItem().getItem() instanceof MaceItem && MaceItem.canSmashAttack(attacker);
    }

    /** A piece of armour in all four places; a crown counts as the helmet, an elytra is no chestplate. */
    static boolean fullyArmoured(Player player) {
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack worn = player.getItemBySlot(slot);
            if (!(worn.getItem() instanceof ArmorItem) && !(slot == EquipmentSlot.HEAD && CrownHelper.isCrown(worn))) return false;
        }
        return true;
    }
}
