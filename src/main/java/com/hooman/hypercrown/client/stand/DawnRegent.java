package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.hooman.hypercrown.client.stand.Voxels.Part;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * The Solar Opal's stand, the Dawn Regent: a broad king in golden plate with a calm ivory mask and a crown of rays,
 * a sunburst on its chest around an opal that shifts through every colour, a skirt of gold strips and, below, a tongue
 * of flame. Its ability (Radiant Flash) clasps its hands at its chest and throws them open as its rays flare; its
 * ultimate (the solar flare) raises a swelling sun over its head through the channel, then flings its arms wide as
 * the sun bursts.
 */
final class DawnRegent implements GemStands.Figure {
    private static final int GOLD = 0xF0B030, AMBER = 0xC96A16, BRONZE = 0x6E3A10, IVORY = 0xFFF1D6, SUN = 0xFFDF78, FLARE = 0xFFF7E0;

    /** Gold armour; an ivory mask and hands. */
    @Override
    public Voxels.Mat material(int color) {
        return switch (color) {
            case GOLD, AMBER, BRONZE -> Voxels.Mat.METAL;
            default -> Voxels.Mat.SMOOTH;
        };
    }
    /** The opal's colours, which it shifts through in turn. */
    private static final int[] OPAL = {0xFFC2E6, 0xB4EEFF, 0xFFE8A4, 0xCBB8FF, 0xB8FFD8};

    private static final Part TORSO = new Part()
            .box(-4.8f, 0, -2.9f, 4.8f, 7, 2.9f, AMBER)
            .box(-6, 6, -3.3f, 6, 12, 3.3f, GOLD)
            .box(-6.2f, 11.3f, -3.5f, 6.2f, 12.5f, 3.5f, BRONZE)          // gorget
            .box(-5, 0, -3.1f, 5, 1.3f, 3.1f, BRONZE)                     // belt
            .pair(-10, 9.5f, -3.6f, -5.6f, 13.5f, 3.6f, GOLD, Kind.SOLID) // pauldrons
            .pair(-10.3f, 9.2f, -3.8f, -9, 13.2f, 3.8f, BRONZE, Kind.SOLID)
            .pair(-8.8f, 13.5f, -2.5f, -6.4f, 14.4f, 2.5f, AMBER, Kind.SOLID)
            .glow(-0.5f, 6.6f, -3.55f, 0.5f, 11.8f, -3.3f, SUN)           // a sunburst on its chest
            .glow(-2.7f, 8.7f, -3.55f, 2.7f, 9.7f, -3.3f, SUN)
            .pair(-2.3f, 7.2f, -3.5f, -1.5f, 8, -3.3f, SUN, Kind.GLOW)
            .pair(-2.3f, 10.4f, -3.5f, -1.5f, 11.2f, -3.3f, SUN, Kind.GLOW);

    private static final Part HEAD = new Part()
            .box(-3.2f, 0, -3.2f, 3.2f, 6.8f, 3.2f, GOLD)
            .box(-3.4f, 1.2f, -0.2f, 3.4f, 7, 3.4f, AMBER)                // the back of the helm
            .box(-2.8f, 0.4f, -3.45f, 2.8f, 5.6f, -3.2f, IVORY)           // the mask
            .glow(-2.3f, 3.4f, -3.6f, -0.8f, 3.9f, -3.4f, FLARE)          // calm slit eyes
            .glow(0.8f, 3.4f, -3.6f, 2.3f, 3.9f, -3.4f, FLARE)
            .box(-0.8f, 1.3f, -3.6f, 0.8f, 1.7f, -3.4f, AMBER)            // its mouth, a line
            .box(-3.4f, 6.4f, -3.4f, 3.4f, 7.4f, 3.4f, BRONZE);           // the crown's band

    private static final Part UPPER_ARM = new Part()
            .box(-2, -7, -2, 2, 0, 2, AMBER)
            .box(-2.2f, -7.4f, -2.2f, 2.2f, -6, 2.2f, BRONZE);
    private static final Part FOREARM = new Part()
            .box(-2, -4, -2, 2, 0, 2, GOLD)
            .box(-2.6f, -7, -2.6f, 2.6f, -4, 2.6f, GOLD)                  // a bracer flaring toward the wrist
            .box(-2.8f, -7.4f, -2.8f, 2.8f, -6.4f, 2.8f, BRONZE)
            .box(-1.7f, -9.4f, -1.7f, 1.7f, -7.4f, 1.7f, IVORY)
            .glow(-1.1f, -9.7f, -1.95f, 1.1f, -8.2f, -1.7f, SUN);

