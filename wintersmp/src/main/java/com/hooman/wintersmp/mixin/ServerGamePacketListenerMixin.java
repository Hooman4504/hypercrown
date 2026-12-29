package com.hooman.wintersmp.mixin;

import com.hooman.wintersmp.combat.CombatLog;
import com.hooman.wintersmp.honored.DivineRules;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notes why a connection closed (a timeout, a kick...) for the combat log, before the player is logged out. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerMixin {
    @Shadow public ServerPlayer player;

    // Inject after vanilla dispatches to the server thread, before any slot write or item drop.
    @Inject(method="handleSetCreativeModeSlot", at=@At(value="INVOKE",
            target="Lnet/minecraft/server/level/ServerPlayerGameMode;isCreative()Z"), cancellable=true)
    private void wintersmp$creativeGem(ServerboundSetCreativeModeSlotPacket packet, CallbackInfo ci) {
        if(!DivineRules.creativeGem(player,packet.slotNum(),packet.itemStack())) {
            player.inventoryMenu.sendAllDataToRemote();
            ci.cancel();
        }
    }

    @Inject(method="handleContainerClose", at=@At("RETURN"))
    private void wintersmp$creativeClosed(ServerboundContainerClosePacket packet, CallbackInfo ci) {
        DivineRules.creativeClosed(player);
    }

    @Inject(method = "onDisconnect", at = @At("HEAD"))
    private void wintersmp$noteReason(DisconnectionDetails details, CallbackInfo ci) {
        CombatLog.reason(player, details.reason());
    }
}
