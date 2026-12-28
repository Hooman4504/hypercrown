package com.hooman.wintersmp.honored;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.armortrim.*;
import net.minecraft.world.item.enchantment.Enchantments;
import java.util.List;

/** One permanent set, awarded only by the successful ceremony transition. */
final class DivineArmor {
    private DivineArmor() {}
    static final List<EquipmentSlot> SLOTS=List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET);

    static boolean hasRoom(ServerPlayer player) {
        long occupied=SLOTS.stream().filter(slot->!player.getItemBySlot(slot).isEmpty()).count();
        return player.getInventory().items.stream().filter(ItemStack::isEmpty).count()>=occupied+1;
    }

    static ItemStack piece(ServerPlayer player,EquipmentSlot slot) {
        var r=player.registryAccess();
        var result=new ItemStack(switch(slot) {
            case HEAD -> Items.NETHERITE_HELMET;
            case CHEST -> Items.NETHERITE_CHESTPLATE;
            case LEGS -> Items.NETHERITE_LEGGINGS;
            case FEET -> Items.NETHERITE_BOOTS;
            default -> throw new IllegalArgumentException("Invalid armor slot");
        });
        var pattern=slot==EquipmentSlot.CHEST || slot==EquipmentSlot.FEET ? TrimPatterns.SILENCE : TrimPatterns.FLOW;
        result.set(DataComponents.TRIM,new ArmorTrim(r.holderOrThrow(TrimMaterials.GOLD),r.holderOrThrow(pattern)));
        result.enchant(r.holderOrThrow(Enchantments.PROTECTION),4);
        result.enchant(r.holderOrThrow(Enchantments.UNBREAKING),3);
        result.enchant(r.holderOrThrow(Enchantments.MENDING),1);
        if(slot==EquipmentSlot.HEAD) {
            result.enchant(r.holderOrThrow(Enchantments.RESPIRATION),3);
            result.enchant(r.holderOrThrow(Enchantments.AQUA_AFFINITY),1);
        } else if(slot==EquipmentSlot.LEGS) result.enchant(r.holderOrThrow(Enchantments.SWIFT_SNEAK),3);
        else if(slot==EquipmentSlot.FEET) {
            result.enchant(r.holderOrThrow(Enchantments.FEATHER_FALLING),4);
            result.enchant(r.holderOrThrow(Enchantments.DEPTH_STRIDER),3);
            result.enchant(r.holderOrThrow(Enchantments.SOUL_SPEED),3);
        }
        return result;
    }

    static void equip(ServerPlayer player) {
        var inv=player.getInventory();
        for(var slot:SLOTS) {
            var old=player.getItemBySlot(slot);
            if(!old.isEmpty()) inv.setItem(inv.getFreeSlot(),old);
            player.setItemSlot(slot,piece(player,slot));
        }
    }
}
