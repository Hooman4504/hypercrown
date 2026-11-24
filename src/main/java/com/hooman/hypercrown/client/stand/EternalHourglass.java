package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.hooman.hypercrown.client.stand.Voxels.Part;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * The Time Quartz's stand, the Eternal Hourglass: a slender lavender figure in a long gown with gold trim, a clock
 * dial turning behind its head, and two hourglasses circling it with their sand running. Its ability (Moment Anchor)
 * raises one hand as the hourglasses turn over and the clock runs backward; its ultimate (time stopping) opens its
 * arms wide while the dial swells and the hourglasses swing out around it.
 */
final class EternalHourglass implements GemStands.Figure {
    private static final int DEEP = 0x3B2A70, VIOLET = 0x7C63D6, PALE = 0xCBBDFF, GOLD = 0xE8C25A, LIGHT = 0xF6EAFF;

    /** A gown and hair of cloth, gold fittings, pale skin. */
    @Override
    public Voxels.Mat material(int color) {
        return switch (color) {
            case DEEP, VIOLET -> Voxels.Mat.CLOTH;
            case GOLD -> Voxels.Mat.METAL;
            default -> Voxels.Mat.SMOOTH;
        };
    }

    private static final Part GOWN = new Part()
            .box(-4, -4, -3, 4, 0, 3, VIOLET)
            .box(-5, -10, -3.5f, 5, -4, 3.5f, DEEP)
            .box(-4.5f, -16, -3.2f, 4.5f, -10, 3.2f, VIOLET)
            .box(-4.7f, -16.8f, -3.4f, 4.7f, -15.8f, 3.4f, GOLD)
            .box(-0.6f, -15.8f, -3.6f, 0.6f, -4, -3.45f, GOLD)            // a gold seam down the front
            .glow(-1, -9, -3.7f, 1, -7, -3.5f, LIGHT);

    private static final Part TORSO = new Part()
            .box(-3.5f, 0, -2.5f, 3.5f, 10, 2.5f, VIOLET)
            .box(-3.6f, 3, -2.6f, 3.6f, 4.2f, 2.6f, GOLD)                 // sash
            .box(-3.7f, 8.4f, -2.7f, 3.7f, 10, 2.7f, GOLD)                // collar
            .glow(-0.8f, 5.6f, -2.85f, 0.8f, 7.2f, -2.55f, LIGHT)         // a quartz at its heart
            .pair(-5, 8, -2.6f, -3.4f, 10.4f, 2.6f, PALE, Kind.SOLID);    // shoulders

    private static final Part HEAD = new Part()
            .box(-3, 0, -3, 3, 6, 3, PALE)
            .box(-3.4f, 1, 0, 3.4f, 7, 3.4f, DEEP)                       // hair
            .box(-3.4f, 5.4f, -3.4f, 3.4f, 7, 0, DEEP)
            .box(-3, -8, 2, 3, 1, 3.6f, DEEP)                            // long hair down its back
            .box(-3.2f, 4.8f, -3.35f, 3.2f, 5.5f, 3.35f, GOLD)            // circlet
            .glow(-2.3f, 2.6f, -3.15f, -0.9f, 3.6f, -2.95f, LIGHT)        // eyes
            .glow(0.9f, 2.6f, -3.15f, 2.3f, 3.6f, -2.95f, LIGHT);

    private static final Part UPPER_ARM = new Part()
            .box(-1.2f, -6, -1.2f, 1.2f, 0, 1.2f, VIOLET);
    private static final Part FOREARM = new Part()
            .box(-1.3f, -6, -1.3f, 1.3f, 0, 1.3f, PALE)
            .box(-1.45f, -1.6f, -1.45f, 1.45f, -0.6f, 1.45f, GOLD)        // cuff
            .box(-1.1f, -8, -1.1f, 1.1f, -6, 1.1f, PALE)
            .glow(-0.5f, -8.8f, -0.5f, 0.5f, -8, 0.5f, LIGHT);

