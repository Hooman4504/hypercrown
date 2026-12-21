package com.hooman.hypercrown.client;

import com.hooman.hypercrown.event.Trackables;
import com.hooman.hypercrown.network.TrackerPayload;
import com.hooman.hypercrown.network.TrackerPinPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Tracker Tablet's screen: a copper slate with tabs along its top (the contest, the world, relics, your team), the
 * radar on its left with a legend of what is pinned to it, and the open tab's cards on its right (from
 * {@link TrackerPayload}, sent when it is used and each second while it's held in the offhand). A card with places on
 * it has a pin in its corner: pinned (up to {@link Trackables#MAX_PINS}), its places show on the radar, here and on the
 * tablet held in the offhand. The pins are kept on the tablet. The column scrolls, stopping dead at its ends.
 */
public final class TrackerTabletScreen extends Screen {
    private static final int COPPER = 0xFFC46A3A, COPPER_LIGHT = 0xFFE48E5A, COPPER_DARK = 0xFF6A3018, SCREEN = 0xF0061C19,
            RING = 0xFF13665A, GLOW = 0xFF3FB8A4, TEXT = 0xFFDCF2EC, MUTED = 0xFF7FA79E;
    private static final int W = 340, H = 210, CARD_GAP = 6, LEFT = 100, TAB_W = 50;
    /** The tab last looked at, kept between openings. */
    private static String lastTab = TrackerPayload.CONTEST;

    private TrackerPayload info;
    private final long opened;
    private double scroll, scrollMax;
    private String tab = lastTab;
    /** The pins as clicked here, until the tablet in hand catches up. */
    private @Nullable List<String> localPins;
    private record Hit(int x0, int y0, int x1, int y1, String id) {
        boolean in(double x, double y) { return x >= x0 && x < x1 && y >= y0 && y < y1; }
    }
    private final List<Hit> pinHits = new ArrayList<>(), tabHits = new ArrayList<>();

    private TrackerTabletScreen(TrackerPayload info) {
        super(Component.translatable("screen.hypercrown.tracker.title"));
        this.info = info;
        this.opened = System.currentTimeMillis();
    }

    public static void open(TrackerPayload info) {
        Minecraft.getInstance().setScreen(new TrackerTabletScreen(info));
    }

    /** Fresh cards while the screen is open. */
    public void update(TrackerPayload info) {
        this.info = info;
    }

    /** Opens on this tab (for the screenshots). */
    public void showTab(String tab) {
        this.tab = lastTab = tab;
        scroll = 0;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0x88000000);
    }

    private ItemStack tablet() {
        return minecraft == null || minecraft.player == null ? ItemStack.EMPTY : Trackables.tabletInHand(minecraft.player);
    }

    private List<String> pins() {
        if (localPins != null) return localPins;
        ItemStack tablet = tablet();
        return tablet.isEmpty() ? Trackables.DEFAULT_PINS : Trackables.pins(tablet);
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

        // The tabs.
        tabHits.clear();
        int tx = x + W - 8 - TAB_W * TrackerPayload.CATEGORIES.size();
        for (String category : TrackerPayload.CATEGORIES) {
            boolean on = category.equals(tab), over = mouseX >= tx && mouseX < tx + TAB_W - 2 && mouseY >= y + 4 && mouseY < y + 17;
            g.fill(tx, y + 4, tx + TAB_W - 2, y + 17, on ? 0xFF13665A : over ? 0x6013665A : 0x30103A34);
            if (on) g.fill(tx, y + 16, tx + TAB_W - 2, y + 17, GLOW);
            Component label = Component.translatable("screen.hypercrown.tracker.tab." + category);
            g.drawString(font, label, tx + (TAB_W - 2 - font.width(label)) / 2, y + 7, on ? TEXT : MUTED, false);
            tabHits.add(new Hit(tx, y + 4, tx + TAB_W - 2, y + 17, category));
            tx += TAB_W;
        }

        // The radar: rings, a sweep turning, and the pinned places around you.
        int rx = x + LEFT / 2 - 2, ry = y + 66, r = 38;
        for (int ring = 1; ring <= 3; ring++) circle(g, rx, ry, r * ring / 3f, RING);
        g.fill(rx - r, ry, rx + r, ry + 1, RING);
        g.fill(rx, ry - r, rx + 1, ry + r, RING);
        float sweep = t * 2.2f;
        for (int i = 0; i < 18; i++) {
            float a = sweep - i * 0.05f;
            int alpha = (int) (200 * (1 - i / 18f));
            line(g, rx, ry, rx + Mth.cos(a) * r, ry + Mth.sin(a) * r, (alpha << 24) | (GLOW & 0xFFFFFF));
        }
        List<TrackerPayload.Card> pinned = new ArrayList<>();
        List<String> pins = pins();
        for (TrackerPayload.Card card : info.cards()) if (!card.spots().isEmpty() && pins.contains(card.id())) pinned.add(card);
        List<TabletRadar.Blip> blips = minecraft.player == null ? List.of() : TabletRadar.blips(pinned, minecraft.player);
        TabletRadar.Blip hovered = null;
        int k = 0;
        for (TabletRadar.Blip b : blips) {
            int bx = Math.round(rx + b.x() * r), by = Math.round(ry + b.y() * r);
            float cell = b.cell() * r;
            if (!b.rim() && cell >= 3) circle(g, bx + 0.5f, by + 0.5f, Math.min(cell, r), 0x50000000 | (b.color() & 0xFFFFFF));
            if (b.rim()) {
                line(g, bx, by, rx + b.x() * (r + 4), ry + b.y() * (r + 4), 0xFF000000 | b.color());
                g.fill(bx - 1, by - 1, bx + 2, by + 2, 0xFF000000 | b.color());
            } else blip(g, bx, by, 0xFF000000 | b.color(), t + k * 0.3f);
            if (Math.abs(mouseX - bx) <= 3 && Math.abs(mouseY - by) <= 3) hovered = b;
            k++;
        }
        g.fill(rx - 1, ry - 2, rx + 2, ry + 2, TEXT); // you

        // The legend: what is pinned, and how far.
        int ly = ry + r + 8;
        List<TabletRadar.Pinned> legend = TabletRadar.legend(pinned, blips);
        if (legend.isEmpty()) {
            for (FormattedCharSequence line : font.split(Component.translatable("screen.hypercrown.tracker.pin_hint"), LEFT - 12)) {
                g.drawString(font, line, x + 8, ly, MUTED, false);
                ly += 10;
            }
        }
        for (TabletRadar.Pinned p : legend) {
            g.fill(x + 8, ly + 2, x + 12, ly + 6, 0xFF000000 | p.color());
            // A long name wraps to a second line rather than being cut.
            List<FormattedCharSequence> name = font.split(p.title(), LEFT - 20);
            for (int i = 0; i < Math.min(2, name.size()); i++) g.drawString(font, name.get(i), x + 16, ly + 10 * i, TEXT, false);
            ly += 10 * Math.min(2, name.size());
            for (FormattedCharSequence line : font.split(TabletRadar.distance(p), LEFT - 20)) {
                g.drawString(font, line, x + 16, ly, p.nearest() == null ? MUTED : 0xFF000000 | p.color(), false);
                ly += 10;
            }
            ly += 3;
        }
        g.fill(x + LEFT - 4, y + 22, x + LEFT - 3, y + H - 8, RING);

        // The open tab's cards, in a column that scrolls.
        int cx = x + LEFT + 4, cw = W - LEFT - 12, top = y + 24, bottom = y + H - 8;
        List<TrackerPayload.Card> cards = new ArrayList<>();
        for (TrackerPayload.Card c : info.cards()) if (c.category().equals(tab)) cards.add(c);
        if (cards.isEmpty()) cards.add(new TrackerPayload.Card("", tab, Component.translatable("screen.hypercrown.tracker.tab." + tab), GLOW,
                List.of(Component.translatable("screen.hypercrown.tracker.empty"))));
        pinHits.clear();
        Component tip = null;
        g.enableScissor(cx, top, cx + cw + 4, bottom);
        int cy = top - (int) scroll, total = 0;
        for (TrackerPayload.Card c : cards) {
            int h = card(g, cx, cy, cw, c.color() | 0xFF000000, c.title(), c.lines(), top, bottom);
            if (!c.spots().isEmpty() && cy + 3 >= top - 10 && cy + 3 < bottom) {
                boolean on = pins.contains(c.id());
                int px = cx + cw - 13, py = cy + 4;
                boolean over = mouseX >= px && mouseX < px + 9 && mouseY >= py && mouseY < py + 9 && mouseY >= top && mouseY < bottom;
                pin(g, px + 4, py + 4, on, over, c.color() | 0xFF000000);
                pinHits.add(new Hit(px, Math.max(py, top), px + 9, Math.min(py + 9, bottom), c.id()));
                if (over) tip = Component.translatable(on ? "screen.hypercrown.tracker.unpin" : "screen.hypercrown.tracker.pin");
            }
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
        if (tip != null) g.renderTooltip(font, tip, mouseX, mouseY);
        else if (hovered != null) {
            TabletRadar.Pinned near = new TabletRadar.Pinned(hovered.spot().label(), hovered.color(), hovered, false);
            g.renderComponentTooltip(font, List.of(hovered.spot().label(), TabletRadar.distance(near)), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (Hit hit : tabHits) {
            if (!hit.in(mouseX, mouseY) || hit.id().equals(tab)) continue;
            showTab(hit.id());
            click(1.4f);
            return true;
        }
        for (Hit hit : pinHits) {
            if (!hit.in(mouseX, mouseY)) continue;
            List<String> pins = new ArrayList<>(pins());
            boolean pinned = !pins.contains(hit.id());
            if (pinned && pins.size() >= Trackables.MAX_PINS) {
                if (minecraft.player != null) minecraft.player.displayClientMessage(
                        Component.translatable("message.hypercrown.tracker.pins_full", Trackables.MAX_PINS).withStyle(net.minecraft.ChatFormatting.RED), true);
                click(0.6f);
                return true;
            }
            if (pinned) pins.add(hit.id());
            else pins.remove(hit.id());
            localPins = List.copyOf(pins);
            PacketDistributor.sendToServer(new TrackerPinPayload(hit.id(), pinned));
            click(pinned ? 1.8f : 1.2f);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void click(float pitch) {
        if (minecraft != null && minecraft.player != null) minecraft.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.3f, pitch);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Mth.clamp(scroll - scrollY * 16, 0, scrollMax);
        return true;
    }

    /** One card, its lines wrapped; returns its height. Lines outside the column aren't drawn. */
    private int card(GuiGraphics g, int x, int y, int w, int accent, Component head, List<Component> body, int top, int bottom) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Component line : body) lines.addAll(font.split(line, w - 12));
        int h = 20 + lines.size() * 10;
        if (y + h >= top && y <= bottom) {
            g.fill(x, y, x + w, y + h, 0x60103A34);
            g.fill(x, y, x + 2, y + h, accent);
            g.drawString(font, font.plainSubstrByWidth(head.getString(), w - 26), x + 7, y + 5, accent, false);
            int ly = y + 17;
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, x + 7, ly, TEXT, false);
                ly += 10;
            }
        }
        return h;
    }

    /** A card's pin: a diamond, filled in the card's colour when pinned. */
    private static void pin(GuiGraphics g, int cx, int cy, boolean on, boolean over, int color) {
        int edge = on ? color : over ? TEXT : MUTED;
        for (int d = -4; d <= 4; d++) {
            int half = 4 - Math.abs(d);
            if (on || over) g.fill(cx - half, cy + d, cx + half + 1, cy + d + 1, on ? color : 0x40DCF2EC);
            g.fill(cx - half, cy + d, cx - half + 1, cy + d + 1, edge);
            g.fill(cx + half, cy + d, cx + half + 1, cy + d + 1, edge);
        }
        if (on) g.fill(cx, cy, cx + 1, cy + 1, 0xFF061C19);
    }

    /** A blip on the radar, pulsing. */
    private static void blip(GuiGraphics g, int x, int y, int color, float t) {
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
