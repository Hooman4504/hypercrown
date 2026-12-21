package com.hooman.wintersmp.mixin.client;

import com.hooman.wintersmp.network.LeavingPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Leaving a world on purpose (the Disconnect button, or closing the game, which leaves first) tells the server, for the
 * combat log, before the connection closes.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V", at = @At("HEAD"))
    private void wintersmp$sayLeaving(Screen next, boolean keepResourcePacks, CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.getConnection() == null || mc.player == null || mc.isLocalServer()) return;
        try {
            if (mc.getConnection().hasChannel(LeavingPayload.TYPE)) PacketDistributor.sendToServer(new LeavingPayload());
        } catch (RuntimeException ignored) {
            // the connection may already be closing
        }
    }
}
