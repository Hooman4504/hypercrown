package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.ban.BanEnforcer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A crafting grid's result (the inventory's and the crafting table's) can't be taken while it is banned from crafting
 * (see {@link BanEnforcer#mayCraft}). Taking it by a click, a shift-click or a drag all ask this first.
 */
@Mixin(ResultSlot.class)
public abstract class ResultSlotMixin extends Slot {
    private ResultSlotMixin(Container container, int slot, int x, int y) {
        super(container, slot, x, y);
    }

    @Override
    public boolean mayPickup(Player player) {
        return super.mayPickup(player) && BanEnforcer.mayCraft(player, getItem());
    }
}
