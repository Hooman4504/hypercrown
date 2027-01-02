package com.hooman.wintersmp.honored;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.armortrim.*;
import net.minecraft.world.item.component.ItemContainerContents;

/** A single stock of supplies per seal. The item and legacy command share this menu. */
final class CrimsonVault extends SimpleContainer {
    private final Aratix relic;
    CrimsonVault(Aratix relic) {
        super(27);
        this.relic=relic;
        addListener(c->relic.setDirty());
    }

    void fill(ServerPlayer p) {
        DivineKit.fill(p,this);
        for(int i=0;i<getContainerSize();i++) {
            ItemStack item=getItem(i);
            style(p,item);
            var contents=item.get(DataComponents.CONTAINER);
            if(contents!=null) {
                var copy=contents.stream().map(ItemStack::copy).toList();
                copy.forEach(stack->style(p,stack));
                item.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(copy));
            }
        }
    }

    private static void style(ServerPlayer p,ItemStack item) {
        if(item.isEmpty()) return;
        var trim=item.get(DataComponents.TRIM);
        if(trim!=null) item.set(DataComponents.TRIM,new ArmorTrim(
                p.registryAccess().holderOrThrow(TrimMaterials.REDSTONE),trim.pattern()));
        var title=item.get(DataComponents.CUSTOM_NAME);
        if(title==null) return;
        String name=title.getString();
        if(item.is(Items.NETHERITE_HELMET)) name="Crown of Thorns";
        else if(item.is(Items.NETHERITE_CHESTPLATE)) name="Heart of the Forsaken";
        else if(item.is(Items.NETHERITE_LEGGINGS)) name="Crimson Vow";
        else if(item.is(Items.NETHERITE_BOOTS)) name="Ashwalkers";
        else if(item.is(Items.NETHERITE_SWORD)) name="Blood Oath";
        else if(item.is(Items.NETHERITE_AXE)) name="Kingsbane";
        DivineKit.name(item,name,DyeColor.RED);
    }

    @Override public boolean stillValid(Player p) {
        return p instanceof ServerPlayer sp && relic.vault==this && relic.carrying(sp);
    }
    @Override public boolean canPlaceItem(int index,ItemStack item) {return false;}

    void open(ServerPlayer p) {
        p.openMenu(new SimpleMenuProvider((id,inv,player)->
            new ChestMenu(MenuType.GENERIC_9x3,id,inv,this,3) {
                @Override protected Slot addSlot(Slot slot) {
                    if(slot.container instanceof CrimsonVault)
                        return super.addSlot(new Slot(slot.container,slot.getContainerSlot(),slot.x,slot.y) {
                            @Override public boolean mayPlace(ItemStack item) {return false;}
                        });
                    return super.addSlot(slot);
                }
                @Override public ItemStack quickMoveStack(Player who,int index) {
                    return index>=27?ItemStack.EMPTY:super.quickMoveStack(who,index);
                }
            },Component.literal("Crimson Reliquary").withColor(0xc42248)));
    }

    CompoundTag save(HolderLookup.Provider reg) {
        var tag=new CompoundTag();
        for(int i=0;i<27;i++) if(!getItem(i).isEmpty()) tag.put(""+i,getItem(i).save(reg));
        return tag;
    }
    void load(CompoundTag tag,HolderLookup.Provider reg) {
        for(int i=0;i<27;i++) if(tag.contains(""+i)) setItem(i,ItemStack.parseOptional(reg,tag.getCompound(""+i)));
    }
}
