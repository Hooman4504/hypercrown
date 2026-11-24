package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.hooman.hypercrown.client.stand.Voxels.Part;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * The Wind Sapphire's stand, the Howling Zephyr: a lithe, masked dancer in cloud-white and sky-blue, a crest of
 * feathers swept back from its head, feathered fins on its back, two long scarves streaming from its collar, and a
 * whirlwind for legs. Its ability (Updraft) crouches and springs upward, arms sweeping up and out; its ultimate (the
 * tornado) spins it faster and faster with its arms out, scarves flying, until it stops and sends the storm forward.
 */
final class HowlingZephyr implements GemStands.Figure {
    private static final int CLOUD = 0xEEF8FF, SKY = 0xA2DCF6, TEAL = 0x4DA9CB, DEEP = 0x22607E, GALE = 0xD8F6FF;

    /** Cloud, in a robe and scarves. */
    @Override
    public Voxels.Mat material(int color) {
        return switch (color) {
            case SKY, TEAL, DEEP -> Voxels.Mat.CLOTH;
            default -> Voxels.Mat.SMOOTH;
        };
    }

    private static final Part TORSO = new Part()
            .box(-3.4f, 0, -2.2f, 3.4f, 7, 2.2f, SKY)
            .box(-4.4f, 6.5f, -2.7f, 4.4f, 11.5f, 2.7f, CLOUD)
            .box(-4.6f, 11, -2.9f, 4.6f, 12.2f, 2.9f, TEAL)               // collar
            .box(-3.6f, 3, -2.45f, 3.6f, 4, 2.45f, TEAL)                  // sash
            .glow(-1.2f, 8, -2.95f, 1.2f, 10, -2.7f, GALE)                // the sapphire at its chest
            .box(-0.4f, 4, -2.45f, 0.4f, 8, -2.2f, DEEP)
            .pair(-6.2f, 9.8f, -2.4f, -4.2f, 12, 2.4f, SKY, Kind.SOLID);  // shoulders

    private static final Part HEAD = new Part()
            .box(-2.8f, 0, -2.8f, 2.8f, 5.8f, 2.8f, CLOUD)
            .box(-3, 2.2f, -3.05f, 3, 3.8f, -2.8f, DEEP)                  // its mask's band
            .glow(-2.2f, 2.6f, -3.2f, -0.6f, 3.4f, -3, GALE)              // and the eyes in it
            .glow(0.6f, 2.6f, -3.2f, 2.2f, 3.4f, -3, GALE)
            .box(-0.6f, 0.6f, -3.3f, 0.6f, 2.2f, -2.8f, SKY)              // a beak of a nose
            .box(-0.7f, 5.3f, -2, 0.7f, 7, 4, SKY)                         // a crest of feathers swept back
            .box(-0.5f, 6, 2, 0.5f, 7.6f, 7.5f, TEAL)
            .pair(-2.6f, 4.6f, 1, -1.6f, 6, 5.8f, SKY, Kind.SOLID)
            .glow(-0.35f, 6.6f, 7, 0.35f, 7.4f, 8.6f, GALE);

    private static final Part UPPER_ARM = new Part()
            .box(-1.3f, -6.5f, -1.3f, 1.3f, 0, 1.3f, SKY);
    private static final Part FOREARM = new Part()
            .box(-1.35f, -6.5f, -1.35f, 1.35f, 0, 1.35f, CLOUD)
            .box(-1.6f, -2, -1.6f, 1.6f, -0.8f, 1.6f, TEAL)               // armband
            .box(-1.2f, -8.4f, -1.2f, 1.2f, -6.5f, 1.2f, CLOUD)
            .glow(-0.5f, -9, -0.5f, 0.5f, -8.4f, 0.5f, GALE);

    /** One length of a scarf (they taper, so there are a few widths). */
    private static final Part[] SCARF = new Part[8];

    static {
        for (int i = 0; i < SCARF.length; i++) {
            float w = 1.7f - 0.13f * i;
            int color = i >= 6 ? GALE : i % 2 == 0 ? TEAL : SKY;
            SCARF[i] = new Part().add(-w, -2.7f, -0.25f, w, 0, 0.25f, color, i >= 6 ? Kind.GLOW : Kind.SOLID);
        }
    }

