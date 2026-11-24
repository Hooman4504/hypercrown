package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.hooman.hypercrown.client.stand.Voxels.Part;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * The Apocalyptic Ruby's stand, the Crimson Catastrophe: a hulking horned figure in black-red plate, ruby spikes
 * growing from its shoulders and spine, its lower half a ragged trail of smouldering cloth. Rubies drift around it.
 * Its ability (Overheat) drives both fists forward in a burst of heat; its ultimate (the nuke's fuse) spreads its
 * arms to the sky while the crystals close in and it burns ever brighter.
 */
final class CrimsonCatastrophe implements GemStands.Figure {
    private static final int BLACK = 0x1E0407, DARK = 0x4D0B12, RED = 0x8E1521, RUBY = 0xFF2B3D, HOT = 0xFFD9C9;

    /** Black plate over a body of charred rock, ruby in its horns and spikes (its trail is smoke). */
    @Override
    public Voxels.Mat material(int color) {
        return switch (color) {
            case BLACK -> Voxels.Mat.METAL;
            case DARK -> Voxels.Mat.STONE;
            case RED -> Voxels.Mat.CRYSTAL;
            default -> Voxels.Mat.SMOOTH;
        };
    }

    private static final Part TRAIL = new Part().mat(Voxels.Mat.SHADOW)
            .box(-5, -4, -3, 5, 0, 3, DARK)
            .box(-6, -9, -3.5f, 6, -4, 3.5f, BLACK)
            .box(-5, -13, -3, 5, -9, 3, BLACK)
            .box(-4.5f, -16, -2.5f, -2, -13, -0.5f, DARK)
            .box(-1, -17, -2, 1.5f, -13, 0.5f, BLACK)
            .box(2.5f, -15.5f, -1, 4.5f, -13, 2, DARK)
            .box(-3, -15, 1, -0.5f, -13, 2.8f, BLACK)
            .glow(-4, -12.5f, -3.3f, -3, -10.5f, -3.05f, RUBY)
            .glow(2, -11, -3.3f, 3, -8.5f, -3.05f, RUBY)
            .glow(-0.5f, -16.5f, -1.5f, 0.5f, -14.5f, -0.5f, RUBY);

    private static final Part TORSO = new Part()
            .box(-5, 0, -3, 5, 12, 3, DARK)
            .box(-6, 6, -3.5f, 6, 12, 3.5f, BLACK)
            .box(-5.5f, -0.5f, -3.3f, 5.5f, 1.5f, 3.3f, BLACK)
            .glow(-1, 1.5f, -3.55f, 1, 6.5f, -3.25f, RUBY)          // the burning seam down its front
            .glow(-3.5f, 8, -3.75f, -1.5f, 10.5f, -3.45f, RUBY)
            .glow(1.5f, 8, -3.75f, 3.5f, 10.5f, -3.45f, RUBY)
            .pair(-10, 10, -3.8f, -5.5f, 14.5f, 3.8f, BLACK, Kind.SOLID) // pauldrons
            .pair(-9.5f, 14.5f, -1, -7.5f, 19, 1, RUBY, Kind.GLOW)       // shoulder spikes
            .pair(-8, 14.5f, 1, -6.5f, 17, 2.5f, RED, Kind.SOLID)
            .pair(-10.5f, 13.5f, -2.5f, -9.2f, 16, -1, RED, Kind.SOLID)
            .glow(-1, 7, 3, 1, 15, 6.5f, RUBY)                          // spine spikes
            .pair(-4, 5, 3, -2, 11.5f, 5.5f, RED, Kind.SOLID)
            .pair(-3.5f, 9.5f, 3.2f, -2.5f, 13.5f, 6, RUBY, Kind.GLOW);

    private static final Part HEAD = new Part()
            .box(-3.5f, 0, -3.5f, 3.5f, 7, 3.5f, BLACK)
            .box(-3, 0.5f, -3.8f, 3, 5, -3.4f, DARK)
            .glow(-2.6f, 3, -3.95f, -0.8f, 4, -3.75f, HOT)               // eyes
            .glow(0.8f, 3, -3.95f, 2.6f, 4, -3.75f, HOT)
            .box(-2, 0.8f, -3.95f, 2, 1.6f, -3.75f, BLACK)              // jaw line
            .pair(-4.8f, 4.5f, -1, -3.5f, 8.5f, 1, DARK, Kind.SOLID)     // horns
            .pair(-6, 8, -0.7f, -4.6f, 11, 0.7f, RED, Kind.SOLID)
            .pair(-6.5f, 10.5f, -0.5f, -5.6f, 12.5f, 0.5f, RUBY, Kind.GLOW);

    private static final Part UPPER_ARM = new Part()
            .box(-2.2f, -8, -2.2f, 2.2f, 0, 2.2f, DARK)
            .glow(-2.45f, -5, -1, -2.2f, -2, 1, RUBY);
    private static final Part FOREARM = new Part()
            .box(-2.6f, -7, -2.6f, 2.6f, 0, 2.6f, BLACK)
            .box(-3, -10.5f, -3, 3, -7, 3, DARK)                        // fist
            .glow(-2.4f, -12, -2.6f, -1.4f, -10.5f, -1.6f, RUBY)        // claws
            .glow(-0.5f, -12.5f, -2.6f, 0.5f, -10.5f, -1.6f, RUBY)
            .glow(1.4f, -12, -2.6f, 2.4f, -10.5f, -1.6f, RUBY);
    private static final Part UPPER_ARM_L = UPPER_ARM.mirrored(), FOREARM_L = FOREARM.mirrored();

    // Overheat, over the ability's 18 ticks: it draws back with its fists cocked, drives them forward (the right a beat
    // ahead of the left) a little past where they stop, holds them there while the heat pours out, and settles.
    private static final float[] WIND = {0, 0, .14f, 1, .27f, 0};
    private static final float[] STRIKE = {0, 0, .15f, 0, .29f, 1.15f, .38f, 1, .62f, 1, .93f, 0};
    // The nuke's fuse (its channel is the first four fifths): arms flung to the sky past where they hold, held while it
    // trembles ever harder, a last heave upward as the nuke goes off, then down.
    private static final float[] RAISE = {0, 0, .09f, 1.1f, .15f, 1, .79f, 1, .84f, 1.22f, .9f, 1, 1, 0};
    /** The left fist lags the right by this much of the ability. */
    private static final float LEFT_LAG = 0.045f;

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a) {
        float t = a.t(), p = a.ability(), u = a.ultimate();
        float wind = Voxels.keys(p, WIND), strike = Voxels.keys(p, STRIKE), raise = Voxels.keys(u, RAISE);
        float drag = a.drag();
        float breathe = Voxels.wave(t, 0.05f, 0);
        float tremor = raise * Voxels.clamp01(u * 1.3f) * (float) Math.sin(t * 2.9f) * 0.7f;
        // It sinks a little into the wind-up and rises as it calls the fire down.
        float hover = Voxels.wave(t, 0.065f, 1.3f) * 1.3f + 6 * raise - 1.5f * wind;
        pose.pushPose();
        pose.translate(tremor, hover, 2 * wind - 6 * strike);
        // Its right shoulder turns back for the wind-up and through into the blow; it leans back, then into the blow,
        // then back again to the sky.
        pose.mulPose(Axis.YP.rotationDegrees(12 * wind - 6 * strike));
        pose.mulPose(Axis.XP.rotationDegrees(1.5f * breathe + 7 * wind - 14 * strike + 8 * raise));

        // The trail sways a beat behind the body, lags when it turns, and streams back when it is pulled along.
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.clamp(-a.turn() * 1.5f, -25, 25)));
        pose.mulPose(Axis.ZP.rotationDegrees(Voxels.wave(t - 10, 0.05f, 0) * 3 - a.sideDrag()));
        pose.mulPose(Axis.XP.rotationDegrees(-6 - drag - 4 * strike - 10 * raise));
        sink.draw(pose, TRAIL);
        pose.popPose();

        sink.draw(pose, TORSO);

        // The head nods a beat behind the body and looks about now and then; it glares down into the blow and throws
        // itself back to look at the sky.
        pose.pushPose();
        Voxels.turn(pose, 0, 12, 0, 2 * Voxels.wave(t - 5, 0.05f, 0) - 8 * wind - 3 * strike + 26 * raise,
                Voxels.wave(t, 0.011f, 4) * 16 * (1 - raise) * (1 - Math.min(1, strike)), 0);
        sink.draw(pose, HEAD);
        pose.popPose();

        // Arms: hanging and swaying a beat behind the body; cocked back, then driven forward for Overheat; flung to the
        // sky for the ultimate.
        for (int side = -1; side <= 1; side += 2) {
            float lag = side < 0 ? 0 : LEFT_LAG;
            float w = Voxels.keys(p - lag, WIND), s = Voxels.keys(p - lag, STRIKE);
            float swing = Voxels.wave(t - 6, 0.05f, side * 1.1f) * 5;
            float rx = 5 + swing - 0.6f * drag - 38 * w + 90 * s + 18 * raise;
            float rz = side * (11 + 3 * w - 5 * s + 118 * raise) + 4 * tremor;
            float elbow = Math.max(0, 18 + 4 * Voxels.wave(t - 12, 0.05f, side + 2) + 95 * w - 18 * s - 10 * raise);
            pose.pushPose();
            Voxels.turn(pose, side * 7.8f, 10.5f, 0, rx, side * 8 * s, rz);
            sink.draw(pose, side < 0 ? UPPER_ARM : UPPER_ARM_L);
            Voxels.turn(pose, 0, -8, 0, elbow, 0, 0);
            sink.draw(pose, side < 0 ? FOREARM : FOREARM_L);
            pose.popPose();
        }
        pose.popPose();

        // Rubies drifting around it: they burst out with the blow, and close in and quicken as the fuse burns.
        int crystals = 7;
        float spin = t * 1.2f + a.ultimateTime() * 3.6f + a.abilityTime() * 5;
        for (int i = 0; i < crystals; i++) {
            float angle = spin + i * (360f / crystals);
            float radius = 15 - 6 * raise + 3 * strike + Voxels.wave(t, 0.03f, i * 2.3f) * 1.2f;
            float y = 4 + 9 * Voxels.wave(t, 0.035f, i * 1.7f) + hover;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.translate(radius, y, 0);
            pose.mulPose(Axis.YP.rotationDegrees(t * 3 + i * 40));
            pose.mulPose(Axis.ZP.rotationDegrees(45));
            float s = (0.8f + 0.25f * (i % 3)) * (1 + 0.25f * raise);
            sink.box(pose, -s, -s * 2.2f, -s, s, s * 2.2f, s, RUBY, Kind.GLOW);
            pose.popPose();
        }
    }
}
