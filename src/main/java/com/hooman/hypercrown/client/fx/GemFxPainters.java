package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.CraterProfile;
import com.hooman.hypercrown.gem.GemTuning;
import com.hooman.hypercrown.gem.RiftProfile;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.gem.RiftShape;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Per-gem shader treatments. Every effect is a pure function of the server event (position, size, seed, start tick)
 * and the current time, so all viewers see the same shape and phase. Sizes come from the event, which carries the
 * gameplay radius, so visuals line up with what the gem actually did.
 */
final class GemFxPainters {
    private GemFxPainters() {}

    /** Screen-space accents accumulated while painting (applied by {@link GemFxPost}). */
    static final class Accents {
        float flash, heat, desaturate;
        float[] flashColor = Fx.WHITE;
        /** The strongest rift's lensing: strength, then its screen center, half extents (screen heights) and roll. */
        float warp, warpX, warpY, warpWidth, warpHeight, warpRoll;
        /** How far inside a black hole the camera is: the view closes to a bent circle of light in the dark. */
        float tunnel;

        /**
         * Up to two rings of bent space on screen (teleports, blasts): strength, center x and y (0..1, origin bottom
         * left), radius and width in screen heights, and how hard the middle is pinched inward.
         */
        final float[][] ripples = new float[2][6];

        void flash(float amount, float[] color) {
            if (amount > flash) { flash = amount; flashColor = color; }
        }

        /** Keeps the two strongest ripples of the frame. */
        void ripple(float strength, float x, float y, float radius, float width, float pinch) {
            if (strength <= 0.003f) return;
            int weakest = ripples[0][0] <= ripples[1][0] ? 0 : 1;
            if (strength <= ripples[weakest][0]) return;
            ripples[weakest] = new float[]{Math.min(1f, strength), x, y, radius, width, pinch};
        }
    }

    static void paint(FxDraw d, FxEffect e, long now, float partial, Accents accents) {
        float intensity = Fx.intensity(e.gem);
        if (intensity <= 0) return;
        float age = e.age(now, partial);
        if (age < 0) return;
        float t = age / e.duration;
        Vec3 pos = e.position(now, partial);
        float[] color = Fx.color(e.gem);
        float view = (float) Math.max(0, 1 - d.camera().distanceTo(pos) / 140.0); // accents fade with distance
        switch (e.kind) {
            case RING -> ring(d, e, pos, t, color, intensity);
            case CHANNEL -> channel(d, e, pos, age, t, color, intensity, view, accents);
            case BURST -> burst(d, e, pos, age, t, color, intensity, view, accents);
            case ZONE -> zone(d, e, pos, age, t, color, intensity, view, d.camera(), accents);
            case ARC -> arc(d, e, pos, age, t, color, intensity);
            case PROC -> proc(d, e, pos, t, color, intensity);
            case SWALLOW -> swallowed(d, e, pos, age, t);
            case WEAPON -> WeaponFxPainters.paint(d, e, pos, age, t, color, intensity, view, accents);
            case CROWN -> CrownFxPainters.paint(d, e, pos, age, t, view, accents);
        }
        if (e.has(GemVisuals.FLAG_ENHANCED) && (e.kind == GemVisuals.Kind.BURST || e.kind == GemVisuals.Kind.ZONE) && age < 30) {
            float a = Fx.fade(age / 30) * 0.7f * intensity;
            // An enhanced gem's extra ring is its own colour, lightened (every enhanced gem was one violet before).
            d.ring(FxLayer.BAND, pos, 1.0 + age * 0.12, 1.6 + age * 0.12, 0.3, Fx.mix(color, Fx.WHITE, 0.35), a, d.time * 0.05f, 48);
        }
    }

    // ------------------------------------------------------------------ warning ring

    private static void ring(FxDraw d, FxEffect e, Vec3 pos, float t, float[] color, float k) {
        float pulse = 0.65f + 0.35f * (float) Math.sin(d.time * 0.45);
        float a = Fx.window(t, 0.08, 0.9) * k;
        d.ring(FxLayer.BAND, pos, e.radius - 0.55, e.radius + 0.55, 0.15, color, 0.75f * a * pulse, d.time * 0.03f, 96);
        d.ring(FxLayer.BAND, pos, e.radius - 1.6, e.radius - 1.3, 0.12, color, 0.35f * a, -d.time * 0.05f, 96);
    }

    // ------------------------------------------------------------------ channel tells

