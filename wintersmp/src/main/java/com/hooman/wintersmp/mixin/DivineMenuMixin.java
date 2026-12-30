package com.hooman.wintersmp.mixin;

import com.hooman.wintersmp.honored.DivineRules;
import com.hooman.wintersmp.honored.ReliquaryItem;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BundleItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player may rearrange bound equipment within their inventory, never lend it or put it into a container. */
@Mixin(AbstractContainerMenu.class)
public abstract class DivineMenuMixin {
    @Inject(method="clicked", at=@At("HEAD"), cancellable=true)
    private void wintersmp$boundItems(int index,int button,ClickType type,Player player,CallbackInfo ci) {
        var menu=(AbstractContainerMenu)(Object)this;
        boolean carried=DivineRules.bound(menu.getCarried());
        var slot=index>=0 && index<menu.slots.size() ? menu.getSlot(index) : null;
        boolean target=slot!=null && DivineRules.bound(slot.getItem());
        boolean inventory=slot!=null && slot.container instanceof Inventory;
        boolean swap=type==ClickType.SWAP && (button==40 || button>=0 && button<9)
                && DivineRules.bound(player.getInventory().getItem(button));
        // The Honored One's gear may also go in and out of the Reliquary, and be put on with a shift-click.
        boolean vault=slot!=null && slot.container instanceof ReliquaryItem.Vault;
        boolean carriedHome=inventory || vault && DivineRules.gear(menu.getCarried());
        boolean quick=type==ClickType.QUICK_MOVE && target && DivineRules.gear(slot.getItem())
                && (vault || menu==player.inventoryMenu);
        boolean swapHome=inventory || vault && swap && DivineRules.gear(player.getInventory().getItem(button));
        // A bundle would hide it from every check.
        boolean bundle=slot!=null && (carried && slot.getItem().getItem() instanceof BundleItem
                || target && menu.getCarried().getItem() instanceof BundleItem);
        if (bundle || carried && (!carriedHome || type==ClickType.QUICK_CRAFT)
                || target && (type==ClickType.THROW || type==ClickType.QUICK_MOVE && !quick || type==ClickType.CLONE)
                || swap && !swapHome) ci.cancel();
    }
}
