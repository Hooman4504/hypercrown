package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.ability.ShootingStar;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Shooting Star: a jump in the air starts gliding for its wearer, elytra or not (the client asks first, then the server). */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;canElytraFly(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean hypercrown$starTakesOff(ItemStack stack, LivingEntity entity, Operation<Boolean> original) {
        return ShootingStar.active(entity) || original.call(stack, entity);
    }

    /** Glaciate's ice spear held out doesn't slow them as using an item does, nor stop them sprinting: it is for charging. */
    @WrapOperation(method = {"aiStep", "canStartSprinting"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean hypercrown$spearRuns(LocalPlayer player, Operation<Boolean> original) {
        return original.call(player) && !(player.getUseItem().getItem() instanceof com.hooman.hypercrown.item.GlaciateItem);
    }
}
