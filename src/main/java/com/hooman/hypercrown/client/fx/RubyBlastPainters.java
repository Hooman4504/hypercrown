package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.client.GemVisualEvents;
import net.minecraft.world.phys.Vec3;

/**
 * The Apocalyptic Ruby's blast ({@code gem/RubyBlast}): its own look, not vanilla's. A bright orange-white flash, a
 * fireball that swells and burns out in under a second, a shockwave that races out along the ground with a faint shell
 * in the air (and bends the screen as it passes), a few clean round puffs of smoke that rise and thin, sparks, and a
 * scorch mark. Kept crisp rather than murky, so a fight can be seen through it. Its size is {@code e.radius}; a
 * direction in {@code e.aux} (the blast behind a player launching them) throws the sparks and smoke that way.
 * Viewers feel it as a jolt, then a short rumble, when the shockwave reaches them ({@link GemVisualEvents#punch}).
 */
final class RubyBlastPainters {
    private RubyBlastPainters() {}

    private static final float[] HOT = Fx.rgb(1.0, 0.72, 0.32), ORANGE = Fx.rgb(1.0, 0.45, 0.1),
            EMBER = Fx.rgb(1.0, 0.6, 0.18), SOOT = Fx.rgb(0.13, 0.08, 0.07), SMOKE = Fx.rgb(0.34, 0.3, 0.29),
            DUST = Fx.rgb(0.55, 0.47, 0.4), SCORCH = Fx.rgb(0.05, 0.035, 0.03);
    /** How fast the shockwave travels past the blast itself, in blocks a tick (sets when far viewers feel it). */
    private static final double WAVE_SPEED = 3.0;
    /** Round blasts this big or bigger leave a mushroom cloud this tall (at radius 8; it scales with the radius). */
    static final double MUSHROOM_RADIUS = 7, MUSHROOM_HEIGHT = 14;

