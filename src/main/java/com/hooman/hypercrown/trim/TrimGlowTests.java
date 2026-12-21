package com.hooman.hypercrown.trim;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.armortrim.TrimMaterial;
import net.minecraft.world.item.armortrim.TrimMaterials;
import net.minecraft.world.item.armortrim.TrimPatterns;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Neon trims at the smithing table, and the Prismatic trim material. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class TrimGlowTests {
    private TrimGlowTests() {}

    private static ItemStack smith(ServerLevel level, ItemStack template, ItemStack base, ItemStack addition) {
        SmithingRecipeInput input = new SmithingRecipeInput(template, base, addition);
        return level.getRecipeManager().getRecipeFor(RecipeType.SMITHING, input, level)
                .map(recipe -> recipe.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
    }

    private static ItemStack trimmed(ServerLevel level) {
        ItemStack chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
        var materials = level.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL);
        var patterns = level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN);
        chest.set(DataComponents.TRIM, new ArmorTrim(materials.getOrThrow(TrimMaterials.REDSTONE), patterns.getOrThrow(TrimPatterns.SILENCE)));
        chest.setDamageValue(17);
        return chest;
    }

    @GameTest(template = "test_floor")
    public static void glowInkSacMakesATrimGlow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack glowInk = new ItemStack(Items.GLOW_INK_SAC), chest = trimmed(level);

        for (TrimGlow glow : TrimGlow.values()) {
            ItemStack out = smith(level, glowInk, chest, new ItemStack(glow.ingredient()));
            helper.assertTrue(out.get(ModRegistries.TRIM_GLOW.get()) == glow, glow + " is not given by " + glow.ingredient());
            helper.assertTrue(out.get(DataComponents.TRIM).equals(chest.get(DataComponents.TRIM)) && out.getDamageValue() == 17 && out.getCount() == 1,
                    "the glow changed something else about the piece");
        }
        ItemStack lit = smith(level, glowInk, chest, new ItemStack(Items.AMETHYST_SHARD));
        helper.assertTrue(smith(level, glowInk, lit, new ItemStack(Items.AMETHYST_SHARD)).isEmpty(), "the same pattern again should give nothing");
        helper.assertTrue(smith(level, glowInk, lit, new ItemStack(Items.BLAZE_POWDER)).get(ModRegistries.TRIM_GLOW.get()) == TrimGlow.FLICKER, "the pattern can't be changed");
        ItemStack dark = smith(level, glowInk, lit, new ItemStack(Items.INK_SAC));
        helper.assertTrue(!dark.isEmpty() && !dark.has(ModRegistries.TRIM_GLOW.get()), "an ink sac doesn't take the glow off");
        helper.assertTrue(smith(level, glowInk, chest, new ItemStack(Items.INK_SAC)).isEmpty(), "an ink sac on a piece with no glow should give nothing");

        // Only trimmed pieces, only with a Glow Ink Sac.
        helper.assertTrue(smith(level, glowInk, new ItemStack(Items.DIAMOND_CHESTPLATE), new ItemStack(Items.GLOWSTONE_DUST)).isEmpty(), "an untrimmed piece glowed");
        helper.assertTrue(smith(level, new ItemStack(Items.INK_SAC), chest, new ItemStack(Items.GLOWSTONE_DUST)).isEmpty(), "a plain ink sac worked as the template");

        // The glow is saved with the piece.
        Tag saved = lit.save(level.registryAccess());
        ItemStack loaded = ItemStack.parseOptional(level.registryAccess(), (net.minecraft.nbt.CompoundTag) saved);
        helper.assertTrue(loaded.get(ModRegistries.TRIM_GLOW.get()) == TrimGlow.PULSE, "the glow was not saved");
        helper.succeed();
    }

    @GameTest(template = "test_floor")
    public static void prismaticIsATrimMaterial(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var material = level.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL).get(TrimGlow.PRISMATIC);
        helper.assertTrue(material.isPresent(), "there is no Prismatic trim material");
        TrimMaterial prismatic = material.get().value();
        helper.assertTrue(prismatic.ingredient().value() == ModRegistries.PRISMATIC_SHARD.get(), "the Prismatic material's ingredient is not the shard");
        helper.assertTrue(new ItemStack(ModRegistries.PRISMATIC_SHARD.get()).is(net.minecraft.tags.ItemTags.TRIM_MATERIALS), "the shard is not a trim material");

        // The game's own trim recipe takes it.
        ItemStack out = smith(level, new ItemStack(Items.SILENCE_ARMOR_TRIM_SMITHING_TEMPLATE), new ItemStack(Items.IRON_HELMET),
                new ItemStack(ModRegistries.PRISMATIC_SHARD.get()));
        ArmorTrim trim = out.get(DataComponents.TRIM);
        helper.assertTrue(trim != null && trim.material().is(TrimGlow.PRISMATIC), "the smithing table doesn't trim with the Prismatic Shard");

        // And a Prismatic trim can glow too.
        ItemStack lit = smith(level, new ItemStack(Items.GLOW_INK_SAC), out, new ItemStack(Items.PRISMARINE_CRYSTALS));
        helper.assertTrue(lit.get(ModRegistries.TRIM_GLOW.get()) == TrimGlow.WAVE, "a Prismatic trim can't glow");
        helper.succeed();
    }
}
