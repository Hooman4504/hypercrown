package com.hooman.hypercrown.client;

import com.hooman.hypercrown.network.HyperBookChoicePayload;
import com.hooman.hypercrown.network.HyperBookPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * A Hyper Enchanted Book's choice: three cards side by side, each an enchantment one level past its usual maximum. A
 * click picks one (the book becomes it); the button below draws three new ones for some levels.
 */
public final class HyperBookScreen extends Screen {
    private static final int W = 330, H = 170, CARD_W = 96, CARD_H = 84;
    private static final int PANEL = 0xF0170A1C, EDGE = 0xFF6E2A66, EDGE_LIGHT = 0xFFE888D8, GOLD = 0xFFF2C14E, TEXT = 0xFFF3E6F2, MUTED = 0xFFA98FB0;

    private HyperBookPayload offer;
    private final float[] hover = new float[3];
    private final long opened = System.currentTimeMillis();
    private long dealt = opened;
    private float last = -1;

    private HyperBookScreen(HyperBookPayload offer) {
        super(Component.translatable("item.hypercrown.hyper_enchanted_book"));
        this.offer = offer;
    }

    /** Opens it, or deals the new offers into it if it is open. */
    public static void open(HyperBookPayload offer) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof HyperBookScreen screen) {
            screen.offer = offer;
            screen.dealt = System.currentTimeMillis();
            screen.rebuildWidgets();
        } else mc.setScreen(new HyperBookScreen(offer));
    }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2; }

    private int cardX(int i) {
        int n = offer.names().size(), gap = 9, total = n * CARD_W + (n - 1) * gap;
        return left() + (W - total) / 2 + i * (CARD_W + gap);
    }

    @Override
    protected void init() {
        Component label = Component.translatable("screen.hypercrown.hyper_book.reroll", offer.rerollLevels());
        Button reroll = addRenderableWidget(Button.builder(label, b -> PacketDistributor.sendToServer(new HyperBookChoicePayload(-1)))
                .bounds(left() + W / 2 - 124, top() + H - 28, 160, 20).build());
        reroll.active = offer.canReroll();
        addRenderableWidget(Button.builder(Component.translatable("screen.hypercrown.hyper_book.close"), b -> onClose())
                .bounds(left() + W / 2 + 42, top() + H - 28, 82, 20).build());
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xA0000000);
        int x = left(), y = top();
        GuiShapes.glow(g, x + W / 2f, y + H / 2f, W * 0.8f, 0x30B63AA8, 0x00B63AA8);
        g.fill(x - 2, y - 2, x + W + 2, y + H + 2, EDGE);
        g.fill(x - 1, y - 1, x + W + 1, y, EDGE_LIGHT);
        g.fill(x, y, x + W, y + H, PANEL);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        float t = (System.currentTimeMillis() - opened) / 50f;
        float dt = last < 0 ? 0 : t - last;
        last = t;
        int x = left(), y = top();
        g.drawCenteredString(font, title, x + W / 2, y + 8, GOLD);
        g.drawCenteredString(font, Component.translatable("screen.hypercrown.hyper_book.hint"), x + W / 2, y + 20, MUTED);
        float since = (System.currentTimeMillis() - dealt) / 50f;
        for (int i = 0; i < offer.names().size(); i++) {
            int cx = cardX(i), cy = y + 36;
            boolean over = mouseX >= cx && mouseX < cx + CARD_W && mouseY >= cy && mouseY < cy + CARD_H;
            hover[i] += ((over ? 1 : 0) - hover[i]) * (1 - (float) Math.exp(-dt * 0.4f));
            // Each card deals in a moment after the one before.
            float in = Mth.clamp((since - i * 3) / 6f, 0, 1);
            float e = 1 - (1 - in) * (1 - in) * (1 - in);
            int dy = Math.round((1 - e) * 10 - hover[i] * 2);
            float h = hover[i];
            if (h > 0.01f) GuiShapes.glow(g, cx + CARD_W / 2f, cy + CARD_H / 2f + dy, CARD_W * 0.75f, GuiShapes.fade(0xFFE888D8, 0.25f * h), 0x00E888D8);
            g.fill(cx, cy + dy, cx + CARD_W, cy + CARD_H + dy, GuiShapes.fade(0xFF2A1030, Math.max(0.05f, e)));
            int edge = GuiShapes.fade(h > 0.5f ? GOLD : EDGE_LIGHT, (0.35f + 0.6f * h) * e);
            g.fill(cx, cy + dy, cx + CARD_W, cy + dy + 1, edge);
            g.fill(cx, cy + CARD_H - 1 + dy, cx + CARD_W, cy + CARD_H + dy, edge);
            g.fill(cx, cy + 1 + dy, cx + 1, cy + CARD_H - 1 + dy, edge);
            g.fill(cx + CARD_W - 1, cy + 1 + dy, cx + CARD_W, cy + CARD_H - 1 + dy, edge);
            // The chevron rising past its bar, as on the book.
            int mx = cx + CARD_W / 2, my = cy + 14 + dy;
            float bob = Mth.sin(t * 0.12f + i) * 1.5f * (0.4f + h);
            for (int k = 0; k < 4; k++) {
                int py = Math.round(my + k - bob);
                g.fill(mx - k, py, mx - k + 1, py + 1, GuiShapes.fade(GOLD, e));
                g.fill(mx + k, py, mx + k + 1, py + 1, GuiShapes.fade(GOLD, e));
            }
            g.fill(mx - 5, my + 6, mx + 6, my + 7, GuiShapes.fade(0xFFB8862A, e));
            List<FormattedCharSequence> lines = font.split(offer.names().get(i).copy().withStyle(s -> s.withColor(0xFFFFFF)), CARD_W - 10);
            int ly = cy + 30 + dy;
            for (FormattedCharSequence line : lines) {
                g.drawCenteredString(font, line, mx, ly, GuiShapes.fade(TEXT, e));
                ly += 10;
            }
            g.drawCenteredString(font, offer.usual().get(i), mx, cy + CARD_H - 14 + dy, GuiShapes.fade(MUTED, e));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (int i = 0; i < offer.names().size(); i++) {
            int cx = cardX(i), cy = top() + 36;
            if (button == 0 && mouseX >= cx && mouseX < cx + CARD_W && mouseY >= cy && mouseY < cy + CARD_H) {
                PacketDistributor.sendToServer(new HyperBookChoicePayload(i));
                onClose();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