    static void blast(FxDraw d, FxEffect e, Vec3 pos, float age, float k, float view, GemFxPainters.Accents accents) {
        double r = Math.max(1, e.radius);
        double s = r / 5.0;
        Vec3 dir = e.aux.lengthSqr() > 1e-4 ? e.aux.normalize() : Vec3.ZERO;
        double distance = d.camera().distanceTo(pos);
        shake(state(e, pos, dir, 0), age, r, distance);

        // The flash: a white-hot disc that blooms and is gone in a quarter of a second.
        if (age < 6) {
            float f = Fx.fade(age / 6);
            d.billboard(FxLayer.DISC, pos.add(0, 0.4 * s, 0), r * (0.7 + 0.7 * Fx.easeOut(age / 2)), Fx.mix(HOT, ORANGE, age / 5), 0.85f * f * k * d.flash, 0);
            d.billboard(FxLayer.DISC, pos.add(0, 0.4 * s, 0), r * (1.4 + 1.0 * Fx.easeOut(age / 3)), ORANGE, 0.4f * f * k * d.flash, 0.6f);
            float near = (float) Math.max(0, 1 - distance / (r * 14));
            accents.flash(0.38f * f * near * view, Fx.rgb(1.0, 0.5, 0.15));
        }
        // The fireball: swells fast, white inside and orange out, then burns down into the smoke.
        if (age < 20) {
            float swell = Fx.easeOut(age / 7), f = Fx.fade((age - 4) / 16);
            Vec3 core = pos.add(0, (0.4 + 0.6 * swell) * s, 0);
            double fr = r * (0.3 + 0.5 * swell);
            // Solid, billowing fire (drawn like smoke, not as glow, so it stays orange against a bright sky), turning to soot.
            float[] fire = Fx.mix(Fx.mix(Fx.rgb(1.0, 0.78, 0.35), Fx.rgb(1.0, 0.42, 0.08), age / 8), Fx.rgb(0.5, 0.14, 0.05), Fx.clamp01((age - 8) / 12));
            d.sphere(FxLayer.SMOKE, core, fr, false, fire, 0.95f * f * k, d.time * 0.05f, 32);
            d.sphere(FxLayer.SMOKE, core.add(0, fr * 0.15, 0), fr * 0.75, false, Fx.mix(Fx.rgb(1.0, 0.85, 0.5), fire, age / 10), 0.8f * Fx.fade(age / 12) * k, -d.time * 0.07f, 24);
            d.billboard(FxLayer.DISC, core, fr * 1.8, ORANGE, 0.35f * f * k * d.flash, d.time * 0.02f);
        }
        // The shockwave: a bright line racing out along the ground with a ring of dust behind it, and a faint shell in the air.
        if (age < 22) {
            double front = r * 2.2 * Fx.easeOut(age / 14);
            float f = Fx.fade(age / 14);
            d.ring(FxLayer.BAND, pos, Math.max(0, front - 0.45 * s), front, 0.1, Fx.mix(Fx.rgb(1.0, 0.92, 0.75), ORANGE, age / 14), 0.9f * f * k, d.time * 0.2f, 96);
            d.ring(FxLayer.SMOKE, pos, Math.max(0, front - 2.2 * s), front - 0.2 * s, 0.25, DUST, 0.45f * Fx.fade(age / 22) * k, d.time * 0.03f, 64);
            float near = (float) Math.max(0, 1 - distance / (r * 12));
            float[] screen = d.screenDisc(pos, front);
            if (screen != null) accents.ripple(0.75f * f * near, screen[0], screen[1], screen[2], 0.015f + screen[2] * 0.18f, 0.5f * Fx.fade(age / 5));
        }
        // Smoke: puffs roll up out of the fireball as it burns down, lit orange from inside at first, then grey as they rise;
        // a skirt of dust rolls out low with the shockwave. They run into blocks (RubySmoke).
        State state = state(e, pos, dir, 0);
        if (state.smoke == null) {
            state.smoke = roundSmoke(e, pos, dir, r, s, d.detail);
            if (r >= MUSHROOM_RADIUS) mushroom(state.smoke, e, pos, r, d.detail);
        }
        state.smoke.advance(age);
        state.smoke.draw(d, age, age - (float) Math.floor(age), s, k);
        // A large blast's mushroom cloud glows orange under its cap at first.
        if (r >= MUSHROOM_RADIUS && age < 90) {
            double h = state.smoke.cloud != null ? state.smoke.cloud.core(age) : MUSHROOM_HEIGHT * r / 8.0 * Fx.easeOut(age / 50);
            Vec3 under = pos.add(0, h * 0.8, 0);
            d.ground(FxLayer.DISC, under, r * 0.9, 0, ORANGE, 0.4f * Fx.window(age / 90, 0.08, 0.5) * k, d.time * 0.01f, false);
            d.ground(FxLayer.DISC, pos, r * 0.6, 0.1, ORANGE, 0.3f * Fx.window(age / 90, 0.02, 0.4) * k, 0, false);
        }
        // Sparks: bright streaks on falling arcs.
        int sparks = Math.round(22 * d.detail);
        for (int i = 0; i < sparks; i++) {
            double life = 14 + 20 * Fx.unit(e.seed, i, 31);
            if (age > life) continue;
            double theta = Fx.unit(e.seed, i, 32) * Math.PI * 2, elev = 0.2 + 1.0 * Fx.unit(e.seed, i, 33);
            Vec3 v = new Vec3(Math.cos(theta) * Math.cos(elev), Math.sin(elev), Math.sin(theta) * Math.cos(elev));
            if (dir != Vec3.ZERO) v = v.scale(0.55).add(dir.scale(0.85)).normalize();
            v = v.scale((0.45 + 0.55 * Fx.unit(e.seed, i, 34)) * Math.sqrt(s));
            Vec3 p1 = arc(pos, v, age), p0 = arc(pos, v, Math.max(0, age - 2.5));
            d.beam(FxLayer.BAND, p0, p1, 0.16 * Math.sqrt(s), EMBER, Fx.fade(age / life) * k, 0, 1);
        }
        // The scorch mark, fading over the last half.
        float scorch = Fx.window(age / e.duration, 0.02, 0.5) * k;
        d.ring(FxLayer.SMOKE, pos, 0.1, r * 0.9, 0.04, SCORCH, 0.7f * scorch, 0, 48);
        d.ground(FxLayer.DISC, pos, r * 0.5, 0.05, ORANGE, 0.45f * Fx.fade(age / 30) * k, 0, false);
        if (age < 40) accents.heat = Math.max(accents.heat, 0.5f * Fx.fade(age / 40) * view * (float) Math.min(1, s));
    }

