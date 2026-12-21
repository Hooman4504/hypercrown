package com.hooman.wintersmp.mixin;

import com.hooman.wintersmp.combat.Lunge;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla Backport runs a spear jab's after-effects (the Lunge: a dash, hunger, wear) here, on the server. Asks
 * {@link Lunge} first. Without Vanilla Backport there is nothing to change and this does nothing.
 */
@Pseudo
@Mixin(targets = "com.blackgear.vanillabackport.common.registries.enchantment.EnchantmentUtils", remap = false)
public abstract class LungeMixin {
    @Inject(method = "doPostPiercingAttackEffects", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void wintersmp$lungeCooldown(ServerLevel level, LivingEntity entity, CallbackInfo ci) {
        if (Lunge.blockAfterJab(entity)) ci.cancel();
    }
}
