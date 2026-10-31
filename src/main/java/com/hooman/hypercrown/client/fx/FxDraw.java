package com.hooman.hypercrown.client.fx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Builds camera-relative world-space geometry for gem effects. Every shape writes quads with effect-local UVs that
 * the shaders turn into light; nothing here is a particle. Segment counts are scaled by the quality setting and
 * capped, so a single effect can never produce unbounded geometry.
 */
final class FxDraw {
    private final MultiBufferSource buffers;
    private final double camX, camY, camZ;
    private final Vector3f left, up;
    final float detail;
    final float brightness;
    final float flash;
    final float time; // client game time in ticks, for slow rotation

    FxDraw(MultiBufferSource buffers, Camera camera, float detail, float brightness, float flash, float time) {
        this.buffers = buffers;
        Vec3 pos = camera.getPosition();
        this.camX = pos.x; this.camY = pos.y; this.camZ = pos.z;
        this.left = new Vector3f(camera.getLeftVector());
        this.up = new Vector3f(camera.getUpVector());
        this.detail = detail;
        this.brightness = brightness;
        this.flash = flash;
        this.time = time;
    }

    Vec3 camera() { return new Vec3(camX, camY, camZ); }

    int segments(int base) { return Math.max(8, Math.min(160, Math.round(base * detail))); }

    private VertexConsumer buffer(FxLayer layer) {
        return buffers.getBuffer(switch (layer) {
            case BAND -> GemFxRenderTypes.BAND;
            case ARC -> GemFxRenderTypes.ARC;
            case DISC -> GemFxRenderTypes.DISC;
            case SMOKE -> GemFxRenderTypes.SMOKE;
        });
    }

    private void vertex(VertexConsumer vc, double x, double y, double z, float u, float v, float[] c, float a) {
        vc.addVertex((float) (x - camX), (float) (y - camY), (float) (z - camZ)).setUv(u, v)
                .setColor(c[0], c[1], c[2], Math.max(0f, Math.min(1f, a)));
    }

    private float glow(FxLayer layer, float alpha) {
        return layer == FxLayer.SMOKE ? alpha : alpha * brightness;
    }

