package com.hooman.hypercrown.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The ruby's smoke, moved a tick at a time on this client: each puff carries its own speed, rises as it cools, slows in
 * the air, and runs into real blocks. Puffs hitting the ground or a ceiling flatten their fall into a spread along it,
 * away from the blast; those hitting a wall turn their push upward and roll up and over it; so smoke pours out of holes
 * and along corridors instead of through them. Not a fluid simulation: a few dozen puffs, each looking at a block or
 * two a tick.
 */
final class RubySmoke {
    static final class Puff {
        Vec3 pos, prev, vel;
        final double size;
        final float start, life, buoyancy;
        final boolean dust;
        final int index;
        boolean grounded;
        /** Carried by the mushroom cloud's rising, rolling air ({@link Cloud}) rather than rising on its own. */
        boolean inCloud;
        /** Ticks to grow to full size; and how pale it ends (0 dark, 1 pale). */
        float growTicks = 28, tone;

        Puff(int index, Vec3 pos, Vec3 vel, double size, float start, float life, float buoyancy, boolean dust) {
            this.index = index;
            this.pos = pos;
            this.prev = pos;
            this.vel = vel;
            this.size = size;
            this.start = start;
            this.life = life;
            this.buoyancy = buoyancy;
            this.dust = dust;
        }
    }

    final List<Puff> puffs = new ArrayList<>();
    final Vec3 origin;
    private int stepped;
    /** The mushroom cloud's air, if this blast makes one. */
    Cloud cloud;
    /**
     * The puffs' colours, if not the ruby's own: fresh (lit from inside), a moment later, then settling between dark and
     * pale; and dust, fresh and settled.
     */
    float[][] palette;

    /**
     * How the air moves over a large blast, which is what makes the mushroom. The hot middle of the blast rises fastest,
     * quickly at first and then slowly, and never quite stops. Air is drawn in along the ground toward the middle and up
     * a column under it (the stem). Round the rising middle the air rolls in a ring: up the inside, outward over the
     * top, down the outside and back in underneath (the cap), the ring slowly widening and weakening as it rises.
     */
    static final class Cloud {
        final double height, ring, spin, scale;

        /** {@code height}: how high the middle has risen by the time the ring settles; {@code ring}: its radius. */
        Cloud(double height, double ring, double spin, double scale) {
            this.height = height;
            this.ring = ring;
            this.spin = spin;
            this.scale = scale;
        }

        /** How high the hot middle is, {@code t} ticks after the blast. */
        double core(double t) { return height * (1 - Math.exp(-t / 45)) + 0.012 * scale * t; }

        /** The air's speed at a point, {@code t} ticks after the blast. */
        Vec3 flow(Vec3 origin, Vec3 at, double t) {
            double dx = at.x - origin.x, dz = at.z - origin.z, rho = Math.sqrt(dx * dx + dz * dz);
            Vec3 out = rho < 1e-3 ? Vec3.ZERO : new Vec3(dx / rho, 0, dz / rho);
            Vec3 round = new Vec3(-out.z, 0, out.x);
            double y = at.y - origin.y, core = core(t);
            double ringR = ring * (1 + t / 260);
            double strength = spin * Math.exp(-t / 220);
            // The rolling ring: round the circle of radius ringR at the middle's height.
            double dr = rho - ringR, dy = y - core, dist = Math.sqrt(dr * dr + dy * dy);
            double fall = strength / (1 + Math.pow(dist / (ring * 0.9), 2));
            double c = Math.max(dist, 0.6);
            double vRho = dy / c * fall, vY = -dr / c * fall;
            // The middle rising, and the stem: air rising up the axis under it.
            double rise = (core(t + 1) - core) + 0.01 * scale;
            if (y < core) vY += (0.06 + 0.22 * Math.exp(-t / 60)) * Math.sqrt(scale) * Math.exp(-Math.pow(rho / (ring * 0.55), 2));
            vY += rise * Math.exp(-Math.pow(dist / (ring * 1.6), 2)) + 0.008 * scale;
            // Drawn in along the ground toward the stem.
            if (y < core * 0.6) vRho -= 0.05 * Math.sqrt(scale) * Math.exp(-y / 3) * Math.exp(-t / 120) * Math.min(1, rho / ring);
            // A little turning about the axis, so it churns rather than moving in flat sheets.
            double turn = 0.015 * Math.sqrt(scale) * Math.exp(-t / 150);
            return out.scale(vRho).add(round.scale(turn)).add(0, vY, 0);
        }
    }

    RubySmoke(Vec3 origin) { this.origin = origin; }

    Puff add(Vec3 pos, Vec3 vel, double size, float start, float life, float buoyancy, boolean dust) {
        Puff p = new Puff(puffs.size(), pos, vel, size, start, life, buoyancy, dust);
        puffs.add(p);
        return p;
    }

    /** Moves every puff up to this tick of the effect's life. */
    void advance(float age) {
        ClientLevel level = Minecraft.getInstance().level;
        int target = (int) Math.floor(age);
        int steps = 0;
        while (stepped < target && steps++ < 120) {
            stepped++;
            for (Puff p : puffs) {
                p.prev = p.pos;
                if (stepped < p.start || stepped > p.start + p.life) continue;
                step(level, p);
            }
        }
    }

