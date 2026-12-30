package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.ability.Overdrive;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.CatastropheGem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What the Thunder Diamond's moves look like in the world: Lightning Rush, Speedblitz and Overdrive, with its overcharged shot. */
final class ThunderFx {
    private ThunderFx() {}

    static final float[] BLUE = Fx.defaultColor(CatastropheGem.THUNDER_DIAMOND);
    private static final float[] PALE = Fx.mix(BLUE, Fx.WHITE, 0.55), HOT = Fx.mix(BLUE, Fx.WHITE, 0.82), DEEP = Fx.rgb(0.10, 0.32, 1.0),
            INDIGO = Fx.rgb(0.22, 0.12, 0.95);
    /** The afterimages' colours: as the gem's aura leaves them, and a paler one as they strike. */
    private static final int GHOST = 0x52C7FF, GHOST_BRIGHT = 0xA8E8FF;

    private static AbstractClientPlayer player(FxEffect e) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getEntity(ThunderClient.wearer(e)) instanceof AbstractClientPlayer p ? p : null;
    }

    private static float partial(FxDraw d) { return d.time - (float) Math.floor(d.time); }

    /** Where the target of an effect is now (its feet), or where it was, if it is gone. */
    static Vec3 target(FxEffect e, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Entity target = mc.level == null ? null : mc.level.getEntity(Math.round(e.extra(CrownVisuals.HEADER + 1, -1)));
        return target == null ? e.position(mc.level == null ? 0 : mc.level.getGameTime(), 0) : target.getPosition(partial);
    }

    private static double tall(FxEffect e) {
        Minecraft mc = Minecraft.getInstance();
        Entity target = mc.level == null ? null : mc.level.getEntity(Math.round(e.extra(CrownVisuals.HEADER + 1, -1)));
        return target == null ? 1.8 : target.getBbHeight();
    }

    /** 0 at the viewer's eyes, 1 from {@code range} blocks off. */
    private static float clear(FxDraw d, Vec3 p, double range) { return Fx.clamp01(d.camera().distanceTo(p) / range); }

    private static float smooth(double t) {
        float c = Fx.clamp01(t);
        return c * c * (3 - 2 * c);
    }

    private static Vec3[] basis(Vec3 axis) {
        Vec3 right = axis.cross(Math.abs(axis.y) > 0.94 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        return new Vec3[]{right, right.cross(axis).normalize()};
    }

    private static Vec3 round(Vec3 c, Vec3[] across, double angle, double r) {
        return c.add(across[0].scale(Math.cos(angle) * r)).add(across[1].scale(Math.sin(angle) * r));
    }

    private static Vec3 any(long seed, int i) {
        Vec3 v = new Vec3(Fx.unit(seed, i, 21) - 0.5, Fx.unit(seed, i, 22) - 0.5, Fx.unit(seed, i, 23) - 0.5);
        return v.lengthSqr() < 1e-4 ? new Vec3(0, 1, 0) : v.normalize();
    }

    // ------------------------------------------------------------------ Lightning Rush

    /** A dash: thick lightning along the way they went, afterimages of them running strung out along it, a burst at each end. */
    static void rush(FxDraw d, FxEffect e, Vec3 from, float age, float t, float k, GemFxPainters.Accents accents) {
        Vec3 span = e.aux, to = from.add(span);
        double length = span.length();
        if (length < 0.1) return;
        Vec3 axis = span.scale(1 / length);
        Vec3[] across = basis(axis);
        float burn = Fx.fade(t / 0.75f), strike = Fx.fade(t / 0.22f);
        long flicker = e.seed + (long) (age / 1.5f) * 31;
        // It is pulled in after them: the near end goes first.
        Vec3 tail = from.add(span.scale(0.85 * smooth(t * 1.1 - 0.1)));
        float own = 0.25f + 0.75f * clear(d, to, 6);
        d.beam(FxLayer.BAND, tail, to, 2.6 * (0.4 + 0.6 * burn), DEEP, 0.6f * burn * k * own, d.time * 0.5f, d.time * 0.5f + (float) length * 0.2f);
        d.beam(FxLayer.ARC, tail, to, 0.5 + 0.7 * strike, HOT, burn * k * own, d.time, d.time + (float) length * 0.4f);
        for (int i = 0; i < 4; i++) {
            Vec3 a = round(tail, across, i * 1.57 + age, 0.55), b = round(to, across, i * 1.57 + age + 2, 0.35);
            d.lightning(a, b, flicker + i, i == 0 ? 0.26 : 0.13, i % 2 == 0 ? HOT : BLUE, burn * k * own, 16);
        }
        // Bolts thrown off to the sides and the ground.
        for (int i = 0; i < 7; i++) {
            Vec3 at = tail.lerp(to, Fx.unit(flicker, i, 1));
            d.lightning(at, round(at, across, Fx.unit(flicker, i, 2) * Math.PI * 2, 1 + 2 * Fx.unit(flicker, i, 3)), flicker + 50 + i, 0.08, PALE,
                    0.9f * burn * k * clear(d, at, 4), 6);
        }
        for (int i = 0; i < 2; i++) {
            Vec3 c = i == 0 ? from : to;
            double r = 0.6 + 2.4 * Fx.easeOut(t);
            d.hoop(FxLayer.BAND, c, across[0], across[1], r * 0.8, r, i == 0 ? BLUE : PALE, 0.85f * Fx.fade(t) * k * clear(d, c, 5), d.time * 0.1f, 36);
            d.billboard(FxLayer.DISC, c, 1.6 * strike, HOT, strike * k * d.flash * clear(d, c, 6), i);
        }
        AbstractClientPlayer who = player(e);
        if (who != null) {
            float yaw = e.extra(CrownVisuals.HEADER + 3, 0);
            for (int i = 0; i < 4; i++) {
                float at = (i + 0.4f) / 4;
                Vec3 feet = from.add(span.scale(at)).subtract(0, who.getBbHeight() * 0.55, 0);
                Afterimages.draw(d, who, feet, Afterimages.Pose.running(yaw, i * 1.6f), GHOST,
                        0.8f * k * Fx.fade((t - 0.12 * i) / 0.62) * clear(d, feet.add(0, 1, 0), 3));
            }
        }
        accents.flash(0.1f * strike * (float) Math.max(0, 1 - d.camera().distanceTo(to) / 30), PALE);
    }

    // ------------------------------------------------------------------ Speedblitz

    /** Switched on: sparks crackling over the wearer, and a thin ring of light racing round their feet. */
    static void blitz(FxDraw d, FxEffect e, float age, float k) {
        AbstractClientPlayer who = player(e);
        if (who == null || ThunderClient.hidden(who) || who.isInvisible()) return;
        Vec3 feet = who.getPosition(partial(d));
        float seen = 0.1f + 0.9f * clear(d, feet.add(0, 1.2, 0), 2.5), fade = Fx.window(age / e.duration, 0.03, 0.95) * k;
        long flicker = e.seed + (long) (age / 2) * 17;
        for (int i = 0; i < 4; i++) {
            if (Fx.unit(flicker, i, 9) > 0.6) continue;
            double a = Fx.unit(flicker, i, 1) * Math.PI * 2, b = a + 0.8 + Fx.unit(flicker, i, 2);
            Vec3 p = feet.add(Math.cos(a) * 0.5, 0.2 + 1.6 * Fx.unit(flicker, i, 3), Math.sin(a) * 0.5);
            Vec3 q = feet.add(Math.cos(b) * 0.65, 0.2 + 1.6 * Fx.unit(flicker, i, 4), Math.sin(b) * 0.65);
            d.lightning(p, q, flicker + i, 0.06, i % 2 == 0 ? HOT : BLUE, 0.9f * seen * fade, 6);
        }
        for (int i = 0; i < 2; i++) {
            double turn = age * 0.55 + i * Math.PI;
            Vec3 last = null;
            for (int j = 0; j < 9; j++) {
                Vec3 p = feet.add(Math.cos(turn - j * 0.2) * 0.85, 0.08, Math.sin(turn - j * 0.2) * 0.85);
                if (last != null) d.beam(FxLayer.ARC, last, p, 0.12 * (1 - j / 9.0) + 0.02, PALE, (1 - j / 9f) * fade, 0, 1);
                last = p;
            }
        }
    }

    /** Afterimages about the target, each stepping in, striking once as its turn comes, and gone. */
    static void echo(FxDraw d, FxEffect e, float age, float k) {
        AbstractClientPlayer who = player(e);
        if (who == null) return;
        Vec3 feet = target(e, partial(d));
        double tall = tall(e);
        // On the far side of the target from the wearer, so none stands in their eyes.
        Vec3 away = feet.subtract(who.getPosition(partial(d)));
        double base = Math.atan2(away.z, away.x);
        int count = Math.round(e.extra(CrownVisuals.HEADER + 2, 1));
        for (int i = 0; i < count; i++) {
            float at = age - (CrownTuning.ECHO_FIRST + i * CrownTuning.ECHO_EVERY);
            if (at < -5 || at > 9) continue;
            double angle = base + (i % 2 == 0 ? 1 : -1) * (0.35 + 1.5 * Fx.unit(e.seed, i, 1));
            double r = 1.15 + (e.radius - 1.15) * (1 - Fx.easeOut((at + 5) / 5));
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), p = feet.add(out.scale(r + 0.35 * Fx.easeIn(at / 9)));
            float strength = Fx.clamp01((at + 5) / 2) * Fx.fade((at - 2) / 7) * k;
            Afterimages.draw(d, who, p, Afterimages.Pose.striking(Afterimages.facing(out.scale(-1)), Fx.clamp01((at + 3) / 7)), at < 1.5 ? GHOST_BRIGHT : GHOST, strength);
            if (at >= 0) slash(d, feet.add(0, tall * 0.55, 0), out, e.seed + i * 77L, at / 7, 1.2, k);
        }
    }

    /** One cut across a point: a bright curved stroke in a tilted plane, and sparks. */
    private static void slash(FxDraw d, Vec3 c, Vec3 out, long seed, float t, double size, float k) {
        if (t >= 1) return;
        double lean = (Fx.unit(seed, 1, 1) - 0.5) * 2.6;
        Vec3 side = out.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 along = side.scale(Math.cos(lean)).add(0, Math.sin(lean), 0);
        float alpha = Fx.fade(t) * k * (0.3f + 0.7f * clear(d, c, 3));
        double sweep = Fx.easeOut(t * 2.2);
        Vec3 last = null;
        int parts = 10;
        for (int j = 0; j <= parts; j++) {
            double u = (j / (double) parts) * 2 - 1;
            if ((u + 1) / 2 > sweep) break;
            Vec3 p = c.add(along.scale(u * size)).add(out.scale(0.45 * (1 - u * u)));
            if (last != null) d.beam(FxLayer.ARC, last, p, 0.3 * (1 - u * u) + 0.04, HOT, alpha, 0, 1);
            last = p;
        }
        for (int j = 0; j < 4; j++) {
            Vec3 dir = any(seed, j);
            d.beam(FxLayer.ARC, c.add(dir.scale(0.3 + 1.1 * t)), c.add(dir.scale(0.6 + 1.7 * t)), 0.07, PALE, alpha, 0, 1);
        }
        d.billboard(FxLayer.DISC, c, 0.9 * Fx.fade(t * 2), PALE, Fx.fade(t * 2) * k * d.flash * clear(d, c, 4), 0);
    }

    /** Where one of the six stands in the speedblitz: on its own side of the target, or across it, or on the way between. */
    private static Vec3 place(FxEffect e, Vec3 feet, int i, float age) {
        double angle = i * Math.PI / 3 + Fx.unit(e.seed, 0, 3) * 6 + age * 0.02;
        double side = 1;
        for (int zap = i; zap < CrownTuning.BLITZ_ZAPS; zap += 6) {
            double at = (age - CrownTuning.BLITZ_GATHER - zap * CrownTuning.BLITZ_ZAP_EVERY + 1.2) / 2.6;
            side *= 1 - 2 * smooth(at);
        }
        double close = age > CrownTuning.BLITZ_FINISH_AT - 5 ? 1 - 0.75 * Fx.easeIn((age - CrownTuning.BLITZ_FINISH_AT + 5) / 5) : 1;
        double r = e.radius * side * close * Fx.easeOut((age + 1) / 5);
        return feet.add(Math.cos(angle) * r, 0, Math.sin(angle) * r);
    }

    /** The speedblitz: six afterimages about the target, zapping across it one after another, then all of them at once. */
    static void finish(FxDraw d, FxEffect e, float age, float k, GemFxPainters.Accents accents) {
        Vec3 feet = target(e, partial(d));
        Vec3 c = feet.add(0, tall(e) * 0.55, 0);
        AbstractClientPlayer who = player(e);
        float last = age - CrownTuning.BLITZ_FINISH_AT;
        float near = (float) Math.max(0, 1 - d.camera().distanceTo(c) / 40);
        long flicker = e.seed + (long) (age / 1.5f) * 13;
        if (last < 3) {
            float gather = Fx.clamp01(age / 4) * Fx.fade(last / 3) * k;
            for (int i = 0; i < 6; i++) {
                Vec3 p = place(e, feet, i, age), before = place(e, feet, i, age - 1.1f);
                boolean racing = p.distanceTo(before) > 0.8;
                Vec3 in = feet.subtract(p).multiply(1, 0, 1);
                float yaw = Afterimages.facing(racing ? p.subtract(before) : in);
                float beat = ((age + i * 2) % 8) / 8f;
                float seen = 0.15f + 0.85f * clear(d, p.add(0, 1, 0), 2.5);
                if (who != null) {
                    Afterimages.draw(d, who, p, racing ? new Afterimages.Pose(yaw, 15, i, 1, 0.45f) : Afterimages.Pose.striking(yaw, last > -5 ? 0.35f : beat * 0.25f),
                            racing ? GHOST_BRIGHT : GHOST, gather * seen);
                    if (racing) Afterimages.draw(d, who, before, new Afterimages.Pose(yaw, 15, i, 1, 0.3f), GHOST, 0.5f * gather * seen);
                }
                if (racing) {
                    Vec3 a = place(e, feet, i, age - 2.6f).add(0, 1.05, 0), b = p.add(0, 1.05, 0);
                    Vec3 mid = a.lerp(b, 0.5);
                    d.taperedBeam(FxLayer.BAND, a, mid, 0.05, 1.1, DEEP, 0.7f * gather, d.time, d.time + 0.5f);
                    d.taperedBeam(FxLayer.BAND, mid, b, 1.1, 0.05, DEEP, 0.7f * gather, d.time + 0.5f, d.time + 1);
                    d.lightning(a, b, flicker + i, 0.24, HOT, gather, 12);
                    d.lightning(a, b, flicker + i + 40, 0.12, BLUE, gather, 10);
                }
            }
            // The cuts, each where its zap crossed, and the ring the six stand on.
            for (int zap = 0; zap < CrownTuning.BLITZ_ZAPS; zap++) {
                float since = age - CrownTuning.BLITZ_GATHER - zap * CrownTuning.BLITZ_ZAP_EVERY;
                if (since < 0 || since > 6) continue;
                double angle = (zap % 6) * Math.PI / 3 + Fx.unit(e.seed, 0, 3) * 6;
                slash(d, c.add(0, 0.5 * (Fx.unit(e.seed, zap, 4) - 0.5), 0), new Vec3(Math.cos(angle), 0, Math.sin(angle)), e.seed + zap * 131L, since / 6, 1.7, k);
            }
            for (int i = 0; i < 6; i++) {
                double a0 = i * Math.PI / 3 + age * 0.05, a1 = a0 + Math.PI / 3;
                d.lightning(feet.add(Math.cos(a0) * e.radius, 0.12, Math.sin(a0) * e.radius), feet.add(Math.cos(a1) * e.radius, 0.12, Math.sin(a1) * e.radius),
                        flicker + 90 + i, 0.09, BLUE, 0.8f * gather, 8);
            }
            d.ground(FxLayer.DISC, feet, e.radius * 1.3, 0.08, DEEP, 0.4f * gather, 0, false);
        }
        if (last < 0) return;
        // The last blow: lightning from the ground up through the target and into the sky, and rings bursting off it.
        float t = last / (e.duration - CrownTuning.BLITZ_FINISH_AT), burn = Fx.fade(t / 0.5f), strike = Fx.fade(t / 0.2f);
        Vec3 ground = feet.y > e.position(0, 0).y ? new Vec3(feet.x, e.position(0, 0).y, feet.z) : feet;
        for (int i = 0; i < 3; i++)
            d.lightning(ground, c.add((i - 1) * 1.5, 11, (i % 2) * 1.5), flicker + 200 + i, i == 0 ? 0.55 : 0.25, i == 0 ? HOT : BLUE, burn * k, 16);
        d.beam(FxLayer.BAND, ground, c.add(0, 12, 0), 3 * burn, DEEP, 0.6f * burn * k, d.time, d.time + 2);
        double open = Fx.easeOut(t);
        d.ring(FxLayer.BAND, ground, 6 * open * 0.86, 6 * open, 0.15, PALE, 0.9f * Fx.fade(t) * k, d.time * 0.05f, 64);
        d.sphere(FxLayer.BAND, c, 0.4 + 3.2 * open, false, BLUE, 0.7f * Fx.fade(t) * k * (0.25f + 0.75f * clear(d, c, 5)), d.time * 0.05f, 28);
        d.billboard(FxLayer.DISC, c, 3.4 * strike, HOT, strike * k * d.flash * clear(d, c, 7), 0);
        for (int i = 0; i < d.segments(20); i++) {
            Vec3 dir = any(e.seed, i + 60);
            double reach = (1 + 4 * Fx.unit(e.seed, i, 7)) * open;
            d.beam(FxLayer.ARC, c.add(dir.scale(reach * 0.7)), c.add(dir.scale(reach)), 0.1, i % 2 == 0 ? HOT : BLUE, Fx.fade(t) * k, 0, 1);
        }
        accents.flash(0.3f * strike * near, PALE);
        float[] screen = d.screenDisc(c, 0.5 + 5 * open);
        if (screen != null) accents.ripple(0.9f * Fx.fade(t) * near, screen[0], screen[1], screen[2], 0.02f + screen[2] * 0.2f, 0);
    }

    // ------------------------------------------------------------------ Overdrive

    /** The edge of the area: a faint dome, a ring of racing light at its foot, and lightning crawling over it. */
    private static void area(FxDraw d, FxEffect e, Vec3 feet, double r, float age, float glow, float alpha) {
        if (r < 0.3) return;
        double off = d.camera().distanceTo(feet);
        float inside = off < r ? 0.45f : 1;
        d.sphere(FxLayer.BAND, feet, r, true, DEEP, 0.16f * glow * inside * alpha, d.time * 0.02f, 48);
        d.sphere(FxLayer.BAND, feet, r * 0.985, true, BLUE, 0.09f * glow * inside * alpha, -d.time * 0.035f, 40);
        d.ring(FxLayer.BAND, feet, r - 0.35, r + 0.35, 0.12, BLUE, 0.85f * Math.min(1.4f, glow) * alpha, d.time * 0.12f, 128);
        d.ring(FxLayer.BAND, feet, r * 0.93, r, 0.1, DEEP, 0.4f * glow * alpha, -d.time * 0.06f, 96);
        long flicker = e.seed + (long) (age / 2.5f) * 19;
        int bolts = Math.round(d.segments(12) * Math.min(2, glow));
        for (int i = 0; i < bolts; i++) {
            double a = Fx.unit(flicker, i, 1) * Math.PI * 2, lift = i % 3 == 0 ? 0 : Fx.unit(flicker, i, 2) * 1.1, step = 0.18 + 0.2 * Fx.unit(flicker, i, 3);
            d.lightning(feet.add(shell(a, lift, r)), feet.add(shell(a + step, Math.max(0, lift + (Fx.unit(flicker, i, 4) - 0.5) * 0.5), r)), flicker + i,
                    0.11 + 0.05 * glow, i % 2 == 0 ? HOT : BLUE, 0.85f * alpha, 9);
        }
    }

    private static Vec3 shell(double angle, double lift, double r) {
        return new Vec3(Math.cos(angle) * Math.cos(lift) * r, Math.sin(lift) * r + 0.12, Math.sin(angle) * Math.cos(lift) * r);
    }

    static void overdrive(FxDraw d, FxEffect e, Vec3 pos, float age, float k, GemFxPainters.Accents accents) {
        AbstractClientPlayer who = player(e);
        Vec3 feet = who == null ? pos : who.getPosition(partial(d));
        double r = e.radius * Fx.easeOut(age / 9);
        float left = e.duration - age;
        // Its last seconds flicker, faster and faster.
        float alpha = k * Fx.clamp01(left / 6) * (left > 60 ? 1 : 0.72f + 0.28f * Mth.sin(age * (0.5f + 0.8f * (1 - left / 60))));
        area(d, e, feet, r, age, 1, alpha);
        // Starting: a shock running out with it.
        float open = age / 16;
        if (open < 1) {
            d.sphere(FxLayer.BAND, feet.add(0, 1, 0), 0.5 + e.radius * Fx.easeOut(open), false, PALE, 0.5f * Fx.fade(open) * k, d.time * 0.05f, 40);
            float[] screen = d.screenDisc(feet.add(0, 1, 0), 0.5 + e.radius * Fx.easeOut(open));
            if (screen != null) accents.ripple(0.9f * Fx.fade(open), screen[0], screen[1], screen[2], 0.02f + screen[2] * 0.15f, 0);
            accents.flash(0.25f * Fx.fade(open * 2), PALE);
        }
        // For anyone it slows, the colour goes out of the world a little.
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && Overdrive.slowed(mc.player)) accents.desaturate = Math.max(accents.desaturate, 0.42f);
        if (who == null || who.isInvisible()) return;
        long now = (long) Math.floor(d.time);
        for (ThunderClient.Mark mark : ThunderClient.trail(who.getId())) {
            float old = (now - mark.time() + partial(d)) / ThunderClient.TRAIL_TICKS;
            Afterimages.draw(d, who, mark.at(), mark.pose(), GHOST, 0.75f * Fx.fade(old) * k * Fx.clamp01((d.camera().distanceTo(mark.at().add(0, 1.4, 0)) - 0.8) / 2.2));
        }
        float seen = 0.08f + 0.92f * clear(d, feet.add(0, 1.2, 0), 2.5);
        long flicker = e.seed + (long) (age / 1.5f) * 23;
        for (int i = 0; i < 5; i++) {
            double a = Fx.unit(flicker, i, 1) * Math.PI * 2;
            Vec3 p = feet.add(Math.cos(a) * 0.35, 0.3 + 1.4 * Fx.unit(flicker, i, 2), Math.sin(a) * 0.35);
            d.lightning(p, p.add(any(flicker, i).scale(0.5 + 0.9 * Fx.unit(flicker, i, 3))), flicker + i, 0.07, i % 2 == 0 ? HOT : BLUE, 0.9f * seen * k, 6);
        }
    }

    /**
     * All of it going into the shot: the area falling in on the wearer and brightening as it does, lightning streaming off it
     * into a point ahead of them, and a barrel of spinning rings about where the cannon points.
     */
    static void overcharge(FxDraw d, FxEffect e, Vec3 pos, float age, float k, GemFxPainters.Accents accents) {
        AbstractClientPlayer who = player(e);
        Minecraft mc = Minecraft.getInstance();
        float partial = partial(d), t = Fx.clamp01(age / CrownTuning.OVERCHARGE_TICKS);
        Vec3 feet = who == null ? pos : who.getPosition(partial);
        double r = Overdrive.shrunk(age);
        area(d, e, feet, r, age, 1 + 5 * t * t, k);
        Vec3 aim = ThunderClient.aim(e, partial);
        Vec3[] across = basis(aim);
        boolean own = who != null && who == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
        Vec3 eye = who == null ? feet.add(0, 1.62, 0) : who.getEyePosition(partial);
        // In first person the gun sits low and out ahead, so there is something left to aim by.
        Vec3 breech = eye.add(0, own ? -0.95 : -0.3, 0);
        Vec3 muzzle = breech.add(aim.scale(own ? 3.6 : 2.6));
        float dim = own ? 0.5f : 1;
        double size = own ? 0.75 : 1;
        // Past two thirds it holds more than it should: everything shakes.
        float over = Fx.clamp01((t - 0.6) / 0.4);
        long flicker = e.seed + (long) (age / (over > 0 ? 1 : 2)) * 29;
        if (over > 0) muzzle = muzzle.add(any(flicker, 90).scale(0.07 * over));

        // The barrel: rings opening one after another, spinning, closing on the line as it fills.
        int rings = 6;
        for (int i = 0; i < rings; i++) {
            float in = Fx.easeOut((age - i * 5) / 9);
            if (in <= 0) continue;
            Vec3 c = breech.add(aim.scale((own ? 2.4 : 1.1) + i * 0.85));
            double wide = (0.75 + 0.22 * i) * size * (1.25 - 0.35 * t) * (0.4 + 0.6 * in) * (1 + 0.12 * over * Math.sin(age * 2.3 + i));
            d.hoop(FxLayer.BAND, c, across[0], across[1], wide * 0.82, wide, i % 2 == 0 ? BLUE : PALE, (0.55f + 0.45f * t) * in * dim * k, d.time * (i % 2 == 0 ? 0.16f : -0.2f), 40);
            for (int j = 0; j < 3; j++) {
                double a = age * (0.12 + 0.35 * t) * (i % 2 == 0 ? 1 : -1) + j * Math.PI * 2 / 3 + i;
                d.beam(FxLayer.ARC, round(c, across, a, wide * 0.95), round(c, across, a + 0.55, wide * 1.05), 0.13 * size, HOT, in * dim * k, 0, 1);
            }
            if (over > 0 && Fx.unit(flicker, i, 31) < 0.6) {
                double a = Fx.unit(flicker, i, 32) * Math.PI * 2;
                d.lightning(round(c, across, a, wide), round(c, across, a + 1 + 2 * Fx.unit(flicker, i, 33), wide * (1.5 + Fx.unit(flicker, i, 34))), flicker + 300 + i, 0.09, HOT, over * dim * k, 7);
            }
        }
        // Two rails of light along it.
        for (int i = -1; i <= 1; i += 2) {
            Vec3 side = across[0].scale(0.42 * size * i);
            d.beam(FxLayer.ARC, breech.add(side).add(aim.scale(own ? 2.2 : 0.6)), breech.add(side).add(aim.scale(own ? 7 : 5.6)), 0.12 + 0.12 * t, PALE, (0.3f + 0.7f * t) * dim * k, d.time, d.time + 2);
        }

        // The charge itself: a point of light swelling at the muzzle, dark blue about it, throbbing faster and faster.
        float throb = 0.86f + 0.14f * Mth.sin(age * (0.5f + 1.4f * t));
        double core = (0.18 + 1.05 * t * t) * throb * size;
        d.billboard(FxLayer.DISC, muzzle, core * 3.4, INDIGO, 0.8f * t * dim * k * d.flash, d.time * 0.03f);
        d.billboard(FxLayer.DISC, muzzle, core * 1.9, BLUE, 0.9f * dim * k * d.flash, -d.time * 0.06f);
        d.billboard(FxLayer.DISC, muzzle, core, Fx.WHITE, (own ? 0.75f : 1) * k * d.flash, d.time * 0.1f);

        // Lightning streaming in from the edge of what is left of the area, and light drawn in out of the air.
        int streams = Math.round(d.segments(7) + d.segments(14) * t);
        for (int i = 0; i < streams; i++) {
            if (Fx.unit(flicker, i, 41) > 0.7) continue;
            Vec3 from = feet.add(shell(Fx.unit(flicker, i, 42) * Math.PI * 2, Fx.unit(flicker, i, 43) * 1.2, Math.max(1.6, r)));
            d.lightning(from, muzzle, flicker + 500 + i, 0.07 + 0.1 * t, i % 3 == 0 ? HOT : BLUE, (0.35f + 0.55f * t) * dim * k, 12);
        }
        int threads = d.segments(34);
        for (int i = 0; i < threads; i++) {
            double run = ((age * (0.035 + 0.05 * t) + Fx.unit(e.seed, i, 51)) % 1), far = (2.5 + 7 * Fx.unit(e.seed, i, 52)) * (1 - run) * (1 - run);
            Vec3 dir = any(e.seed, i + 100);
            Vec3 a = muzzle.add(dir.scale(far)), b = muzzle.add(dir.scale(far * 1.25 + 0.1));
            d.beam(FxLayer.ARC, a, b, 0.05 + 0.05 * t, i % 2 == 0 ? PALE : BLUE, (float) (0.8 * run) * RubyBlastPainters.nearFade(d, a, 1.2) * k, 0, 1);
        }
        // Arcs to the ground under it, once it holds too much.
        for (int i = 0; i < Math.round(6 * over); i++) {
            double a = Fx.unit(flicker, i, 61) * Math.PI * 2, out = 1.5 + 5 * Fx.unit(flicker, i, 62);
            d.lightning(muzzle, feet.add(Math.cos(a) * out, 0.05, Math.sin(a) * out), flicker + 700 + i, 0.12, i % 2 == 0 ? HOT : BLUE, over * dim * k, 10);
        }

        // Where it points: a thin line out to whatever it would hit, thickening.
        if (mc.level != null && who != null) {
            Vec3 end = eye.add(aim.scale(CrownTuning.OVERCHARGE_RANGE));
            var hit = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
            if (hit.getType() != HitResult.Type.MISS) end = hit.getLocation();
            d.beam(FxLayer.ARC, muzzle, end, 0.04 + 0.1 * t, PALE, (0.25f + 0.5f * t) * k, d.time * 0.6f, d.time * 0.6f + 8);
            double mark = CrownTuning.OVERCHARGE_WIDTH * (2.2 - 1.2 * t);
            d.hoop(FxLayer.BAND, end.subtract(aim.scale(0.15)), across[0], across[1], mark * 0.88, mark, BLUE, (0.4f + 0.6f * t) * k, d.time * 0.1f, 40);
        }

        float near = (float) Math.max(0, 1 - d.camera().distanceTo(feet) / 45);
        accents.heat = Math.max(accents.heat, 0.7f * t * near);
        accents.desaturate = Math.max(accents.desaturate, 0.6f * smooth(t * 1.2) * near);
        // Space pulled in on it, in quickening beats.
        float beat = (age * (0.04f + 0.09f * t)) % 1;
        float[] screen = d.screenDisc(muzzle, (own ? 2.2 : 5) * (1 - beat) + 0.2);
        if (screen != null) accents.ripple(0.55f * t * Fx.window(beat, 0.2, 0.8) * near, screen[0], screen[1], Math.min(1.2f, screen[2]), 0.05f, 0.6f * t);
        if (t > 0.93) accents.flash(0.5f * (t - 0.93f) / 0.07f * near, PALE);
    }

    /** One layer of the beam: opening out of the muzzle in a rounded cone rather than starting square. */
    private static void sheath(FxDraw d, FxLayer layer, Vec3 from, Vec3 to, double width, float[] color, float alpha, float u0, float u1) {
        double length = from.distanceTo(to), cone = Math.min(length * 0.5, 1 + width * 0.8);
        int parts = 7;
        for (int i = 0; i < parts; i++) {
            double s0 = i / (double) parts, s1 = (i + 1) / (double) parts;
            d.taperedBeam(layer, from.lerp(to, s0 * cone / length), from.lerp(to, s1 * cone / length), width * Math.sqrt(1 - (1 - s0) * (1 - s0)) + 0.02,
                    width * Math.sqrt(1 - (1 - s1) * (1 - s1)), color, alpha, u0 + (u1 - u0) * (float) (s0 * cone / length), u0 + (u1 - u0) * (float) (s1 * cone / length));
        }
        d.beam(layer, from.lerp(to, cone / length), to, width, color, alpha, u0 + (u1 - u0) * (float) (cone / length), u1);
    }

    /**
     * The shot, holding far more than a beam can: a white core that swells and chokes, wrapped in sheaths and coils, bolts
     * whipping off it all along its length, shock rings tearing down it, cones of light bursting back off the muzzle, and
     * where it ends a burst that goes on breaking.
     */
    static void overbeam(FxDraw d, FxEffect e, Vec3 from, float age, float t, float k, GemFxPainters.Accents accents) {
        Vec3 span = e.aux;
        double length = span.length();
        if (length < 0.1) return;
        Vec3 axis = span.scale(1 / length), to = from.add(span);
        Vec3[] across = basis(axis);
        Minecraft mc = Minecraft.getInstance();
        boolean own = mc.getCameraEntity() != null && ThunderClient.wearer(e) == mc.getCameraEntity().getId() && mc.options.getCameraType().isFirstPerson();
        // In first person it leaves from further off and lower, or it would be all they saw.
        if (own) from = from.add(axis.scale(2.2)).add(0, -0.7, 0);
        long beat = (long) Math.floor(age);
        float swell = 0.78f + 0.5f * (float) Fx.unit(e.seed, (int) beat, 1);
        float burn = age < 24 ? 1 : Fx.fade((age - 24) / 14), strike = Fx.fade(age / 7);
        double w = e.radius * swell * (0.25 + 0.75 * burn) * (1 + 1.1 * strike);
        float dim = own ? 0.6f : 1;
        long flicker = e.seed + beat * 37;
        float scroll = d.time * 1.6f;
        if (burn > 0) {
            float a = burn * k;
            sheath(d, FxLayer.BAND, from, to, w * 9, INDIGO, 0.5f * a * dim, scroll * 0.2f, scroll * 0.2f + (float) length * 0.05f);
            sheath(d, FxLayer.BAND, from, to, w * 5.5, DEEP, 0.85f * a * dim, -scroll * 0.3f, -scroll * 0.3f + (float) length * 0.09f);
            sheath(d, FxLayer.BAND, from, to, w * 3.2, BLUE, a * dim, scroll * 0.5f, scroll * 0.5f + (float) length * 0.14f);
            sheath(d, FxLayer.ARC, from, to, w * 1.9, PALE, a, scroll, scroll + (float) length * 0.2f);
            sheath(d, FxLayer.ARC, from, to, w * 1.0, Fx.WHITE, a, -scroll, -scroll + (float) length * 0.3f);
            // Coils winding both ways about it.
            int steps = Math.min(d.segments(120), (int) (length * 1.8) + 8);
            for (int strand = 0; strand < 4; strand++) {
                Vec3 last = null;
                for (int i = 0; i <= steps; i++) {
                    double s = length * i / steps, angle = s * 0.55 * (strand % 2 == 0 ? 1 : -1) - age * 0.9 + strand * Math.PI / 2;
                    Vec3 p = round(from.lerp(to, i / (double) steps), across, angle, w * (1.5 + 0.35 * Math.sin(s * 0.4 + age)));
                    if (last != null) d.beam(FxLayer.ARC, last, p, 0.16 + 0.1 * strike, strand % 2 == 0 ? HOT : BLUE, 0.85f * a, 0, 1);
                    last = p;
                }
            }
            // Bolts along it, and others whipping off it into the air and the ground.
            int arcs = Math.max(3, (int) (length / 7));
            for (int strand = 0; strand < 3; strand++)
                for (int i = 0; i < arcs; i++) {
                    Vec3 p = round(from.lerp(to, i / (double) arcs), across, Fx.unit(flicker, i, 3 + strand) * 6.28, w * 2);
                    Vec3 q = round(from.lerp(to, (i + 1) / (double) arcs), across, Fx.unit(flicker, i + 1, 3 + strand) * 6.28, w * 2);
                    d.lightning(p, q, flicker + strand * 1000 + i, 0.2, strand == 0 ? HOT : BLUE, a, 7);
                }
            int whips = Math.min(d.segments(34), 8 + (int) (length / 2.5));
            for (int i = 0; i < whips; i++) {
                double at = Fx.unit(flicker, i, 11), angle = Fx.unit(flicker, i, 12) * Math.PI * 2;
                Vec3 p = from.lerp(to, at);
                double out = w * 1.5 + 2 + 6 * Fx.unit(flicker, i, 13);
                Vec3 q = round(p, across, angle, out).add(axis.scale(3 * (Fx.unit(flicker, i, 14) - 0.3)));
                d.lightning(p, q, flicker + 5000 + i, 0.17, i % 3 == 0 ? HOT : BLUE, a * clear(d, p, 5), 8);
            }
        }
        // Shock rings tearing down its length, and the ones it leaves behind widening.
        for (int i = 0; i < 5; i++) {
            double run = (age * 0.11 + i / 5.0) % 1;
            if (burn <= 0) break;
            double r = w * (2.2 + 3 * run);
            d.hoop(FxLayer.BAND, from.lerp(to, run), across[0], across[1], r * 0.82, r, PALE, 0.8f * burn * Fx.window(run, 0.08, 0.85) * k * clear(d, from.lerp(to, run), 6), d.time * 0.2f, 44);
        }
        int left = Math.min(d.segments(26), Math.max(5, (int) (length / 4)));
        for (int i = 0; i < left; i++) {
            double at = (i + 0.5) / left;
            float open = Fx.clamp01((t - 0.12 * at) / 0.8);
            Vec3 c = from.lerp(to, at);
            double r = e.radius * (1.3 + 5 * Fx.easeOut(open));
            d.hoop(FxLayer.BAND, c, across[0], across[1], r * 0.88, r, i % 2 == 0 ? BLUE : INDIGO, 0.6f * Fx.fade(open) * k * (0.15f + 0.85f * clear(d, c, 8)), d.time * 0.05f + i, 32);
        }
        // What is left when it goes out: a thread still crackling, and sparks hanging in the air.
        float after = Fx.window((age - 24) / (e.duration - 24), 0.1, 0.35) * k;
        if (after > 0) {
            for (int i = 0; i < 2; i++) d.lightning(from, to, flicker + 9000 + i, 0.12, i == 0 ? PALE : BLUE, 0.8f * after, Math.min(48, (int) (length / 2) + 6));
            for (int i = 0; i < d.segments(60); i++) {
                Vec3 p = from.lerp(to, Fx.unit(e.seed, i, 71)).add(any(e.seed, i + 200).scale(0.5 + 3.5 * Fx.unit(e.seed, i, 72)));
                d.billboard(FxLayer.DISC, p, 0.1 + 0.12 * Fx.unit(flicker, i, 73), PALE, after * d.flash * clear(d, p, 3), 0);
            }
        }

        // The muzzle: cones of light thrown back off it, a star of flares, and the wearer lost in it.
        float flare = Fx.fade(age / 16);
        for (int i = 0; i < 4 && flare > 0; i++) {
            double r = (1.4 + 1.7 * i) * (0.35 + 0.65 * Fx.easeOut(age / 9));
            Vec3 c = from.add(axis.scale(0.3 - 0.7 * i));
            d.hoop(FxLayer.BAND, c, across[0], across[1], r * 0.72, r, i % 2 == 0 ? PALE : BLUE, 0.9f * flare * k * (0.12f + 0.88f * clear(d, c, 7)), d.time * 0.15f, 48);
        }
        float muzzle = clear(d, from, 9);
        d.billboard(FxLayer.DISC, from, 5.5 * (0.4 + 0.6 * strike), DEEP, flare * k * d.flash * muzzle, d.time * 0.04f);
        d.billboard(FxLayer.DISC, from, 2.8 * (0.5 + 0.5 * strike), Fx.WHITE, Fx.fade(age / 22) * k * d.flash * muzzle, 0);
        for (int i = 0; i < 10 && flare > 0; i++) {
            Vec3 tip = round(from.subtract(axis.scale(0.8)), across, i * Math.PI / 5 + 0.2, (3 + 4 * Fx.unit(flicker, i, 81)) * flare);
            d.lightning(from, tip, flicker + 9500 + i, 0.22, i % 2 == 0 ? HOT : BLUE, flare * k * (0.2f + 0.8f * muzzle), 7);
        }

        // Where it ends: a burst, and another inside it, bolts clawing out over the ground, a column of light.
        boolean solid = e.extra(CrownVisuals.HEADER + 1, 0) > 0.5f;
        if (solid) {
            float open = Fx.easeOut(t * 1.4), seen = 0.25f + 0.75f * clear(d, to, 12);
            double r = 9 * open;
            d.sphere(FxLayer.BAND, to, r, false, BLUE, Fx.fade(t) * k * seen, d.time * 0.04f, 36);
            d.sphere(FxLayer.BAND, to, r * 0.66, false, INDIGO, 0.9f * Fx.fade(t) * k * seen, -d.time * 0.06f, 28);
            d.sphere(FxLayer.BAND, to, 5 * swell * burn, false, PALE, 0.8f * burn * k * seen, d.time * 0.1f, 24);
            d.billboard(FxLayer.DISC, to.subtract(axis.scale(0.4)), 7 * swell * burn + 5 * strike, HOT, burn * k * d.flash * clear(d, to, 16), d.time * 0.03f);
            d.hoop(FxLayer.BAND, to.subtract(axis.scale(0.3)), across[0], across[1], r * 1.25, r * 1.6, HOT, Fx.fade(t) * k, d.time * 0.03f, 64);
            for (int i = 0; i < d.segments(18) && burn > 0; i++) {
                Vec3 dir = any(flicker, i + 300);
                if (dir.dot(axis) > 0) dir = dir.scale(-1);
                d.lightning(to, to.add(dir.scale(4 + 8 * Fx.unit(flicker, i, 91))), flicker + 9700 + i, 0.24, i % 2 == 0 ? HOT : BLUE, burn * k, 9);
            }
            for (int i = 0; i < d.segments(40); i++) {
                Vec3 dir = any(e.seed, i + 400);
                double reach = (5 + 12 * Fx.unit(e.seed, i, 92)) * open;
                Vec3 tip = to.add(dir.scale(reach)).add(0, -5 * t * t, 0);
                d.beam(FxLayer.ARC, tip.subtract(dir.scale(1.6)), tip, 0.16, i % 3 == 0 ? BLUE : HOT, Fx.fade(t) * k, 0, 1);
            }
        }

        // The screen, for those near the wearer, the line or its end.
        Vec3 eye = d.camera();
        Vec3 closest = from.add(axis.scale(Mth.clamp(eye.subtract(from).dot(axis), 0, length)));
        float near = (float) Math.max(0, 1 - eye.distanceTo(closest) / 60);
        accents.flash((0.5f * strike + 0.12f * burn * swell) * near, PALE);
        accents.heat = Math.max(accents.heat, 0.9f * burn * near);
        accents.desaturate = Math.max(accents.desaturate, 0.5f * Fx.window(t, 0, 0.3) * near);
        for (int i = 0; i < 2; i++) {
            Vec3 c = i == 0 ? from : to;
            float[] screen = d.screenDisc(c, (i == 0 ? 7 : 12) * Fx.easeOut(age / 22) + 0.3);
            if (screen != null && (i == 0 || solid))
                accents.ripple(Fx.fade(age / 24) * near, screen[0], screen[1], Math.min(1.6f, screen[2]), 0.03f + Math.min(1.6f, screen[2]) * 0.16f, 0);
        }
    }
}
