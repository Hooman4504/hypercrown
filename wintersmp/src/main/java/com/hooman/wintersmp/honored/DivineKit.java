package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.name.NameStyle;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

/** Only the successful awakening builds a kit. Opening a case never calls this factory. */
final class DivineKit {
    private DivineKit() {}

    static ItemStack name(ItemStack stack,String text,DyeColor color) {
        stack.set(DataComponents.CUSTOM_NAME,Component.literal(text));
        stack.set(ModRegistries.NAME_STYLE.get(),new NameStyle(NameStyle.neon(color)));
        return stack;
    }

    private static ItemStack sword(ServerPlayer player) {
        var r=player.registryAccess();
        var sword=new ItemStack(Items.NETHERITE_SWORD);
        sword.enchant(r.holderOrThrow(Enchantments.SHARPNESS),5);
        sword.enchant(r.holderOrThrow(Enchantments.SWEEPING_EDGE),3);
        sword.enchant(r.holderOrThrow(Enchantments.FIRE_ASPECT),2);
        sword.enchant(r.holderOrThrow(Enchantments.LOOTING),3);
        sword.enchant(r.holderOrThrow(Enchantments.MENDING),1);
        sword.enchant(r.holderOrThrow(Enchantments.UNBREAKING),3);
        return name(sword,"Heaven’s Mandate",DyeColor.ORANGE);
    }

