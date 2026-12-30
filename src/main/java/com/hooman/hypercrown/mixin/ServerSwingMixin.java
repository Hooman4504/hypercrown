package com.hooman.hypercrown.mixin;

import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player's swing, hit or miss, for the fight report: a swing with no attack with it is a miss. (TAIL is reached on
 * the server thread only: on the network thread the handler bounces itself over first.)
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerSwingMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handleAnimate", at = @At("TAIL"))
    private void hypercrown$swing(ServerboundSwingPacket packet, CallbackInfo ci) {
        com.hooman.hypercrown.bot.FightTracker.swing(player);
    }
}