    private static void channel(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k,
                                float view, Accents accents) {
        float rise = Fx.easeIn(t);
        switch (e.gem) {
            case CELESTIAL_SAPPHIRE -> {
                // A thin energy column descends from orbit while a ring tightens on the impact point.
                double top = 64, bottom = 64 * (1 - rise);
                float[] hot = Fx.mix(color, Fx.WHITE, 0.55);
                d.beam(FxLayer.ARC, pos.add(0, top, 0), pos.add(0, bottom, 0), 0.25 + 0.6 * rise, hot, (0.45f + 0.55f * rise) * k, d.time * 0.3f, d.time * 0.3f + 6);
                d.beam(FxLayer.BAND, pos.add(0, top, 0), pos.add(0, bottom, 0), 2.0 + 2.0 * rise, color, 0.25f * k, 0, 4);
                double r = e.radius * (1 - 0.8 * rise);
                d.ring(FxLayer.BAND, pos, r - 0.4, r + 0.4, 0.2, hot, 0.7f * k, d.time * 0.1f, 96);
                d.ground(FxLayer.DISC, pos, 2.5 + 3 * rise, 0.1, color, (0.3f + 0.4f * rise) * k, d.time * 0.02f, false);
                WeaponFxPainters.starFall(d, pos.add(0, bottom, 0), t, color, k, Math.round(e.radius2));
            }
            case APOCALYPTIC_RUBY -> {
                // A dark, swelling core over a slowly turning ring of embers; the fuse pulses in the last two seconds.
                float swell = Fx.easeOut(t);
                Vec3 core = pos.add(0, 1.5 + 2 * swell, 0);
                d.sphere(FxLayer.SMOKE, core, 1.5 + 3.5 * swell, false, Fx.rgb(0.22, 0.04, 0.03), 0.85f * k, d.time * 0.02f, 24);
                float fuse = e.duration - age < 40 ? 0.5f + 0.5f * (float) Math.sin(age * 0.9) : 0.35f;
                d.billboard(FxLayer.DISC, core, 2.0 + 4.0 * swell, Fx.rgb(1.0, 0.35, 0.08), (0.4f + fuse) * k * d.flash, 0);
                d.ring(FxLayer.BAND, pos, 6 + 4 * swell, 7 + 4 * swell, 0.15, Fx.rgb(1.0, 0.4, 0.1), 0.6f * k, d.time * 0.02f, 64);
                accents.heat = Math.max(accents.heat, 0.4f * swell * view);
            }
            case VOID_EMERALD -> riftOpening(d, e, pos, age, t, color, k, view, accents);
            case THUNDER_DIAMOND -> railCharge(d, e, pos, age, t, color, k, view, accents);
            case FROST_TOPAZ -> {
                d.ring(FxLayer.BAND, pos, e.radius * (1 - 0.1 * t) - 0.6, e.radius * (1 - 0.1 * t) + 0.6, 0.15, color, 0.6f * k, d.time * 0.02f, 96);
                d.ground(FxLayer.DISC, pos, e.radius * rise, 0.06, color, 0.3f * k, d.time * 0.01f, true);
            }
            case SOLAR_OPAL -> {
                Vec3 sun = pos.add(0, 12, 0);
                d.billboard(FxLayer.DISC, sun, 2 + 6 * rise, color, (0.6f + 0.4f * rise) * k * d.flash, d.time * 0.01f);
                d.beam(FxLayer.BAND, sun, pos, 1.0 + 2.5 * rise, color, 0.3f * rise * k, d.time * 0.1f, d.time * 0.1f + 3);
            }
            case SHADOW_AMETHYST -> {
                for (int i = 1; i <= 3; i++) {
                    double r = e.radius * i / 3.0 * (0.4 + 0.6 * rise);
                    d.ring(FxLayer.BAND, pos, r - 0.3, r + 0.3, 0.2, color, 0.5f * k, d.time * 0.08f * i, 64);
                }
                d.ring(FxLayer.SMOKE, pos, 0.2, 2 + 3 * rise, 0.25, Fx.rgb(0.08, 0.02, 0.12), 0.7f * k, d.time * 0.03f, 32);
            }
            case TECTONIC_JADE -> {
                d.ring(FxLayer.BAND, pos, e.radius * rise - 0.8, e.radius * rise + 0.8, 0.1, color, 0.5f * k, d.time * 0.05f, 96);
                d.ring(FxLayer.SMOKE, pos, 0.5, 3 + 4 * rise, 0.2, Fx.rgb(0.45, 0.38, 0.28), 0.4f * k, d.time * 0.02f, 32);
            }
            case WIND_SAPPHIRE -> d.wall(FxLayer.SMOKE, pos, 0.8, 1.5 + e.radius * rise, 0, 3 + 11 * rise,
                    Fx.rgb(0.85, 0.9, 0.95), 0.3f * k, d.time * 0.12f, 0.9f, 32);
            case TIME_QUARTZ -> {
                d.ground(FxLayer.DISC, pos, e.radius, 0.05, color, 0.5f * rise * k, -d.time * 0.02f, true);
                clockHands(d, pos, e.radius * 0.8, color, 0.7f * k, age * 4);
            }
        }
    }

    // ------------------------------------------------------------------ activation bursts

    private static void burst(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k,
                              float view, Accents accents) {
        switch (e.gem) {
            case CELESTIAL_SAPPHIRE -> celestial(d, e, pos, age, color, k, view, accents);
            case APOCALYPTIC_RUBY -> {
                if (e.has(GemVisuals.FLAG_BLAST) && e.extra(0, 0) == 1) RubyBlastPainters.jet(d, e, pos, age, k, view, accents);
                else if (e.has(GemVisuals.FLAG_BLAST) && e.extra(0, 0) == 2) RubyBlastPainters.marker(d, e, pos, age, k);
                else if (e.has(GemVisuals.FLAG_BLAST) && e.extra(0, 0) == 3) RubyChargePainters.charge(d, e, age, k);
                else if (e.has(GemVisuals.FLAG_BLAST)) RubyBlastPainters.blast(d, e, pos, age, k, view, accents);
                else apocalypse(d, e, pos, age, k, view, accents);
            }
            case VOID_EMERALD -> riftCut(d, e, pos, age, color, k, view, accents);
            case THUNDER_DIAMOND -> railShot(d, e, pos, age, color, k, view, accents);
            case SOLAR_OPAL -> {
                float grow = Fx.easeOut(age / 20);
                float f = Fx.fade(t);
                d.sphere(FxLayer.BAND, pos, e.radius * grow, false, color, 0.55f * f * k, d.time * 0.05f, 40);
                d.billboard(FxLayer.DISC, pos.add(0, 12, 0), 10 * (0.6 + 0.4 * f), color, f * k * d.flash, d.time * 0.01f);
                for (int i = 0; i < Math.round(12 * d.detail); i++) {
                    double a = Fx.unit(e.seed, i, 1) * Math.PI * 2, r = Math.sqrt(Fx.unit(e.seed, i, 2)) * e.radius * 0.8;
                    Vec3 ground = pos.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                    d.beam(FxLayer.BAND, ground.add(0, 30, 0), ground, 1.5, color, 0.35f * Fx.window(t, 0.1, 0.5) * k, d.time * 0.2f, d.time * 0.2f + 3);
                }
                accents.flash(0.35f * Fx.fade(age / 12) * view, Fx.rgb(1.0, 0.85, 0.5));
            }
            default -> proc(d, e, pos, t, color, k);
        }
    }

