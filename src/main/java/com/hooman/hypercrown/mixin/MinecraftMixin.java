package com.hooman.hypercrown.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Guiding Light on its wearer's own client: a swing that would miss (at the air, or at a block) is turned into an attack
 * on the creature the light picks ({@code client.GuidingLightClient}), sent to the server as an ordinary attack.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Shadow protected int missTime;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void hypercrown$guidedSwing(CallbackInfoReturnable<Boolean> cir) {
        if (missTime > 0) return;
        if (com.hooman.hypercrown.client.GuidingLightClient.guide((Minecraft) (Object) this)) cir.setReturnValue(false);
    }
}
