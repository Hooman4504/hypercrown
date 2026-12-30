package com.hooman.wintersmp.honored;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What the trials used to give for the gem given up. Nothing hands it out now; it stays for what it may yet become. */
public final class DivinityItem extends Item {
    public DivinityItem(Properties properties) { super(properties); }

    @Override public boolean canFitInsideContainerItems() { return false; }
}
