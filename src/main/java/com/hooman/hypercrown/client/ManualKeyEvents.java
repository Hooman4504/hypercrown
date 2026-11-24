package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.HashSet;
import java.util.Set;

/**
 * The manual key (I by default), the mod's answer to "what is this?". Over an item in any inventory screen, or in JEI's
 * lists, it opens the manual at that item's page, and closing the manual goes back to the screen. In the world, it
 * opens the page of the item in hand (the main hand first, then the offhand), or the manual's start. No manual needed.
 * Items with a page say so at the end of their tooltip.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class ManualKeyEvents {
    private ManualKeyEvents() {}

    private static Set<Item> withPages;

    /** Whether this item has a manual page. */
    public static boolean hasPage(ItemStack stack) {
        if (withPages == null) {
            withPages = new HashSet<>();
            for (ManualBook.Chapter chapter : ManualBook.chapters()) for (ManualBook.Page page : chapter.pages()) withPages.addAll(page.items());
        }
        return !stack.isEmpty() && withPages.contains(stack.getItem());
    }

    @SubscribeEvent
    public static void onScreenKey(ScreenEvent.KeyPressed.Pre event) {
        Screen screen = event.getScreen();
        if (screen instanceof CrownManualScreen || !ClientSetup.MANUAL_PAGE.matches(event.getKeyCode(), event.getScanCode()) || typing(screen)) return;
        ItemStack stack = hovered(screen);
        if (!hasPage(stack)) return;
        CrownManualScreen.openFor(stack, screen);
        event.setCanceled(true);
    }

    /** A text box has the keyboard (the creative search, a sign, a book): the key is a letter then, not a command. */
    private static boolean typing(Screen screen) {
        if (screen.getFocused() instanceof EditBox box && box.isFocused()) return true;
        for (GuiEventListener child : screen.children()) if (child instanceof EditBox box && box.isFocused() && box.isVisible()) return true;
        return false;
    }

    private static ItemStack hovered(Screen screen) {
        if (screen instanceof AbstractContainerScreen<?> container) {
            Slot slot = container.getSlotUnderMouse();
            if (slot != null && slot.hasItem()) return slot.getItem();
        }
        if (ModList.get().isLoaded("jei")) return com.hooman.hypercrown.compat.jei.HypercrownJeiPlugin.itemUnderMouse();
        return ItemStack.EMPTY;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (ClientSetup.MANUAL_PAGE.consumeClick()) {
            if (mc.player == null || mc.screen != null) continue;
            ItemStack held = hasPage(mc.player.getMainHandItem()) ? mc.player.getMainHandItem() : mc.player.getOffhandItem();
            CrownManualScreen.openFor(hasPage(held) ? held : ItemStack.EMPTY, null);
        }
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (!hasPage(event.getItemStack())) return;
        event.getToolTip().add(Component.translatable("tooltip.hypercrown.manual_hint", Component.keybind("key.hypercrown.manual_page"))
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
