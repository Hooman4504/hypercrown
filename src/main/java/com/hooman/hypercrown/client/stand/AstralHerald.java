package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.hooman.hypercrown.client.stand.Voxels.Part;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * The Celestial Sapphire's stand, the Astral Herald: a crested knight in night-blue plate with a star burning in its
 * chest, a cape lined with stars, a crown of stars behind its helm, and a comet's tail for legs. Three stars circle
 * it. Its ability (Guiding Star) points the way with a star flaring at its fingertip as the circling stars fling wide;
 * its ultimate (the falling star) raises a star between its hands through the channel and hurls it down.
 */
final class AstralHerald implements GemStands.Figure {
    private static final int NAVY = 0x111D4C, BLUE = 0x2C50A8, STEEL = 0x9DB4E2, STAR = 0xEEF6FF, SAPPHIRE = 0x4F8FFF;

    /** Plate of steel and night blue (its cape is cloth). */
    @Override
    public Voxels.Mat material(int color) {
        return switch (color) {
            case NAVY, BLUE, STEEL -> Voxels.Mat.METAL;
            default -> Voxels.Mat.SMOOTH;
        };
    }

    // A skirt of plate, then a comet's tail tapering to a burning tip, with stars caught in it.
    private static final Part TAIL = new Part()
            .box(-4.6f, -5, -3, 4.6f, 0, 3, NAVY)
            .box(-4.9f, -1.2f, -3.25f, 4.9f, 0, 3.25f, STEEL)
            .box(-3.6f, -10, -2.5f, 3.6f, -5, 2.5f, BLUE)
            .box(-2.5f, -14, -1.8f, 2.5f, -10, 1.8f, NAVY)
            .glow(-1.5f, -17, -1.2f, 1.5f, -14, 1.2f, SAPPHIRE)
            .glow(-0.7f, -19.5f, -0.6f, 0.7f, -17, 0.6f, STAR)
            .glow(-3.1f, -7.6f, -2.75f, -2.3f, -6.8f, -2.5f, STAR)
            .glow(1.5f, -11.9f, -2.05f, 2.3f, -11.1f, -1.8f, STAR)
            .glow(2.2f, -4, -3.25f, 3, -3.2f, -3, STAR)
            .glow(-1.2f, -9, 2.5f, -0.4f, -8.2f, 2.75f, STAR);

    private static final Part TORSO = new Part()
            .box(-4.5f, 0, -2.8f, 4.5f, 7, 2.8f, BLUE)
            .box(-5.5f, 6, -3.3f, 5.5f, 12, 3.3f, NAVY)
            .box(-5.7f, 11, -3.5f, 5.7f, 12.3f, 3.5f, STEEL)              // collar
            .box(-4.8f, 0, -3, 4.8f, 1.2f, 3, STEEL)                      // belt
            .glow(-0.45f, 6.5f, -3.6f, 0.45f, 11, -3.3f, STAR)            // the star in its chest
            .glow(-2.2f, 8.3f, -3.6f, 2.2f, 9.2f, -3.3f, STAR)
            .glow(-0.9f, 8, -3.75f, 0.9f, 9.5f, -3.45f, SAPPHIRE)
            .glow(-4.4f, 10.2f, -3.5f, -3.8f, 10.8f, -3.25f, STAR)        // a constellation across its plate
            .glow(3.4f, 7, -3.5f, 4, 7.6f, -3.25f, STAR)
            .glow(2.2f, 3.4f, -3.05f, 2.8f, 4, -2.8f, STAR)
            .pair(-9.5f, 9.5f, -3.5f, -5.3f, 13.5f, 3.5f, STEEL, Kind.SOLID) // pauldrons
            .pair(-9.8f, 12.6f, -3.7f, -6.5f, 14.2f, 3.7f, BLUE, Kind.SOLID)
            .pair(-8.4f, 14.2f, -0.6f, -7.2f, 16.2f, 0.6f, SAPPHIRE, Kind.GLOW);

    private static final Part HEAD = new Part()
            .box(-3.3f, 0, -3.3f, 3.3f, 7, 3.3f, NAVY)
            .box(-3.5f, 3.6f, -3.6f, 3.5f, 4.6f, 3.4f, STEEL)             // brow band
            .glow(-2.6f, 2.4f, -3.55f, 2.6f, 3.3f, -3.3f, STAR)           // visor
            .box(-0.5f, 0.5f, -3.65f, 0.5f, 2.4f, -3.3f, STEEL)           // nasal guard
            .box(-0.6f, 7, -3, 0.6f, 9.5f, 3.6f, STEEL)                   // crest
            .box(-0.45f, 9.5f, -1.5f, 0.45f, 11, 2.6f, STEEL)
            .pair(-4.3f, 2.8f, -1.2f, -3.3f, 6.4f, 1.2f, BLUE, Kind.SOLID); // cheek wings

