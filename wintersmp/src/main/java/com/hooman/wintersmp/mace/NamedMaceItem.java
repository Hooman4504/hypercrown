package com.hooman.wintersmp.mace;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.List;

/**
 * A named mace keeps its enchantments while the active bonuses recharge.
 * It takes no other enchantment but Unbreaking and Mending.
 */
public final class NamedMaceItem extends MaceItem {
    private final MaceKind kind;

    public NamedMaceItem(MaceKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public MaceKind kind() { return kind; }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return enchantment.is(Enchantments.UNBREAKING) || enchantment.is(Enchantments.MENDING);
    }

    @Override
    public boolean isPrimaryItemFor(ItemStack stack, Holder<Enchantment> enchantment) {
        return false;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.wintersmp." + kind.id).withStyle(ChatFormatting.GRAY));
        int cooldown = kind.cooldownSeconds();
        tooltip.add((cooldown > 0 ? Component.translatable("tooltip.wintersmp.smash_cooldown", cooldown)
                : Component.translatable("tooltip.wintersmp.no_smash_cooldown")).withStyle(ChatFormatting.DARK_GRAY));
    }
}