    /** Horizontal annulus. v runs from the inner (0) to the outer (1) edge; u runs around and scrolls. */
    void ring(FxLayer layer, Vec3 c, double inner, double outer, double y, float[] color, float alpha, float scroll, int segs) {
        if (outer <= 0 || alpha <= 0.002f) return;
        VertexConsumer vc = buffer(layer);
        float a = glow(layer, alpha);
        int n = segments(segs);
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            float u0 = (float) i / n * 8 + scroll, u1 = (float) (i + 1) / n * 8 + scroll;
            vertex(vc, c.x + Math.cos(a0) * inner, c.y + y, c.z + Math.sin(a0) * inner, u0, 0, color, a);
            vertex(vc, c.x + Math.cos(a1) * inner, c.y + y, c.z + Math.sin(a1) * inner, u1, 0, color, a);
            vertex(vc, c.x + Math.cos(a1) * outer, c.y + y, c.z + Math.sin(a1) * outer, u1, 1, color, a);
            vertex(vc, c.x + Math.cos(a0) * outer, c.y + y, c.z + Math.sin(a0) * outer, u0, 1, color, a);
        }
    }

    /** A ring whose radius follows {@code radiusAt(angle)} (the jagged crater rim). */
    void jaggedRing(FxLayer layer, Vec3 c, java.util.function.DoubleUnaryOperator radiusAt, double width, double y,
                    float[] color, float alpha, float scroll, int segs) {
        if (alpha <= 0.002f) return;
        VertexConsumer vc = buffer(layer);
        float a = glow(layer, alpha);
        int n = segments(segs);
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            double r0 = radiusAt.applyAsDouble(a0), r1 = radiusAt.applyAsDouble(a1);
            float u0 = (float) i / n * 10 + scroll, u1 = (float) (i + 1) / n * 10 + scroll;
            vertex(vc, c.x + Math.cos(a0) * (r0 - width), c.y + y, c.z + Math.sin(a0) * (r0 - width), u0, 0, color, a);
            vertex(vc, c.x + Math.cos(a1) * (r1 - width), c.y + y, c.z + Math.sin(a1) * (r1 - width), u1, 0, color, a);
            vertex(vc, c.x + Math.cos(a1) * (r1 + width), c.y + y, c.z + Math.sin(a1) * (r1 + width), u1, 1, color, a);
            vertex(vc, c.x + Math.cos(a0) * (r0 + width), c.y + y, c.z + Math.sin(a0) * (r0 + width), u0, 1, color, a);
        }
    }

    /** Vertical cylinder wall (shock fronts, funnels, columns). v runs bottom (0) to top (1). */
    void wall(FxLayer layer, Vec3 c, double rBottom, double rTop, double y0, double y1, float[] color, float alpha,
              float scroll, float twist, int segs) {
        if (alpha <= 0.002f || (rBottom <= 0 && rTop <= 0)) return;
        VertexConsumer vc = buffer(layer);
        float a = glow(layer, alpha);
        int n = segments(segs);
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            float u0 = (float) i / n * 6 + scroll, u1 = (float) (i + 1) / n * 6 + scroll;
            vertex(vc, c.x + Math.cos(a0) * rBottom, c.y + y0, c.z + Math.sin(a0) * rBottom, u0, 0, color, a);
            vertex(vc, c.x + Math.cos(a1) * rBottom, c.y + y0, c.z + Math.sin(a1) * rBottom, u1, 0, color, a);
            vertex(vc, c.x + Math.cos(a1 + twist) * rTop, c.y + y1, c.z + Math.sin(a1 + twist) * rTop, u1, 1, color, a);
            vertex(vc, c.x + Math.cos(a0 + twist) * rTop, c.y + y1, c.z + Math.sin(a0 + twist) * rTop, u0, 1, color, a);
        }
    }

    /**
     * Sphere or upper hemisphere. For glow layers v encodes how edge-on each vertex is to the camera, so the band
     * shader lights the silhouette (a fresnel rim) and keeps the face see-through.
     */
    void sphere(FxLayer layer, Vec3 c, double r, boolean hemisphere, float[] color, float alpha, float scroll, int segs) {
        if (r <= 0 || alpha <= 0.002f) return;
        VertexConsumer vc = buffer(layer);
        float a = glow(layer, alpha);
        int lon = segments(segs);
        int lat = Math.max(6, lon / 2);
        double latStart = hemisphere ? 0 : -Math.PI / 2;
        for (int j = 0; j < lat; j++) {
            double t0 = latStart + (Math.PI / 2 - latStart) * j / lat;
            double t1 = latStart + (Math.PI / 2 - latStart) * (j + 1) / lat;
            for (int i = 0; i < lon; i++) {
                double p0 = Math.PI * 2 * i / lon, p1 = Math.PI * 2 * (i + 1) / lon;
                sphereVertex(vc, layer, c, r, t0, p0, (float) i / lon * 6 + scroll, color, a);
                sphereVertex(vc, layer, c, r, t0, p1, (float) (i + 1) / lon * 6 + scroll, color, a);
                sphereVertex(vc, layer, c, r, t1, p1, (float) (i + 1) / lon * 6 + scroll, color, a);
                sphereVertex(vc, layer, c, r, t1, p0, (float) i / lon * 6 + scroll, color, a);
            }
        }
    }

    private void sphereVertex(VertexConsumer vc, FxLayer layer, Vec3 c, double r, double lat, double lon, float u,
                              float[] color, float a) {
        double nx = Math.cos(lat) * Math.cos(lon), ny = Math.sin(lat), nz = Math.cos(lat) * Math.sin(lon);
        double x = c.x + nx * r, y = c.y + ny * r, z = c.z + nz * r;
        float v;
        if (layer == FxLayer.SMOKE) {
            v = (float) ((ny + 1) * 0.5);
        } else {
            double vx = camX - x, vy = camY - y, vz = camZ - z;
            double len = Math.max(1e-4, Math.sqrt(vx * vx + vy * vy + vz * vz));
            double facing = Math.abs((nx * vx + ny * vy + nz * vz) / len);
            v = (float) (0.5 + 0.5 * facing); // edge-on -> 0.5 -> brightest
        }
        vertex(vc, x, y, z, u, v, color, a);
    }

    /** Camera-facing ribbon from a to b. v runs across the ribbon; u along it. */
    void beam(FxLayer layer, Vec3 a, Vec3 b, double width, float[] color, float alpha, float uStart, float uEnd) {
        if (alpha <= 0.002f || width <= 0) return;
        Vec3 axis = b.subtract(a);
        if (axis.lengthSqr() < 1e-6) return;
        Vec3 mid = a.add(b).scale(0.5);
        Vec3 toCam = new Vec3(camX - mid.x, camY - mid.y, camZ - mid.z);
        Vec3 side = axis.cross(toCam);
        if (side.lengthSqr() < 1e-6) side = axis.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize().scale(width * 0.5);
        VertexConsumer vc = buffer(layer);
        float al = glow(layer, alpha);
        vertex(vc, a.x - side.x, a.y - side.y, a.z - side.z, uStart, 0, color, al);
        vertex(vc, b.x - side.x, b.y - side.y, b.z - side.z, uEnd, 0, color, al);
        vertex(vc, b.x + side.x, b.y + side.y, b.z + side.z, uEnd, 1, color, al);
        vertex(vc, a.x + side.x, a.y + side.y, a.z + side.z, uStart, 1, color, al);
    }

    /** Jagged lightning between two points, deterministic from the seed and re-rolled every few ticks. */
    void lightning(Vec3 a, Vec3 b, long seed, double width, float[] color, float alpha, int detailSteps) {
        int steps = Math.max(3, Math.round(detailSteps * Math.max(0.5f, detail)));
        Vec3 axis = b.subtract(a);
        double length = axis.length();
        if (length < 1e-3) return;
        Vec3 perp1 = axis.cross(new Vec3(0, 1, 0));
        if (perp1.lengthSqr() < 1e-6) perp1 = new Vec3(1, 0, 0);
        perp1 = perp1.normalize();
        Vec3 perp2 = axis.normalize().cross(perp1);
        Vec3 prev = a;
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            Vec3 point = a.add(axis.scale(t));
            if (i < steps) {
                double amp = Math.min(1.6, length * 0.08) * Math.sin(Math.PI * t);
                point = point.add(perp1.scale((Fx.unit(seed, i, 1) - 0.5) * 2 * amp))
                        .add(perp2.scale((Fx.unit(seed, i, 2) - 0.5) * 2 * amp));
            }
            beam(FxLayer.ARC, prev, point, width, color, alpha, (float) (t * 4), (float) (t * 4 + 0.5));
            prev = point;
        }
    }

    /** Camera-facing square (flash cores, sun discs, orbs). */
    void billboard(FxLayer layer, Vec3 c, double size, float[] color, float alpha, float rotation) {
        if (size <= 0 || alpha <= 0.002f) return;
        double cos = Math.cos(rotation), sin = Math.sin(rotation);
        double lx = (left.x() * cos - up.x() * sin) * size, ly = (left.y() * cos - up.y() * sin) * size, lz = (left.z() * cos - up.z() * sin) * size;
        double ux = (left.x() * sin + up.x() * cos) * size, uy = (left.y() * sin + up.y() * cos) * size, uz = (left.z() * sin + up.z() * cos) * size;
        VertexConsumer vc = buffer(layer);
        float a = glow(layer, alpha);
        vertex(vc, c.x - lx - ux, c.y - ly - uy, c.z - lz - uz, 0, 0, color, a);
        vertex(vc, c.x + lx - ux, c.y + ly - uy, c.z + lz - uz, 1, 0, color, a);
        vertex(vc, c.x + lx + ux, c.y + ly + uy, c.z + lz + uz, 1, 1, color, a);
        vertex(vc, c.x - lx + ux, c.y - ly + uy, c.z - lz + uz, 0, 1, color, a);
    }

    /** Flat horizontal square at height y (ground glows, scorch decals, engraved faces when {@code face}). */
    void ground(FxLayer layer, Vec3 c, double half, double y, float[] color, float alpha, float rotation, boolean face) {
        if (half <= 0 || alpha <= 0.002f) return;
        double cos = Math.cos(rotation) * half, sin = Math.sin(rotation) * half;
        float o = face ? 2f : 0f;
        VertexConsumer vc = buffer(layer);
        float a = glow(layer, alpha);
        vertex(vc, c.x - cos + sin, c.y + y, c.z - sin - cos, o, 0, color, a);
        vertex(vc, c.x + cos + sin, c.y + y, c.z + sin - cos, o + 1, 0, color, a);
        vertex(vc, c.x + cos - sin, c.y + y, c.z + sin + cos, o + 1, 1, color, a);
        vertex(vc, c.x - cos - sin, c.y + y, c.z - sin + cos, o, 1, color, a);
    }

    /** Flame-tongue layer for scorch decals: smoke uses v as its edge fade, so this draws v 0..1 across the square. */
    void groundSmoke(Vec3 c, double half, double y, float[] color, float alpha, float rotation) {
        ground(FxLayer.SMOKE, c, half, y, color, alpha, rotation, false);
    }
}
