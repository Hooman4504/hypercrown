package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.pocket.PocketDimension;
import com.hooman.hypercrown.pocket.PocketGateways;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Pocket Dimension's visuals: its gateways (from {@link CrownVisuals#MODE_POCKET_GATE} events, and each pocket's way
 * out, which is always there), and the pocket itself as seen from inside it: the glowing edge of its invisible floor
 * and tears in space far out in the black sky. The pocket's look is worked out from where the camera is alone
 * ({@link PocketDimension}); nothing about it is sent.
 */
final class PocketFxPainters {
    private PocketFxPainters() {}

    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** How many tears hang in a pocket's sky, and how far out. */
    private static final int TEARS = 30;
    private static final double TEAR_DISTANCE = 150;

    // ------------------------------------------------------------------ gateways

    /** A gateway opened with the move: space cracks, tears open into it, it stands, and it closes. */
    static void gate(FxDraw d, FxEffect e, Vec3 pos, float age, float[] a, float[] b, float k, float view, GemFxPainters.Accents accents) {
        boolean closing = e.extra(CrownVisuals.HEADER, 0) > 0.5f;
        float openTicks = e.extra(CrownVisuals.HEADER + 1, 600);
        Vec3 facing = e.aux.lengthSqr() < 1e-6 ? PocketDimension.EXIT_FACING : e.aux.normalize();
        float shut = closing ? Fx.clamp01(age / PocketGateways.CLOSE_TICKS) : Fx.clamp01((age - openTicks) / PocketGateways.CLOSE_TICKS);
        float open = (closing ? 1 : Fx.easeOut((age - 5) / 14.0)) * (1 - Fx.easeIn(shut));
        float crack = closing ? 0 : Fx.window(age / 26.0, 0.25, 0.4);
        gateway(d, pos, facing, open, crack, age, a, b, k, e.seed, view, accents);
        if (shut > 0 && shut < 1) {
            // It snaps shut with a flash and a seam of light.
            float f = 1 - shut;
            float[] hot = Fx.mix(a, Fx.WHITE, 0.75);
            d.billboard(FxLayer.DISC, pos, 2.6 * f, hot, 0.8f * f * k * d.flash * clear(d, pos, 4), 0);
            d.beam(FxLayer.ARC, pos.add(0, -PocketDimension.GATE_HALF_HEIGHT * f, 0), pos.add(0, PocketDimension.GATE_HALF_HEIGHT * f, 0), 0.12, hot, f * k, 0, 1);
        }
    }

    /**
     * A gateway standing at {@code c}, facing {@code facing}: an upright tear in space, tip to tip from its foot to its
     * top, opened {@code open} of the way; jagged cracks of light while it is breaking open ({@code crack}); warped
     * space being drawn into it from all around; and the picture itself bent about it on screen.
     */
    static void gateway(FxDraw d, Vec3 c, Vec3 facing, float open, float crack, float age, float[] a, float[] b, float k, long seed,
                        float view, GemFxPainters.Accents accents) {
        Vec3 across = PocketDimension.across(facing);
        double h = PocketDimension.GATE_HALF_HEIGHT, w = PocketDimension.GATE_HALF_WIDTH;
        float[] hot = Fx.mix(a, Fx.WHITE, 0.7);
        if (crack > 0.01) {
            long flicker = seed + (long) (age / 2);
            for (int i = 0; i < 8; i++) {
                double angle = (i + 0.6 * Fx.unit(seed, i, 1)) / 8 * Math.PI * 2;
                double reach = (0.7 + 1.5 * Fx.unit(seed, i, 2)) * Fx.easeOut(crack * 1.6);
                Vec3 out = UP.scale(Math.sin(angle) * 1.4).add(across.scale(Math.cos(angle)));
                d.lightning(c, c.add(out.scale(reach)), flicker * 31 + i, 0.06, hot, 0.95f * crack * k, 6);
            }
            d.billboard(FxLayer.DISC, c, 0.6 + 0.8 * crack, hot, 0.7f * crack * k * d.flash, 0);
        }
        if (open <= 0.01) return;
        double width = w * Math.max(0.04, open);
        d.lens(c, UP.scale(h), across.scale(width), Vec3.ZERO, a, k, 40);
        // Seen edge on, a thinner sheet through it keeps it from vanishing.
        d.lens(c, UP.scale(h), facing.scale(width * 0.45), Vec3.ZERO, a, 0.55f * open * k, 32);
        // Space around it being drawn in: streaks sliding toward it from every side, in front and behind.
        int streaks = Math.round(16 * d.detail);
        for (int i = 0; i < streaks; i++) {
            double angle = Fx.unit(seed, i, 21) * Math.PI * 2, depth = (Fx.unit(seed, i, 22) - 0.5) * 3;
            double phase = (d.time * (0.03 + 0.03 * Fx.unit(seed, i, 23)) + Fx.unit(seed, i, 24)) % 1.0;
            Vec3 out = UP.scale(Math.sin(angle) * (h + 2.2)).add(across.scale(Math.cos(angle) * (w + 2.2))).add(facing.scale(depth));
            float alpha = Fx.window(phase, 0.25, 0.75) * 0.6f * open * k;
            d.beam(FxLayer.BAND, c.add(out.scale(1 - phase)), c.add(out.scale((1 - phase) * 0.7)), 0.08, i % 3 == 0 ? b : a, alpha, 0, 1);
        }
        d.billboard(FxLayer.DISC, c, 1.6, a, 0.18f * open * k, d.time * 0.01f);
        // A soft ring of light on the ground about its foot.
        d.ring(FxLayer.BAND, c, 0.15, 1.3, -h + 0.06, a, 0.3f * open * k, d.time * 0.02f, 32);
        GemFxPainters.warp(d, accents, c, UP, across, h, width, 0.5f * open * view * k);
    }

