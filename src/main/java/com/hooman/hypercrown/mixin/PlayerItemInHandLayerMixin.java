package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.item.weapon.HelioscopeItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Helioscope in use, or with its flare out, is put to the eye as the game's spyglass is: drawn at the head, by its model's "head" display,
 * instead of in the raised hand.
 */
@Mixin(PlayerItemInHandLayer.class)
public abstract class PlayerItemInHandLayerMixin {
    @Shadow
    private void renderArmWithSpyglass(LivingEntity entity, ItemStack stack, HumanoidArm arm, PoseStack pose, MultiBufferSource buffers, int light) {}

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void hypercrown$helioscopeAtTheEye(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm, PoseStack pose,
                                               MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (stack.getItem() instanceof HelioscopeItem && entity.swingTime == 0 && (entity.getUseItem() == stack
                || stack == entity.getMainHandItem() && com.hooman.hypercrown.client.fx.FlareState.flaring(entity))) {
            renderArmWithSpyglass(entity, stack, arm, pose, buffers, light);
            ci.cancel();
        }
    }
}
