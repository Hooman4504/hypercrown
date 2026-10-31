package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.CraterProfile;
import com.hooman.hypercrown.gem.GemVisuals;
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

        void flash(float amount, float[] color) {
            if (amount > flash) { flash = amount; flashColor = color; }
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
        }
        if (e.has(GemVisuals.FLAG_ENHANCED) && (e.kind == GemVisuals.Kind.BURST || e.kind == GemVisuals.Kind.ZONE) && age < 30) {
            float a = Fx.fade(age / 30) * 0.7f * intensity;
            d.ring(FxLayer.BAND, pos, 1.0 + age * 0.12, 1.6 + age * 0.12, 0.3, Fx.rgb(0.85, 0.5, 1.0), a, d.time * 0.05f, 48);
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
            case VOID_EMERALD -> {
                // The cut's path draws itself out and flickers.
                double reach = Math.sqrt(Math.max(0.05, t));
                Vec3 end = pos.add(e.aux.scale(reach));
                float flicker = 0.7f + 0.3f * (float) Math.sin(d.time * 1.7);
                d.beam(FxLayer.BAND, pos.add(e.aux.normalize().scale(1.2)), end, 0.15 + 0.5 * t, color, 0.8f * flicker * k, d.time * 0.4f, d.time * 0.4f + 10);
            }
            case THUNDER_DIAMOND -> {
                // A crackling aim line along the shot.
                Vec3 dir = e.aux.normalize();
                double shown = Math.min(e.aux.length(), 48);
                d.beam(FxLayer.ARC, pos.add(dir.scale(1.2)), pos.add(dir.scale(shown)), 0.12 + 0.2 * t, Fx.mix(color, Fx.WHITE, 0.4), (0.5f + 0.5f * t) * k, d.time * 0.6f, d.time * 0.6f + 20);
            }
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
            case APOCALYPTIC_RUBY -> apocalypse(d, e, pos, age, k, view, accents);
            case VOID_EMERALD -> {
                Vec3 end = pos.add(e.aux);
                if (age < 10) d.beam(FxLayer.BAND, pos, end, 5.0 * Fx.fade(age / 10), Fx.mix(color, Fx.WHITE, 0.5), 0.9f * k, 0, 12);
                float linger = Fx.window(t, 0.02, 0.6) * k;
                d.beam(FxLayer.SMOKE, pos, end, 1.6, Fx.rgb(0.1, 0.02, 0.18), 0.85f * linger, d.time * 0.05f, d.time * 0.05f + 10);
                d.beam(FxLayer.BAND, pos, end, 0.35, color, 0.7f * linger, d.time * 0.2f, d.time * 0.2f + 14);
                if (age < 60) d.lightning(pos, end, e.seed ^ ((long) age / 3), 0.12, color, 0.6f * Fx.fade(age / 60) * k, 14);
            }
            case THUNDER_DIAMOND -> {
                Vec3 end = pos.add(e.aux);
                float f = Fx.fade(age / e.duration);
                float[] hot = Fx.mix(color, Fx.WHITE, 0.6);
                d.beam(FxLayer.ARC, pos, end, 0.15 + 1.2 * f, hot, f * k, d.time * 0.5f, d.time * 0.5f + 30);
                d.beam(FxLayer.BAND, pos, end, 3.0 * f, color, 0.5f * f * k, 0, 10);
                helix(d, pos, end, 1.0 + age * 0.08, color, 0.6f * f * k, age * 0.4f);
                d.billboard(FxLayer.DISC, pos.add(e.aux.normalize().scale(1.5)), 2.5 * f, hot, f * k * d.flash, 0);
                accents.flash(0.12f * f * view, Fx.rgb(0.7, 0.9, 1.0));
            }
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
        // Shock dome and ground front.
        if (age < 40) {
            double r = e.radius * Fx.easeOut(age / 40);
            float f = Fx.fade(age / 40);
            d.sphere(FxLayer.BAND, pos, r, true, Fx.mix(white, orange, age / 40), 0.8f * f * k, d.time * 0.1f, 48);
            d.ring(FxLayer.BAND, pos, Math.max(0, r - 2.5), r + 0.8, 0.2, white, 0.9f * f * k, d.time * 0.2f, 128);
            d.ring(FxLayer.SMOKE, pos, Math.max(0, r - 6), r + 1.5, 0.6, ash, 0.6f * f * k, d.time * 0.05f, 96);
        }
        // Layered hot core.
        if (age < 70) {
            float f = Fx.fade(age / 70);
            float swell = Fx.easeOut(age / 18);
            Vec3 core = pos.add(0, 2 + 4 * swell, 0);
            d.billboard(FxLayer.DISC, core, (10 + 16 * swell) * f, white, f * k * d.flash, 0);
            d.sphere(FxLayer.BAND, core, 5 + 7 * swell, false, orange, 0.7f * f * k, d.time * 0.05f, 32);
            d.sphere(FxLayer.SMOKE, core, 7 + 8 * swell, false, Fx.rgb(0.35, 0.08, 0.04), 0.5f * f * k, d.time * 0.03f, 32);
        }
        // Mushroom plume: stem and cap rise and darken, then drift apart.
        if (age < 480) {
            float rise = Fx.easeOut(age / 120);
            float life = Fx.fade((age - 300) / 180);
            double height = 34 * rise;
            Vec3 cap = pos.add(0, height, 0);
            double capR = 6 + 10 * Fx.easeOut(age / 140);
            d.wall(FxLayer.SMOKE, pos, 5.5, 3.2, 0, height, smoke, 0.85f * life * k, d.time * 0.03f, 0.25f, 32);
            d.beam(FxLayer.BAND, pos, cap, 3.5, orange, 0.5f * Fx.fade(age / 160) * k, d.time * 0.1f, d.time * 0.1f + 6);
            d.sphere(FxLayer.SMOKE, cap, capR, false, Fx.mix(Fx.rgb(0.45, 0.14, 0.08), smoke, age / 200), 0.9f * life * k, d.time * 0.02f, 32);
            d.ring(FxLayer.BAND, cap.add(0, -capR * 0.45, 0), capR * 0.3, capR * 0.95, 0, orange, 0.55f * Fx.fade(age / 220) * k, d.time * 0.04f, 48);
            d.ring(FxLayer.SMOKE, pos, 4, 14 + 6 * rise, 0.8, ash, 0.6f * life * k, d.time * 0.02f, 64);
        }
        // Ember streaks: deterministic ballistic arcs drawn as glowing ribbons.
        int embers = Math.round(56 * d.detail);
        for (int i = 0; i < embers; i++) {
            double life = 40 + 50 * Fx.unit(e.seed, i, 11);
            if (age > life) continue;
            double theta = Fx.unit(e.seed, i, 12) * Math.PI * 2, elev = 0.35 + 0.9 * Fx.unit(e.seed, i, 13);
            double speed = 0.7 + 0.9 * Fx.unit(e.seed, i, 14);
            Vec3 v = new Vec3(Math.cos(theta) * Math.cos(elev), Math.sin(elev), Math.sin(theta) * Math.cos(elev)).scale(speed);
            Vec3 p1 = ballistic(pos, v, age), p0 = ballistic(pos, v, Math.max(0, age - 4));
            d.beam(FxLayer.BAND, p0, p1, 0.35, ember, Fx.fade(age / life) * k, 0, 1);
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
        if (age < 220) accents.heat = Math.max(accents.heat, 0.8f * Fx.fade(age / 220) * view);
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

    private static void helix(FxDraw d, Vec3 a, Vec3 b, double radius, float[] color, float alpha, float phase) {
        Vec3 axis = b.subtract(a);
        double length = axis.length();
        if (length < 1) return;
        Vec3 dir = axis.normalize();
        Vec3 p1 = dir.cross(new Vec3(0, 1, 0));
        if (p1.lengthSqr() < 1e-6) p1 = new Vec3(1, 0, 0);
        p1 = p1.normalize();
        Vec3 p2 = dir.cross(p1);
        int steps = Math.min(160, (int) (length * 1.5 * d.detail));
        Vec3 prev = null;
        for (int i = 0; i <= steps; i++) {
            double s = (double) i / steps, ang = s * length * 0.7 + phase;
            Vec3 p = a.add(dir.scale(s * length)).add(p1.scale(Math.cos(ang) * radius)).add(p2.scale(Math.sin(ang) * radius));
            if (prev != null) d.beam(FxLayer.BAND, prev, p, 0.25, color, alpha, (float) s * 4, (float) s * 4 + 0.2f);
            prev = p;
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

    private static void clockHands(FxDraw d, Vec3 pos, double length, float[] color, float alpha, float spin) {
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
        if (e.radius2 > 0 && e.aux.lengthSqr() > 0) { // a line along the ground (Tectonic Breaker fault line)
            d.beam(FxLayer.BAND, pos.add(0, 0.1, 0), pos.add(e.aux).add(0, 0.1, 0), e.radius, color, 0.8f * f, 0, 4);
            return;
        }
        double size = Math.max(0.4, e.radius);
        d.billboard(FxLayer.DISC, pos, size * 1.4, Fx.mix(color, Fx.WHITE, 0.3), f * d.flash, (float) (e.seed % 7));
        double r = size * 2.2 * Fx.easeOut(t);
        d.ring(FxLayer.BAND, pos.add(0, -0.4, 0), Math.max(0, r - 0.25), r + 0.25, 0, color, 0.8f * f, 0, 32);
    }

    /** Small glow at the hand of a player holding a catastrophe gem (no server traffic involved). */
    static void heldAura(FxDraw d, Vec3 hand, CatastropheGem gem, boolean enhanced, float time) {
        float k = Fx.intensity(gem);
        if (k <= 0) return;
        float pulse = 0.6f + 0.4f * (float) Math.sin(time * 0.15);
        float[] color = enhanced ? Fx.rgb(0.85, 0.5, 1.0) : Fx.color(gem);
        d.billboard(FxLayer.DISC, hand, 0.32, color, 0.65f * pulse * k, time * 0.03f);
    }
}
