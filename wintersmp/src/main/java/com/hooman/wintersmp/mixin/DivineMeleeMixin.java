package com.hooman.wintersmp.mixin;

import com.hooman.wintersmp.honored.DivinePassives;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Limit reversal to melee. Vanilla sends the victim's velocity packet before Player.attack returns. */
@Mixin(Player.class)
public abstract class DivineMeleeMixin {
    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean wintersmp$direct(Entity target, DamageSource source, float amount, Operation<Boolean> hurt) {
        return DivinePassives.melee((Player) (Object) this, target, () -> hurt.call(target, source, amount));
    }

    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean wintersmp$sweep(LivingEntity target, DamageSource source, float amount, Operation<Boolean> hurt) {
        return DivinePassives.melee((Player) (Object) this, target, () -> hurt.call(target, source, amount));
    }

    // Sprint, Knockback enchantment and sweep impulses are applied separately from hurt().
    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V"))
    private void wintersmp$extraImpulse(LivingEntity target, double strength, double x, double z, Operation<Void> apply) {
        boolean reverse = DivinePassives.active((Player) (Object) this);
        apply.call(target, strength, reverse ? -x : x, reverse ? -z : z);
    }
}
