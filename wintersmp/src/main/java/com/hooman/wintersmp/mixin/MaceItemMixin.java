package com.hooman.wintersmp.mixin;

import com.hooman.wintersmp.mace.Maces;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

/**
 * Ordinary maces can't be enchanted (no table, anvil, book or command takes to one); the named maces have their own
 * enchantments instead. A named mace on its smash cooldown hits as a plain mace. Other maces (Hypercrown's Tectonic
 * Breaker) keep the game's own rules.
 */
@Mixin(MaceItem.class)
public abstract class MaceItemMixin extends Item {
    private MaceItemMixin(Properties properties) {
        super(properties);
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        if (stack.is(Items.MACE)) return false;
        return stack.is(Items.ENCHANTED_BOOK) || enchantment.value().isSupportedItem(stack);
    }

    @Override
    public boolean isPrimaryItemFor(ItemStack stack, Holder<Enchantment> enchantment) {
        if (stack.is(Items.MACE)) return false;
        Optional<HolderSet<Item>> primary = enchantment.value().definition().primaryItems();
        return supportsEnchantment(stack, enchantment) && (primary.isEmpty() || stack.is(primary.get()));
    }

    @ModifyReturnValue(method = "canSmashAttack", at = @At("RETURN"))
    private static boolean wintersmp$smashCooldown(boolean smashes, LivingEntity entity) {
        return smashes && Maces.canSmash(entity);
    }
}
