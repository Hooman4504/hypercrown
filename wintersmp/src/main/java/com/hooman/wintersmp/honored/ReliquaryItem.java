package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.WinterRegistries;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import java.util.*;

/** The item opens a single server inventory. A copied key never contains a copy of its loot. */
public final class ReliquaryItem extends Item {
    public ReliquaryItem(Properties props) { super(props); }

    static final class Vault extends SimpleContainer {
        final DivineData data;

        Vault(DivineData data) {
            super(27);
            this.data=data;
            addListener(container->data.setDirty());
        }

        @Override public boolean stillValid(Player player) {
            return data.vault==this && data.phase==DivineData.Phase.HUNT && data.host(player.getUUID())
                    && player.isAlive() && !player.isSpectator();
        }

        @Override public boolean canPlaceItem(int slot,ItemStack item) { return !DivineRules.bound(item); }
    }

    static ItemStack key(DivineData.Entry entry) {
        var stack=Trials.mark(new ItemStack(WinterRegistries.RELIQUARY.get()),entry);
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
        return DivineKit.name(stack,"The Solar Reliquary",DyeColor.YELLOW);
    }

    @Override public boolean canFitInsideContainerItems() { return false; }
    @Override public boolean onDroppedByPlayer(ItemStack stack, Player player) { return DivineRules.preventDrop(player); }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        ItemStack stack=player.getItemInHand(hand);
        if(player instanceof ServerPlayer p) {
            var d=DivineData.get(p.server);
            var vault=d.vault;
            if(vault==null || !vault.stillValid(p) || !Trials.belongs(stack,d.quests.get(p.getUUID()))
                    || p.containerMenu!=p.inventoryMenu || stack.getCount()!=1)
                return InteractionResultHolder.fail(stack);
            p.openMenu(new SimpleMenuProvider((id,inventory,owner)->ChestMenu.threeRows(id,inventory,vault),
                    Component.literal("The Solar Reliquary")));
            level.playSound(null,p.blockPosition(),SoundEvents.SHULKER_BOX_OPEN,SoundSource.PLAYERS,.7f,1.1f);
            p.serverLevel().sendParticles(ParticleTypes.END_ROD,p.getX(),p.getY()+1,p.getZ(),22,.42,.34,.42,.045);
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.literal("Use to open  •  Bound to the Honored One").withColor(0xffcc55));
        lines.add(Component.literal("The remaining supplies follow Divinitas.").withColor(0xe6d3aa));
    }

    static void reconcile(ServerPlayer p,DivineData d,boolean recover) {
        var id=p.getUUID();
        var q=d.phase==DivineData.Phase.HUNT && d.host(id) && d.vault!=null?d.quests.get(id):null;
        var inv=p.getInventory();
        var cursor=p.containerMenu.getCarried();
        boolean found=false;
        if(cursor.getItem() instanceof ReliquaryItem) {
            found=Trials.belongs(cursor,q);
            if(!found) p.containerMenu.setCarried(ItemStack.EMPTY);
            else if(cursor.getCount()!=1) p.containerMenu.setCarried(key(q));
        }
        for(int i=0;i<inv.getContainerSize();i++) {
            var item=inv.getItem(i);
            if(!(item.getItem() instanceof ReliquaryItem)) continue;
            if(found || !Trials.belongs(item,q)) inv.setItem(i,ItemStack.EMPTY);
            else {
                found=true;
                if(item.getCount()!=1) inv.setItem(i,key(q));
            }
        }
        var chest=p.getEnderChestInventory();
        for(int i=0;i<chest.getContainerSize();i++)
            if(chest.getItem(i).getItem() instanceof ReliquaryItem) chest.setItem(i,ItemStack.EMPTY);
        if(q!=null && !found && (recover || d.pendingKey)) {
            int free=inv.getFreeSlot();
            if(free>=0) inv.setItem(free,key(q));
            d.pendingKey=free<0;
        } else if(found) d.pendingKey=false;

        var pending=d.leftovers.get(id);
        if(pending==null || !p.isAlive()) return;
        var it=pending.iterator();
        while(it.hasNext()) {
            var stack=it.next();
            // add() may discard overflow in creative mode. Only hand it one fitting stack.
            int slot=inv.getFreeSlot();
            if(slot<0) break;
            inv.setItem(slot,stack);
            it.remove();
            d.setDirty();
        }
        if(pending.isEmpty()) d.leftovers.remove(id);
    }

    static void retire(DivineData d) {
        if(d.vault==null) return;
        var vault=d.vault;
        d.vault=null;
        d.pendingKey=false;
        for(int i=0;i<vault.getContainerSize();i++) {
            var stack=vault.removeItemNoUpdate(i);
            if(!stack.isEmpty()) d.leftovers.computeIfAbsent(d.chosen,ignored->new ArrayList<>()).add(stack);
        }
        d.setDirty();
    }

    static void save(DivineData d,CompoundTag tag,HolderLookup.Provider registry) {
        if(d.vault!=null) {
            var slots=new CompoundTag();
            for(int i=0;i<27;i++) {
                ItemStack item=d.vault.getItem(i);
                if(!item.isEmpty()) slots.put(Integer.toString(i),item.save(registry));
            }
            tag.put("reliquary",slots);
        }
        var pending=new CompoundTag();
        d.leftovers.forEach((id,items)->{
            ListTag list=new ListTag();
            for(var item:items) if(!item.isEmpty()) list.add(item.save(registry));
            pending.put(id.toString(),list);
        });
        tag.put("leftovers",pending);
    }

    static void load(DivineData d,CompoundTag tag,HolderLookup.Provider registry) {
        if(tag.contains("reliquary")) {
            d.vault=new Vault(d);
            var slots=tag.getCompound("reliquary");
            for(int i=0;i<27;i++) {
                String key=Integer.toString(i);
                if(slots.contains(key)) d.vault.setItem(i,ItemStack.parseOptional(registry,slots.getCompound(key)));
            }
        }
        var pending=tag.getCompound("leftovers");
        for(var id:pending.getAllKeys()) {
            List<ItemStack> items=new ArrayList<>();
            for(var row:pending.getList(id,Tag.TAG_COMPOUND))
                ItemStack.parse(registry,row).ifPresent(items::add);
            if(!items.isEmpty()) d.leftovers.put(UUID.fromString(id),items);
        }
    }
}
