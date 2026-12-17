package com.hooman.hypercrown.client;

import com.hooman.hypercrown.ability.Ability;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * The Apocalyptic Ruby's gauge: a ring of 16 segments around the crosshair, like Liftoff's marker. Charging Backblast, it
 * fills orange over the charge and flashes white when full, then fades once you let go. Firing Third Law, it fills fast
 * to the blast's power (from orange at a sprint to white-hot at a Backblast's speed), holds a moment, and fades.
 */
public final class RubyGaugeHud {
    private RubyGaugeHud() {}

    private static final int SEGMENTS = 16;
    /** In half GUI pixels: how far out the segments sit, half their length along the ring, and their thickness. */
    private static final int RADIUS = 22, HALF_LENGTH = 3, THICK = 3;
    private static final float FADE = 6, THIRD_LAW_FILL = 5, THIRD_LAW_HOLD = 12;
    private static final int ORANGE = 0xFF7A1E, WHITE_HOT = 0xFFE2A8, DIM = 0x3A0E08;

    /** Backblast: when the key was let go (-1 if not), and how full it was then. */
    private static long releasedAt = -1;
    private static float releasedFill;
    /** Third Law: when it fired (-1 if not lately), and its power, 0 to 1. */
    private static long thirdLawAt = -1;
    private static float thirdLawPower;
    /** For screenshots: draw Backblast's gauge at this fill (0 to 1) as if charging; -1 for the real state. */
    public static float devFill = -1;
    /** When this charge became full, to flash once. */
    private static float fullAt = -1;

    /** Backblast's key was let go at this fill. */
    public static void released(float fill, long time) {
        releasedAt = time;
        releasedFill = fill;
        fullAt = -1;
    }

    /** This player fired Third Law at this power. */
    public static void thirdLaw(float power, long time) {
        thirdLawAt = time;
        thirdLawPower = Mth.clamp(power, 0, 1);
        releasedAt = -1;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null) return;
        float now = mc.level.getGameTime() + delta.getGameTimeDeltaPartialTick(false);
        if (ClientEvents.isCharging(Ability.BACKBLAST) || devFill >= 0) {
            float fill = devFill >= 0 ? devFill : ClientEvents.beamChargeProgress();
            if (fill >= 1 && fullAt < 0) fullAt = now;
            if (fill < 1) fullAt = -1;
            float sinceFull = fullAt < 0 ? -1 : now - fullAt;
            float pop = sinceFull >= 0 && sinceFull < 6 ? 1 - sinceFull / 6 : 0;
            int lit = fill >= 1 ? SEGMENTS : (int) Math.floor(fill * SEGMENTS);
            // Full: a slow throb between orange and white-hot until you let go.
            int color = fill < 1 ? ORANGE : pop > 0 ? 0xFFFFFF : mix(ORANGE, WHITE_HOT, 0.5f + 0.5f * Mth.sin(now * 0.5f));
            ring(g, lit, color, 1, pop * 3, fill < 1 ? (fill * SEGMENTS) % 1 : 0);
            return;
        }
        if (releasedAt >= 0) {
            float alpha = 1 - (now - releasedAt) / FADE;
            if (alpha <= 0) releasedAt = -1;
            else ring(g, releasedFill >= 1 ? SEGMENTS : (int) Math.floor(releasedFill * SEGMENTS), WHITE_HOT, alpha, 0, 0);
            return;
        }
        if (thirdLawAt >= 0) {
            float t = now - thirdLawAt;
            float alpha = 1 - Math.max(0, t - THIRD_LAW_FILL - THIRD_LAW_HOLD) / FADE;
            if (alpha <= 0) {
                thirdLawAt = -1;
                return;
            }
            float shown = Math.max(1f / SEGMENTS, thirdLawPower) * Mth.clamp(t / THIRD_LAW_FILL, 0, 1);
            int lit = Math.max(1, (int) Math.ceil(shown * SEGMENTS - 1e-3));
            float pop = t >= THIRD_LAW_FILL && t < THIRD_LAW_FILL + 5 ? 1 - (t - THIRD_LAW_FILL) / 5 : 0;
            ring(g, lit, mix(ORANGE, WHITE_HOT, thirdLawPower), alpha, pop * 2 * thirdLawPower, 0);
        }
    }

    /**
     * The ring: the first {@code lit} segments in {@code color}, the rest dim; {@code grow} half pixels further out (a flash),
     * and the next segment part lit ({@code partial}, 0 to 1) so the fill moves smoothly.
     */
    private static void ring(GuiGraphics g, int lit, int color, float alpha, float grow, float partial) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(g.guiWidth() / 2f, g.guiHeight() / 2f, 0);
        pose.scale(0.5f, 0.5f, 1);
        int r = RADIUS + Math.round(grow);
        for (int i = 0; i < SEGMENTS; i++) {
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees(360f * (i + 0.5f) / SEGMENTS));
            boolean on = i < lit;
            float a = on ? alpha : alpha * 0.5f;
            int c = on ? color : DIM;
            if (!on && i == lit && partial > 0) {
                c = mix(DIM, color, partial);
                a = alpha * (0.5f + 0.5f * partial);
            }
            // A thin dark edge so the ring reads over the sky and snow.
            g.fill(-HALF_LENGTH - 1, -r - THICK - 1, HALF_LENGTH + 1, -r + 1, ((int) (Mth.clamp(a * 0.45f, 0, 1) * 255) << 24));
            g.fill(-HALF_LENGTH, -r - THICK, HALF_LENGTH, -r, ((int) (Mth.clamp(a, 0, 1) * 255) << 24) | c);
            pose.popPose();
        }
        pose.popPose();
    }

    private static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0, 1);
        int r = Math.round(Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255)), gr = Math.round(Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255)),
                bl = Math.round(Mth.lerp(t, a & 255, b & 255));
        return (r << 16) | (gr << 8) | bl;
    }
}
