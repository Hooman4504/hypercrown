package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * How much of a catastrophe gem still works. A bound gem loses one tier each time its owner dies; it never loses one
 * any other way, and quality is separate from its charges (which only its ultimate spends) and its cooldowns.
 *
 * <pre>
 * Tier      Passive  Ability          Ultimate         Socketing
 * Pristine  yes      cooldown x1      cooldown x1      yes
 * Worn      yes      cooldown x1.5    cooldown x1.5    yes
 * Cracked   yes      cooldown x2      can't be used    yes
 * Dormant   no       no               no               no
 * </pre>
 *
 * A Dormant gem is still an item, still its owner's, and still follows them; it just does nothing until repaired. An
 * anvil repairs it: the gem on the left and items from the {@code hypercrown:gem_repair_materials} tag on the right
 * restore one tier per item, for {@code repairLevelsPerTier} levels each. Repair never changes who owns the gem.
 * Gems from before quality existed have no tier recorded and are Pristine.
 */
public enum GemQuality {
    DORMANT(0, ChatFormatting.DARK_GRAY, 0, 0),
    CRACKED(1, ChatFormatting.RED, 2.0, 0),
    WORN(2, ChatFormatting.YELLOW, 1.5, 1.5),
    PRISTINE(3, ChatFormatting.AQUA, 1.0, 1.0);

    public static final TagKey<Item> REPAIR_MATERIALS = TagKey.create(Registries.ITEM, HypercrownMod.id("gem_repair_materials"));

    private final int tier;
    private final ChatFormatting color;
    private final double abilityCooldown, ultimateCooldown;

    GemQuality(int tier, ChatFormatting color, double abilityCooldown, double ultimateCooldown) {
        this.tier = tier;
        this.color = color;
        this.abilityCooldown = abilityCooldown;
        this.ultimateCooldown = ultimateCooldown;
    }

    public int tier() { return tier; }
    public boolean dormant() { return this == DORMANT; }
    public boolean passive() { return this != DORMANT; }
    public boolean ability() { return this != DORMANT; }
    public boolean ultimate() { return ultimateCooldown > 0; }
    public boolean socketable() { return this != DORMANT; }
    /** Multiplier on the gem ability's cooldown at this tier. */
    public double abilityCooldown() { return abilityCooldown; }
    /** Multiplier on the ultimate's cooldown at this tier (only meaningful when {@link #ultimate()}). */
    public double ultimateCooldown() { return ultimateCooldown; }

    public Component label() {
        return Component.translatable("gem_quality.hypercrown." + name().toLowerCase(java.util.Locale.ROOT)).withStyle(color);
    }

    public static GemQuality byTier(int tier) {
        for (GemQuality quality : values()) if (quality.tier == tier) return quality;
        return tier > PRISTINE.tier ? PRISTINE : DORMANT;
    }

    /** A gem's quality; Pristine when none is recorded (every gem made before quality existed). */
    public static GemQuality of(ItemStack stack) {
        Integer tier = stack.get(ModRegistries.GEM_QUALITY.get());
        return tier == null ? PRISTINE : byTier(tier);
    }

    public static boolean broken(ItemStack stack) {
        var tag=stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return tag!=null && tag.copyTag().getBoolean("divineFracture");
    }

    public static void set(ItemStack stack, GemQuality quality) {
        if(broken(stack)) return;
        if (quality == PRISTINE) stack.remove(ModRegistries.GEM_QUALITY.get());
        else stack.set(ModRegistries.GEM_QUALITY.get(), quality.tier);
    }

    /** One tier lower, never below Dormant. Returns the new quality. */
    public static GemQuality degrade(ItemStack stack) {
        GemQuality lower = byTier(Math.max(0, of(stack).tier - 1));
        set(stack, lower);
        return lower;
    }

    /** The anvil repair of {@code gem} using {@code materials}, or null if this is not a repair. */
    public static Repair repair(ItemStack gem, ItemStack materials) {
        GemQuality quality = of(gem);
        if (broken(gem) || quality == PRISTINE || materials.isEmpty() || !materials.is(REPAIR_MATERIALS)) return null;
        int tiers = Math.min(materials.getCount(), PRISTINE.tier - quality.tier);
        ItemStack output = gem.copy();
        set(output, byTier(quality.tier + tiers));
        return new Repair(output, tiers, tiers * HypercrownConfig.GEM_REPAIR_LEVELS.get());
    }

    /** A repaired copy of the gem, how many materials it uses, and its cost in levels. */
    public record Repair(ItemStack output, int materials, int levels) {}
}
