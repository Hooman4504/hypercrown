package com.hooman.wintersmp.mace;

import com.hooman.wintersmp.WinterConfig;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The three named maces, one of each per world, and The Final Verdict made from them: each with its enchantment (or all
 * three), at its highest level, and a smash cooldown.
 */
public enum MaceKind {
    WIND_BURST("wind_burst_mace", List.of(Enchantments.WIND_BURST), 3),
    DENSITY("density_mace", List.of(Enchantments.DENSITY), 5),
    BREACH("breach_mace", List.of(Enchantments.BREACH), 4),
    FINAL_VERDICT("the_final_verdict", List.of(Enchantments.WIND_BURST, Enchantments.DENSITY, Enchantments.BREACH), 0);

    public final String id;
    final List<ResourceKey<Enchantment>> enchantments;
    private final int level;

    MaceKind(String id, List<ResourceKey<Enchantment>> enchantments, int level) {
        this.id = id;
        this.enchantments = enchantments;
        this.level = level;
    }

    /** Seconds after a smash before it smashes again. */
    public int cooldownSeconds() {
        ModConfigSpec.IntValue value = switch (this) {
            case WIND_BURST -> WinterConfig.WIND_BURST_COOLDOWN;
            case DENSITY -> WinterConfig.DENSITY_COOLDOWN;
            case BREACH -> WinterConfig.BREACH_COOLDOWN;
            case FINAL_VERDICT -> WinterConfig.VERDICT_COOLDOWN;
        };
        try {
            return value.get();
        } catch (IllegalStateException notLoaded) {
            return value.getDefault();
        }
    }

    /** Its enchantments, each at its highest level (The Final Verdict's at Wind Burst III, Density V, Breach IV). */
    public ItemEnchantments enchantments(HolderLookup.Provider registries) {
        var lookup = registries.lookupOrThrow(Registries.ENCHANTMENT);
        ItemEnchantments.Mutable out = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        for (ResourceKey<Enchantment> key : enchantments) {
            var holder = lookup.getOrThrow(key);
            out.set(holder, level > 0 ? level : holder.value().getMaxLevel());
        }
        return out.toImmutable();
    }

    public static @Nullable MaceKind byId(String id) {
        for (MaceKind kind : values()) if (kind.id.equals(id) || kind.name().equalsIgnoreCase(id)) return kind;
        return null;
    }
}
