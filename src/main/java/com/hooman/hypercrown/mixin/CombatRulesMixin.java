package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A mace's Breach cuts through armour only when it smashes ({@code breachOnlyOnSmash}). Otherwise a sword swapped for a
 * Breach mace on the tick it hits had the sword's speed and damage and Breach besides, on every blow, a named mace's
 * smash cooldown or not. The smash's own rules (a named mace's cooldown, a shooting star's dive) hold here too.
 */
@Mixin(CombatRules.class)
public abstract class CombatRulesMixin {
    @WrapOperation(method = "getDamageAfterAbsorb", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;modifyArmorEffectiveness(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private static float hypercrown$breachOnSmashes(ServerLevel level, ItemStack weapon, Entity target, DamageSource source, float armour,
                                                    Operation<Float> original) {
        if (weapon.getItem() instanceof MaceItem && source.getDirectEntity() instanceof LivingEntity attacker
                && HypercrownConfig.BREACH_ONLY_ON_SMASH.get() && !MaceItem.canSmashAttack(attacker)) return armour;
        return original.call(level, weapon, target, source, armour);
    }
}
