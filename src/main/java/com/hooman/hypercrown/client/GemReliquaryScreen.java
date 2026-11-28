package com.hooman.hypercrown.client;

import com.hooman.hypercrown.block.GemReliquaryBlock;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** The Gem Reliquary: a three-row chest, with a faint gem in each empty place to show what belongs there. */
public final class GemReliquaryScreen extends AbstractContainerScreen<GemReliquaryBlock.Menu> {
    private static final ResourceLocation CHEST = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final ResourceLocation GHOST = com.hooman.hypercrown.HypercrownMod.id("textures/item/celestial_sapphire.png");

    public GemReliquaryScreen(GemReliquaryBlock.Menu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 114 + 3 * 18;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = (width - imageWidth) / 2, y = (height - imageHeight) / 2;
        graphics.blit(CHEST, x, y, 0, 0, imageWidth, 3 * 18 + 17);
        graphics.blit(CHEST, x, y + 3 * 18 + 17, 0, 126, imageWidth, 96);
        // Empty places show a faint gem: gems only.
        for (int i = 0; i < GemReliquaryBlock.SIZE; i++) {
            if (menu.getSlot(i).hasItem()) continue;
            int sx = x + 8 + (i % 9) * 18, sy = y + 18 + (i / 9) * 18;
            graphics.setColor(1f, 1f, 1f, 0.09f);
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            graphics.blit(GHOST, sx, sy, 16, 16, 0, 0, 16, 16, 16, 16);
            graphics.setColor(1f, 1f, 1f, 1f);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        Component hint = Component.translatable("container.hypercrown.gem_reliquary.hint");
        graphics.drawString(font, hint, imageWidth - 8 - font.width(hint), titleLabelY, 0xFF7A6E99, false);
    }
}
