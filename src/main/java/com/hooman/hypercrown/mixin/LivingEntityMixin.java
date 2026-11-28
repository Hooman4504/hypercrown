package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.ability.ShootingStar;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Shooting Star: its wearer glides as if they wore an elytra (without wearing one down, if they do), and while they
 * glide, its own flight takes the place of an elytra's physics ({@link ShootingStar#fly}), wherever the game moves them.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @WrapOperation(method = "updateFallFlying", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;canElytraFly(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean hypercrown$starGlides(ItemStack stack, LivingEntity entity, Operation<Boolean> original) {
        return ShootingStar.active(entity) || original.call(stack, entity);
    }

    @WrapOperation(method = "updateFallFlying", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;elytraFlightTick(Lnet/minecraft/world/entity/LivingEntity;I)Z"))
    private boolean hypercrown$starSparesElytra(ItemStack stack, LivingEntity entity, int ticks, Operation<Boolean> original) {
        return ShootingStar.active(entity) || original.call(stack, entity, ticks);
    }

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void hypercrown$starFlight(Vec3 travelVector, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.isControlledByLocalInstance() && (ShootingStar.fly(self) || com.hooman.hypercrown.ability.ZeroHook.pull(self))) ci.cancel();
    }

    /** Zero Hook's swing: after the tick's own movement, the chain keeps its wearer within its length of where it holds. */
    @Inject(method = "travel", at = @At("TAIL"))
    private void hypercrown$hookSwing(Vec3 travelVector, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.isControlledByLocalInstance()) com.hooman.hypercrown.ability.ZeroHook.swing(self);
    }
}
