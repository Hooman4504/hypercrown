package com.hooman.hypercrown.client;

import com.hooman.hypercrown.bot.FightReport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * The report on a round with a sparring bot: you and it side by side, health over time with hits, crits, moves and
 * items marked (yours above the graph, its below; hover the graph for the numbers at that moment), and what to work on.
 */
public final class FightReportScreen extends FittedScreen {
    private static final int W = 440, H = 350;
    private static final int YOU = 0xFF4FC3F7, THEM = 0xFFEF5350;
    private static final int[] KIND = {0xFFFFFFFF, 0xFFFFC107, 0xFFB388FF, 0xFF66BB6A, 0xFFFFEB3B, 0xFFFF7043, 0xFF90A4AE};

    private final FightReport report;
    private final List<FightReport.Advice> tips;
    private int x0, y0;

    public FightReportScreen(FightReport report) {
        super(Component.translatable("screen.hypercrown.fight.title"));
        this.report = report;
        this.tips = report.tips();
    }

    public static void open(FightReport report) {
        Minecraft.getInstance().setScreen(new FightReportScreen(report));
    }

    @Override protected int minWidth() { return W + 8; }
    @Override protected int minHeight() { return H + 8; }

    @Override
    protected void layout() {
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(x0 + W / 2 - 50, y0 + H - 24, 100, 18).build());
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void renderFitted(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0x90000000);
        g.fill(x0, y0, x0 + W, y0 + H, 0xF0101018);
        g.renderOutline(x0, y0, W, H, 0xFF3A3A4A);
        FightReport r = report;

        String outcome = r.outcome == FightReport.WON ? "won" : r.outcome == FightReport.LOST ? "lost" : "ended";
        int colour = r.outcome == FightReport.WON ? 0xFF66BB6A : r.outcome == FightReport.LOST ? 0xFFEF5350 : 0xFFFFC107;
        g.drawCenteredString(font, Component.translatable("screen.hypercrown.fight.heading." + outcome, r.them.name, FightReport.time(r.ticks)), x0 + W / 2, y0 + 7, colour);
        String cause = font.plainSubstrByWidth(r.cause, W - 20);
        g.drawCenteredString(font, cause, x0 + W / 2, y0 + 19, 0xFF9E9E9E);

        stats(g, x0 + 8, y0 + 34);
        graph(g, x0 + 234, y0 + 50, 196, 100, mouseX, mouseY);