    /**
     * Thunder Diamond charge: rails extend either side of the aim line, coils light up one by one toward the muzzle,
     * arcs jump between the rails, and energy is dragged into a core that squeezes down just before the shot.
     */
    private static void railCharge(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k,
                                   float view, Accents accents) {
        Vec3 axis = e.aux.normalize(), right = RiftShape.rightOf(axis), normal = right.cross(axis).normalize();
        float[] hot = Fx.mix(color, Fx.WHITE, 0.65);
        double reach = 1.0 + 2.8 * Fx.easeOut(t / 0.4);
        Vec3 muzzle = pos.add(axis.scale(reach));
        float rise = Fx.easeIn(t);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 off = right.scale(0.55 * side);
            d.beam(FxLayer.ARC, pos.add(axis.scale(0.8)).add(off), muzzle.add(off), 0.05 + 0.08 * t, hot, (0.45f + 0.55f * t) * k, d.time * 0.6f, d.time * 0.6f + 3);
        }
        int coils = 5;
        for (int i = 0; i < coils; i++) {
            float lit = Fx.clamp01((t - 0.1 - i * 0.14) / 0.14);
            if (lit <= 0) continue;
            double r = 0.9 - 0.08 * i + 0.25 * (1 - lit);
            Vec3 at = pos.add(axis.scale(1.0 + (reach - 1.0) * i / (coils - 1)));
            d.hoop(FxLayer.ARC, at, right, normal, r - 0.05, r + 0.05, hot, lit * k, d.time * 0.4f, 28);
            d.hoop(FxLayer.BAND, at, right, normal, r - 0.2, r + 0.2, color, 0.45f * lit * k, 0, 28);
        }
        long roll = e.seed ^ ((long) age / 2);
        int arcs = 1 + Math.round(3 * t * d.detail);
        for (int i = 0; i < arcs; i++) {
            Vec3 at = pos.add(axis.scale(1.0 + (reach - 1.0) * Fx.unit(roll, i, 41)));
            d.lightning(at.add(right.scale(-0.55)), at.add(right.scale(0.55)), roll + i, 0.04, hot, 0.9f * k, 4);
        }
        int streaks = Math.round(14 * d.detail);
        for (int i = 0; i < streaks; i++) {
            double angle = Fx.unit(e.seed, i, 42) * Math.PI * 2, phase = (age * (0.05 + 0.05 * Fx.unit(e.seed, i, 43)) + Fx.unit(e.seed, i, 44)) % 1.0;
            Vec3 out = right.scale(Math.cos(angle) * 4).add(normal.scale(Math.sin(angle) * 4)).add(axis.scale(Fx.unit(e.seed, i, 45) * 4 - 2));
            d.beam(FxLayer.BAND, muzzle.add(out.scale(1 - phase)), muzzle.add(out.scale((1 - phase) * 0.7)), 0.07, hot, Fx.window(phase, 0.2, 0.8) * (0.3f + 0.7f * t) * k, 0, 1);
        }
        // The core swells, then in the last moments squeezes to a blinding point.
        float squeeze = Fx.clamp01((t - 0.85) / 0.15);
        double core = (0.2 + 1.1 * rise) * (1 - 0.8 * squeeze) * (1 + 0.1 * Math.sin(age * 2.3));
        d.billboard(FxLayer.DISC, muzzle, core, hot, (0.5f + 0.5f * t) * k * d.flash, d.time * 0.1f);
        d.billboard(FxLayer.DISC, muzzle, core * 2.2, color, 0.45f * t * k * d.flash, -d.time * 0.05f);
        // A hairline aim line that stutters more and more, so anyone in its path has warning.
        float flicker = 0.5f + 0.5f * (float) Math.sin(age * (1.5 + 2 * t));
        d.beam(FxLayer.ARC, muzzle, pos.add(e.aux), 0.03 + 0.05 * t, hot, (0.2f + 0.5f * t * flicker) * k, d.time * 0.8f, d.time * 0.8f + 30);
        warp(d, accents, muzzle, right, normal, 1.6, 1.6, 0.4f * rise * view * k);
        accents.flash(0.06f * squeeze * view, Fx.rgb(0.7, 0.9, 1.0));
    }

    /**
     * Thunder Diamond shot: not a beam that stays on but a hairline that exists for an instant. What lingers is what the
     * slug did to the air: shock rings at the nodes where the tunnel swells, a thinning ionized contrail, the muzzle blast,
     * detonations at its impact points, and thrown blocks. Extra holds entry distance, entry radius, stop radius, then
     * debris (offset and state id).
     */
    private static void railShot(FxDraw d, FxEffect e, Vec3 pos, float age, float[] color, float k, float view, Accents accents) {
        Vec3 axis = e.aux.normalize(), right = RiftShape.rightOf(axis), normal = right.cross(axis).normalize();
        Vec3 end = pos.add(e.aux);
        double length = e.aux.length();
        float[] hot = Fx.mix(color, Fx.WHITE, 0.8);
        // The Thunder Diamond's shot is the full size; the Diamondback's lesser stages draw in proportion.
        float power = Math.min(1f, e.radius / (float) GemTuning.THUNDER_LINE_RADIUS);
        if (age < 3) {
            float f = Fx.fade(age / 3);
            d.beam(FxLayer.ARC, pos.add(axis.scale(1.5)), end, (0.3 + 0.25 * f) * power, Fx.WHITE, k, d.time * 0.5f, d.time * 0.5f + 30);
            d.beam(FxLayer.BAND, pos.add(axis.scale(1.5)), end, 1.8 * f * power, hot, 0.8f * f * k, 0, 10);
        }
        // Contrail: pale smoke that widens, drifts up and thins out, with a charged thread down its middle.
        float life = Fx.fade(age / e.duration);
        int pieces = Math.max(2, Math.min(24, (int) (length / 5)));
        for (int i = 0; i < pieces; i++) {
            double s0 = length * i / pieces, s1 = length * (i + 1) / pieces;
            Vec3 a = pos.add(axis.scale(s0)).add(railDrift(e.seed, i, age)), b = pos.add(axis.scale(s1)).add(railDrift(e.seed, i + 1, age));
            d.beam(FxLayer.SMOKE, a, b, (0.5 + age * 0.05) * power, Fx.rgb(0.62, 0.72, 0.82), 0.45f * life * life * k, d.time * 0.03f, d.time * 0.03f + 1);
        }
        d.beam(FxLayer.BAND, pos, end, 0.18 * power, color, 0.8f * Fx.fade(age / 30) * k, d.time * 0.3f, d.time * 0.3f + 12);
        if (age < 26 && length > 2 && power > 0.5f) {
            long roll = e.seed ^ ((long) age / 2);
            int arcs = Math.round(5 * d.detail);
            for (int i = 0; i < arcs; i++) {
                double s = Fx.unit(roll, i, 51) * Math.max(0, length - 6);
                d.lightning(pos.add(axis.scale(s)), pos.add(axis.scale(s + 3 + Fx.unit(roll, i, 52) * 3)), roll + i, 0.06, hot, 0.8f * Fx.fade(age / 26) * k, 5);
            }
        }
        // Shock rings burst out from every node, rippling away from the muzzle.
        for (double s = GemTuning.THUNDER_NODE_SPACING; s <= length && power > 0.5f; s += GemTuning.THUNDER_NODE_SPACING) {
            float a = age - (float) (s / 40);
            if (a < 0 || a > 14) continue;
            double r = 0.6 + 6 * power * Fx.easeOut(a / 14);
            float f = Fx.fade(a / 14);
            Vec3 at = pos.add(axis.scale(s));
            d.hoop(FxLayer.ARC, at, right, normal, r - 0.06, r + 0.06, hot, f * k, 0, 40);
            d.hoop(FxLayer.BAND, at, right, normal, r * 0.7, r + 0.25, color, 0.45f * f * k, d.time * 0.2f, 40);
        }
        // Muzzle blast: a cone of rings, a flash, and a smoke collar.
        if (age < 12) {
            float f = Fx.fade(age / 12);
            for (int i = 0; i < 3; i++) {
                Vec3 at = pos.add(axis.scale(2 + i * 1.6 + age * 0.12));
                double r = (0.8 + i * 0.7) * power * Fx.easeOut(age / 8 + 0.15);
                d.hoop(FxLayer.ARC, at, right, normal, r - 0.05, r + 0.05, hot, f * k, 0, 32);
            }
            d.billboard(FxLayer.DISC, pos.add(axis.scale(2)), 2.8 * f * power, hot, f * k * d.flash, 0);
        }
        if (age < 40) {
            double r = (0.8 + 3.5 * Fx.easeOut(age / 40)) * power;
            d.hoop(FxLayer.SMOKE, pos.add(axis.scale(2.5)), right, normal, r * 0.4, r, Fx.rgb(0.6, 0.66, 0.72), 0.4f * Fx.fade(age / 40) * k, 0, 28);
        }
        if (e.extra != null && e.extra.length >= 3) {
            if (e.extra[0] >= 0 && e.extra[1] > 0) railImpact(d, e, pos.add(axis.scale(e.extra[0])), e.extra[1], age, hot, color, k, 1);
            if (e.extra[2] > 0) railImpact(d, e, end, e.extra[2], age, hot, color, k, 2);
            for (int i = 3; i + 3 < e.extra.length && age < 44; i += 4) {
                Vec3 from = pos.add(e.extra[i], e.extra[i + 1], e.extra[i + 2]);
                Vec3 out = from.subtract(pos.add(axis.scale(from.subtract(pos).dot(axis))));
                Vec3 v = (out.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : out.normalize()).scale(0.2 + 0.45 * Fx.unit(e.seed, i, 53))
                        .add(0, 0.22 + 0.25 * Fx.unit(e.seed, i, 54), 0).add(axis.scale(0.15 * Fx.unit(e.seed, i, 55)));
                Vec3 at = from.add(v.scale(age)).add(0, -0.02 * age * age, 0);
                float spin = (float) (Fx.unit(e.seed, i, 56) - 0.5) * 0.7f * age;
                d.block(Block.stateById((int) e.extra[i + 3]), at, 0.8f * Fx.clamp01((44 - age) / 12f), spin, spin * 0.6f);
            }
        }
        warp(d, accents, pos.add(axis.scale(4)), right, normal, 3, 3, Fx.fade(age / 9) * view * k * power);
        accents.flash(0.4f * Fx.fade(age / 5) * view * power * power, Fx.rgb(0.75, 0.92, 1.0));
    }

    private static Vec3 railDrift(long seed, int i, float age) {
        double a = Fx.unit(seed, i, 57) * Math.PI * 2, spread = age * 0.012;
        return new Vec3(Math.cos(a) * spread, age * 0.012 + Math.sin(a) * spread, Math.sin(a * 2) * spread);
    }

    private static void railImpact(FxDraw d, FxEffect e, Vec3 at, double radius, float age, float[] hot, float[] color, float k, int salt) {
        if (age < 6) d.billboard(FxLayer.DISC, at, radius * 1.8 * Fx.fade(age / 6), Fx.WHITE, Fx.fade(age / 6) * k * d.flash, 0);
        if (age < 16) d.sphere(FxLayer.BAND, at, radius * (0.6 + 1.2 * Fx.easeOut(age / 16)), false, hot, 0.7f * Fx.fade(age / 16) * k, d.time * 0.1f, 28);
        if (age < 55) d.sphere(FxLayer.SMOKE, at, radius * (0.5 + 0.9 * Fx.easeOut(age / 55)), false, Fx.rgb(0.42, 0.42, 0.45), 0.55f * Fx.fade(age / 55) * k, d.time * 0.02f, 20);
        if (age < 22) {
            long roll = e.seed ^ salt ^ ((long) age / 2);
            int arcs = Math.round(5 * d.detail);
            for (int i = 0; i < arcs; i++) {
                double a = Fx.unit(roll, i, 58) * Math.PI * 2, b = (Fx.unit(roll, i, 59) - 0.5) * Math.PI;
                Vec3 out = new Vec3(Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b)).scale(radius * 1.2);
                d.lightning(at, at.add(out), roll + i, 0.08, color, 0.9f * Fx.fade(age / 22) * k, 6);
            }
        }
    }

    /** Void Emerald wind-up: a blade of light slashes across the air in front of the caster, and the slash tears open. */
    private static void riftOpening(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k,
                                    float view, Accents accents) {
        Vec3 axis = e.aux.normalize(), right = RiftShape.rightOf(axis), normal = right.cross(axis).normalize();
        Vec3 c = pos.add(axis.scale(GemTuning.VOID_START));
        double width = RiftProfile.GEM.halfWidth(GemTuning.VOID_START), height = RiftProfile.GEM.halfHeight(GemTuning.VOID_START);
        float[] hot = Fx.mix(color, Fx.WHITE, 0.7);
        // A faint line along the path stays as the telegraph for anyone standing in it.
        d.beam(FxLayer.BAND, c, pos.add(e.aux), 0.12 + 0.3 * t, color, 0.3f * t * k, d.time * 0.4f, d.time * 0.4f + 10);
        float slash = Fx.easeOut(t / 0.3);
        if (t < 0.45) {
            float bright = Fx.fade((t - 0.3) / 0.15) * k;
            crescentLine(d, c, axis, right, normal, width, 2 * slash - 1, 0.22, hot, bright);
            if (t < 0.3) d.billboard(FxLayer.DISC, crescentPoint(c, axis, right, normal, width, 2 * slash - 1), 0.8, hot, k * d.flash, 0);
        }
        float open = Fx.easeOut((t - 0.25) / 0.75);
        if (open > 0) {
            riftBody(d, e, c, axis, right, normal, width, height * Math.max(0.03, open), color, k, open);
            warp(d, accents, c, right, normal, width, height, 0.8f * open * view * k);
        }
    }

    /** Void Emerald: the opened rift flies down its line, closes where it stops, and leaves a fading scar. */
    private static void riftCut(FxDraw d, FxEffect e, Vec3 pos, float age, float[] color, float k, float view, Accents accents) {
        if (e.extra == null || e.extra.length < 6) return;
        Vec3 axis = new Vec3(e.extra[0], e.extra[1], e.extra[2]), right = new Vec3(e.extra[3], e.extra[4], e.extra[5]);
        Vec3 normal = right.cross(axis).normalize();
        RiftProfile profile = e.has(GemVisuals.FLAG_SLASH) ? RiftProfile.SLASH : RiftProfile.GEM;
        double size = profile.halfWidth() / RiftProfile.GEM.halfWidth();
        double length = e.radius2, start = Math.min(profile.start(), length);
        float travel = (float) ((length - start) / profile.speed());
        double lead = Math.min(length, start + profile.speed() * age);
        Vec3 c = pos.add(axis.scale(lead)), tail = pos.add(axis.scale(start));
        double width = profile.halfWidth(lead), height = profile.halfHeight(lead);
        float[] hot = Fx.mix(color, Fx.WHITE, 0.7);
        float closing = Fx.clamp01((age - travel) / 12);
        // The scar: a dark seam with a thin bright core and crackling, fading after the rift has gone.
        float scar = Fx.fade((age - travel) / profile.scarTicks()) * k;
        if (lead - start > 0.5) {
            d.beam(FxLayer.SMOKE, tail, c, height * 1.5, Fx.rgb(0.05, 0.01, 0.1), 0.8f * scar, d.time * 0.05f, d.time * 0.05f + 10);
            d.beam(FxLayer.BAND, tail, c, 0.35 * size, color, 0.7f * scar, d.time * 0.2f, d.time * 0.2f + 14);
            if (age < travel + 30)
                d.lightning(tail, c, e.seed ^ ((long) age / 3), 0.1, color, 0.6f * Fx.fade((age - travel) / 30) * k, 14);
        }
        if (closing < 1) {
            float open = 1 - Fx.easeIn(closing);
            riftBody(d, e, c, axis, right, normal, width * (1 + 0.2 * closing), height * Math.max(0.03, open), color, k, open);
            warp(d, accents, c, right, normal, width, height, open * view * k * (float) size);
        }
        if (closing > 0 && closing < 1) {
            // It snaps shut with a flash.
            float f = 1 - closing;
            d.billboard(FxLayer.DISC, c, 7 * size * f, hot, f * k * d.flash, 0);
            crescentLine(d, c, axis, right, normal, width, 1, 0.3, hot, f * k);
            accents.flash(0.14f * (float) (size * size) * f * view, Fx.rgb(0.75, 0.55, 1.0));
        }
    }

    /** The opening itself, its backward wake, and streaks of warped space being dragged into it. */
    private static void riftBody(FxDraw d, FxEffect e, Vec3 c, Vec3 axis, Vec3 right, Vec3 normal, double width, double height,
                                 float[] color, float k, float open) {
        Vec3 bend = crescentBend(axis, normal, width);
        d.lens(c, right.scale(width), normal.scale(height), bend, color, k, 44);
        // A flat sheet through the same center line keeps the crescent's outline visible from above.
        d.lens(c, right.scale(width), axis.scale(height * 0.9), bend, color, 0.8f * open * k, 44);
        int streaks = Math.round(16 * d.detail);
        for (int i = 0; i < streaks; i++) {
            double angle = Fx.unit(e.seed, i, 21) * Math.PI * 2, depth = (Fx.unit(e.seed, i, 22) - 0.5) * 8;
            double phase = (d.time * (0.05 + 0.05 * Fx.unit(e.seed, i, 23)) + Fx.unit(e.seed, i, 24)) % 1.0;
            Vec3 out = right.scale(Math.cos(angle) * (width + 5)).add(normal.scale(Math.sin(angle) * (height + 5))).add(axis.scale(depth));
            float a = Fx.window(phase, 0.25, 0.8) * 0.75f * open * k;
            d.beam(FxLayer.BAND, c.add(out.scale(1 - phase)), c.add(out.scale((1 - phase) * 0.72)), 0.14, color, a, 0, 1);
        }
    }

    private static Vec3 crescentBend(Vec3 axis, Vec3 normal, double width) {
        return axis.scale(-width * GemTuning.VOID_TIP_SWEEP).add(normal.scale(-width * GemTuning.VOID_TIP_DROOP));
    }

    /** The point on the crescent's center line at {@code x} (-1 and 1 are its tips). */
    private static Vec3 crescentPoint(Vec3 c, Vec3 axis, Vec3 right, Vec3 normal, double width, double x) {
        return c.add(right.scale(width * x)).add(crescentBend(axis, normal, width).scale(x * x));
    }

    /** A bright line along the crescent's center line, from one tip to {@code end}. */
    private static void crescentLine(FxDraw d, Vec3 c, Vec3 axis, Vec3 right, Vec3 normal, double width, double end,
                                     double thickness, float[] hot, float alpha) {
        int segments = 14;
        for (int i = 0; i < segments; i++) {
            double x0 = -1 + (end + 1) * i / segments, x1 = -1 + (end + 1) * (i + 1) / segments;
            // Thin at the tips, like the opening it becomes.
            double taper = Math.max(0.15, 1 - x0 * x0);
            Vec3 a = crescentPoint(c, axis, right, normal, width, x0), b = crescentPoint(c, axis, right, normal, width, x1);
            d.beam(FxLayer.ARC, a, b, thickness * taper, hot, alpha, d.time * 0.6f, d.time * 0.6f + 1);
            d.beam(FxLayer.BAND, a, b, thickness * 4 * taper, hot, 0.6f * alpha, 0, 1);
        }
    }

    /** Asks for the screen to be lensed around the rift, if it is the strongest one and in front of the camera. */
    static void warp(FxDraw d, Accents accents, Vec3 c, Vec3 right, Vec3 normal, double width, double height, float strength) {
        if (strength <= accents.warp) return;
        // Up close (inside it, or flying over it) the bend would swallow the whole view: it fades out instead.
        double size = Math.max(width, height), distance = d.camera().distanceTo(c);
        strength *= (float) Fx.clamp01((distance - size * 1.2) / (size * 1.5));
        if (strength <= accents.warp) return;
        float[] center = d.project(c), tip = d.project(c.add(right.scale(width))), top = d.project(c.add(normal.scale(height)));
        if (center == null || tip == null || top == null) return;
        float aspect = d.aspect();
        float tx = (tip[0] - center[0]) * aspect, ty = tip[1] - center[1];
        float ux = (top[0] - center[0]) * aspect, uy = top[1] - center[1];
        // Strongest straight ahead, easing off smoothly the farther from the middle of the view it is, and gone by about
        // the screen's edge. Measured as an angle, not on screen: near the edge of view a point's place on screen and its
        // size there run off toward infinity, and the bend went with them, stretching the whole picture.
        double angular = Math.atan(size / Math.max(0.1, distance));
        float fade = Fx.clamp01(1 - (d.offAxis(c) - 0.12 - 0.3 * angular) / 0.75);
        strength *= fade * fade * (3 - 2 * fade);
        if (strength <= accents.warp) return;
        accents.warp = strength;
        accents.warpX = center[0];
        accents.warpY = center[1];
        accents.warpWidth = Math.max(0.01f, Math.min(2f, (float) Math.hypot(tx, ty)));
        accents.warpHeight = Math.max(0.01f, Math.min(1f, (float) Math.hypot(ux, uy)));
        accents.warpRoll = (float) Math.atan2(ty, tx);
    }

    /** Real models of swallowed blocks (x, y, z, block state id per block) tumbling into the moving rift and shrinking. */
    private static void swallowed(FxDraw d, FxEffect e, Vec3 pos, float age, float t) {
        if (e.extra == null || t >= 1) return;
        int step = d.detail < 0.6f ? 2 : 1;
        float pull = Fx.easeIn(t);
        Vec3 target = pos.add(e.aux.scale(age));
        for (int i = 0; i + 3 < e.extra.length; i += 4 * step) {
            BlockState state = Block.stateById((int) e.extra[i + 3]);
            Vec3 from = pos.add(e.extra[i], e.extra[i + 1], e.extra[i + 2]);
            float spin = (float) (Fx.unit(e.seed, i, 31) - 0.5) * 0.9f * age;
            d.block(state, from.lerp(target, pull), 1 - 0.85f * pull, spin, spin * 0.7f);
        }
    }

    /** Celestial Sapphire: a concentrated orbital lance, sharp rings, a brilliant flash and an electric afterglow. */
    private static void celestial(FxDraw d, FxEffect e, Vec3 pos, float age, float[] color, float k, float view, Accents accents) {
        float[] hot = Fx.mix(color, Fx.WHITE, 0.65);
        if (age < 22) {
            float f = Fx.fade(age / 22);
            d.beam(FxLayer.ARC, pos.add(0, 72, 0), pos, 0.4 + 3.4 * f, hot, f * k, d.time * 0.4f, d.time * 0.4f + 14);
            d.beam(FxLayer.BAND, pos.add(0, 72, 0), pos, 9.0 * f, color, 0.45f * f * k, 0, 6);
        }
        for (int i = 0; i < 3; i++) {
            float a = age - i * 3;
            if (a < 0 || a > 16) continue;
            double r = e.radius * Fx.easeOut(a / 16);
            float f = Fx.fade(a / 16);
            d.ring(FxLayer.ARC, pos, r - 0.25, r + 0.25, 0.25 + i * 0.1, hot, f * k, d.time * 0.5f, 120);
            d.ring(FxLayer.BAND, pos, r - 1.2, r + 1.2, 0.2, color, 0.55f * f * k, 0, 120);
        }
        if (age < 8) {
            float f = Fx.fade(age / 8);
            d.billboard(FxLayer.DISC, pos.add(0, 1.5, 0), 16 * Math.sqrt(f), Fx.WHITE, f * k * d.flash, 0);
            accents.flash(0.55f * f * view, Fx.rgb(0.8, 0.9, 1.0));
        }
        float glow = Fx.fade(age / e.duration);
        d.ground(FxLayer.DISC, pos, 9, 0.08, color, 0.6f * glow * k, d.time * 0.02f, false);
        if (age < 55) {
            float f = Fx.fade(age / 55);
            long roll = e.seed ^ ((long) age / 3);
            int arcs = Math.round(6 * d.detail);
            for (int i = 0; i < arcs; i++) {
                double a = Fx.unit(roll, i, 3) * Math.PI * 2, r = 4 + Fx.unit(roll, i, 4) * 7;
                d.lightning(pos.add(0, 0.3, 0), pos.add(Math.cos(a) * r, 0.2 + Fx.unit(roll, i, 5), Math.sin(a) * r), roll + i, 0.1, hot, 0.8f * f * k, 6);
            }
        }
        CraterProfile crater = e.crater();
        if (crater != null) craterRim(d, crater, e.radius2, pos, hot, color, 0.75f * glow * k, false);
    }

    /**
     * Apocalyptic Ruby: a heavy, darker detonation. Forceful shock dome and front, layered hot core, a rising
     * mushroom plume with a glowing underside, ballistic ember streaks, and a lingering scorched glass impression.
     */
    private static void apocalypse(FxDraw d, FxEffect e, Vec3 pos, float age, float k, float view, Accents accents) {
        float[] white = Fx.rgb(1.0, 0.92, 0.75), orange = Fx.rgb(1.0, 0.42, 0.08), ember = Fx.rgb(1.0, 0.55, 0.15);
        float[] smoke = Fx.rgb(0.16, 0.09, 0.07), ash = Fx.rgb(0.32, 0.26, 0.24);
        // The Apocalypse Blade's slam is the same blast at a smaller size.
        float s = e.radius / (float) GemTuning.NUKE_EDGE_RADIUS;
        // Shock dome and ground front.
        if (age < 40) {
            double r = e.radius * Fx.easeOut(age / 40);
            float f = Fx.fade(age / 40);
            d.sphere(FxLayer.BAND, pos, r, true, Fx.mix(white, orange, age / 40), 0.8f * f * k, d.time * 0.1f, 48);
            d.ring(FxLayer.BAND, pos, Math.max(0, r - 2.5 * s), r + 0.8 * s, 0.2, white, 0.9f * f * k, d.time * 0.2f, 128);
            d.ring(FxLayer.SMOKE, pos, Math.max(0, r - 6 * s), r + 1.5 * s, 0.6, ash, 0.6f * f * k, d.time * 0.05f, 96);
        }
        // Layered hot core.
        if (age < 70) {
            float f = Fx.fade(age / 70);
            float swell = Fx.easeOut(age / 18);
            Vec3 core = pos.add(0, (2 + 4 * swell) * s, 0);
            d.billboard(FxLayer.DISC, core, (10 + 16 * swell) * f * s, white, f * k * d.flash, 0);
            d.sphere(FxLayer.BAND, core, (5 + 7 * swell) * s, false, orange, 0.7f * f * k, d.time * 0.05f, 32);
            d.sphere(FxLayer.SMOKE, core, (7 + 8 * swell) * s, false, Fx.rgb(0.35, 0.08, 0.04), 0.5f * f * k, d.time * 0.03f, 32);
        }
        // Mushroom plume: stem and cap rise and darken, then drift apart.
        if (age < 480) {
            float rise = Fx.easeOut(age / 120);
            float life = Fx.fade((age - (Math.min(480, e.duration) - 180)) / 180);
            double height = 34 * rise * s;
            Vec3 cap = pos.add(0, height, 0);
            double capR = (6 + 10 * Fx.easeOut(age / 140)) * s;
            d.wall(FxLayer.SMOKE, pos, 5.5 * s, 3.2 * s, 0, height, smoke, 0.85f * life * k, d.time * 0.03f, 0.25f, 32);
            d.beam(FxLayer.BAND, pos, cap, 3.5 * s, orange, 0.5f * Fx.fade(age / 160) * k, d.time * 0.1f, d.time * 0.1f + 6);
            d.sphere(FxLayer.SMOKE, cap, capR, false, Fx.mix(Fx.rgb(0.45, 0.14, 0.08), smoke, age / 200), 0.9f * life * k, d.time * 0.02f, 32);
            d.ring(FxLayer.BAND, cap.add(0, -capR * 0.45, 0), capR * 0.3, capR * 0.95, 0, orange, 0.55f * Fx.fade(age / 220) * k, d.time * 0.04f, 48);
            d.ring(FxLayer.SMOKE, pos, 4 * s, (14 + 6 * rise) * s, 0.8, ash, 0.6f * life * k, d.time * 0.02f, 64);
        }
        // Ember streaks: deterministic ballistic arcs drawn as glowing ribbons.
        int embers = Math.round(56 * d.detail);
        for (int i = 0; i < embers; i++) {
            double life = 40 + 50 * Fx.unit(e.seed, i, 11);
            if (age > life) continue;
            double theta = Fx.unit(e.seed, i, 12) * Math.PI * 2, elev = 0.35 + 0.9 * Fx.unit(e.seed, i, 13);
            double speed = (0.7 + 0.9 * Fx.unit(e.seed, i, 14)) * Math.sqrt(s);
            Vec3 v = new Vec3(Math.cos(theta) * Math.cos(elev), Math.sin(elev), Math.sin(theta) * Math.cos(elev)).scale(speed);
            Vec3 p1 = ballistic(pos, v, age), p0 = ballistic(pos, v, Math.max(0, age - 4));
            d.beam(FxLayer.BAND, p0, p1, 0.35 * Math.sqrt(s), ember, Fx.fade(age / life) * k, 0, 1);
        }
        // Scorched ground and black glass rim (lingers, then fades over the last ten seconds).
        float scorch = Fx.window(age / e.duration, 0.01, 0.83) * k;
        double scorchR = Math.max(e.radius2, 8) + 4;
        d.ring(FxLayer.SMOKE, pos, 0.2, scorchR, 0.06, Fx.rgb(0.04, 0.03, 0.03), 0.85f * scorch, d.time * 0.002f, 64);
        d.ground(FxLayer.DISC, pos, Math.max(4, e.radius2 * 0.6), 0.05, Fx.rgb(0.9, 0.2, 0.05), 0.5f * Fx.fade(age / 360) * k, 0, false);
        CraterProfile crater = e.crater();
        if (crater != null) craterRim(d, crater, e.radius2, pos, Fx.rgb(0.55, 0.2, 0.75), orange, 0.6f * scorch, true);
        // Accents: a dimmer, redder flash than the Sapphire and a lasting heat shimmer.
        if (age < 12) accents.flash(0.42f * Fx.fade(age / 12) * view, Fx.rgb(1.0, 0.6, 0.35));
        if (age < 220) accents.heat = Math.max(accents.heat, 0.8f * Fx.fade(age / 220) * view * Math.min(1f, s * 2));
    }

    private static Vec3 ballistic(Vec3 origin, Vec3 v, double t) {
        return origin.add(v.x * t, v.y * t - 0.012 * t * t, v.z * t);
    }

    /**
     * The jagged rim and radial fractures of a crater, from the same {@link CraterProfile} the server carved. The rim
     * is clipped to the radius actually carved, so the outline matches the terrain even when a budget stopped early.
     */
    private static void craterRim(FxDraw d, CraterProfile crater, float carved, Vec3 pos, float[] rim, float[] fracture,
                                  float alpha, boolean glass) {
        if (alpha <= 0.002f || carved <= 0) return;
        Vec3 surface = new Vec3(pos.x, Math.floor(pos.y) + 0.05, pos.z);
        d.jaggedRing(FxLayer.BAND, surface, a -> Math.min(crater.rimRadius(a), carved), glass ? 0.7 : 0.45, 0.08,
                rim, alpha, d.time * 0.02f, 120);
        for (double angle : crater.spokeAngles()) {
            double from = Math.min(crater.rimRadius(angle), carved) * 0.35, to = Math.min(crater.radius, carved);
            if (to <= from) continue;
            Vec3 a = surface.add(Math.cos(angle) * from, 0.08, Math.sin(angle) * from);
            Vec3 b = surface.add(Math.cos(angle) * to, 0.08, Math.sin(angle) * to);
            d.beam(FxLayer.BAND, a, b, 0.6, fracture, alpha * 0.8f, 0, 4);
        }
    }

    // ------------------------------------------------------------------ persistent zones

    private static void zone(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view,
                             Vec3 camera, Accents accents) {
        float life = Fx.window(t, 0.05, 0.85) * k;
        switch (e.gem) {
            case FROST_TOPAZ -> {
                d.ground(FxLayer.DISC, pos, e.radius, 0.06, color, 0.35f * life, d.time * 0.005f, true);
                d.sphere(FxLayer.BAND, pos, e.radius, true, Fx.mix(color, Fx.WHITE, 0.4), 0.22f * life, d.time * 0.01f, 40);
                d.ring(FxLayer.BAND, pos, e.radius - 0.5, e.radius + 0.5, 0.12, color, 0.6f * life, d.time * 0.02f, 96);
                d.ring(FxLayer.SMOKE, pos, e.radius * 0.55, e.radius * 0.95, 1.4, Fx.rgb(0.88, 0.95, 1.0), 0.28f * life, d.time * 0.04f, 64);
            }
            case SHADOW_AMETHYST -> {
                d.ring(FxLayer.SMOKE, pos, 0.5, e.radius, 0.3, Fx.rgb(0.08, 0.02, 0.12), 0.6f * life, -d.time * 0.06f, 64);
                for (int i = 1; i <= 4; i++) {
                    double r = e.radius * i / 4.0;
                    d.ring(FxLayer.BAND, pos, r - 0.25, r + 0.25, 0.35, color, (0.25f + 0.1f * i) * life, -d.time * (0.25f / i), 64);
                }
                Vec3 core = pos.add(0, 1.2, 0);
                d.sphere(FxLayer.SMOKE, core, 1.6, false, Fx.rgb(0.02, 0.0, 0.04), 0.95f * life, d.time * 0.1f, 20);
                d.billboard(FxLayer.DISC, core, 3.2, color, 0.7f * life, d.time * 0.05f);
                d.ring(FxLayer.BAND, pos, e.radius - 0.4, e.radius + 0.4, 0.12, color, 0.5f * life, d.time * 0.02f, 96);
            }
            case TECTONIC_JADE -> {
                for (int i = 0; i < 3; i++) {
                    float a = age - i * 20;
                    if (a < 0 || a > 20) continue;
                    double r = e.radius * Fx.easeOut(a / 20);
                    float f = Fx.fade(a / 20) * k;
                    d.ring(FxLayer.BAND, pos, Math.max(0, r - 1.2), r + 1.2, 0.15, color, 0.85f * f, d.time * 0.1f, 112);
                    d.ring(FxLayer.SMOKE, pos, Math.max(0, r - 2.5), r + 2.5, 0.5, Fx.rgb(0.45, 0.37, 0.27), 0.5f * f, d.time * 0.05f, 96);
                }
                float glow = Fx.fade(t) * k;
                if (e.extra != null) {
                    for (int i = 0; i + 3 < e.extra.length; i += 4) {
                        Vec3 a = pos.add(e.extra[i], 0.05, e.extra[i + 1]);
                        Vec3 b = pos.add(e.extra[i + 2], 0.05, e.extra[i + 3]);
                        d.beam(FxLayer.BAND, a, b, 0.7, color, 0.8f * glow, 0, 3);
                    }
                }
            }
            case WIND_SAPPHIRE -> {
                double height = e.extra(0, 14);
                double eye = e.extra(1, 2);
                int layers = 6;
                for (int i = 0; i < layers; i++) {
                    double y0 = height * i / layers, y1 = height * (i + 1) / layers;
                    double r0 = eye + (e.radius - eye) * i / layers, r1 = eye + (e.radius - eye) * (i + 1) / layers;
                    d.wall(FxLayer.SMOKE, pos, r0, r1, y0, y1, Fx.rgb(0.82, 0.86, 0.9), 0.35f * life, d.time * 0.08f + i, 0.6f, 40);
                    d.wall(FxLayer.BAND, pos, r0 * 0.9, r1 * 0.9, y0, y1, color, 0.18f * life, d.time * 0.25f + i * 2, 0.9f, 40);
                }
                d.ring(FxLayer.SMOKE, pos, e.radius * 0.6, e.radius + 1.5, 0.2, Fx.rgb(0.6, 0.55, 0.48), 0.4f * life, d.time * 0.05f, 48);
            }
            case TIME_QUARTZ -> {
                d.sphere(FxLayer.BAND, pos, e.radius, false, color, 0.45f * life, d.time * 0.004f, 48);
                d.ground(FxLayer.DISC, pos, e.radius, 0.06, color, 0.5f * life, d.time * 0.003f, true);
                d.ring(FxLayer.BAND, pos, e.radius * 0.92 - 0.2, e.radius * 0.92 + 0.2, 0.1, color, 0.6f * life, 0, 96);
                clockHands(d, pos, e.radius * 0.85, color, 0.8f * life, age * 0.5f);
                if (camera.distanceTo(pos) < e.radius) accents.desaturate = Math.max(accents.desaturate, 0.65f * life);
            }
            default -> {}
        }
    }

    static void clockHands(FxDraw d, Vec3 pos, double length, float[] color, float alpha, float spin) {
        double minute = Math.toRadians(spin * 6), hour = minute / 12;
        Vec3 c = pos.add(0, 0.15, 0);
        d.beam(FxLayer.BAND, c, c.add(Math.cos(minute) * length, 0, Math.sin(minute) * length), 0.5, color, alpha, 0, 4);
        d.beam(FxLayer.BAND, c, c.add(Math.cos(hour) * length * 0.6, 0, Math.sin(hour) * length * 0.6), 0.8, color, alpha, 0, 2);
    }

    // ------------------------------------------------------------------ arcs and procs

    private static void arc(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k) {
        if (e.extra == null || e.extra.length < 6) return;
        float f = Fx.fade(t) * k;
        float[] hot = Fx.mix(color, Fx.WHITE, 0.5);
        long roll = e.seed ^ ((long) age / 2);
        for (int i = 0; i + 5 < e.extra.length; i += 3) {
            Vec3 a = pos.add(e.extra[i], e.extra[i + 1], e.extra[i + 2]);
            Vec3 b = pos.add(e.extra[i + 3], e.extra[i + 4], e.extra[i + 5]);
            d.lightning(a, b, roll + i, 0.18, hot, f, 8);
            d.billboard(FxLayer.DISC, b, 1.2, color, 0.8f * f, 0);
        }
        if (e.has(GemVisuals.FLAG_ABSORBED)) {
            int last = e.extra.length - 3;
            d.billboard(FxLayer.DISC, pos.add(e.extra[last], e.extra[last + 1], e.extra[last + 2]), 2.0, Fx.rgb(1.0, 0.75, 0.4), f, 0);
        }
    }

    private static void proc(FxDraw d, FxEffect e, Vec3 pos, float t, float[] color, float k) {
        float f = Fx.fade(t) * k;
        if (e.radius2 > 0 && e.aux.lengthSqr() > 0) { // a line along the ground (Enhanced Tectonic Jade fault line)
            d.beam(FxLayer.BAND, pos.add(0, 0.1, 0), pos.add(e.aux).add(0, 0.1, 0), e.radius, color, 0.8f * f, 0, 4);
            return;
        }
        double size = Math.max(0.4, e.radius);
        d.billboard(FxLayer.DISC, pos, size * 1.4, Fx.mix(color, Fx.WHITE, 0.3), f * d.flash, (float) (e.seed % 7));
        double r = size * 2.2 * Fx.easeOut(t);
        d.ring(FxLayer.BAND, pos.add(0, -0.4, 0), Math.max(0, r - 0.25), r + 0.25, 0, color, 0.8f * f, 0, 32);
    }

    /** Small glow at the hand of a player holding a catastrophe gem (no server traffic involved). */
    /**
     * The glow of a gem in hand, in the gem's own colour. An enhanced gem's is larger, with a bright heart turning the
     * other way, so the two read apart without the enhanced ones all sharing one colour.
     */
    static void heldAura(FxDraw d, Vec3 hand, CatastropheGem gem, boolean enhanced, float time) {
        float k = Fx.intensity(gem);
        if (k <= 0) return;
        float pulse = 0.6f + 0.4f * (float) Math.sin(time * 0.15);
        float[] color = Fx.color(gem);
        if (!enhanced) {
            d.billboard(FxLayer.DISC, hand, 0.32, color, 0.65f * pulse * k, time * 0.03f);
            return;
        }
        d.billboard(FxLayer.DISC, hand, 0.42, color, 0.6f * pulse * k, time * 0.03f);
        d.billboard(FxLayer.DISC, hand, 0.2, Fx.mix(color, Fx.WHITE, 0.55), 0.55f * (1.3f - 0.3f * pulse) * k, -time * 0.05f);
    }
}
