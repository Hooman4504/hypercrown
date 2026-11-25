package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.ability.ShootingStar;
import com.hooman.hypercrown.crown.CrownVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Shooting Star's visuals ({@link ShootingStar}): the luminous envelope about a flier going fast, swept back from them
 * like a bow wave, with glowing rings left behind along their path and a streak of light; the sound barrier breaking
 * (a cone of vapour, a shock ring and a flash); and a crash (a flash, dust, a ring of shock running out over the surface
 * and the blocks of the crater flying). How fast a flier goes is read from how far they moved, so everyone sees the same.
 */
final class StarFxPainters {
    private StarFxPainters() {}

    /** How many ticks of each flier's path are kept, for the rings and streak behind them. */
    private static final int TRAIL = 24;
    private static final Map<Integer, Trail> TRAILS = new HashMap<>();
    private static final float[] VAPOUR = Fx.rgb(0.88, 0.93, 1.0), DUST = Fx.rgb(0.5, 0.46, 0.42);

    private static final class Trail {
        final ArrayDeque<Vec3> points = new ArrayDeque<>();
        long tick = Long.MIN_VALUE;
    }

    /** How fast (0 to 1) a flier is going, from an elytra's cruising speed up to the top. */
    private static float fast(double speed) {
        return Fx.clamp01((speed - 1.3) / (ShootingStar.TOP - 1.3));
    }

    // ------------------------------------------------------------------ the envelope

