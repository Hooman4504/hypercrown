package com.hooman.hypercrown.relic;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** The Hyper Enchanted Book: its offers, picking one, an anvil keeping the level past the cap; Crown Polish no longer handed out. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class HyperBookTests {
    private HyperBookTests() {}

    @GameTest(template = "test_floor", batch = "hyper_book")
    public static void hyperBookOffersPicksAndEnchantsPastTheCap(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "hyper_book_test"));
        var registries = helper.getLevel().registryAccess();
        // Offers: three different, each with more than one level and no curse.
        for (int round = 0; round < 50; round++) {
            List<ResourceLocation> offers = HyperBook.draw(registries, RandomSource.create(round));
            helper.assertTrue(offers.size() == 3 && new HashSet<>(offers).size() == 3, "a draw wasn't three different enchantments: " + offers);
            for (ResourceLocation id : offers) {
                Holder<Enchantment> holder = registries.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(
                        net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT, id));
                helper.assertTrue(holder.value().getMaxLevel() > 1 && !holder.is(EnchantmentTags.CURSE), "offered " + id);
            }
        }
        // Picking the first turns the book into that enchantment, one past its maximum.
        ItemStack book = Artifacts.stack(Artifact.HYPER_ENCHANTED_BOOK);
        player.setItemInHand(InteractionHand.MAIN_HAND, book);
        List<ResourceLocation> offers = HyperBook.offers(player, book);
        HyperBook.choose(player, 0);
        ItemStack written = player.getMainHandItem();
        ItemEnchantments stored = written.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        helper.assertTrue(written.is(Items.ENCHANTED_BOOK) && stored.size() == 1, "picking didn't make an enchanted book: " + written);
        var entry = stored.entrySet().iterator().next();
        helper.assertTrue(entry.getKey().is(offers.get(0)) && entry.getIntValue() == entry.getKey().value().getMaxLevel() + 1,
                "the book isn't the first offer one past its maximum: " + stored);
        // Drawing again costs levels, and is refused without them.
        ItemStack another = Artifacts.stack(Artifact.HYPER_ENCHANTED_BOOK);
        player.setItemInHand(InteractionHand.MAIN_HAND, another);
        List<ResourceLocation> before = List.copyOf(HyperBook.offers(player, another));
        player.setExperienceLevels(2);
        HyperBook.choose(player, -1);
        helper.assertTrue(before.equals(another.get(ModRegistries.HYPER_OFFERS.get())), "a redraw went through without the levels");
        player.setExperienceLevels(12);
        HyperBook.choose(player, -1);
        helper.assertTrue(player.experienceLevel == 12 - HyperBook.REROLL_LEVELS, "a redraw didn't cost " + HyperBook.REROLL_LEVELS + " levels");
        // At an anvil: Sharpness VI goes on a sword at VI; not on a sword with Smite; not on boots.
        Holder<Enchantment> sharpness = registries.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SHARPNESS);
        Holder<Enchantment> smite = registries.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SMITE);
        ItemStack sharp = HyperBook.written(sharpness, 6);
        ItemStack out = HyperBook.anvil(new ItemStack(Items.DIAMOND_SWORD), sharp, "");
        helper.assertTrue(out != null && out.getEnchantments().getLevel(sharpness) == 6, "the anvil didn't keep Sharpness VI: " + out);
        ItemStack smitten = new ItemStack(Items.DIAMOND_SWORD);
        smitten.enchant(smite, 5);
        helper.assertTrue(HyperBook.anvil(smitten, sharp, "") == null, "Sharpness VI went on a sword with Smite");
        helper.assertTrue(HyperBook.anvil(new ItemStack(Items.DIAMOND_BOOTS), sharp, "") == null, "Sharpness VI went on boots");
        // An ordinary enchanted book isn't touched.
        ItemStack plain = sharp.copy();
        plain.remove(ModRegistries.HYPER_BOOK.get());
        helper.assertTrue(HyperBook.anvil(new ItemStack(Items.DIAMOND_SWORD), plain, "") == null, "an ordinary book was treated as a hyper one");
        // Crown Polish is no longer handed out.
        for (int i = 0; i < 300; i++)
            helper.assertTrue(Artifacts.random(helper.getLevel().getServer(), RandomSource.create(i)) != Artifact.CROWN_POLISH, "Crown Polish was handed out");
        helper.succeed();
    }
}
