package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.crown.CrownVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The ultimates' visuals: Hyperwarp's cracking ({@link CrownVisuals#MODE_WARP_CRACK}) and shatter
 * ({@link CrownVisuals#MODE_WARP_SHATTER}), and True Orbital's call ({@link CrownVisuals#MODE_ORBITAL_CALL}) and strike
 * ({@link CrownVisuals#MODE_ORBITAL_STRIKE}). The one warping also sees their own screen crack and shatter
 * ({@code client.HyperwarpClient}).
 */
final class UltimateFxPainters {
    private UltimateFxPainters() {}

    private static final Vec3 UP = new Vec3(0, 1, 0);

    /** Where an effect that follows a creature (its id first in the tail) is now: its middle, or else its feet. */
    private static Vec3 follow(FxEffect e, Vec3 pos, boolean middle) {
        Minecraft mc = Minecraft.getInstance();
        Entity who = mc.level == null ? null : mc.level.getEntity(Math.round(e.extra(CrownVisuals.HEADER, -1)));
        if (who == null) return pos;
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        return who.getPosition(partial).add(0, middle ? who.getBbHeight() / 2 : 0, 0);
    }

    /** A unit vector, evenly over the sphere, from two numbers 0..1. */
    private static Vec3 sphere(double u, double v) {
        double yaw = u * Math.PI * 2, y = v * 2 - 1, r = Math.sqrt(Math.max(0, 1 - y * y));
        return new Vec3(Math.cos(yaw) * r, y, Math.sin(yaw) * r);
    }

    /** Any unit vector at right angles to {@code dir}. */
    private static Vec3 across(Vec3 dir) {
        Vec3 side = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : UP);
        return side.normalize();
    }

    /** 0 with the camera at a point, rising to 1 once it is {@code range} blocks away. */
    private static float clear(FxDraw d, Vec3 point, double range) {
        return Fx.clamp01(d.camera().distanceTo(point) / Math.max(0.01, range));
    }

    // ------------------------------------------------------------------ Hyperwarp

    /**
     * Space cracking about the one warping: jagged cracks of light all through the air around them, more and longer as
     * the shatter nears, branching; pieces of space coming loose at the end; a glow, deepening.
     */
    static void crack(FxDraw d, FxEffect e, Vec3 pos, float age, float[] a, float[] b, float k, float view, GemFxPainters.Accents accents) {
        Vec3 c = follow(e, pos, true);
        float ticks = Math.max(1, e.extra(CrownVisuals.HEADER + 1, 60));
        float grow = Fx.clamp01(age / ticks);
        // From inside it (its own wearer, in first person) it is their own screen that cracks: this is for everyone else.
        float seen = (float) Math.pow(clear(d, c, 3.0), 2);
        float[] hot = Fx.mix(a, Fx.WHITE, 0.75), deep = Fx.mix(a, Fx.rgb(0.05, 0, 0.1), 0.6);
        long seed = e.seed;
        int cracks = Math.min(26, Math.round((26) * d.detail));
        for (int i = 0; i < cracks; i++) {
            float appear = (float) Fx.unit(seed, i, 4) * 0.75f;
            float show = Fx.clamp01((grow - appear) / 0.22);
            if (show <= 0) continue;
            Vec3 dir = sphere(Fx.unit(seed, i, 1), 0.15 + 0.7 * Fx.unit(seed, i, 2));
            Vec3 start = c.add(dir.scale(0.85 + 0.8 * Fx.unit(seed, i, 3)));
            Vec3 side = across(dir);
            double turn = Fx.unit(seed, i, 6) * Math.PI * 2;
            Vec3 run = side.scale(Math.cos(turn)).add(dir.cross(side).scale(Math.sin(turn)));
            double length = (0.5 + 1.5 * Fx.unit(seed, i, 5)) * Fx.easeOut(show);
            Vec3 end = start.add(run.scale(length)).add(dir.scale(0.15 * (Fx.unit(seed, i, 7) - 0.5)));
            float flicker = 0.75f + 0.25f * (float) Math.sin(d.time * 0.9 + i * 2.3);
            double width = 0.025 + 0.05 * grow;
            d.lightning(start, end, seed * 31 + i, width, hot, flicker * show * k * seen, 5);
            if (i % 2 == 0 && show > 0.5f) {
                Vec3 mid = start.lerp(end, 0.55);
                Vec3 fork = run.scale(0.5).add(dir.cross(run).scale(0.8)).normalize();
                d.lightning(mid, mid.add(fork.scale(length * 0.45)), seed * 57 + i, width * 0.7, a, 0.8f * flicker * show * k * seen, 4);
            }
        }
        // Pieces of space coming loose: dark slivers with bright edges, edging outward.
        float loose = Fx.clamp01((grow - 0.6) / 0.4);
        int pieces = Math.round(12 * loose * d.detail);
        for (int i = 0; i < pieces; i++) {
            Vec3 dir = sphere(Fx.unit(seed, i, 11), 0.2 + 0.6 * Fx.unit(seed, i, 12));
            Vec3 at = c.add(dir.scale(1.0 + 0.6 * Fx.unit(seed, i, 13) + 0.25 * loose));
            Vec3 u = across(dir).scale(0.14 + 0.18 * Fx.unit(seed, i, 14)), v = dir.cross(u).scale(1.3);
            Vec3[] tri = {at.add(u), at.add(v.scale(0.6)).subtract(u.scale(0.4)), at.subtract(v.scale(0.7)).subtract(u.scale(0.2))};
            d.flatPolygon(at, tri, deep, 0.8f * loose * k * seen);
            for (int j = 0; j < 3; j++) d.beam(FxLayer.ARC, tri[j], tri[(j + 1) % 3], 0.02, hot, 0.8f * loose * k * seen, 0, 1);
        }
        d.billboard(FxLayer.DISC, c, 1.2 + 1.8 * grow, a, 0.28f * grow * k * seen, d.time * 0.01f);
        if (grow > 0.5f) {
            Vec3 toCam = d.camera().subtract(c);
            if (toCam.lengthSqr() > 1e-4) {
                Vec3 normal = toCam.normalize(), right = across(normal);
                GemFxPainters.warp(d, accents, c, right, normal, 1.6, 1.6, 0.35f * (grow - 0.5f) * 2 * view * k);
            }
        }
    }

    /**
     * Space shattering: shards of reality flying out in every direction, tumbling and falling as they go, glassy with
     * bright edges or black as the void behind them. Leaving, a hole of void hangs where they were and closes; arriving,
     * a bigger burst and a ring of light racing out along the ground.
     */
    static void shatter(FxDraw d, FxEffect e, Vec3 c, float age, float[] a, float[] b, float k, float view, GemFxPainters.Accents accents) {
        boolean arriving = e.extra(CrownVisuals.HEADER, 0) > 0.5f;
        float reach = e.radius;
        // From inside the burst (the one arriving, in first person) their own screen shatters instead: this is for others.
        k *= (float) Math.pow(clear(d, c, 4.0), 2);
        if (k <= 0.003f) return;
        float[] hot = Fx.mix(a, Fx.WHITE, 0.75), glass = Fx.mix(a, Fx.WHITE, 0.4), voidDark = Fx.rgb(0.015, 0.0, 0.03);
        long seed = e.seed;
        if (age < 7) {
            float f = Fx.fade(age / 7);
            d.billboard(FxLayer.DISC, c, (arriving ? 9 : 6) * Math.sqrt(f), hot, f * k * d.flash, 0);
            accents.flash((arriving ? 0.6f : 0.4f) * f * view, hot);
        }
        int count = Math.max(12, Math.round((arriving ? 54 : 40) * d.detail));
        for (int i = 0; i < count; i++) {
            float life = 22 + 22 * (float) Fx.unit(seed, i, 3);
            float t = age / life;
            if (t >= 1) continue;
            Vec3 dir = sphere(Fx.unit(seed, i, 1), Fx.unit(seed, i, 2));
            double out = 0.3 + reach * (0.45 + 0.8 * Fx.unit(seed, i, 4)) * Fx.easeOut(Math.min(1, t * 1.6));
            Vec3 at = c.add(dir.scale(out)).add(0, -1.8 * t * t, 0);
            double size = (0.16 + 0.5 * Math.pow(Fx.unit(seed, i, 5), 1.5)) * (arriving ? 1.25 : 1) * (1 - 0.35 * t);
            double spin = Fx.unit(seed, i, 6) * Math.PI * 2 + age * (0.08 + 0.3 * Fx.unit(seed, i, 7)) * (i % 2 == 0 ? 1 : -1);
            Vec3 side = across(dir), other = dir.cross(side);
            Vec3 u = side.scale(Math.cos(spin)).add(other.scale(Math.sin(spin)));
            Vec3 w = dir.scale(Math.cos(spin * 0.7)).add(u.cross(dir).scale(Math.sin(spin * 0.7)));
            Vec3[] tri = {
                    at.add(u.scale(size)),
                    at.add(w.scale(size * (0.5 + 0.5 * Fx.unit(seed, i, 8)))).subtract(u.scale(size * 0.45)),
                    at.subtract(w.scale(size * (0.6 + 0.5 * Fx.unit(seed, i, 9)))).subtract(u.scale(size * 0.3))};
            float alpha = Fx.fade(Math.max(0, t - 0.55) / 0.45) * k;
            boolean black = i % 3 == 0;
            d.flatPolygon(at, tri, black ? voidDark : glass, (black ? 0.9f : 0.35f) * alpha);
            for (int j = 0; j < 3; j++) d.beam(FxLayer.ARC, tri[j], tri[(j + 1) % 3], 0.025, black ? a : hot, 0.9f * alpha, 0, 1);
        }
        Vec3 toCam = d.camera().subtract(c);
        Vec3 normal = toCam.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : toCam.normalize();
        Vec3 right = across(normal), up = right.cross(normal).normalize();
        if (!arriving) {
            // The hole: a jagged tear of void where they stood, opening at once and closing.
            float open = Fx.easeOut(age / 4) * (1 - Fx.easeIn((age - 22) / 26));
            if (open > 0.01f) {
                d.lens(c, up.scale(1.25 * open), right.scale(0.75 * open), right.scale(0.12), a, k, 40);
                Vec3 tilt = up.scale(Math.cos(1.1)).add(right.scale(Math.sin(1.1)));
                d.lens(c, tilt.scale(0.85 * open), tilt.cross(normal).scale(0.45 * open), Vec3.ZERO, a, 0.8f * k, 32);
                for (int i = 0; i < 7; i++) {
                    double angle = (i + 0.5 * Fx.unit(seed, i, 21)) / 7 * Math.PI * 2;
                    Vec3 ray = up.scale(Math.sin(angle)).add(right.scale(Math.cos(angle)));
                    d.lightning(c.add(ray.scale(0.6 * open)), c.add(ray.scale((1.4 + 1.2 * Fx.unit(seed, i, 22)) * open)),
                            seed + i + (long) (age / 3), 0.04, hot, 0.85f * open * k, 5);
                }
            }
        } else if (age < 18) {
            // Arriving: a ring of light racing out along the ground, and a shell of force.
            float f = Fx.fade(age / 18);
            double r = 7.5 * Fx.easeOut(age / 18);
            Vec3 feet = c.add(0, -0.9, 0);
            d.ring(FxLayer.BAND, feet, Math.max(0, r - 0.5), r + 0.5, 0.1, hot, f * k, d.time * 0.1f, 64);
            d.ring(FxLayer.ARC, feet, Math.max(0, r - 0.12), r + 0.12, 0.12, Fx.WHITE, 0.8f * f * k, d.time * 0.2f, 64);
            d.sphere(FxLayer.BAND, c, 0.5 + 5.5 * Fx.easeOut(age / 12), false, glass, 0.35f * Fx.fade(age / 12) * k, d.time * 0.05f, 40);
        }
        if (age < 16) GemFxPainters.warp(d, accents, c, right, normal, 2.4, 2.4, 0.6f * Fx.fade(age / 16) * view * k);
    }

    // ------------------------------------------------------------------ a grand Hyperwarp's far end

    private static final int RIFT_RADIALS = 14;
    /** The rings of the far end's cracks, in hole radii; the hole's rim is ring {@link #RIFT_EDGE}, and the stretch out to
     *  the next ring is its jagged glass edge. */
    private static final double[] RIFT_RINGS = {0, 0.32, 0.64, 1.0, 1.42, 1.95, 2.6};
    private static final int RIFT_EDGE = 3;

    /** The far end's cracks in their own plane: {@code [i][k]} is where radial crack i meets ring k, in hole radii. */
    private static double[][][] riftPattern(long seed) {
        java.util.Random random = new java.util.Random(seed);
        double[][][] points = new double[RIFT_RADIALS][RIFT_RINGS.length][2];
        for (int i = 0; i < RIFT_RADIALS; i++) {
            double base = (i + 0.7 * random.nextDouble()) / RIFT_RADIALS * Math.PI * 2;
            for (int k = 0; k < RIFT_RINGS.length; k++) {
                double angle = base + (k == 0 ? 0 : (random.nextDouble() - 0.5) * 0.3);
                double r = RIFT_RINGS[k] * (k == 0 ? 1 : 0.82 + 0.36 * random.nextDouble());
                points[i][k][0] = Math.cos(angle) * r;
                points[i][k][1] = Math.sin(angle) * r;
            }
        }
        return points;
    }

    /** The plane the far end cracks in, square to the camera: {right, up, toward the camera}. */
    private static Vec3[] riftPlane(FxDraw d, Vec3 c) {
        Vec3 toCam = d.camera().subtract(c);
        Vec3 normal = toCam.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : toCam.normalize();
        Vec3 right = across(normal);
        return new Vec3[]{right, right.cross(normal).normalize(), normal};
    }

    private static Vec3 onPlane(Vec3 c, Vec3[] plane, double scale, double u, double v) {
        return c.add(plane[0].scale(u * scale)).add(plane[1].scale(v * scale));
    }

    /**
     * Space cracking at a grand warp's far end, high in the sky: from a single point of light, cracks run out across the
     * sky ring by ring, others shoot off into the space about it, and the air warps around it, until it shatters.
     */
    static void rift(FxDraw d, FxEffect e, Vec3 c, float age, float[] a, float[] b, float k, float view, GemFxPainters.Accents accents) {
        float ticks = Math.max(1, e.extra(CrownVisuals.HEADER, 80));
        float grow = Fx.clamp01(age / ticks);
        double r = e.radius;
        Vec3[] plane = riftPlane(d, c);
        double[][][] points = riftPattern(e.seed);
        float[] hot = Fx.mix(a, Fx.WHITE, 0.8);
        float pulse = 0.8f + 0.2f * (float) Math.sin(d.time * (0.4 + 0.6 * grow));
        d.billboard(FxLayer.DISC, c, 0.8 + 3.5 * grow, hot, (0.45f + 0.55f * grow) * pulse * k, d.time * 0.02f);
        int rings = RIFT_RINGS.length;
        for (int i = 0; i < RIFT_RADIALS; i++) {
            float delay = (float) Fx.unit(e.seed, i, 1) * 0.25f;
            double reach = Fx.clamp01((grow - delay) / (1 - delay)) * 1.15 * (rings - 1);
            for (int j = 0; j + 1 < rings && j < reach; j++) {
                double part = Math.min(1, reach - j);
                Vec3 from = onPlane(c, plane, r, points[i][j][0], points[i][j][1]);
                Vec3 to = onPlane(c, plane, r, points[i][j + 1][0], points[i][j + 1][1]);
                Vec3 end = from.lerp(to, part);
                double width = (0.06 + 0.12 * grow) * (1 - j * 0.08);
                d.beam(FxLayer.ARC, from, end, width, hot, 0.95f * k, 0, 1);
                d.beam(FxLayer.BAND, from, end, width * 6, a, 0.35f * k, 0, 1);
            }
            int next = (i + 1) % RIFT_RADIALS;
            for (int j = 1; j + 1 < rings; j++) {
                if (Fx.unit(e.seed, i * 7 + j, 9) > 0.72) continue;
                double show = (grow - (0.3 + 0.1 * j + 0.05 * Fx.unit(e.seed, i, j + 20))) / 0.12;
                if (show <= 0) continue;
                Vec3 from = onPlane(c, plane, r, points[i][j][0], points[i][j][1]);
                Vec3 to = onPlane(c, plane, r, points[next][j][0], points[next][j][1]);
                double width = 0.05 + 0.08 * grow;
                d.beam(FxLayer.ARC, from, from.lerp(to, Math.min(1, show)), width, hot, 0.85f * k, 0, 1);
            }
        }
        // Cracks shooting off into the space about it, not only across it.
        for (int i = 0; i < 8; i++) {
            double show = Fx.clamp01((grow - 0.15 - 0.08 * i) / 0.3);
            if (show <= 0) continue;
            Vec3 dir = sphere(Fx.unit(e.seed, i, 41), Fx.unit(e.seed, i, 42));
            d.lightning(c, c.add(dir.scale(r * (0.8 + 1.2 * Fx.unit(e.seed, i, 43)) * show)), e.seed + i, 0.07, hot, 0.8f * (float) show * k, 7);
        }
        GemFxPainters.warp(d, accents, c, plane[0], plane[2], r * 1.8, r * 1.8, 0.45f * grow * view * k);
    }

    /**
     * A grand warp's far end shattering: a flash; the sky breaks along the rift's cracks, its pieces flying out and
     * tumbling down; and where the middle was, a hole into the End, its edge a ring of jagged broken glass, which stays
     * open a while and then closes.
     */
    static void hole(FxDraw d, FxEffect e, Vec3 c, float age, float[] a, float[] b, float k, float view, GemFxPainters.Accents accents) {
        float open = Math.max(1, e.extra(CrownVisuals.HEADER, 70));
        double r = e.radius;
        // The one coming out of it is at its middle: from right there their own screen shatters instead.
        k *= (float) Math.pow(clear(d, c, 3.0), 2);
        if (k <= 0.003f) return;
        Vec3[] plane = riftPlane(d, c);
        double[][][] points = riftPattern(e.seed);
        float[] hot = Fx.mix(a, Fx.WHITE, 0.8), glass = Fx.mix(a, Fx.WHITE, 0.55);
        if (age < 9) {
            float f = Fx.fade(age / 9);
            d.billboard(FxLayer.DISC, c, r * 4.5 * Math.sqrt(f), Fx.WHITE, f * k * d.flash, 0);
            accents.flash(0.8f * f * view, hot);
        }
        int rings = RIFT_RINGS.length;
        // The pieces: everything but the glass about the hole's edge flies out and tumbles down.
        for (int i = 0; i < RIFT_RADIALS; i++) {
            int next = (i + 1) % RIFT_RADIALS;
            for (int j = 0; j + 1 < rings; j++) {
                if (j == RIFT_EDGE) continue;
                long id = i * 31L + j;
                float life = 28 + 22 * (float) Fx.unit(e.seed, (int) id, 51);
                float t = age / life;
                if (t >= 1) continue;
                double[][] corners = {points[i][j], points[next][j], points[next][j + 1], points[i][j + 1]};
                double cu = 0, cv = 0;
                for (double[] corner : corners) { cu += corner[0] / 4; cv += corner[1] / 4; }
                double len = Math.max(0.05, Math.hypot(cu, cv));
                double fly = r * ((j < RIFT_EDGE ? 2.4 : 1.3) + 1.2 * Fx.unit(e.seed, (int) id, 52)) * Fx.easeOut(Math.min(1, t * 1.4));
                Vec3 offset = plane[0].scale(cu / len * fly).add(plane[1].scale(cv / len * fly))
                        .add(plane[2].scale((Fx.unit(e.seed, (int) id, 53) - 0.5) * fly * 0.9)).add(0, -3.0 * t * t, 0);
                double spin = (Fx.unit(e.seed, (int) id, 54) - 0.5) * 0.25 * age;
                double shrink = 1 - 0.4 * t, cos = Math.cos(spin), sin = Math.sin(spin);
                Vec3[] quad = new Vec3[4];
                for (int q = 0; q < 4; q++) {
                    double du = (corners[q][0] - cu) * shrink, dv = (corners[q][1] - cv) * shrink;
                    quad[q] = onPlane(c, plane, r, cu + du * cos - dv * sin, cv + du * sin + dv * cos).add(offset);
                }
                float alpha = Fx.fade(Math.max(0, t - 0.5) / 0.5) * k;
                Vec3 middle = onPlane(c, plane, r, cu, cv).add(offset);
                d.flatPolygon(middle, quad, glass, 0.32f * alpha);
                for (int q = 0; q < 4; q++) d.beam(FxLayer.ARC, quad[q], quad[(q + 1) % 4], 0.05, hot, 0.85f * alpha, 0, 1);
            }
        }
        // The hole: it opens at once, stays, and closes, its glass edge falling in with it.
        float closing = Fx.clamp01((age - open) / 16);
        float size = Fx.easeOut(age / 5) * (1 - Fx.easeIn(closing));
        if (size <= 0.01f) return;
        Vec3[] rim = new Vec3[RIFT_RADIALS];
        for (int i = 0; i < RIFT_RADIALS; i++) rim[i] = onPlane(c, plane, r * size, points[i][RIFT_EDGE][0], points[i][RIFT_EDGE][1]);
        d.endPortal(c, rim);
        d.hoop(FxLayer.BAND, c, plane[0], plane[1], r * 0.9 * size, r * 1.5 * size, a, 0.55f * k, d.time * 0.02f, 64);
        for (int i = 0; i < RIFT_RADIALS; i++) {
            int next = (i + 1) % RIFT_RADIALS;
            Vec3[] pane = {rim[i], rim[next],
                    onPlane(c, plane, r * size, points[next][RIFT_EDGE + 1][0], points[next][RIFT_EDGE + 1][1]),
                    onPlane(c, plane, r * size, points[i][RIFT_EDGE + 1][0], points[i][RIFT_EDGE + 1][1])};
            Vec3 middle = pane[0].add(pane[1]).add(pane[2]).add(pane[3]).scale(0.25);
            float flicker = 0.85f + 0.15f * (float) Math.sin(d.time * 0.3 + i * 1.7);
            d.flatPolygon(middle, pane, glass, 0.38f * k);
            d.beam(FxLayer.ARC, pane[0], pane[1], 0.09, hot, flicker * k, 0, 1);
            d.beam(FxLayer.ARC, pane[1], pane[2], 0.05, hot, 0.7f * k, 0, 1);
            d.beam(FxLayer.ARC, pane[2], pane[3], 0.05, hot, 0.6f * k, 0, 1);
        }
        GemFxPainters.warp(d, accents, c, plane[0], plane[2], r * 2.2 * size, r * 2.2 * size, 0.55f * size * view * k);
    }

    // ------------------------------------------------------------------ True Orbital

    /** The call: a column of light shooting up from the wearer into the sky, rings climbing it, while the strike comes. */
    static void call(FxDraw d, FxEffect e, Vec3 pos, float age, float[] a, float[] b, float k) {
        Vec3 c = follow(e, pos, false);
        float[] hot = Fx.mix(a, Fx.WHITE, 0.7);
        float rise = Fx.easeOut(age / 8);
        float f = 1 - Fx.easeIn((age - 18) / 16);
        if (f <= 0) return;
        // Seen from inside it (the wearer), the column would fill the screen: it is fainter there.
        Vec3 eye = d.camera();
        float inside = Fx.clamp01(Math.hypot(eye.x - c.x, eye.z - c.z) / 1.6);
        float s = f * k * (0.25f + 0.75f * inside);
        Vec3 top = c.add(0, 2 + 300 * rise, 0);
        d.beam(FxLayer.ARC, c, top, 0.35 + 0.08 * Math.sin(d.time * 0.8), hot, s, d.time * 0.35f, d.time * 0.35f + 50);
        d.beam(FxLayer.BAND, c, top, 2.0, a, 0.45f * s, 0, 10);
        for (int i = 0; i < 3; i++) {
            double y = (age * 0.35 + i * 1.3) % 4.0;
            float fade = Fx.window(y / 4.0, 0.1, 0.8);
            d.ring(FxLayer.BAND, c, 0.55, 0.85, y, hot, 0.7f * fade * s, d.time * 0.1f, 40);
        }
        d.ground(FxLayer.DISC, c, 1.9, 0.05, a, 0.55f * s, d.time * 0.05f, false);
        if (age < 6) d.billboard(FxLayer.DISC, c.add(0, 1, 0), 3.5 * Fx.fade(age / 6), hot, Fx.fade(age / 6) * k * d.flash, 0);
    }

    /**
     * The strike: a beam from the sky down into the ground, blinding as it lands, held, then narrowing away; a white-hot
     * dome and shock rings along the ground; dust and smoke billowing out and up; embers flung out on arcs; and the crater
     * and the shaft glowing molten long after, with the air shimmering over them.
     */
    static void strike(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] a, float[] b, float k, float view, GemFxPainters.Accents accents) {
        float depth = e.extra(CrownVisuals.HEADER, 60), crater = e.extra(CrownVisuals.HEADER + 1, 8), beamR = e.extra(CrownVisuals.HEADER + 2, 2.5f);
        Vec3 sky = pos.add(0, 320, 0), floor = pos.add(0, -depth, 0);
        float[] hot = Fx.mix(a, Fx.WHITE, 0.72), molten = Fx.rgb(1.0, 0.42, 0.08), ember = Fx.rgb(1.0, 0.72, 0.32);
        float[] dust = Fx.rgb(0.3, 0.27, 0.26), smoke = Fx.rgb(0.13, 0.11, 0.11);
        long seed = e.seed;
        // The beam.
        float hold = 1 - Fx.easeIn((age - 22) / 34);
        if (hold > 0) {
            float burst = Fx.fade(age / 6);
            double core = beamR * 2.4 * (0.5 + 0.5 * hold) * (1 + 0.6 * burst);
            float shimmer = 0.9f + 0.1f * (float) Math.sin(d.time * 1.7);
            d.beam(FxLayer.ARC, sky, floor, core, Fx.mix(hot, Fx.WHITE, 0.3 + 0.7 * burst), hold * shimmer * k, d.time * 0.6f, d.time * 0.6f + 80);
            d.beam(FxLayer.ARC, sky, floor, core * 0.4, Fx.WHITE, hold * k, d.time * 0.9f, d.time * 0.9f + 60);
            d.beam(FxLayer.BAND, sky, floor, core * 4.5, a, 0.5f * hold * k, d.time * 0.05f, d.time * 0.05f + 14);
            d.beam(FxLayer.BAND, sky, floor, core * 10, hot, 0.14f * hold * k, 0, 6);
            d.billboard(FxLayer.DISC, pos.add(0, 1, 0), (beamR * 4 + 10 * burst) * hold, hot, 0.75f * hold * k, d.time * 0.02f);
        }
        // Landing: the flash and a white-hot dome.
        if (age < 12) {
            float f = Fx.fade(age / 12);
            d.billboard(FxLayer.DISC, pos.add(0, 2, 0), 34 * Math.sqrt(f), Fx.WHITE, f * k * d.flash, 0);
            accents.flash(0.95f * f * view, Fx.rgb(0.85, 0.92, 1.0));
        }
        if (age < 30) {
            float f = Fx.fade(age / 30);
            d.sphere(FxLayer.BAND, pos, crater * (0.4 + 1.3 * Fx.easeOut(age / 30)), true, Fx.mix(hot, molten, age / 30.0), 0.65f * f * k, d.time * 0.1f, 48);
        }
        for (int i = 0; i < 3; i++) {
            float ra = age - i * 4;
            if (ra < 0 || ra > 20) continue;
            double r = e.radius * (1 + 0.3 * i) * Fx.easeOut(ra / 20);
            float f = Fx.fade(ra / 20);
            d.ring(FxLayer.ARC, pos, Math.max(0, r - 0.3), r + 0.3, 0.3 + i * 0.1, hot, f * k, d.time * 0.4f, 128);
            d.ring(FxLayer.BAND, pos, Math.max(0, r - 1.6), r + 1.6, 0.2, a, 0.5f * f * k, 0, 128);
        }
        // Dust thrown out and up, then smoke rising and drifting apart.
        if (age < 140) {
            float f = Fx.fade(age / 140);
            for (int j = 0; j < 3; j++) {
                double grow = age / 50.0;
                d.ring(FxLayer.SMOKE, pos, crater * (0.5 + grow), crater * (1.4 + grow * 1.4), 0.6 + j * 1.8 + age * 0.04 * (j + 1),
                        j == 0 ? dust : smoke, 0.55f * f * k, d.time * 0.02f * (j + 1), 64);
            }
            for (int j = 0; j < 3; j++) {
                double y = 4 + j * 7 + age * 0.12 * (1 + j * 0.4);
                double r = crater * (0.45 + 0.2 * j) + age * 0.04;
                d.sphere(FxLayer.SMOKE, pos.add(0, y, 0), r, false, smoke, 0.3f * f * Fx.clamp01((age - 6) / 12.0) * k, d.time * 0.01f * (j + 1), 32);
            }
        }
        // Embers flung out on arcs.
        int embers = Math.round(30 * d.detail);
        for (int i = 0; i < embers; i++) {
            float life = 30 + 30 * (float) Fx.unit(seed, i, 33);
            float at = age - 2 * (float) Fx.unit(seed, i, 34);
            if (at < 0 || at > life) continue;
            double angle = Fx.unit(seed, i, 31) * Math.PI * 2, speed = 0.4 + 0.9 * Fx.unit(seed, i, 32), up = 0.6 + 1.0 * Fx.unit(seed, i, 35);
            Vec3 dir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 p0 = pos.add(dir.scale(speed * Math.max(0, at - 1.5))).add(0, up * Math.max(0, at - 1.5) - 0.04 * Math.pow(Math.max(0, at - 1.5), 2), 0);
            Vec3 p1 = pos.add(dir.scale(speed * at)).add(0, up * at - 0.04 * at * at, 0);
            if (p1.y < pos.y - 1) continue;
            d.beam(FxLayer.ARC, p0, p1, 0.12, ember, Fx.fade(at / life) * k, 0, 1);
        }
        // The molten crater and shaft, glowing long after.
        float glow = Fx.fade(t) * Fx.clamp01((age - 4) / 10.0);
        d.ground(FxLayer.DISC, pos, crater + 1.5, 0.15, molten, 0.6f * glow * k, d.time * 0.01f, false);
        d.billboard(FxLayer.DISC, floor.add(0, 1, 0), beamR * 4, molten, 0.7f * glow * k, 0);
        d.beam(FxLayer.BAND, pos, floor, beamR * 2.6, molten, 0.3f * glow * k, 0, 6);
        if (age < 100) {
            Vec3 toCam = d.camera().subtract(pos);
            if (toCam.lengthSqr() > 1e-4) {
                Vec3 normal = toCam.normalize(), right = across(normal);
                GemFxPainters.warp(d, accents, pos.add(0, crater * 0.6, 0), right, normal, crater * 1.4, crater, 0.45f * Fx.fade(age / 100) * view * k);
            }
        }
    }
}
