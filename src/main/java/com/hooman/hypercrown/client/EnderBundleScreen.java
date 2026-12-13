package com.hooman.hypercrown.client;

import com.hooman.hypercrown.item.EnderBundleMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** An Ender Bundle opened: a chest's six rows above the inventory, and a Take all button just right of it. */
public final class EnderBundleScreen extends AbstractContainerScreen<EnderBundleMenu> {
    private static final ResourceLocation CHEST = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");

    public EnderBundleScreen(EnderBundleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 114 + 6 * 18;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        Component label = Component.translatable("container.hypercrown.ender_bundle.take_all");
        int w = font.width(label) + 10;
        addRenderableWidget(Button.builder(label, b -> {
            if (minecraft != null && minecraft.gameMode != null)
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, EnderBundleMenu.TAKE_ALL);
        }).bounds(leftPos + imageWidth + 4, topPos + 4, Math.max(56, w), 18).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = (width - imageWidth) / 2, y = (height - imageHeight) / 2;
        graphics.blit(CHEST, x, y, 0, 0, imageWidth, 6 * 18 + 17);
        graphics.blit(CHEST, x, y + 6 * 18 + 17, 0, 126, imageWidth, 96);
    }
}
