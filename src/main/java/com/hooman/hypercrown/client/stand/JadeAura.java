package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.fx.AuraLight;
import com.hooman.hypercrown.client.fx.AuraLight.Style;
import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * The Tectonic Jade's aura, the Jade Colossus's earth: four rocks with jade growing from them circling its holder's
 * waist, jade crystals breaking through the ground about their feet, the ground cracked with green light, and now and
 * then a ring of light running out across it. Its guard gathers the rocks into a wall in front, joined by light; the
 * quake sends ring after ring.
 */
final class JadeAura implements GemAuras.Aura {
    private static final int STONE = 0x56645A, SLATE = 0x7B897E, MOSS = 0x34463A, JADE = 0x3CFF7E, PALE = 0xB2FFCC;
    /** How often a ring of light runs out across the ground, and how long it runs, in ticks. */
    private static final float PULSE_EVERY = 90, PULSE_TICKS = 30;

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t();
        for (int i = 0; i < 4; i++) {
            float wobble = Voxels.wave(t, 0.05f, i * 1.4f);
            pose.pushPose();
            rockAt(pose, a, i);
            pose.mulPose(Axis.YP.rotationDegrees(t * 1.5f + i * 70));
            pose.mulPose(Axis.XP.rotationDegrees(20 * wobble));
            rock(pose, sink, i);
            pose.popPose();
        }

        // Jade crystals breaking through the ground, tilted outward (sinking back into it as they leave it).
        float ground = place.ground();
        for (int i = 0; i < 5 && ground > 0.05f; i++) {
            float angle = i * 72 + 15;
            float tall = crystal(t, i) * ground;
            pose.pushPose();
            GemAuras.onRing(pose, angle, 6 + 1.5f * Voxels.hash(i, 82), place.groundY() - 0.6f * (1 - ground));
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.mulPose(Axis.ZP.rotationDegrees(-25));
            sink.box(pose, -0.9f, -0.2f, -0.9f, 0.9f, 0.4f, 0.9f, STONE, Kind.SOLID);
            sink.box(pose, -0.45f, 0.4f, -0.45f, 0.45f, tall, 0.45f, JADE, Kind.GLOW);
            sink.box(pose, 0.3f, 0.2f, -0.3f, 0.75f, tall * 0.6f, 0.2f, PALE, Kind.GLOW);
            pose.popPose();
        }
    }

    private static float crystal(float t, int i) {
        return 1.8f + 1.4f * Voxels.hash(i, 81) + 0.25f * Voxels.wave(t, 0.05f, i);
    }

    /** Where a rock is: circling, or, on guard, gathered side by side in front. */
    private static float[] rockPlace(GemStands.Anim a, int i) {
        float t = a.t(), guard = a.abilityPose(), quake = a.ultimatePose();
        float orbit = t * 1.1f + a.ultimateTime() * 4 + i * 90;
        float wobble = Voxels.wave(t, 0.05f, i * 1.4f);
        float guardX = (i - 1.5f) * 4.2f, guardY = 15 + (i % 2) * 3, guardZ = -9;
        float ox = (float) Math.cos(Math.toRadians(orbit)) * 11, oz = -(float) Math.sin(Math.toRadians(orbit)) * 11, oy = 12 + 1.5f * wobble + 5 * quake;
        return new float[]{ox + (guardX - ox) * guard, oy + (guardY - oy) * guard, oz + (guardZ - oz) * guard};
    }

    private static void rockAt(PoseStack pose, GemStands.Anim a, int i) {
        float[] p = rockPlace(a, i);
        pose.translate(p[0], p[1], p[2]);
    }

    @Override
    public void light(PoseStack pose, AuraLight.Sink light, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t(), guard = a.abilityPose(), quake = a.ultimatePose();

        // The ground cracked with green light about their feet.
        float ground = place.ground(), floor = place.groundY();
        if (ground > 0.02f) light.ground(pose, 0, floor + 0.06f, 0, 12 + 3 * quake, 0, Style.CRACKS, 7, JADE, (0.95f + 0.4f * guard + 0.6f * quake) * ground);

        // A ring of light running out across the ground now and then (one after another through the quake).
        float every = quake > 0.05f ? 18 : PULSE_EVERY;
        float age = t % every;
        if (age < PULSE_TICKS && ground > 0.02f) {
            float k = age / PULSE_TICKS, fade = (1 - k) * (1 - k);
            light.ground(pose, 0, floor + 0.1f, 0, 4 + 14 * Voxels.easeOut(k), 0, Style.PULSE, (int) (t / every), JADE, 1.3f * fade * ground);
        }

        // A glow on each crystal and each rock's jade; on guard, the rocks joined into a wall by light.
        for (int i = 0; i < 5 && ground > 0.02f; i++) {
            float angle = (float) Math.toRadians(i * 72 + 15), r = 6 + 1.5f * Voxels.hash(i, 82);
            light.sprite(pose, (float) Math.cos(angle) * (r + 1), floor + crystal(t, i) * 0.8f * ground, -(float) Math.sin(angle) * (r + 1), 2.6f, 0, Style.MOTE, i, JADE, 0.45f * ground);
        }
        float[] wall = new float[4 * 3];
        for (int i = 0; i < 4; i++) {
            float[] p = rockPlace(a, i);
            System.arraycopy(p, 0, wall, i * 3, 3);
            light.sprite(pose, p[0], p[1] + 1.5f, p[2], 3, 0, Style.MOTE, i + 5, JADE, 0.35f);
        }
        if (guard > 0.05f) light.ribbon(pose, wall, 4, 1.2f, 1.2f, Style.ENERGY, 6, JADE, guard * 1.2f);

        // Motes of green rising slowly off the ground.
        if (ground > 0.02f) GemAuras.risingLight(pose, light, t, 7, 90, 10, floor + 0.5f, 14, 0.9f, JADE, PALE, 89, Style.MOTE, 0.8f * ground);
    }

    /** A rock with jade growing from it, each a little different. */
    private static void rock(PoseStack pose, Voxels.Sink sink, int i) {
        float s = 1.3f + 0.3f * (i % 2);
        sink.box(pose, -s, -s * 0.8f, -s, s, s * 0.8f, s, i % 2 == 0 ? STONE : SLATE, Kind.SOLID);
        sink.box(pose, -s * 0.7f, s * 0.8f, -s * 0.6f, s * 0.5f, s * 1.15f, s * 0.5f, MOSS, Kind.SOLID);
        sink.box(pose, s * 0.2f, s * 0.6f, -0.35f, s * 0.2f + 0.7f, s * 0.6f + 1.6f, 0.35f, JADE, Kind.GLOW);
        if (i % 2 == 1) sink.box(pose, -s - 0.3f, -0.4f, -0.3f, -s + 0.3f, 0.6f, 0.3f, JADE, Kind.GLOW);
    }
}
