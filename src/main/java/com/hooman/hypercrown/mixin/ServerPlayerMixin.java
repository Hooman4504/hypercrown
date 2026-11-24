package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.ability.Shadowstalk;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A player in the shadows (Shadowstalk) is not sent to anyone else's game at all, as a spectator isn't: not drawn, no
 * name, no hitbox, nothing for a minimap or a modified client to find. Players in spectator mode still see them.
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
    private void hypercrown$hideInShadows(ServerPlayer viewer, CallbackInfoReturnable<Boolean> cir) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (viewer != self && !viewer.isSpectator() && Shadowstalk.phased(self)) cir.setReturnValue(false);
    }
}
