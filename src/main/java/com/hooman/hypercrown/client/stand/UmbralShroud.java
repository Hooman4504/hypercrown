package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.hooman.hypercrown.client.stand.Voxels.Part;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * The Shadow Amethyst's stand, the Umbral Shroud: a hooded wraith with nothing in its hood but two violet eyes,
 * amethyst crystals clustered on its shoulders, long bony hands with claws of light, and a cloak torn into strips
 * below, shedding smoke. Its ability (Shadowstep) melts it into its own shadow and has it rise again, claws spread;
 * its ultimate (the gravity well) spreads its cloak and cups a black sphere that swells as the light around it falls
 * in, then thrusts it out.
 */
final class UmbralShroud implements GemStands.Figure {
    private static final int INK = 0x08060D, SHADE = 0x1C1329, PLUM = 0x40205F, AMETHYST = 0xB45CFF, LILAC = 0xE6C4FF;

    /** A shroud of smoke; amethyst growing through it. */
    @Override
    public Voxels.Mat material(int color) {
        return switch (color) {
            case INK, SHADE -> Voxels.Mat.SHADOW;
            case PLUM -> Voxels.Mat.CRYSTAL;
            default -> Voxels.Mat.SMOOTH;
        };
    }

    private static final Part TORSO = new Part()
            .box(-4, 0, -2.4f, 4, 11, 2.4f, SHADE)
            .box(-5.5f, 7, -3.2f, 5.5f, 12.5f, 3.4f, INK)                // a mantle over its shoulders
            .box(-6, 9.5f, -3.4f, 6, 12, 3.6f, SHADE)
            .glow(-0.4f, 1.5f, -2.65f, 0.4f, 7, -2.4f, AMETHYST)          // light where the cloak parts
            .pair(-6.6f, 11.5f, 0, -4.8f, 15, 1.8f, AMETHYST, Kind.GLOW)   // amethyst on its shoulders
            .pair(-5.1f, 12, 1.6f, -3.8f, 16.6f, 3, PLUM, Kind.SOLID)
            .pair(-7.4f, 11, -1.8f, -6, 13.6f, -0.4f, PLUM, Kind.SOLID)
            .glow(-1, 10, 3.4f, 1, 16, 5, AMETHYST)                        // and its back
            .pair(-3.2f, 9, 3.4f, -1.8f, 14, 4.6f, PLUM, Kind.SOLID);

    private static final Part HOOD = new Part()
            .box(-3.8f, 0, -3.2f, 3.8f, 7.5f, 3.8f, SHADE)
            .box(-4, 0, -3.7f, -2.6f, 7.8f, 3.8f, INK)                    // its sides, hanging past the face
            .box(2.6f, 0, -3.7f, 4, 7.8f, 3.8f, INK)
            .box(-4, 6.3f, -4.1f, 4, 8, 3.8f, INK)                         // its brim
            .box(-1.6f, 7.8f, 0, 1.6f, 9.2f, 4.6f, INK)                    // and its peak, drooping back
            .box(-0.9f, 8.4f, 4, 0.9f, 9.4f, 6.2f, SHADE)
            .box(-2.6f, 0, -3.45f, 2.6f, 6.3f, -3.25f, INK)                // the dark within
            .glow(-2, 3.4f, -3.6f, -0.8f, 4.2f, -3.4f, AMETHYST)           // and its eyes
            .glow(0.8f, 3.4f, -3.6f, 2, 4.2f, -3.4f, AMETHYST);

    private static final Part UPPER_ARM = new Part()
            .box(-1.7f, -7.5f, -1.7f, 1.7f, 0, 1.7f, INK);
    private static final Part FOREARM = new Part()
            .box(-1.9f, -4, -1.9f, 1.9f, 0, 1.9f, INK)                    // its sleeve,
            .box(-2.2f, -5, -2.2f, 2.2f, -3.5f, 2.2f, SHADE)               // torn at the cuff,
            .box(-0.9f, -8, -0.9f, 0.9f, -5, 0.9f, PLUM)                   // a bony wrist,
            .box(-1.3f, -9.2f, -1.3f, 1.3f, -7.5f, 1.3f, SHADE)            // a long hand,
            .glow(-1.2f, -12.5f, -1.2f, -0.7f, -9.2f, -0.7f, LILAC)        // and claws
            .glow(-0.25f, -13.2f, -1.2f, 0.25f, -9.2f, -0.7f, LILAC)
            .glow(0.7f, -12.5f, -1.2f, 1.2f, -9.2f, -0.7f, LILAC);

