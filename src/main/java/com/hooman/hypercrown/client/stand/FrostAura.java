package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.fx.AuraLight;
import com.hooman.hypercrown.client.fx.AuraLight.Style;
import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * The Frost Topaz's aura, the Rime Warden's winter: snowflakes drifting down about its holder and turning as they fall,
 * frost creeping over the ground at their feet with ice spikes standing out of it, a cold mist about their ankles and a
 * glint of frost on each hand. Ice Wall makes the spikes leap up; the freezing zone spreads the frost wide and thickens
 * the snow.
 */
final class FrostAura implements GemAuras.Aura {
    private static final int SNOW = 0xF4FBFF, ICE = 0xA6E2F8, FROST = 0x68C0EA, GLINT = 0xF4FDFF, TOPAZ = 0x8FE6FF, MIST = 0xDDF2FF;

    private static float radius(GemStands.Anim a) {
        return 7 + 8 * Voxels.easeOut(a.ultimatePose());
    }

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t(), wall = a.abilityPose(), radius = radius(a), ground = place.ground();
        if (ground < 0.05f) return;
        // Ice spikes standing out of the frost, tilted outward (sinking into the ground as they leave it).
        for (int i = 0; i < 6; i++) {
            float angle = i * 60 + 20 + t * 0.2f;
            float tall = ((1.6f + 1.6f * Voxels.hash(i, 41)) * (1 + 1.5f * Voxels.easeOutBack(wall) * (wall > 0 ? 1 : 0)) + 0.3f * Voxels.wave(t, 0.06f, i)) * ground;
            pose.pushPose();
            GemAuras.onRing(pose, angle, radius + 0.4f, place.groundY());
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.mulPose(Axis.ZP.rotationDegrees(-20 - 8 * Voxels.hash(i, 42)));
            sink.box(pose, -0.5f, 0, -0.5f, 0.5f, tall, 0.5f, ICE, Kind.SOLID);
            sink.box(pose, -0.22f, tall, -0.22f, 0.22f, tall + 0.9f, 0.22f, GLINT, Kind.GLOW);
            pose.popPose();
        }
    }

    @Override
    public void light(PoseStack pose, AuraLight.Sink light, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t(), zone = a.ultimatePose(), radius = radius(a);

        // Snowflakes, falling slowly from above the head to the ground, swaying and turning, melting as they land.
        int flakes = 10 + Math.round(8 * zone);
        float period = 110;
        for (int i = 0; i < flakes; i++) {
            float shifted = t + period * i / flakes;
            float phase = Voxels.frac(shifted / period);
            int cycle = (int) Math.floor(shifted / period);
            float angle = Voxels.hash(cycle * 7 + i, 31) * Mth.TWO_PI, r = 4 + (10 + 6 * zone) * Voxels.hash(cycle * 5 + i, 32);
            float x = Mth.cos(angle) * r + 1.5f * Voxels.wave(t, 0.05f, i), z = Mth.sin(angle) * r, y = 38 - 38 * phase;
            float size = 1.1f + 0.6f * Voxels.hash(i, 33);
            float fade = Math.min(1, phase * 8) * (phase > 0.9f ? (1 - phase) * 10 : 1);
            light.sprite(pose, x, y, z, size, t * 3 + i * 40, Style.FLAKE, i, SNOW, 0.9f * fade);
        }

        // Frost creeping over the ground, and a cold mist drifting low over it.
        float ground = place.ground(), floor = place.groundY();
        if (ground > 0.02f) light.ground(pose, 0, floor + 0.06f, 0, radius + 4, t * 0.2f, Style.FROST, 1, ICE, (1.3f + 0.5f * zone) * ground);
        for (int i = 0; i < 7 && ground > 0.02f; i++) {
            float drift = Voxels.frac((t + i * 17) / 120);
            float angle = i * 360f / 7 + t * 0.3f, r = radius * (0.55f + 0.35f * Voxels.wave(t, 0.02f, i));
            float rad = (float) Math.toRadians(angle);
            float fade = Mth.sin(drift * Mth.PI);
            light.sprite(pose, (float) Math.cos(rad) * r, floor + 1.2f + 2.5f * drift, -(float) Math.sin(rad) * r, 4 + 2 * drift, t * 0.5f + i * 50,
                    Style.PUFF, i, MIST, 0.22f * fade * ground);
        }

        // A glint of frost on each hand, and a cold breath curling up off the shoulders.
        for (int side = -1; side <= 1; side += 2)
            light.sprite(pose, side * 6, 11.3f, 0, 1.8f + 0.3f * Voxels.wave(t, 0.2f, side), t * 2, Style.STAR, 3, FROST, 1);
        GemAuras.risingLight(pose, light, t, 6, 50, 5, 22, 14, 0.9f, TOPAZ, SNOW, 47, Style.MOTE, 0.8f);
        // And the cold about them, standing up behind them like a breath.
        light.backdrop(pose, 0, 15, 0, 13, 20, 8, 0, Style.AURA, AuraLight.MIST, TOPAZ, 0.55f + 0.5f * zone);
    }
}
