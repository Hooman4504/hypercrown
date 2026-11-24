package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.fx.AuraLight;
import com.hooman.hypercrown.client.fx.AuraLight.Style;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * The Celestial Sapphire's aura, the Astral Herald's night sky: a patch of night with a constellation shining in it behind
 * its holder's back, three stars wheeling about their shoulders on tilted orbits with their light trailing after them, a
 * comet's tail streaming from them as they run, and stardust settling about them. Guiding Star flings the orbits wide and
 * bright; the ultimate sets them racing. All of it light.
 */
final class CelestialAura implements GemAuras.Aura {
    private static final int STAR = 0xEEF6FF, SAPPHIRE = 0x4F8FFF, BLUE = 0x2C50A8, PALE = 0x9DB4E2;
    /** The constellation (x, y on the patch of sky), and which stars are joined. */
    private static final float[][] STARS = {{-3.4f, 4.5f}, {0.6f, 7.2f}, {3.5f, 2.4f}, {-0.8f, -1.5f}, {2.6f, -5.2f}, {-3.1f, -7.8f}};
    private static final int[][] LINES = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {3, 4}, {3, 5}};
    /**
     * How far behind the back the sky hangs: clear of a chestplate (which stands a pixel off the body) and a cape at
     * rest, so neither hides it.
     */
    private static final float BACK = 5.5f;

    @Override
    public void light(PoseStack pose, AuraLight.Sink light, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t(), guide = a.abilityPose(), rain = a.ultimatePose();

        // The patch of sky behind the back, leaning with it, and the constellation in it, its stars twinkling out of step.
        pose.pushPose();
        pose.translate(0, 18, BACK);
        pose.mulPose(Axis.XP.rotationDegrees(-6));
        light.plane(pose, 10, 12, Style.NEBULA, 3, SAPPHIRE, 1.4f);
        for (int[] line : LINES) {
            float[] p = STARS[line[0]], q = STARS[line[1]];
            light.ribbon(pose, new float[]{p[0], p[1], 0, q[0], q[1], 0}, 2, 0.22f, 0.22f, Style.THREAD, line[0] * 5 + line[1], PALE, 0.7f + 0.5f * guide);
        }
        for (int i = 0; i < STARS.length; i++) {
            float twinkle = 0.8f + 0.2f * Voxels.wave(t, 0.12f, i * 1.9f);
            light.sprite(pose, STARS[i][0], STARS[i][1], 0, (i == 1 ? 4.2f : 3f) * twinkle * (1 + 0.3f * guide), 0, Style.STAR, i * 2 + 1, STAR, 1.1f);
        }
        pose.popPose();

        // Three stars on tilted orbits about the shoulders, their light trailing after them.
        float speed = 1 + 2 * guide + 4 * rain;
        for (int i = 0; i < 3; i++) {
            float tilt = -20 + i * 20, radius = 10 + 4 * guide + 2 * rain, dir = i % 2 == 0 ? 1 : -1;
            float angle = (t * 2.2f + a.abilityTime() * 6 + a.ultimateTime() * 9) * dir + i * 120;
            pose.pushPose();
            pose.translate(0, 20 + i * 2.5f, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(tilt));
            light.ribbon(pose, GemAuras.arcPoints(radius, 0, angle, angle - dir * Math.min(150, 40 * speed), 12), 12, 1.5f, 1.5f,
                    Style.TRAIL, i, SAPPHIRE, 1.4f + 0.4f * guide);
            pose.pushPose();
            GemAuras.onRing(pose, angle, radius, 0);
            light.sprite(pose, 0, 0, 0, 3.6f + 0.6f * Voxels.wave(t, 0.2f, i), t * 2, Style.STAR, i * 2, STAR, 1.4f);
            pose.popPose();
            pose.popPose();
        }

        // A comet's tail from the back, left along the way they came over the last few ticks (so it rises and falls as
        // they do and curves as they turn), the longer and brighter the faster they go.
        int n = place.trailPoints();
        if (n >= 3) {
            float[] trail = place.trail(), points = new float[n * 3];
            float length = 0;
            for (int k = 0; k < n; k++) {
                points[k * 3] = trail[k * 3];
                points[k * 3 + 1] = trail[k * 3 + 1] + 21;
                points[k * 3 + 2] = trail[k * 3 + 2] + 3.5f;
                if (k > 0) {
                    float dx = points[k * 3] - points[k * 3 - 3], dy = points[k * 3 + 1] - points[k * 3 - 2], dz = points[k * 3 + 2] - points[k * 3 - 1];
                    length += (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                }
            }
            float strength = Voxels.clamp01((length - 4) / 20);
            if (strength > 0.02f) {
                light.ribbon(pose, points, n, 2.2f, 2.2f, Style.TRAIL, 9, SAPPHIRE, 1.3f * strength);
                light.sprite(pose, points[0], points[1], points[2], 3, 0, Style.STAR, 7, STAR, 0.8f * strength);
            }
        }

        // Stardust settling about the feet, and a faint blue of night about them.
        GemAuras.risingLight(pose, light, t, 8, 80, 11, 34, -32, 1.1f, STAR, SAPPHIRE, 17, Style.STAR, 0.9f);
        light.backdrop(pose, 0, 16, 0, 13, 20, 8, 0, Style.AURA, AuraLight.RADIANCE, SAPPHIRE, 0.5f + 0.5f * guide + 0.4f * rain);
    }
}
