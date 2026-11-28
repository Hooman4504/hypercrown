package com.hooman.hypercrown.client.fx;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import org.lwjgl.system.MemoryUtil;

/**
 * The frame's ice in the world, written straight into memory. A big slam is some forty thousand vertices a frame, and the
 * game's own vertex writer checks every element of every vertex as it goes, which cost more than everything else the ice
 * does; this writes each vertex's 28 bytes with no checks (the layout read once from the ice's vertex format), then hands
 * the whole batch over as one mesh: sorted back to front, drawn once, after the world behind it is copied.
 */
final class IceBatch {
    private IceBatch() {}

    private static final VertexFormat FORMAT = DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL;
    private static final int SIZE = FORMAT.getVertexSize(), UV = FORMAT.getOffset(VertexFormatElement.UV0),
            COLOR = FORMAT.getOffset(VertexFormatElement.COLOR), NORMAL = FORMAT.getOffset(VertexFormatElement.NORMAL);
    private static ByteBufferBuilder vertices, sorting;
    private static int count;
    static long sortNanos;

    /** One facet (camera-relative), as {@link FxDraw#iceFacet} describes it: written as a quad whose last corner repeats. */
    static void facet(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                      float glowA, float glowB, float glowC, float shade, float light, float alpha, float nx, float ny, float nz) {
        if (vertices == null) {
            vertices = new ByteBufferBuilder(1 << 20);
            sorting = new ByteBufferBuilder(1 << 18);
        }
        byte s = channel(shade), l = channel(light), a = channel(alpha);
        byte bnx = normal(nx), bny = normal(ny), bnz = normal(nz);
        put(ax, ay, az, 1, 0, channel(glowA), s, l, a, bnx, bny, bnz);
        put(bx, by, bz, 0, 0, channel(glowB), s, l, a, bnx, bny, bnz);
        byte gc = channel(glowC);
        put(cx, cy, cz, 0, 1, gc, s, l, a, bnx, bny, bnz);
        put(cx, cy, cz, 0, 1, gc, s, l, a, bnx, bny, bnz);
        GemFxRenderer.iceFacets++;
    }

    private static void put(float x, float y, float z, float u, float v, byte r, byte g, byte b, byte a, byte nx, byte ny, byte nz) {
        long p = vertices.reserve(SIZE);
        MemoryUtil.memPutFloat(p, x);
        MemoryUtil.memPutFloat(p + 4, y);
        MemoryUtil.memPutFloat(p + 8, z);
        MemoryUtil.memPutFloat(p + UV, u);
        MemoryUtil.memPutFloat(p + UV + 4, v);
        MemoryUtil.memPutByte(p + COLOR, r);
        MemoryUtil.memPutByte(p + COLOR + 1, g);
        MemoryUtil.memPutByte(p + COLOR + 2, b);
        MemoryUtil.memPutByte(p + COLOR + 3, a);
        MemoryUtil.memPutByte(p + NORMAL, nx);
        MemoryUtil.memPutByte(p + NORMAL + 1, ny);
        MemoryUtil.memPutByte(p + NORMAL + 2, nz);
        count++;
    }

    private static byte channel(float value) {
        return (byte) (int) (Fx.clamp01(value) * 255);
    }

    private static byte normal(float value) {
        return (byte) ((int) (Math.max(-1, Math.min(1, value)) * 127) & 0xFF);
    }

    /** Draws the batch (sorted back to front, as the ice render type is) and empties it. */
    static void draw() {
        if (count == 0) return;
        int n = count;
        count = 0;
        ByteBufferBuilder.Result built = vertices.build();
        if (built == null) return;
        long t = System.nanoTime();
        ByteBufferBuilder.Result ordered = backToFront(built, n / 4);
        sortNanos = System.nanoTime() - t;
        MeshData mesh = new MeshData(ordered, new MeshData.DrawState(FORMAT, n, VertexFormat.Mode.QUADS.indexCount(n), VertexFormat.Mode.QUADS,
                VertexFormat.IndexType.least(n)));
        GemFxRenderTypes.ICE.draw(mesh);
    }

    private static long[] keys = new long[1024];

    /**
     * The quads copied over farthest first, so they are drawn back to front as they are laid out (the ice is see-through).
     * The game's own sort makes an object for every quad and sorts those; this sorts plain numbers (each quad's distance
     * squared from the camera, which is at the origin, above its index) and copies each quad's bytes in that order.
     */
    private static ByteBufferBuilder.Result backToFront(ByteBufferBuilder.Result built, int quads) {
        if (keys.length < quads) keys = new long[Math.max(quads, keys.length * 2)];
        long from = MemoryUtil.memAddress(built.byteBuffer());
        int quad = SIZE * 4;
        for (int q = 0; q < quads; q++) {
            long p = from + (long) q * quad;
            float x = MemoryUtil.memGetFloat(p) + MemoryUtil.memGetFloat(p + SIZE) + MemoryUtil.memGetFloat(p + SIZE * 2L);
            float y = MemoryUtil.memGetFloat(p + 4) + MemoryUtil.memGetFloat(p + SIZE + 4) + MemoryUtil.memGetFloat(p + SIZE * 2L + 4);
            float z = MemoryUtil.memGetFloat(p + 8) + MemoryUtil.memGetFloat(p + SIZE + 8) + MemoryUtil.memGetFloat(p + SIZE * 2L + 8);
            // A non-negative float's bits order as its value does.
            keys[q] = ((long) Float.floatToRawIntBits(x * x + y * y + z * z) << 32) | q;
        }
        java.util.Arrays.sort(keys, 0, quads);
        long to = sorting.reserve(quad * quads);
        for (int i = quads - 1; i >= 0; i--) {
            MemoryUtil.memCopy(from + (long) (int) keys[i] * quad, to, quad);
            to += quad;
        }
        built.close();
        return sorting.build();
    }

    /** Drops whatever a frame wrote and didn't draw (the pass failed, or nothing called for the ice to be drawn). */
    static void discard() {
        if (count == 0) return;
        count = 0;
        ByteBufferBuilder.Result built = vertices.build();
        if (built != null) built.close();
    }
}