    static void envelope(FxDraw d, FxEffect e, float[] a, float[] b, float k) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        int id = Math.round(e.extra(CrownVisuals.HEADER, -1));
        Entity entity = mc.level.getEntity(id);
        if (!(entity instanceof Player flier) || !flier.isFallFlying() || flier.isRemoved()) {
            TRAILS.remove(id);
            return;
        }
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 mid = flier.getPosition(partial).add(0, flier.getBbHeight() / 2, 0);
        Vec3 step = flier.position().subtract(flier.xo, flier.yo, flier.zo);
        double speed = step.length();
        Trail trail = TRAILS.computeIfAbsent(id, i -> new Trail());
        long tick = mc.level.getGameTime();
        if (trail.tick != tick) {
            trail.tick = tick;
            trail.points.addFirst(flier.position().add(0, flier.getBbHeight() / 2, 0));
            while (trail.points.size() > TRAIL) trail.points.removeLast();
        }
        float fast = fast(speed);
        if (fast <= 0.01f || speed < 1e-3) return;
        Vec3 dir = step.scale(1 / speed);
        boolean own = flier == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
        // The envelope: a sheath of light swept back from just ahead of them (faint from inside it).
        FxDraw.Frame f = FxDraw.Frame.tiltedTo(dir);
        // Faint from inside it (first person), and dimmer the closer the camera sits behind them.
        float close = Fx.clamp01((d.camera().distanceTo(mid) - 1.5) / 8);
        float sheath = (own ? 0.12f : 0.25f + 0.65f * close) * fast * k;
        double length = 1.4 + 3.2 * fast;
        d.wall(FxLayer.BAND, f, mid, 1.0 + 0.3 * fast, 0.22, -length, 1.1, a, sheath, d.time * 0.35f, 0.4f, 26);
        d.wall(FxLayer.BAND, f, mid, 0.6 + 0.2 * fast, 0.12, -length * 0.7, 1.0, Fx.mix(a, Fx.WHITE, 0.6), sheath * 0.8f, -d.time * 0.5f, -0.3f, 20);
        // A glowing skin about them, its rim lit from every side.
        if (!own) d.sphere(FxLayer.BAND, mid, 0.95 + 0.25 * fast, false, Fx.mix(a, Fx.WHITE, 0.3), 0.55f * fast * k, d.time * 0.04f, 20);
        // A bright point at the nose, seen from ahead.
        Vec3 nose = mid.add(dir.scale(0.9));
        float ahead = (float) Math.max(0, d.camera().subtract(nose).normalize().dot(dir));
        if (!own) d.billboard(FxLayer.DISC, nose, 0.6 + 0.8 * fast, Fx.mix(a, Fx.WHITE, 0.7), 0.7f * fast * ahead * ahead * k, d.time * 0.05f);
        // Rings shed off the envelope just behind them, widening as they fall back (seen from behind, too).
        if (!own) {
            for (int r = 0; r < 4; r++) {
                double phase = (d.time * 0.22 + r / 4.0) % 1.0;
                double radius = 0.5 + 1.3 * phase;
                Vec3 at = mid.subtract(dir.scale(0.6 + 3.2 * phase));
                float clear = Fx.clamp01((d.camera().distanceTo(at) - radius - 0.5) / 3); // not across the camera's face
                d.hoop(FxLayer.BAND, at, f.x(), f.z(), radius * 0.6, radius, r % 2 == 0 ? a : b,
                        fast * Fx.window(phase, 0.15, 0.6) * clear * k, d.time * 0.1f + r, 30);
            }
        }
        // Rings left behind along the path, widening as they fall back, and a streak of light down it.
        Vec3 previous = null;
        int i = 0;
        for (Iterator<Vec3> it = trail.points.iterator(); it.hasNext(); i++) {
            Vec3 point = it.next();
            if (previous != null) {
                float fade = 1 - i / (float) TRAIL;
                float near = Fx.clamp01((d.camera().distanceTo(point) - 1) / 6); // not a blinding band under the camera
                d.beam(FxLayer.BAND, previous, point, (0.25 + 0.6 * fast) * fade, a, 0.55f * fast * fade * near * k, i * 0.3f, i * 0.3f + 0.3f);
                if (i % 3 == 0) {
                    Vec3 along = previous.subtract(point);
                    if (along.lengthSqr() > 1e-4) {
                        FxDraw.Frame ring = FxDraw.Frame.tiltedTo(along.normalize());
                        double r = 0.7 + 0.14 * i;
                        d.hoop(FxLayer.BAND, point, ring.x(), ring.z(), r * 0.78, r, i % 2 == 0 ? b : a, 0.7f * fast * fade * k, d.time * 0.1f + i, 30);
                    }
                }
            }
            previous = point;
        }
    }

    // ------------------------------------------------------------------ the sound barrier

    static void boom(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] a, float k, float view, GemFxPainters.Accents accents) {
        Vec3 dir = e.aux.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : e.aux.normalize();
        FxDraw.Frame f = FxDraw.Frame.tiltedTo(dir);
        // The shock ring stays where it broke, running out across the line of flight.
        double r = e.radius * Fx.easeOut(t);
        // Softer for whoever is right at it (the flier, from behind).
        float away = Fx.clamp01((d.camera().distanceTo(pos) - 3) / 10);
        d.hoop(FxLayer.BAND, pos, f.x(), f.z(), r * 0.84, r, Fx.mix(a, Fx.WHITE, 0.5), (0.35f + 0.55f * away) * Fx.fade(t) * k, 0, 56);
        d.hoop(FxLayer.BAND, pos, f.x(), f.z(), r * 0.5, r * 0.62, VAPOUR, (0.2f + 0.3f * away) * Fx.fade(t / 0.7) * k, 0, 40);
        d.billboard(FxLayer.DISC, pos, 2.5 * Fx.fade(t / 0.3), Fx.WHITE, Fx.fade(t / 0.3) * k * d.flash * away, 0);
        // The cone of vapour goes on with the flier for a moment.
        Minecraft mc = Minecraft.getInstance();
        Entity flier = mc.level == null ? null : mc.level.getEntity(Math.round(e.extra(CrownVisuals.HEADER, -1)));
        if (flier != null && age < 14) {
            float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
            Vec3 at = flier.getPosition(partial).add(0, flier.getBbHeight() / 2, 0);
            boolean own = flier == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            float vapour = (own ? 0.25f : 0.75f) * Fx.fade(age / 14.0) * k * Fx.clamp01((d.camera().distanceTo(at) - 2) / 8);
            d.wall(FxLayer.SMOKE, f, at, 2.4, 0.5, -2.6, 0.4, VAPOUR, vapour, d.time * 0.05f, 0, 28);
        }
        float near = (float) Math.max(0, 1 - d.camera().distanceTo(pos) / 60.0);
        float[] screen = d.screenDisc(pos, r);
        if (screen != null) accents.ripple(0.8f * Fx.fade(t) * near, screen[0], screen[1], screen[2], 0.02f + screen[2] * 0.2f, 0.6f * Fx.fade(t / 0.3));
    }

    // ------------------------------------------------------------------ a crash

    static void crash(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] a, float k, float view, GemFxPainters.Accents accents) {
        Vec3 normal = e.aux.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : e.aux.normalize();
        FxDraw.Frame f = FxDraw.Frame.tiltedTo(normal);
        float[] hot = Fx.mix(a, Fx.WHITE, 0.7);
        // Up close (the one who crashed), the flash and dust are kept from filling the screen.
        float close = Fx.clamp01(d.camera().distanceTo(pos) / 12);
        d.billboard(FxLayer.DISC, pos.add(normal.scale(0.5)), 3.5 * Fx.fade(t / 0.25), hot, Fx.fade(t / 0.25) * k * d.flash * close * close, 0);
        // Shock running out over the surface it hit.
        double r = e.radius * Fx.easeOut(t / 0.6);
        d.hoop(FxLayer.BAND, pos.add(normal.scale(0.15)), f.x(), f.z(), r * 0.8, r, hot, 0.85f * Fx.fade(t / 0.6) * k, 0, 56);
        // A burst of dust, billowing out and settling.
        double puff = 1.2 + e.radius * 0.45 * Fx.easeOut(t / 0.5);
        d.sphere(FxLayer.SMOKE, pos.add(normal.scale(puff * 0.4)), puff, false, DUST, (0.15f + 0.6f * close) * Fx.window(t, 0.05, 0.4) * k, d.time * 0.02f, 18);
        // The blocks the crater took, thrown out of it.
        if (e.extra != null) {
            for (int i = CrownVisuals.HEADER; i + 3 < e.extra.length; i += 4) {
                BlockState state = Block.stateById((int) e.extra[i + 3]);
                Vec3 from = pos.add(e.extra[i], e.extra[i + 1], e.extra[i + 2]);
                Vec3 out = from.subtract(pos).add(normal.scale(1.2));
                out = out.lengthSqr() < 1e-4 ? normal : out.normalize();
                double speed = 0.25 + 0.2 * Fx.unit(e.seed, i, 3);
                Vec3 at = from.add(out.scale(speed * age)).add(0, -0.03 * age * age, 0);
                float spin = (float) (Fx.unit(e.seed, i, 4) - 0.5) * 0.8f * age;
                d.block(state, at, 0.7f * Fx.fade(t / 0.9), spin, spin * 0.6f);
            }
        }
        float near = (float) Math.max(0, 1 - d.camera().distanceTo(pos) / 40.0);
        float[] screen = d.screenDisc(pos, r);
        if (screen != null) accents.ripple(0.7f * Fx.fade(t / 0.6) * near, screen[0], screen[1], screen[2], 0.02f + screen[2] * 0.2f, 0.5f * Fx.fade(t / 0.2));
    }
}