    private void step(ClientLevel level, Puff p) {
        // Rises as it cools (more once it has slowed), loses speed to the air.
        if (p.inCloud && cloud != null) {
            // Carried by the cloud's air, with a little weight of its own.
            p.vel = p.vel.scale(0.82).add(cloud.flow(origin, p.pos, stepped).scale(0.18));
        } else {
            // Rises as it cools (less once it rests on something), loses speed to the air.
            double up = p.buoyancy * (p.grounded ? 0.5 : 1);
            p.vel = p.vel.scale(p.dust ? 0.86 : 0.9).add(0, up, 0);
        }
        double reach = Math.max(0.3, p.size * 0.45); // how far ahead of its middle a puff feels a block
        double vx = p.vel.x, vy = p.vel.y, vz = p.vel.z;
        Vec3 at = p.pos;
        // Up and down first: the ground and ceilings.
        if (vy != 0 && solid(level, at.add(0, vy + Math.signum(vy) * reach, 0))) {
            Vec3 away = new Vec3(at.x - origin.x, 0, at.z - origin.z);
            away = away.lengthSqr() < 1e-4 ? new Vec3(Math.cos(p.index * 2.4), 0, Math.sin(p.index * 2.4)) : away.normalize();
            double spread = Math.abs(vy) * 1.4 + (vy < 0 ? 0.06 : 0.03);
            vx += away.x * spread;
            vz += away.z * spread;
            vy = 0;
            p.grounded = true;
        } else p.grounded = vy <= 0 && solid(level, at.add(0, -reach - 0.15, 0));
        at = at.add(0, vy, 0);
        // Then sideways, one axis at a time, so a wall stops only the part of the push into it, which rolls up it.
        if (vx != 0 && solid(level, at.add(vx + Math.signum(vx) * reach, 0, 0))) {
            vy += Math.abs(vx) * 0.7;
            vz += vz * 0.3;
            vx = -vx * 0.1;
        }
        at = at.add(vx, 0, 0);
        if (vz != 0 && solid(level, at.add(0, 0, vz + Math.signum(vz) * reach))) {
            vy += Math.abs(vz) * 0.7;
            vx += vx * 0.3;
            vz = -vz * 0.1;
        }
        at = at.add(0, 0, vz);
        // Never left inside a block: lifted out of one it has been pushed into.
        if (solid(level, at)) at = at.add(0, 0.5, 0);
        p.pos = at;
        p.vel = new Vec3(vx, vy, vz);
    }

    private static boolean solid(ClientLevel level, Vec3 at) {
        if (level == null) return false;
        BlockPos pos = BlockPos.containing(at);
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && state.isSolid();
    }

    /** Draws the puffs, moved smoothly between ticks. */
    void draw(FxDraw d, float age, float partial, double scale, float k) {
        for (Puff p : puffs) {
            float a = age - p.start;
            if (a < 0 || a > p.life) continue;
            Vec3 at = p.prev.lerp(p.pos, Fx.clamp01(partial));
            float grow = Fx.easeOut(a / (p.dust ? 16 : p.growTicks));
            double r = p.size * (0.45 + 0.75 * grow) * (p.grounded ? 1.15 : 1);
            if (palette != null) {
                float[] fresh = Fx.mix(palette[0], palette[1], Fx.clamp01(a / 40));
                float[] tinted = p.dust ? Fx.mix(palette[4], palette[5], Fx.clamp01(a / 40))
                        : Fx.mix(fresh, Fx.mix(palette[2], palette[3], p.tone), Fx.clamp01((a - 30) / 90));
                float solid = (p.dust ? 0.65f : 0.88f) * Fx.clamp01(a / 4) * Fx.fade((a - p.life * 0.4) / (p.life * 0.6)) * k;
                solid *= RubyBlastPainters.nearFade(d, at, r);
                // A soft round of cloud about each, so a big, long-lived cloud reads as one mass and not as balls.
                d.mist(at, r * 1.75, tinted, solid, p.index + 0.002f * a, p.index);
                d.mist(at, r * 1.3, Fx.mix(tinted, palette[3], 0.25), solid * 0.8f, -0.003f * a, p.index + 7);
                // (Its firm heart goes first as it thins out, or old smoke would end as a sky full of bubbles.)
                d.sphere(FxLayer.SMOKE, at, r * 0.92, false, tinted, solid * 0.9f * Fx.fade((a - 120) / 260), d.time * 0.004f + p.index, 16);
                continue;
            }
            float[] lit = Fx.mix(Fx.rgb(0.75, 0.3, 0.1), Fx.rgb(0.13, 0.08, 0.07), Fx.clamp01(a / 9));
            float[] color = p.dust ? Fx.mix(Fx.rgb(0.55, 0.47, 0.4), Fx.rgb(0.36, 0.33, 0.32), Fx.clamp01(a / 20))
                    : Fx.mix(lit, Fx.mix(Fx.rgb(0.3, 0.27, 0.26), Fx.rgb(0.52, 0.49, 0.47), p.tone), Fx.clamp01((a - 6) / 30));
            float alpha = (p.dust ? 0.6f : 0.75f) * Fx.clamp01(a / 3) * Fx.fade((a - p.life * 0.4) / (p.life * 0.6)) * k;
            d.sphere(FxLayer.SMOKE, at, r, false, color, alpha * RubyBlastPainters.nearFade(d, at, r), d.time * 0.015f + p.index, 20);
        }
    }
}
