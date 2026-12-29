package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.entity.StarWheelEntity;
import com.hooman.hypercrown.gem.CatastropheGem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * Star Wheel's star, seen and heard by everyone near ({@link StarWheelEntity}): a solid four-pointed star of sapphire light,
 * two blocks tip to tip, its sides hollow curves, with a short point standing out above and below its heart (half a block
 * apart). It flies flat, spinning, lit from above, with glowing ridges, a white-hot heart and a streak of light behind
 * it, spinning faster and burning whiter with each throw of a run. While its thrower's catch window is open, a ring
 * closes in on a small one in front of their eyes; waiting at the hand, it pulses for its thrower. A hum follows it,
 * higher with each throw.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class StarWheelFx {
    private StarWheelFx() {}

    private static final float[] SAPPHIRE = Fx.color(CatastropheGem.CELESTIAL_SAPPHIRE);
    private static final float[] ICE = Fx.mix(SAPPHIRE, Fx.WHITE, 0.55);
    private static final int TRAIL = 7;

    /** Where each star was these last ticks, newest last, for its streak. */
    private static final Map<Integer, ArrayDeque<Vec3>> TRAILS = new HashMap<>();
    private static final Map<Integer, Hum> HUMS = new HashMap<>();
    /** The axis each star spins about, eased toward the way it flies. */
    private static final Map<Integer, Vec3> AXES = new HashMap<>();
    /** The throw each star was last seen on, to catch its strikes back. */
    private static final Map<Integer, Integer> THROWS = new HashMap<>();
    /** Strike-back bursts playing out. */
    private static final java.util.List<Burst> BURSTS = new java.util.ArrayList<>();
    /** How each star was when last seen, so one that goes can break up where it was. */
    private static final Map<Integer, Last> LAST = new HashMap<>();
    private static final java.util.List<Shatter> SHATTERS = new java.util.ArrayList<>();

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            TRAILS.clear();
            HUMS.clear();
            AXES.clear();
            THROWS.clear();
            BURSTS.clear();
            LAST.clear();
            SHATTERS.clear();
            return;
        }
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof StarWheelEntity star)) continue;
            seen.add(star.getId());
            ArrayDeque<Vec3> trail = TRAILS.computeIfAbsent(star.getId(), id -> new ArrayDeque<>());
            if (star.state() == StarWheelEntity.HELD) trail.clear();
            trail.addLast(star.position());
            while (trail.size() > TRAIL) trail.removeFirst();
            AXES.put(star.getId(), axis(star, AXES.get(star.getId())));
            Integer was = THROWS.put(star.getId(), star.throwNumber());
            if (was != null && star.throwNumber() > was && star.getOwner() instanceof net.minecraft.world.entity.LivingEntity owner)
                BURSTS.add(new Burst(owner.getId(), owner.getLookAngle(), mc.level.getGameTime(), star.throwNumber()));
            LAST.put(star.getId(), new Last(star.position(), AXES.get(star.getId()), star.state(), star.throwNumber(),
                    star.getOwner() != null ? star.getOwner().getId() : -1));
            Hum hum = HUMS.get(star.getId());
            if (hum == null || hum.isStopped()) {
                hum = new Hum(star);
                HUMS.put(star.getId(), hum);
                mc.getSoundManager().play(hum);
            }
        }
        TRAILS.keySet().retainAll(seen);
        HUMS.keySet().retainAll(seen);
        AXES.keySet().retainAll(seen);
        THROWS.keySet().retainAll(seen);
        long now = mc.level.getGameTime();
        // A star gone from the world (its run over, fizzled, or left lying too long) breaks up where it was; not a comet,
        // which bursts its own way, and not one only gone out of range.
        Vec3 viewer = mc.gameRenderer.getMainCamera().getPosition();
        for (var it = LAST.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            if (seen.contains(entry.getKey())) continue;
            Last last = entry.getValue();
            if (last.state != StarWheelEntity.COMET && last.pos.distanceToSqr(viewer) < 48 * 48)
            {
                SHATTERS.add(new Shatter(last, now, mc.level.random.nextLong()));
                if (System.getProperty("hypercrown.uiShots") != null) com.hooman.hypercrown.HypercrownMod.LOGGER.info("[starwheel] shatter at tick {}", now);
            }
            it.remove();
        }
        BURSTS.removeIf(b -> now - b.start > BURST_LIFE);
        SHATTERS.removeIf(s -> now - s.start > SHATTER_LIFE);
    }

    /** Its spin axis: thrown flat, so up, tipped only as far as it flies up or down (its face square to its flight's up). */
    private static Vec3 axis(StarWheelEntity star, Vec3 last) {
        Vec3 motion = star.getDeltaMovement();
        Vec3 dir = motion.lengthSqr() > 1e-3 ? motion.normalize()
                : star.getOwner() != null ? star.getOwner().getLookAngle() : new Vec3(0, 0, 1);
        Vec3 up = new Vec3(0, 1, 0).subtract(dir.scale(dir.y));
        if (up.lengthSqr() < 1e-3) return last != null ? last : new Vec3(0, 1, 0); // straight up or down: as it was
        Vec3 want = up.normalize();
        if (last == null) return want;
        Vec3 eased = last.lerp(want, 0.3);
        return eased.lengthSqr() < 1e-4 ? want : eased.normalize();
    }

    /** Every star in sight, drawn with the other gem effects. */
    static void paint(FxDraw d, ClientLevel level, Camera camera, float partial) {
        Vec3 eye = camera.getPosition();
        Minecraft mc = Minecraft.getInstance();
        for (Burst burst : BURSTS) burst(d, level, burst, partial);
        for (Shatter shatter : SHATTERS) shatter(d, level, camera, shatter, partial);
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof StarWheelEntity star)) continue;
            Vec3 at = star.getPosition(partial);
            if (at.distanceToSqr(eye) > 128 * 128 || !d.visible(at, 2)) continue;
            int number = star.throwNumber();
            float heat = (number - 1) / (float) Math.max(1, CrownTuning.STAR_THROWS - 1); // 0 on the first throw, 1 on the last
            float[] edge = Fx.mix(SAPPHIRE, ICE, heat * 0.6f);
            float[] hot = Fx.mix(ICE, Fx.WHITE, 0.5f + 0.5f * heat);
            boolean held = star.state() == StarWheelEntity.HELD;
            boolean comet = star.state() == StarWheelEntity.COMET;
            double size = CrownTuning.STAR_SIZE * (held ? 0.5 : comet ? 1.25 : 1.0);
            float spin = (star.tickCount + partial) * (0.55f + 0.3f * number);

            // Its streak: from where it was a few ticks ago up to where it is now, thinning and fading toward the tail.
            ArrayDeque<Vec3> trail = TRAILS.get(star.getId());
            if (trail != null && trail.size() > 1 && !held) {
                Vec3[] points = trail.toArray(new Vec3[0]);
                points[points.length - 1] = at;
                for (int i = 1; i < points.length; i++) {
                    float f = i / (float) (points.length - 1);
                    if (points[i - 1].distanceToSqr(points[i]) < 1e-4) continue;
                    d.taperedBeam(FxLayer.BAND, points[i - 1], points[i], size * 0.3 * (f - 0.15), size * 0.3 * f, edge, (comet ? 0.85f : 0.55f) * f, d.time * 0.1f, d.time * 0.1f + 1);
                }
            }

            // The star: four long points round its rim, a short one front and back at its heart, solid and lit from above.
            Vec3 axisNow = AXES.getOrDefault(star.getId(), new Vec3(0, 0, 1));
            Vec3[] plane = basis(axisNow);
            star(d, at, axisNow, plane, spin, size, eye, edge, hot);
            d.billboard(FxLayer.DISC, at, size * 0.32, hot, 0.55f * d.flash, -spin * 0.3f);
            d.billboard(FxLayer.DISC, at, size * 1.7, edge, 0.18f * d.flash, spin * 0.1f);

            Vec3 toEye = eye.subtract(at);
            if (toEye.lengthSqr() < 1e-6) continue;
            Vec3[] facing = basis(toEye.normalize());
            // The catch window, open: in front of its thrower's eyes, a ring closing in on a small one as the window runs
            // out (for them, round the crosshair; everyone near sees the thrower's call).
            int window = star.window();
            if (window > 0 && star.getOwner() instanceof net.minecraft.world.entity.LivingEntity owner) {
                float left = Math.max(0, (window - partial) / star.windowLength());
                Vec3 look = owner.getViewVector(partial);
                Vec3 mark = owner.getEyePosition(partial).add(look.scale(1.6));
                Vec3[] square = basis(look);
                double r = 0.07 + 0.22 * left;
                d.hoop(FxLayer.BAND, mark, square[0], square[1], r, r + 0.03, ICE, 0.55f + 0.4f * (1 - left), d.time * 0.2f, 40);
                d.hoop(FxLayer.BAND, mark, square[0], square[1], 0.05, 0.07, Fx.WHITE, 0.75f, d.time * 0.2f, 24);
            }
            // For its thrower, a pulse while it waits at the hand for a late press.
            if (held && star.getOwner() == mc.player) {
                float pulse = 0.5f + 0.5f * (float) Math.sin(d.time * 1.4);
                d.hoop(FxLayer.BAND, at, facing[0], facing[1], size * 1.1, size * 1.3, Fx.WHITE, 0.3f + 0.4f * pulse, d.time * 0.2f, 32);
            }
        }
    }

    /**
     * The star at {@code at}: four tips {@code r} out along the plane's arms (turned by {@code spin}), hollow curved sides
     * between them, and a point a quarter of {@code r} out above and below along {@code axis}. Its faces facing the camera
     * are drawn, the farthest first (the flat fill writes no depth), each shaded by how squarely it faces the light.
     */
    private static void star(FxDraw d, Vec3 at, Vec3 axis, Vec3[] plane, double spin, double r, Vec3 eye, float[] edge, float[] hot) {
        // The rim: from each tip to the next, a curve sweeping in close to the heart (a quadratic curve whose middle
        // control point sits just past the heart), so its sides are hollow curves, not straight.
        final int segs = 8;
        Vec3[] tips = new Vec3[4];
        for (int i = 0; i < 4; i++) {
            double tip = spin + i * Math.PI / 2;
            tips[i] = at.add(plane[0].scale(Math.cos(tip) * r)).add(plane[1].scale(Math.sin(tip) * r));
        }
        Vec3[] rim = new Vec3[4 * segs];
        for (int i = 0; i < 4; i++) {
            double mid = spin + i * Math.PI / 2 + Math.PI / 4;
            Vec3 control = at.add(plane[0].scale(-Math.cos(mid) * r * 0.1)).add(plane[1].scale(-Math.sin(mid) * r * 0.1));
            Vec3 p0 = tips[i], p2 = tips[(i + 1) % 4];
            for (int k = 0; k < segs; k++) {
                double t = k / (double) segs;
                rim[i * segs + k] = p0.scale((1 - t) * (1 - t)).add(control.scale(2 * t * (1 - t))).add(p2.scale(t * t));
            }
        }
        Vec3 front = at.add(axis.scale(r * 0.25)), back = at.subtract(axis.scale(r * 0.25));
        Vec3 light = eye.subtract(at).normalize().scale(0.45).add(0, 0.9, 0).normalize();
        float[] deep = Fx.mix(edge, new float[]{0.02f, 0.05f, 0.3f}, 0.7f);
        // Each face runs from a heart point out to the rim along a curve bowed in toward the star's middle (a quadratic
        // curve whose control point sits low and in), so the edges from the points to the tips are hollow curves too.
        final int rings = 4;
        java.util.List<Vec3[]> faces = new java.util.ArrayList<>(rim.length * rings * 4);
        for (Vec3 cap : new Vec3[]{front, back}) {
            Vec3 lift = cap.subtract(at);
            Vec3[][] grid = new Vec3[rim.length][rings + 1];
            for (int i = 0; i < rim.length; i++) grid[i] = bowed(cap, at, lift, rim[i], rings);
            for (int i = 0; i < rim.length; i++) {
                Vec3[] p = grid[i], q = grid[(i + 1) % rim.length];
                faces.add(new Vec3[]{cap, p[1], q[1]});
                for (int k = 1; k < rings; k++) {
                    faces.add(new Vec3[]{p[k], p[k + 1], q[k + 1]});
                    faces.add(new Vec3[]{p[k], q[k + 1], q[k]});
                }
            }
        }
        java.util.List<Object[]> shown = new java.util.ArrayList<>(faces.size());
        for (Vec3[] f : faces) {
            Vec3 mid = f[0].add(f[1]).add(f[2]).scale(1 / 3.0);
            Vec3 normal = f[1].subtract(f[0]).cross(f[2].subtract(f[0]));
            if (normal.lengthSqr() < 1e-12) continue;
            normal = normal.normalize();
            // Out of the side its heart point is on (the surface stands over the star's middle plane everywhere).
            double side = axis.dot(mid.subtract(at));
            if (normal.dot(axis) * side < 0) normal = normal.scale(-1);
            if (normal.dot(eye.subtract(mid)) <= 0) continue; // its back
            shown.add(new Object[]{f, normal, mid.distanceToSqr(eye)});
        }
        shown.sort((x, y) -> Double.compare((double) y[2], (double) x[2]));
        for (Object[] o : shown) {
            Vec3[] f = (Vec3[]) o[0];
            float lit = (float) Math.max(0, ((Vec3) o[1]).dot(light));
            float[] color = Fx.mix(deep, Fx.mix(edge, hot, 0.35f), 0.2f + 0.8f * lit);
            d.solidTriangle(f[0], f[1], f[2], color, 0.95f);
        }
        // Its ridges glow, along the curved edges from the heart point on the side in view out to each tip.
        Vec3 near = axis.dot(eye.subtract(at)) >= 0 ? front : back;
        for (Vec3 tip : tips) {
            Vec3[] ridge = bowed(near, at, near.subtract(at), tip, rings);
            for (int k = 0; k < rings; k++) {
                double w0 = r * (0.06 - 0.05 * k / rings), w1 = r * (0.06 - 0.05 * (k + 1) / rings);
                d.taperedBeam(FxLayer.ARC, ridge[k], ridge[k + 1], w0, w1, hot, 0.7f * d.flash, 0, 1);
            }
        }
    }

    /** The curve from heart point {@code cap} out to rim point {@code to}, bowed in, as {@code rings + 1} points. */
    private static Vec3[] bowed(Vec3 cap, Vec3 at, Vec3 lift, Vec3 to, int rings) {
        // The control point: well inside the halfway point across, and low (a straight edge would put it at half of each).
        Vec3 control = at.add(to.subtract(at).scale(0.32)).add(lift.scale(0.18));
        Vec3[] out = new Vec3[rings + 1];
        for (int k = 0; k <= rings; k++) {
            double t = k / (double) rings;
            out[k] = cap.scale((1 - t) * (1 - t)).add(control.scale(2 * t * (1 - t))).add(to.scale(t * t));
        }
        return out;
    }

    // ------------------------------------------------------------------ the strike-back burst

    /** A strike back: by whom, the way they struck it, when, and which throw it started. */
    private record Burst(int owner, Vec3 look, long start, int number) {}

    private static final int BURST_LIFE = 14;
    /** The burst's picture, pixel by pixel: {x, y, part (0 the star, 1 the arrows), distance from its middle}. */
    private static final float[][] PIXELS = pixels();

    /**
     * Pixel art of a four-pointed star (its outline) with an arrow, two strokes parallel to the star's sides, outside each
     * of its inner corners: as the burst's mark was drawn.
     */
    private static float[][] pixels() {
        double tip = 14, inner = 3.6, offset = 3.4, arm = 0.8, half = 0.5;
        double[][] tips = {{tip, 0}, {0, tip}, {-tip, 0}, {0, -tip}};
        java.util.List<double[]> star = new java.util.ArrayList<>(), arrows = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            double cx = inner * Math.cos(a), cy = inner * Math.sin(a);
            double[] t0 = tips[i], t1 = tips[(i + 1) % 4];
            star.add(new double[]{t0[0], t0[1], cx, cy});
            star.add(new double[]{cx, cy, t1[0], t1[1]});
            double vx = cx + offset * Math.cos(a), vy = cy + offset * Math.sin(a);
            for (double[] t : new double[][]{t0, t1})
                arrows.add(new double[]{vx, vy, vx + (t[0] - cx) * arm, vy + (t[1] - cy) * arm});
        }
        java.util.List<float[]> out = new java.util.ArrayList<>();
        for (int y = -16; y <= 16; y++)
            for (int x = -16; x <= 16; x++) {
                int part = near(star, x, y) < half ? 0 : near(arrows, x, y) < half ? 1 : -1;
                if (part >= 0) out.add(new float[]{x, y, part, (float) Math.hypot(x, y)});
            }
        return out.toArray(new float[0][]);
    }

    private static double near(java.util.List<double[]> strokes, double px, double py) {
        double best = Double.MAX_VALUE;
        for (double[] s : strokes) {
            double dx = s[2] - s[0], dy = s[3] - s[1];
            double t = Mth.clamp(((px - s[0]) * dx + (py - s[1]) * dy) / (dx * dx + dy * dy), 0, 1);
            best = Math.min(best, Math.hypot(px - s[0] - t * dx, py - s[1] - t * dy));
        }
        return best;
    }

    /**
     * A strike back, in front of its striker: the pixel star and its arrows, flat and square to the way they struck, both
     * spreading out and moving off ahead (the star faster and farther than the arrows), while a wave of light runs out
     * through the pixels from the middle, each one flaring as it passes and dimming behind it, and all of it fades.
     */
    private static void burst(FxDraw d, ClientLevel level, Burst b, float partial) {
        Entity owner = level.getEntity(b.owner);
        if (owner == null) return;
        float t = (level.getGameTime() - b.start + partial) / BURST_LIFE;
        if (t < 0 || t >= 1) return;
        float ease = 1 - (1 - t) * (1 - t) * (1 - t);
        Vec3 look = b.look.normalize();
        Vec3[] plane = basis(look);
        Vec3 right = plane[0], up = plane[1];
        // Centred on the eyes (a little low) as they move, so it stays in front of them even in flight.
        Vec3 eye = owner.getEyePosition(partial).add(0, -0.1, 0);
        float heat = (b.number - 1) / (float) Math.max(1, CrownTuning.STAR_THROWS - 1);
        float[] base = Fx.mix(SAPPHIRE, ICE, 0.3f + 0.4f * heat);
        float fade = t < 0.45f ? 1 : 1 - (t - 0.45f) / 0.55f;
        float wave = 2 + 22 * t; // how far out (in pixels) the light has run
        for (int part = 0; part < 2; part++) {
            double pixel = 0.026 * (part == 0 ? 1 + 0.5 * ease : 1 + 1.1 * ease);
            Vec3 middle = eye.add(look.scale(part == 0 ? 1.3 + 0.7 * ease : 1.3 + 0.3 * ease));
            for (float[] px : PIXELS) {
                if (px[2] != part) continue;
                float glow = (float) Math.exp(-Math.pow((px[3] - wave) / 2.2, 2));
                float lit = px[3] < wave ? 0.25f + 0.75f * glow : 0.55f + 0.45f * glow; // dimmer once it has passed
                float alpha = lit * fade;
                if (alpha < 0.02f) continue;
                Vec3 c = middle.add(right.scale(px[0] * pixel)).add(up.scale(px[1] * pixel));
                Vec3 h = right.scale(pixel * 0.5), v = up.scale(pixel * 0.5);
                d.solidQuad(c.subtract(h).subtract(v), c.add(h).subtract(v), c.add(h).add(v), c.subtract(h).add(v),
                        Fx.mix(base, Fx.WHITE, glow), alpha * 0.9f);
                // As the wave passes, the pixel glows out round itself.
                if (glow > 0.15f) {
                    Vec3 gh = h.scale(3), gv = v.scale(3);
                    d.quad(FxLayer.DISC, c.subtract(gh).subtract(gv), c.add(gh).subtract(gv), c.add(gh).add(gv), c.subtract(gh).add(gv),
                            Fx.mix(ICE, Fx.WHITE, glow), 0.5f * glow * fade, 1);
                }
            }
        }
    }

    private record Last(Vec3 pos, Vec3 axis, int state, int number, int owner) {}

    private record Shatter(Last star, long start, long seed) {}

    private static final int SHATTER_LIFE = 18;

    /**
     * A star breaking up: a flash of white where it was, and the star in eight shards (each point split down its middle)
     * flying out from it, tumbling, shrinking and fading, with a few sparks. Its own thrower's, seen from their own eyes,
     * happens a little out ahead of them so it doesn't fill their view.
     */
    private static void shatter(FxDraw d, ClientLevel level, Camera camera, Shatter s, float partial) {
        float age = level.getGameTime() - s.start + partial;
        float t = age / SHATTER_LIFE;
        if (t < 0 || t >= 1) return;
        Minecraft mc = Minecraft.getInstance();
        Last star = s.star;
        Vec3 at = star.pos;
        Vec3 axis = star.axis != null ? star.axis : new Vec3(0, 1, 0);
        Entity owner = level.getEntity(star.owner);
        double scale = 1;
        if (owner != null && owner == camera.getEntity() && !camera.isDetached()) {
            Vec3 look = owner.getLookAngle();
            at = owner.getEyePosition(partial).add(look.scale(2.2)).add(0, -0.15, 0);
            axis = look.scale(-1); // faced to them
            scale = 0.55;
        }
        if (!d.visible(at, 3)) return;
        float heat = (star.number - 1) / (float) Math.max(1, CrownTuning.STAR_THROWS - 1);
        float[] edge = Fx.mix(SAPPHIRE, ICE, heat * 0.6f);
        float[] hot = Fx.mix(ICE, Fx.WHITE, 0.5f + 0.5f * heat);
        float ease = 1 - (1 - t) * (1 - t);
        float fade = t < 0.35f ? 1 : 1 - (t - 0.35f) / 0.65f;

        // The flash: a bright white burst at once, gone in a few ticks, and a softer glow that lingers.
        float flash = Fx.clamp01(1 - age / 5f);
        if (flash > 0) {
            d.billboard(FxLayer.DISC, at, (0.5 + 1.0 * (1 - flash)) * scale * 1.3, Fx.WHITE, flash * d.flash, 0);
            d.billboard(FxLayer.DISC, at, 0.7 * scale * 1.3, hot, flash * d.flash, 0.7f);
        }
        d.billboard(FxLayer.DISC, at, (1.2 + 1.2 * ease) * scale, edge, 0.45f * fade * (1 - t), 0);

        // The shards: the star's four points, each split down its middle, flung out along the way they point.
        Vec3[] plane = basis(axis);
        double r = CrownTuning.STAR_SIZE * scale, waist = r * 0.3;
        java.util.Random random = new java.util.Random(s.seed);
        for (int k = 0; k < 4; k++) {
            double a = k * Math.PI / 2 + Math.PI / 4;
            Vec3 tip = in(plane, a, r), left = in(plane, a - Math.PI / 4, waist), right = in(plane, a + Math.PI / 4, waist);
            for (int half = 0; half < 2; half++) {
                Vec3[] tri = {Vec3.ZERO, half == 0 ? left : tip, half == 0 ? tip : right};
                Vec3 mid = tri[0].add(tri[1]).add(tri[2]).scale(1 / 3.0);
                Vec3 out = mid.normalize().add(axis.scale((random.nextDouble() - 0.5) * 0.8)).normalize();
                Vec3 spinAxis = new Vec3(random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5).normalize();
                double spin = (random.nextDouble() * 2 - 1) * 9 * ease;
                double shrink = 1 - 0.7 * t;
                Vec3 centre = at.add(mid).add(out.scale((0.4 + random.nextDouble() * 0.5) * 2.2 * ease * scale))
                        .add(0, scale == 1 ? -0.5 * t * t : 0, 0);
                Vec3[] p = new Vec3[3];
                for (int i = 0; i < 3; i++) p[i] = centre.add(turn(tri[i].subtract(mid).scale(shrink), spinAxis, spin));
                d.solidTriangle(p[0], p[1], p[2], Fx.mix(edge, hot, 0.5f * (1 - t)), 0.95f * fade);
                d.billboard(FxLayer.DISC, centre, 0.35 * scale * shrink, hot, 0.5f * fade, 0);
            }
        }
        // Sparks thrown out round it.
        for (int i = 0; i < 10; i++) {
            Vec3 dir = new Vec3(random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5).normalize();
            Vec3 p = at.add(dir.scale((1.0 + random.nextDouble() * 1.4) * ease * scale));
            d.billboard(FxLayer.DISC, p, 0.12 * scale, i % 2 == 0 ? Fx.WHITE : hot, 0.9f * fade * (1 - t), 0);
        }
    }

    /** The point {@code length} out at {@code angle} in a plane. */
    private static Vec3 in(Vec3[] plane, double angle, double length) {
        return plane[0].scale(Math.cos(angle) * length).add(plane[1].scale(Math.sin(angle) * length));
    }

    /** {@code v} turned by {@code angle} round the unit axis {@code k}. */
    private static Vec3 turn(Vec3 v, Vec3 k, double angle) {
        double cos = Math.cos(angle), sin = Math.sin(angle);
        return v.scale(cos).add(k.cross(v).scale(sin)).add(k.scale(k.dot(v) * (1 - cos)));
    }

    private static Vec3[] basis(Vec3 axis) {
        Vec3 reference = Math.abs(axis.y) > 0.94 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = axis.cross(reference).normalize();
        return new Vec3[]{right, right.cross(axis).normalize()};
    }

    /** The star's hum, following it, higher with each throw; it stops when the star is gone. */
    private static final class Hum extends AbstractTickableSoundInstance {
        private final StarWheelEntity star;

        Hum(StarWheelEntity star) {
            super(SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.star = star;
            looping = true;
            delay = 0;
            volume = 0.9f;
            pitch = 1.6f;
            x = star.getX();
            y = star.getY();
            z = star.getZ();
        }

        @Override
        public void tick() {
            if (star.isRemoved()) {
                stop();
                return;
            }
            x = star.getX();
            y = star.getY();
            z = star.getZ();
            pitch = Math.min(2f, 1.4f + 0.15f * star.throwNumber());
        }

        @Override
        public boolean canStartSilent() { return true; }
    }
}
