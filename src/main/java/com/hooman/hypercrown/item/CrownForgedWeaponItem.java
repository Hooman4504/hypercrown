package com.hooman.hypercrown.item;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.List;

/** The base of the forged weapons that fight like blades: greatsword, scythe, war fan and halberd. */
public class CrownForgedWeaponItem extends SwordItem implements ForgedWeapon {
    private final CrownWeaponKind kind;

    public CrownForgedWeaponItem(CrownWeaponKind kind, double extraReach) {
        super(ModRegistries.CROWN_FORGED_TIER, CrownWeaponKind.properties().durability(DURABILITY).attributes(attributes(kind, extraReach)));
        this.kind = kind;
    }

    /** Damage and speed for {@code kind}, plus any reach beyond a normal arm's length. */
    public static ItemAttributeModifiers attributes(CrownWeaponKind kind, double extraReach) {
        ItemAttributeModifiers modifiers = SwordItem.createAttributes(Tiers.NETHERITE, kind.bonusAttackDamage(), kind.attackSpeed());
        if (extraReach <= 0) return modifiers;
        return modifiers.withModifierAdded(Attributes.ENTITY_INTERACTION_RANGE,
                new AttributeModifier(HypercrownMod.id("forged_reach"), extraReach, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
    }

    @Override
    public CrownWeaponKind kind() {
        return kind;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        appendWeaponTooltip(tooltip);
    }
}