    /** 0 with the camera at a point, rising to 1 once it is {@code range} blocks away. */
    private static float clear(FxDraw d, Vec3 point, double range) {
        return Fx.clamp01(d.camera().distanceTo(point) / Math.max(0.01, range));
    }

    // ------------------------------------------------------------------ inside a pocket

    /** The pocket the camera is in: its floor's glowing edge, the tears in its sky, and its way out. */
    static void scenery(FxDraw d, ClientLevel level, Camera camera, GemFxPainters.Accents accents) {
        if (!PocketDimension.is(level)) return;
        Vec3 eye = camera.getPosition();
        int cell = PocketDimension.cellAt(eye.x);
        float[] violet = Fx.color(CatastropheGem.VOID_EMERALD);
        float k = Fx.intensity(CatastropheGem.VOID_EMERALD);
        if (k <= 0) return;
        tears(d, eye, cell, violet, k);
        outline(d, eye, cell, violet, k);
        Vec3 exit = PocketDimension.exit(cell);
        double distance = exit.distanceTo(eye);
        if (distance < 200)
            gateway(d, exit, PocketDimension.EXIT_FACING, 1, 0, 0, violet, Fx.mix(violet, Fx.WHITE, 0.35), k, 0x9E3779B9L * (cell + 1),
                    (float) Math.max(0, 1 - distance / 140), accents);
    }

    /**
     * Tears in space far out in the black: long thin rifts hanging all about the sky, each slowly breathing. They keep
     * their place around the camera, so they look endlessly far away; each pocket's are its own.
     */
    private static void tears(FxDraw d, Vec3 eye, int cell, float[] violet, float k) {
        long seed = 0x5EED_7EA5L + cell * 1_000_003L;
        float[] cold = Fx.mix(violet, Fx.rgb(0.35, 0.85, 1.0), 0.45);
        for (int i = 0; i < TEARS; i++) {
            double yaw = Fx.unit(seed, i, 1) * Math.PI * 2;
            double pitch = Math.toRadians(-6 + 64 * Math.pow(Fx.unit(seed, i, 2), 1.3));
            Vec3 dir = new Vec3(Math.cos(pitch) * Math.cos(yaw), Math.sin(pitch), Math.cos(pitch) * Math.sin(yaw));
            Vec3 c = eye.add(dir.scale(TEAR_DISTANCE + 18 * Fx.unit(seed, i, 3)));
            Vec3 right = dir.cross(UP).normalize(), up = right.cross(dir).normalize();
            double roll = Fx.unit(seed, i, 4) * Math.PI;
            Vec3 along = right.scale(Math.cos(roll)).add(up.scale(Math.sin(roll)));
            Vec3 across = right.scale(-Math.sin(roll)).add(up.scale(Math.cos(roll)));
            double length = 10 + 34 * Math.pow(Fx.unit(seed, i, 5), 1.6);
            double breathe = 0.8 + 0.2 * Math.sin(d.time * (0.015 + 0.02 * Fx.unit(seed, i, 6)) + i * 1.7);
            double width = length * (0.1 + 0.16 * Fx.unit(seed, i, 7)) * breathe;
            Vec3 sweep = across.scale(length * (Fx.unit(seed, i, 8) - 0.5) * 0.35);
            float[] tint = i % 3 == 0 ? cold : violet;
            // A haze of light around each, so the far ones still read against the black.
            d.billboard(FxLayer.DISC, c, length * 0.9, tint, 0.16f * k, (float) roll);
            d.lens(c, along.scale(length), across.scale(width), sweep, tint, k, 36);
        }
    }

    /** The edge of the invisible floor: a glowing line along it, softly lighting the air just above and below. */
    private static void outline(FxDraw d, Vec3 eye, int cell, float[] violet, float k) {
        double mid = PocketDimension.middleX(cell), half = PocketDimension.HALF, y = PocketDimension.FLOOR + 0.02;
        Vec3[] corners = {new Vec3(mid - half, y, -half), new Vec3(mid + half, y, -half), new Vec3(mid + half, y, half), new Vec3(mid - half, y, half)};
        float[] hot = Fx.mix(violet, Fx.WHITE, 0.55);
        for (int side = 0; side < 4; side++) {
            Vec3 a = corners[side], b = corners[(side + 1) % 4];
            Vec3 run = b.subtract(a).normalize();
            Vec3 in = new Vec3(-run.z, 0, run.x); // toward the middle, as the corners go round
            int pieces = (int) (PocketDimension.SIZE / 16);
            for (int i = 0; i < pieces; i++) {
                Vec3 p = a.add(run.scale(16.0 * i)), q = a.add(run.scale(16.0 * (i + 1)));
                Vec3 middle = p.add(q).scale(0.5);
                if (middle.distanceToSqr(eye) > 230 * 230) continue;
                strip(d, p, q, in, 2.4, violet, k);
                strip(d, p, q, in, 0.45, hot, k);
                d.quad(FxLayer.BAND, p.add(0, -3, 0), q.add(0, -3, 0), q.add(0, 3, 0), p.add(0, 3, 0), violet, 0.45f * k, 4);
            }
        }
    }

    /** A glowing strip lying on the floor along p to q, {@code width} across, brightest along its middle. */
    private static void strip(FxDraw d, Vec3 p, Vec3 q, Vec3 in, double width, float[] color, float alpha) {
        Vec3 half = in.scale(width / 2);
        d.quad(FxLayer.BAND, p.subtract(half), q.subtract(half), q.add(half), p.add(half), color, alpha, 4);
    }
}
