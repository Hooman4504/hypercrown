package com.hooman.hypercrown.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Backblast's charge: a thruster rig hanging just behind the wearer's back, turned with their look (round the torso, so it
 * always sits opposite where they will fly), seen by everyone near. From the outside in:
 * <ul>
 *   <li>a frame of eight armour plates that light one by one, dark red to orange, as the charge builds;</li>
 *   <li>a notched intake ring inside it, turning the other way and spinning up;</li>
 *   <li>a few embers spiralling in from beyond the frame, each with a trail, faster as it charges;</li>
 *   <li>a core that goes from a red glow to white-hot, with flame tongues licking back out of the nozzle and heat haze
 *   and a few wisps of smoke trailing off;</li>
 *   <li>full: the plates lock and flare white once, a pressure ring snaps out, and the whole rig throbs until it is let go.</li>
 * </ul>
 * {@code extra}: 3, the wearer's entity id, the ticks to a full charge. The server ends it when the key is let go.
 */
final class RubyChargePainters {
    private RubyChargePainters() {}

    private static final float[] DARK = Fx.rgb(0.35, 0.05, 0.03), RED = Fx.rgb(0.95, 0.18, 0.06), ORANGE = Fx.rgb(1.0, 0.45, 0.1),
            HOT = Fx.rgb(1.0, 0.78, 0.42), WHITE_HOT = Fx.rgb(1.0, 0.95, 0.85), SMOKE = Fx.rgb(0.3, 0.27, 0.26);
    /** How far behind the torso the rig hangs, and how big its frame is. */
    private static final double BACK = 0.62, FRAME = 0.62;
    private static final int PLATES = 8;