    /** The strips of its torn cloak, three lengths, each frayed at its end. */
    private static final Part[] STRIPS = {strip(14, INK), strip(11, SHADE), strip(16, INK), strip(12.5f, SHADE)};

    private static Part strip(float length, int color) {
        return new Part()
                .box(-1.4f, -length, -0.35f, 1.4f, 0, 0.35f, color)
                .box(-0.9f, -length - 1.6f, -0.3f, 0.2f, -length + 0.2f, 0.3f, color)
                .glow(-0.15f, -length * 0.6f, -0.45f, 0.15f, -length * 0.2f, -0.35f, PLUM);
    }

    // Shadowstep, over the ability's 18 ticks: a flinch, then melted down into its shadow; gone a moment; risen again
    // with its claws spread past where they hold, then settled.
    private static final float[] MELT = {0, 0, .08f, -.08f, .3f, 1, .5f, 1, .62f, 0};
    private static final float[] SPREAD = {0, 0, .48f, 0, .6f, 1.1f, .68f, 1, .85f, 1, 1, 0};
    // The gravity well (its channel is the first two thirds): cloak spread and hands cupped about a swelling sphere,
    // then thrust out past where they hold as it is loosed; held, then drawn back.
    private static final float[] GATHER = {0, 0, .14f, 1.05f, .2f, 1, .62f, 1, .68f, 0};
    private static final float[] THRUST = {0, 0, .63f, 0, .7f, 1.12f, .76f, 1, .9f, 1, 1, 0};

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a) {
        float t = a.t(), p = a.ability(), u = a.ultimate();
        float melt = Voxels.keys(p, MELT), spread = Voxels.keys(p, SPREAD);
        float gather = Voxels.keys(u, GATHER), thrust = Voxels.keys(u, THRUST);
        float drag = a.drag();
        float hover = Voxels.wave(t, 0.04f, 4.2f) * 1.8f + 2 * gather;
        float lean = Voxels.wave(t, 0.03f, 1.1f);
        pose.pushPose();
        // Melting, it sinks and spreads into a pool of shadow.
        pose.translate(0, hover - 14 * melt, 0);
        pose.scale(1 + 0.35f * melt, 1 - 0.88f * melt, 1 + 0.35f * melt);
        // It looms, always leaning in a little; hunched over the sphere, lunging as it rises and as it thrusts.
        pose.mulPose(Axis.XP.rotationDegrees(-6 + 2 * lean - 14 * spread - 12 * gather - 6 * thrust));
        pose.mulPose(Axis.ZP.rotationDegrees(2 * Voxels.wave(t, 0.025f, 2)));

        // The torn cloak: each strip on its own, a beat behind, streaming back as it is pulled, flaring as it spreads.
        float flare = 8 + 20 * spread + 38 * gather + 10 * thrust;
        for (int i = 0; i < 8; i++) {
            float angle = i * 45 + 22.5f, rad = (float) Math.toRadians(angle);
            float swing = flare + 4 * Voxels.wave(t - i * 1.7f, 0.06f, i * 2.3f)
                    - 0.8f * drag * (float) Math.cos(rad) + 0.8f * a.sideDrag() * (float) Math.sin(rad);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.translate(0, 1.5f, -3.4f);
            pose.mulPose(Axis.XP.rotationDegrees(swing));
            pose.mulPose(Axis.ZP.rotationDegrees(3 * Voxels.wave(t - i, 0.05f, i)));
            sink.draw(pose, STRIPS[i % STRIPS.length]);
            pose.popPose();
        }

        sink.draw(pose, TORSO);

        // The hood turns slowly, a beat behind, as if watching; it glares down as it rises and over the sphere.
        pose.pushPose();
        Voxels.turn(pose, 0, 12.5f, -0.3f, 2 * Voxels.wave(t - 7, 0.03f, 1.1f) - 12 * spread - 14 * gather,
                Voxels.wave(t, 0.008f, 3) * 24 * (1 - gather) * (1 - Math.min(1, spread)), 3 * Voxels.wave(t - 3, 0.02f, 5));
        sink.draw(pose, HOOD);
        pose.popPose();

        // Long arms hanging and swaying a beat behind; claws spread wide as it rises; hands cupped forward about the
        // sphere, then thrust straight out.
        for (int side = -1; side <= 1; side += 2) {
            float swing = Voxels.wave(t - 8, 0.04f, side * 1.9f) * 4;
            float rx = 3 + swing - 0.6f * drag - 10 * melt + 60 * spread + 62 * gather + 88 * thrust;
            float ry = side * (32 * gather - 4 * thrust);
            float rz = side * (8 + 46 * spread + 6 * gather);
            float elbow = Math.max(0, 22 + 4 * Voxels.wave(t - 13, 0.04f, side + 3) + 30 * spread + 14 * gather - 22 * thrust);
            Voxels.limb(pose, sink, side * 6.2f, 10.6f, 0, rx, ry, rz, UPPER_ARM, 7.5f, elbow, FOREARM, null);
        }

        // The sphere it cups: a turning black heart in a ring of light, the light around falling in to it; loosed, it
        // flies out, swelling, and is gone.
        float grow = Voxels.smoother(u / 0.62f) * Voxels.clamp01(gather * 1.4f);
        float flight = Voxels.clamp01((u - 0.66f) / 0.2f);
        if (grow > 0.01f || (flight > 0 && flight < 1)) {
            float r = (0.6f + 2.8f * grow) * (flight > 0 ? 1 + 1.6f * flight : 1) * (flight > 0 ? 1 - Voxels.smoother(flight) : 1);
            pose.pushPose();
            pose.translate(0, 9, -13.5f - 30 * flight);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(a.ultimateTime() * 11));
            pose.mulPose(Axis.XP.rotationDegrees(a.ultimateTime() * 7));
            sink.box(pose, -r, -r, -r, r, r, r, INK, Kind.SOLID);
            pose.popPose();
            pose.mulPose(Axis.XP.rotationDegrees(70));
            pose.mulPose(Axis.YP.rotationDegrees(a.ultimateTime() * 9));
            Voxels.ring(pose, sink, r + 1.1f, 0, 14, 0.5f + 0.15f * r, 0.25f, 0.3f, AMETHYST, Kind.GLOW);
            pose.popPose();
            // Motes of light spiralling in, quicker as it swells.
            if (flight <= 0) {
                for (int i = 0; i < 10; i++) {
                    float in = Voxels.frac(a.ultimateTime() * 0.045f + i / 10f);
                    float dist = r + 1 + 11 * (1 - in), angle = i * 137.5f + in * 220;
                    pose.pushPose();
                    pose.translate(0, 9, -13.5f);
                    pose.mulPose(Axis.YP.rotationDegrees(angle));
                    pose.mulPose(Axis.ZP.rotationDegrees(30 * (float) Math.sin(i * 2.1f)));
                    pose.translate(dist, 0, 0);
                    float s = 0.25f + 0.35f * in;
                    sink.box(pose, -s, -s, -s, s, s, s, LILAC, Kind.GLOW);
                    pose.popPose();
                }
            }
        }
        pose.popPose();

        // Smoke shed from its hem, rising and thinning; and slips of shadow pooled under it as it melts.
        for (int i = 0; i < 6; i++) {
            float rise = Voxels.frac(t * 0.012f + i / 6f + 0.3f * Voxels.hash(i, 9));
            float angle = i * 60 + 25 * Voxels.hash(i, 11) + t * 0.4f, radius = 4 + 4 * rise;
            float s = 1.3f * (1 - rise) * (1 + 0.6f * melt);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.translate(radius, hover - 15 + 12 * rise - 6 * melt, 0);
            pose.mulPose(Axis.YP.rotationDegrees(t * 2 + i * 30));
            sink.box(pose, -s, -s * 0.8f, -s, s, s * 0.8f, s, i % 3 == 0 ? PLUM : SHADE, Kind.SOLID);
            pose.popPose();
        }
    }
}
