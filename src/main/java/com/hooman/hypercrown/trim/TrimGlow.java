package com.hooman.hypercrown.trim;

import com.hooman.hypercrown.HypercrownMod;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.armortrim.TrimMaterial;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * A neon glow on a piece of armor's trim, and how it glows. Put on at a smithing table: a Glow Ink Sac as the template,
 * the trimmed piece, and the item that picks the pattern ({@link TrimGlowRecipe}). It is drawn by the client (full
 * brightness, and a bloom around it); the trim keeps its own colour.
 */
public enum TrimGlow implements StringRepresentable {
    /** Always lit. */
    STEADY(Items.GLOWSTONE_DUST),
    /** Smoothly brightens and dims every two seconds. */
    PULSE(Items.AMETHYST_SHARD),
    /** A failing neon sign: mostly on, with quick stutters. */
    FLICKER(Items.BLAZE_POWDER),
    /** A band of light runs down the armor from head to feet. */
    WAVE(Items.PRISMARINE_CRYSTALS);

    public static final Codec<TrimGlow> CODEC = StringRepresentable.fromEnum(TrimGlow::values);
    public static final StreamCodec<ByteBuf, TrimGlow> STREAM_CODEC = ByteBufCodecs.idMapper(i -> values()[Math.floorMod(i, values().length)], Enum::ordinal);

    /** The trim material whose colour runs through the rainbow (drawn by the client; its ingredient is the Prismatic Shard). */
    public static final ResourceKey<TrimMaterial> PRISMATIC = ResourceKey.create(Registries.TRIM_MATERIAL, HypercrownMod.id("prismatic"));

    private final Item ingredient;

    TrimGlow(Item ingredient) {
        this.ingredient = ingredient;
    }

    public Item ingredient() { return ingredient; }

    @Override
    public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

    /** The pattern this smithing addition gives, or null if it gives none. */
    public static @Nullable TrimGlow byIngredient(ItemStack stack) {
        for (TrimGlow glow : values()) if (stack.is(glow.ingredient)) return glow;
        return null;
    }

    /** The smithing template that puts a glow on (or, with an Ink Sac as the addition, takes it off). */
    public static boolean isTemplate(ItemStack stack) { return stack.is(Items.GLOW_INK_SAC); }

    /** The addition that takes a glow off. */
    public static boolean isRemover(ItemStack stack) { return stack.is(Items.INK_SAC); }
}
