package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.client.fx.GemColors;
import com.hooman.hypercrown.forge.CrownForgeMenu;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.item.CrownForgedWeaponItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Crown Forge panel: three inputs on a socket plate, an arrow channel and a gold-framed output. The world stays
 * visible around the panel. Taking a forged weapon plays {@link ForgeAnimation}; the craft itself is unchanged and
 * server-authoritative.
 */
public final class CrownForgeScreen extends AbstractContainerScreen<CrownForgeMenu> {
    private static final ResourceLocation TEXTURE = HypercrownMod.id("textures/gui/crown_forge.png");
    private static final int ARROW_X = 99, ARROW_Y = 45, ARROW_W = 24, ARROW_H = 15;
    private static final int OUT_X = 124, OUT_Y = 39, OUT_SIZE = 26;
    private static final String[] GHOST_KEYS = {"gem", "weapon", "catalyst"};

    private final ForgeAnimation animation = new ForgeAnimation(1300, 3);
    private Component forgedName = Component.empty();

    public CrownForgeScreen(CrownForgeMenu menu, Inventory inventory, Component title) {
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
        // No dimming: the panel floats over the world (the forge is the crown's, not a block's).
        renderBg(graphics, partialTick, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        graphics.blit(TEXTURE, x, y, 0, 0, imageWidth, imageHeight);

        RenderSystem.enableBlend();
        // ghost icons in empty inputs
        for (int i = 0; i < CrownForgeMenu.INPUT_SLOTS; i++) {
            Slot slot = menu.slots.get(i);
            if (!slot.hasItem()) graphics.blit(TEXTURE, x + slot.x, y + slot.y, 176 + 16 * i, 0, 16, 16);
        }

        // arrow channel: fills during the animation, otherwise breathes in the recipe's gem colour
        CrownWeaponKind recipe = recipe();
        float fill = animation.channelFill();
        int color = animation.active() ? animation.color() : recipe != null ? GemColors.argb(recipe.gem()) : 0;
        float alpha = 0;
        if (fill >= 0) {
            alpha = 1;
        } else if (recipe != null) {
            fill = 1;
            alpha = 0.55f + 0.35f * (float) Math.sin(Util.getMillis() / 260.0);
        }
        if (alpha > 0 && fill > 0) {
            graphics.setColor(((color >> 16) & 0xFF) / 255f, ((color >> 8) & 0xFF) / 255f, (color & 0xFF) / 255f, alpha);
            graphics.blit(TEXTURE, x + ARROW_X, y + ARROW_Y, 176, 16, Math.max(1, Math.round(ARROW_W * fill)), ARROW_H);
            graphics.setColor(1, 1, 1, 1);
        }
        // ready glow inside the output frame
        if (recipe != null && !animation.active()) {
            int a = Math.round(40 + 30 * (float) Math.sin(Util.getMillis() / 260.0));
            int c = (a << 24) | (color & 0xFFFFFF);
            int x0 = x + OUT_X + 2, y0 = y + OUT_Y + 2, x1 = x + OUT_X + OUT_SIZE - 2, y1 = y + OUT_Y + OUT_SIZE - 2;
            graphics.fill(x0, y0, x1, y0 + 1, c);
            graphics.fill(x0, y1 - 1, x1, y1, c);
            graphics.fill(x0, y0 + 1, x0 + 1, y1 - 1, c);
            graphics.fill(x1 - 1, y0 + 1, x1, y1 - 1, c);
        }
        RenderSystem.disableBlend();
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFD980, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFFCFC4E6, false);

        Component status;
        int statusColor;
        CrownWeaponKind recipe = recipe();
        if (animation.active()) {
            status = Component.translatable("screen.hypercrown.crown_forge.forged", forgedName);
            statusColor = 0xFFFFD980;
        } else if (recipe != null) {
            status = Component.translatable("screen.hypercrown.crown_forge.ready", recipe.outputStack().getHoverName());
            statusColor = lighten(GemColors.argb(recipe.gem()));
        } else if (inputsFull()) {
            status = Component.translatable("screen.hypercrown.crown_forge.invalid");
            statusColor = 0xFFE07A6E;
        } else {
            status = Component.translatable("screen.hypercrown.crown_forge.hint");
            statusColor = 0xFF8E83A8;
        }
        graphics.drawCenteredString(font, status, imageWidth / 2, 71, statusColor);

        animation.render(graphics);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int x, int y) {
        super.renderTooltip(graphics, x, y);
        if (menu.getCarried().isEmpty() && hoveredSlot != null && !hoveredSlot.hasItem()) {
            int index = menu.slots.indexOf(hoveredSlot);
            if (index >= 0 && index < CrownForgeMenu.INPUT_SLOTS)
                graphics.renderTooltip(font, Component.translatable("screen.hypercrown.crown_forge." + GHOST_KEYS[index]), x, y);
        }
    }

    @Override
    protected void slotClicked(Slot slot, int slotId, int mouseButton, ClickType type) {
        if (slot != null && slotId == CrownForgeMenu.RESULT_SLOT && slot.hasItem() && takes(type)
                && slot.getItem().getItem() instanceof CrownForgedWeaponItem weapon) {
            List<int[]> sources = new ArrayList<>();
            for (int i = 0; i < CrownForgeMenu.INPUT_SLOTS; i++) {
                Slot input = menu.slots.get(i);
                sources.add(new int[]{input.x + 8, input.y + 8});
            }
            forgedName = slot.getItem().getHoverName();
            animation.start(sources, ARROW_X + 11, ARROW_Y + 7, OUT_X + OUT_SIZE / 2, OUT_Y + OUT_SIZE / 2,
                    new int[]{OUT_X + 2, OUT_Y + 2, OUT_X + OUT_SIZE - 2, OUT_Y + OUT_SIZE - 2},
                    GemColors.rgb(weapon.kind().gem()));
        }
        super.slotClicked(slot, slotId, mouseButton, type);
    }

    private boolean takes(ClickType type) {
        return type == ClickType.QUICK_MOVE || type == ClickType.SWAP
                || (type == ClickType.PICKUP && menu.getCarried().isEmpty());
    }

    private CrownWeaponKind recipe() {
        ItemStack result = menu.slots.get(CrownForgeMenu.RESULT_SLOT).getItem();
        return result.getItem() instanceof CrownForgedWeaponItem weapon ? weapon.kind() : null;
    }

    private boolean inputsFull() {
        for (int i = 0; i < CrownForgeMenu.INPUT_SLOTS; i++) if (!menu.slots.get(i).hasItem()) return false;
        return true;
    }

    /** Lifts dark gem colours (Shadow Amethyst, Void Emerald) so the status text stays readable. */
    static int lighten(int argb) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        r = r + (255 - r) * 2 / 5; g = g + (255 - g) * 2 / 5; b = b + (255 - b) * 2 / 5;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
