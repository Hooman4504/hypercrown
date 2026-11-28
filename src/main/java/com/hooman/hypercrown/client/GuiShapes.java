package com.hooman.hypercrown.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/** Soft round shapes for screens: glows, rings and rays, in GUI coordinates and the current pose. */
public final class GuiShapes {
    private GuiShapes() {}

    private static boolean culling;

    private static BufferBuilder begin(GuiGraphics g, VertexFormat.Mode mode) {
        g.flush(); // keep the order: everything drawn before this goes first
        // These shapes are wound either way round, so they must not be culled. Whether culling is on at this point
        // depends on what was drawn before (an entity in a screen leaves it on), so it is put back as it was found.
        culling = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_CULL_FACE);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        return Tesselator.getInstance().begin(mode, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void end(BufferBuilder buffer) {
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.disableBlend();
        if (culling) RenderSystem.enableCull();
    }

    /** A disc that fades from {@code inner} at its centre to {@code outer} at its edge (ARGB). */
    public static void glow(GuiGraphics g, float cx, float cy, float radius, int inner, int outer) {
        if (radius <= 0) return;
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buffer = begin(g, VertexFormat.Mode.TRIANGLE_FAN);
        buffer.addVertex(m, cx, cy, 0).setColor(inner);
        int segments = Math.max(16, Math.min(64, (int) radius));
        for (int i = 0; i <= segments; i++) {
            double a = Math.PI * 2 * i / segments;
            buffer.addVertex(m, cx + (float) Math.cos(a) * radius, cy + (float) Math.sin(a) * radius, 0).setColor(outer);
        }
        end(buffer);
    }

    /** A ring between two radii, solid {@code color} on the inside fading to {@code edge} on the outside. */
    public static void ring(GuiGraphics g, float cx, float cy, float inner, float outer, int color, int edge) {
        if (outer <= inner || outer <= 0) return;
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buffer = begin(g, VertexFormat.Mode.TRIANGLE_STRIP);
        int segments = Math.max(24, Math.min(96, (int) outer));
        for (int i = 0; i <= segments; i++) {
            double a = Math.PI * 2 * i / segments;
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
            buffer.addVertex(m, cx + cos * inner, cy + sin * inner, 0).setColor(color);
            buffer.addVertex(m, cx + cos * outer, cy + sin * outer, 0).setColor(edge);
        }
        end(buffer);
    }

    /** {@code count} rays from {@code inner} to {@code outer}, turned by {@code angle}, each {@code spread} radians wide. */
    public static void rays(GuiGraphics g, float cx, float cy, float inner, float outer, int count, double angle, double spread, int color, int edge) {
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buffer = begin(g, VertexFormat.Mode.TRIANGLES);
        for (int i = 0; i < count; i++) {
            double a = angle + Math.PI * 2 * i / count;
            buffer.addVertex(m, cx + (float) Math.cos(a) * inner, cy + (float) Math.sin(a) * inner, 0).setColor(color);
            buffer.addVertex(m, cx + (float) Math.cos(a + spread) * outer, cy + (float) Math.sin(a + spread) * outer, 0).setColor(edge);
            buffer.addVertex(m, cx + (float) Math.cos(a - spread) * outer, cy + (float) Math.sin(a - spread) * outer, 0).setColor(edge);
        }
        end(buffer);
    }

    /** A filled triangle (ARGB), wound either way. */
    public static void triangle(GuiGraphics g, float x1, float y1, float x2, float y2, float x3, float y3, int color) {
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buffer = begin(g, VertexFormat.Mode.TRIANGLES);
        buffer.addVertex(m, x1, y1, 0).setColor(color);
        buffer.addVertex(m, x2, y2, 0).setColor(color);
        buffer.addVertex(m, x3, y3, 0).setColor(color);
        end(buffer);
    }

    /** A straight line {@code width} across between two points (ARGB). */
    public static void line(GuiGraphics g, float x1, float y1, float x2, float y2, float width, int color) {
        float dx = x2 - x1, dy = y2 - y1, len = (float) Math.hypot(dx, dy);
        if (len < 1e-3f) return;
        float nx = -dy / len * width / 2, ny = dx / len * width / 2;
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buffer = begin(g, VertexFormat.Mode.QUADS);
        buffer.addVertex(m, x1 - nx, y1 - ny, 0).setColor(color);
        buffer.addVertex(m, x2 - nx, y2 - ny, 0).setColor(color);
        buffer.addVertex(m, x2 + nx, y2 + ny, 0).setColor(color);
        buffer.addVertex(m, x1 + nx, y1 + ny, 0).setColor(color);
        end(buffer);
    }

    /** A rectangle shading from {@code left} at its left edge to {@code right} at its right (ARGB). */
    public static void bar(GuiGraphics g, float x0, float y0, float x1, float y1, int left, int right) {
        if (x1 <= x0 || y1 <= y0) return;
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buffer = begin(g, VertexFormat.Mode.QUADS);
        buffer.addVertex(m, x0, y0, 0).setColor(left);
        buffer.addVertex(m, x0, y1, 0).setColor(left);
        buffer.addVertex(m, x1, y1, 0).setColor(right);
        buffer.addVertex(m, x1, y0, 0).setColor(right);
        end(buffer);
    }

    /** The colour with its alpha scaled by {@code alpha} (0 to 1). */
    public static int fade(int argb, float alpha) {
        int a = Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, alpha)));
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
