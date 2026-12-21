package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.client.TabletRadar;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A Tracker Tablet in the offhand is held up as a map is, with its radar on it ({@link TabletRadar#renderInHand}).
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Shadow
    protected abstract void renderOneHandedMap(PoseStack pose, MultiBufferSource buffers, int light, float equipped, HumanoidArm arm, float swing, ItemStack stack);

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void hypercrown$tabletAsMap(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack,
                                        float equipped, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (hand != InteractionHand.OFF_HAND || player.isScoping() || !stack.is(ModRegistries.TRACKER_TABLET.get())) return;
        pose.pushPose();
        renderOneHandedMap(pose, buffers, light, equipped, player.getMainArm().getOpposite(), swing, stack);
        pose.popPose();
        ci.cancel();
    }

    @Inject(method = "renderMap", at = @At("HEAD"), cancellable = true)
    private void hypercrown$radar(PoseStack pose, MultiBufferSource buffers, int light, ItemStack stack, CallbackInfo ci) {
        if (!stack.is(ModRegistries.TRACKER_TABLET.get())) return;
        pose.mulPose(Axis.YP.rotationDegrees(180.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(180.0F));
        pose.scale(0.38F, 0.38F, 0.38F);
        pose.translate(-0.5F, -0.5F, 0.0F);
        pose.scale(0.0078125F, 0.0078125F, 0.0078125F);
        TabletRadar.renderInHand(pose, buffers, light, stack);
        ci.cancel();
    }
}