    static void charge(FxDraw d, FxEffect e, float age, float k) {
        Minecraft mc = Minecraft.getInstance();
        Entity who = mc.level == null ? null : mc.level.getEntity(Math.round(e.extra(1, -1)));
        if (who == null || !who.isAlive()) return;
        float partial = d.time - (float) Math.floor(d.time);
        float full = Math.max(1, e.extra(2, 20));
        float c = Fx.clamp01(age / full);
        boolean done = c >= 1;
        float sinceFull = age - full;
        // Torso, then back along the look: the rig turns round the torso as the wearer looks about.
        Vec3 look = who.getViewVector(partial).normalize();
        Vec3 torso = who.getPosition(partial).add(0, who.getBbHeight() * (who.isCrouching() ? 0.5 : 0.62), 0);
        Vec3 o = torso.subtract(look.scale(BACK));
        Vec3 ref = Math.abs(look.y) > 0.94 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 a = look.cross(ref).normalize(), b = a.cross(look).normalize();
        Vec3 back = look.scale(-1);
        float in = Fx.clamp01(age / 3) * k;
        float throb = done ? 0.75f + 0.25f * (float) Math.sin(d.time * 0.9) : 1;
        // Seen from in front of the wearer it would cover them: thin it when the camera is on the near side of the plane.
        double side = d.camera().subtract(o).dot(back);
        float facing = side > 0 ? 1f : 0.55f;
        in *= facing;

        // The frame: eight plates on a turning frame, each lighting as the charge passes it.
        double spin = 0.02 * Math.min(age, full); // turns while charging, coming to rest (not snapping back) when full
        float flare = done && sinceFull < 5 ? 1 - sinceFull / 5 : 0;
        for (int i = 0; i < PLATES; i++) {
            float lit = Fx.clamp01(c * PLATES - i);
            float[] col = flare > 0 ? Fx.mix(ORANGE, WHITE_HOT, flare) : lit >= 1 ? (done ? Fx.mix(ORANGE, HOT, 1 - throb) : ORANGE) : Fx.mix(DARK, RED, lit);
            double from = spin + Math.PI * 2 * i / PLATES + 0.09, span = Math.PI * 2 / PLATES - 0.18;
            // Solid plates (they read in daylight), with a glow over the lit ones.
            arc(d, FxLayer.SMOKE, o, a, b, FRAME * 0.84, FRAME, from, span, col, 0.92f * in, 6);
            if (lit > 0) arc(d, FxLayer.BAND, o, a, b, FRAME * 0.78, FRAME * 1.06, from, span, col, 0.7f * lit * in * throb, 6);
            // A small fin on each plate, pointing back: the nozzle's edge.
            double mid = from + span / 2;
            Vec3 at = o.add(a.scale(Math.cos(mid) * FRAME)).add(b.scale(Math.sin(mid) * FRAME));
            d.beam(FxLayer.SMOKE, at, at.add(back.scale(0.12 + 0.1 * lit)), 0.07, lit > 0.5 ? col : DARK, 0.85f * in, 0, 1);
        }

        // The intake ring: notched, turning the other way, spinning up with the charge.
        // (Turned by how far it has spun so far, not the clock times today's speed, or it would jump as it spins up.)
        double intake = -spun(age, full, 0.04, 0.22);
        int notches = 12;
        for (int i = 0; i < notches; i++) {
            double from = intake + Math.PI * 2 * i / notches;
            arc(d, FxLayer.BAND, o.add(back.scale(0.03)), a, b, FRAME * 0.5, FRAME * 0.62, from, Math.PI * 2 / notches * 0.55,
                    Fx.mix(RED, HOT, c), (0.35f + 0.5f * c) * in, 3);
        }
        hoop(d, FxLayer.SMOKE, o.add(back.scale(0.02)), a, b, FRAME * 0.44, FRAME * 0.48, DARK, 0.8f * in);

        // A few embers drawn in on spirals from beyond the frame, each trailing a streak along the path it came. Each
        // ember has its own pace, and every trip in starts somewhere new, on a spiral of its own, so no pattern repeats.
        int embers = 6;
        double travelled = spun(age, full, 0.035, 0.07);
        for (int i = 0; i < embers; i++) {
            double start = (Fx.unit(e.seed, i, 3) + i / (double) embers) * 0.5;
            double run = travelled * (0.8 + 0.45 * Fx.unit(e.seed, i, 5)) + start;
            long trip = (long) Math.floor(run) * 131 + i * 7919L;
            float phase = (float) (run - Math.floor(run));
            float alpha = Fx.window(phase, 0.12, 0.88) * (0.45f + 0.55f * c) * in;
            if (alpha <= 0.01f) continue;
            double turn = Fx.unit(e.seed, (int) trip, 4) * Math.PI * 2;
            double sweep = 2.2 + 2.2 * Fx.unit(e.seed, (int) trip, 6), far = 1.55 + 0.6 * Fx.unit(e.seed, (int) trip, 8);
            Vec3 head = ember(o, a, b, back, turn, sweep, far, phase);
            float[] col = phase > 0.6 ? HOT : ORANGE;
            int steps = 7;
            Vec3 prev = head;
            for (int j = 1; j <= steps; j++) {
                float behind = phase - j * 0.022f;
                if (behind < 0) break;
                Vec3 p = ember(o, a, b, back, turn, sweep, far, behind);
                float f = 1 - (j - 1) / (float) steps;
                d.beam(FxLayer.BAND, prev, p, (0.07 + 0.03 * c) * f, col, 0.75f * alpha * f, 0, 1);
                prev = p;
            }
            d.billboard(FxLayer.DISC, head, 0.09 + 0.05 * c, Fx.mix(col, WHITE_HOT, 0.4f), alpha * d.flash, (float) i);
        }

        // The core: a red glow going white-hot.
        float flicker = 0.85f + 0.15f * (float) Math.sin(d.time * 1.7 + e.seed % 7);
        d.billboard(FxLayer.DISC, o, (0.12 + 0.2 * c) * flicker * (1 + 0.6 * flare), Fx.mix(RED, WHITE_HOT, c), (0.5f + 0.3f * c) * in * d.flash, d.time * 0.1f);
        d.billboard(FxLayer.DISC, o.add(back.scale(0.1)), (0.4 + 0.4 * c) * throb, ORANGE, (0.12f + 0.18f * c) * in * d.flash, 0.4f);

        // Flame tongues licking back out of the nozzle, longer as it charges.
        int tongues = 7;
        for (int i = 0; i < tongues; i++) {
            double ang = Math.PI * 2 * i / tongues + d.time * 0.13;
            double lick = (0.12 + 0.4 * c) * (0.6 + 0.4 * Math.sin(d.time * 0.8 + i * 2.3)) * (done ? 0.9 + 0.3 * throb : 1);
            Vec3 root = o.add(a.scale(Math.cos(ang) * FRAME * 0.22)).add(b.scale(Math.sin(ang) * FRAME * 0.22));
            Vec3 tip = root.add(back.scale(lick)).add(a.scale(Math.cos(ang) * lick * 0.25)).add(b.scale(Math.sin(ang) * lick * 0.25));
            d.beam(FxLayer.BAND, root, tip, 0.1 + 0.04 * c, i % 2 == 0 ? RED : ORANGE, (0.2f + 0.35f * c) * in, d.time * 0.3f + i, d.time * 0.3f + i + 1);
        }

        // Heat haze and smoke trailing off behind.
        int wisps = d.segments(4);
        for (int i = 0; i < wisps; i++) {
            float phase = (d.time * 0.04f + i / (float) wisps) % 1f;
            Vec3 p = o.add(back.scale(0.2 + 0.9 * phase)).add(0, 0.35 * phase, 0)
                    .add(a.scale((Fx.unit(e.seed, i, 7) - 0.5) * 0.3 * phase));
            d.sphere(FxLayer.SMOKE, p, 0.08 + 0.16 * phase, false, SMOKE, 0.35f * c * Fx.window(phase, 0.1, 0.6) * in, d.time * 0.02f + i, 10);
        }

        // Full: a pressure ring snaps out once, and the frame keeps a hot rim.
        if (done) {
            if (sinceFull < 8) {
                double r = FRAME * (1 + 0.9 * Fx.easeOut(sinceFull / 8));
                d.hoop(FxLayer.BAND, o, a, b, r * 0.9, r, HOT, 0.8f * Fx.fade(sinceFull / 8) * in, d.time * 0.2f, 40);
            }
            d.hoop(FxLayer.BAND, o, a, b, FRAME * 1.04, FRAME * 1.12, ORANGE, 0.45f * throb * in, d.time * 0.1f, 40);
        }
    }

