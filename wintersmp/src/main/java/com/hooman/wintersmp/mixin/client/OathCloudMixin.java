package com.hooman.wintersmp.mixin.client;

import com.hooman.wintersmp.client.DivineEffects;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class OathCloudMixin {
    // Skip only this frame's cloud pass. The player's settings never change.
    @Inject(method="renderClouds", at=@At("HEAD"), cancellable=true)
    private void wintersmp$hideCloudsDuringOath(CallbackInfo ci) {
        if(DivineEffects.goldenSkyActive()) ci.cancel();
    }
}
