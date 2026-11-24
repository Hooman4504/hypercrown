package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.hooman.hypercrown.client.stand.Voxels.Part;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * The Frost Topaz's stand, the Rime Warden: a broad, bearded figure of ice under a crown of icicles, great crystals
 * jutting from its shoulders, a topaz glowing in its chest and a long cloak fringed with icicles. Snow falls about it.
 * Its ability (Ice Wall) thrusts its palms forward as a wall of ice rises before it; its ultimate (the freezing zone)
 * hunches over crossed arms, gathering the cold, then flings them wide as a ring of ice bursts up around it.
 */
final class RimeWarden implements GemStands.Figure {
    private static final int SNOW = 0xEAF8FF, ICE = 0xA6E2F8, FROST = 0x68C0EA, DEEP = 0x25668F, NIGHT = 0x163C5A,
            GLINT = 0xF4FDFF, TOPAZ = 0x8FE6FF;

    /** Ice, under a robe and cloak; snow on top. */
    @Override
    public Voxels.Mat material(int color) {
        return switch (color) {
            case ICE, FROST -> Voxels.Mat.CRYSTAL;
            case DEEP, NIGHT -> Voxels.Mat.CLOTH;
            default -> Voxels.Mat.SMOOTH;
        };
    }

    private static final Part TORSO = new Part()
            .box(-4.5f, 0, -2.8f, 4.5f, 7, 2.8f, DEEP)
            .box(-5.5f, 6, -3.2f, 5.5f, 12, 3.2f, FROST)
            .box(-4.8f, 7, -3.45f, 4.8f, 11.4f, -3.2f, ICE)              // breastplate
            .glow(-1, 8, -3.75f, 1, 10.5f, -3.45f, TOPAZ)                // a topaz in its chest
            .box(-5.8f, 11.4f, -3.4f, 5.8f, 12.6f, 3.4f, SNOW)            // a mantle of snow at its collar
            .box(-4.8f, 0, -3, 4.8f, 1.2f, 3, NIGHT)
            .pair(-9, 9.5f, -3, -5.4f, 13, 3, ICE, Kind.SOLID)            // shoulder crystals jutting up and out
            .pair(-8.5f, 13, -1.4f, -6.5f, 17.5f, 1.4f, SNOW, Kind.SOLID)
            .pair(-10.6f, 12, -1, -8.8f, 15.5f, 1, ICE, Kind.SOLID)
            .pair(-8, 17.5f, -0.6f, -7, 19.6f, 0.6f, GLINT, Kind.GLOW)
            .pair(-10.3f, 15.5f, -0.4f, -9.3f, 17.2f, 0.4f, GLINT, Kind.GLOW)
            .pair(-7.2f, 12.5f, 1.2f, -6, 15.4f, 2.6f, FROST, Kind.SOLID);

    private static final Part HEAD = new Part()
            .box(-3, 0, -3, 3, 6.5f, 3, ICE)
            .box(-3.2f, 0, -0.5f, 3.2f, 6.8f, 3.3f, FROST)               // frost hair at the back
            .glow(-2.2f, 3, -3.2f, -0.9f, 3.9f, -2.95f, GLINT)            // eyes
            .glow(0.9f, 3, -3.2f, 2.2f, 3.9f, -2.95f, GLINT)
            .box(-2.4f, 4.3f, -3.3f, 2.4f, 4.9f, -2.95f, FROST)            // a stern brow
            .box(-2, -1.6f, -3.2f, 2, 1.4f, -2.4f, SNOW)                   // a beard of frost
            .box(-1.2f, -3.4f, -3.05f, 1.2f, -1.6f, -2.5f, SNOW)
            .box(-0.5f, -4.6f, -2.9f, 0.5f, -3.4f, -2.6f, ICE)
            .box(-3.3f, 6.3f, -3.3f, 3.3f, 7.3f, 3.3f, FROST)             // the crown's band
            .box(-0.6f, 7.3f, -3.2f, 0.6f, 12, -2.2f, SNOW)                // and its icicles
            .pair(-2.6f, 7.3f, -3.1f, -1.6f, 10.2f, -2.2f, SNOW, Kind.SOLID)
            .pair(-3.3f, 7.3f, -1, -2.4f, 9.6f, 0, ICE, Kind.SOLID)
            .pair(-3, 7.3f, 1.6f, -2.1f, 8.8f, 2.6f, ICE, Kind.SOLID)
            .glow(-0.3f, 12, -2.9f, 0.3f, 13.2f, -2.5f, GLINT)
            .pair(-2.4f, 10.2f, -2.85f, -1.8f, 11, -2.45f, GLINT, Kind.GLOW);

