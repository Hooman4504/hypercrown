package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.CatastropheGem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Zero Hook, seen ({@code ability.ZeroHook}): a three-barbed head of ice on a chain of ice links from the wearer's hand,
 * flying out, holding what it caught (following a creature as it is hauled in), going back and breaking up; and the wave,
 * rings of small ice-spike clusters bursting out of the ground one ring after another, then shattering. All of it in the
 * Frost Topaz's ice ({@link IceFx}).
 */
final class HookFxPainters {
    private HookFxPainters() {}

    /** How far apart the chain's links are, and how long and wide each is (they overlap, as a chain's do). */
    private static final double LINK_STEP = 0.26, LINK_LENGTH = 0.36, LINK_WIDTH = 0.17;

    private static Entity entity(FxEffect e, int index) {
        ClientLevel level = Minecraft.getInstance().level;
        int id = Math.round(e.extra(index, -1));
        return level == null || id < 0 ? null : level.getEntity(id);
    }

    private static float[] pale() {
        return Fx.mix(Fx.color(CatastropheGem.FROST_TOPAZ), Fx.WHITE, 0.6);
    }

    /** Where the wearer holds the chain: their right hand, or (seen from their own eyes) just below and right of the view. */
    static Vec3 hand(Entity caster, float partial) {
        Minecraft mc = Minecraft.getInstance();
        float yaw = caster.getViewYRot(partial) * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 look = caster.getViewVector(partial);
        if (caster == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson())
            return caster.getEyePosition(partial).add(look.scale(0.55)).add(right.scale(0.32)).add(0, -0.3, 0);
        return caster.getPosition(partial).add(0, caster.getBbHeight() * 0.62, 0).add(right.scale(0.38)).add(look.scale(0.25));
    }

    /** The hook and its chain. */
    static void hook(FxDraw d, FxEffect e, Vec3 pos, float age, float k) {
        Entity caster = entity(e, CrownVisuals.HEADER);
        if (caster == null) return;
        float partial = d.time - (float) Math.floor(d.time);
        Vec3 hand = hand(caster, partial);
        float flight = Math.max(1, e.extra(CrownVisuals.HEADER + 1, 1));
        Entity target = entity(e, CrownVisuals.HEADER + 2);
        int caught = Math.round(e.extra(CrownVisuals.HEADER + 3, 0));
        Vec3 dest = target != null && target.isAlive() ? target.getPosition(partial).add(0, target.getBbHeight() * 0.55, 0) : pos;
        Vec3 head;
        if (age < flight) {
            head = hand.lerp(dest, Fx.easeOut(age / flight * 0.85 + 0.15));
        } else if (caught == 0) {
            float back = (age - flight) / flight;
            if (back >= 1) return;
            head = dest.lerp(hand, back * back);
        } else {
            head = dest;
        }
        // It lashes as it flies out and as a miss comes back, and snaps taut a few ticks after it catches.
        float lash = age < flight ? 1 : caught == 0 ? 0.8f : (float) Math.exp(-(age - flight) / 3.0);
        chain(d, hand, head, e.seed, k, 0.32 * lash, age);
        Vec3 dir = head.subtract(hand);
        if (dir.lengthSqr() > 1e-4) head(d, head, dir.normalize(), e.seed, k);
    }

    /** The chain going back to the hand from where the hook held, breaking up as it comes. */
    static void back(FxDraw d, FxEffect e, Vec3 pos, float age, float k) {
        Entity caster = entity(e, CrownVisuals.HEADER);
        if (caster == null || age > 8) return;
        float partial = d.time - (float) Math.floor(d.time);
        Vec3 hand = hand(caster, partial);
        float p = Fx.clamp01(age / 6);
        Vec3 head = pos.lerp(hand, p * p);
        chain(d, hand, head, e.seed, k * (1 - Fx.clamp01((age - 5) / 3)), 0.28, age);
        // Links that broke off where the hook let go, falling away.
        for (int i = 0; i < 8; i++) {
            Vec3 dir = new Vec3(Fx.unit(e.seed, i, 50) - 0.5, Fx.unit(e.seed, i, 51) * 0.8, Fx.unit(e.seed, i, 52) - 0.5);
            Vec3 at = pos.add(dir.scale(age * 0.35)).add(0, -0.012 * age * age, 0);
            IceFx.fragment(d, at, 0.06 + 0.04 * Fx.unit(e.seed, i, 53), e.seed + i, age * 0.7, k * (1 - Fx.clamp01(age / 8)));
        }
    }