    // ------------------------------------------------------------------ the jet

    /**
     * Liftoff's marker: a red dot on the mark, a red column up from it that fades toward the top, and the blast's reach
     * projected onto the ground ({@link GroundDecal}): its edge, and just inside it a fixed ring of eight segments that
     * light one by one over the second before the blast. It follows a creature (the server moves the effect). {@code extra}: 2, the delay, the reach.
     */
    static void marker(FxDraw d, FxEffect e, Vec3 pos, float age, float k) {
        float in = Fx.clamp01(age / 4);
        float delay = Math.max(1, e.extra(1, 20));
        float t = Fx.clamp01(age / delay);
        float pulse = 0.65f + 0.35f * (float) Math.sin(age * (0.6 + 1.4 * t));
        float[] red = Fx.rgb(1.0, 0.16, 0.1);
        Vec3 g = pos.add(0, 0.06, 0);
        // A small solid red dot on the mark itself (the segmented ring lies out by the edge of the reach, on the ground).
        d.ring(FxLayer.SMOKE, g, 0, 0.22, 0.02, red, 0.9f * in * k, 0, 16);
        d.ring(FxLayer.BAND, g, 0.15, 0.4, 0.02, red, 0.5f * in * pulse * k, 0, 24);
        // The column up from it: fading out toward the top instead of ending sharp.
        int steps = 10;
        double height = 12;
        for (int i = 0; i < steps; i++) {
            double y0 = height * i / steps, y1 = height * (i + 1) / steps;
            float fade = (float) Math.pow(1 - (i + 0.5f) / steps, 1.4); // thinning out from the bottom up
            d.beam(FxLayer.SMOKE, g.add(0, y0, 0), g.add(0, y1, 0), 0.08 + 0.04 * pulse, red, 0.85f * fade * in * k, (float) y0 * 0.25f, (float) y1 * 0.25f);
            d.beam(FxLayer.BAND, g.add(0, y0, 0), g.add(0, y1, 0), 0.2 + 0.08 * pulse, red, 0.4f * fade * in * pulse * k, (float) y0 * 0.25f, (float) y1 * 0.25f);
        }
        // A red glow on the mark itself, so it can be seen from far off and from low down.
        d.billboard(FxLayer.DISC, pos.add(0, 1.0, 0), 1.4 + 0.5 * pulse, red, 0.5f * in * pulse * k * d.flash, d.time * 0.05f);
        // The blast's reach, projected onto the ground below: it lies on the blocks, over steps and slopes.
        float reach = e.extra(2, 0);
        if (reach > 0) GroundDecal.ring(d, e, pos, reach, red, in * (0.55f + 0.45f * pulse) * k, t);
    }