    private static final Part UPPER_ARM = new Part()
            .box(-2, -7, -2, 2, 0, 2, FROST)
            .box(-2.25f, -7.4f, -2.25f, 2.25f, -6, 2.25f, ICE);
    private static final Part FOREARM = new Part()
            .box(-2.1f, -6.5f, -2.1f, 2.1f, 0, 2.1f, ICE)
            .box(-2.35f, -6.9f, -2.35f, 2.35f, -5.3f, 2.35f, SNOW)         // cuff
            .box(-1.7f, -9, -1.7f, 1.7f, -6.9f, 1.7f, ICE)
            .glow(-1.2f, -9.3f, -1.95f, 1.2f, -7.8f, -1.7f, TOPAZ)          // a cold light in its palm
            .box(-2.5f, -4.5f, -0.4f, -2.1f, -1, 0.4f, SNOW);              // a spur of ice on its outer side
    private static final Part FOREARM_L = FOREARM.mirrored();

    // The cloak, to a frosted hem and a fringe of icicles.
    private static final Part CLOAK = new Part()
            .box(-5, -5, -3.2f, 5, 0, 3.2f, DEEP)
            .box(-5.6f, -11, -3.6f, 5.6f, -5, 3.6f, NIGHT)
            .box(-5.2f, -15, -3.3f, 5.2f, -11, 3.3f, DEEP)
            .box(-5.5f, -15.8f, -3.5f, 5.5f, -14.8f, 3.5f, SNOW)
            .box(-0.5f, -15, -3.7f, 0.5f, -1, -3.55f, FROST)               // a frost-line down its front
            .box(-4.6f, -18.4f, -3.4f, -3.6f, -15.8f, -2.4f, ICE)          // icicles, front,
            .box(-2.2f, -19.6f, -3.4f, -1.2f, -15.8f, -2.4f, ICE)
            .box(0.6f, -17.6f, -3.4f, 1.6f, -15.8f, -2.4f, ICE)
            .box(3.2f, -18.9f, -3.4f, 4.2f, -15.8f, -2.4f, ICE)
            .box(-3.6f, -18, 2.4f, -2.6f, -15.8f, 3.4f, ICE)               // back,
            .box(-0.6f, -19.2f, 2.4f, 0.4f, -15.8f, 3.4f, ICE)
            .box(2.4f, -17.4f, 2.4f, 3.4f, -15.8f, 3.4f, ICE)
            .box(-5.4f, -17.6f, -1, -4.4f, -15.8f, 0, ICE)                 // and sides
            .box(4.4f, -18.6f, 0.5f, 5.4f, -15.8f, 1.5f, ICE)
            .glow(-1.95f, -20.2f, -3.15f, -1.45f, -19.6f, -2.65f, GLINT)
            .glow(3.45f, -19.5f, -3.15f, 3.95f, -18.9f, -2.65f, GLINT);

