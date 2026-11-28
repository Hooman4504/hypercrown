package com.hooman.hypercrown.client.fx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * Ice kept as it was built ({@link IceFx}'s shapes, through {@link IceSink}), to be drawn again and again without being
 * built again: each facet's corners (relative to an origin, so floats keep their precision far from the world's middle),
 * normal, glow at each corner, shade, light and alpha. A held weapon's ice is one (built once, in the item's own space,
 * {@link IceWeapons}); so is ice standing still in the world once it has grown (the slam's sprays, {@code HookFxPainters}),
 * which then costs a copy a frame instead of the geometry being worked out again.
 */
final class IceMesh implements IceSink {
    private static final int STRIDE = 19;
    /** Which of a facet's edges are drawn as bright lines: a-b, b-c, or both (the usual). */
    static final int EDGE_AB = 1, EDGE_BC = 2, EDGES = 3;
    private final double ox, oy, oz;
    private final float detail;
    private final IceSink light;
    private float[] data = new float[STRIDE * 64];
    private int facets;

    /** For a held weapon: in its own space, full detail, lit when drawn. */
    IceMesh() {
        this(Vec3.ZERO, 1, null);
    }

    /** For ice in the world: about {@code origin}, at {@code detail}, lit (once, as it is built) as {@code light} says. */
    IceMesh(Vec3 origin, float detail, IceSink light) {
        this.ox = origin.x;
        this.oy = origin.y;
        this.oz = origin.z;
        this.detail = detail;
        this.light = light;
    }

    int facets() {
        return facets;
    }

    @Override
    public float detail() {
        return detail;
    }

    @Override
    public float lightAt(Vec3 p) {
        return light == null ? 1 : light.lightAt(p);
    }

    /** A triangle, its normal facing away from {@code inside}; edges a-b and b-c drawn. */
    void facet(Vec3 a, Vec3 b, Vec3 c, Vec3 inside, float glowA, float glowB, float glowC, float shade) {
        iceFacet(a, b, c, IceFx.outward(a, b, c, inside), glowA, glowB, glowC, shade, 1, 1);
    }

    /** The same, drawing only the edges {@code edges} names ({@link #EDGE_AB}, {@link #EDGE_BC}): for a surface of many facets that should read as one. */
    void facet(Vec3 a, Vec3 b, Vec3 c, Vec3 inside, float glowA, float glowB, float glowC, float shade, int edges) {
        iceFacet(a, b, c, IceFx.outward(a, b, c, inside), glowA, glowB, glowC, shade, 1, 1);
        data[(facets - 1) * STRIDE + 18] = edges;
    }

    @Override
    public void iceFacet(Vec3 a, Vec3 b, Vec3 c, Vec3 normal, float glowA, float glowB, float glowC, float shade, float light, float alpha) {
        if (alpha <= 0.002f) return;
        if (facets * STRIDE + STRIDE > data.length) data = Arrays.copyOf(data, data.length * 2);
        int o = facets++ * STRIDE;
        float[] d = data;
        d[o] = (float) (a.x - ox); d[o + 1] = (float) (a.y - oy); d[o + 2] = (float) (a.z - oz);
        d[o + 3] = (float) (b.x - ox); d[o + 4] = (float) (b.y - oy); d[o + 5] = (float) (b.z - oz);
        d[o + 6] = (float) (c.x - ox); d[o + 7] = (float) (c.y - oy); d[o + 8] = (float) (c.z - oz);
        d[o + 9] = (float) normal.x; d[o + 10] = (float) normal.y; d[o + 11] = (float) normal.z;
        d[o + 12] = glowA; d[o + 13] = glowB; d[o + 14] = glowC; d[o + 15] = shade; d[o + 16] = light; d[o + 17] = alpha; d[o + 18] = EDGES;
    }

    /** Writes the ice where it was built in the world, camera-relative, its alpha times {@code alpha}, as it was lit. */
    void emit(double camX, double camY, double camZ, float alpha) {
        float dx = (float) (ox - camX), dy = (float) (oy - camY), dz = (float) (oz - camZ);
        float[] d = data;
        for (int f = 0; f < facets; f++) {
            int o = f * STRIDE;
            IceBatch.facet(d[o] + dx, d[o + 1] + dy, d[o + 2] + dz, d[o + 3] + dx, d[o + 4] + dy, d[o + 5] + dz, d[o + 6] + dx, d[o + 7] + dy, d[o + 8] + dz,
                    d[o + 12], d[o + 13], d[o + 14], d[o + 15], d[o + 16], d[o + 17] * alpha, d[o + 9], d[o + 10], d[o + 11]);
        }
    }

    /** Writes the ice moved by {@code pose} (into the camera-relative world, with the world's own axes, as the ice shader reads it), lit {@code light}. */
    void emit(VertexConsumer vc, Matrix4f pose, Matrix3f normalMatrix, float light) {
        Vector3f p = new Vector3f(), n = new Vector3f();
        float[] d = data;
        GemFxRenderer.iceFacets += facets;
        for (int f = 0; f < facets; f++) {
            int o = f * STRIDE;
            normalMatrix.transform(n.set(d[o + 9], d[o + 10], d[o + 11]));
            if (n.lengthSquared() > 1e-12f) n.normalize();
            float shade = d[o + 15], alpha = d[o + 17];
            // The shader draws a line where u or v is 0: a-b along v = 0, b-c along u = 0. An edge left out keeps its
            // coordinate at 1 along it.
            int edges = (int) d[o + 18];
            float ab = (edges & EDGE_AB) != 0 ? 0 : 1, bc = (edges & EDGE_BC) != 0 ? 0 : 1;
            float[] us = {1, bc, bc, bc}, vs = {ab, ab, 1, 1};
            for (int k = 0; k < 4; k++) {
                int at = o + 3 * Math.min(k, 2);
                pose.transformPosition(d[at], d[at + 1], d[at + 2], p);
                vertex(vc, p.x, p.y, p.z, us[k], vs[k], d[o + 12 + Math.min(k, 2)], shade, light, alpha, n.x, n.y, n.z);
            }
        }
    }

    private static void vertex(VertexConsumer vc, float x, float y, float z, float u, float v, float glow, float shade, float light, float alpha,
                               float nx, float ny, float nz) {
        vc.addVertex(x, y, z).setUv(u, v).setColor(Fx.clamp01(glow), Fx.clamp01(shade), Fx.clamp01(light), Fx.clamp01(alpha)).setNormal(nx, ny, nz);
    }
}
