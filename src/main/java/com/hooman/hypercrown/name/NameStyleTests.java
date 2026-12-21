package com.hooman.hypercrown.name;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Neon names: given at the anvil, coloured wherever the name is shown, and kept. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class NameStyleTests {
    private NameStyleTests() {}

    /** What a real anvil offers with these in its slots and this name typed, and what it costs. */
    private record Offer(ItemStack out, int cost) {}

    private static Offer anvil(Player player, ItemStack left, ItemStack right, String name) {
        AnvilMenu menu = new AnvilMenu(0, player.getInventory(), ContainerLevelAccess.NULL);
        menu.getSlot(AnvilMenu.INPUT_SLOT).set(left.copy());
        menu.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(right.copy());
        menu.setItemName(name);
        menu.createResult();
        return new Offer(menu.getSlot(AnvilMenu.RESULT_SLOT).getItem().copy(), menu.getCost());
    }

    private static List<TextColor> colours(Component name) {
        List<TextColor> out = new ArrayList<>();
        name.visit((style, text) -> {
            text.codePoints().forEach(cp -> out.add(style.getColor()));
            return Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

    @GameTest(template = "test_floor")
    public static void anvilGivesNeonNames(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.setDamageValue(40);
        ItemStack shard = new ItemStack(ModRegistries.PRISMATIC_SHARD.get());

        // A Prismatic Shard: rainbow, keeping the name the field shows.
        Offer rainbow = anvil(player, sword, shard, sword.getHoverName().getString());
        helper.assertTrue(NameStyle.RAINBOW.equals(rainbow.out().get(ModRegistries.NAME_STYLE.get())), "a Prismatic Shard doesn't make a rainbow name");
        helper.assertTrue(rainbow.cost() == 3 && !rainbow.out().has(DataComponents.CUSTOM_NAME) && rainbow.out().getDamageValue() == 40,
                "the rainbow cost " + rainbow.cost() + " or changed something else");

        // With a new name typed: named too, for a level more.
        Offer named = anvil(player, sword, shard, "Starfall");
        helper.assertTrue(named.out().getHoverName().getString().equals("Starfall") && named.cost() == 4, "the name wasn't set with the style");

        // A dye: its colour. Again: nothing to do.
        ItemStack blue = rainbow.out();
        Offer dyed = anvil(player, blue, new ItemStack(Items.LIGHT_BLUE_DYE), blue.getHoverName().getString());
        helper.assertTrue(new NameStyle(NameStyle.neon(DyeColor.LIGHT_BLUE)).equals(dyed.out().get(ModRegistries.NAME_STYLE.get())) && dyed.cost() == 1,
                "a dye doesn't give its colour");
        helper.assertTrue(anvil(player, dyed.out(), new ItemStack(Items.LIGHT_BLUE_DYE), dyed.out().getHoverName().getString()).out().isEmpty(),
                "the same colour again should give nothing");

        // An Ink Sac takes it off; on a plain name it does nothing.
        Offer plain = anvil(player, dyed.out(), new ItemStack(Items.INK_SAC), dyed.out().getHoverName().getString());
        helper.assertTrue(!plain.out().isEmpty() && !plain.out().has(ModRegistries.NAME_STYLE.get()), "an ink sac doesn't take the style off");
        helper.assertTrue(anvil(player, sword, new ItemStack(Items.INK_SAC), sword.getHoverName().getString()).out().isEmpty(),
                "an ink sac on a plain name should give nothing");

        // Any item, and a whole stack.
        ItemStack dirt = new ItemStack(Items.DIRT, 32);
        Offer stack = anvil(player, dirt, shard, dirt.getHoverName().getString());
        helper.assertTrue(stack.out().getCount() == 32 && stack.out().has(ModRegistries.NAME_STYLE.get()), "a stack of dirt can't have a rainbow name");

        // Renaming later, with nothing in the second slot, keeps the style.
        Offer renamed = anvil(player, named.out(), ItemStack.EMPTY, "Nightfall");
        helper.assertTrue(renamed.out().getHoverName().getString().equals("Nightfall") && renamed.out().has(ModRegistries.NAME_STYLE.get()),
                "renaming lost the style");
        helper.succeed();
    }

    @GameTest(template = "test_floor")
    public static void neonNamesAreColouredAndKept(GameTestHelper helper) {
        ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Starfall"));
        sword.set(ModRegistries.NAME_STYLE.get(), NameStyle.RAINBOW);

        // Each letter its own colour, along the rainbow; the text unchanged.
        Component name = sword.getHoverName();
        List<TextColor> colours = colours(name);
        helper.assertTrue(name.getString().equals("Starfall") && colours.size() == 8, "the name's text changed: " + name.getString());
        for (int i = 0; i < colours.size(); i++)
            helper.assertTrue(colours.get(i) != null && colours.get(i).getValue() == NameStyle.RAINBOW.stillColor(i, 8), "letter " + i + " isn't its rainbow colour");
        helper.assertTrue(colours.get(0).getValue() != colours.get(3).getValue(), "the rainbow doesn't change along the name");
        // In chat, as [Starfall].
        helper.assertTrue(colours(sword.getDisplayName()).stream().anyMatch(c -> c != null && c.getValue() == NameStyle.RAINBOW.stillColor(5, 8)),
                "the chat form isn't coloured");

        // One colour: every letter in it. An unnamed item is coloured by its own name.
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        axe.set(ModRegistries.NAME_STYLE.get(), new NameStyle(0x33CCFF));
        helper.assertTrue(colours(axe.getHoverName()).stream().allMatch(c -> c != null && c.getValue() == 0x33CCFF), "a one-colour name isn't all that colour");
        helper.assertTrue(axe.getHoverName().getString().equals(new ItemStack(Items.IRON_AXE).getHoverName().getString()), "the item's own name changed");

        // Kept through a save.
        for (ItemStack stack : List.of(sword, axe)) {
            Tag saved = stack.save(helper.getLevel().registryAccess());
            ItemStack loaded = ItemStack.parseOptional(helper.getLevel().registryAccess(), (net.minecraft.nbt.CompoundTag) saved);
            helper.assertTrue(stack.get(ModRegistries.NAME_STYLE.get()).equals(loaded.get(ModRegistries.NAME_STYLE.get())), "the style was lost in a save");
        }
        helper.succeed();
    }
}