    /**
     * A chain of ice links from {@code a} to {@code b}, with a faint cold light along it, whipping as REAP's chain does: a
     * wave runs along it from the hand ({@code whip} blocks across at most, none at either end), with a smaller one a
     * quarter turn round and out of step, so it coils a little rather than waving flat; each link turns with the line.
     */
    private static void chain(FxDraw d, Vec3 a, Vec3 b, long seed, float alpha, double whip, float age) {
        Vec3 span = b.subtract(a);
        double length = span.length();
        if (length < 0.05 || alpha <= 0.002f) return;
        Vec3 axis = span.scale(1 / length);
        Vec3 side = axis.cross(Math.abs(axis.y) > 0.9 ? new Vec3(1, 0, 0) : UP).normalize(), other = axis.cross(side).normalize();
        // As much whip for its length on a long chain as on a short one (REAP's is short), and never enough to fold it.
        double amplitude = whip * Math.min(4.5, length / 5);
        java.util.function.DoubleFunction<Vec3> at = s -> {
            double envelope = Math.sin(Math.PI * s);
            double w = Math.sin(Math.PI * 2.5 * s - age * 0.9) * amplitude * envelope;
            double c = Math.sin(Math.PI * 3.5 * s - age * 1.3 + 1.1) * amplitude * 0.35 * envelope;
            return a.add(span.scale(s)).add(side.scale(w)).add(other.scale(c));
        };
        int links = Math.min(140, (int) Math.ceil(length / LINK_STEP));
        double ds = 0.5 / Math.max(1, links);
        for (int i = 0; i < links; i++) {
            double s = Math.min(1, (i + 0.5) * LINK_STEP / length);
            Vec3 here = at.apply(s), tangent = at.apply(Math.min(1, s + ds)).subtract(at.apply(Math.max(0, s - ds)));
            Vec3 dir = tangent.lengthSqr() < 1e-8 ? axis : tangent.normalize();
            IceFx.link(d, here, dir, LINK_LENGTH, LINK_WIDTH, (i % 2) * Math.PI / 2, seed + i, alpha);
        }
        // The cold light along it, in pieces that follow the curve.
        int pieces = Math.max(1, Math.min(24, (int) Math.ceil(length / 1.5)));
        Vec3 from = a;
        for (int i = 1; i <= pieces; i++) {
            Vec3 to = at.apply((double) i / pieces);
            d.beam(FxLayer.BAND, from, to, 0.07, pale(), 0.18f * alpha, 0.1f, 0.9f);
            from = to;
        }
    }

    /** The hook's head: a spike of ice pointing on, and three barbs swept back from just behind its point. */
    private static void head(FxDraw d, Vec3 tip, Vec3 dir, long seed, float alpha) {
        IceFx.spike(d, tip.subtract(dir.scale(0.7)), dir, 0.75, 0.1, seed, 1, alpha, 0.25f);
        Vec3 side = Math.abs(dir.y) < 0.9 ? dir.cross(new Vec3(0, 1, 0)).normalize() : dir.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 other = dir.cross(side).normalize();
        Vec3 root = tip.subtract(dir.scale(0.28));
        for (int i = 0; i < 3; i++) {
            double a = Math.PI * 2 * i / 3 + 0.4;
            Vec3 out = side.scale(Math.cos(a)).add(other.scale(Math.sin(a)));
            Vec3 barb = dir.scale(-0.75).add(out.scale(0.7)).normalize();
            IceFx.spike(d, root, barb, 0.42, 0.06, seed * 7 + i, 1, alpha, 0.15f);
        }
    }

