package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.hooman.hypercrown.client.stand.Voxels.Part;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * The Void Emerald's stand, the Hollow Crescent: a tall, thin thing of void-black with a hollow at its heart, a
 * crescent where its face should be and a single emerald eye floating in it. Its body is in pieces that never quite
 * touch, the lowest only shards; its long arms end in claws of light, and a broken ring of light turns about its waist.
 * Its ability (Fold) folds it to a sliver as it turns about; its ultimate (the rift) draws one arm across its body
 * and slashes, loosing a crescent of light.
 */
final class HollowCrescent implements GemStands.Figure {
    private static final int VOID = 0x0B0614, DUSK = 0x25133C, MAUVE = 0x4D2C6E, VIOLET = 0x9A42FF, EMERALD = 0x38FFA4;

    /** A body of shadow, its crescent and limbs edged in dark crystal. */
    @Override
    public Voxels.Mat material(int color) {
        return switch (color) {
            case VOID, DUSK -> Voxels.Mat.SHADOW;
            case MAUVE -> Voxels.Mat.CRYSTAL;
            default -> Voxels.Mat.SMOOTH;
        };
    }

    private static final Part CHEST = new Part()
            .box(-4, 5, -2.2f, 4, 12, 2.2f, DUSK)
            .box(-4.6f, 10.4f, -2.5f, 4.6f, 12.3f, 2.5f, VOID)
            // the hollow at its heart: a black pit ringed with light
            .box(-1.6f, 6.6f, -2.45f, 1.6f, 9.6f, -2.2f, VOID)
            .glow(-2.2f, 9.6f, -2.55f, 2.2f, 10.2f, -2.2f, VIOLET)
            .glow(-2.2f, 6, -2.55f, 2.2f, 6.6f, -2.2f, VIOLET)
            .glow(-2.2f, 6.6f, -2.55f, -1.6f, 9.6f, -2.2f, VIOLET)
            .glow(1.6f, 6.6f, -2.55f, 2.2f, 9.6f, -2.2f, VIOLET)
            .pair(-6.6f, 10, -2, -4, 12.6f, 2, MAUVE, Kind.SOLID)       // shoulders
            .pair(-6.3f, 12.6f, -0.7f, -5.2f, 15.4f, 0.7f, MAUVE, Kind.SOLID)
            .pair(-6.1f, 15.4f, -0.5f, -5.4f, 16.8f, 0.5f, VIOLET, Kind.GLOW)
            .box(-0.7f, 6, 2.2f, 0.7f, 12, 3.1f, MAUVE);                  // a spine down its back
    private static final Part PELVIS = new Part()
            .box(-3, -1, -1.8f, 3, 2, 1.8f, DUSK)
            .box(-3.3f, 1.4f, -2, 3.3f, 2.2f, 2, VOID)
            .glow(-0.5f, -0.6f, -2.05f, 0.5f, 1.4f, -1.8f, VIOLET);

    private static final Part HEAD = new Part()
            .box(-0.8f, 0, -0.8f, 0.8f, 1.5f, 0.8f, VOID)                 // neck
            .box(-3, 1.2f, -1.4f, 3, 2.6f, 1.4f, DUSK)                    // the crescent: its base,
            .pair(-4.6f, 2, -1.3f, -3, 4.6f, 1.3f, DUSK, Kind.SOLID)      // its sides rising,
            .pair(-4.4f, 4.6f, -1.1f, -3.2f, 6.8f, 1.1f, MAUVE, Kind.SOLID)
            .pair(-3.8f, 6.8f, -0.9f, -2.8f, 8.4f, 0.9f, MAUVE, Kind.SOLID)
            .pair(-3, 8.2f, -0.7f, -2.1f, 9.6f, 0.7f, VIOLET, Kind.GLOW)  // and its burning tips
            .glow(-2.9f, 2.6f, -1.2f, 2.9f, 2.9f, 1.2f, VIOLET);         // light along its inner edge

    private static final Part UPPER_ARM = new Part()
            .box(-1.1f, -8.5f, -1.1f, 1.1f, 0, 1.1f, MAUVE)
            .box(-1.3f, -9, -1.3f, 1.3f, -7.8f, 1.3f, VOID);
    private static final Part FOREARM = new Part()
            .box(-1, -8, -1, 1, 0, 1, DUSK)
            .glow(-1.2f, -7, -0.3f, -1, -1, 0.3f, VIOLET)                // a seam of light down its outer side
            .box(-1.3f, -9.5f, -1.3f, 1.3f, -8, 1.3f, VOID)
            .glow(-1.2f, -14, -1.25f, -0.6f, -9.5f, -0.65f, VIOLET)      // claws
            .glow(-0.3f, -15, -1.25f, 0.3f, -9.5f, -0.65f, VIOLET)
            .glow(0.6f, -14, -1.25f, 1.2f, -9.5f, -0.65f, VIOLET);
    private static final Part FOREARM_L = FOREARM.mirrored();