    // Ice Wall, over the ability's 18 ticks: palms drawn back to the chest, then thrust forward and down past where they
    // hold as the wall rises before it; held, and let fall as the wall sinks away.
    private static final float[] DRAW = {0, 0, .12f, 1, .25f, 0};
    private static final float[] PUSH = {0, 0, .14f, 0, .3f, 1.1f, .38f, 1, .72f, 1, 1, 0};
    private static final float[] WALL = {0, 0, .22f, 0, .38f, 1.08f, .45f, 1, .75f, 1, .97f, 0};
    // The freezing zone (its channel is the first four sevenths): hunched over crossed arms as the cold gathers, then
    // arms flung wide past where they hold as the ice bursts up; held, then lowered.
    private static final float[] HUDDLE = {0, 0, .14f, 1.05f, .2f, 1, .5f, 1, .57f, 0};
    private static final float[] BURST = {0, 0, .53f, 0, .6f, 1.12f, .66f, 1, .9f, 1, 1, 0};
    private static final float[] SPIKES = {0, 0, .25f, 1.1f, .4f, 1, .8f, 1, 1, 0};

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a) {
        float t = a.t(), p = a.ability(), u = a.ultimate();
        float draw = Voxels.keys(p, DRAW), push = Voxels.keys(p, PUSH), wall = Voxels.keys(p, WALL);
        float huddle = Voxels.keys(u, HUDDLE), burst = Voxels.keys(u, BURST);
        float drag = a.drag();
        // Slow and heavy: a deep breath rather than a drift.
        float breathe = Voxels.wave(t, 0.035f, 0.9f);
        float hover = breathe * 1.1f - 2 * huddle + 3 * burst - 1.2f * push;
        pose.pushPose();
        pose.translate(0, hover, 0);
        pose.mulPose(Axis.XP.rotationDegrees(1.6f * breathe - 4 * push + 3 * draw - 14 * huddle + 7 * burst));

        // The cloak swings a beat behind the body, lags as it turns, and streams back as it is pulled; it billows out
        // with the burst.
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.clamp(-a.turn() * 1.1f, -18, 18)));
        pose.mulPose(Axis.ZP.rotationDegrees(Voxels.wave(t - 10, 0.035f, 0.9f) * 2 - 0.7f * a.sideDrag()));
        pose.mulPose(Axis.XP.rotationDegrees(-3 - 0.7f * drag + 8 * huddle - 6 * burst));
        float billow = 1 + 0.12f * burst;
        pose.scale(billow, 1, billow);
        sink.draw(pose, CLOAK);
        pose.popPose();

        sink.draw(pose, TORSO);

        // The head turns slowly to survey, a beat behind the body; it bows over the gathering cold and lifts with the
        // burst.
        pose.pushPose();
        Voxels.turn(pose, 0, 12.5f, 0, 1.5f * Voxels.wave(t - 6, 0.035f, 0.9f) - 6 * push - 12 * huddle + 12 * burst,
                Voxels.wave(t, 0.009f, 5) * 20 * (1 - huddle) * (1 - Math.min(1, push)), 0);
        sink.draw(pose, HEAD);
        pose.popPose();

        // Arms: heavy at its sides, swaying a beat behind; palms drawn in and thrust out for the wall; crossed over the
        // chest for the gathering cold, flung wide and low for the burst.
        for (int side = -1; side <= 1; side += 2) {
            float swing = Voxels.wave(t - 7, 0.04f, side * 1.4f) * 3;
            // Crossed: each upper arm forward and turned in, the forearm level across the chest (the left a little higher).
            float rx = 4 + swing - 0.5f * drag + 30 * draw + 72 * push + (side < 0 ? 52 : 46) * huddle + 18 * burst;
            float ry = side * 60 * huddle;
            float rz = side * (10 - 4 * push + 66 * burst);
            float elbow = Math.max(0, 16 + 2 * Voxels.wave(t - 12, 0.04f, side) + 75 * draw - 14 * push + 22 * huddle - 12 * burst);
            Voxels.limb(pose, sink, side * 7.4f, 10.4f, 0, rx, ry, rz, UPPER_ARM, 7, elbow, side < 0 ? FOREARM : FOREARM_L, null);
        }

        // The wall it raises before it.
        if (wall > 0.01f) {
            for (int i = 0; i < 5; i++) {
                float h = (11 + 4 * Voxels.hash(i, 31)) * wall, x = (i - 2) * 4.2f;
                float y0 = -7 + 1.5f * (i % 2);
                sink.box(pose, x - 1.9f, y0, -15.5f, x + 1.9f, y0 + h, -12.5f, ICE, Kind.SOLID);
                sink.box(pose, x - 1.2f, y0 + h, -15, x + 1.2f, y0 + h + 1.6f * wall, -13, SNOW, Kind.SOLID);
                sink.box(pose, x - 0.4f, y0 + h + 1.6f * wall, -14.4f, x + 0.4f, y0 + h + 2.6f * wall, -13.6f, GLINT, Kind.GLOW);
            }
        }
        pose.popPose();

        // The ring of ice that bursts up around it, spreading as it rises.
        float ringT = Voxels.clamp01((u - 0.56f) / 0.4f);
        if (ringT > 0 && ringT < 1) {
            float h = 11 * Voxels.keys(ringT, SPIKES), radius = 10 + 14 * Voxels.easeOut(ringT);
            for (int i = 0; i < 12; i++) {
                float tall = h * (0.7f + 0.5f * Voxels.hash(i, 17));
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(i * 30 + 15));
                pose.translate(radius, -30, 0); // about the ground
                pose.mulPose(Axis.ZP.rotationDegrees(-20));
                sink.box(pose, -1.2f, 0, -1.2f, 1.2f, tall, 1.2f, ICE, Kind.SOLID);
                sink.box(pose, -0.5f, tall, -0.5f, 0.5f, tall + 1.4f, 0.5f, GLINT, Kind.GLOW);
                pose.popPose();
            }
        }

        // Snow falling about it, swirling in to it as the cold gathers and out with the burst.
        float swirl = a.ultimateTime() * 6;
        for (int i = 0; i < 11; i++) {
            float fall = Voxels.frac(t * 0.006f + Voxels.hash(i, 3));
            float angle = i * 32.7f + t * 0.5f + swirl, radius = (9 + 7 * Voxels.hash(i, 5)) * (1 - 0.4f * huddle + 0.5f * burst);
            float size = 0.55f * (float) Math.sin(Math.PI * fall);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.translate(radius, 24 - 40 * fall + hover * 0.3f, 0);
            pose.mulPose(Axis.YP.rotationDegrees(t * 3 + i * 50));
            pose.mulPose(Axis.ZP.rotationDegrees(45));
            sink.box(pose, -size, -size * 0.2f, -size * 0.2f, size, size * 0.2f, size * 0.2f, GLINT, Kind.GLOW);
            sink.box(pose, -size * 0.2f, -size, -size * 0.2f, size * 0.2f, size, size * 0.2f, GLINT, Kind.GLOW);
            pose.popPose();
        }
    }
}