    /** One of the strips of its skirt. */
    private static final Part STRIP = new Part()
            .box(-1.05f, -7, -0.4f, 1.05f, 0, 0.4f, GOLD)
            .box(-1.15f, -7.7f, -0.5f, 1.15f, -6.8f, 0.5f, BRONZE);
    private static final Part SKIRT = new Part()
            .box(-4.2f, -6.5f, -2.6f, 4.2f, 0, 2.6f, BRONZE);
    /** Where the strips hang from (x, z), in front and behind. */
    private static final float[][] STRIPS = {{-3.6f, -3.05f}, {-1.2f, -3.05f}, {1.2f, -3.05f}, {3.6f, -3.05f},
            {-2.4f, 3.05f}, {0, 3.05f}, {2.4f, 3.05f}, {-4.9f, 0}, {4.9f, 0}};

    // Radiant Flash, over the ability's 18 ticks: hands brought together at the chest, then flung open wide past where
    // they hold as the light bursts; held, then lowered.
    private static final float[] CLASP = {0, 0, .22f, 1.05f, .3f, 1, .38f, 1, .43f, 0};
    private static final float[] OPEN = {0, 0, .37f, 0, .46f, 1.15f, .53f, 1, .76f, 1, 1, 0};
    private static final float[] BURST = {0, 0, .38f, 0, .44f, 1, .6f, 0};
    // The solar flare (its channel is the first four sevenths): arms raised past where they hold to a sun swelling
    // over its head, then flung wide past where they hold as it bursts.
    private static final float[] RAISE = {0, 0, .12f, 1.06f, .19f, 1, .55f, 1, .6f, 0};
    private static final float[] SPREAD = {0, 0, .54f, 0, .61f, 1.12f, .67f, 1, .9f, 1, 1, 0};
    private static final float[] FLASH = {0, 0, .55f, 0, .6f, 1, .74f, 0};

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a) {
        float t = a.t(), p = a.ability(), u = a.ultimate();
        float clasp = Voxels.keys(p, CLASP), open = Voxels.keys(p, OPEN), burst = Voxels.keys(p, BURST);
        float raise = Voxels.keys(u, RAISE), spread = Voxels.keys(u, SPREAD), flash = Voxels.keys(u, FLASH);
        float drag = a.drag();
        float breathe = Voxels.wave(t, 0.045f, 2.6f);
        float hover = breathe * 1.2f + 2 * open + 3 * raise + 2 * spread;
        pose.pushPose();
        pose.translate(0, hover, 0);
        // It stands tall and proud: chest out as it opens, leaning back to the sun.
        pose.mulPose(Axis.XP.rotationDegrees(1.2f * breathe + 2 * clasp - 5 * open + 7 * raise + 4 * spread));

        // Its skirt, each strip swinging on its own a beat behind; the flame below flickers and streams back.
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.clamp(-a.turn() * 1.2f, -20, 20)));
        pose.mulPose(Axis.XP.rotationDegrees(-0.4f * drag));
        sink.draw(pose, SKIRT);
        for (int i = 0; i < STRIPS.length; i++) {
            float x = STRIPS[i][0], z = STRIPS[i][1];
            float swing = 3 * Voxels.wave(t - i * 1.3f, 0.07f, i * 1.9f) - 0.6f * drag;
            float out = z == 0 ? Math.signum(x) * (6 + 5 * open + 10 * spread) : 0;
            pose.pushPose();
            pose.translate(x, -0.4f, z);
            pose.mulPose(Axis.ZP.rotationDegrees(out - 0.5f * a.sideDrag()));
            pose.mulPose(Axis.XP.rotationDegrees((z < 0 ? 1 : -1) * (4 + 6 * open) + swing));
            if (z == 0) pose.mulPose(Axis.YP.rotationDegrees(90));
            sink.draw(pose, STRIP);
            pose.popPose();
        }
        flame(pose, sink, t, a, drag);
        pose.popPose();

        sink.draw(pose, TORSO);
        // The opal in its heart shifts through its colours; it blazes with the flash.
        float shine = 0.95f + 0.45f * burst + 0.6f * flash;
        sink.box(pose, -0.85f * shine, 9.2f - 0.85f * shine, -3.95f, 0.85f * shine, 9.2f + 0.85f * shine, -3.4f, opal(t), Kind.GLOW);
        if (burst > 0.02f) {
            pose.pushPose();
            pose.translate(0, 9.2f, -4.5f);
            Voxels.star(pose, sink, 4 * burst, FLARE, SUN);
            pose.popPose();
        }

        // The head, calm, a beat behind the body; it lifts as the light bursts, and to the sun.
        pose.pushPose();
        Voxels.turn(pose, 0, 12.5f, 0, 1.5f * Voxels.wave(t - 5, 0.045f, 2.6f) - 4 * clasp + 10 * open + 20 * raise + 8 * spread,
                Voxels.wave(t, 0.01f, 0.5f) * 12 * (1 - raise) * (1 - Math.min(1, clasp + open)), 0);
        sink.draw(pose, HEAD);
        rays(pose, sink, t, a, 6 * open + 4 * raise + 9 * spread);
        pose.popPose();

        // Arms hang and sway a beat behind; brought together at the chest and thrown open for the flash; raised to the
        // sun with hands in about it, then flung wide and high.
        for (int side = -1; side <= 1; side += 2) {
            float swing = Voxels.wave(t - 6, 0.045f, side * 1.5f) * 3.5f;
            float rx = 5 + swing - 0.5f * drag + 47 * clasp + 18 * open + 165 * raise + 18 * spread;
            float ry = side * 62 * clasp;
            float rz = side * (10 + 85 * open + 10 * raise + 125 * spread);
            float elbow = Math.max(0, 15 + 3 * Voxels.wave(t - 11, 0.045f, side) + 30 * clasp - 15 * open - 10 * raise - 15 * spread);
            Voxels.limb(pose, sink, side * 8, 10.6f, 0, rx, ry, rz, UPPER_ARM, 7, elbow, FOREARM, null);
        }

        // The sun it raises: swelling through the channel, turning, its own rays wheeling; then the burst.
        float grow = Voxels.smoother(u / 0.55f) * Voxels.clamp01(raise * 1.3f);
        if (grow > 0.01f || flash > 0.01f) {
            // As it bursts the sun itself shrinks away inside a star of light and a widening wheel of rays.
            float size = (0.8f + 3.2f * grow) * (1 - 0.8f * flash);
            pose.pushPose();
            pose.translate(0, 29, -1);
            pose.mulPose(Axis.YP.rotationDegrees(a.ultimateTime() * 6));
            sink.box(pose, -size, -size, -size, size, size, size, SUN, Kind.GLOW);
            if (flash > 0.01f) Voxels.star(pose, sink, 9 * flash, FLARE, SUN);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            float wheel = size + 1.5f + 12 * flash;
            Voxels.ring(pose, sink, wheel, a.ultimateTime() * 4, 10, 0.4f, 0.4f, 1.1f + 0.5f * size + 2 * flash, SUN, Kind.GLOW);
            pose.popPose();
        }
        pose.popPose();
    }

    /** The crown of rays about its head: long and short in turn, slowly wheeling, and longer by {@code extra}. */
    private static void rays(PoseStack pose, Voxels.Sink sink, float t, GemStands.Anim a, float extra) {
        float wheel = 4 * Voxels.wave(t, 0.02f, 1) + a.ultimateTime() * 2;
        for (int i = 0; i < 9; i++) {
            boolean big = i % 2 == 0;
            float angle = -96 + i * 24 + wheel, length = (big ? 5 : 3.2f) + extra * (big ? 1 : 0.7f);
            float pulse = 1 + 0.1f * (float) Math.sin(t * 0.2f + i);
            pose.pushPose();
            pose.translate(0, 4, 1.5f);
            pose.mulPose(Axis.ZP.rotationDegrees(angle));
            float w = big ? 0.55f : 0.38f, r0 = 4.6f;
            sink.box(pose, -w, r0, -0.3f, w, r0 + length * pulse, 0.3f, SUN, Kind.GLOW);
            if (big) sink.box(pose, -w * 0.6f, r0 + length * pulse, -0.25f, w * 0.6f, r0 + length * pulse + 1.2f, 0.25f, FLARE, Kind.GLOW);
            pose.popPose();
        }
    }

    /** A tongue of flame below its skirt, flickering, streaming back as it is pulled along. */
    private static void flame(PoseStack pose, Voxels.Sink sink, float t, GemStands.Anim a, float drag) {
        pose.pushPose();
        pose.translate(0, -6.5f, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(4 * Voxels.wave(t - 9, 0.12f, 3) - 0.8f * a.sideDrag()));
        pose.mulPose(Axis.XP.rotationDegrees(-6 - 1.2f * drag));
        float flicker = 1 + 0.12f * Voxels.wave(t, 0.45f, 1) + 0.25f * a.ultimatePose();
        pose.scale(1, flicker, 1);
        sink.box(pose, -3.2f, -4.5f, -2.1f, 3.2f, 0, 2.1f, SUN, Kind.GLOW);
        sink.box(pose, -2, -8, -1.3f, 2, -4.5f, 1.3f, SUN, Kind.GLOW);
        sink.box(pose, -0.9f, -10.8f, -0.6f, 0.9f, -8, 0.6f, FLARE, Kind.GLOW);
        pose.popPose();
    }

    /** The opal's colour now: easing from one of its colours to the next. */
    private static int opal(float t) {
        float phase = Voxels.frac(t / 200f) * OPAL.length;
        int from = OPAL[(int) phase % OPAL.length], to = OPAL[((int) phase + 1) % OPAL.length];
        float k = Voxels.smoother(phase - (int) phase);
        int r = Math.round(((from >> 16) & 0xFF) * (1 - k) + ((to >> 16) & 0xFF) * k);
        int g = Math.round(((from >> 8) & 0xFF) * (1 - k) + ((to >> 8) & 0xFF) * k);
        int b = Math.round((from & 0xFF) * (1 - k) + (to & 0xFF) * k);
        return (r << 16) | (g << 8) | b;
    }
}
