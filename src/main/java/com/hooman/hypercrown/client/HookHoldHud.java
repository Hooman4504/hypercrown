package com.hooman.hypercrown.client;

import com.hooman.hypercrown.ability.ZeroHook;
import com.hooman.hypercrown.crown.CrownTuning;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * Zero Hook's ring: a small ring of dots around the crosshair. As the hook's key is held it fills, so a hold (a swing from
 * terrain above) is easy to time: full once the hold counts ({@link CrownTuning#HOOK_HOLD_TICKS}), when it flashes bright;
 * let go sooner (a tap) it greys and fades. When the hook catches a creature in the air it blinks: press the key again now.
 * Pressed, it fills over the hook's freeze, then stays lit while the creature is reeled, going from ice to red as the
 * chain nears snapping. Drawn from when this client's key went down and up, and what the server says of the catch.
 */
public final class HookHoldHud {
    private HookHoldHud() {}

    private static final int DOTS = 12;
    private static final float RADIUS = 9.5f;
    /** How long the mark stays up once full while the key is still held, and how long it takes to fade, in ticks. */
    private static final float HELD_SHOWN = 24, FADE = 5;

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null) return;
        float now = mc.level.getGameTime() + delta.getGameTimeDeltaPartialTick(false);
        if (ZeroHook.localReelAt >= 0) {
            reel(g, now);
            return;
        }
        if (ZeroHook.localCatchAt >= 0) {
            float t = now - ZeroHook.localCatchAt;
            if (t > ZeroHook.localCatchTicks + 3) {
                ZeroHook.localCatchAt = -1;
                return;
            }
            // Blinking: press the key again now.
            boolean on = ((int) (t / 2)) % 2 == 0;
            dots(g, RADIUS + (on ? 1.5f : 0), DOTS, on ? 0xFFFFFF : 0x9FE6FF, on ? 1f : 0.7f, on ? 3 : 2);
            return;
        }
        long pressed = ZeroHook.localPressedAt;
        if (pressed < 0) return;
        long released = ZeroHook.localReleasedAt;
        float hold = CrownTuning.HOOK_HOLD_TICKS;
        float upFor = (released >= 0 ? released : now) - pressed;
        float fill = Mth.clamp(upFor / hold, 0, 1);
        boolean full = fill >= 1;
        float alpha;
        if (released >= 0) alpha = 1 - (now - released) / FADE;
        else alpha = full ? 1 - Math.max(0, now - pressed - hold - HELD_SHOWN) / FADE : 1;
        if (alpha <= 0) {
            if (released >= 0 || full) ZeroHook.localPressedAt = -1;
            return;
        }
        alpha = Mth.clamp(alpha, 0, 1) * (released >= 0 && !full ? 0.6f : 1f);
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        // The flash as it fills: the ring widens a little and brightens, then settles.
        float sinceFull = now - pressed - hold;
        float pop = full && sinceFull < 6 ? (1 - sinceFull / 6) : 0;
        float r = RADIUS + 2.5f * pop;
        int lit = full ? DOTS : (int) Math.floor(fill * DOTS);
        for (int i = 0; i < DOTS; i++) {
            double a = -Math.PI / 2 + Math.PI * 2 * i / DOTS;
            int x = Math.round(cx + (float) Math.cos(a) * r), y = Math.round(cy + (float) Math.sin(a) * r);
            int color;
            if (released >= 0 && !full) color = 0x8A9AA6; // let go before it counted: a tap
            else if (full) color = pop > 0 ? 0xFFFFFF : 0xBFF3FF;
            else color = i < lit ? 0x9FE6FF : 0x2E5F78;
            float a2 = alpha * (i < lit || full ? 1f : 0.55f);
            int argb = ((int) (a2 * 255) << 24) | color;
            int size = full && pop > 0 ? 3 : 2;
            g.fill(x - size / 2, y - size / 2, x - size / 2 + size, y - size / 2 + size, argb);
        }
    }

    /** The reel: filling over the hook's freeze, a flash, then lit, ice to red as the chain nears snapping; fading when over. */
    private static void reel(GuiGraphics g, float now) {
        long ended = ZeroHook.localReelEndedAt;
        float alpha = ended >= 0 ? 1 - (now - ended) / FADE : 1;
        if (alpha <= 0) {
            ZeroHook.localReelAt = -1;
            return;
        }
        float freeze = CrownTuning.REEL_FREEZE_TICKS;
        float t = now - ZeroHook.localReelAt;
        float fill = Mth.clamp(t / freeze, 0, 1);
        if (fill < 1) {
            int lit = (int) Math.floor(fill * DOTS);
            dots(g, RADIUS, lit, 0x9FE6FF, alpha, 2);
            return;
        }
        float pop = t - freeze < 6 ? 1 - (t - freeze) / 6 : 0;
        float strain = Mth.clamp(ZeroHook.localReelStrain, 0, 1);
        int color = pop > 0 ? 0xFFFFFF : mix(0xBFF3FF, 0xFF4A3A, strain);
        // Near snapping, the ring shakes a little.
        float shake = strain > 0.6f ? (strain - 0.6f) * 2.5f * (float) Math.sin(now * 2.3f) : 0;
        dots(g, RADIUS + 2.5f * pop + shake, DOTS, color, alpha, pop > 0 || strain > 0.8f ? 3 : 2);
    }

    /** The ring's first {@code lit} dots in {@code color} (the rest dim), {@code radius} out from the crosshair. */
    private static void dots(GuiGraphics g, float radius, int lit, int color, float alpha, int size) {
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        for (int i = 0; i < DOTS; i++) {
            double a = -Math.PI / 2 + Math.PI * 2 * i / DOTS;
            int x = Math.round(cx + (float) Math.cos(a) * radius), y = Math.round(cy + (float) Math.sin(a) * radius);
            boolean on = i < lit;
            int argb = ((int) (Mth.clamp(alpha * (on ? 1f : 0.55f), 0, 1) * 255) << 24) | (on ? color : 0x2E5F78);
            int s = on ? size : 2;
            g.fill(x - s / 2, y - s / 2, x - s / 2 + s, y - s / 2 + s, argb);
        }
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round(Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255)), gr = Math.round(Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255)),
                bl = Math.round(Mth.lerp(t, a & 255, b & 255));
        return (r << 16) | (gr << 8) | bl;
    }
}
