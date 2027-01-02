package com.hooman.wintersmp.mixin;

import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.StarterGems;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Winter replaces both the automatic offer and the server's screen response path.
@Mixin(value=StarterGems.class,remap=false)
abstract class StarterGemsMixin {
    @Inject(method="offer",at=@At("HEAD"),cancellable=true)
    private static void winterOffer(ServerPlayer p,CallbackInfo ci) {
        ci.cancel();
        if(StarterGems.owed(p)) p.displayClientMessage(Component.literal("The Crown hands out gems at spawn after the auction."),true);
    }

    @Inject(method="choose",at=@At("HEAD"),cancellable=true)
    private static void winterChoose(ServerPlayer p,int ordinal,CallbackInfoReturnable<CatastropheGem> ci) {
        ci.setReturnValue(null);
    }
}
