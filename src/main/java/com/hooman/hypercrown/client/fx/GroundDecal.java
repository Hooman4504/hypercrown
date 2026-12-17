package com.hooman.hypercrown.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Marks projected onto the ground: drawn on the top of each block under them (steps, slopes and all), not as one flat
 * plane that floats over dips and sinks into rises, so they read clearly from anywhere. Projected straight down from a
 * little above the mark, so a mark on a creature in the air still lands on the ground below it. The ground under an
 * effect is looked up once per block it stands on and kept in {@link FxEffect#cache}.
 */
final class GroundDecal {
    private GroundDecal() {}

    /** How far above the mark the projection starts, and how far below it looks for ground. */
    private static final int ABOVE = 2, BELOW = 12;
    private static final double LIFT = 0.035;

    private record Surface(BlockPos origin, int half, float[] tops) {
        /** The top of the ground in the column at this block x and z, or NaN where there is none in reach. */
        float top(int x, int z) {
            int i = x - origin.getX() + half, j = z - origin.getZ() + half;
            if (i < 0 || j < 0 || i > half * 2 || j > half * 2) return Float.NaN;
            return tops[i * (half * 2 + 1) + j];
        }
    }

    /**
     * A ring {@code radius} out from {@code pos} on the ground, with a faint fill inside it and a ring of eight segments just
     * inside its edge; {@code t} (0 to 1, the time to the blast) lights the segments one by one and brightens the fill.
     */
    static void ring(FxDraw d, FxEffect e, Vec3 pos, double radius, float[] color, float alpha, float t) {
        if (alpha <= 0.002f) return;
        Surface ground = surface(e, pos, (int) Math.ceil(radius) + 1);
        if (ground == null) return;
        // The fill: a faint wash on each block top inside the ring, a little stronger toward the edge.
        int half = (int) Math.ceil(radius);
        BlockPos o = BlockPos.containing(pos);
        for (int x = -half; x <= half; x++) {
            for (int z = -half; z <= half; z++) {
                int bx = o.getX() + x, bz = o.getZ() + z;
                float top = ground.top(bx, bz);
                if (Float.isNaN(top)) continue;
                double dx = bx + 0.5 - pos.x, dz = bz + 0.5 - pos.z;
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > radius - 0.2) continue;
                float wash = (float) (0.1 + 0.16 * dist / radius) * (0.6f + 0.4f * t);
                double y = top + LIFT * 0.6;
                d.quad(FxLayer.SMOKE, new Vec3(bx, y, bz), new Vec3(bx + 1, y, bz), new Vec3(bx + 1, y, bz + 1), new Vec3(bx, y, bz + 1),
                        color, wash * alpha, 1);
            }
        }
        // The ring: in short pieces, each on the ground under its middle.
        int pieces = Math.max(32, (int) (radius * 14));
        for (int i = 0; i < pieces; i++) {
            double a0 = Math.PI * 2 * i / pieces, a1 = Math.PI * 2 * (i + 1) / pieces, am = (a0 + a1) / 2;
            float top = ground.top((int) Math.floor(pos.x + Math.cos(am) * radius), (int) Math.floor(pos.z + Math.sin(am) * radius));
            if (Float.isNaN(top)) continue;
            double y = top + LIFT;
            double inner = radius - 0.22, outer = radius;
            d.quad(FxLayer.SMOKE, at(pos, a0, inner, y), at(pos, a1, inner, y), at(pos, a1, outer, y), at(pos, a0, outer, y), color, 0.9f * alpha, 1);
            d.quad(FxLayer.BAND, at(pos, a0, inner - 0.15, y), at(pos, a1, inner - 0.15, y), at(pos, a1, outer + 0.1, y), at(pos, a0, outer + 0.1, y),
                    color, 0.45f * alpha, 1);
        }
        // Just inside it, a ring of eight segments, turning slowly, that go bright one by one as the time runs out.
        // Each a solid red frame (thin strokes read cleanly in daylight); it fills with light as it is reached, with a flash.
        int segments = 8;
        double inner = radius - 1.4, outer = radius - 0.55, stroke = 0.14;
        float[] frame = Fx.mix(color, Fx.rgb(0.55, 0.03, 0.02), 0.35f), bright = Fx.rgb(1.0, 0.3, 0.16), flash = Fx.rgb(1.0, 0.85, 0.7);
        float steady = Math.max(alpha, 0.85f * Math.min(1, alpha * 1.6f));
        for (int i = 0; i < segments; i++) {
            float lit = Fx.clamp01(t * segments - i);
            float pop = lit <= 0 ? 0 : lit < 1 ? 1 : Math.max(0, 1 - (t * segments - i - 1) * 2.5f);
            double from = d.time * 0.03 + Math.PI * 2 * i / segments + 0.09, span = Math.PI * 2 / segments - 0.18;
            float[] edge = Fx.mix(Fx.mix(frame, bright, lit), flash, 0.6f * pop);
            double endSpan = stroke / ((inner + outer) / 2);
            // Each stroke solid with a glow over it, the way the reach's own edge is drawn.
            for (FxLayer layer : new FxLayer[]{FxLayer.SMOKE, FxLayer.BAND}) {
                double g = layer == FxLayer.BAND ? 0.08 : 0, ga = g / ((inner + outer) / 2);
                float al = layer == FxLayer.BAND ? 0.6f * steady : steady;
                band(d, ground, pos, inner - g, inner + stroke + g, from - ga, span + 2 * ga, layer, edge, al, 1.6);
                band(d, ground, pos, outer - stroke - g, outer + g, from - ga, span + 2 * ga, layer, edge, al, 1.6);
                band(d, ground, pos, inner + stroke, outer - stroke, from - ga, endSpan + 2 * ga, layer, edge, al, 1.6);
                band(d, ground, pos, inner + stroke, outer - stroke, from + span - endSpan - ga, endSpan + 2 * ga, layer, edge, al, 1.6);
            }
            // The fill: a faint red glow until reached, then bright.
            band(d, ground, pos, inner, outer, from, span, FxLayer.BAND, Fx.mix(bright, flash, 0.5f * pop),
                    (0.18f + 0.7f * lit + 0.4f * pop) * steady, 1.3);
        }
    }

    /** Part of an annulus on the ground, in pieces each lying on the block under its middle. */
    private static void band(FxDraw d, Surface ground, Vec3 pos, double inner, double outer, double from, double span,
                             FxLayer layer, float[] color, float alpha, double lift) {
        int pieces = Math.max(3, (int) Math.ceil(span * outer * 2.5));
        double mid = (inner + outer) / 2;
        for (int i = 0; i < pieces; i++) {
            double a0 = from + span * i / pieces, a1 = from + span * (i + 1) / pieces, am = (a0 + a1) / 2;
            float top = ground.top((int) Math.floor(pos.x + Math.cos(am) * mid), (int) Math.floor(pos.z + Math.sin(am) * mid));
            if (Float.isNaN(top)) continue;
            double y = top + LIFT * lift;
            d.quad(layer, at(pos, a0, inner, y), at(pos, a1, inner, y), at(pos, a1, outer, y), at(pos, a0, outer, y), color, alpha, 1);
        }
    }

    private static Vec3 at(Vec3 c, double angle, double r, double y) {
        return new Vec3(c.x + Math.cos(angle) * r, y, c.z + Math.sin(angle) * r);
    }

    private static Surface surface(FxEffect e, Vec3 pos, int half) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return null;
        BlockPos origin = BlockPos.containing(pos);
        if (e.cache instanceof Surface s && s.origin().equals(origin) && s.half() == half) return s;
        int size = half * 2 + 1;
        float[] tops = new float[size * size];
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                int x = origin.getX() - half + i, z = origin.getZ() - half + j;
                tops[i * size + j] = top(level, at, x, origin.getY() + ABOVE, origin.getY() - BELOW, z);
            }
        }
        Surface s = new Surface(origin, half, tops);
        e.cache = s;
        return s;
    }

    /** Going down the column from {@code from}: the first top of a block you could stand on, or of water or lava. */
    private static float top(ClientLevel level, BlockPos.MutableBlockPos at, int x, int from, int to, int z) {
        for (int y = from; y >= to; y--) {
            at.set(x, y, z);
            BlockState state = level.getBlockState(at);
            FluidState fluid = state.getFluidState();
            if (!fluid.isEmpty()) return y + fluid.getHeight(level, at);
            VoxelShape shape = state.getCollisionShape(level, at);
            if (!shape.isEmpty()) return (float) (y + shape.max(Direction.Axis.Y));
        }
        return Float.NaN;
    }
}
