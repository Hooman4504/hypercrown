package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.forge.NetheriteLimit;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The smithing table and uniqueNetheriteArmor: one of each netherite piece per world (see {@link NetheriteLimit}). */
@Mixin(SmithingMenu.class)
public abstract class SmithingMenuMixin extends ItemCombinerMenu {
    private SmithingMenuMixin(MenuType<?> type, int id, Inventory inventory, ContainerLevelAccess access) {
        super(type, id, inventory, access);
    }

    /** The result is marked as it is made, so a shift-click (which moves a copy) carries the mark too. */
    @Inject(method = "createResult", at = @At("TAIL"))
    private void hypercrown$markPiece(CallbackInfo ci) {
        NetheriteLimit.mark(inputSlots.getItem(1), resultSlots.getItem(0));
    }

    @Inject(method = "mayPickup", at = @At("RETURN"), cancellable = true)
    private void hypercrown$oneOfEach(Player player, boolean hasStack, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !NetheriteLimit.mayTake(player, inputSlots.getItem(1), resultSlots.getItem(0))) cir.setReturnValue(false);
    }

    /** Before the inputs are used up, so the base is still there to tell an upgrade from a trim. */
    @Inject(method = "onTake", at = @At("HEAD"))
    private void hypercrown$recordPiece(Player player, ItemStack stack, CallbackInfo ci) {
        NetheriteLimit.taken(player, inputSlots.getItem(1), stack);
    }
}
