package com.hooman.hypercrown.trim;

import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.Level;

/**
 * The smithing table's neon trims: a Glow Ink Sac (template), a trimmed piece of armor (base) and a pattern item
 * (addition: see {@link TrimGlow}) give the piece that glow. Another pattern item changes it; an Ink Sac takes it off.
 * Nothing else about the piece changes.
 */
public final class TrimGlowRecipe implements SmithingRecipe {
    public static final TrimGlowRecipe INSTANCE = new TrimGlowRecipe();

    private TrimGlowRecipe() {}

    @Override
    public boolean matches(SmithingRecipeInput input, Level level) {
        return !assemble(input, level.registryAccess()).isEmpty();
    }

    @Override
    public ItemStack assemble(SmithingRecipeInput input, HolderLookup.Provider registries) {
        ItemStack base = input.base();
        if (!isTemplateIngredient(input.template()) || !isBaseIngredient(base)) return ItemStack.EMPTY;
        TrimGlow now = base.get(ModRegistries.TRIM_GLOW.get());
        ItemStack result = base.copyWithCount(1);
        if (TrimGlow.isRemover(input.addition())) {
            if (now == null) return ItemStack.EMPTY;
            result.remove(ModRegistries.TRIM_GLOW.get());
            return result;
        }
        TrimGlow glow = TrimGlow.byIngredient(input.addition());
        if (glow == null || glow == now) return ItemStack.EMPTY;
        result.set(ModRegistries.TRIM_GLOW.get(), glow);
        return result;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        ItemStack sample = new ItemStack(Items.IRON_CHESTPLATE);
        sample.set(ModRegistries.TRIM_GLOW.get(), TrimGlow.STEADY);
        return sample;
    }

    @Override
    public boolean isTemplateIngredient(ItemStack stack) { return TrimGlow.isTemplate(stack); }

    @Override
    public boolean isBaseIngredient(ItemStack stack) { return stack.has(DataComponents.TRIM); }

    @Override
    public boolean isAdditionIngredient(ItemStack stack) { return TrimGlow.isRemover(stack) || TrimGlow.byIngredient(stack) != null; }

    @Override
    public boolean isSpecial() { return true; }

    @Override
    public RecipeSerializer<?> getSerializer() { return ModRegistries.TRIM_GLOW_RECIPE.get(); }

    public static final class Serializer implements RecipeSerializer<TrimGlowRecipe> {
        private static final MapCodec<TrimGlowRecipe> CODEC = MapCodec.unit(INSTANCE);
        private static final StreamCodec<RegistryFriendlyByteBuf, TrimGlowRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public MapCodec<TrimGlowRecipe> codec() { return CODEC; }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, TrimGlowRecipe> streamCodec() { return STREAM_CODEC; }
    }
}
