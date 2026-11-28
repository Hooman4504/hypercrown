package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.ability.Reap;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * REAP's portals and chains ({@link Reap}). Each portal is a hole of pure black with a dark, jagged edge, lying flat on
 * the ground where it opened on the ground, else facing what its chain holds. Each chain is made of real chain links
 * (the game's own chain model, unlit, so it reads black): it shoots out to its hold and wraps it, then much more chain
 * spews out of the portal and piles up in the air between them, floating as if there were no gravity and slowly
 * settling; when it is reeled in, all that slack is yanked out at once, the chain snaps taut, and then it snaps: pieces
 * fly off and fall, and what is left is drawn back into the portal, which closes.
 */
final class ReapFxPainters {
    private ReapFxPainters() {}

    private static final BlockState CHAIN = Blocks.CHAIN.defaultBlockState();
    /** How the chains are lit: barely at all, so their links read near black. */
    private static final int DARK = LightTexture.pack(1, 2);
    private static final float[] BLACK = Fx.rgb(0.0, 0.0, 0.0), EDGE = Fx.rgb(0.07, 0.0, 0.11);
    /** How long one link model is laid along the chain, and how wide. */
    private static final double LINK = 0.48;
    private static final float WIDTH = 1.25f;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    // ------------------------------------------------------------------ the binding

    static void reap(FxDraw d, FxEffect e, Vec3 pos, float age, float k) {
        int chains = Math.round((float) e.aux.z);
        if (e.extra == null || chains <= 0) return;
        boolean limbs = chains > 1;
        for (int i = 0; i < chains; i++) {
            int at = CrownVisuals.HEADER + i * Reap.CHAIN_FLOATS;
            if (e.extra.length < at + Reap.CHAIN_FLOATS) break;
            Vec3 portal = pos.add(e.extra[at], e.extra[at + 1], e.extra[at + 2]);
            Vec3 hold = pos.add(e.extra[at + 3], e.extra[at + 4], e.extra[at + 5]);
            boolean flat = e.extra[at + 6] > 0.5f;
            float since = age - (limbs && i >= 2 ? CrownTuning.REAP_ARMS_AT : 0);
            if (since < 0) continue;
            Vec3 facing = flat ? UP : hold.subtract(portal).normalize();
            float open = Fx.easeOut(since / 4) * Fx.fade((age - CrownTuning.REAP_SNAP_AT - 8) / 8);
            portal(d, portal, facing, (limbs && i < 2 ? 0.38 : 0.5) * open, e.seed + i * 131L, k);
            chain(d, portal, facing, hold, since, age, e.seed + i * 7919L, k);
        }
    }

    /** A portal: pure black inside, its edge dark and jagged, the jags slowly creeping. */
    static void portal(FxDraw d, Vec3 c, Vec3 facing, double r, long seed, float k) {
        if (r <= 0.01) return;
        FxDraw.Frame f = FxDraw.Frame.tiltedTo(facing);
        int n = 34;
        Vec3[] edge = new Vec3[n], hole = new Vec3[n];
        for (int i = 0; i < n; i++) {
            double angle = Math.PI * 2 * i / n;
            double jag = Fx.unit(seed, i, 7) * 0.4 + (i % 2 == 0 ? 0.22 : 0) + 0.1 * Math.sin(d.time * 0.12 + i * 1.9);
            double cos = Math.cos(angle), sin = Math.sin(angle);
            edge[i] = f.at(c, cos * r * (1.05 + jag * 0.55), 0.004, sin * r * (1.05 + jag * 0.55));
            hole[i] = f.at(c, cos * r * (0.86 + jag * 0.18), 0.008, sin * r * (0.86 + jag * 0.18));
        }
        d.flatPolygon(f.at(c, 0, 0.004, 0), edge, EDGE, 0.96f * k);
        d.flatPolygon(f.at(c, 0, 0.008, 0), hole, BLACK, k);
    }

    /**
     * Where a point of the chain is, {@code s} from the portal (0) to its hold (1): the straight line between them, plus
     * the slack piled up in the air: coils about the line, heaped toward the portal and out from its face.
     */
    private static Vec3 along(Vec3 portal, Vec3 span, Vec3 side, Vec3 lift, Vec3 face, double s, double coil, double turns,
                              double heap, double drift, double phase, double poured) {
        // The slack is only as far out as the chain has poured (from the portal on), and its coils flow outward.
        double envelope = Math.sin(Math.PI * s) * (1.3 - 0.6 * s) * Fx.clamp01((poured - s) / 0.25);
        double angle = Math.PI * 2 * turns * s - drift + phase;
        Vec3 p = portal.add(span.scale(s));
        p = p.add(side.scale(Math.cos(angle) * coil * envelope)).add(lift.scale(Math.sin(angle) * coil * envelope));
        p = p.add(lift.scale(Math.sin(Math.PI * 3 * s - drift * 0.7 + phase * 1.3) * coil * 0.35 * envelope));
        return p.add(face.scale(heap * Math.sin(Math.PI * Math.min(1, s * 1.6)) * Fx.clamp01((poured - s) / 0.25)));
    }

    /** One chain from its portal to its hold, {@code since} ticks after its portal opened. */
    private static void chain(FxDraw d, Vec3 portal, Vec3 face, Vec3 hold, float since, float age, long seed, float k) {
        int snap = CrownTuning.REAP_SNAP_AT, reel = CrownTuning.REAP_REEL_AT;
        Vec3 span = hold.subtract(portal);
        double length = span.length();
        if (length < 0.05) return;
        Vec3 dir = span.scale(1 / length);
        Vec3 side = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : UP).normalize(), lift = side.cross(dir).normalize();
        double phase = Fx.unit(seed, 0, 51) * Math.PI * 2;
        if (age >= snap) {
            snapped(d, portal, span, dir, age - snap, seed);
            return;
        }
        // Slack spews out of the portal from a few ticks in, reaching further out along the chain as more comes; it floats,
        // its drifting dying away. On the reel it is drawn in slowly at first, faster and faster right up to the snap.
        double spool = Fx.easeOut(Fx.clamp01((since - 4) / 26.0));
        double poured = Fx.clamp01((since - 4) / 16.0) * 1.3;
        double reeled = Fx.clamp01((age - reel) / (double) (snap - reel));
        double slack = spool * (1 - reeled * reeled * reeled);
        double settle = 1 - Math.exp(-0.06 * Math.max(0, since - 4));
        double drift = 3.2 * settle + 0.12 * Math.sin(d.time * 0.07 + phase) * (1 - settle * 0.7);
        double extra = slack * (5 + 2.5 * length);             // how much more chain than the straight line
        double turns = 1.5 + 3.5 * slack;
        double coil = Math.max(0.7 * slack, Math.min(2.2, extra / (turns * 2.6)));
        double heap = slack * (0.9 + 0.3 * length);
        // A chain rising straight out of its portal (under the feet) heaps out to one side, not up into what it holds.
        Vec3 heapDir = Math.abs(dir.dot(face)) > 0.7 ? side : face;
        // On the reel, a shudder down its length as it goes taut.
        Vec3 shake = reeled > 0.6 && reeled < 1 ? side.scale(Math.sin(d.time * 3.1 + phase) * 0.08 * reeled) : Vec3.ZERO;
        double reach = Fx.easeOut(since / 4);
        List<Vec3> points = new ArrayList<>();
        int samples = 140;
        for (int j = 0; j <= samples; j++) {
            double s = reach * j / samples;
            points.add(along(portal, span, side, lift, heapDir, s, coil, turns, heap, drift, phase, poured).add(shake.scale(Math.sin(Math.PI * s))));
        }
        links(d, points, seed);
        if (reach >= 0.99) wrap(d, hold, dir, d.time * 0.05f);
    }

    /** Chain links laid one after another along a path. */
    private static void links(FxDraw d, List<Vec3> path, long seed) {
        Vec3 start = path.get(0);
        double carried = 0;
        int link = 0;
        for (int j = 1; j < path.size(); j++) {
            Vec3 a = path.get(j - 1), b = path.get(j);
            double step = a.distanceTo(b);
            carried += step;
            if (carried < LINK && j < path.size() - 1) continue;
            if (start.distanceToSqr(b) > 1e-4) d.blockAlong(CHAIN, start, b, WIDTH, (link % 2) * 0.7854f, DARK);
            start = b;
            carried = 0;
            link++;
        }
    }

    /** The chain wrapped once round what it holds. */
    private static void wrap(FxDraw d, Vec3 hold, Vec3 dir, float turn) {
        FxDraw.Frame f = FxDraw.Frame.tiltedTo(dir);
        int n = 7;
        double r = 0.24;
        Vec3 previous = null;
        for (int i = 0; i <= n; i++) {
            double angle = Math.PI * 2 * i / n + turn;
            Vec3 p = f.at(hold, Math.cos(angle) * r, 0, Math.sin(angle) * r);
            if (previous != null) d.blockAlong(CHAIN, previous, p, WIDTH * 0.9f, (i % 2) * 0.7854f, DARK);
            previous = p;
        }
    }

    /** Snapped: what is left at the portal is drawn back into it; the rest breaks into pieces that fly off and fall. */
    private static void snapped(FxDraw d, Vec3 portal, Vec3 span, Vec3 dir, float after, long seed) {
        Vec3 end = portal.add(span.scale(0.5 * (1 - Fx.easeIn(after / 7.0))));
        if (end.distanceTo(portal) > 0.05) {
            List<Vec3> stub = new ArrayList<>();
            for (int j = 0; j <= 12; j++) stub.add(portal.lerp(end, j / 12.0));
            links(d, stub, seed);
        }
        float shrink = Fx.fade(after / 16f);
        if (shrink <= 0) return;
        for (int j = 0; j < 6; j++) {
            Vec3 from = portal.add(span.scale(0.5 + 0.5 * j / 6.0));
            Vec3 fly = new Vec3(Fx.unit(seed, j, 52) - 0.5, Fx.unit(seed, j, 53) * 0.7, Fx.unit(seed, j, 54) - 0.5).normalize().add(dir.scale(0.5));
            Vec3 at = from.add(fly.scale(after * 0.14)).add(0, -0.012 * after * after, 0);
            double spin = (Fx.unit(seed, j, 55) - 0.5) * 0.5 * after;
            Vec3 axis = dir.add(new Vec3(Math.cos(spin), Math.sin(spin), Math.sin(spin * 0.7))).normalize();
            Vec3 a = at.subtract(axis.scale(LINK)), b = at.add(axis.scale(LINK));
            d.blockAlong(CHAIN, a, at, WIDTH * shrink, 0, DARK);
            d.blockAlong(CHAIN, at, b, WIDTH * shrink, 0.7854f, DARK);
        }
    }

    // ------------------------------------------------------------------ a miss

    /** A miss: out of a small portal beside the wearer a chain lashes out along their aim, at nothing, and is pulled back. */
    static void miss(FxDraw d, FxEffect e, Vec3 pos, float age, float k) {
        if (e.extra == null || e.extra.length < CrownVisuals.HEADER + 6) return;
        int at = CrownVisuals.HEADER;
        Vec3 portal = pos.add(e.extra[at], e.extra[at + 1], e.extra[at + 2]);
        Vec3 end = pos.add(e.extra[at + 3], e.extra[at + 4], e.extra[at + 5]);
        Vec3 span = end.subtract(portal);
        double length = span.length();
        if (length < 0.1) return;
        Vec3 dir = span.scale(1 / length);
        float open = Fx.easeOut(age / 3) * Fx.fade((age - 16) / 5);
        portal(d, portal, dir, 0.34 * open, e.seed, k);
        // Out in five ticks, a moment at full stretch, back in eight.
        double reach = age < 5 ? Fx.easeOut(age / 5.0) : age < 8 ? 1 : 1 - Fx.easeIn((age - 8) / 8.0);
        if (reach <= 0.01) return;
        Vec3 side = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : UP).normalize();
        List<Vec3> path = new ArrayList<>();
        int samples = Math.max(8, (int) (length * reach * 3));
        for (int j = 0; j <= samples; j++) {
            double s = reach * j / samples;
            double whip = Math.sin(Math.PI * 2.5 * s - age * 0.9) * 0.25 * Math.sin(Math.PI * s / Math.max(0.01, reach));
            path.add(portal.add(span.scale(s)).add(side.scale(whip)));
        }
        links(d, path, e.seed);
    }
}
