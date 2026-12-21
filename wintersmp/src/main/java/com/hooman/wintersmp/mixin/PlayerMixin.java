package com.hooman.wintersmp.mixin;

import com.hooman.wintersmp.combat.Combat;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An Elytra won't open in combat, on the server or (by the timer it was sent) on the client. */
@Mixin(Player.class)
public abstract class PlayerMixin {
    @Inject(method = "tryToStartFallFlying", at = @At("HEAD"), cancellable = true)
    private void wintersmp$noGlideInCombat(CallbackInfoReturnable<Boolean> cir) {
        if (Combat.inCombat((Player) (Object) this)) cir.setReturnValue(false);
    }
}