    private static final Part UPPER_ARM = new Part()
            .box(-1.8f, -7, -1.8f, 1.8f, 0, 1.8f, BLUE)
            .box(-2.05f, -7.6f, -2.05f, 2.05f, -6.1f, 2.05f, STEEL);
    private static final Part FOREARM = new Part()
            .box(-2, -6.5f, -2, 2, 0, 2, NAVY)
            .box(-2.25f, -6.4f, -2.25f, 2.25f, -5.2f, 2.25f, STEEL)
            .box(-1.6f, -9, -1.6f, 1.6f, -6.5f, 1.6f, STEEL)
            .glow(-0.6f, -9.2f, -1.85f, 0.6f, -7.6f, -1.6f, STAR);

    // The cape, in three lengths hung one from the next, lined with stars.
    private static final Part CAPE_TOP = new Part().mat(Voxels.Mat.CLOTH)
            .box(-5.8f, -8, 0, 5.8f, 0, 0.8f, BLUE)
            .glow(-3.5f, -5, 0.8f, -2.8f, -4.3f, 1.05f, STAR)
            .glow(2.4f, -2.6f, 0.8f, 3.1f, -1.9f, 1.05f, STAR);
    private static final Part CAPE_MID = new Part().mat(Voxels.Mat.CLOTH)
            .box(-6.2f, -7, 0, 6.2f, 0, 0.8f, BLUE)
            .glow(0.4f, -4.4f, 0.8f, 1.1f, -3.7f, 1.05f, STAR)
            .glow(-4.6f, -6.2f, 0.8f, -3.9f, -5.5f, 1.05f, STAR);
    private static final Part CAPE_LOW = new Part().mat(Voxels.Mat.CLOTH)
            .box(-6.5f, -6, 0, 6.5f, 0, 0.8f, BLUE)
            .box(-6.7f, -6.8f, -0.1f, 6.7f, -5.8f, 0.9f, STEEL)
            .glow(3.6f, -3.2f, 0.8f, 4.3f, -2.5f, 1.05f, STAR);