    /**
     * How far something has gone by {@code age} at a rate of {@code base} plus {@code more} times the charge (which rises over
     * {@code full} ticks, then stays): the sum of the speed so far, so it moves smoothly as the speed rises.
     */
    private static double spun(float age, float full, double base, double more) {
        double ramp = Math.min(age, full);
        return base * age + more * (ramp * ramp / (2 * full) + Math.max(0, age - full));
    }

    /**
     * Where an ember is on its spiral in, {@code phase} 0 (far out) to 1 (at the core): starting {@code far} frames out at
     * angle {@code turn}, and going {@code sweep} radians round on the way in.
     */
    private static Vec3 ember(Vec3 o, Vec3 a, Vec3 b, Vec3 back, double turn, double sweep, double far, float phase) {
        double r = FRAME * (far - (far - 0.15) * Fx.easeIn(phase));
        double ang = turn + phase * sweep;
        return o.add(a.scale(Math.cos(ang) * r)).add(b.scale(Math.sin(ang) * r)).add(back.scale(0.25 * (1 - phase)));
    }

    /** Part of an annulus in the plane of {@code a} and {@code b}, from angle {@code from} round {@code span}. */
    static void arc(FxDraw d, FxLayer layer, Vec3 c, Vec3 a, Vec3 b, double inner, double outer, double from, double span,
                    float[] color, float alpha, int pieces) {
        for (int i = 0; i < pieces; i++) {
            double a0 = from + span * i / pieces, a1 = from + span * (i + 1) / pieces;
            Vec3 u0 = a.scale(Math.cos(a0)).add(b.scale(Math.sin(a0))), u1 = a.scale(Math.cos(a1)).add(b.scale(Math.sin(a1)));
            d.quad(layer, c.add(u0.scale(inner)), c.add(u1.scale(inner)), c.add(u1.scale(outer)), c.add(u0.scale(outer)), color, alpha, 1);
        }
    }

    private static void hoop(FxDraw d, FxLayer layer, Vec3 c, Vec3 a, Vec3 b, double inner, double outer, float[] color, float alpha) {
        arc(d, layer, c, a, b, inner, outer, 0, Math.PI * 2, color, alpha, 32);
    }
}