    // Moment Anchor, over the ability's 18 ticks: a breath in, then the right hand thrown up a little past where it
    // holds; it holds it there and lets it fall.
    private static final float[] HAND = {0, 0, .1f, -.12f, .32f, 1.08f, .42f, 1, .7f, 1, 1, 0};
    // Stopping time (the channel is the first two fifths, for the quartz): its arms open as the gem gathers, are flung
    // wide the moment time stops, held there, then close.
    private static final float[] OPEN = {0, 0, .32f, .35f, .4f, 1.1f, .47f, 1, .86f, 1, 1, 0};

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a) {
        float t = a.t(), p = a.ability(), u = a.ultimate();
        float hand = Voxels.keys(p, HAND), open = Voxels.keys(u, OPEN);
        // While it holds time still, its own drifting all but stops, and so does the sand; only its clock races.
        float slow = t - 0.85f * a.ultimateTime();
        float drag = a.drag();
        float hover = Voxels.wave(slow, 0.05f, 0.4f) * 1.4f + 5 * open;
        float drift = Voxels.wave(slow, 0.045f, 2);
        pose.pushPose();
        pose.translate(0, hover, 0);
        pose.mulPose(Axis.XP.rotationDegrees(1.2f * drift + 5 * open - 3 * hand));

        // The gown sways a beat behind the body, lags when it turns, and streams back when it is pulled along.
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.clamp(-a.turn() * 1.2f, -20, 20)));
        pose.mulPose(Axis.ZP.rotationDegrees(Voxels.wave(slow - 9, 0.045f, 2) * 2.5f - 0.8f * a.sideDrag()));
        pose.mulPose(Axis.XP.rotationDegrees(-4 - 0.8f * drag - 4 * open));
        sink.draw(pose, GOWN);
        pose.popPose();

        sink.draw(pose, TORSO);

        // The head drifts a beat behind the body; it looks up to its raised hand, and up again as time stops.
        pose.pushPose();
        Voxels.turn(pose, 0, 10.5f, 0, 2.5f * Voxels.wave(slow - 4, 0.045f, 2) + 16 * hand + 12 * open,
                7 * drift * (1 - open) * (1 - Math.min(1, hand)) + 14 * hand, 0);
        sink.draw(pose, HEAD);
        pose.popPose();

        // Arms: open a little at rest, swaying a beat behind the body; the right one raised high for Moment Anchor
        // while the left gestures forward; both flung wide when time stops.
        for (int side = -1; side <= 1; side += 2) {
            boolean right = side < 0;
            float sway = Voxels.wave(slow - 5, 0.05f, side * 1.3f) * 3;
            float rx = 6 + sway - 0.5f * drag + (right ? 162 : 28) * hand + 12 * open;
            float rz = side * (9 + (right ? 8 : 0) * hand + 78 * open);
            float elbow = Math.max(0, 18 + 3 * Voxels.wave(slow - 9, 0.05f, side + 1) + (right ? -18 : 30) * hand - 12 * open);
            pose.pushPose();
            Voxels.turn(pose, side * 4.6f, 9.5f, 0, rx, 0, rz);
            sink.draw(pose, UPPER_ARM);
            Voxels.turn(pose, 0, -6, 0, elbow, 0, 0);
            sink.draw(pose, FOREARM);
            pose.popPose();
        }

        dial(pose, sink, t, a, open);
        pose.popPose();

        // Two hourglasses circling it, turning over whenever their sand runs out; for the ability they spin over one
        // after the other, and when time stops they swing wide.
        for (int i = 0; i < 2; i++) {
            float angle = slow * 0.9f + i * 180 + 90;
            float radius = 12 + 5 * open + Voxels.wave(slow, 0.03f, i * 3) * 0.8f;
            float spin = 360 * Voxels.smoother((p - 0.1f - i * 0.08f) / 0.55f);
            pose.pushPose();
            pose.translate(0, hover + 5 + 2.5f * Voxels.wave(slow, 0.05f, i * 2), 0);
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.translate(radius, 0, 0);
            pose.mulPose(Axis.YP.rotationDegrees(-angle + 20 * Voxels.wave(slow, 0.03f, i)));
            pose.mulPose(Axis.ZP.rotationDegrees(8 * Voxels.wave(slow, 0.04f, i + 5)));
            hourglass(pose, sink, slow + i * 78, spin);
            pose.popPose();
        }
    }

    /** The clock dial behind its head: a ring of gold, twelve bright marks, and two hands. */
    private static void dial(PoseStack pose, Voxels.Sink sink, float t, GemStands.Anim a, float open) {
        pose.pushPose();
        pose.translate(0, 13.5f, 4.2f);
        float scale = 1 + 0.6f * open;
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.ZP.rotationDegrees(t * 0.5f + a.ultimateTime() * 5 - a.abilityTime() * 8));
        int segments = 24;
        float radius = 6.2f;
        for (int i = 0; i < segments; i++) {
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees(i * 360f / segments));
            pose.translate(radius, 0, 0);
            if (i % 2 == 0) sink.box(pose, -0.5f, -0.9f, -0.3f, 0.9f, 0.9f, 0.3f, LIGHT, Kind.GLOW);
            else sink.box(pose, -0.35f, -0.9f, -0.25f, 0.35f, 0.9f, 0.25f, GOLD, Kind.SOLID);
            pose.popPose();
        }
        // The hands run backward while it anchors a moment, and race when time stops.
        float minute = t * 3 + a.ultimateTime() * 36 - a.abilityTime() * 55, hour = minute / 12;
        hand(pose, sink, hour, 3.2f, 0.45f);
        hand(pose, sink, minute, 5f, 0.3f);
        sink.box(pose, -0.6f, -0.6f, -0.4f, 0.6f, 0.6f, 0.4f, GOLD, Kind.GLOW);
        pose.popPose();
    }

    private static void hand(PoseStack pose, Voxels.Sink sink, float angle, float length, float width) {
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(-angle));
        sink.box(pose, -width, 0, -0.2f, width, length, 0.2f, GOLD, Kind.SOLID);
        pose.popPose();
    }

    /** Ticks the sand takes to run through, and to turn the hourglass over once it has. */
    private static final float RUN = 130, FLIP = 24;
    /** Turning over: a little past upright, then settling. */
    private static final float[] TURN_OVER = {0, 0, .75f, 1.06f, 1, 1};

    /**
     * A gold-framed hourglass, its sand running down; once it has run out the hourglass turns over (with a little hop)
     * and it runs again. It is the same both ways up, and so is its sand, so turned over full it is just as it began.
     */
    static void hourglass(PoseStack pose, Voxels.Sink sink, float t, float spin) {
        float cycle = RUN + FLIP, phase = ((t % cycle) + cycle) % cycle;
        float run = Voxels.clamp01((phase - 6) / (RUN - 6));  // it rests a moment after it lands
        float flip = phase > RUN ? (phase - RUN) / FLIP : 0;
        pose.pushPose();
        pose.translate(0, (float) Math.sin(Math.PI * Voxels.smoother(flip)) * 1.8f, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(180 * Voxels.keys(flip, TURN_OVER) + spin));
        sink.box(pose, -2.3f, 4, -2.3f, 2.3f, 5, 2.3f, GOLD, Kind.SOLID);
        sink.box(pose, -2.3f, -5, -2.3f, 2.3f, -4, 2.3f, GOLD, Kind.SOLID);
        for (int x = -1; x <= 1; x += 2)
            for (int z = -1; z <= 1; z += 2)
                sink.box(pose, x * 1.9f - 0.3f, -4, z * 1.9f - 0.3f, x * 1.9f + 0.3f, 4, z * 1.9f + 0.3f, GOLD, Kind.SOLID);
        sink.box(pose, -1.5f, 0.5f, -1.5f, 1.5f, 4, 1.5f, PALE, Kind.GLASS);
        sink.box(pose, -1.5f, -4, -1.5f, 1.5f, -0.5f, 1.5f, PALE, Kind.GLASS);
        // Sand in the top bulb sinks toward the neck while the pile below rises; the stream falls only while it runs.
        float top = 3.2f * (1 - run), bottom = 3.2f * run;
        if (top > 0.05f) sink.box(pose, -1.15f, 0.6f, -1.15f, 1.15f, 0.6f + top, 1.15f, LIGHT, Kind.GLOW);
        if (bottom > 0.05f) sink.box(pose, -1.15f, -3.8f, -1.15f, 1.15f, -3.8f + bottom, 1.15f, LIGHT, Kind.GLOW);
        if (run > 0 && run < 1) sink.box(pose, -0.22f, -3.8f + bottom, -0.22f, 0.22f, 0.6f, 0.22f, LIGHT, Kind.GLOW);
        pose.popPose();
    }
}
