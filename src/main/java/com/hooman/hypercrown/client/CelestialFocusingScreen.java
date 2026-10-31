package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.block.CelestialFocusingTableBlock.FocusingCraftingMenu;
import com.hooman.hypercrown.client.fx.GemColors;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;

/** Altar-themed focusing interface: a 3x3 array, a focusing lens that glows when a recipe is ready, and the output. */
public final class CelestialFocusingScreen extends AbstractContainerScreen<FocusingCraftingMenu> {
    private static final ResourceLocation TEXTURE = HypercrownMod.id("textures/gui/celestial_focusing.png");
    private static final int LENS_X = 104, LENS_Y = 51;
    private static final int OUT_X = 119, OUT_Y = 37, OUT_SIZE = 26;

    private final ForgeAnimation animation = new ForgeAnimation(1000, 1);

    public CelestialFocusingScreen(FocusingCraftingMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 180;
        titleLabelX = 8;
        titleLabelY = 7;
        inventoryLabelX = 8;
        inventoryLabelY = 87;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBg(graphics, partialTick, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        graphics.blit(TEXTURE, x, y, 0, 0, imageWidth, imageHeight);
        CatastropheGem gem = resultGem();
        float alpha = 0;
        float[] c = null;
        if (animation.active()) {
            alpha = 1 - Math.max(0, animation.progress() - 0.5f) * 2;
            int rgb = animation.color();
            c = new float[]{((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f};
        } else if (gem != null) {
            alpha = 0.45f + 0.3f * (float) Math.sin(Util.getMillis() / 300.0);
            c = GemColors.rgb(gem);
        }
        if (c != null && alpha > 0) {
            RenderSystem.enableBlend();
            graphics.setColor(c[0], c[1], c[2], alpha);
            graphics.blit(TEXTURE, x + LENS_X - 9, y + LENS_Y - 9, 176, 0, 18, 18);
            graphics.setColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFD980, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFFCFC4E6, false);
        animation.render(graphics);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int x, int y) {
        super.renderTooltip(graphics, x, y);
        if (menu.getCarried().isEmpty() && hoveredSlot == null
                && isHovering(LENS_X - 12, LENS_Y - 12, 24, 24, x, y)) {
            graphics.renderTooltip(font, Component.translatable("screen.hypercrown.focusing.subtitle"), x, y);
        }
    }

    @Override
    protected void slotClicked(Slot slot, int slotId, int mouseButton, ClickType type) {
        if (slot != null && slotId == FocusingCraftingMenu.RESULT_SLOT && slot.hasItem()
                && slot.getItem().getItem() instanceof CatastropheGemItem gemItem
                && (type == ClickType.QUICK_MOVE || type == ClickType.SWAP
                || (type == ClickType.PICKUP && menu.getCarried().isEmpty()))) {
            List<int[]> sources = new ArrayList<>();
            for (int i = 0; i < FocusingCraftingMenu.GRID_SIZE; i++) {
                Slot input = menu.slots.get(i);
                if (input.hasItem()) sources.add(new int[]{input.x + 8, input.y + 8});
            }
            animation.start(sources, LENS_X, LENS_Y, OUT_X + OUT_SIZE / 2, OUT_Y + OUT_SIZE / 2,
                    new int[]{OUT_X + 2, OUT_Y + 2, OUT_X + OUT_SIZE - 2, OUT_Y + OUT_SIZE - 2},
                    GemColors.rgb(gemItem.gem()));
        }
        super.slotClicked(slot, slotId, mouseButton, type);
    }

    private CatastropheGem resultGem() {
        return menu.slots.get(FocusingCraftingMenu.RESULT_SLOT).getItem().getItem() instanceof CatastropheGemItem g
                ? g.gem() : null;
    }
}
