package com.hooman.hypercrown.bot;

import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * What a sparring bot carries. Each kit is a PvP loadout: enchanted netherite armour (no helmet under a crown), golden
 * apples and a water bucket, and its weapons. {@link #COPY} takes the gear of the player it fights instead (never a crown
 * or a catastrophe gem: its crown is always its own).
 */
public enum BotKit {
    /** Sword combat: a sword, an axe for shields only, and a shield. */
    SWORD,
    /** Sword combat with no shield: a sword, and an axe for yours. */
    SWORD_NOSHIELD,
    /** Attribute swapping: it holds a sword and swaps to a Breach mace (or its axe, on a shield) on the tick it hits. */
    SWAP,
    /** TNT carting: rails, TNT minecarts and a Flame bow, with a sword. */
    CART,
    /** Elytra macing: an elytra and rockets to dive at you from high up with a mace (its chestplate on, once landed). */
    ELYTRA,
    /** A mace and wind charges to get above you, with a sword to fall back on. */
    MACE,
    /** A crossbow and arrows, a sword and a shield. */
    CROSSBOW,
    /** Everything: sword, axe, a Breach mace (swapped to on hits) and wind charges, pearls, a shield, and one totem. */
    ALL_ROUND,
    /** The fought player's own inventory and armour. */
    COPY;

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public static @Nullable BotKit byId(String id) {
        for (BotKit kit : values()) if (kit.id().equals(id)) return kit;
        return null;
    }

