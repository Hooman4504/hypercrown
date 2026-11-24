package com.hooman.hypercrown.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Builds camera-relative world-space geometry for gem effects. Every shape writes quads with effect-local UVs that
 * the shaders turn into light; nothing here is a particle. Segment counts are scaled by the quality setting and
 * capped, so a single effect can never produce unbounded geometry.
 */
final class FxDraw {
    private final MultiBufferSource buffers;
    private final double camX, camY, camZ;
    private final Vector3f left, up;
    private final Matrix4f viewProjection;
    final float detail;
    final float brightness;
    final float flash;
    final float time; // client game time in ticks, for slow rotation

    FxDraw(MultiBufferSource buffers, Camera camera, float detail, float brightness, float flash, float time, Matrix4f viewProjection) {
        this.buffers = buffers;
        this.viewProjection = viewProjection;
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

    float aspect() {
        var window = Minecraft.getInstance().getWindow();
        return (float) window.getWidth() / Math.max(1, window.getHeight());
    }

    int segments(int base) { return Math.max(8, Math.min(160, Math.round(base * detail))); }

    private VertexConsumer buffer(FxLayer layer) {
        return buffers.getBuffer(switch (layer) {
            case BAND -> GemFxRenderTypes.BAND;
            case ARC -> GemFxRenderTypes.ARC;
            case ARC_OVER -> GemFxRenderTypes.ARC_OVER;
            case DISC -> GemFxRenderTypes.DISC;
            case SMOKE -> GemFxRenderTypes.SMOKE;
            case RIFT -> GemFxRenderTypes.RIFT;
        });
    }

    private void vertex(VertexConsumer vc, double x, double y, double z, float u, float v, float[] c, float a) {
        vc.addVertex((float) (x - camX), (float) (y - camY), (float) (z - camZ)).setUv(u, v)
                .setColor(c[0], c[1], c[2], Math.max(0f, Math.min(1f, a)));
    }

    private float glow(FxLayer layer, float alpha) {
        return layer == FxLayer.SMOKE || layer == FxLayer.RIFT ? alpha : alpha * brightness;
    }

    /** Screen position (0..1, origin bottom left) of a world point, or null if it is behind the camera. */
    float[] project(Vec3 p) {
        Vector4f clip = viewProjection.transform(new Vector4f((float) (p.x - camX), (float) (p.y - camY), (float) (p.z - camZ), 1f));
        if (clip.w < 0.05f) return null;
        return new float[]{clip.x / clip.w * 0.5f + 0.5f, clip.y / clip.w * 0.5f + 0.5f};
    }

    /**
     * Where a sphere of {@code radius} blocks around a world point lands on screen: its center (0..1, origin bottom
     * left) and its radius in screen heights. Null if the point is behind the camera.
     */
    float[] screenDisc(Vec3 p, double radius) {
        float[] center = project(p);
        float[] edge = project(p.add(left.x() * radius, left.y() * radius, left.z() * radius));
        if (center == null || edge == null) return null;
        float dx = (edge[0] - center[0]) * aspect(), dy = edge[1] - center[1];
        return new float[]{center[0], center[1], (float) Math.sqrt(dx * dx + dy * dy)};
    }

    /**
     * A tear in space across {@code center}: {@code halfWidth} runs tip to tip, {@code halfHeight} across the opening,
     * and the tips are bent by {@code sweep}. The rift shader cuts the lens out of this sheet, whose margin holds the
     * halo.
     */
    void lens(Vec3 center, Vec3 halfWidth, Vec3 halfHeight, Vec3 sweep, float[] color, float alpha, int segs) {
        if (alpha <= 0.002f) return;
        VertexConsumer vc = buffer(FxLayer.RIFT);
        float a = glow(FxLayer.RIFT, alpha);
        int n = segments(segs);
        float margin = 2.2f;
        for (int i = 0; i < n; i++) {
            float x0 = -1.1f + 2.2f * i / n, x1 = -1.1f + 2.2f * (i + 1) / n;
            Vec3 c0 = center.add(halfWidth.scale(x0)).add(sweep.scale(x0 * x0));
            Vec3 c1 = center.add(halfWidth.scale(x1)).add(sweep.scale(x1 * x1));
            Vec3 h = halfHeight.scale(margin);
            vertex(vc, c0.x - h.x, c0.y - h.y, c0.z - h.z, x0, -margin, color, a);
            vertex(vc, c1.x - h.x, c1.y - h.y, c1.z - h.z, x1, -margin, color, a);
            vertex(vc, c1.x + h.x, c1.y + h.y, c1.z + h.z, x1, margin, color, a);
            vertex(vc, c0.x + h.x, c0.y + h.y, c0.z + h.z, x0, margin, color, a);
        }
    }

    /** A real block model, centered on {@code c}, scaled and tumbled (blocks being pulled into a rift). */
    void block(BlockState state, Vec3 c, float scale, float spinX, float spinY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || scale <= 0.01f) return;
        PoseStack pose = new PoseStack();
        pose.translate(c.x - camX, c.y - camY, c.z - camZ);
        pose.mulPose(Axis.YP.rotation(spinY));
        pose.mulPose(Axis.XP.rotation(spinX));
        pose.scale(scale, scale, scale);
        pose.translate(-0.5, -0.5, -0.5);
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(c));
        mc.getBlockRenderer().renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
    }

    /** Directions to draw something tilted in: {@code x} and {@code z} span its plane, {@code y} is its up. */
    record Frame(Vec3 x, Vec3 y, Vec3 z) {
        static final Frame WORLD = new Frame(new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1));

        /** {@code c} moved by these amounts along the frame's axes. */
        Vec3 at(Vec3 c, double dx, double dy, double dz) {
            return new Vec3(c.x + x.x * dx + y.x * dy + z.x * dz, c.y + x.y * dx + y.y * dy + z.y * dz, c.z + x.z * dx + y.z * dy + z.z * dz);
        }

        /** The world's frame turned so that its up becomes {@code up} (the shortest turn, so it changes smoothly). */
        static Frame tiltedTo(Vec3 up) {
            Vec3 u = up.normalize();
            if (u.y > 0.99999) return WORLD;
            org.joml.Quaternionf turn = new org.joml.Quaternionf().rotationTo(new org.joml.Vector3f(0, 1, 0), u.toVector3f());
            org.joml.Vector3f ax = turn.transform(new org.joml.Vector3f(1, 0, 0)), az = turn.transform(new org.joml.Vector3f(0, 0, 1));
            return new Frame(new Vec3(ax), u, new Vec3(az));
        }
    }

    /** A {@link #wall} standing up along a frame's {@code y} (for one tilted with what it belongs to). */
    void wall(FxLayer layer, Frame f, Vec3 c, double rBottom, double rTop, double y0, double y1, float[] color, float alpha,
              float scroll, float twist, int segs) {
        if (alpha <= 0.002f || (rBottom <= 0 && rTop <= 0)) return;
        VertexConsumer vc = buffer(layer);
        float a = glow(layer, alpha);
        int n = segments(segs);
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            float u0 = (float) i / n * 6 + scroll, u1 = (float) (i + 1) / n * 6 + scroll;
            Vec3 p0 = f.at(c, Math.cos(a0) * rBottom, y0, Math.sin(a0) * rBottom), p1 = f.at(c, Math.cos(a1) * rBottom, y0, Math.sin(a1) * rBottom);
            Vec3 p2 = f.at(c, Math.cos(a1 + twist) * rTop, y1, Math.sin(a1 + twist) * rTop), p3 = f.at(c, Math.cos(a0 + twist) * rTop, y1, Math.sin(a0 + twist) * rTop);
            vertex(vc, p0.x, p0.y, p0.z, u0, 0, color, a);
            vertex(vc, p1.x, p1.y, p1.z, u1, 0, color, a);
            vertex(vc, p2.x, p2.y, p2.z, u1, 1, color, a);
            vertex(vc, p3.x, p3.y, p3.z, u0, 1, color, a);
        }
    }

    /** A {@link #ground} square lying in a frame's plane, {@code y} along its up. */
    void ground(FxLayer layer, Frame f, Vec3 c, double half, double y, float[] color, float alpha, float rotation, boolean face) {
        if (half <= 0 || alpha <= 0.002f) return;
        double cos = Math.cos(rotation) * half, sin = Math.sin(rotation) * half;
        float o = face ? 2f : 0f;
        VertexConsumer vc = buffer(layer);
        float a = glow(layer, alpha);
        Vec3 p0 = f.at(c, -cos + sin, y, -sin - cos), p1 = f.at(c, cos + sin, y, sin - cos), p2 = f.at(c, cos - sin, y, sin + cos), p3 = f.at(c, -cos - sin, y, -sin + cos);
        vertex(vc, p0.x, p0.y, p0.z, o, 0, color, a);
        vertex(vc, p1.x, p1.y, p1.z, o + 1, 0, color, a);
        vertex(vc, p2.x, p2.y, p2.z, o + 1, 1, color, a);
        vertex(vc, p3.x, p3.y, p3.z, o, 1, color, a);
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

    /** An annulus in the plane of unit vectors {@code a} and {@code b} (coils and shock rings around a line). */
    void hoop(FxLayer layer, Vec3 c, Vec3 a, Vec3 b, double inner, double outer, float[] color, float alpha, float scroll, int segs) {
        hoop(layer, c, a, b, inner, outer, color, alpha, scroll, segs, false);
    }

    /** Only the half of a hoop on the camera's side of its center: the part that passes in front of what it encircles. */
    void hoopFront(FxLayer layer, Vec3 c, Vec3 a, Vec3 b, double inner, double outer, float[] color, float alpha, float scroll, int segs) {
        hoop(layer, c, a, b, inner, outer, color, alpha, scroll, segs, true);
    }

    private void hoop(FxLayer layer, Vec3 c, Vec3 a, Vec3 b, double inner, double outer, float[] color, float alpha, float scroll, int segs, boolean frontOnly) {
        if (outer <= 0 || alpha <= 0.002f) return;
        VertexConsumer vc = buffer(layer);
        float al = glow(layer, alpha);
        int n = segments(segs);
        Vec3 toCamera = new Vec3(camX - c.x, camY - c.y, camZ - c.z);
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            Vec3 d0 = a.scale(Math.cos(a0)).add(b.scale(Math.sin(a0))), d1 = a.scale(Math.cos(a1)).add(b.scale(Math.sin(a1)));
            if (frontOnly && d0.add(d1).dot(toCamera) < 0) continue;
            float u0 = (float) i / n * 8 + scroll, u1 = (float) (i + 1) / n * 8 + scroll;
            vertex(vc, c.x + d0.x * inner, c.y + d0.y * inner, c.z + d0.z * inner, u0, 0, color, al);
            vertex(vc, c.x + d1.x * inner, c.y + d1.y * inner, c.z + d1.z * inner, u1, 0, color, al);
            vertex(vc, c.x + d1.x * outer, c.y + d1.y * outer, c.z + d1.z * outer, u1, 1, color, al);
            vertex(vc, c.x + d0.x * outer, c.y + d0.y * outer, c.z + d0.z * outer, u0, 1, color, al);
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

    /** A flat four-cornered face, its corners in order round it; u runs from p0 to p1 (0 to {@code uEnd}), v from p1 to p2. */
    void quad(FxLayer layer, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float[] color, float alpha, float uEnd) {
        if (alpha <= 0.002f) return;
        VertexConsumer vc = buffer(layer);
        float a = glow(layer, alpha);
        vertex(vc, p0.x, p0.y, p0.z, 0, 0, color, a);
        vertex(vc, p1.x, p1.y, p1.z, uEnd, 0, color, a);
        vertex(vc, p2.x, p2.y, p2.z, uEnd, 1, color, a);
        vertex(vc, p3.x, p3.y, p3.z, 0, 1, color, a);
    }

    /** A hard-edged camera-facing disc of flat color, with none of the smoke layer's billows; see gem_smoke.fsh. */
    void solidDisc(Vec3 c, double radius, float[] color, float alpha) {
        if (radius <= 0 || alpha <= 0.002f) return;
        double lx = left.x() * radius, ly = left.y() * radius, lz = left.z() * radius;
        double ux = up.x() * radius, uy = up.y() * radius, uz = up.z() * radius;
        VertexConsumer vc = buffer(FxLayer.SMOKE);
        vertex(vc, c.x - lx - ux, c.y - ly - uy, c.z - lz - uz, 0, 2, color, alpha);
        vertex(vc, c.x + lx - ux, c.y + ly - uy, c.z + lz - uz, 1, 2, color, alpha);
        vertex(vc, c.x + lx + ux, c.y + ly + uy, c.z + lz + uz, 1, 3, color, alpha);
        vertex(vc, c.x - lx + ux, c.y - ly + uy, c.z - lz + uz, 0, 3, color, alpha);
    }

    /**
     * A flat disk orbiting a body of radius {@code shadow}, in the plane of unit vectors {@code a} and {@code b}. The part
     * behind the body is left out, and the side rushing toward the camera burns brighter than the side leaving it.
     */
    void accretionDisk(FxLayer layer, Vec3 c, Vec3 a, Vec3 b, double inner, double outer, double shadow, float[] color, float alpha, float scroll, int segs) {
        if (outer <= 0 || alpha <= 0.002f) return;
        VertexConsumer vc = buffer(layer);
        float al = glow(layer, alpha);
        int n = segments(segs);
        Vec3 toCamera = new Vec3(camX - c.x, camY - c.y, camZ - c.z).normalize();
        double mid = (inner + outer) / 2;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n, am = (a0 + a1) / 2;
            Vec3 d0 = a.scale(Math.cos(a0)).add(b.scale(Math.sin(a0))), d1 = a.scale(Math.cos(a1)).add(b.scale(Math.sin(a1)));
            Vec3 middle = a.scale(Math.cos(am)).add(b.scale(Math.sin(am)));
            double depth = middle.dot(toCamera) * mid;
            if (depth < 0 && middle.scale(mid).subtract(toCamera.scale(depth)).length() < shadow) continue;
            Vec3 orbit = a.scale(-Math.sin(am)).add(b.scale(Math.cos(am)));
            float lit = al * (float) (0.6 + 0.5 * orbit.dot(toCamera));
            float u0 = (float) i / n * 8 + scroll, u1 = (float) (i + 1) / n * 8 + scroll;
            vertex(vc, c.x + d0.x * inner, c.y + d0.y * inner, c.z + d0.z * inner, u0, 0, color, lit);
            vertex(vc, c.x + d1.x * inner, c.y + d1.y * inner, c.z + d1.z * inner, u1, 0, color, lit);
            vertex(vc, c.x + d1.x * outer, c.y + d1.y * outer, c.z + d1.z * outer, u1, 1, color, lit);
            vertex(vc, c.x + d0.x * outer, c.y + d0.y * outer, c.z + d0.z * outer, u0, 1, color, lit);
        }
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