    /**
     * The directional blast (Z and X): from one point a cone of fire shoots out along {@code e.aux} and burns out, a ring
     * of pressure bursts out round the point across the jet with a fainter one further along, sparks fly down the jet
     * and smoke follows it. The jet stops at the first block in its way, and a ring bursts out flat along that surface,
     * where the smoke then spreads.
     */
    static void jet(FxDraw d, FxEffect e, Vec3 pos, float age, float k, float view, GemFxPainters.Accents accents) {
        double r = Math.max(1, e.radius);
        double s = r / 5.0;
        Vec3 dir = e.aux.lengthSqr() > 1e-4 ? e.aux.normalize() : new Vec3(0, 1, 0);
        Vec3 a = Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : dir.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 b = dir.cross(a).normalize();
        double distance = d.camera().distanceTo(pos);
        State state = state(e, pos, dir, r * 2.4);
        shake(state, age, r, distance);
        double reach = state.reach;
        // How wide the cone starts: 0 from a point (X), 1 a broad base (Z, a blast behind you, more a direction than a point).
        double base = Fx.clamp01(e.extra(1, 0));

        // The flash at the point.
        if (age < 4) {
            float f = Fx.fade(age / 4) * nearFade(d, pos, r * 0.6);
            d.billboard(FxLayer.DISC, pos, r * (0.5 + 0.5 * Fx.easeOut(age / 2)) * (1 + base), Fx.mix(HOT, ORANGE, age / 4), 0.9f * f * k * d.flash, 0);
            d.billboard(FxLayer.DISC, pos, r * 1.1 * (1 + 0.5 * base), ORANGE, 0.35f * f * k * d.flash, 0.6f);
            float near = (float) Math.max(0, 1 - distance / (r * 12));
            accents.flash(0.3f * f * near * view, Fx.rgb(1.0, 0.5, 0.15));
        }
        // The cone of fire: shoots out in a few ticks, wider the further it goes, and burns down from its base outward.
        if (age < 18) {
            double front = reach * Fx.easeOut(age / 5);
            d.beam(FxLayer.BAND, pos, pos.add(dir.scale(front)), r * (0.22 + 0.3 * base), HOT, 0.8f * Fx.fade(age / 8) * k, d.time * 0.3f, d.time * 0.3f + 4);
            int n = 14;
            for (int j = 0; j < n; j++) {
                double f = (j + 1) / (double) n;
                // Each lump of fire a little off the line, so the cone billows instead of lining up like beads.
                double wob = r * 0.12 * f;
                Vec3 c = pos.add(dir.scale(front * f)).add(a.scale((Fx.unit(e.seed, j, 61) - 0.5) * wob)).add(b.scale((Fx.unit(e.seed, j, 62) - 0.5) * wob));
                double cr = r * (0.1 + 0.35 * base + (0.4 - 0.1 * base) * f) * (0.75 + 0.25 * Fx.easeOut(age / 6)) * (0.85 + 0.3 * Fx.unit(e.seed, j, 63));
                float[] fire = Fx.mix(Fx.mix(Fx.rgb(1.0, 0.8, 0.4), Fx.rgb(1.0, 0.42, 0.08), age / 7 + f * 0.3), Fx.rgb(0.5, 0.14, 0.05), Fx.clamp01((age - 7 - 4 * f) / 9));
                float alpha = 0.92f * Fx.fade((age - 3 - 5 * f) / 10) * k * nearFade(d, c, cr);
                d.sphere(FxLayer.SMOKE, c, cr, false, fire, alpha, d.time * 0.05f + j, 24);
            }
            d.billboard(FxLayer.DISC, pos.add(dir.scale(front * 0.45)), r * 1.2, ORANGE, 0.35f * Fx.fade(age / 10) * k * d.flash, 0);
        }
        // Rings of pressure across the jet, and the screen bending round the point.
        if (age < 14) {
            float f = Fx.fade(age / 10);
            double ring = r * (1.3 + 0.5 * base) * Fx.easeOut(age / 8);
            d.hoop(FxLayer.BAND, pos, a, b, Math.max(0, ring - 0.3 * s), ring, Fx.rgb(1.0, 0.9, 0.7), 0.85f * f * k, d.time * 0.2f, 64);
            double ring2 = r * 0.8 * Fx.easeOut(age / 8);
            d.hoop(FxLayer.BAND, pos.add(dir.scale(reach * 0.55)), a, b, Math.max(0, ring2 - 0.2 * s), ring2, HOT, 0.45f * f * k, d.time * 0.2f, 48);
            float near = (float) Math.max(0, 1 - distance / (r * 12));
            float[] screen = d.screenDisc(pos, ring);
            if (screen != null) accents.ripple(0.65f * f * near, screen[0], screen[1], screen[2], 0.015f + screen[2] * 0.18f, 0.5f * Fx.fade(age / 5));
        }
        // Where it strikes a block: a ring bursting out flat along the surface, dust with it, and a scorch on the ground.
        if (state.hit != null) {
            float ha = age - 3;
            Vec3 n = state.normal;
            Vec3 ha1 = Math.abs(n.y) > 0.95 ? new Vec3(1, 0, 0) : n.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 hb1 = n.cross(ha1).normalize();
            Vec3 at = state.hit.add(n.scale(0.08));
            // The fire splashes out along the surface it strikes.
            if (ha >= 0 && ha < 14) {
                for (int j = 0; j < 9; j++) {
                    double t = Math.PI * 2 * (j + Fx.unit(e.seed, j, 71) * 0.6) / 9;
                    double out = r * (0.2 + 0.9 * Fx.easeOut(ha / 8));
                    Vec3 c = at.add(ha1.scale(Math.cos(t) * out)).add(hb1.scale(Math.sin(t) * out)).add(n.scale(r * 0.12));
                    float[] fire = Fx.mix(Fx.rgb(1.0, 0.55, 0.15), Fx.rgb(0.5, 0.14, 0.05), Fx.clamp01((ha - 3) / 9));
                    d.sphere(FxLayer.SMOKE, c, r * (0.16 + 0.1 * Fx.unit(e.seed, j, 72)) * (0.6 + 0.6 * Fx.easeOut(ha / 6)), false, fire,
                            0.9f * Fx.fade((ha - 2) / 12) * k * nearFade(d, c, r * 0.2), d.time * 0.05f + j, 20);
                }
            }
            if (ha >= 0 && ha < 16) {
                double ring = r * 1.6 * Fx.easeOut(ha / 11);
                d.hoop(FxLayer.BAND, at, ha1, hb1, Math.max(0, ring - 0.4 * s), ring, Fx.rgb(1.0, 0.9, 0.7), 0.85f * Fx.fade(ha / 11) * k, d.time * 0.2f, 64);
                d.hoop(FxLayer.SMOKE, at.add(n.scale(0.2)), ha1, hb1, Math.max(0, ring - 1.8 * s), ring - 0.2 * s, DUST, 0.45f * Fx.fade(ha / 16) * k, d.time * 0.03f, 48);
            }
            if (n.y > 0.7) {
                float scorch = Fx.window(age / e.duration, 0.04, 0.5) * k;
                d.ring(FxLayer.SMOKE, state.hit, 0.1, r * 0.6, 0.04, SCORCH, 0.7f * scorch, 0, 40);
            }
        }
        // Sparks down the jet.
        int sparks = Math.round(18 * d.detail);
        for (int i = 0; i < sparks; i++) {
            double life = 10 + 16 * Fx.unit(e.seed, i, 41);
            if (age > life) continue;
            double t = Fx.unit(e.seed, i, 42) * Math.PI * 2, spread = 0.12 + 0.3 * Fx.unit(e.seed, i, 43);
            Vec3 v = dir.add(a.scale(Math.cos(t) * spread)).add(b.scale(Math.sin(t) * spread)).normalize()
                    .scale((0.7 + 0.7 * Fx.unit(e.seed, i, 44)) * Math.sqrt(s));
            Vec3 p1 = arc(pos, v, age), p0 = arc(pos, v, Math.max(0, age - 2));
            d.beam(FxLayer.BAND, p0, p1, 0.14 * Math.sqrt(s), EMBER, Fx.fade(age / life) * k, 0, 1);
        }
        // The mark left at the point once the fire has gone: a glowing ember, flickering out within a second.
        if (age > 5 && age < 21) {
            float glow = Fx.window((age - 5) / 16, 0.1, 0.5) * (0.8f + 0.2f * (float) Math.sin(age * 1.7)) * nearFade(d, pos, r * 0.2);
            d.billboard(FxLayer.DISC, pos, r * 0.28 * (1 + base), ORANGE, 0.6f * glow * k * d.flash, d.time * 0.05f);
            d.billboard(FxLayer.DISC, pos, r * 0.1 * (1 + base), HOT, 0.7f * glow * k * d.flash, 0);
        }
        // Smoke following the jet, spreading along whatever it runs into.
        if (state.smoke == null) state.smoke = jetSmoke(e, pos, dir, a, b, r, s, state.reach, base, d.detail);
        state.smoke.advance(age);
        state.smoke.draw(d, age, age - (float) Math.floor(age), s, k);
        if (age < 30) accents.heat = Math.max(accents.heat, 0.4f * Fx.fade(age / 30) * view * (float) Math.min(1, s));
    }

