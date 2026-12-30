package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * ATOMIC as drawn in the world ({@code ability/Atomic}), always in violet, whatever the crown's own colours.
 *
 * <p>{@link #charge}: threads of light spiral in to the wearer; three electrons race round them on tilted orbits, faster
 * and closer as it nears its end; the ground breaks up and drifts after them; then all of it falls into one point.
 * {@link #blast}: a pillar into the sky and a fireball, shock rings one after another along the ground and up through the
 * air, and a mushroom cloud ({@link RubySmoke}) that stands for a minute, lightning in it at first.</p>
 */
final class AtomicFx {
    private AtomicFx() {}

    private static final float[] HOT = Fx.rgb(0.95, 0.88, 1.0), LILAC = Fx.rgb(0.78, 0.55, 1.0), VIOLET = Fx.rgb(0.58, 0.2, 1.0),
            DEEP = Fx.rgb(0.3, 0.06, 0.62), MAGENTA = Fx.rgb(0.92, 0.3, 1.0), NIGHT = Fx.rgb(0.13, 0.04, 0.25),
            CLOUD = Fx.rgb(0.42, 0.18, 0.72), SCORCH = Fx.rgb(0.04, 0.02, 0.06), DUST = Fx.rgb(0.42, 0.33, 0.5);
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double SKY = 172;

    private static void sky(FxDraw d, float k) {
        float s = AtomicClient.sky() * Math.min(1, k);
        d.sky(SKY, NIGHT, 0.72f * s, CLOUD, 0.75f * s, d.time * 0.0015f);
    }

    // ------------------------------------------------------------------ the charge

    /** A piece of the ground on its way up. */
    private record Chunk(Vec3 from, BlockState state, float start, float size, double spin) {}

    static void charge(FxDraw d, FxEffect e, Vec3 pos, float age, float k, GemFxPainters.Accents accents) {
        Minecraft mc = Minecraft.getInstance();
        Entity who = mc.level == null ? null : mc.level.getEntity(Math.round(e.extra(CrownVisuals.HEADER, -1)));
        Vec3 feet = who == null ? pos : who.getPosition(mc.getTimer().getGameTimeDeltaPartialTick(false));
        Vec3 c = feet.add(0, 1.0, 0);
        float ticks = CrownTuning.ATOMIC_CHARGE_TICKS;
        float t = Fx.clamp01(age / ticks), hush = age - ticks;
        // In the hush everything there is falls into one point, and that goes out.
        float fall = 1 - Fx.easeIn(hush / 5);
        sky(d, k);
        if (hush > 8) return;
        // From inside (the wearer in first person) what is right on them is faint, or it would be all they saw.
        float seen = 0.12f + 0.88f * Fx.clamp01((d.camera().distanceTo(c) - 1.5) / 5);
        double ground = pos.y;
        if (mc.level != null) ground = Math.min(feet.y, mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(feet.x), (int) Math.floor(feet.z)));
        if (feet.y - ground > 24) ground = feet.y - 24;
        Vec3 g = new Vec3(feet.x, ground, feet.z);
        double pull = e.radius;

        // Threads of light spiralling in out of the air, each running in and starting again, more and faster as it builds.
        int threads = Math.round((20 + 34 * t) * d.detail);
        for (int i = 0; i < threads; i++) {
            float appear = 0.7f * i / Math.max(1, threads);
            if (t < appear * 0.8f) continue;
            double period = 46 - 24 * t;
            double run = ((age + 60 * Fx.unit(e.seed, i, 1)) % period) / period;
            double start = Fx.unit(e.seed, i, 2) * Math.PI * 2, rise = (Fx.unit(e.seed, i, 3) - 0.25) * 1.5;
            double far = pull * (0.35 + 0.65 * Fx.unit(e.seed, i, 4)) * fall;
            float[] color = i % 4 == 0 ? MAGENTA : i % 3 == 0 ? LILAC : VIOLET;
            Vec3 last = null;
            int parts = 7;
            for (int j = 0; j <= parts; j++) {
                double at = run - 0.2 * j / parts;
                if (at < 0) break;
                double left = Math.pow(1 - at, 1.6), r = 0.4 + far * left, angle = start + 4.2 * at;
                Vec3 p = c.add(Math.cos(angle) * r, rise * r * 0.45, Math.sin(angle) * r);
                if (p.y < ground + 0.15) p = new Vec3(p.x, ground + 0.15, p.z);
                float alpha = (1 - j / (float) parts) * Fx.window(at, 0.12, 0.92) * (0.5f + 0.5f * t) * k;
                if (last != null) d.beam(FxLayer.ARC, last, p, 0.07 + 0.09 * t, color, alpha * RubyBlastPainters.nearFade(d, p, 0.5), 0, 1);
                last = p;
            }
        }

        // The orbits: three tilted rings, an electron racing round each with a tail behind it.
        double size = (5.4 - 2.6 * t) * Fx.easeOut(age / 14) * fall;
        if (size > 0.02) for (int i = 0; i < 3; i++) {
            double lean = i * Math.PI / 3 + age * 0.006, nod = 1.15;
            Vec3 a = new Vec3(Math.cos(lean), 0, Math.sin(lean));
            Vec3 b = new Vec3(-Math.sin(lean) * Math.cos(nod), Math.sin(nod), Math.cos(lean) * Math.cos(nod));
            d.hoop(FxLayer.BAND, c, a, b, size - 0.05, size + 0.05, VIOLET, (0.35f + 0.45f * t) * seen * k, d.time * 0.05f, 72);
            // Its angle is the whole of its speed so far, which rises over the charge.
            double turn = age * 0.16 + 0.0021 * age * age + i * 2.1;
            for (int j = 0; j < 12; j++) {
                Vec3 p0 = orbit(c, a, b, size, turn - j * 0.11), p1 = orbit(c, a, b, size, turn - (j + 1) * 0.11);
                d.beam(FxLayer.ARC, p0, p1, 0.2 * (1 - j / 12.0) + 0.03, j < 3 ? HOT : LILAC, (1 - j / 12f) * seen * k, 0, 1);
            }
            d.billboard(FxLayer.DISC, orbit(c, a, b, size, turn), 0.55 + 0.35 * t, LILAC, 0.9f * seen * k * d.flash, 0);
        }

        // The core: a hard point of light, growing, with arcs snapping off it to the ground.
        float throb = 0.85f + 0.15f * (float) Math.sin(age * (0.4 + 0.8 * t));
        double core = (0.5 + 1.9 * t) * throb * (0.15 + 0.85 * fall);
        d.billboard(FxLayer.DISC, c, core * 2.6, VIOLET, 0.75f * t * seen * k * d.flash, d.time * 0.02f);
        d.billboard(FxLayer.DISC, c, core, HOT, (0.3f + 0.7f * t) * seen * k * d.flash, -d.time * 0.05f);
        if (hush > 0) d.billboard(FxLayer.DISC, c, 5 * (1 - hush / 8), HOT, Fx.fade(hush / 8) * k * d.flash, 0);
        int arcs = hush > 0 ? 0 : Math.round(1 + 6 * t);
        for (int i = 0; i < arcs; i++) {
            long beat = (long) (age / 3) * 31 + i;
            if (Fx.unit(e.seed, (int) beat, 7) > 0.35 + 0.5 * t) continue;
            double angle = Fx.unit(e.seed, (int) beat, 8) * Math.PI * 2, out = 2 + 9 * Fx.unit(e.seed, (int) beat, 9);
            d.lightning(c, g.add(Math.cos(angle) * out, 0.1, Math.sin(angle) * out), e.seed + beat, 0.09, i % 2 == 0 ? LILAC : MAGENTA, 0.85f * seen * k, 8);
        }

        // On the ground: rings closing in on them one after another, and a sigil of light under them.
        for (int i = 0; i < 4; i++) {
            double run = ((age * (0.02 + 0.012 * t)) + i / 4.0) % 1.0, r = pull * 0.8 * (1 - run) * fall;
            d.ring(FxLayer.BAND, g, Math.max(0, r - 0.4), r + 0.4, 0.12, VIOLET, 0.75f * Fx.window(run, 0.2, 0.85) * (0.3f + 0.7f * t) * k, d.time * 0.1f, 96);
        }
        double sigil = 7 * Fx.easeOut(age / 30) * fall;
        d.ground(FxLayer.DISC, g, sigil * 1.5, 0.1, VIOLET, 0.55f * t * k, 0, false);
        for (int i = 0; i < 3; i++) {
            double r = sigil * (0.55 + 0.225 * i);
            d.ring(FxLayer.BAND, g, r - 0.12, r + 0.12, 0.14, i == 1 ? MAGENTA : LILAC, 0.8f * Fx.clamp01(age / 25) * k, d.time * (i % 2 == 0 ? 0.04f : -0.04f), 80);
        }

        // The ground coming apart: real blocks of it lifting off and turning in toward them.
        if (e.cache == null) e.cache = chunks(mc.level, e, g, Math.round(34 * d.detail));
        for (Chunk chunk : (Chunk[]) e.cache) {
            if (chunk == null || age < chunk.start) continue;
            double a = (age - chunk.start) / 70.0, in = Math.pow(Fx.clamp01(a), 2);
            Vec3 off = chunk.from.subtract(g);
            double angle = Math.atan2(off.z, off.x) + 1.6 * in + 0.5 * a, r = off.horizontalDistance() * (1 - 0.75 * in) * fall;
            double y = chunk.from.y + (0.4 + 3.6 * chunk.size) * Fx.easeOut(a) + in * 2.5;
            y = c.y + (y - c.y) * fall;
            float scale = chunk.size * Fx.clamp01(a * 6) * fall;
            d.block(chunk.state, new Vec3(g.x + Math.cos(angle) * r, y, g.z + Math.sin(angle) * r), scale, (float) (age * 0.05 * chunk.spin), (float) (age * 0.07 * chunk.spin));
        }

        // The air bending round the core.
        Vec3 toCam = d.camera().subtract(c);
        if (toCam.length() > 3 && t > 0.2f) {
            Vec3 normal = toCam.normalize(), right = across(normal);
            float near = Fx.fade(toCam.length() / 90);
            GemFxPainters.warp(d, accents, c, right, normal, 3 + 5 * t, 3 + 5 * t, 0.6f * t * near * fall * k);
        }
    }

    private static Vec3 orbit(Vec3 c, Vec3 a, Vec3 b, double r, double angle) {
        return c.add(a.scale(Math.cos(angle) * r)).add(b.scale(Math.sin(angle) * r));
    }

    private static Vec3 across(Vec3 dir) {
        return dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : UP).normalize();
    }

    private static Chunk[] chunks(ClientLevel level, FxEffect e, Vec3 g, int count) {
        Chunk[] chunks = new Chunk[Math.max(0, count)];
        if (level == null) return chunks;
        for (int i = 0; i < chunks.length; i++) {
            double angle = Fx.unit(e.seed, i, 41) * Math.PI * 2, r = 2.5 + 13 * Fx.unit(e.seed, i, 42);
            double x = g.x + Math.cos(angle) * r, z = g.z + Math.sin(angle) * r;
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
            if (Math.abs(y - g.y) > 8) continue;
            BlockState state = level.getBlockState(new BlockPos(bx, y - 1, bz));
            if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) continue;
            if (state.is(Blocks.GRASS_BLOCK) && i % 2 == 0) state = Blocks.DIRT.defaultBlockState();
            chunks[i] = new Chunk(new Vec3(x, y, z), state, (float) (12 + 70 * Fx.unit(e.seed, i, 43)),
                    (float) (0.25 + 0.6 * Fx.unit(e.seed, i, 44)), Fx.unit(e.seed, i, 45) * 2 - 1);
        }
        return chunks;
    }

    // ------------------------------------------------------------------ the blast

    /** How big the fireball gets, and how high the cloud's middle climbs. */
    private static final double FIRE = 21, CLOUD_HEIGHT = 50;

    static void blast(FxDraw d, FxEffect e, Vec3 pos, float age, float k, GemFxPainters.Accents accents) {
        double crater = Math.max(6, e.extra(CrownVisuals.HEADER, 12)), above = e.extra(CrownVisuals.HEADER + 1, 4);
        Vec3 c = pos.add(0, above, 0);
        double distance = d.camera().distanceTo(c);
        float near = Fx.fade((distance - 40) / 240);
        long seed = e.seed;
        sky(d, k);

        // Going off: the screen, and light on everything.
        if (age < 26) accents.flash(0.6f * Fx.fade(age / 26) * near, Fx.rgb(0.8, 0.6, 1.0));
        if (age < 18) d.billboard(FxLayer.DISC, c, 70 * Fx.easeOut(age / 5), LILAC, 0.9f * Fx.fade(age / 18) * k * d.flash, 0);

        // The pillar: straight up into the sky, thick as the crater at first, narrowing to a thread.
        float pillar = Fx.fade((age - 8) / 52);
        if (pillar > 0) {
            Vec3 top = c.add(0, 300 * Fx.easeOut(age / 5), 0);
            double width = (1.5 + 15 * pillar * pillar) * (1 + 0.5 * Fx.fade(age / 8));
            float shimmer = 0.92f + 0.08f * (float) Math.sin(d.time * 2.1);
            d.beam(FxLayer.BAND, pos, top, width * 3.2, DEEP, 0.7f * pillar * k, 0, 8);
            d.beam(FxLayer.BAND, pos, top, width * 1.7, VIOLET, 0.8f * pillar * shimmer * k, d.time * 0.2f, d.time * 0.2f + 20);
            d.beam(FxLayer.ARC, pos, top, width * 0.6, HOT, pillar * shimmer * k, d.time * 0.7f, d.time * 0.7f + 60);
            // Rings of air punched outward where it goes through them.
            for (int i = 0; i < 5; i++) {
                double a = age - 2 - i * 2.5;
                if (a < 0 || a > 45) continue;
                double r = (12 + 11 * i) * Fx.easeOut(a / 45);
                Vec3 at = c.add(0, 20 + i * 22, 0);
                d.ring(FxLayer.BAND, at, Math.max(0, r - 1.2), r + 1.2, 0, LILAC, 0.6f * Fx.fade(a / 45) * k, d.time * 0.05f, 96);
                d.ring(FxLayer.SMOKE, at, Math.max(0, r - 5), r + 0.5, -0.4, DUST, 0.4f * Fx.fade(a / 45) * k, d.time * 0.02f, 64);
            }
        }

        // The fireball: white-hot, then violet and boiling, then dark, taken up into the cloud.
        if (age < 110) {
            float swell = Fx.easeOut(age / 14), f = Fx.fade((age - 34) / 76);
            double r = FIRE * (0.25 + 0.75 * swell);
            Vec3 core = pos.add(0, above + 3 * swell + 0.12 * age, 0);
            float[] fire = Fx.mix(Fx.mix(HOT, Fx.rgb(0.66, 0.3, 1.0), age / 22), Fx.rgb(0.2, 0.05, 0.38), Fx.clamp01((age - 30) / 60));
            float inside = RubyBlastPainters.nearFade(d, core, r);
            // A solid heart, billows of fire rolling up all over it, and soft fire round its edge, so no rim shows.
            d.mist(core, r * 1.7, fire, 0.95f * f * inside * k, 0.01f * age, 1);
            d.mist(core, r * 1.35, Fx.mix(fire, HOT, 0.35 * Fx.fade(age / 40)), 0.95f * f * inside * k, -0.013f * age, 2);
            d.sphere(FxLayer.SMOKE, core, r * 0.9, false, fire, 0.95f * f * inside * k, d.time * 0.03f, 40);
            for (int i = 0; i < 22; i++) {
                double yaw = i * 2.4 + 0.006 * age, lift = Math.asin(2 * ((i + 0.5) / 22) - 1) * 0.9 + 0.25 + 0.006 * age;
                double lr = r * (0.34 + 0.2 * Fx.unit(seed, i, 52)), out = r * 0.72;
                Vec3 lump = core.add(Math.cos(yaw) * Math.cos(lift) * out, Math.sin(lift) * out, Math.sin(yaw) * Math.cos(lift) * out);
                float[] tone = Fx.mix(fire, i % 3 == 0 ? MAGENTA : i % 3 == 1 ? DEEP : LILAC, i % 3 == 2 ? 0.25 : 0.4);
                float solid = f * RubyBlastPainters.nearFade(d, lump, lr) * k;
                d.mist(lump, lr * 1.6, tone, 0.9f * solid, i + 0.02f * age, 3 + i);
                d.sphere(FxLayer.SMOKE, lump, lr, false, tone, 0.75f * solid, d.time * 0.03f + i, 20);
            }
            if (age < 20) d.sphere(FxLayer.BAND, core, r * 1.04, false, LILAC, 0.8f * Fx.fade(age / 20) * k, d.time * 0.08f, 40);
            d.billboard(FxLayer.DISC, core, r * 2.2, VIOLET, 0.45f * f * k * d.flash, d.time * 0.01f);
        }

        // Shockwaves: along the ground at the speed the blow lands, more after it; and a shell through the air.
        double reach = e.radius;
        for (int i = 0; i < 4; i++) {
            double a = age - i * 9;
            double run = a / (reach * (1 + 0.35 * i) / CrownTuning.ATOMIC_FRONT_SPEED * (1 + 0.8 * i));
            if (a < 0 || run > 1) continue;
            double r = reach * (1 + 0.35 * i) * run, wide = 1.6 - 0.25 * i;
            float f = (float) Math.pow(1 - run, 0.7) * (1 - 0.18f * i);
            d.ring(FxLayer.ARC, pos, Math.max(0, r - wide * 0.4), r + wide * 0.3, 0.6, HOT, f * k, d.time * 0.3f, 128);
            d.ring(FxLayer.BAND, pos, Math.max(0, r - wide * 2.5), r + wide, 0.4, i % 2 == 0 ? VIOLET : MAGENTA, 0.9f * f * k, d.time * 0.1f, 128);
            d.wall(FxLayer.BAND, pos, r, r + 1.5, 0, 9 - 1.5 * i, VIOLET, 0.55f * f * k, d.time * 0.05f, 0.25f, 96);
            d.ring(FxLayer.SMOKE, pos, Math.max(0, r - 12), r, 1.2 + 0.4 * i, DUST, 0.65f * f * k, d.time * 0.02f, 96);
            if (i == 0) {
                d.sphere(FxLayer.BAND, pos, r, true, LILAC, 0.6f * f * k, d.time * 0.05f, 56);
                float[] screen = d.screenDisc(pos, r);
                if (screen != null) accents.ripple(0.9f * f * near, screen[0], screen[1], screen[2], 0.02f + screen[2] * 0.15f, 0.5f * Fx.fade(age / 8));
            }
        }

        // Light thrown out on falling arcs.
        int sparks = Math.round(70 * d.detail);
        for (int i = 0; i < sparks; i++) {
            double life = 45 + 55 * Fx.unit(seed, i, 31);
            if (age > life) continue;
            double theta = Fx.unit(seed, i, 32) * Math.PI * 2, elev = 0.15 + 1.1 * Fx.unit(seed, i, 33), speed = 0.9 + 1.5 * Fx.unit(seed, i, 34);
            Vec3 v = new Vec3(Math.cos(theta) * Math.cos(elev), Math.sin(elev), Math.sin(theta) * Math.cos(elev)).scale(speed);
            Vec3 p1 = arc(c, v, age), p0 = arc(c, v, Math.max(0, age - 3));
            if (p1.y < pos.y - 6) continue;
            d.beam(FxLayer.BAND, p0, p1, 0.45, i % 3 == 0 ? MAGENTA : LILAC, Fx.fade(age / life) * k, 0, 1);
        }

        // The mushroom cloud, standing for a minute.
        RubySmoke smoke;
        if (e.cache instanceof RubySmoke made) smoke = made;
        else e.cache = smoke = mushroom(e, pos, d.detail);
        smoke.advance(age);
        smoke.draw(d, age, age - (float) Math.floor(age), 3, k);
        if (age < 700) {
            double h = smoke.cloud.core(age);
            Vec3 cap = pos.add(0, h, 0);
            // Lit from inside while it is hot: under the cap, and up the stem.
            float glow = Fx.window(age / 700, 0.05, 0.25) * k;
            for (int i = 0; i < 6; i++) {
                // Several soft lights round the inside of the cap, breathing, rather than one star in the middle of it.
                double turn = i * Math.PI / 3 + d.time * 0.003;
                float breathe = 0.7f + 0.3f * (float) Math.sin(d.time * 0.09 + i * 1.9);
                d.billboard(FxLayer.DISC, cap.add(Math.cos(turn) * 13, -5 + 3 * Math.sin(i * 2.2), Math.sin(turn) * 13), 17, i % 2 == 0 ? VIOLET : MAGENTA, 0.24f * breathe * glow * d.flash, 0);
            }
            for (int i = 1; i <= 4; i++) d.billboard(FxLayer.DISC, pos.add(0, h * i / 6.0, 0), 13, VIOLET, 0.16f * glow * Fx.fade(age / 420) * d.flash, 0);
            // Lightning in it, dying away.
            for (int i = 0; i < 4; i++) {
                int beat = (int) (age / 5) * 7 + i;
                if (Fx.unit(seed, beat, 61) > 0.42 * Fx.fade(age / 700)) continue;
                double a0 = Fx.unit(seed, beat, 62) * Math.PI * 2, a1 = a0 + 0.6 + 1.4 * Fx.unit(seed, beat, 63);
                double r0 = 10 + 13 * Fx.unit(seed, beat, 64), r1 = 10 + 15 * Fx.unit(seed, beat, 65);
                Vec3 from = cap.add(Math.cos(a0) * r0, 8 * Fx.unit(seed, beat, 66) - 3, Math.sin(a0) * r0);
                Vec3 to = i == 0 ? pos.add(Math.cos(a1) * r1 * 0.8, 0, Math.sin(a1) * r1 * 0.8)
                        : cap.add(Math.cos(a1) * r1, 8 * Fx.unit(seed, beat, 67) - 3, Math.sin(a1) * r1);
                d.lightning(from, to, seed + beat, 0.35, LILAC, 0.9f * Fx.fade((age % 5) / 5) * k, 9);
            }
        }

        // The ground: burnt black, and the glass in the crater still glowing.
        float scorch = Fx.window(age / e.duration, 0.01, 0.7) * k;
        // (In two halves run opposite ways round, so the billows meet at both ends instead of showing a seam.)
        for (int side = -1; side <= 1; side += 2) d.arc(FxLayer.SMOKE, pos, crater * 0.8, crater + 14, 0.08, SCORCH, 0.85f * scorch, 0, 72, 0, side * Math.PI);
        float hot = Fx.fade((age - 20) / 700) * Fx.clamp01(age / 10) * k;
        d.ground(FxLayer.DISC, pos, crater * 1.9, 0.25, VIOLET, 0.6f * hot, d.time * 0.004f, false);
        d.ground(FxLayer.DISC, pos.add(0, -CrownTuning.ATOMIC_CRATER_DEPTH + 1.2, 0), crater, 0, MAGENTA, 0.6f * hot, 0, false);
        if (age < 260) accents.heat = Math.max(accents.heat, 0.7f * Fx.fade(age / 260) * near);
    }

    private static Vec3 arc(Vec3 origin, Vec3 v, double t) {
        return origin.add(v.x * t, v.y * t - 0.016 * t * t, v.z * t);
    }

    /** As the ruby's own mushroom cloud, four times the size, slower to rise and slower to go. */
    private static RubySmoke mushroom(FxEffect e, Vec3 pos, float detail) {
        RubySmoke smoke = new RubySmoke(pos);
        smoke.palette = new float[][]{Fx.rgb(0.86, 0.45, 1.0), Fx.rgb(0.42, 0.12, 0.74), Fx.rgb(0.29, 0.13, 0.5), Fx.rgb(0.62, 0.4, 0.88),
                Fx.rgb(0.6, 0.42, 0.8), Fx.rgb(0.38, 0.26, 0.54)};
        smoke.cloud = new RubySmoke.Cloud(CLOUD_HEIGHT, 17, 0.95, 1.8);
        float life = e.duration - 40;
        int count = Math.max(30, Math.round(84 * detail));
        for (int i = 0; i < count; i++) {
            double t = Fx.unit(e.seed, i, 81) * Math.PI * 2, elev = Math.asin(Fx.unit(e.seed, i, 82)) * 0.9 + 0.1, out = Fx.unit(e.seed, i, 83);
            Vec3 dir = new Vec3(Math.cos(t) * Math.cos(elev), Math.sin(elev), Math.sin(t) * Math.cos(elev));
            var p = smoke.add(pos.add(dir.scale(4 + 9 * out)).add(0, 3, 0), dir.scale(0.4 + 0.7 * out), 6.5 + 4 * Fx.unit(e.seed, i, 84),
                    (float) (8 + 22 * Fx.unit(e.seed, i, 85)), (float) (life * (0.78 + 0.2 * Fx.unit(e.seed, i, 86))), 0, false);
            p.inCloud = true;
            p.growTicks = 110;
            p.tone = (float) (0.1 + 0.8 * out);
        }
        // The stem, fed off the ground for its first quarter of a minute.
        int stem = Math.max(16, Math.round(42 * detail));
        for (int i = 0; i < stem; i++) {
            double t = Fx.unit(e.seed, i, 91) * Math.PI * 2, out = 2 + 6 * Fx.unit(e.seed, i, 92);
            float start = 14 + 290f * i / stem;
            var p = smoke.add(pos.add(Math.cos(t) * out, 1.5, Math.sin(t) * out), Vec3.ZERO, 4.2 + 2 * Fx.unit(e.seed, i, 93), start,
                    (life - start) * (float) (0.7 + 0.25 * Fx.unit(e.seed, i, 94)), 0, false);
            p.inCloud = true;
            p.growTicks = 60;
            p.tone = 0.45f;
        }
        // A skirt of dust rolling out low behind the shockwave.
        int skirt = Math.max(10, Math.round(24 * detail));
        for (int i = 0; i < skirt; i++) {
            double t = Math.PI * 2 * (i + Fx.unit(e.seed, i, 95)) / skirt;
            Vec3 dir = new Vec3(Math.cos(t), 0, Math.sin(t));
            smoke.add(pos.add(dir.scale(13)).add(0, 2, 0), dir.scale(1.9 + 1.6 * Fx.unit(e.seed, i, 96)), 3.5 + 2 * Fx.unit(e.seed, i, 97),
                    3, (float) (130 + 120 * Fx.unit(e.seed, i, 98)), 0.004f, true);
        }
        return smoke;
    }
}
