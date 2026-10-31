package com.hooman.hypercrown.client;

import com.hooman.hypercrown.config.HypercrownClientConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/**
 * A short, purely cosmetic forging sequence drawn over a crafting screen after its result is taken. The item is
 * already in the player's hands when it plays, so it never delays or changes the craft.
 *
 * <p>Timeline: the inputs' energy streams converge on the anvil point, the crown strikes it (one or more hammer
 * flashes with sparks), the channel fills with the gem's colour, then the output slot flares. Coordinates are
 * relative to the screen's panel, matching {@code renderLabels}.
 */
final class ForgeAnimation {
    private static final int GOLD = 0xFFD36A;

    private final long durationMs;
    private final int strikes;
    private long start = -1;
    private List<int[]> sources = List.of();
    private int anvilX, anvilY, outX, outY, wellX0, wellY0, wellX1, wellY1;
    private int rgb;
    private int soundStep;

    ForgeAnimation(long durationMs, int strikes) {
        this.durationMs = durationMs;
        this.strikes = strikes;
    }

    void start(List<int[]> sources, int anvilX, int anvilY, int outX, int outY, int[] well, float[] color) {
        this.sources = List.copyOf(sources);
        this.anvilX = anvilX; this.anvilY = anvilY; this.outX = outX; this.outY = outY;
        this.wellX0 = well[0]; this.wellY0 = well[1]; this.wellX1 = well[2]; this.wellY1 = well[3];
        this.rgb = (Math.round(color[0] * 255) << 16) | (Math.round(color[1] * 255) << 8) | Math.round(color[2] * 255);
        this.start = Util.getMillis();
        this.soundStep = 0;
        play(SoundEvents.ENCHANTMENT_TABLE_USE, 1.35f, 0.45f);
    }

    boolean active() {
        return start >= 0 && Util.getMillis() - start < durationMs;
    }

    /** 0..1 progress, or -1 when idle. */
    float progress() {
        if (!active()) return -1;
        return (Util.getMillis() - start) / (float) durationMs;
    }

    /** How full the arrow/channel should be while the animation runs (0..1), or -1 when idle. */
    float channelFill() {
        float p = progress();
        if (p < 0) return -1;
        return clamp((p - CONVERGE_END) / (REVEAL_START - CONVERGE_END));
    }

    int color() { return rgb; }

    private static final float CONVERGE_END = 0.30f, REVEAL_START = 0.62f;

    void render(GuiGraphics g) {
        float p = progress();
        if (p < 0) return;
        float flash = (float) HypercrownClientConfig.get(HypercrownClientConfig.FLASH_INTENSITY, 1.0);
        RenderSystem.enableBlend();
        sounds(p);

        // 1. converge: a short comet from each input to the anvil point
        if (p < CONVERGE_END + 0.04f) {
            float t = ease(clamp(p / CONVERGE_END));
            for (int i = 0; i < sources.size(); i++) {
                int[] s = sources.get(i);
                int color = i % 3 == 0 ? rgb : i % 3 == 1 ? GOLD : 0xF4EEFF;
                for (int k = 0; k < 5; k++) {
                    float tk = Math.max(0, t - k * 0.06f);
                    int x = Math.round(s[0] + (anvilX - s[0]) * tk);
                    int y = Math.round(s[1] + (anvilY - s[1]) * tk);
                    int size = k == 0 ? 2 : 1;
                    square(g, x, y, size, color, (1 - k / 5f) * 0.95f);
                }
            }
        }

        // 2. hammer strikes at the anvil point
        float span = (REVEAL_START - CONVERGE_END) / strikes;
        for (int i = 0; i < strikes; i++) {
            float t = (p - (CONVERGE_END + i * span)) / 0.13f;
            if (t < 0 || t > 1) continue;
            float a = 1 - t;
            int r = 2 + Math.round(t * 7);
            ring(g, anvilX, anvilY, r, i == strikes - 1 ? rgb : GOLD, a * 0.9f);
            square(g, anvilX, anvilY, 2, 0xFFFFFF, a * flash);
            sparks(g, anvilX, anvilY, 6, 11 * i + 3, t, 9, i % 2 == 0 ? GOLD : 0xFFF2C4);
        }

        // 3. reveal: the output slot flares in the gem's colour
        float t = (p - REVEAL_START) / (1 - REVEAL_START);
        if (t >= 0) {
            float a = 1 - t;
            fill(g, wellX0, wellY0, wellX1, wellY1, 0xFFFFFF, Math.max(0, 1 - t * 3) * 0.85f * flash);
            fill(g, wellX0, wellY0, wellX1, wellY1, rgb, a * 0.35f);
            ring(g, outX, outY, 13 + Math.round(ease(t) * 12), rgb, a * 0.9f);
            ring(g, outX, outY, 13 + Math.round(ease(t) * 6), GOLD, a * 0.6f);
            sparks(g, outX, outY, 10, 41, t, 18, rgb);
            sparks(g, outX, outY, 6, 77, t, 12, 0xFFFFFF);
        }
        RenderSystem.disableBlend();
    }

    private void sounds(float p) {
        float span = (REVEAL_START - CONVERGE_END) / strikes;
        while (soundStep < strikes && p >= CONVERGE_END + soundStep * span) {
            play(SoundEvents.SMITHING_TABLE_USE, 0.85f + 0.15f * soundStep, 0.55f);
            soundStep++;
        }
        if (soundStep == strikes && p >= REVEAL_START) {
            play(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.25f, 0.9f);
            play(SoundEvents.ANVIL_USE, 1.6f, 0.25f);
            soundStep++;
        }
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ------------------------------------------------------------------ pixel primitives

    private static void sparks(GuiGraphics g, int cx, int cy, int count, int seed, float t, int reach, int color) {
        float a = 1 - t;
        for (int i = 0; i < count; i++) {
            double angle = (i + hash(seed, i) * 0.6) * Math.PI * 2 / count;
            double dist = reach * (0.55 + 0.45 * hash(seed, i + 17)) * ease(t);
            int x = (int) Math.round(cx + Math.cos(angle) * dist);
            int y = (int) Math.round(cy + Math.sin(angle) * dist + 6 * t * t); // a little gravity
            square(g, x, y, t < 0.5f ? 2 : 1, color, a);
        }
    }

    private static void ring(GuiGraphics g, int cx, int cy, int r, int color, float alpha) {
        fill(g, cx - r, cy - r, cx + r, cy - r + 1, color, alpha);
        fill(g, cx - r, cy + r - 1, cx + r, cy + r, color, alpha);
        fill(g, cx - r, cy - r + 1, cx - r + 1, cy + r - 1, color, alpha);
        fill(g, cx + r - 1, cy - r + 1, cx + r, cy + r - 1, color, alpha);
    }

    private static void square(GuiGraphics g, int x, int y, int size, int color, float alpha) {
        int h = size / 2;
        fill(g, x - h, y - h, x - h + size, y - h + size, color, alpha);
    }

    private static void fill(GuiGraphics g, int x0, int y0, int x1, int y1, int rgb, float alpha) {
        int a = Math.round(clamp(alpha) * 255);
        if (a <= 0) return;
        g.fill(x0, y0, x1, y1, (a << 24) | (rgb & 0xFFFFFF));
    }

    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
    private static float ease(float t) { float c = clamp(t); return 1 - (1 - c) * (1 - c) * (1 - c); }

    private static double hash(int seed, int i) {
        long h = seed * 0x9E3779B97F4A7C15L + i * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }
}
