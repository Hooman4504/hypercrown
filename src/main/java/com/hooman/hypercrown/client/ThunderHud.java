package com.hooman.hypercrown.client;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.client.fx.ThunderClient;
import com.hooman.hypercrown.crown.CrownTuning;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * What the Thunder Diamond's moves show about the crosshair: the dashes a Lightning Rush has left, a Speedblitz's hits in a
 * row, and, for all of an Overdrive, the key that fires its shot (it does nothing on its own, so it has to be plain that it
 * can be pressed); while that charges, how full it is and where the cannon points.
 */
public final class ThunderHud {
    private ThunderHud() {}

    private static final int BLUE = 0x58DEFF, WHITE = 0xF2FCFF, DEEP = 0x1C62D8, DIM = 0x16324A, BACK = 0x050A14;

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null || mc.player.isSpectator()) return;
        float partial = delta.getGameTimeDeltaPartialTick(false), now = mc.level.getGameTime() + partial;
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2, y = cy + 16;
        int dashes = ThunderClient.dashesLeft();
        if (dashes > 0) {
            pips(g, cx, y, CrownTuning.RUSH_DASHES, dashes, ThunderClient.dashTime(partial), 1);
            y += 13;
        }
        float blitz = ThunderClient.blitzLeft(partial);
        if (blitz >= 0) {
            float count = ThunderClient.blitzCount(partial);
            // The hits fade as the time for the next one runs out.
            pips(g, cx, y, CrownTuning.BLITZ_HITS, count > 0 ? ThunderClient.blitzHits() : 0, blitz, 0.35f + 0.65f * Mth.clamp(count * 2, 0, 1));
            y += 13;
        }
        float left = ThunderClient.overdriveLeft(partial), charge = ThunderClient.overcharge(partial);
        if (left >= 0) prompt(g, mc, cx, Math.max(y + 4, cy + 30), left, now);
        else if (charge >= 0) charging(g, mc, cx, cy, charge, now, partial);
    }

    private static int argb(int rgb, float alpha) { return Math.round(Mth.clamp(alpha, 0, 1) * 255) << 24 | rgb; }

    /** Small slanted bars, the first {@code lit} of {@code of} bright, over a thin bar of the time left. */
    private static void pips(GuiGraphics g, int cx, int y, int of, int lit, float time, float glow) {
        int wide = of * 8 - 2, x = cx - wide / 2;
        for (int i = 0; i < of; i++) {
            for (int row = 0; row < 6; row++) {
                int px = x + i * 8 + (5 - row) / 3;
                g.fill(px - 1, y + row, px + 6, y + row + 1, argb(BACK, 0.55f));
                g.fill(px, y + row, px + 5, y + row + 1, i < lit ? argb(row < 2 ? WHITE : BLUE, glow) : argb(DIM, 0.8f));
            }
        }
        g.fill(x - 1, y + 7, x + wide + 2, y + 9, argb(BACK, 0.55f));
        g.fill(x, y + 7, x + Math.round((wide + 1) * time), y + 8, argb(BLUE, 0.9f));
    }

    /** The key to fire, large and pulsing, with the time left to press it in running out under it (quicker and paler near the end). */
    private static void prompt(GuiGraphics g, Minecraft mc, int cx, int y, float left, float now) {
        float hurry = Mth.clamp((0.35f - left) / 0.35f, 0, 1);
        float pulse = 0.5f + 0.5f * Mth.sin(now * (0.25f + 0.55f * hurry));
        KeyMapping key = ClientEvents.keyFor(mc.player, Ability.OVERDRIVE);
        boolean here = key != null && CrownHelper.onActiveGem(mc.player, Ability.OVERDRIVE);
        Component text = Component.translatable(here ? "hud.hypercrown.overdrive.press" : "hud.hypercrown.overdrive.switch");
        String name = here ? key.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT) : "";
        var font = mc.font;
        float scale = here ? 2 : 1;
        int cap = here ? font.width(name) + 8 : 0, wide = cap + (here ? 5 : 0) + font.width(text);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, y, 0);
        pose.scale(scale, scale, 1);
        int x = -wide / 2;
        int edge = mix(BLUE, WHITE, pulse);
        g.fill(x - 5, -4, x + wide + 5, 18, argb(BACK, 0.62f));
        g.fill(x - 5, -4, x + wide + 5, -3, argb(edge, 0.5f + 0.5f * pulse));
        g.fill(x - 5, 17, x + wide + 5, 18, argb(DIM, 0.9f));
        g.fill(x - 5, 17, x - 5 + Math.round((wide + 10) * left), 18, argb(hurry > 0 ? edge : BLUE, 1));
        if (here) {
            // The key, as a cap that lights up.
            g.fill(x, 0, x + cap, 13, argb(edge, 1));
            g.fill(x + 1, 1, x + cap - 1, 12, argb(mix(0x0B2036, DEEP, pulse), 1));
            g.fill(x + 1, 12, x + cap - 1, 13, argb(DEEP, 1));
            g.drawString(font, name, x + 4, 3, argb(WHITE, 1), false);
        }
        g.drawString(font, text, x + cap + (here ? 5 : 0), 3, argb(here ? mix(BLUE, WHITE, pulse) : 0x9FC4D8, 1), true);
        pose.popPose();
    }

    /** How full the charge is, about the crosshair, and a bracket where the cannon points, tied to it by a dotted line. */
    private static void charging(GuiGraphics g, Minecraft mc, int cx, int cy, float charge, float now, float partial) {
        boolean over = charge > 0.6f && ((int) now & 1) == 0;
        int color = over ? WHITE : BLUE;
        float[] at = ThunderClient.aimOnScreen(partial);
        if (at != null) {
            float ax = at[0] * g.guiWidth(), ay = at[1] * g.guiHeight();
            float dx = ax - cx, dy = ay - cy, off = Mth.sqrt(dx * dx + dy * dy);
            for (float s = 8; s < off - 10; s += 5) {
                int px = Math.round(cx + dx * s / off), py = Math.round(cy + dy * s / off);
                g.fill(px, py, px + 2, py + 2, argb(BLUE, 0.6f));
            }
            int x = Math.round(ax), y = Math.round(ay), r = Math.round(16 - 7 * charge);
            for (int sx = -1; sx <= 1; sx += 2)
                for (int sy = -1; sy <= 1; sy += 2) {
                    int px = x + sx * r, py = y + sy * r;
                    g.fill(Math.min(px, px - sx * 5), py, Math.max(px, px - sx * 5) + 1, py + 1, argb(color, 1));
                    g.fill(px, Math.min(py, py - sy * 5), px + 1, Math.max(py, py - sy * 5) + 1, argb(color, 1));
                }
        }
        Component text = Component.translatable("hud.hypercrown.overdrive.charging");
        int shake = charge > 0.6f ? Math.round(2 * Mth.sin(now * 5) * (charge - 0.6f) / 0.4f) : 0, y = cy + 44;
        int wide = 110, x = cx - wide / 2 + shake;
        g.fill(x - 2, y - 2, x + wide + 2, y + 6, argb(BACK, 0.7f));
        g.fill(x, y, x + wide, y + 4, argb(DIM, 0.9f));
        g.fill(x, y, x + Math.round(wide * charge), y + 4, argb(color, 1));
        g.fill(x, y, x + Math.round(wide * charge), y + 1, argb(WHITE, 1));
        g.drawCenteredString(mc.font, text, cx + shake, y - 13, argb(color, 1));
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round(Mth.lerp(t, a >> 16 & 255, b >> 16 & 255)), gr = Math.round(Mth.lerp(t, a >> 8 & 255, b >> 8 & 255)), bl = Math.round(Mth.lerp(t, a & 255, b & 255));
        return r << 16 | gr << 8 | bl;
    }
}