    // ------------------------------------------------------------------ shared

    /** What a blast keeps between frames: whether it has shaken the viewer, its smoke, and where its jet strikes. */
    private static final class State {
        boolean shook;
        RubySmoke smoke;
        double reach;
        Vec3 hit, normal;
    }

    private static State state(FxEffect e, Vec3 pos, Vec3 dir, double length) {
        if (e.cache instanceof State state) return state;
        State state = new State();
        state.reach = length;
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (length > 0 && level != null) {
            var hit = level.clip(new net.minecraft.world.level.ClipContext(pos, pos.add(dir.scale(length)),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                    net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
                state.hit = hit.getLocation();
                state.normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
                state.reach = Math.max(0.5, hit.getLocation().distanceTo(pos));
            }
        }
        e.cache = state;
        return state;
    }

    private static RubySmoke roundSmoke(FxEffect e, Vec3 pos, Vec3 dir, double r, double s, float detail) {
        RubySmoke smoke = new RubySmoke(pos);
        int puffs = Math.max(8, Math.round(16 * detail));
        for (int i = 0; i < puffs; i++) {
            boolean skirt = i % 3 == 0;
            double theta = Fx.unit(e.seed, i, 23) * Math.PI * 2;
            Vec3 side = new Vec3(Math.cos(theta), 0, Math.sin(theta));
            if (dir != Vec3.ZERO) side = side.scale(0.5).add(dir.scale(0.8));
            double u = Fx.unit(e.seed, i, 24), w = Fx.unit(e.seed, i, 25);
            float start = (float) ((skirt ? 2 : 7) + 7 * Fx.unit(e.seed, i, 21)), life = (float) ((skirt ? 34 : 50) + 24 * Fx.unit(e.seed, i, 22));
            if (skirt) smoke.add(pos.add(side.scale(r * 0.3)).add(0, 0.3 * s, 0), side.scale((0.35 + 0.25 * u) * Math.sqrt(s)),
                    r * (0.2 + 0.12 * w), start, life, 0.002f, true);
            else smoke.add(pos.add(side.scale(r * 0.15)).add(0, 0.4 * s, 0),
                    side.scale(0.06 * s * (0.5 + u)).add(0, (0.14 + 0.1 * w) * Math.sqrt(s), 0),
                    r * (0.2 + 0.18 * w), start, life, (float) (0.006 * Math.sqrt(s)), false);
        }
        return smoke;
    }

    /**
     * A large blast's mushroom cloud. The blast throws out a mass of smoke and dust in every direction at once; the air
     * over it ({@link RubySmoke.Cloud}) then does the rest. The hot middle rises fastest and pulls the smoke there up
     * with it, air drawn in along the ground feeds a stem under it, and the smoke round the middle is rolled up the
     * inside, out over the top and down round the outside: the cap. It keeps rising slowly as it thins. The smoke still
     * runs into blocks, so a ceiling flattens it.
     */
    private static void mushroom(RubySmoke smoke, FxEffect e, Vec3 pos, double r, float detail) {
        double scale = r / 8.0;
        smoke.cloud = new RubySmoke.Cloud(MUSHROOM_HEIGHT * scale, r * 0.55, 0.32 * Math.sqrt(scale), scale);
        int count = Math.max(18, Math.round(36 * detail));
        for (int i = 0; i < count; i++) {
            // Thrown out from the fireball: up and outward, the ones near the middle hottest and highest.
            double t = Fx.unit(e.seed, i, 81) * Math.PI * 2, elev = Math.asin(Fx.unit(e.seed, i, 82)) * 0.9 + 0.1;
            double out = Fx.unit(e.seed, i, 83);
            Vec3 d = new Vec3(Math.cos(t) * Math.cos(elev), Math.sin(elev), Math.sin(t) * Math.cos(elev));
            Vec3 start = pos.add(d.scale(r * (0.15 + 0.5 * out))).add(0, 0.6, 0);
            boolean dust = i % 4 == 0;
            var p = smoke.add(start, d.scale((0.15 + 0.35 * out) * Math.sqrt(scale)), r * (dust ? 0.22 : 0.3 + 0.14 * Fx.unit(e.seed, i, 84)),
                    (float) (3 + 8 * Fx.unit(e.seed, i, 85)), (float) (190 + 50 * Fx.unit(e.seed, i, 86)), 0, dust);
            p.inCloud = true;
            p.growTicks = 50;
            p.tone = (float) (0.2 + 0.4 * out);
        }
        // The stem: for the first five seconds dust and smoke keep being drawn up off the ground under the middle.
        int stem = Math.max(8, Math.round(14 * detail));
        for (int i = 0; i < stem; i++) {
            double t = Fx.unit(e.seed, i, 91) * Math.PI * 2, out = r * (0.1 + 0.3 * Fx.unit(e.seed, i, 92));
            var p = smoke.add(pos.add(Math.cos(t) * out, 0.4, Math.sin(t) * out), Vec3.ZERO, r * (0.18 + 0.08 * Fx.unit(e.seed, i, 93)),
                    (float) (10 + 90.0 * i / stem), (float) (110 + 50 * Fx.unit(e.seed, i, 94)), 0, false);
            p.inCloud = true;
            p.growTicks = 30;
            p.tone = 0.5f;
        }
    }

    /**
     * The jet's smoke takes the jet's shape: small, dense, dark puffs at the point, bigger and paler ones the further along
     * the jet they start, each carried on along it. Then a few small dark wisps keep rising from the point.
     */
    private static RubySmoke jetSmoke(FxEffect e, Vec3 pos, Vec3 dir, Vec3 a, Vec3 b, double r, double s, double reach, double base, float detail) {
        RubySmoke smoke = new RubySmoke(pos);
        int puffs = Math.max(8, Math.round(16 * detail));
        for (int i = 0; i < puffs; i++) {
            double along = (i + 0.5) / puffs, t = Fx.unit(e.seed, i, 51) * Math.PI * 2, w = Fx.unit(e.seed, i, 54);
            double spread = r * (0.25 * along + 0.5 * base);
            Vec3 start = pos.add(dir.scale(reach * 0.85 * along)).add(a.scale(Math.cos(t) * spread * 0.5)).add(b.scale(Math.sin(t) * spread * 0.5));
            Vec3 v = dir.scale((0.08 + 0.3 * along) * Math.sqrt(s)).add(a.scale(Math.cos(t) * 0.06 * along)).add(b.scale(Math.sin(t) * 0.06 * along));
            var p = smoke.add(start, v, r * (0.07 + 0.2 * base + 0.3 * along) * (0.85 + 0.3 * w), (float) (3 + 5 * along),
                    (float) (40 + 24 * Fx.unit(e.seed, i, 55)), (float) (0.005 * Math.sqrt(s)), false);
            p.tone = (float) along;
            p.growTicks = (float) (14 + 20 * along);
        }
        for (int i = 0; i < 3; i++) {
            var p = smoke.add(pos, new Vec3(0, 0.04, 0), r * 0.1, 12 + 9 * i, 40, (float) (0.004 * Math.sqrt(s)), false);
            p.growTicks = 20;
        }
        return smoke;
    }

    /** Fades what would fill the screen: anything whose edge is within a few blocks of the camera. */
    static float nearFade(FxDraw d, Vec3 at, double radius) {
        return Fx.clamp01((d.camera().distanceTo(at) - radius * 0.6) / 3.0);
    }

    private static Vec3 arc(Vec3 origin, Vec3 v, double t) {
        return origin.add(v.x * t, v.y * t - 0.02 * t * t, v.z * t);
    }

    /** Once per blast, when its shockwave reaches the camera: a jolt and a rumble, harder for bigger and nearer blasts. */
    private static void shake(State state, float age, double r, double distance) {
        if (state.shook) return;
        double reach = r * 10;
        if (distance > reach) { state.shook = true; return; }
        double arrive = Math.max(0, distance - r) / WAVE_SPEED;
        if (age < arrive) return;
        state.shook = true;
        if (age > arrive + 6) return; // joined late: the moment has passed
        float strength = (float) (Math.min(1.8, r / 5.0) * Math.pow(1 - distance / reach, 1.5));
        GemVisualEvents.punch(strength);
    }
}
