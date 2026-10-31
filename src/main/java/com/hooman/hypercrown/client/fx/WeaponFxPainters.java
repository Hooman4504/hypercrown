package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.client.weapon.WeaponClient;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.RiftShape;
import com.hooman.hypercrown.item.weapon.ApocalypseBladeItem;
import com.hooman.hypercrown.item.weapon.ChargedMeleeItem;
import com.hooman.hypercrown.item.weapon.HelioscopeItem;
import com.hooman.hypercrown.item.weapon.LastHourItem;
import com.hooman.hypercrown.weapon.SolarRay;
import com.hooman.hypercrown.weapon.WeaponTrace;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shader treatments for what the forged weapons do. Like {@link GemFxPainters}, events are pure functions of the server's
 * message and the time. The held effects (a charging railgun, the Helioscope's ray) need no message at all: every client
 * works them out from what it can already see of the wielder.
 */
final class WeaponFxPainters {
    private static final double HELD_RANGE = 96;

    private WeaponFxPainters() {}

    static void paint(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view, GemFxPainters.Accents accents) {
        int mode = Math.round(e.radius2);
        switch (e.gem) {
            case CELESTIAL_SAPPHIRE -> starShell(d, e, pos, age, t, color, k);
            case APOCALYPTIC_RUBY -> {
                if (mode == WeaponTuning.MODE_BLAZE_ARC) blazeArc(d, e, pos, age, t, k);
                else fireball(d, e, pos, t, k);
            }
            case FROST_TOPAZ -> shardWave(d, e, pos, age, color, k);
            case SHADOW_AMETHYST -> {
                if (mode == WeaponTuning.MODE_HOLE) blackHole(d, e, pos, age, t, color, k, view, accents);
                else holeBlast(d, e, pos, age, t, color, k, view, accents);
            }
            case TECTONIC_JADE -> quake(d, e, pos, age, t, color, k);
            case WIND_SAPPHIRE -> {
                if (mode == WeaponTuning.MODE_GUST) gust(d, e, pos, age, t, color, k);
                else airStep(d, e, pos, t, color, k);
            }
            case TIME_QUARTZ -> {
                switch (mode) {
                    case WeaponTuning.MODE_CLOCK -> clock(d, e, pos, age, t, color, k, accents);
                    case WeaponTuning.MODE_COLLAPSE -> collapse(d, e, pos, age, t, color, k, view, accents);
                    default -> echo(d, e, pos, t, color, k);
                }
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ Starcaster

    private static void starShell(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k) {
        float[] hot = Fx.mix(color, Fx.WHITE, 0.7);
        float f = Fx.fade(t);
        if (age < 7) {
            float fall = Fx.fade(age / 7);
            d.beam(FxLayer.ARC, pos.add(0, 40, 0), pos, 0.2 + 0.7 * fall, hot, fall * k, d.time * 0.5f, d.time * 0.5f + 8);
            d.beam(FxLayer.BAND, pos.add(0, 40, 0), pos, 2.4 * fall, color, 0.5f * fall * k, 0, 4);
        }
        d.billboard(FxLayer.DISC, pos.add(0, 0.8, 0), e.radius * 0.9 * f, hot, f * k * d.flash, 0);
        double r = e.radius * Fx.easeOut(t);
        d.ring(FxLayer.ARC, pos, Math.max(0, r - 0.2), r + 0.2, 0.2, hot, f * k, d.time * 0.5f, 56);
        d.ring(FxLayer.BAND, pos, Math.max(0, r - 0.7), r + 0.7, 0.15, color, 0.6f * f * k, 0, 56);
    }

    // ------------------------------------------------------------------ Apocalypse Blade

    /** A crescent of flame sweeping out from the wielder, in the plane of the swing. */
    private static void blazeArc(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float k) {
        Vec3 axis = e.aux.normalize(), right = RiftShape.rightOf(axis), normal = right.cross(axis).normalize();
        float[] white = Fx.rgb(1.0, 0.9, 0.6), orange = Fx.rgb(1.0, 0.42, 0.08), smoke = Fx.rgb(0.2, 0.09, 0.06);
        double radius = e.radius * Fx.easeOut(t * 1.4);
        float f = Fx.fade(t);
        double half = Math.toRadians(WeaponTuning.BLAZE_HALF_ANGLE);
        int pieces = 18;
        Vec3 last = null;
        for (int i = 0; i <= pieces; i++) {
            double x = (double) i / pieces * 2 - 1, a = x * half;
            // The sweep tilts as it goes, so it reads as a swing rather than a flat ring.
            Vec3 point = pos.add(axis.scale(Math.cos(a) * radius)).add(right.scale(Math.sin(a) * radius)).add(normal.scale(x * radius * 0.18));
            if (last != null) {
                double taper = Math.max(0.15, 1 - x * x);
                d.beam(FxLayer.SMOKE, last, point, 2.0 * taper, smoke, 0.35f * f * k, d.time * 0.05f, d.time * 0.05f + 1);
                d.beam(FxLayer.BAND, last, point, 1.4 * taper, orange, 0.85f * f * k, d.time * 0.3f, d.time * 0.3f + 1);
                d.beam(FxLayer.ARC, last, point, 0.35 * taper, white, f * k, d.time * 0.6f, d.time * 0.6f + 1);
            }
            last = point;
        }
    }

    private static void fireball(FxDraw d, FxEffect e, Vec3 pos, float t, float k) {
        float[] white = Fx.rgb(1.0, 0.9, 0.65), orange = Fx.rgb(1.0, 0.42, 0.08);
        float f = Fx.fade(t), grow = Fx.easeOut(t);
        d.billboard(FxLayer.DISC, pos, e.radius * 1.2 * f, white, f * k * d.flash, 0);
        d.sphere(FxLayer.BAND, pos, e.radius * grow, false, orange, 0.7f * f * k, d.time * 0.1f, 20);
        d.sphere(FxLayer.SMOKE, pos, e.radius * (0.5 + 0.7 * grow), false, Fx.rgb(0.22, 0.1, 0.07), 0.55f * f * k, d.time * 0.03f, 16);
    }

    // ------------------------------------------------------------------ Frostmaw

    /** The ring of shards from a rain-dive: a white front, with blades of ice flung outward where it has passed. */
    private static void shardWave(FxDraw d, FxEffect e, Vec3 pos, float age, float[] color, float k) {
        float[] hot = Fx.mix(color, Fx.WHITE, 0.7);
        double front = Math.min(e.radius, age * WeaponTuning.FROST_WAVE_SPEED);
        float life = Fx.fade((age - e.radius / WeaponTuning.FROST_WAVE_SPEED) / 18);
        d.ring(FxLayer.ARC, pos, Math.max(0, front - 0.25), front + 0.25, 0.15, hot, life * k, d.time * 0.4f, 72);
        d.ring(FxLayer.BAND, pos, Math.max(0, front - 1.2), front + 0.8, 0.1, color, 0.6f * life * k, 0, 72);
        d.ring(FxLayer.SMOKE, pos, Math.max(0, front - 2.5), front + 1, 0.5, Fx.rgb(0.85, 0.93, 1.0), 0.3f * life * k, d.time * 0.05f, 56);
        int shards = Math.round(46 * d.detail);
        for (int i = 0; i < shards; i++) {
            double reach = 1.5 + Fx.unit(e.seed, i, 61) * (e.radius - 1.5);
            float since = (float) (age - reach / WeaponTuning.FROST_WAVE_SPEED);
            if (since < 0 || since > 16) continue;
            double angle = Fx.unit(e.seed, i, 62) * Math.PI * 2;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 base = pos.add(out.scale(reach + since * 0.25)).add(0, since * 0.28 - 0.016 * since * since, 0);
            Vec3 tip = base.add(out.scale(0.55)).add(0, 1.1 + 0.8 * Fx.unit(e.seed, i, 63), 0);
            float f = Fx.fade(since / 16);
            d.beam(FxLayer.BAND, base, tip, 0.5, color, 0.8f * f * k, 0, 1);
            d.beam(FxLayer.ARC, base, tip, 0.14, hot, f * k, 0, 1);
        }
    }

    // ------------------------------------------------------------------ Event Horizon

    /** A dark core rimmed with light, a turning disk of matter, streaks falling in, and space bending around it. */
    private static void blackHole(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view, GemFxPainters.Accents accents) {
        float closing = Fx.clamp01((t - 0.92) / 0.08);
        double core = WeaponTuning.HOLE_HORIZON * Fx.easeOut(age / 14) * (1 - 0.92 * closing);
        float[] hot = Fx.mix(color, Fx.WHITE, 0.65);
        Vec3 toCamera = d.camera().subtract(pos).normalize();
        Vec3 right = RiftShape.rightOf(toCamera), up = right.cross(toCamera).normalize();
        d.sphere(FxLayer.SMOKE, pos, core, false, Fx.rgb(0, 0, 0), k, d.time * 0.1f, 28);
        d.sphere(FxLayer.SMOKE, pos, core * 0.96, false, Fx.rgb(0, 0, 0), k, -d.time * 0.1f, 28);
        d.hoop(FxLayer.ARC, pos, right, up, core * 1.02, core * 1.14, hot, k, d.time * 0.4f, 64);
        d.hoop(FxLayer.BAND, pos, right, up, core * 1.1, core * 1.55, color, 0.7f * k, -d.time * 0.3f, 64);
        // The disk tilts over time; two faces at slightly different angles give it depth.
        double tilt = 0.45 + 0.12 * Math.sin(d.time * 0.02);
        Vec3 a = new Vec3(Math.cos(d.time * 0.008), 0, Math.sin(d.time * 0.008));
        Vec3 b = a.cross(new Vec3(0, 1, 0)).scale(Math.cos(tilt)).add(0, Math.sin(tilt), 0);
        d.hoop(FxLayer.BAND, pos, a, b, core * 1.5, core * 3.8, color, 0.8f * k, -d.time * 0.35f, 72);
        d.hoop(FxLayer.ARC, pos, a, b, core * 1.5, core * 1.75, hot, 0.9f * k, -d.time * 0.6f, 72);
        d.hoop(FxLayer.SMOKE, pos, a, b, core * 2.8, core * 5, Fx.rgb(0.1, 0.03, 0.16), 0.5f * k, -d.time * 0.15f, 56);
        int streaks = Math.round(36 * d.detail);
        for (int i = 0; i < streaks; i++) {
            double phase = (d.time * (0.018 + 0.02 * Fx.unit(e.seed, i, 71)) + Fx.unit(e.seed, i, 72)) % 1.0;
            double lat = (Fx.unit(e.seed, i, 73) - 0.5) * Math.PI, lon = Fx.unit(e.seed, i, 74) * Math.PI * 2 + phase * 2.4;
            Vec3 dir = new Vec3(Math.cos(lat) * Math.cos(lon), Math.sin(lat), Math.cos(lat) * Math.sin(lon));
            double r = e.radius * (1 - phase), r2 = e.radius * (1 - phase) * 0.82;
            d.beam(FxLayer.BAND, pos.add(dir.scale(r)), pos.add(dir.scale(r2)), 0.1, color, Fx.window(phase, 0.3, 0.85) * 0.7f * k, 0, 1);
        }
        GemFxPainters.warp(d, accents, pos, right, up, core * 3.4, core * 3.4, 0.95f * view * k * (1 - closing));
    }

    private static void holeBlast(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view, GemFxPainters.Accents accents) {
        float[] hot = Fx.mix(color, Fx.WHITE, 0.7);
        float f = Fx.fade(t), grow = Fx.easeOut(t);
        d.billboard(FxLayer.DISC, pos, e.radius * 1.3 * Fx.fade(age / 8), Fx.WHITE, Fx.fade(age / 8) * k * d.flash, 0);
        d.sphere(FxLayer.BAND, pos, e.radius * grow, false, hot, 0.6f * f * k, d.time * 0.1f, 36);
        d.sphere(FxLayer.SMOKE, pos, e.radius * 0.8 * grow, false, Fx.rgb(0.1, 0.03, 0.16), 0.6f * f * k, d.time * 0.03f, 28);
        Vec3 a = new Vec3(1, 0, 0), b = new Vec3(0, 0, 1);
        double r = e.radius * 1.3 * grow;
        d.hoop(FxLayer.ARC, pos, a, b, Math.max(0, r - 0.3), r + 0.3, hot, f * k, d.time * 0.5f, 80);
        accents.flash(0.4f * Fx.fade(age / 7) * view, Fx.rgb(0.75, 0.5, 1.0));
    }

    // ------------------------------------------------------------------ Tectonic Breaker

    /** Rings through the ground and real blocks of it thrown up (extra: offset and state id per block). */
    private static void quake(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k) {
        float f = Fx.fade(t);
        for (int i = 0; i < 2; i++) {
            float a = age - i * 4;
            if (a < 0 || a > 16) continue;
            double r = e.radius * Fx.easeOut(a / 16);
            float g = Fx.fade(a / 16) * k;
            d.ring(FxLayer.BAND, pos, Math.max(0, r - 0.7), r + 0.7, 0.15, color, 0.85f * g, d.time * 0.1f, 64);
            d.ring(FxLayer.SMOKE, pos, Math.max(0, r - 1.8), r + 1.8, 0.5, Fx.rgb(0.45, 0.37, 0.27), 0.5f * g, d.time * 0.05f, 56);
        }
        if (age < 6) d.billboard(FxLayer.DISC, pos.add(0, 0.5, 0), e.radius * 0.5 * Fx.fade(age / 6), Fx.mix(color, Fx.WHITE, 0.6), Fx.fade(age / 6) * k * d.flash, 0);
        if (e.extra == null) return;
        int step = d.detail < 0.6f ? 2 : 1;
        for (int i = 0; i + 3 < e.extra.length; i += 4 * step) {
            Vec3 from = pos.add(e.extra[i], e.extra[i + 1], e.extra[i + 2]);
            Vec3 out = from.subtract(pos);
            out = out.horizontalDistanceSqr() < 0.01 ? Vec3.ZERO : new Vec3(out.x, 0, out.z).normalize();
            Vec3 v = out.scale(0.05 + 0.1 * Fx.unit(e.seed, i, 81)).add(0, 0.28 + 0.22 * Fx.unit(e.seed, i, 82), 0);
            Vec3 at = from.add(v.scale(age)).add(0, -0.022 * age * age, 0);
            float spin = (float) (Fx.unit(e.seed, i, 83) - 0.5) * 0.6f * age;
            d.block(Block.stateById((int) e.extra[i + 3]), at, 0.85f * f, spin, spin * 0.7f);
        }
    }

    // ------------------------------------------------------------------ Gale Dancer

    private static void gust(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k) {
        Vec3 axis = e.aux.normalize(), right = RiftShape.rightOf(axis), normal = right.cross(axis).normalize();
        float f = Fx.fade(t);
        double half = Math.toRadians(WeaponTuning.GUST_HALF_ANGLE);
        // Pale arcs of pushed air, one after another.
        for (int wave = 0; wave < 3; wave++) {
            float a = age - wave * 2.5f;
            if (a < 0 || a > 10) continue;
            double r = 1.5 + (e.radius - 1.5) * Fx.easeOut(a / 10);
            float g = Fx.fade(a / 10);
            Vec3 last = null;
            for (int i = 0; i <= 12; i++) {
                double x = i / 12.0 * 2 - 1, angle = x * half;
                Vec3 point = pos.add(axis.scale(Math.cos(angle) * r)).add(right.scale(Math.sin(angle) * r));
                if (last != null) {
                    d.beam(FxLayer.SMOKE, last, point, 1.3 * Math.max(0.2, 1 - x * x), Fx.rgb(0.85, 0.92, 0.97), 0.3f * g * k, d.time * 0.1f, d.time * 0.1f + 1);
                    d.beam(FxLayer.BAND, last, point, 0.25 * Math.max(0.2, 1 - x * x), color, 0.6f * g * k, 0, 1);
                }
                last = point;
            }
        }
        // Streaks of wind racing along the cone.
        int streaks = Math.round(18 * d.detail);
        for (int i = 0; i < streaks; i++) {
            double angle = (Fx.unit(e.seed, i, 91) - 0.5) * 2 * half, lift = (Fx.unit(e.seed, i, 92) - 0.5) * 2 * half;
            Vec3 dir = axis.scale(Math.cos(angle)).add(right.scale(Math.sin(angle))).add(normal.scale(Math.sin(lift))).normalize();
            double s = e.radius * Fx.easeOut(age / 8 * (0.6 + 0.6 * Fx.unit(e.seed, i, 93)));
            d.beam(FxLayer.BAND, pos.add(dir.scale(Math.max(0, s - 3))), pos.add(dir.scale(s)), 0.09, color, 0.8f * f * k, 0, 1);
        }
    }

    private static void airStep(FxDraw d, FxEffect e, Vec3 pos, float t, float[] color, float k) {
        Vec3 axis = e.aux.normalize(), right = RiftShape.rightOf(axis), normal = right.cross(axis).normalize();
        float f = Fx.fade(t);
        double r = e.radius * Fx.easeOut(t);
        Vec3 at = pos.add(axis.scale(-0.8 - t));
        d.hoop(FxLayer.BAND, at, right, normal, Math.max(0, r - 0.25), r + 0.1, color, 0.8f * f * k, 0, 32);
        d.hoop(FxLayer.SMOKE, at, right, normal, r * 0.5, r + 0.5, Fx.rgb(0.85, 0.92, 0.97), 0.3f * f * k, d.time * 0.1f, 28);
    }

    // ------------------------------------------------------------------ The Last Hour

    /** The sphere holds still while a clock face inside it runs out of time, faster and faster. */
    private static void clock(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, GemFxPainters.Accents accents) {
        float rise = Fx.easeOut(t * 3);
        d.sphere(FxLayer.BAND, pos, e.radius * rise, false, color, (0.25f + 0.4f * t) * k, d.time * 0.02f, 40);
        Vec3 a = new Vec3(1, 0, 0), b = new Vec3(0, 0, 1);
        d.hoop(FxLayer.BAND, pos, a, b, e.radius * 0.94 * rise, e.radius * rise, color, 0.8f * k, d.time * 0.03f, 96);
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI * 2 * i / 12;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            d.beam(FxLayer.BAND, pos.add(out.scale(e.radius * 0.8 * rise)), pos.add(out.scale(e.radius * 0.93 * rise)), 0.35, color, 0.9f * k, 0, 1);
        }
        GemFxPainters.clockHands(d, pos.add(0, -0.15, 0), e.radius * 0.8 * rise, Fx.mix(color, Fx.WHITE, 0.5), k, age * age * 0.9f);
        if (d.camera().distanceTo(pos) < e.radius) accents.desaturate = Math.max(accents.desaturate, 0.7f * rise);
    }

    /** Everything drawn in to a point in an instant, then the blast of it. */
    private static void collapse(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view, GemFxPainters.Accents accents) {
        float[] hot = Fx.mix(color, Fx.WHITE, 0.75);
        if (age < 6) d.sphere(FxLayer.BAND, pos, e.radius * Fx.fade(age / 6), false, hot, k, d.time * 0.1f, 40);
        float a = age - 4;
        if (a > 0) {
            float f = Fx.fade(a / 40), grow = Fx.easeOut(a / 22);
            d.billboard(FxLayer.DISC, pos, e.radius * 1.6 * Fx.fade(a / 10), Fx.WHITE, Fx.fade(a / 10) * k * d.flash, 0);
            d.sphere(FxLayer.BAND, pos, e.radius * 1.4 * grow, false, hot, 0.7f * f * k, d.time * 0.08f, 40);
            d.sphere(FxLayer.SMOKE, pos, e.radius * 1.15 * grow, false, Fx.rgb(0.55, 0.52, 0.6), 0.5f * f * k, d.time * 0.03f, 32);
            for (int i = 0; i < 3; i++) {
                double r = e.radius * (1.1 + 0.5 * i) * Fx.easeOut((a - i * 2) / 20);
                if (r <= 0) continue;
                d.ring(FxLayer.ARC, pos, Math.max(0, r - 0.25), r + 0.25, 0, hot, f * k, d.time * 0.3f, 96);
            }
            long roll = e.seed ^ ((long) age / 2);
            int arcs = Math.round(8 * d.detail);
            if (a < 26) for (int i = 0; i < arcs; i++) {
                double angle = Fx.unit(roll, i, 95) * Math.PI * 2, tilt = (Fx.unit(roll, i, 96) - 0.5) * Math.PI;
                Vec3 out = new Vec3(Math.cos(angle) * Math.cos(tilt), Math.sin(tilt), Math.sin(angle) * Math.cos(tilt)).scale(e.radius * 1.2);
                d.lightning(pos, pos.add(out), roll + i, 0.09, color, Fx.fade(a / 26) * k, 7);
            }
        }
        accents.flash(0.5f * Fx.fade(age / 8) * view, Fx.rgb(0.9, 0.85, 1.0));
        if (d.camera().distanceTo(pos) < e.radius * 2.5) accents.desaturate = Math.max(accents.desaturate, 0.7f * Fx.fade(age / 20));
    }

    /** A blow arriving late: a clock's ring closes on the target and strikes. */
    private static void echo(FxDraw d, FxEffect e, Vec3 pos, float t, float[] color, float k) {
        float f = Fx.fade(t);
        float[] hot = Fx.mix(color, Fx.WHITE, 0.6);
        Vec3 toCamera = d.camera().subtract(pos).normalize();
        Vec3 right = RiftShape.rightOf(toCamera), up = right.cross(toCamera).normalize();
        double r = e.radius * (1 - Fx.easeOut(t * 2.5)) + 0.3;
        d.hoop(FxLayer.ARC, pos, right, up, r, r + 0.12, hot, f * k, d.time * 0.3f, 40);
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            Vec3 out = right.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
            d.beam(FxLayer.BAND, pos.add(out.scale(r + 0.2)), pos.add(out.scale(r + 0.5)), 0.1, color, f * k, 0, 1);
        }
        d.billboard(FxLayer.DISC, pos, 1.3 * Fx.window(t, 0.3, 0.6), hot, Fx.window(t, 0.3, 0.6) * k * d.flash, 0);
    }

    // ------------------------------------------------------------------ held effects

    /** Everything that follows a wielder rather than a server message. */
    static void heldEffects(FxDraw d, ClientLevel level, Camera camera, float partial, GemFxPainters.Accents accents) {
        Vec3 eye = camera.getPosition();
        Minecraft mc = Minecraft.getInstance();
        for (Player player : level.players()) {
            if (player.position().distanceToSqr(eye) > HELD_RANGE * HELD_RANGE) continue;
            boolean self = player == camera.getEntity() && !camera.isDetached();
            float charge = WeaponClient.chargeTicks(player, partial);
            if (charge >= 0 && !(self && WeaponClient.railScoped(player))) railCoils(d, player, charge, partial, self, accents);
            if (!player.isUsingItem()) continue;
            if (player.getUseItem().getItem() instanceof HelioscopeItem) solarRay(d, player, partial, self, accents);
            else if (player.getUseItem().getItem() instanceof ChargedMeleeItem melee)
                windUp(d, player, melee, partial, self, accents);
        }
    }

    /** Coils light along the barrel, one set per stage reached, with the slug's glow growing at the muzzle. */
    private static void railCoils(FxDraw d, Player player, float charge, float partial, boolean self, GemFxPainters.Accents accents) {
        float k = Fx.intensity(CatastropheGem.THUNDER_DIAMOND);
        if (k <= 0) return;
        float[] color = Fx.color(CatastropheGem.THUNDER_DIAMOND), hot = Fx.mix(color, Fx.WHITE, 0.7);
        Vec3 axis = player.getViewVector(partial), right = RiftShape.rightOf(axis), up = right.cross(axis).normalize();
        Vec3 base = player.getEyePosition(partial).add(right.scale(self ? 0.26 : 0.35)).add(up.scale(self ? -0.22 : -0.4)).add(axis.scale(0.9));
        WeaponTuning.RailStage[] stages = WeaponTuning.RAIL_STAGES;
        int coils = 0;
        for (WeaponTuning.RailStage stage : stages) if (charge >= stage.chargeTicks()) coils++;
        for (int i = 0; i < coils; i++) {
            Vec3 at = base.add(axis.scale(0.15 + i * 0.22));
            d.hoop(FxLayer.ARC, at, right, up, 0.13 - i * 0.012, 0.15 - i * 0.012, hot, 0.9f * k, d.time * 0.5f, 18);
        }
        float top = stages[stages.length - 1].chargeTicks();
        float full = Fx.clamp01(charge / top);
        Vec3 muzzle = base.add(axis.scale(0.15 + coils * 0.22));
        d.billboard(FxLayer.DISC, muzzle, 0.05 + 0.22 * full, hot, (0.4f + 0.6f * full) * k * d.flash, d.time * 0.2f);
        if (full > 0.2f) {
            long roll = player.getId() * 31L + (long) (d.time / 2);
            d.lightning(muzzle.add(right.scale(-0.14)), muzzle.add(right.scale(0.14)), roll, 0.012 + 0.012 * full, hot, 0.8f * k, 4);
        }
        if (!self) d.beam(FxLayer.ARC, muzzle, muzzle.add(axis.scale(40)), 0.02 + 0.03 * full, hot, 0.3f * full * k, d.time * 0.8f, d.time * 0.8f + 20);
        if (full >= 1) GemFxPainters.warp(d, accents, muzzle, right, up, 0.5, 0.5, 0.25f * k);
    }

    private static void solarRay(FxDraw d, Player player, float partial, boolean self, GemFxPainters.Accents accents) {
        if (HelioscopeItem.sun(player.getUseItem()) <= 0) return;
        float k = Fx.intensity(CatastropheGem.SOLAR_OPAL);
        if (k <= 0) return;
        float[] color = Fx.color(CatastropheGem.SOLAR_OPAL), hot = Fx.mix(color, Fx.WHITE, 0.75);
        Vec3 eye = player.getEyePosition(partial), look = player.getViewVector(partial);
        HitResult hit = WeaponTrace.look(player, eye, look, WeaponTuning.RAY_RANGE, WeaponTuning.RAY_INFLATE);
        Vec3 end = hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(WeaponTuning.RAY_RANGE)) : hit.getLocation();
        Vec3 right = RiftShape.rightOf(look), up = right.cross(look).normalize();
        Vec3 start = eye.add(look.scale(self ? 0.7 : 0.9)).add(up.scale(-0.1)).add(right.scale(self ? 0 : 0.2));
        float focus = SolarRay.focus(player.getTicksUsingItem());
        boolean sunlit = SolarRay.sunlit(player.level(), player);
        float flux = sunlit ? 1f : 0.75f;
        float flicker = 0.92f + 0.08f * (float) Math.sin(d.time * 3.1);
        d.beam(FxLayer.BAND, start, end, 1.0 - 0.45 * focus, color, 0.55f * flux * flicker * k, d.time * 0.5f, d.time * 0.5f + 16);
        d.beam(FxLayer.ARC, start, end, 0.14 + 0.2 * focus, hot, flux * k, d.time * 0.9f, d.time * 0.9f + 24);
        // The sun's light coming down into the lens.
        if (sunlit) d.beam(FxLayer.BAND, start.add(0, 70, 0), start, 0.8, color, 0.3f * k, d.time * 0.2f, d.time * 0.2f + 8);
        d.billboard(FxLayer.DISC, start, 0.25 + 0.2 * focus, hot, 0.8f * k * d.flash, d.time * 0.1f);
        if (hit.getType() != HitResult.Type.MISS) {
            d.billboard(FxLayer.DISC, end, 1.0 + 1.1 * focus, hot, flicker * k * d.flash, d.time * 0.15f);
            d.billboard(FxLayer.DISC, end, 2.2 + 1.6 * focus, color, 0.45f * k * d.flash, -d.time * 0.1f);
            long seed = player.getId() * 131L;
            int embers = Math.round(8 * d.detail);
            for (int i = 0; i < embers; i++) {
                double phase = (d.time * (0.05 + 0.05 * Fx.unit(seed, i, 101)) + Fx.unit(seed, i, 102)) % 1.0;
                double angle = Fx.unit(seed, i, 103) * Math.PI * 2;
                Vec3 out = new Vec3(Math.cos(angle) * 0.9, 1 + Fx.unit(seed, i, 104), Math.sin(angle) * 0.9).scale(phase * 2.2);
                d.beam(FxLayer.BAND, end.add(out), end.add(out.scale(1.25)), 0.08, color, Fx.fade(phase) * k, 0, 1);
            }
        }
        float view = (float) Math.max(0, 1 - d.camera().distanceTo(end) / 60);
        accents.heat = Math.max(accents.heat, (self ? 0.45f : 0.25f) * (0.4f + 0.6f * focus) * view);
    }

    /** A heavy weapon being raised: the blade's heat builds around the hand, or a clock winds around the wielder. */
    private static void windUp(FxDraw d, Player player, ChargedMeleeItem melee, float partial, boolean self, GemFxPainters.Accents accents) {
        float full = Fx.clamp01((float) player.getTicksUsingItem() / melee.chargeTicks());
        Vec3 at = player.getPosition(partial);
        if (melee instanceof ApocalypseBladeItem) {
            float k = Fx.intensity(CatastropheGem.APOCALYPTIC_RUBY);
            Vec3 core = player.getEyePosition(partial).add(player.getViewVector(partial).scale(1.1)).add(0, -0.15, 0);
            float[] orange = Fx.rgb(1.0, 0.42, 0.08), white = Fx.rgb(1.0, 0.9, 0.65);
            d.billboard(FxLayer.DISC, core, 0.15 + 0.5 * full, Fx.mix(orange, white, full), (0.3f + 0.7f * full) * k * d.flash, d.time * 0.1f);
            d.ring(FxLayer.BAND, at, 1.2 - 0.5 * full, 1.4 - 0.5 * full, 0.1, orange, 0.8f * full * k, d.time * 0.2f, 32);
            accents.heat = Math.max(accents.heat, 0.35f * full * (self ? 1f : 0.5f));
        } else if (melee instanceof LastHourItem) {
            float k = Fx.intensity(CatastropheGem.TIME_QUARTZ);
            float[] color = Fx.color(CatastropheGem.TIME_QUARTZ);
            double r = 2.6 - 1.2 * full;
            d.ring(FxLayer.BAND, at, r - 0.12, r + 0.12, 0.1, color, 0.8f * full * k, d.time * 0.1f, 48);
            GemFxPainters.clockHands(d, at, r, color, 0.9f * k, d.time * (4 + 40 * full));
            accents.desaturate = Math.max(accents.desaturate, (self ? 0.35f : 0f) * full);
        }
    }
}
