package com.hooman.wintersmp.mixin;

import com.hooman.wintersmp.mace.Maces;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.core.HolderLookup.RegistryLookup;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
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

    // Vanilla has already applied the triggering blow and Wind Burst at this point.
    @Inject(method="postHurtEnemy",at=@At("HEAD"))
    private void wintersmp$recharge(ItemStack stack,LivingEntity victim,LivingEntity attacker,CallbackInfo ci) {
        if(!attacker.level().isClientSide && MaceItem.canSmashAttack(attacker)) Maces.recharge(stack);
    }

    @Override public int getEnchantmentLevel(ItemStack stack,Holder<Enchantment> enchantment) {
        if(Maces.special(enchantment) && Maces.remaining(stack)>0) return 0;
        return stack.getTagEnchantments().getLevel(enchantment);
    }

    @Override public ItemEnchantments getAllEnchantments(ItemStack stack,RegistryLookup<Enchantment> lookup) {
        var actual=stack.getTagEnchantments();
        if(Maces.remaining(stack)==0) return actual;
        var active=new ItemEnchantments.Mutable(actual);
        active.removeIf(Maces::special);
        return active.toImmutable();
    }
}
