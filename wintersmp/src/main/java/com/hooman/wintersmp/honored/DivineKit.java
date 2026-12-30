package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.name.NameStyle;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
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

    /** The Honored One's own gear, as it is when it's theirs to keep: four pieces of armour, the sword and the shield. */
    static List<ItemStack> gear(ServerPlayer player) {
        var gear=new ArrayList<ItemStack>();
        for(var piece:DivineArmor.SLOTS) gear.add(DivineArmor.piece(player,piece));
        gear.add(sword(player));
        gear.add(shield(player));
        return gear;
    }

    /** The gear, bound to the hunt, and supplies for a few fights: enough against a small group, not a whole team. */
    static void fill(ServerPlayer player,SimpleContainer inventory,DivineData.Entry quest) {
        int slot=0;
        for(var piece:gear(player)) {
            CustomData.update(DataComponents.CUSTOM_DATA,Trials.mark(piece,quest),tag->tag.putBoolean("divineGear",true));
            inventory.setItem(slot++,piece);
        }
        inventory.setItem(9,new ItemStack(Items.GOLDEN_APPLE,16));
        inventory.setItem(10,new ItemStack(Items.ENDER_PEARL,16));
        inventory.setItem(11,new ItemStack(Items.WIND_CHARGE,32));
        inventory.setItem(12,new ItemStack(Items.TOTEM_OF_UNDYING));
        inventory.setItem(13,new ItemStack(Items.GOLDEN_CARROT,32));
        inventory.setItem(14,new ItemStack(Items.EXPERIENCE_BOTTLE,64));
        for(int i=0;i<6;i++) inventory.setItem(18+i,PotionContents.createItemStack(Items.SPLASH_POTION,Potions.STRONG_HEALING));
        for(int i=0;i<2;i++) inventory.setItem(24+i,PotionContents.createItemStack(Items.SPLASH_POTION,Potions.STRONG_SWIFTNESS));
        inventory.setItem(26,PotionContents.createItemStack(Items.SPLASH_POTION,Potions.LONG_FIRE_RESISTANCE));
    }
}
