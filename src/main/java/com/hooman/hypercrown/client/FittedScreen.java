package com.hooman.hypercrown.client;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A screen that always fits its window. Each screen says the smallest size, in GUI pixels, its layout needs; when the
 * player's GUI scale makes the window smaller than that (GUI scale 4 on a 1080p window is 480x270), the screen draws
 * itself at the largest whole GUI scale that does fit, so text stays crisp, and it never runs off the edges. At GUI
 * scales that already fit, nothing changes.
 *
 * <p>Subclasses lay out in {@link #layout()} and draw in {@link #renderFitted}, in the screen's own coordinates
 * ({@link #width} and {@link #height} are those); mouse input arrives already converted. A scissor must go through
 * {@link #scissor}, since vanilla's ignores the scaling.
 */
public abstract class FittedScreen extends Screen {
    /** Screen pixels per GUI pixel of the player's own scale: 1 when it fits, less when this screen shrank itself. */
    protected float fit = 1f;

    protected FittedScreen(Component title) {
        super(title);
    }

    /** The smallest width and height, in GUI pixels, this screen's layout works at. */
    protected abstract int minWidth();
    protected abstract int minHeight();

    /** Builds the widgets for the current {@link #width} and {@link #height}. */
    protected abstract void layout();

    /** The whole GUI scale this screen draws at: the player's, or the largest smaller one at which it fits. */
    public static int effectiveScale(Window window, int minWidth, int minHeight) {
        int chosen = (int) Math.round(window.getGuiScale());
        int fits = (int) Math.floor(Math.min(window.getWidth() / (double) minWidth, window.getHeight() / (double) minHeight));
        return Math.max(1, Math.min(chosen, fits));
    }

    @Override
    protected final void init() {
        Window window = minecraft.getWindow();
        int scale = effectiveScale(window, minWidth(), minHeight());
        fit = (float) (scale / window.getGuiScale());
        width = (int) Math.ceil(window.getWidth() / (double) scale);
        height = (int) Math.ceil(window.getHeight() / (double) scale);
        layout();
    }

    @Override
    public final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.pose().pushPose();
        graphics.pose().scale(fit, fit, 1);
        renderFitted(graphics, (int) (mouseX / fit), (int) (mouseY / fit), partialTick);
        graphics.pose().popPose();
    }

    /** Draws the screen in its own coordinates. By default: the background and the widgets. */
    protected void renderFitted(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    /** A scissor in this screen's coordinates. */
    protected void scissor(GuiGraphics graphics, int x0, int y0, int x1, int y1) {
        graphics.enableScissor(Math.round(x0 * fit), Math.round(y0 * fit), Math.round(x1 * fit), Math.round(y1 * fit));
    }

    @Override
    public final boolean mouseClicked(double mouseX, double mouseY, int button) {
        return fittedMouseClicked(mouseX / fit, mouseY / fit, button);
    }

    @Override
    public final boolean mouseReleased(double mouseX, double mouseY, int button) {
        return fittedMouseReleased(mouseX / fit, mouseY / fit, button);
    }

    @Override
    public final boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return fittedMouseDragged(mouseX / fit, mouseY / fit, button, dragX / fit, dragY / fit);
    }

    @Override
    public final boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return fittedMouseScrolled(mouseX / fit, mouseY / fit, scrollX, scrollY);
    }

    @Override
    public final void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX / fit, mouseY / fit);
    }

    @Override
    public final boolean isMouseOver(double mouseX, double mouseY) {
        return super.isMouseOver(mouseX / fit, mouseY / fit);
    }

    protected boolean fittedMouseClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button);
    }

    protected boolean fittedMouseReleased(double mouseX, double mouseY, int button) {
        return super.mouseReleased(mouseX, mouseY, button);
    }

    protected boolean fittedMouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    protected boolean fittedMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