    /**
     * The wave: rings of ice-spike clusters, each bursting up as the front reaches it, then shattering. Small at the middle,
     * where the hook went in, and growing as the wave runs out; how big they get at the edge is how far the dive fell
     * ({@code big}, 0 to 1): a short drop ends in knee-high spikes, a long one in spikes taller than the wearer.
     */
    static void wave(FxDraw d, FxEffect e, Vec3 pos, float age, float k) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        double radius = e.radius;
        float big = Fx.clamp01(e.extra(CrownVisuals.HEADER, 0));
        int ticks = com.hooman.hypercrown.ability.ZeroHook.waveTicks(radius);
        double front = Math.min(radius, radius * age / ticks);
        if (age < ticks + 4)
            d.ring(FxLayer.BAND, pos, Math.max(0, front - 0.7), front + 0.15, 0.08, pale(),
                    0.7f * k * (1 - Fx.clamp01((age - ticks) / 4)), d.time * 0.05f, 72);
        Vec3 eye = d.camera();
        for (WaveSpray s : waveSprays(e, level, pos, d.detail())) {
            float local = age - (float) (s.at / radius * ticks);
            if (local < 0) continue;
            // Each spray bursts out of the ground in a tick or two, stands, then breaks; off screen it isn't drawn (its
            // pieces fly a few blocks as it breaks, so it counts as seen a little further out then).
            boolean breaking = local >= WAVE_STANDS;
            if (!d.visible(s.base.add(0, s.size * 0.5, 0), s.size * 1.2 + (breaking ? 3 : 0))) continue;
            // Cold air off it: a puff of mist at a time, sinking and spreading, thinning as it breaks (every spray at
            // high quality, fewer below, none past 48 blocks).
            long seed = s.shards[0].seed();
            int every = d.detail() >= 0.9f ? 1 : d.detail() >= 0.6f ? 2 : 3;
            if (Math.floorMod(seed, every) == 0 && s.base.distanceToSqr(eye) < 48 * 48) {
                float thin = breaking ? 1 - Fx.clamp01((local - WAVE_STANDS) / (WAVE_BREAK_SECONDS * 20)) : Fx.clamp01(local / 4);
                IceFx.mist(d, s.base, s.size, seed, local, k * thin, 1);
            }
            // So many shards, seen for a second: a stage fewer each, and fewer sides from 32 blocks off.
            IceSink sprays = IceFx.atDetail(d, s.base.distanceToSqr(eye) > 32 * 32 ? 0.5f : 0.75f);
            if (breaking) {
                s.standing = null;
                IceFx.shatter(sprays, s.shards, s.base, UP, s.size, (local - WAVE_STANDS) / 20f, k, 2, WAVE_BREAK_SECONDS);
            } else if (local < s.rise) {
                IceFx.grow(sprays, s.shards, local / s.rise, k, 0.35f);
            } else {
                // Grown, it doesn't change until it breaks: built once, then drawn as kept.
                if (s.standing == null) {
                    s.standing = new IceMesh(s.base, sprays.detail(), d);
                    IceFx.grow(s.standing, s.shards, 1, 1, 0.35f);
                }
                d.ice(s.standing, k);
            }
        }
    }

    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** How long the slam's ice stands before it breaks, in ticks. */
    private static final float WAVE_STANDS = 12;
    /**
     * How long the slam's broken ice lasts, in seconds: a spike breaks into two pieces (one if it is under a block long),
     * three-sided, that fly, land and fade. Its breaking was the costliest part of a slam to draw (rebuilt every frame,
     * thousands of pieces), so it is shorter and in fewer pieces than other ice's.
     */
    private static final float WAVE_BREAK_SECONDS = 1.1f;

    /**
     * One spray of the slam's ice: where it stands, how far out (blocks), how big, how long it takes to come up, its shards,
     * and, once it has grown, its ice as built (drawn as kept until it breaks).
     */
    private static final class WaveSpray {
        final Vec3 base;
        final double at, size;
        final float rise;
        final IceFx.Shard[] shards;
        IceMesh standing;

        WaveSpray(Vec3 base, double at, double size, float rise, IceFx.Shard[] shards) {
            this.base = base;
            this.at = at;
            this.size = size;
            this.rise = rise;
            this.shards = shards;
        }
    }

    /**
     * Where the slam's ice stands, worked out once per wave (the ground under each spray looked up then, not every frame):
     * rings of sprays out to the edge, each thrown outward from the middle, bigger toward the edge (much bigger after a high
     * fall), and spaced by their size, so the big ones far out are fewer and the ice stays cheap to draw.
     */
    private static WaveSpray[] waveSprays(FxEffect e, ClientLevel level, Vec3 pos, float detail) {
        if (e.cache instanceof WaveSpray[] sprays) return sprays;
        double radius = e.radius;
        float big = Fx.clamp01(e.extra(CrownVisuals.HEADER, 0));
        double edge = 1.5 + 3.5 * big;
        float dense = Math.min(1f, detail + 0.2f);
        java.util.List<WaveSpray> list = new java.util.ArrayList<>();
        int ring = 0;
        for (double r = 1.2; r <= radius + 1e-3; ring++) {
            double outward = r / radius;
            double size = 0.55 + (edge - 0.55) * Math.pow(outward, 1.6);
            int count = Math.max(4, (int) Math.round(Math.PI * 2 * r / Math.max(1.6, size * 0.95) * dense));
            for (int i = 0; i < count; i++) {
                long seed = e.seed * 131 + ring * 977L + i;
                double angle = Math.PI * 2 * (i + 0.5 * Fx.unit(seed, 1, 1)) / count + ring * 0.7;
                double at = r * (0.92 + 0.16 * Fx.unit(seed, 1, 2));
                double x = pos.x + Math.cos(angle) * at, z = pos.z + Math.sin(angle) * at;
                Double ground = ground(level, x, pos.y, z);
                if (ground == null) continue;
                Vec3 base = new Vec3(x, ground, z);
                double s = size * (0.8 + 0.4 * Fx.unit(seed, 1, 3));
                int spikes = (detail < 0.6f ? 2 : 3) + (int) Math.round(2 * big * outward * Fx.unit(seed, 1, 4));
                float rise = 1.5f + 1.5f * (float) (s / 5);
                list.add(new WaveSpray(base, at, s, rise, IceFx.fan(base, UP, new Vec3(Math.cos(angle), 0, Math.sin(angle)), s, seed, spikes)));
            }
            r += Math.max(1.3, size * 0.65);
        }
        WaveSpray[] sprays = list.toArray(new WaveSpray[0]);
        e.cache = sprays;
        return sprays;
    }

    /** Two directions square to {@code axis} and to each other. */
    private static Vec3[] square(Vec3 axis) {
        Vec3 helper = Math.abs(axis.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 a = axis.cross(helper).normalize();
        return new Vec3[]{a, axis.cross(a).normalize()};
    }

    /**
     * The Permafrost Bow's great shot let go: a white flash at the bow's mouth, frost rings snapping out one after another
     * along the first blocks of its way (square to it, each wider, as the arrow passes), and shards of ice sprayed ahead.
     */
    static void bowLaunch(FxDraw d, FxEffect e, Vec3 pos, float age, float k) {
        Vec3 dir = e.aux.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : e.aux.normalize();
        Vec3[] ab = square(dir);
        float[] frost = Fx.color(CatastropheGem.FROST_TOPAZ), white = pale();
        float flash = 1 - Fx.clamp01(age / 5);
        // Not for the archer's own eyes, right at the bow: it would only white out their view.
        if (flash > 0 && d.camera().distanceToSqr(pos) > 3 * 3) {
            d.sphere(FxLayer.BAND, pos, 0.3 + 0.9 * (1 - flash), false, white, 0.9f * flash * k, 0, 24);
            d.billboard(FxLayer.DISC, pos, 1.6 + 1.2 * (1 - flash), white, 0.8f * flash * k, 0);
        }
        double[] at = {0.4, 1.8, 3.6, 5.8, 8.0};
        for (int i = 0; i < at.length; i++) {
            float local = age - i * 0.8f;
            if (local < 0 || local > 12) continue;
            float t = Fx.clamp01(local / 12), fade = (1 - t) * (1 - t);
            double r = (0.5 + 0.35 * i) + (1.2 + 0.5 * i) * Fx.easeOut(t);
            Vec3 c = pos.add(dir.scale(at[i] + 1.5 * t));
            d.hoop(FxLayer.BAND, c, ab[0], ab[1], r * 0.72, r, frost, 0.75f * fade * k, d.time * 0.1f, 56);
            d.hoop(FxLayer.ARC, c, ab[0], ab[1], r * 0.94, r * 1.02, white, 0.9f * fade * k, 0, 56);
        }
        if (age < 16) {
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * Fx.unit(e.seed, i, 1), spread = 0.15 + 0.35 * Fx.unit(e.seed, i, 2);
                Vec3 way = dir.add(ab[0].scale(Math.cos(a) * spread)).add(ab[1].scale(Math.sin(a) * spread)).normalize();
                double travel = (6 + 8 * Fx.unit(e.seed, i, 3)) * Fx.easeOut(age / 16.0);
                IceFx.fragment(d, pos.add(way.scale(travel)).subtract(0, 0.02 * age * age, 0), 0.12 + 0.1 * Fx.unit(e.seed, i, 4),
                        e.seed * 7 + i, age * 0.6, k * (1 - Fx.clamp01((age - 8) / 8)));
            }
        }
    }

    /**
     * The great shot landing: a pale flash swelling and gone, a shock ring flung out square to the way it flew, three frost
     * rings running out over the ground one after another to the blast's edge, and a crown of ice spikes bursting up all
     * around the hit, leaning out, that stands a moment and shatters.
     */
    static void bowImpact(FxDraw d, FxEffect e, Vec3 pos, float age, float k) {
        Vec3 dir = e.aux.lengthSqr() < 1e-6 ? new Vec3(0, -1, 0) : e.aux.normalize();
        Vec3[] ab = square(dir);
        double radius = Math.max(1, e.radius);
        float[] frost = Fx.color(CatastropheGem.FROST_TOPAZ), white = pale();
        float flash = 1 - Fx.clamp01(age / 8);
        if (flash > 0) {
            d.sphere(FxLayer.BAND, pos, 0.6 + 2.2 * (1 - flash), true, white, 0.85f * flash * k, 0, 32);
            d.billboard(FxLayer.DISC, pos.add(0, 0.4, 0), 3 + 3 * (1 - flash), white, 0.9f * flash * k, 0);
        }
        if (age < 9) {
            float t = Fx.clamp01(age / 9), fade = 1 - t;
            double r = 0.5 + (radius * 0.8) * Fx.easeOut(t);
            d.hoop(FxLayer.ARC, pos, ab[0], ab[1], r * 0.9, r, white, fade * k, 0, 64);
            d.hoop(FxLayer.BAND, pos, ab[0], ab[1], r * 0.6, r, frost, 0.6f * fade * k, d.time * 0.1f, 64);
        }
        for (int i = 0; i < 3; i++) {
            float local = age - i * 3;
            if (local < 0 || local > 16) continue;
            float t = Fx.clamp01(local / 16), fade = (1 - t) * (1 - t);
            double r = radius * (0.25 + (0.75 + 0.15 * i) * Fx.easeOut(t));
            d.ring(FxLayer.BAND, pos, r * 0.8, r, 0.08, frost, 0.8f * fade * k, d.time * 0.05f, 72);
            d.ring(FxLayer.ARC, pos, r * 0.96, r * 1.02, 0.1, white, 0.9f * fade * k, 0, 72);
        }
        // The crown of ice: worked out once (where each spike stands), grown in two ticks, standing, then broken.
        IceFx.Shard[] crown;
        if (e.cache instanceof IceFx.Shard[] kept) crown = kept;
        else {
            int n = 10;
            crown = new IceFx.Shard[n];
            Vec3 up = new Vec3(0, 1, 0);
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * (i + 0.4 * Fx.unit(e.seed, i, 5)) / n;
                Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                double at = 0.9 + 0.8 * Fx.unit(e.seed, i, 6), length = 1.4 + 1.2 * Fx.unit(e.seed, i, 7);
                Vec3 axis = out.scale(0.6).add(up.scale(0.8)).normalize();
                crown[i] = new IceFx.Shard(pos.add(out.scale(at)).subtract(0, 0.2, 0), axis, length, length * 0.11, e.seed * 41 + i, 0.15f * (float) Fx.unit(e.seed, i, 8));
            }
            e.cache = crown;
        }
        IceFx.mist(d, pos, 2.2, e.seed, age, k * Fx.clamp01(age / 3) * (1 - Fx.clamp01((age - 24) / 16)), 4);
        if (age < 14) IceFx.grow(d, crown, Fx.clamp01(age / 2.5f), k, 0.4f);
        else IceFx.shatter(d, crown, pos, new Vec3(0, 1, 0), 2.5, (age - 14) / 20f, k, 2, 1.2f);
    }

    /** Glaciate's ice breaking where it was held: a burst of shards, flying out and falling, in a second and a half. */
    static void iceBreak(FxDraw d, FxEffect e, Vec3 pos, float age, float k) {
        double size = Math.max(0.3, e.radius);
        IceFx.shatter(d, pos.add(0, -0.25 * size, 0), new Vec3(0, 1, 0), size, e.seed, age / 20f, k, 5);
        IceFx.mist(d, pos.add(0, -0.4 * size, 0), size, e.seed, age + 10, k * (1 - Fx.clamp01(age / 30)), 2);
    }

    /** Glaciate's ice forming: a few spikes of ice growing in toward the hand, then gone as the weapon takes their place. */
    static void iceForm(FxDraw d, FxEffect e, Vec3 pos, float age, float k) {
        if (age > 7) return;
        double size = Math.max(0.3, e.radius);
        float grow = Fx.clamp01(age / 4), fade = 1 - Fx.clamp01((age - 4) / 3);
        for (int i = 0; i < 6; i++) {
            Vec3 dir = new Vec3(Fx.unit(e.seed, i, 1) - 0.5, Fx.unit(e.seed, i, 2) - 0.3, Fx.unit(e.seed, i, 3) - 0.5).normalize();
            Vec3 base = pos.add(dir.scale(size * 0.9));
            IceFx.spike(d, base, dir.scale(-1), size * (0.5 + 0.3 * Fx.unit(e.seed, i, 4)), size * 0.07, e.seed + i, grow, k * fade, 0.4f);
        }
    }

    /** The top of the ground in a column near a height: the first block with a solid top within a few blocks, or null. */
    private static Double ground(ClientLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int dy = 2; dy >= -4; dy--) {
            at.set(Mth.floor(x), Mth.floor(y) + dy, Mth.floor(z));
            BlockState state = level.getBlockState(at);
            VoxelShape shape = state.getCollisionShape(level, at);
            if (shape.isEmpty()) continue;
            BlockPos above = at.above();
            if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty()) return null; // buried
            return at.getY() + shape.max(Direction.Axis.Y);
        }
        return null;
    }
}
