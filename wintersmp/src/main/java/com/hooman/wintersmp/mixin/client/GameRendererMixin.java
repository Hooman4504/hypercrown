package com.hooman.wintersmp.mixin.client;

import com.hooman.wintersmp.client.CameraLock;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Once the world and its outlines are drawn, {@link CameraLock} hides them if the camera has left the player. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V", shift = At.Shift.AFTER))
    private void wintersmp$lockCamera(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
        CameraLock.afterWorld();
    }
}