    /** Fills the bot's inventory (emptied first) with this kit, and puts on its crown when it has gems. */
    public void give(SparringBot bot, @Nullable ServerPlayer copyFrom, List<CatastropheGem> gems) {
        Inventory inv = bot.getInventory();
        inv.clearContent();
        if (this == COPY && copyFrom != null) {
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack stack = copyFrom.getInventory().getItem(i);
                if (!copyable(stack)) continue;
                inv.setItem(i, stack.copy());
            }
        } else {
            boolean crowned = !gems.isEmpty();
            armour(bot, crowned);
            Inventory in = inv;
            switch (this) {
                case SWORD -> {
                    in.setItem(0, ench(bot, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 5));
                    in.setItem(1, ench(bot, Items.NETHERITE_AXE, Enchantments.SHARPNESS, 5));
                    bot.setItemSlot(EquipmentSlot.OFFHAND, ench(bot, Items.SHIELD, Enchantments.UNBREAKING, 3));
                }
                case SWORD_NOSHIELD -> {
                    in.setItem(0, ench(bot, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 5));
                    in.setItem(1, ench(bot, Items.NETHERITE_AXE, Enchantments.SHARPNESS, 5));
                }
                case SWAP -> {
                    in.setItem(0, ench(bot, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 5));
                    in.setItem(1, ench(bot, Items.NETHERITE_AXE, Enchantments.SHARPNESS, 5));
                    in.setItem(2, breachMace(bot));
                    in.setItem(3, new ItemStack(Items.WIND_CHARGE, 32));
                    bot.setItemSlot(EquipmentSlot.OFFHAND, ench(bot, Items.SHIELD, Enchantments.UNBREAKING, 3));
                }
                case CART -> {
                    in.setItem(0, ench(bot, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 5));
                    ItemStack bow = ench(bot, Items.BOW, Enchantments.FLAME, 1);
                    enchant(bot, bow, Enchantments.POWER, 5);
                    in.setItem(1, bow);
                    in.setItem(2, new ItemStack(Items.RAIL, 64));
                    in.setItem(3, new ItemStack(Items.TNT_MINECART, 1));
                    in.setItem(6, new ItemStack(Items.ARROW, 64));
                    for (int i = 9; i < 24; i++) in.setItem(i, new ItemStack(Items.TNT_MINECART, 1)); // carts don't stack
                }
                case ELYTRA -> {
                    in.setItem(0, ench(bot, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 5));
                    ItemStack mace = ench(bot, Items.MACE, Enchantments.DENSITY, 5);
                    enchant(bot, mace, Enchantments.WIND_BURST, 1);
                    in.setItem(2, mace);
                    in.setItem(3, new ItemStack(Items.WIND_CHARGE, 32));
                    in.setItem(6, new ItemStack(Items.FIREWORK_ROCKET, 64));
                    in.setItem(27, armourPiece(bot, Items.NETHERITE_CHESTPLATE)); // put on once landed
                    ItemStack elytra = ench(bot, Items.ELYTRA, Enchantments.UNBREAKING, 3);
                    bot.setItemSlot(EquipmentSlot.CHEST, elytra);
                }
                case MACE -> {
                    in.setItem(0, ench(bot, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 5));
                    ItemStack mace = ench(bot, Items.MACE, Enchantments.DENSITY, 4);
                    enchant(bot, mace, Enchantments.WIND_BURST, 1);
                    in.setItem(2, mace);
                    in.setItem(3, new ItemStack(Items.WIND_CHARGE, 64));
                }
                case CROSSBOW -> {
                    in.setItem(0, ench(bot, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 5));
                    ItemStack crossbow = ench(bot, Items.CROSSBOW, Enchantments.QUICK_CHARGE, 3);
                    enchant(bot, crossbow, Enchantments.PIERCING, 2);
                    in.setItem(7, crossbow);
                    in.setItem(9, new ItemStack(Items.ARROW, 64));
                    bot.setItemSlot(EquipmentSlot.OFFHAND, ench(bot, Items.SHIELD, Enchantments.UNBREAKING, 3));
                }
                default -> { // ALL_ROUND
                    in.setItem(0, ench(bot, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 5));
                    in.setItem(1, ench(bot, Items.NETHERITE_AXE, Enchantments.SHARPNESS, 5));
                    in.setItem(2, breachMace(bot));
                    in.setItem(3, new ItemStack(Items.WIND_CHARGE, 32));
                    in.setItem(6, new ItemStack(Items.ENDER_PEARL, 16));
                    in.setItem(8, new ItemStack(Items.TOTEM_OF_UNDYING));
                    bot.setItemSlot(EquipmentSlot.OFFHAND, ench(bot, Items.SHIELD, Enchantments.UNBREAKING, 3));
                }
            }
            in.setItem(4, new ItemStack(Items.WATER_BUCKET));
            in.setItem(5, new ItemStack(Items.GOLDEN_APPLE, 16));
        }
        if (!gems.isEmpty()) bot.setItemSlot(EquipmentSlot.HEAD, crown(gems));
        inv.selected = 0;
    }

    /** A crafted Hypercrown with these gems set and every move unlocked, switched to the first. */
    public static ItemStack crown(List<CatastropheGem> gems) {
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        for (CatastropheGem gem : gems) CrownGems.add(crown, gem, false);
        CrownMoves.unlockAll(crown);
        CrownGems.select(crown, gems.get(0));
        return crown;
    }

    /** Whether its kit swaps to its mace (or axe) on the tick it hits. */
    public boolean swaps() { return this == SWAP || this == ALL_ROUND; }

    private static ItemStack breachMace(SparringBot bot) {
        ItemStack mace = ench(bot, Items.MACE, Enchantments.BREACH, 4);
        enchant(bot, mace, Enchantments.WIND_BURST, 1);
        return mace;
    }

    private static boolean copyable(ItemStack stack) {
        if (stack.isEmpty() || CrownHelper.isCrown(stack)) return false;
        for (CatastropheGem gem : CatastropheGem.values()) if (stack.is(gem.stack().getItem())) return false;
        return true;
    }

    private static void armour(SparringBot bot, boolean crowned) {
        if (!crowned) bot.setItemSlot(EquipmentSlot.HEAD, armourPiece(bot, Items.NETHERITE_HELMET));
        bot.setItemSlot(EquipmentSlot.CHEST, armourPiece(bot, Items.NETHERITE_CHESTPLATE));
        bot.setItemSlot(EquipmentSlot.LEGS, armourPiece(bot, Items.NETHERITE_LEGGINGS));
        bot.setItemSlot(EquipmentSlot.FEET, armourPiece(bot, Items.NETHERITE_BOOTS));
    }

    private static ItemStack armourPiece(SparringBot bot, Item item) {
        ItemStack stack = ench(bot, item, Enchantments.PROTECTION, 4);
        enchant(bot, stack, Enchantments.UNBREAKING, 3);
        return stack;
    }

    private static ItemStack ench(SparringBot bot, Item item, ResourceKey<Enchantment> enchantment, int level) {
        ItemStack stack = new ItemStack(item);
        enchant(bot, stack, enchantment, level);
        return stack;
    }

    private static void enchant(SparringBot bot, ItemStack stack, ResourceKey<Enchantment> enchantment, int level) {
        bot.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(enchantment).ifPresent(holder -> stack.enchant(holder, level));
    }
}