    private static ItemStack box(Item item,String label,DyeColor color,List<ItemStack> supplies) {
        var box=name(new ItemStack(item),label,color);
        box.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(supplies));
        return box;
    }

    private static void row(List<ItemStack> items,Item item,int stacks,int count) {
        for(int i=0;i<stacks;i++) items.add(new ItemStack(item,count));
    }

    private static void brew(List<ItemStack> items,Holder<Potion> effect,int count) {
        for(int i=0;i<count;i++) items.add(PotionContents.createItemStack(Items.SPLASH_POTION,effect));
    }

    private static ItemStack durable(ServerPlayer p,Item item) {
        var stack=new ItemStack(item);
        stack.enchant(p.registryAccess().holderOrThrow(Enchantments.UNBREAKING),3);
        stack.enchant(p.registryAccess().holderOrThrow(Enchantments.MENDING),1);
        return stack;
    }

    private static ItemStack shield(ServerPlayer p) {
        var shield=durable(p,Items.SHIELD);
        var r=p.registryAccess();
        shield.set(DataComponents.BASE_COLOR,DyeColor.BLACK);
        shield.set(DataComponents.BANNER_PATTERNS,new BannerPatternLayers.Builder()
                .add(r.holderOrThrow(BannerPatterns.STRIPE_CENTER),DyeColor.YELLOW)
                .add(r.holderOrThrow(BannerPatterns.RHOMBUS_MIDDLE),DyeColor.YELLOW)
                .add(r.holderOrThrow(BannerPatterns.CIRCLE_MIDDLE),DyeColor.BLACK)
                .add(r.holderOrThrow(BannerPatterns.FLOWER),DyeColor.WHITE)
                .add(r.holderOrThrow(BannerPatterns.BORDER),DyeColor.YELLOW).build());
        return name(shield,"Eclipse of Heaven",DyeColor.YELLOW);
    }

    private static final String OWNER="WinterPersonalGear";

    // Seed the first loadout only. Reserve boxes stay full, with no spare cooldown-bypass maces.
    private static void unpack(SimpleContainer vault,int box,net.minecraft.world.entity.player.Inventory inv,int... pairs) {
        var stack=vault.getItem(box);
        var contents=net.minecraft.core.NonNullList.withSize(27,ItemStack.EMPTY);
        stack.get(DataComponents.CONTAINER).copyInto(contents);
        for(int i=0;i<pairs.length;i+=2) {
            var item=contents.get(pairs[i]).copy();
            if(item.is(Items.MACE)) contents.set(pairs[i],new ItemStack(i==0?Items.COBWEB:Items.WIND_CHARGE,64));
            inv.setItem(pairs[i+1],item);
        }
        stack.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(contents));
        vault.setChanged();
    }

    static void equip(ServerPlayer p,DivineData d,int gemSlot,ItemStack key) {
        equip(p,d,p.getInventory().removeItemNoUpdate(gemSlot),key);
    }

    static void equip(ServerPlayer p,DivineData d,ItemStack gem,ItemStack key) {
        var inv=p.getInventory();
        var old=new ArrayList<ItemStack>();
        var separate=new ArrayList<ItemStack>();
        for(int i=0;i<inv.getContainerSize();i++) {
            var stack=inv.removeItemNoUpdate(i);
            if(stack.isEmpty()) continue;
            if(stack.getItem().canFitInsideContainerItems() && !DivineRules.bound(stack)) old.add(stack);
            else separate.add(stack);
        }
        int index=0;
        for(var slot:DivineArmor.SLOTS) p.setItemSlot(slot,d.vault.removeItemNoUpdate(index++));
        // Slots 0 and 1 are reserved for personal property. Use the other vacated armor slots.
        var utility=new ArrayList<ItemStack>();
        row(utility,Items.COBWEB,9,64);
        row(utility,Items.WIND_CHARGE,9,64);
        row(utility,Items.EXPERIENCE_BOTTLE,9,64);
        d.vault.setItem(2,box(Items.LIGHT_GRAY_SHULKER_BOX,"Field Restock",DyeColor.YELLOW,utility));
        var wind=new ArrayList<ItemStack>();
        row(wind,Items.WIND_CHARGE,27,64);
        d.vault.setItem(3,box(Items.LIGHT_BLUE_SHULKER_BOX,"Tailwind",DyeColor.LIGHT_BLUE,wind));
        inv.selected=0;
        inv.setItem(0,d.vault.getItem(4).copy());
        inv.setItem(1,d.vault.getItem(12).copy());
        // 1 sword, 2 axe, 3 Density, 4 Breach, 5 wind, 6 pearls, 7 gaps, 8 water, 9 key.
        unpack(d.vault,19,inv,13,2,14,3,7,4,4,6,22,7,21,9,8,13,6,15,24,16,25,17);
        unpack(d.vault,14,inv,0,5,1,14);
        unpack(d.vault,16,inv,0,18,1,19,2,20);
        unpack(d.vault,11,inv,0,21,6,22,12,23,15,24,16,25,24,26);
        inv.setItem(10,d.vault.getItem(13).copy());
        inv.setItem(11,d.vault.getItem(22).copy());
        inv.setItem(12,d.vault.getItem(23).copy());
        inv.setItem(27,d.vault.getItem(24).copy());
        inv.setItem(28,d.vault.getItem(25).copy());
        inv.setItem(8,key);
        inv.setItem(40,gem);
        for(int start=0;start<old.size();start+=27) {
            var pack=box(Items.BLACK_SHULKER_BOX,"Before the Oath "+(start/27+1),DyeColor.YELLOW,
                    old.subList(start,Math.min(start+27,old.size())));
            net.minecraft.world.item.component.CustomData.update(DataComponents.CUSTOM_DATA,pack,
                    tag->tag.putUUID(OWNER,p.getUUID()));
            d.vault.setItem(start/27,pack);
        }
        // Never nest ordinary shulkers or other non-container items in a shulker.
        for(var stack:separate) {
            int free=inv.getFreeSlot();
            if(free>=0) inv.setItem(free,stack);
            else d.leftovers.computeIfAbsent(p.getUUID(),id->new ArrayList<>()).add(stack);
        }
        inv.setChanged();
    }

    static void reclaim(DivineData d) {
        if(d.vault==null) return;
        for(int i=0;i<d.vault.getContainerSize();i++) {
            var data=d.vault.getItem(i).get(DataComponents.CUSTOM_DATA);
            if(data==null) continue;
            var tag=data.copyTag();
            if(tag.hasUUID(OWNER) && tag.getUUID(OWNER).equals(d.chosen))
                d.leftovers.computeIfAbsent(d.chosen,id->new ArrayList<>()).add(d.vault.removeItemNoUpdate(i));
        }
    }

    static void fill(ServerPlayer player,SimpleContainer inventory) {
        var r=player.registryAccess();
        int slot=0;
        for(var piece:DivineArmor.SLOTS) inventory.setItem(slot++,DivineArmor.piece(player,piece));
        inventory.setItem(4,sword(player));
        inventory.setItem(5,shield(player));
        var mend=new ArrayList<ItemStack>();
        row(mend,Items.EXPERIENCE_BOTTLE,27,64);
        inventory.setItem(9,box(Items.LIME_SHULKER_BOX,"Restoration",DyeColor.LIME,mend));
        var pots=new ArrayList<ItemStack>();
        brew(pots,Potions.STRONG_STRENGTH,6);
        brew(pots,Potions.STRONG_SWIFTNESS,6);
        brew(pots,Potions.LONG_FIRE_RESISTANCE,3);
        brew(pots,Potions.STRONG_HEALING,9);
        brew(pots,Potions.STRONG_TURTLE_MASTER,3);
        inventory.setItem(11,box(Items.MAGENTA_SHULKER_BOX,"Apothecary",DyeColor.MAGENTA,pots));
        inventory.setItem(12,tool(player,Items.NETHERITE_AXE,"Sunbreaker"));
        inventory.setItem(13,pick(player,true));
        var pearls=new ArrayList<ItemStack>();
        row(pearls,Items.ENDER_PEARL,27,16);
        inventory.setItem(14,box(Items.CYAN_SHULKER_BOX,"Horizon",DyeColor.CYAN,pearls));
        var food=new ArrayList<ItemStack>();
        var lives=new ArrayList<ItemStack>();
        for(int i=0;i<3;i++) {
            row(food,Items.COOKED_BEEF,3,64);
            row(food,Items.GOLDEN_APPLE,3,64);
            row(food,Items.GOLDEN_CARROT,3,64);
            row(lives,Items.TOTEM_OF_UNDYING,8,1);
            lives.add(com.hooman.hypercrown.relic.Artifacts.stack(com.hooman.hypercrown.relic.Artifact.THE_SECOND_OPINION));
        }
        inventory.setItem(15,box(Items.YELLOW_SHULKER_BOX,"Banquet",DyeColor.YELLOW,food));
        inventory.setItem(16,box(Items.GREEN_SHULKER_BOX,"Second Chances",DyeColor.LIME,lives));
        var rods=new ArrayList<ItemStack>();
        row(rods,Items.BREEZE_ROD,27,64);
        inventory.setItem(17,box(Items.BLUE_SHULKER_BOX,"Gale",DyeColor.LIGHT_BLUE,rods));
        var carts=new ArrayList<ItemStack>();
        carts.add(name(durable(player,Items.FLINT_AND_STEEL),"First Spark",DyeColor.YELLOW));
        var crossbow=durable(player,Items.CROSSBOW);
        crossbow.enchant(r.holderOrThrow(Enchantments.QUICK_CHARGE),3);
        carts.add(name(crossbow,"Daybreak",DyeColor.YELLOW));
        row(carts,Items.TNT_MINECART,7,1);
        row(carts,Items.RAIL,1,64);
        var bow=durable(player,Items.BOW);
        bow.enchant(r.holderOrThrow(Enchantments.POWER),5);
        bow.enchant(r.holderOrThrow(Enchantments.FLAME),1);
        carts.add(name(bow,"Solar Flare",DyeColor.YELLOW));
        row(carts,Items.TNT_MINECART,7,1);
        row(carts,Items.ARROW,2,64);
        row(carts,Items.TNT_MINECART,7,1);
        inventory.setItem(18,box(Items.RED_SHULKER_BOX,"Siege",DyeColor.RED,carts));
        var gear=new ArrayList<ItemStack>();
        for(var piece:DivineArmor.SLOTS) gear.add(DivineArmor.piece(player,piece));
        row(gear,Items.GOLDEN_APPLE,1,64);
        gear.add(DivineArmor.piece(player,net.minecraft.world.entity.EquipmentSlot.LEGS,true));
        row(gear,Items.COOKED_BEEF,1,64);
        row(gear,Items.WIND_CHARGE,2,64);
        gear.add(sword(player));
        gear.add(tool(player,Items.NETHERITE_AXE,"Sunbreaker"));
        gear.add(pick(player,false));
        gear.add(trident(player));
        for(boolean density:new boolean[]{true,false}) {
            var mace=durable(player,Items.MACE);
            mace.enchant(r.holderOrThrow(density?Enchantments.DENSITY:Enchantments.BREACH),density?5:4);
            mace.enchant(r.holderOrThrow(Enchantments.WIND_BURST),2);
            gear.add(name(mace,density?"Falling Star":"Sunder",DyeColor.YELLOW));
        }
        gear.add(spear(player));
        row(gear,Items.WIND_CHARGE,2,64);
        gear.add(tool(player,Items.NETHERITE_SHOVEL,"Earthshaper"));
        row(gear,Items.ENDER_CHEST,1,64);
        gear.add(rockets());
        gear.add(shield(player));
        gear.add(new ItemStack(Items.WATER_BUCKET));
        gear.add(wings(player));
        row(gear,Items.EXPERIENCE_BOTTLE,2,64);
        row(gear,Items.BREEZE_ROD,1,64);
        inventory.setItem(19,box(Items.GRAY_SHULKER_BOX,"Armory",DyeColor.WHITE,gear));
        var flight=new ArrayList<ItemStack>();
        for(int i=0;i<27;i++) flight.add(i==13?wings(player):rockets());
        inventory.setItem(20,box(Items.WHITE_SHULKER_BOX,"Ascension",DyeColor.WHITE,flight));
        inventory.setItem(21,pick(player,false));
        inventory.setItem(22,trident(player));
        inventory.setItem(23,spear(player));
        inventory.setItem(24,new ItemStack(Items.COBWEB,64));
        inventory.setItem(25,new ItemStack(Items.WIND_CHARGE,64));
        inventory.setItem(6,potions(Items.RED_SHULKER_BOX,"Strength II",Potions.STRONG_STRENGTH));
        inventory.setItem(7,potions(Items.CYAN_SHULKER_BOX,"Speed II",Potions.STRONG_SWIFTNESS));
        inventory.setItem(8,potions(Items.GREEN_SHULKER_BOX,"Turtle Master",Potions.STRONG_TURTLE_MASTER));
        inventory.setItem(10,potions(Items.ORANGE_SHULKER_BOX,"Fire Resistance",Potions.LONG_FIRE_RESISTANCE));
        inventory.setItem(26,potions(Items.PINK_SHULKER_BOX,"Healing II",Potions.STRONG_HEALING));
    }

    private static ItemStack potions(Item box,String label,Holder<Potion> effect) {
        var supplies=new ArrayList<ItemStack>();
        brew(supplies,effect,27);
        return box(box,label,DyeColor.YELLOW,supplies);
    }

    private static ItemStack rockets() {
        var stack=new ItemStack(Items.FIREWORK_ROCKET,64);
        stack.set(DataComponents.FIREWORKS,new net.minecraft.world.item.component.Fireworks(3,List.of()));
        return stack;
    }

    private static ItemStack wings(ServerPlayer p) {
        return name(durable(p,Items.ELYTRA),"Wings of Dawn",DyeColor.YELLOW);
    }

    private static ItemStack tool(ServerPlayer p,Item item,String label) {
        var stack=durable(p,item);
        stack.enchant(p.registryAccess().holderOrThrow(Enchantments.EFFICIENCY),5);
        if(item==Items.NETHERITE_AXE) stack.enchant(p.registryAccess().holderOrThrow(Enchantments.SHARPNESS),5);
        return name(stack,label,DyeColor.YELLOW);
    }

    private static ItemStack pick(ServerPlayer p,boolean silk) {
        var stack=tool(p,Items.NETHERITE_PICKAXE,silk?"Quiet Light":"Vein of Gold");
        stack.enchant(p.registryAccess().holderOrThrow(silk?Enchantments.SILK_TOUCH:Enchantments.FORTUNE),silk?1:3);
        return stack;
    }

    private static ItemStack trident(ServerPlayer p) {
        var stack=durable(p,Items.TRIDENT);
        stack.enchant(p.registryAccess().holderOrThrow(Enchantments.RIPTIDE),3);
        stack.enchant(p.registryAccess().holderOrThrow(Enchantments.IMPALING),5);
        return name(stack,"Tempest",DyeColor.CYAN);
    }

    private static ItemStack spear(ServerPlayer p) {
        var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("netherite_spear"));
        var stack=durable(p,item);
        stack.enchant(p.registryAccess().holderOrThrow(Enchantments.SHARPNESS),5);
        stack.enchant(p.registryAccess().holderOrThrow(com.hooman.wintersmp.combat.Lunge.LUNGE),3);
        return name(stack,"Dawnpiercer",DyeColor.YELLOW);
    }
}