    // Guiding Star, over the ability's 18 ticks: a beat drawn back, then the arm thrown out to point a little past where
    // it holds; held while the star at its fingertip burns, then let fall.
    private static final float[] POINT = {0, 0, .12f, -.1f, .3f, 1.1f, .4f, 1, .72f, 1, 1, 0};
    // The falling star (its channel is the first two thirds): both arms raised past where they hold, a star swelling
    // between its hands, then flung forward and down as the channel ends.
    private static final float[] LIFT = {0, 0, .12f, 1.08f, .2f, 1, .62f, 1, .7f, 0};
    private static final float[] HURL = {0, 0, .62f, 0, .7f, 1.12f, .76f, 1, .9f, 1, 1, 0};

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a) {
        float t = a.t(), p = a.ability(), u = a.ultimate();
        float point = Voxels.keys(p, POINT), lift = Voxels.keys(u, LIFT), hurl = Voxels.keys(u, HURL);
        float drag = a.drag();
        float hover = Voxels.wave(t, 0.055f, 0.7f) * 1.3f + 3 * lift - 1.5f * hurl;
        float sway = Voxels.wave(t, 0.045f, 3.1f);
        pose.pushPose();
        pose.translate(0, hover, -3 * hurl);
        // It turns its right shoulder in to point, leans back to raise the star, and into the throw.
        pose.mulPose(Axis.YP.rotationDegrees(-14 * Math.max(0, point)));
        pose.mulPose(Axis.XP.rotationDegrees(1.3f * sway + 8 * lift - 14 * hurl - 3 * point));

        // The comet's tail sways a beat behind the body, lags when it turns, and streams back when it is pulled along.
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.clamp(-a.turn() * 1.4f, -22, 22)));
        pose.mulPose(Axis.ZP.rotationDegrees(Voxels.wave(t - 9, 0.05f, 1) * 3 - a.sideDrag()));
        pose.mulPose(Axis.XP.rotationDegrees(-7 - drag - 6 * lift + 8 * hurl));
        sink.draw(pose, TAIL);
        pose.popPose();

        sink.draw(pose, TORSO);
        cape(pose, sink, t, a, drag, lift);

        // The head nods a beat behind and looks about; it looks along its pointing arm, and up at the star it raises.
        pose.pushPose();
        Voxels.turn(pose, 0, 12.3f, 0, 2 * Voxels.wave(t - 5, 0.045f, 3.1f) + 6 * point + 22 * lift - 14 * hurl,
                Voxels.wave(t, 0.012f, 2) * 14 * (1 - lift) * (1 - Mth.clamp(Math.abs(point), 0, 1)) + 14 * point, 0);
        sink.draw(pose, HEAD);
        crown(pose, sink, t, a);
        pose.popPose();

        // Arms hang and sway a beat behind; the right is thrown out to point for Guiding Star while the left swings back;
        // both rise for the falling star (hands drawn together over its head) and sweep forward to hurl it.
        for (int side = -1; side <= 1; side += 2) {
            boolean right = side < 0;
            float swing = Voxels.wave(t - 6, 0.05f, side * 1.2f) * 4;
            float aim = right ? point : -0.25f * point;
            float rx = 5 + swing - 0.5f * drag + 90 * aim + 160 * lift + 70 * hurl;
            float ry = right ? 14 * Math.max(0, point) : 0;
            // Raised overhead, the same outward turn as it hangs brings the hands in together.
            float rz = side * (9 - 4 * Math.max(0, aim) + (right ? 0 : 14 * point) + 6 * lift);
            float elbow = Math.max(0, 16 + 3 * Voxels.wave(t - 11, 0.05f, side) - 16 * Math.max(0, aim) + (right ? 0 : 20 * point)
                    - 12 * lift - 16 * hurl);
            boolean flare = right && point > 0.2f;
            Voxels.limb(pose, sink, side * 7.4f, 10.5f, 0, rx, ry, rz, UPPER_ARM, 7, elbow, FOREARM, flare ? hand -> {
                // A star flares at its fingertip.
                hand.translate(0, -10.5f, 0);
                hand.mulPose(Axis.YP.rotationDegrees(t * 6));
                Voxels.star(hand, sink, 1.6f * Math.min(1, point) * (1 + 0.15f * (float) Math.sin(t * 0.9f)), STAR, SAPPHIRE);
            } : null);
        }

        // The star it raises, swelling between its hands, then flung forward and down.
        float gather = Voxels.smoother(u / 0.6f) * Voxels.clamp01(lift * 1.2f);
        float flight = Voxels.clamp01((u - 0.63f) / 0.12f);
        if (gather > 0.01f || (flight > 0 && flight < 1)) {
            float size = flight > 0 ? 3.6f * (1 - Voxels.smoother(flight)) : 0.6f + 3 * gather;
            pose.pushPose();
            pose.translate(0, 26 - 26 * flight, -3 - 26 * flight);
            pose.mulPose(Axis.YP.rotationDegrees(a.ultimateTime() * 9));
            pose.mulPose(Axis.ZP.rotationDegrees(a.ultimateTime() * 5));
            Voxels.star(pose, sink, size, STAR, SAPPHIRE);
            pose.popPose();
        }
        pose.popPose();

        // Three stars circling it on tilted paths: they fling wide as it points, and close in about the raised star.
        float spin = t * 2.2f + a.abilityTime() * 14 + a.ultimateTime() * 5;
        for (int i = 0; i < 3; i++) {
            float radius = 12.5f + 7 * Math.max(0, point) - 4 * lift + Voxels.wave(t, 0.03f, i * 2.1f);
            pose.pushPose();
            pose.translate(0, 7 + hover + 8 * lift, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(i * 55 - 55));
            pose.mulPose(Axis.YP.rotationDegrees(spin + i * 120));
            pose.translate(radius, 0, 0);
            pose.mulPose(Axis.YP.rotationDegrees(t * 4));
            float twinkle = 0.75f + 0.25f * (float) Math.sin(t * 0.4f + i * 2);
            Voxels.star(pose, sink, 0.9f * twinkle, STAR, SAPPHIRE);
            pose.popPose();
        }
    }

    /** The cape: each length hung from the one above, swaying a beat behind it and streaming back as it is pulled. */
    private static void cape(PoseStack pose, Voxels.Sink sink, float t, GemStands.Anim a, float drag, float lift) {
        pose.pushPose();
        pose.translate(0, 12, 3.4f);
        pose.mulPose(Axis.YP.rotationDegrees(Mth.clamp(-a.turn() * 1.2f, -18, 18)));
        pose.mulPose(Axis.ZP.rotationDegrees(-0.6f * a.sideDrag()));
        Part[] lengths = {CAPE_TOP, CAPE_MID, CAPE_LOW};
        float[] drop = {8, 7, 6};
        for (int i = 0; i < 3; i++) {
            float swing = -(4 + 2.5f * i) - (0.35f + 0.15f * i) * drag - 5 * lift + 3 * Voxels.wave(t - 4 * i, 0.06f, 1.5f);
            pose.mulPose(Axis.XP.rotationDegrees(swing));
            pose.mulPose(Axis.ZP.rotationDegrees(1.5f * Voxels.wave(t - 4 * i, 0.05f, 4)));
            sink.draw(pose, lengths[i]);
            pose.translate(0, -drop[i], 0);
        }
        pose.popPose();
    }

    /** A crown of five stars fanned behind its helm, twinkling. */
    private static void crown(PoseStack pose, Voxels.Sink sink, float t, GemStands.Anim a) {
        float bright = 1 + 0.25f * a.ultimatePose() + 0.2f * a.abilityPose();
        for (int i = 0; i < 5; i++) {
            float angle = -60 + i * 30;
            pose.pushPose();
            pose.translate(0, 4.5f, 3.8f);
            pose.mulPose(Axis.ZP.rotationDegrees(angle));
            pose.translate(0, 7.2f + (i % 2) * 0.8f, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(-angle + t * 1.5f));
            float twinkle = 0.7f + 0.3f * (float) Math.sin(t * 0.3f + i * 1.7f);
            Voxels.star(pose, sink, (i == 2 ? 1.25f : 0.85f) * twinkle * bright, STAR, SAPPHIRE);
            pose.popPose();
        }
    }
}
