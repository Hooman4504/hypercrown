package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.fx.AuraLight;
import com.hooman.hypercrown.client.fx.AuraLight.Style;
import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * The Wind Sapphire's aura, the Howling Zephyr's gale: a whirlwind about its holder's feet, streaks of wind spiralling
 * up their body, a scarf streaming from their neck and feathers tumbling about them. Updraft sends the streaks racing
 * upward; the tornado widens the whirl, raises it and spins it hard.
 */
final class WindAura implements GemAuras.Aura {
    private static final int CLOUD = 0xEEF8FF, SKY = 0xA2DCF6, TEAL = 0x4DA9CB, DEEP = 0x22607E, GALE = 0xD8F6FF;

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t(), storm = a.ultimatePose();

        // The scarf: from the back of the neck, streaming behind, rippling, longer as they move.
        float speed = (float) Math.sqrt(a.forward() * a.forward() + a.side() * a.side());
        // (Hanging down the back at rest, lifted out behind as they run; a negative x turn swings it back.)
        float lift = Mth.clamp(speed * 300, 0, 75) + 10 * storm;
        pose.pushPose();
        pose.translate(0, 23.5f, 2.4f);
        pose.mulPose(Axis.XP.rotationDegrees(-12 - lift - 6 * Voxels.wave(t, 0.1f, 2)));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.clamp(-a.side() * 150, -40, 40)));
        for (int k = 0; k < 7; k++) {
            float w = 1.1f - k * 0.08f;
            sink.box(pose, -w, -2.4f, -0.2f, w, 0, 0.2f, k % 2 == 0 ? TEAL : DEEP, Kind.SOLID);
            pose.translate(0, -2.3f, 0);
            pose.mulPose(Axis.XP.rotationDegrees(14 * Mth.sin(t * 0.35f - k * 0.9f)));
            pose.mulPose(Axis.ZP.rotationDegrees(6 * Mth.sin(t * 0.27f - k * 0.7f)));
        }
        sink.box(pose, -0.5f, -1, -0.15f, 0.5f, 0, 0.15f, GALE, Kind.GLOW);
        pose.popPose();

        // Feathers tumbling about.
        for (int i = 0; i < 4; i++) {
            float angle = t * 1.8f + i * 90 + 30 * Voxels.wave(t, 0.04f, i);
            pose.pushPose();
            GemAuras.onRing(pose, angle, 10 + 1.5f * Voxels.wave(t, 0.05f, i + 3), 6 + i * 6 + 2 * Voxels.wave(t, 0.07f, i));
            pose.mulPose(Axis.YP.rotationDegrees(angle * 2));
            pose.mulPose(Axis.ZP.rotationDegrees(40 * Voxels.wave(t, 0.09f, i + 1)));
            sink.box(pose, -0.4f, -1.4f, -0.08f, 0.4f, 1.4f, 0.08f, i % 2 == 0 ? CLOUD : SKY, Kind.SOLID);
            sink.box(pose, -0.08f, -1.7f, -0.12f, 0.08f, 1.6f, 0.12f, TEAL, Kind.SOLID);
            pose.popPose();
        }
    }

    @Override
    public void light(PoseStack pose, AuraLight.Sink light, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t(), draft = a.abilityPose(), storm = a.ultimatePose();
        float spin = t * 6 + a.abilityTime() * 12 + a.ultimateTime() * 30;

        // The whirlwind about the feet, widening as it rises, and a tighter one within it turning the other way. (It goes
        // with the feet into the air, but stays out of the ground when they crouch.)
        float lift = place.ground() > 0 ? Math.max(0, place.groundY()) : 0;
        light.band(pose, 5.5f + 4 * storm, 9 + 7 * storm, lift + 0.2f, lift + 7 + 6 * storm, spin, 32, Style.WIND, 0, GALE, 1.4f + 0.3f * draft + 0.3f * storm);
        light.band(pose, 4.2f + 2 * storm, 5.5f + 3 * storm, lift + 0.3f, lift + 4 + 3 * storm, -spin * 1.3f, 24, Style.WIND, 1, SKY, 1f + 0.4f * storm);

        // Streaks spiralling up the body: three, each a trail of light climbing as it turns.
        for (int i = 0; i < 3; i++) {
            float period = 40 / (1 + 1.5f * draft), phase = Voxels.frac((t + i * period / 3) / period);
            float y = 2 + 30 * phase, radius = 8.5f + 2 * Mth.sin(phase * Mth.PI) + 4 * storm;
            float head = spin * 0.7f + i * 120 + phase * 260;
            int n = 10;
            float[] points = new float[n * 3];
            for (int k = 0; k < n; k++) {
                float rad = (float) Math.toRadians(head - k * 8);
                points[k * 3] = (float) Math.cos(rad) * radius;
                points[k * 3 + 1] = y - k * 0.55f;
                points[k * 3 + 2] = -(float) Math.sin(rad) * radius;
            }
            light.ribbon(pose, points, n, 0.6f, 0.6f, Style.TRAIL, i, CLOUD, 1.6f * Mth.sin(phase * Mth.PI));
        }
        // The scarf's end catching the light.
        GemAuras.risingLight(pose, light, t * 1.6f, 5, 40, 9, 1, 26, 0.8f, GALE, SKY, 97, Style.MOTE, 0.7f);
    }
}