        // What to work on.
        int ty = y0 + 210;
        g.drawString(font, Component.translatable("screen.hypercrown.fight.tips"), x0 + 8, ty, 0xFFFFFFFF);
        ty += 12;
        for (int i = 0; i < tips.size() && ty < y0 + H - 34; i++) {
            boolean good = tips.get(i).good();
            g.drawString(font, good ? "✔" : "•", x0 + 10, ty, good ? 0xFF66BB6A : 0xFFFFC107);
            for (FormattedCharSequence line : font.split(tips.get(i).text(), W - 30)) {
                if (ty >= y0 + H - 34) break;
                g.drawString(font, line, x0 + 20, ty, 0xFFE0E0E0);
                ty += 10;
            }
            ty += 2;
        }
        super.renderFitted(g, mouseX, mouseY, partial);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // Drawn in renderFitted, under the panel (Screen.render would draw it over).
    }

    private void stats(GuiGraphics g, int x, int y) {
        FightReport.Side a = report.you, b = report.them;
        int cYou = x + 124, cThem = x + 182;
        g.drawCenteredString(font, Component.translatable("screen.hypercrown.fight.you"), cYou, y, YOU);
        g.drawCenteredString(font, font.plainSubstrByWidth(b.name, 84), cThem, y, THEM);
        y += 12;
        List<String[]> rows = new ArrayList<>();
        rows.add(row("damage", one(a.damage), one(b.damage)));
        rows.add(row("hits", a.hits + "", b.hits + ""));
        rows.add(row("crits", a.crits + "", b.crits + ""));
        rows.add(row("sprint_hits", a.sprintHits + "", b.sprintHits + ""));
        rows.add(row("charged", pct(a.fullShare(), a.hits), pct(b.fullShare(), b.hits)));
        rows.add(row("misses", a.misses() + "/" + a.swings, b.misses() + "/" + b.swings));
        rows.add(row("combo", a.longestCombo + "", b.longestCombo + ""));
        rows.add(row("blocked", a.blocked + "", b.blocked + ""));
        rows.add(row("shields_broken", a.shieldsBroken + "", b.shieldsBroken + ""));
        rows.add(row("moves", total(a) + "", total(b) + ""));
        rows.add(row("other_damage", one(a.ranged + a.blast + a.other), one(b.ranged + b.blast + b.other)));
        rows.add(row("fall", one(a.fall), one(b.fall)));
        rows.add(row("items", items(a), items(b)));
        for (int i = 0; i < rows.size(); i++) {
            String[] row = rows.get(i);
            if (i % 2 == 0) g.fill(x - 2, y - 1, x + 216, y + 9, 0x20FFFFFF);
            g.drawString(font, Component.translatable("screen.hypercrown.fight.stat." + row[0]), x, y, 0xFFBDBDBD);
            g.drawCenteredString(font, row[1], cYou, y, 0xFFFFFFFF);
            g.drawCenteredString(font, row[2], cThem, y, 0xFFFFFFFF);
            y += 10;
        }
        // How far apart they were.
        int total = Math.max(1, report.close + report.mid + report.far);
        y += 3;
        g.drawString(font, Component.translatable("screen.hypercrown.fight.range"), x, y, 0xFFBDBDBD);
        int bx = x + 70, bw = 140;
        int c = bw * report.close / total, m = bw * report.mid / total;
        g.fill(bx, y, bx + c, y + 8, 0xFFEF5350);
        g.fill(bx + c, y, bx + c + m, y + 8, 0xFFFFC107);
        g.fill(bx + c + m, y, bx + bw, y + 8, 0xFF607D8B);
        y += 10;
        g.drawString(font, Component.translatable("screen.hypercrown.fight.range_key", Math.round(100f * report.close / total),
                Math.round(100f * report.mid / total), Math.round(100f * report.far / total)), bx, y, 0xFF9E9E9E);
    }

    private void graph(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY) {
        FightReport r = report;
        g.drawString(font, Component.translatable("screen.hypercrown.fight.graph"), x, y - 12, 0xFFFFFFFF);
        g.fill(x, y, x + w, y + h, 0x60000000);
        g.renderOutline(x - 1, y - 1, w + 2, h + 2, 0xFF3A3A4A);
        for (int i = 1; i < 4; i++) g.fill(x, y + h * i / 4, x + w, y + h * i / 4 + 1, 0x18FFFFFF);
        int ticks = Math.max(1, r.ticks);
        // Marks: yours along the top, its along the bottom.
        for (FightReport.Mark mark : r.marks) {
            int mx = x + Math.min(w - 1, mark.tick() * w / ticks);
            int colour = KIND[Mth.clamp(mark.kind(), 0, KIND.length - 1)];
            int len = mark.kind() == FightReport.HIT ? 3 : 5;
            if (mark.side() == 0) g.fill(mx, y, mx + 1, y + len, colour);
            else g.fill(mx, y + h - len, mx + 1, y + h, colour);
        }
        line(g, x, y, w, h, ticks, true, YOU);
        line(g, x, y, w, h, ticks, false, THEM);
        // Legend.
        int ly = y + h + 4;
        int lx = x;
        lx = legend(g, lx, ly, YOU, Component.translatable("screen.hypercrown.fight.you"));
        lx = legend(g, lx, ly, THEM, Component.literal(font.plainSubstrByWidth(r.them.name, 70)));
        ly += 11;
        lx = x;
        String[] kinds = {"hit", "crit", "move", "item", "totem", "blast", "block"};
        for (int i = 0; i < kinds.length; i++) {
            if (i == 4) { ly += 10; lx = x; }
            lx = legend(g, lx, ly, KIND[i], Component.translatable("screen.hypercrown.fight.mark." + kinds[i]));
        }
        // Hover: the moment under the mouse.
        if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h && !r.health.isEmpty()) {
            int tick = (mouseX - x) * ticks / w;
            g.fill(mouseX, y, mouseX + 1, y + h, 0x60FFFFFF);
            FightReport.Sample s = at(tick);
            g.renderTooltip(font, List.of(Component.literal(FightReport.time(tick)).getVisualOrderText(),
                    Component.translatable("screen.hypercrown.fight.hover", one(s.you()), one(s.them())).getVisualOrderText()), mouseX, mouseY);
        }
    }

    private int legend(GuiGraphics g, int x, int y, int colour, Component label) {
        g.fill(x, y + 2, x + 6, y + 6, colour);
        g.drawString(font, label, x + 9, y, 0xFFBDBDBD);
        return x + 9 + font.width(label) + 8;
    }

    private void line(GuiGraphics g, int x, int y, int w, int h, int ticks, boolean you, int colour) {
        float max = Math.max(1, you ? report.maxYou : report.maxThem);
        int prev = -1;
        for (int px = 0; px < w; px++) {
            FightReport.Sample s = at(px * ticks / w);
            float hp = you ? s.you() : s.them();
            int py = y + h - 1 - Math.round(Mth.clamp(hp / max, 0, 1) * (h - 2));
            if (prev < 0) prev = py;
            g.fill(x + px, Math.min(prev, py), x + px + 1, Math.max(prev, py) + 1, colour);
            prev = py;
        }
    }

    /** Health at a tick, between the samples either side. */
    private FightReport.Sample at(int tick) {
        List<FightReport.Sample> list = report.health;
        if (list.isEmpty()) return new FightReport.Sample(tick, report.maxYou, report.maxThem);
        FightReport.Sample before = list.get(0);
        for (FightReport.Sample s : list) {
            if (s.tick() >= tick) {
                if (s.tick() == before.tick()) return s;
                float t = (tick - before.tick()) / (float) (s.tick() - before.tick());
                return new FightReport.Sample(tick, Mth.lerp(t, before.you(), s.you()), Mth.lerp(t, before.them(), s.them()));
            }
            before = s;
        }
        return before;
    }

    private static String[] row(String key, String a, String b) { return new String[]{key, a, b}; }
    private static String one(float v) { return String.format("%.1f", v); }
    private static String pct(float share, int of) { return of == 0 ? "-" : Math.round(share * 100) + "%"; }
    private static int total(FightReport.Side s) { return s.moves.values().stream().mapToInt(Integer::intValue).sum(); }

    private static String items(FightReport.Side s) {
        return s.gapples + "/" + s.pearls + "/" + s.totems;
    }
}