    // Updraft, over the ability's 18 ticks: crouched, then sprung upward past where it holds with arms swept up; the
    // arms spread out wide (pushing everything away); held, then settled.
    private static final float[] CROUCH = {0, 0, .14f, 1, .26f, 0};
    private static final float[] LAUNCH = {0, 0, .14f, 0, .3f, 1.12f, .38f, 1, .66f, 1, 1, 0};
    private static final float[] SPREAD = {0, 0, .36f, 0, .5f, 1.05f, .58f, 1, .8f, 1, 1, 0};
    // The tornado (its channel is the first four sevenths): arms out, it spins four times, quickening, then slows to
    // face front just as the channel ends; it sends the storm forward with both arms, holds, then settles.
    private static final float[] SPIN = {0, 0, .05f, 0, .45f, .75f, .57f, 1};
    private static final float[] OUT = {0, 0, .1f, 1, .5f, 1, .6f, 0};
    private static final float[] SEND = {0, 0, .55f, 0, .62f, 1.1f, .68f, 1, .88f, 1, 1, 0};

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a) {
        float t = a.t(), p = a.ability(), u = a.ultimate();
        float crouch = Voxels.keys(p, CROUCH), launch = Voxels.keys(p, LAUNCH), spread = Voxels.keys(p, SPREAD);
        float spin = 1440 * Voxels.keys(u, SPIN), out = Voxels.keys(u, OUT), send = Voxels.keys(u, SEND);
        float drag = a.drag();
        // Light and restless: it bobs higher and quicker than the others, and sways like a dancer.
        float bob = Voxels.wave(t, 0.08f, 0.2f);
        float hover = bob * 1.8f - 3 * crouch + 7 * launch + 2 * out;
        float sway = Voxels.wave(t, 0.05f, 3.3f);
        pose.pushPose();
        pose.translate(0, hover, -2 * send);
        pose.mulPose(Axis.YP.rotationDegrees(spin + 6 * sway * (1 - out)));
        pose.mulPose(Axis.XP.rotationDegrees(1.5f * bob - 9 * crouch + 6 * launch - 4 * out - 10 * send));
        pose.mulPose(Axis.ZP.rotationDegrees(3 * sway));

        vortex(pose, sink, t, a, launch, out);
        sink.draw(pose, TORSO);
        fins(pose, sink, t, a, launch + spread);
        // The scarves: streaming back, rippling, blown out level while it spins.
        for (int side = -1; side <= 1; side += 2) scarf(pose, sink, t, a, side, drag, out, launch);

        // The head, a beat behind the body; it looks up as it springs, and out ahead as it sends the storm.
        pose.pushPose();
        Voxels.turn(pose, 0, 12.2f, 0, 2 * Voxels.wave(t - 4, 0.05f, 3.3f) + 16 * launch - 6 * crouch - 8 * send,
                Voxels.wave(t, 0.015f, 6) * 18 * (1 - out) * (1 - Math.min(1, launch)), -4 * sway);
        sink.draw(pose, HEAD);
        pose.popPose();

        // Arms: light at its sides, drifting a beat behind like a dancer's; swept back as it crouches, up as it
        // springs, and out wide; held out level as it spins, then thrust forward to send the storm.
        for (int side = -1; side <= 1; side += 2) {
            float swing = Voxels.wave(t - 6, 0.06f, side * 2.1f) * 6;
            float rx = 6 + swing - 0.6f * drag - 25 * crouch + 160 * launch * (1 - Voxels.clamp01(spread)) + 12 * spread + 8 * out + 84 * send;
            float rz = side * (12 + 6 * Voxels.wave(t - 3, 0.04f, side) + 92 * spread + 74 * out - 6 * send);
            float elbow = Math.max(0, 18 + 6 * Voxels.wave(t - 10, 0.06f, side + 5) + 22 * crouch - 12 * launch - 14 * out - 16 * send);
            Voxels.limb(pose, sink, side * 5.2f, 10.2f, 0, rx, 0, rz, UPPER_ARM, 6.5f, elbow, FOREARM, null);
        }
        pose.popPose();

        // Feathers caught in its wind, circling it.
        float whirl = t * 3 + a.abilityTime() * 18 + a.ultimateTime() * 14;
        for (int i = 0; i < 4; i++) {
            pose.pushPose();
            pose.translate(0, hover + 2 + 10 * Voxels.wave(t, 0.03f, i * 1.9f), 0);
            pose.mulPose(Axis.YP.rotationDegrees(whirl + i * 90));
            pose.translate(11 + 3 * Voxels.wave(t, 0.04f, i) + 6 * out, 0, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(30 + 25 * Voxels.wave(t, 0.1f, i * 3)));
            sink.box(pose, -0.3f, -1.4f, -0.12f, 0.3f, 1.4f, 0.12f, CLOUD, Kind.SOLID);
            sink.box(pose, -0.12f, -1.6f, -0.18f, 0.12f, 1.6f, 0.18f, TEAL, Kind.SOLID);
            pose.popPose();
        }
    }

    /** A whirlwind for legs: rings turning, each smaller and quicker below, its tip wandering. */
    private static void vortex(PoseStack pose, Voxels.Sink sink, float t, GemStands.Anim a, float launch, float out) {
        float swirl = t * 5 + a.abilityTime() * 32 + a.ultimateTime() * 26;
        float widen = 1 + 0.35f * launch + 0.7f * out;
        int[] counts = {10, 9, 8, 6, 5};
        float[] radius = {4.2f, 3.6f, 2.9f, 2.2f, 1.5f};
        for (int j = 0; j < counts.length; j++) {
            pose.pushPose();
            float wander = (j + 1) / 5f;
            pose.translate(1.4f * Voxels.wave(t - j * 3, 0.05f, 1) * wander, -1.5f - 3.1f * j, 0.8f * Voxels.wave(t - j * 3, 0.04f, 4) * wander);
            pose.mulPose(Axis.XP.rotationDegrees(-a.drag() * 0.4f * wander + 6 * Voxels.wave(t, 0.03f, j)));
            pose.mulPose(Axis.ZP.rotationDegrees(-0.4f * a.sideDrag() * wander));
            float r = radius[j] * widen;
            float start = swirl * (1 + 0.35f * j) + j * 17;
            for (int i = 0; i < counts[j]; i++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(start + i * 360f / counts[j]));
                pose.translate(r, 0, 0);
                pose.mulPose(Axis.XP.rotationDegrees(20));
                boolean bright = (i + j) % 3 == 0;
                float s = 0.7f - 0.06f * j;
                sink.box(pose, -s * 0.5f, -s, -s * 1.3f, s * 0.5f, s, s * 1.3f, bright ? GALE : j % 2 == 0 ? CLOUD : SKY, bright ? Kind.GLOW : Kind.SOLID);
                pose.popPose();
            }
            pose.popPose();
        }
    }

    /** Feathered fins on its back, fanned up and out, fluttering; they flare as it springs. */
    private static void fins(PoseStack pose, Voxels.Sink sink, float t, GemStands.Anim a, float flare) {
        float[] length = {9, 11, 7.5f};
        for (int side = -1; side <= 1; side += 2) {
            for (int j = 0; j < 3; j++) {
                float flutter = 4 * Voxels.wave(t - j * 2, 0.11f, side + j);
                pose.pushPose();
                pose.translate(side * 1.6f, 9.5f, 2.8f);
                pose.mulPose(Axis.ZP.rotationDegrees(-side * (22 + j * 24 + flutter + 14 * flare)));
                pose.mulPose(Axis.XP.rotationDegrees(-28 - 6 * j - 0.3f * a.drag()));
                float len = length[j];
                sink.box(pose, -0.6f, 0, -0.25f, 0.6f, len, 0.25f, j == 1 ? CLOUD : SKY, Kind.SOLID);
                sink.box(pose, -0.35f, len, -0.2f, 0.35f, len + 1.6f, 0.2f, GALE, Kind.GLOW);
                pose.popPose();
            }
        }
    }

    /** A scarf from the back of its collar: each length turned a little from the last, a ripple running down it. */
    private static void scarf(PoseStack pose, Voxels.Sink sink, float t, GemStands.Anim a, int side, float drag, float out, float launch) {
        pose.pushPose();
        pose.translate(side * 2.4f, 11.4f, 2.9f);
        // Streaming back and down; level when it spins or is pulled along fast; down as it springs up.
        pose.mulPose(Axis.XP.rotationDegrees(-(58 + 0.9f * drag + 32 * out - 20 * launch)));
        pose.mulPose(Axis.ZP.rotationDegrees(side * (8 + 10 * out) - 0.3f * a.sideDrag()));
        float amp = 9 + 8 * out + 0.15f * Math.abs(drag);
        for (int i = 0; i < SCARF.length; i++) {
            float ripple = amp * (float) Math.sin(t * 0.18f - i * 0.85f + side);
            pose.mulPose(Axis.XP.rotationDegrees(ripple * (i == 0 ? 0.4f : 1)));
            pose.mulPose(Axis.ZP.rotationDegrees(5 * (float) Math.sin(t * 0.13f - i * 0.7f + side * 2)));
            sink.draw(pose, SCARF[i]);
            pose.translate(0, -2.6f, 0);
        }
        pose.popPose();
    }
}
