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
        sword.enchant(r.holderOrThrow(Enchantments.KNOCKBACK),2);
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

    static void fill(ServerPlayer player,SimpleContainer inventory) {
        int slot=0;
        for(var piece:DivineArmor.SLOTS) inventory.setItem(slot++,DivineArmor.piece(player,piece));
        inventory.setItem(4,sword(player));
        inventory.setItem(5,shield(player));
        inventory.setItem(6,new ItemStack(Items.GOLDEN_APPLE,16));
        inventory.setItem(7,new ItemStack(Items.ENDER_PEARL,16));
        inventory.setItem(8,new ItemStack(Items.TOTEM_OF_UNDYING));
        for(int i=0;i<2;i++) {
            var mend=new ArrayList<ItemStack>();
            row(mend,Items.EXPERIENCE_BOTTLE,27,64);
            inventory.setItem(9+i,box(Items.LIME_SHULKER_BOX,"Restoration "+(i==0?"I":"II"),DyeColor.LIME,mend));
        }
        var pots=new ArrayList<ItemStack>();
        brew(pots,Potions.STRONG_STRENGTH,6);
        brew(pots,Potions.STRONG_SWIFTNESS,6);
        brew(pots,Potions.LONG_FIRE_RESISTANCE,3);
        brew(pots,Potions.STRONG_HEALING,9);
        brew(pots,Potions.LONG_REGENERATION,3);
        inventory.setItem(11,box(Items.MAGENTA_SHULKER_BOX,"Apothecary",DyeColor.MAGENTA,pots));
        var movement=new ArrayList<ItemStack>();
        row(movement,Items.ENDER_PEARL,4,16);
        row(movement,Items.WIND_CHARGE,2,64);
        row(movement,Items.BREEZE_ROD,1,32);
        row(movement,Items.COBWEB,1,32);
        row(movement,Items.WATER_BUCKET,1,1);
        inventory.setItem(12,box(Items.LIGHT_BLUE_SHULKER_BOX,"Skyfall",DyeColor.LIGHT_BLUE,movement));
        var reserve=new ArrayList<ItemStack>();
        row(reserve,Items.TOTEM_OF_UNDYING,3,1);
        row(reserve,Items.GOLDEN_APPLE,1,32);
        row(reserve,Items.GOLDEN_CARROT,1,64);
        row(reserve,Items.OAK_LOG,1,32);
        row(reserve,Items.OBSIDIAN,1,32);
        row(reserve,Items.ENDER_CHEST,1,2);
        var pick=new ItemStack(Items.NETHERITE_PICKAXE);
        var r=player.registryAccess();
        pick.enchant(r.holderOrThrow(Enchantments.SILK_TOUCH),1);
        pick.enchant(r.holderOrThrow(Enchantments.EFFICIENCY),5);
        pick.enchant(r.holderOrThrow(Enchantments.UNBREAKING),3);
        pick.enchant(r.holderOrThrow(Enchantments.MENDING),1);
        reserve.add(pick);
        inventory.setItem(13,box(Items.ORANGE_SHULKER_BOX,"Last Stand",DyeColor.ORANGE,reserve));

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
            row(lives,Items.EXPERIENCE_BOTTLE,1,64);
        }
        inventory.setItem(15,box(Items.YELLOW_SHULKER_BOX,"Banquet",DyeColor.YELLOW,food));
        inventory.setItem(16,box(Items.GREEN_SHULKER_BOX,"Second Chances",DyeColor.LIME,lives));
        var rods=new ArrayList<ItemStack>();
        row(rods,Items.BREEZE_ROD,27,64);
        inventory.setItem(17,box(Items.BLUE_SHULKER_BOX,"Gale",DyeColor.LIGHT_BLUE,rods));
        var carts=new ArrayList<ItemStack>();
        carts.add(durable(player,Items.FLINT_AND_STEEL));
        var crossbow=durable(player,Items.CROSSBOW);
        crossbow.enchant(r.holderOrThrow(Enchantments.QUICK_CHARGE),3);
        carts.add(crossbow);
        row(carts,Items.TNT_MINECART,7,1);
        row(carts,Items.RAIL,1,64);
        var bow=durable(player,Items.BOW);
        bow.enchant(r.holderOrThrow(Enchantments.POWER),5);
        bow.enchant(r.holderOrThrow(Enchantments.FLAME),1);
        carts.add(bow);
        row(carts,Items.TNT_MINECART,7,1);
        row(carts,Items.ARROW,2,64);
        row(carts,Items.TNT_MINECART,7,1);
        inventory.setItem(18,box(Items.RED_SHULKER_BOX,"Siege",DyeColor.RED,carts));
        var gear=new ArrayList<ItemStack>();
        for(var item:List.of(Items.DIAMOND_HELMET,Items.DIAMOND_CHESTPLATE,Items.DIAMOND_LEGGINGS,Items.DIAMOND_BOOTS,
                Items.GOLDEN_APPLE,Items.DIAMOND_LEGGINGS,Items.COOKED_BEEF,Items.WIND_CHARGE,Items.WIND_CHARGE,
                Items.DIAMOND_SWORD,Items.DIAMOND_AXE,Items.DIAMOND_PICKAXE,Items.TRIDENT,Items.MACE,Items.MACE,
                Items.DIAMOND_SHOVEL,Items.WIND_CHARGE,Items.WIND_CHARGE,Items.DIAMOND_HOE,Items.ENDER_CHEST,
                Items.FIREWORK_ROCKET,Items.SHIELD,Items.WATER_BUCKET,Items.ELYTRA,Items.EXPERIENCE_BOTTLE,
                Items.EXPERIENCE_BOTTLE,Items.BREEZE_ROD)) {
            var stack=item==Items.SHIELD?shield(player):item.getDefaultInstance();
            if(stack.isDamageableItem() && item!=Items.SHIELD) stack=durable(player,item);
            else stack.setCount(stack.getMaxStackSize());
            if(item instanceof ArmorItem) stack.enchant(r.holderOrThrow(Enchantments.PROTECTION),4);
            if(item==Items.MACE) {
                if(gear.size()==13) stack.enchant(r.holderOrThrow(Enchantments.DENSITY),5);
                else stack.enchant(r.holderOrThrow(Enchantments.BREACH),4);
            }
            gear.add(stack);
        }
        inventory.setItem(19,box(Items.GRAY_SHULKER_BOX,"Armory",DyeColor.WHITE,gear));
        var wings=new ArrayList<ItemStack>();
        row(wings,Items.FIREWORK_ROCKET,27,64);
        wings.set(13,durable(player,Items.ELYTRA));
        inventory.setItem(20,box(Items.WHITE_SHULKER_BOX,"Ascension",DyeColor.WHITE,wings));
    }
}
