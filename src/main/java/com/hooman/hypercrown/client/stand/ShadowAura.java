package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.fx.AuraLight;
import com.hooman.hypercrown.client.fx.AuraLight.Style;
import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * The Shadow Amethyst's aura, the Umbral Shroud's dark: a pool of shadow at its holder's feet, smoke rising from it in
 * curling wisps, a darkness standing up behind them with a violet edge, and three amethysts circling their chest.
 * Shadowstep sends the smoke up in a rush; the gravity well draws the amethysts in close and the pool out wide.
 */
final class ShadowAura implements GemAuras.Aura {
    private static final int INK = 0x07050C, SHADE = 0x1C1329, PLUM = 0x40205F, AMETHYST = 0xB45CFF, LILAC = 0xE6C4FF;

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t();
        // Three amethysts circling the chest, each a cluster of points.
        for (int i = 0; i < 3; i++) {
            pose.pushPose();
            amethystAt(pose, a, i);
            pose.mulPose(Axis.YP.rotationDegrees(-t * 2 + i * 50));
            pose.mulPose(Axis.ZP.rotationDegrees(15 * Voxels.wave(t, 0.05f, i + 2)));
            sink.box(pose, -0.45f, -1.2f, -0.45f, 0.45f, 1.2f, 0.45f, AMETHYST, Kind.GLOW);
            sink.box(pose, 0.2f, -0.6f, -0.3f, 0.75f, 0.5f, 0.3f, PLUM, Kind.SOLID);
            sink.box(pose, -0.75f, -0.9f, -0.25f, -0.25f, 0.1f, 0.25f, PLUM, Kind.SOLID);
            sink.box(pose, -0.18f, 1.2f, -0.18f, 0.18f, 1.7f, 0.18f, LILAC, Kind.GLOW);
            pose.popPose();
        }
    }

    private static void amethystAt(PoseStack pose, GemStands.Anim a, int i) {
        float t = a.t();
        GemAuras.onRing(pose, t * 1.6f + a.ultimateTime() * 8 + i * 120, 9 - 4 * a.ultimatePose(), 17 + 2 * Voxels.wave(t, 0.06f, i));
    }

    @Override
    public void light(PoseStack pose, AuraLight.Sink light, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t(), step = a.abilityPose(), well = a.ultimatePose();

        // The pool, its edge creeping, with a violet light in its depths.
        float pool = 11 + 4.5f * well, ground = place.ground(), floor = place.groundY();
        if (ground > 0.02f) {
            light.ground(pose, 0, floor + 0.05f, 0, pool, t * 0.4f, Style.POOL, 2, INK, 0.92f * ground);
            light.ground(pose, 0, floor + 0.08f, 0, pool * 0.85f, -t * 0.7f, Style.VORTEX, 5, PLUM, (0.35f + 0.4f * well) * ground);
        }
        float base = floor * ground;

        // Smoke rising from it in wisps, each a ribbon curling up and widening as it climbs, drawn up faster as it steps.
        float period = 64;
        int wisps = 8 + Math.round(5 * step);
        for (int i = 0; i < wisps; i++) {
            float shifted = t * (1 + 1.5f * step) + period * i / wisps;
            float phase = Voxels.frac(shifted / period);
            int cycle = (int) Math.floor(shifted / period);
            float angle = Voxels.hash(cycle * 3 + i, 61) * Mth.TWO_PI, r = 2.5f + 4.5f * Voxels.hash(cycle * 5 + i, 62);
            float baseX = Mth.cos(angle) * r, baseZ = Mth.sin(angle) * r, rise = 6 + 20 * phase;
            float fade = Mth.sin(Math.min(1, phase * 1.3f) * Mth.PI);
            if (fade < 0.03f) continue;
            int n = 6;
            float[] points = new float[n * 3];
            for (int k = 0; k < n; k++) {
                float f = (float) k / (n - 1);
                points[k * 3] = baseX * (1 + 0.4f * f) + 1.8f * f * Mth.sin(t * 0.08f + i * 1.7f + f * 3);
                points[k * 3 + 1] = base + rise * f + 0.3f;
                points[k * 3 + 2] = baseZ * (1 + 0.4f * f) + 1.4f * f * Mth.cos(t * 0.07f + i);
            }
            light.ribbon(pose, points, n, 1, 2.6f, Style.SMOKE, cycle * 7 + i, i % 3 == 0 ? PLUM : SHADE, 0.85f * fade);
        }

        // A darkness standing up behind them, with a violet edge.
        light.backdrop(pose, 0, 15, 0, 13, 20, 7, 0, Style.DARK_AURA, 3, SHADE, 0.95f);
        light.backdrop(pose, 0, 15, 0, 13, 20, 8, 0, Style.AURA, AuraLight.MIST, AMETHYST, 0.45f + 0.4f * step + 0.3f * well);

        // The amethysts' glow, and violet motes in the smoke.
        for (int i = 0; i < 3; i++) {
            pose.pushPose();
            amethystAt(pose, a, i);
            light.sprite(pose, 0, 0, 0, 3.5f, 0, Style.MOTE, i, AMETHYST, 0.5f);
            pose.popPose();
        }
        GemAuras.risingLight(pose, light, t, 6, 65, 6, 1, 20, 0.9f, AMETHYST, LILAC, 67, Style.MOTE, 0.9f);
    }
}
