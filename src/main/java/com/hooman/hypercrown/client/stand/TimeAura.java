package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.fx.AuraLight;
import com.hooman.hypercrown.client.fx.AuraLight.Style;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * The Time Quartz's aura: a great white clock face of light behind its holder, as tall as they are, its rings turning
 * against each other and its hands keeping time, with the Eternal Hourglass's two hourglasses floating at their sides.
 * Moment Anchor runs the hands backward and turns the hourglasses over; when time stops the clock swells, its hands halt
 * and it blazes. The face is drawn to be read from behind its holder, where it is mostly seen from.
 */
final class TimeAura implements GemAuras.Aura {
    private static final int WHITE = 0xFBF8FF, PALE = 0xCBBDFF, LIGHT = 0xF6EAFF, GOLD = 0xE8C25A, VIOLET = 0x9C86F0;
    /** Where the face's middle is (behind the upper back), and its outer radius, in pixels. */
    private static final float CENTER_Y = 19, BEHIND = 7.5f, RADIUS = 17;

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t();
        // The two hourglasses at its sides, bobbing and turning; Moment Anchor turns them over one after the other, and
        // when time stops they swing out wide.
        for (int i = 0; i < 2; i++) {
            pose.pushPose();
            hourglassAt(pose, a, i);
            float spin = 360 * Voxels.smoother((a.ability() - 0.1f - i * 0.1f) / 0.5f);
            pose.mulPose(Axis.YP.rotationDegrees(t * 1.2f * (i == 0 ? -1 : 1)));
            pose.mulPose(Axis.ZP.rotationDegrees(7 * Voxels.wave(t, 0.04f, i + 5)));
            pose.scale(0.8f, 0.8f, 0.8f);
            EternalHourglass.hourglass(pose, sink, t + i * 78, spin);
            pose.popPose();
        }
    }

    private static void hourglassAt(PoseStack pose, GemStands.Anim a, int i) {
        float t = a.t(), stop = a.ultimatePose(), side = i == 0 ? -1 : 1;
        pose.translate(side * (11.5f + 6 * stop), 17 + 1.6f * Voxels.wave(t, 0.05f, i * 2.3f) + 4 * stop, 1.5f + 2 * Voxels.wave(t, 0.03f, i + 7));
    }

    @Override
    public void light(PoseStack pose, AuraLight.Sink light, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t(), stop = a.ultimatePose();
        pose.pushPose();
        // Behind the holder, leaning back a touch, swaying after them as they move.
        pose.translate(0, CENTER_Y, BEHIND + 0.6f * Math.max(0, a.forward()) * 8);
        pose.mulPose(Axis.XP.rotationDegrees(-6 - 10 * Math.max(-1, Math.min(1, a.forward() * 4)) + 1.5f * Voxels.wave(t, 0.03f, 1)));
        pose.mulPose(Axis.ZP.rotationDegrees(2 * Voxels.wave(t, 0.025f, 4) - 12 * Math.max(-1, Math.min(1, a.side() * 4))));
        float swell = 1 + 0.22f * Voxels.easeOutBack(stop) * (stop > 0 ? 1 : 0) + 0.015f * Voxels.wave(t, 0.05f, 2);
        pose.scale(swell, swell, swell);
        float blaze = 1 + 0.6f * stop;

        // (Turning about z by a positive angle is clockwise as seen from behind.)
        float outerTurn = t * 0.35f + a.ultimateTime() * 2 - a.abilityTime() * 6;
        // The glass of the face, its spokes turning slowly.
        spun(pose, outerTurn * 0.5f, () -> light.plane(pose, RADIUS * 0.98f, RADIUS * 0.98f, Style.CLOCK_FACE, 1, VIOLET, 0.8f * blaze));
        // The outer ring and its minute ticks, turning slowly one way...
        spun(pose, outerTurn, () -> light.plane(pose, RADIUS, RADIUS, Style.CLOCK_RING, 2, WHITE, 1.05f * blaze));
        // ...a ring of runes just outside it, the other way...
        float runeTurn = -t * 0.6f - a.abilityTime() * 9;
        spun(pose, runeTurn, () -> light.plane(pose, RADIUS * 1.18f, RADIUS * 1.18f, Style.CLOCK_RUNES, 5, LIGHT, 0.75f * blaze));
        // ...and the hours, still: their ring, twelve marks, the quarters gold.
        light.plane(pose, RADIUS, RADIUS, Style.CLOCK_HOURS, 3, WHITE, 1.05f * blaze);

        // The hands: they keep time, run backward while it anchors a moment, and halt when time stops.
        // (Their time is the time less however long time has stood still, so they halt where they are, not jump.)
        float kept = t - a.ultimateTime();
        float second = kept * 6 - a.abilityTime() * 40;
        float minute = kept * 0.5f - a.abilityTime() * 18, hour = minute / 12;
        hand(pose, light, hour, 8, 0.7f, GOLD, 1.1f * blaze);
        hand(pose, light, minute, 12, 0.5f, WHITE, 1.1f * blaze);
        hand(pose, light, second, 14, 0.24f, GOLD, 1.0f * blaze);
        light.sprite(pose, 0, 0, 0, 2.4f, 45, Style.STAR, 3, GOLD, 0.7f * blaze);
        light.sprite(pose, 0, 0, 0, 1.6f, 0, Style.MOTE, 0, LIGHT, 1.2f * blaze);
        pose.popPose();

        // A glow about each hourglass, and grains of light drifting up from their feet.
        for (int i = 0; i < 2; i++) {
            pose.pushPose();
            hourglassAt(pose, a, i);
            light.sprite(pose, 0, 0, 0, 5, 0, Style.MOTE, i, PALE, 0.35f * blaze);
            pose.popPose();
        }
        GemAuras.risingLight(pose, light, t, 7, 70, 13, 4, 26, 0.9f, LIGHT, PALE, 71, Style.MOTE, 0.8f);
    }

    /** Draws something turned {@code degrees} about the face's middle. */
    private static void spun(PoseStack pose, float degrees, Runnable draw) {
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(degrees));
        draw.run();
        pose.popPose();
    }

    /** A clock hand from the middle, {@code length} long and {@code width} wide (half), at {@code angle} degrees from twelve. */
    private static void hand(PoseStack pose, AuraLight.Sink light, float angle, float length, float width, int color, float strength) {
        float tail = length * 0.2f;
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        pose.translate(0, (length - tail) / 2, -0.05f);
        // The blade fills a little under half the quad's width; the rest is its glow.
        light.plane(pose, width / 0.42f, (length + tail) / 2, Style.HAND, 0, color, strength);
        pose.popPose();
    }
}