    // Fold, over the ability's 18 ticks: a breath out, then folded flat to a sliver as it turns once about, and
    // unfolding a touch past itself.
    private static final float[] FOLD = {0, 0, .1f, -.12f, .32f, 1, .58f, 1, .8f, -.06f, 1, 0};
    // The rift (its wind-up is the first two fifths): the right arm drawn across the body, then slashed out wide past
    // where it stops, held while the crescent flies, and lowered.
    private static final float[] DRAW = {0, 0, .25f, 1.05f, .32f, 1, .4f, 1, .45f, 0};
    private static final float[] SLASH = {0, 0, .39f, 0, .47f, 1.12f, .53f, 1, .78f, 1, 1, 0};

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a) {
        float t = a.t(), p = a.ability(), u = a.ultimate();
        float fold = Voxels.keys(p, FOLD), turn = 360 * Voxels.smoother((p - 0.18f) / 0.5f);
        float draw = Voxels.keys(u, DRAW), slash = Voxels.keys(u, SLASH);
        float drag = a.drag();
        float hover = Voxels.wave(t, 0.05f, 2.2f) * 1.6f;
        float lean = Voxels.wave(t, 0.04f, 0.3f);
        pose.pushPose();
        pose.translate(0, hover, 0);
        // Folding, it turns once about and thins to a sliver.
        pose.mulPose(Axis.YP.rotationDegrees(turn - 22 * draw + 24 * slash));
        pose.scale(1 - 0.9f * fold, 1 + 0.12f * fold, 1 - 0.3f * fold);
        // It hunches, always a little; into the wind-up, and lunges into the slash.
        pose.mulPose(Axis.XP.rotationDegrees(-5 + 2 * lean - 6 * draw - 8 * slash));

        // Each piece of it drifts on its own, a beat apart, never quite touching the next.
        float apart = 1 + 0.6f * a.abilityPose();
        pose.pushPose();
        pose.translate(0.3f * Voxels.wave(t - 8, 0.05f, 1), -0.6f * apart + 0.4f * Voxels.wave(t - 8, 0.06f, 3), 0);
        pose.mulPose(Axis.ZP.rotationDegrees(2 * Voxels.wave(t - 8, 0.04f, 5) - 0.5f * a.sideDrag()));
        pose.mulPose(Axis.XP.rotationDegrees(-0.4f * drag));
        sink.draw(pose, PELVIS);
        shards(pose, sink, t, a, drag);
        pose.popPose();

        // The core between its pieces: a turning emerald.
        pose.pushPose();
        pose.translate(0, 3.4f + 0.3f * Voxels.wave(t, 0.08f, 0), 0);
        pose.mulPose(Axis.YP.rotationDegrees(t * 4 + a.abilityTime() * 20));
        pose.mulPose(Axis.ZP.rotationDegrees(45));
        sink.box(pose, -0.9f, -0.9f, -0.9f, 0.9f, 0.9f, 0.9f, EMERALD, Kind.GLOW);
        pose.popPose();

        sink.draw(pose, CHEST);

        // The head tilts and drifts a beat behind; it fixes on the way it slashes.
        pose.pushPose();
        Voxels.turn(pose, 0, 12.3f, 0, 3 * Voxels.wave(t - 4, 0.04f, 0.3f) + 6 * slash,
                Voxels.wave(t, 0.01f, 1.4f) * 18 * (1 - Math.min(1, draw + slash)) + 18 * draw - 16 * slash,
                6 * Voxels.wave(t - 2, 0.03f, 6) * (1 - draw));
        sink.draw(pose, HEAD);
        // The eye floating in the crescent: it flares as it folds and as it strikes.
        float eye = 1.1f * (1 + 0.5f * Math.max(0, fold) + 0.3f * slash) * (0.9f + 0.1f * (float) Math.sin(t * 0.5f));
        pose.translate(0, 5 + 0.35f * Voxels.wave(t, 0.09f, 2), 0);
        sink.box(pose, -eye, -eye, -eye * 0.8f, eye, eye, eye * 0.8f, EMERALD, Kind.GLOW);
        pose.popPose();

        // Long arms hanging and swaying a beat behind; for the rift the right is drawn across the body to the left, then
        // slashed out to the right as the left swings wide to balance it.
        for (int side = -1; side <= 1; side += 2) {
            boolean right = side < 0;
            float swing = Voxels.wave(t - 6, 0.045f, side * 1.7f) * 4;
            float rx = 4 + swing - 0.6f * drag + (right ? 82 * draw + 88 * slash : 30 * draw - 10 * slash);
            float ry = right ? -78 * draw + 72 * slash : 0;
            float rz = side * (7 - 5 * fold + (right ? 0 : 30 * slash)) + 2 * Voxels.wave(t, 0.05f, side);
            float elbow = Math.max(0, 20 + 4 * Voxels.wave(t - 12, 0.05f, side + 4) - 15 * fold + (right ? 55 * draw - 18 * slash : 12 * draw));
            Voxels.limb(pose, sink, side * 5.4f, 11.2f, 0, rx, ry, rz, UPPER_ARM, 8.5f, elbow, right ? FOREARM : FOREARM_L, null);
        }

        // The crescent loosed by the slash, flying out ahead, widening and fading.
        float flight = Voxels.clamp01((u - 0.44f) / 0.32f);
        if (flight > 0 && flight < 1) {
            float fade = 1 - Voxels.smoother(flight);
            pose.pushPose();
            pose.translate(0, 9, -8 - 46 * flight);
            pose.mulPose(Axis.XP.rotationDegrees(8));
            float radius = 9 + 7 * flight;
            Voxels.arc(pose, sink, radius, 25, 155, 13, 1.3f, 1.4f * fade + 0.2f, 0.6f, VIOLET, Kind.GLOW);
            Voxels.arc(pose, sink, radius - 0.6f, 50, 130, 7, 1, 0.5f * fade + 0.1f, 0.4f, EMERALD, Kind.GLOW);
            pose.popPose();
        }
        // The arc its claws leave as they cut.
        if (slash > 0.05f && u < 0.7f) {
            float reach = -78 * draw + 72 * slash, fade = Voxels.clamp01((0.7f - u) / 0.15f);
            pose.pushPose();
            pose.translate(-5.4f, 11.2f, 0);
            pose.mulPose(Axis.YP.rotationDegrees(90));
            Voxels.arc(pose, sink, 17, Math.min(-78, reach), reach, 9, 0.9f, 0.5f * fade, 0.3f, VIOLET, Kind.GLOW);
            pose.popPose();
        }
        pose.popPose();

        // A broken ring of light turning about its waist; it spins fast as it folds and as the rift is drawn.
        pose.pushPose();
        pose.translate(0, 3 + hover, 0);
        pose.mulPose(Axis.XP.rotationDegrees(12 + 4 * Voxels.wave(t, 0.03f, 1)));
        pose.mulPose(Axis.ZP.rotationDegrees(6 * Voxels.wave(t, 0.025f, 3)));
        pose.mulPose(Axis.YP.rotationDegrees(t * 1.6f + a.abilityTime() * 22 + a.ultimateTime() * 9));
        float ring = 10.5f * (1 - 0.35f * Math.max(0, fold)) + 2 * draw;
        Voxels.arc(pose, sink, ring, 0, 200, 11, 0.9f, 0.35f, 0.35f, VIOLET, Kind.GLOW);
        pose.popPose();
    }

    /** Shards below the pelvis, each smaller, turning, drifting a beat behind the one above and trailing as it is pulled. */
    private static void shards(PoseStack pose, Voxels.Sink sink, float t, GemStands.Anim a, float drag) {
        float[] y = {-5, -9.2f, -13}, size = {2.5f, 1.9f, 1.3f};
        float spin = a.abilityTime() * 25 + a.ultimateTime() * 12;
        for (int i = 0; i < 3; i++) {
            pose.pushPose();
            float trail = (i + 1) * (0.06f * drag);
            pose.translate(0.8f * Voxels.wave(t - 5 * i, 0.05f, i * 2f) + 0.05f * (i + 1) * -a.sideDrag(),
                    y[i] + 0.5f * Voxels.wave(t - 5 * i, 0.07f, i), trail);
            pose.mulPose(Axis.YP.rotationDegrees(t * (2 + i) + spin + i * 40));
            pose.mulPose(Axis.ZP.rotationDegrees(45));
            float s = size[i];
            sink.box(pose, -s, -s, -s * 0.7f, s, s, s * 0.7f, i == 2 ? MAUVE : DUSK, Kind.SOLID);
            sink.box(pose, -s * 0.35f, -s * 0.35f, -s * 0.75f, s * 0.35f, s * 0.35f, s * 0.75f, VIOLET, Kind.GLOW);
            pose.popPose();
        }
    }
}
