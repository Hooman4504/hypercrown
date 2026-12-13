package com.hooman.hypercrown.client;

import com.hooman.hypercrown.network.TrackerPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.List;

/**
 * The Tracker Tablet's screen: a copper slate with a radar sweeping on its left and a column of cards on its right:
 * where the Hypercrown and the Dragon Egg are (as the contest's bars say it), then the omen under way, fallen stars,
 * the Old King's Regalia and forged weapons (from {@link TrackerPayload}, sent when it is used). The column scrolls,
 * stopping dead at its ends.
 */
public final class TrackerTabletScreen extends Screen {
    private static final int COPPER = 0xFFC46A3A, COPPER_LIGHT = 0xFFE48E5A, COPPER_DARK = 0xFF6A3018, SCREEN = 0xF0061C19,
            RING = 0xFF13665A, GLOW = 0xFF3FB8A4, GOLD = 0xFFF2C14E, VIOLET = 0xFFB070FF, TEXT = 0xFFDCF2EC, MUTED = 0xFF7FA79E;
    private static final int W = 330, H = 200, CARD_GAP = 6;

    private final TrackerPayload info;
    private final long opened;
    private double scroll, scrollMax;

    private TrackerTabletScreen(TrackerPayload info) {
        super(Component.translatable("screen.hypercrown.tracker.title"));
        this.info = info;
        this.opened = System.currentTimeMillis();
    }

    public static void open(TrackerPayload info) {
        Minecraft.getInstance().setScreen(new TrackerTabletScreen(info));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0x88000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        float t = (System.currentTimeMillis() - opened) / 1000f;
        int x = (width - W) / 2, y = (height - H) / 2;
        // The slate: a copper frame, lit on its top and left, a dark screen inside.
        g.fill(x - 6, y - 6, x + W + 6, y + H + 10, COPPER_DARK);
        g.fill(x - 5, y - 5, x + W + 5, y + H + 9, COPPER);
        g.fill(x - 5, y - 5, x + W + 5, y - 3, COPPER_LIGHT);
        g.fill(x - 5, y - 5, x - 3, y + H + 9, COPPER_LIGHT);
        g.fill(x, y, x + W, y + H, SCREEN);
        // Its redstone button on the chin.
        g.fill(x + W / 2 - 6, y + H + 3, x + W / 2 + 6, y + H + 7, 0xFFC81818);
        g.drawString(font, title, x + 8, y + 7, GLOW, false);

        // The radar: rings, a sweep turning, and the two blips.
        int rx = x + 46, ry = y + 22 + (H - 30) / 2, r = 34;
        for (int ring = 1; ring <= 3; ring++) circle(g, rx, ry, r * ring / 3f, RING);
        g.fill(rx - r, ry, rx + r, ry + 1, RING);
        g.fill(rx, ry - r, rx + 1, ry + r, RING);
        float sweep = t * 2.2f;
        for (int i = 0; i < 18; i++) {
            float a = sweep - i * 0.05f;
            int alpha = (int) (200 * (1 - i / 18f));
            line(g, rx, ry, rx + Mth.cos(a) * r, ry + Mth.sin(a) * r, (alpha << 24) | (GLOW & 0xFFFFFF));
        }
        blip(g, rx + 14, ry - 12, GOLD, t, info.crown().isPresent());
        blip(g, rx - 10, ry + 16, VIOLET, t + 0.7f, info.egg().isPresent());

        // The cards, in a column that scrolls.
        int cx = x + 92, cw = W - 100, top = y + 22, bottom = y + H - 8;
        List<TrackerPayload.Card> cards = new java.util.ArrayList<>();
        if (!info.contest()) {
            cards.add(new TrackerPayload.Card(Component.translatable("screen.hypercrown.tracker.no_contest_title"), GLOW,
                    List.of(Component.translatable("screen.hypercrown.tracker.no_contest"))));
        } else {
            cards.add(new TrackerPayload.Card(Component.translatable("screen.hypercrown.tracker.crown"), GOLD,
                    List.of(info.crown().orElse(Component.translatable("screen.hypercrown.tracker.crown_none")))));
            cards.add(new TrackerPayload.Card(Component.translatable("screen.hypercrown.tracker.egg"), VIOLET,
                    List.of(info.egg().orElse(Component.translatable("screen.hypercrown.tracker.egg_none")))));
        }
        cards.addAll(info.cards());
        g.enableScissor(cx, top, cx + cw + 4, bottom);
        int cy = top - (int) scroll, total = 0;
        for (TrackerPayload.Card c : cards) {
            int h = card(g, cx, cy, cw, c.color() | 0xFF000000, c.title(), c.lines(), top, bottom);
            cy += h + CARD_GAP;
            total += h + CARD_GAP;
        }
        g.disableScissor();
        scrollMax = Math.max(0, total - CARD_GAP - (bottom - top));
        scroll = Mth.clamp(scroll, 0, scrollMax);
        if (scrollMax > 0) {
            int track = bottom - top, thumb = Math.max(12, track * track / (track + (int) scrollMax));
            int thumbY = top + (int) ((track - thumb) * scroll / scrollMax);
            g.fill(cx + cw + 2, top, cx + cw + 3, bottom, RING);
            g.fill(cx + cw + 2, thumbY, cx + cw + 3, thumbY + thumb, GLOW);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Mth.clamp(scroll - scrollY * 16, 0, scrollMax);
        return true;
    }

    /** One card, its lines wrapped; returns its height. Lines outside the column aren't drawn. */
    private int card(GuiGraphics g, int x, int y, int w, int accent, Component head, List<Component> body, int top, int bottom) {
        List<FormattedCharSequence> lines = new java.util.ArrayList<>();
        for (Component line : body) lines.addAll(font.split(line, w - 12));
        int h = 20 + lines.size() * 10;
        if (y + h >= top && y <= bottom) {
            g.fill(x, y, x + w, y + h, 0x60103A34);
            g.fill(x, y, x + 2, y + h, accent);
            g.drawString(font, head, x + 7, y + 5, accent, false);
            int ly = y + 17;
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, x + 7, ly, TEXT, false);
                ly += 10;
            }
        }
        return h;
    }

    /** A blip on the radar, pulsing; dim and still when there is nothing to show. */
    private static void blip(GuiGraphics g, int x, int y, int color, float t, boolean on) {
        if (!on) {
            g.fill(x - 1, y - 1, x + 2, y + 2, 0xFF2E4A44);
            return;
        }
        float pulse = (t * 1.3f) % 1f;
        int ring = 2 + (int) (pulse * 6);
        int alpha = (int) (180 * (1 - pulse));
        circle(g, x + 0.5f, y + 0.5f, ring, (alpha << 24) | (color & 0xFFFFFF));
        g.fill(x - 1, y - 1, x + 2, y + 2, color);
    }

    private static void circle(GuiGraphics g, float cx, float cy, float r, int color) {
        int steps = Math.max(12, (int) (r * 4));
        for (int i = 0; i < steps; i++) {
            float a = Mth.TWO_PI * i / steps;
            int px = Math.round(cx + Mth.cos(a) * r), py = Math.round(cy + Mth.sin(a) * r);
            g.fill(px, py, px + 1, py + 1, color);
        }
    }

    private static void line(GuiGraphics g, float x0, float y0, float x1, float y1, int color) {
        int steps = (int) Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= steps; i++) {
            float f = steps == 0 ? 0 : (float) i / steps;
            int px = Math.round(Mth.lerp(f, x0, x1)), py = Math.round(Mth.lerp(f, y0, y1));
            g.fill(px, py, px + 1, py + 1, color);
        }
    }
}
