package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.network.HyperwarpPayload;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Hyperwarp as its own warper sees it: while space cracks about them, their screen cracks too, cracks running out from
 * the middle and joining up as the shatter nears; when they warp, the cracked picture of where they were breaks along
 * those cracks into shards that fly apart and fall away, showing where they have arrived.
 *
 * <p>The picture is the world as last drawn before the warp (copied from the screen each frame while it cracks, before
 * the HUD is drawn); the shards are its pieces. Drawn over the HUD, as a GUI layer.</p>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class HyperwarpClient {
    private HyperwarpClient() {}

    private static final int RADIALS = 13;
    /** Where the rings of cracks run, as shares of the screen's diagonal (the last is past every corner). */
    private static final float[] RINGS = {0f, 0.05f, 0.13f, 0.24f, 0.38f, 0.56f, 1.1f};
    private static final float SHATTER_SECONDS = 1.35f, STOP_SECONDS = 0.45f;

    private static long crackStart = -1, stopAt = -1, shatterStart = -1;
    private static float crackSeconds = 3, lastProgress;
    private static long seed;
    private static boolean captured;
    private static RenderTarget capture;

    /** The cracks' points: {@code points[i][k]} is radial crack i where it meets ring k, in GUI units. */
    private static float[][][] points;
    private static float[] ringAt;
    private static float[] radialDelay;
    /** Which stretches of the rings crack (not all do: a break isn't a web), and how far each crack kinks off straight. */
    private static boolean[][] ringCracks;
    private static float[][] radialKink, ringKink;
    private static float patternW, patternH, centerX, centerY, diagonal;

    public static void receive(HyperwarpPayload payload) {
        long now = System.nanoTime();
        switch (payload.phase()) {
            case HyperwarpPayload.CRACKING -> {
                // Already cracking (a grand warp takes longer): the same cracks, now to the later shatter.
                if (crackStart >= 0 && shatterStart < 0 && stopAt < 0) {
                    crackSeconds = Math.max(0.5f, payload.ticks() / 20f);
                    return;
                }
                crackStart = now;
                lastProgress = 0;
                crackSeconds = Math.max(0.5f, payload.ticks() / 20f);
                stopAt = shatterStart = -1;
                seed = new Random().nextLong();
                points = null;
                captured = false;
            }
            case HyperwarpPayload.STOPPED -> {
                if (crackStart >= 0 && shatterStart < 0) stopAt = now;
            }
            case HyperwarpPayload.WARPED -> {
                if (crackStart < 0) crackStart = now;
                shatterStart = now;
            }
            default -> {}
        }
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        crackStart = stopAt = shatterStart = -1;
    }

    private static float seconds(long since, long now) {
        return (now - since) / 1e9f;
    }

    /** Whether anything is on screen now; clears itself once it is all over. */
    private static boolean active(long now) {
        if (crackStart < 0) return false;
        if (shatterStart >= 0 && seconds(shatterStart, now) > SHATTER_SECONDS
                || stopAt >= 0 && seconds(stopAt, now) > STOP_SECONDS
                || shatterStart < 0 && stopAt < 0 && seconds(crackStart, now) > crackSeconds + 15) {
            crackStart = stopAt = shatterStart = -1;
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ the picture

    /** Keeps a copy of the world as drawn, before the HUD goes over it, while the screen is cracking. */
    @SubscribeEvent
    public static void beforeHud(RenderGuiEvent.Pre event) {
        long now = System.nanoTime();
        if (!active(now) || shatterStart >= 0 || stopAt >= 0) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (capture == null) capture = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        else if (capture.width != main.width || capture.height != main.height) capture.resize(main.width, main.height, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, capture.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, main.frameBufferId);
        main.bindWrite(false);
        captured = true;
    }

    // ------------------------------------------------------------------ the cracks

    private static void pattern(float w, float h) {
        if (points != null && w == patternW && h == patternH) return;
        patternW = w;
        patternH = h;
        Random random = new Random(seed);
        centerX = w * (0.5f + (random.nextFloat() - 0.5f) * 0.06f);
        centerY = h * (0.5f + (random.nextFloat() - 0.5f) * 0.06f);
        diagonal = (float) Math.hypot(w, h);
        points = new float[RADIALS][RINGS.length][2];
        radialDelay = new float[RADIALS];
        ringAt = new float[RINGS.length];
        ringCracks = new boolean[RADIALS][RINGS.length];
        radialKink = new float[RADIALS][RINGS.length];
        ringKink = new float[RADIALS][RINGS.length];
        double[] angles = new double[RADIALS];
        for (int i = 0; i < RADIALS; i++) angles[i] = (i + 0.7 * random.nextDouble()) / RADIALS * Math.PI * 2;
        for (int k = 0; k < RINGS.length; k++) ringAt[k] = 0.28f + 0.1f * k + 0.08f * random.nextFloat();
        for (int i = 0; i < RADIALS; i++) {
            radialDelay[i] = random.nextFloat() * 0.22f;
            for (int k = 0; k < RINGS.length; k++) {
                ringCracks[i][k] = random.nextFloat() < (k <= 2 ? 0.55f : 0.72f);
                radialKink[i][k] = (random.nextFloat() - 0.5f) * 0.22f;
                ringKink[i][k] = (random.nextFloat() - 0.5f) * 0.3f;
                double angle = angles[i] + (k == 0 ? 0 : (random.nextDouble() - 0.5) * 0.3);
                double r = RINGS[k] * diagonal * (k == 0 || k == RINGS.length - 1 ? 1 : 0.75 + 0.5 * random.nextDouble());
                points[i][k][0] = centerX + (float) (Math.cos(angle) * r);
                points[i][k][1] = centerY + (float) (Math.sin(angle) * r);
            }
        }
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        long now = System.nanoTime();
        if (!active(now)) return;
        float w = g.guiWidth(), h = g.guiHeight();
        pattern(w, h);
        g.flush();
        RenderSystem.disableDepthTest();
        // The shards turn as they fly, so they are wound either way round.
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f m = g.pose().last().pose();
        if (shatterStart >= 0) shatter(m, w, h, seconds(shatterStart, now));
        else {
            float fade = stopAt >= 0 ? 1 - seconds(stopAt, now) / STOP_SECONDS : 1;
            // Never drawn back: a longer wait (a grand warp) holds the cracks until time catches up.
            lastProgress = Math.max(lastProgress, Math.min(1, seconds(crackStart, now) / crackSeconds));
            cracks(m, lastProgress, fade);
        }
        RenderSystem.disableBlend();
        if (culling) RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    /** The cracks so far, {@code progress} of the way to the shatter. */
    private static void cracks(Matrix4f m, float progress, float fade) {
        if (fade <= 0) return;
        List<float[]> lines = new ArrayList<>();
        int rings = RINGS.length;
        for (int i = 0; i < RADIALS; i++) {
            // Each radial crack runs out from the middle, ring by ring.
            float reach = Math.max(0, (progress - radialDelay[i]) / (1 - radialDelay[i])) * 1.25f * (rings - 1);
            for (int k = 0; k + 1 < rings && k < reach; k++)
                kinked(lines, points[i][k], points[i][k + 1], radialKink[i][k], Math.min(1, reach - k), 1 - k * 0.08f);
            // And the rings join them up, once both have got that far.
            int next = (i + 1) % RADIALS;
            for (int k = 1; k + 1 < rings; k++) {
                if (!ringCracks[i][k]) continue;
                float show = (progress - ringAt[k] - (i % 3) * 0.03f) / 0.12f;
                if (show <= 0) continue;
                kinked(lines, points[i][k], points[next][k], ringKink[i][k], Math.min(1, show), 0.8f);
            }
        }
        float pulse = 0.85f + 0.15f * (float) Math.sin(System.nanoTime() / 6e7);
        float width = 0.5f + 0.9f * progress;
        // A dark edge under each crack, then the light in it, then a glow about it.
        drawLines(m, lines, width * 3.2f, 0.62f, 0.4f, 1.0f, 0.22f * fade * pulse);
        drawLines(m, lines, width * 1.6f, 0.02f, 0.0f, 0.05f, 0.75f * fade);
        drawLines(m, lines, width * 0.7f, 0.95f, 0.9f, 1.0f, 0.95f * fade * pulse);
        // Near the end, light gathers at the middle.
        float gather = Math.max(0, (progress - 0.7f) / 0.3f) * fade;
        if (gather > 0) glow(m, centerX, centerY, diagonal * (0.04f + 0.08f * gather), 0.85f, 0.7f, 1f, 0.55f * gather * pulse);
    }

    /** A crack from a to b, kinked off straight at its middle by {@code kink} of its length, drawn {@code part} of the way. */
    private static void kinked(List<float[]> lines, float[] a, float[] b, float kink, float part, float strength) {
        float dx = b[0] - a[0], dy = b[1] - a[1];
        float mx = a[0] + dx * 0.5f - dy * kink, my = a[1] + dy * 0.5f + dx * kink;
        if (part <= 0.5f) {
            float t = part * 2;
            lines.add(new float[]{a[0], a[1], a[0] + (mx - a[0]) * t, a[1] + (my - a[1]) * t, strength});
        } else {
            float t = (part - 0.5f) * 2;
            lines.add(new float[]{a[0], a[1], mx, my, strength});
            lines.add(new float[]{mx, my, mx + (b[0] - mx) * t, my + (b[1] - my) * t, strength});
        }
    }

    /** The shatter: the picture breaking along the cracks, its shards flying apart and falling away. */
    private static void shatter(Matrix4f m, float w, float h, float s) {
        float hold = 0.05f;
        float t = Math.max(0, s - hold);
        Random random = new Random(seed ^ 0x5DEECE66DL);
        int rings = RINGS.length;
        List<float[]> quads = new ArrayList<>(), edges = new ArrayList<>();
        float alpha = s < 0.55f ? 1 : Math.max(0, 1 - (s - 0.55f) / (SHATTER_SECONDS - 0.55f));
        for (int i = 0; i < RADIALS; i++)
            for (int k = 0; k + 1 < rings; k++) {
                int next = (i + 1) % RADIALS;
                float[][] corners = {points[i][k], points[next][k], points[next][k + 1], points[i][k + 1]};
                float cx = 0, cy = 0;
                for (float[] c : corners) { cx += c[0] / 4; cy += c[1] / 4; }
                float dx = cx - centerX, dy = cy - centerY, d = (float) Math.max(1, Math.hypot(dx, dy));
                float speed = diagonal * (0.35f + 0.6f * random.nextFloat()) * (0.5f + d / diagonal * 1.4f);
                float spin = (random.nextFloat() - 0.5f) * 9f;
                float shrink = Math.max(0.2f, 1 - t * (0.35f + 0.4f * random.nextFloat()));
                float fall = h * 1.6f * t * t;
                float ox = dx / d * speed * t, oy = dy / d * speed * t + fall;
                float cos = (float) Math.cos(spin * t), sin = (float) Math.sin(spin * t);
                float[] quad = new float[16];
                for (int j = 0; j < 4; j++) {
                    float px = (corners[j][0] - cx) * shrink, py = (corners[j][1] - cy) * shrink;
                    quad[j * 4] = cx + ox + px * cos - py * sin;
                    quad[j * 4 + 1] = cy + oy + px * sin + py * cos;
                    quad[j * 4 + 2] = corners[j][0] / w;
                    quad[j * 4 + 3] = 1 - corners[j][1] / h;
                }
                quads.add(quad);
                for (int j = 0; j < 4; j++) {
                    int n = (j + 1) % 4;
                    edges.add(new float[]{quad[j * 4], quad[j * 4 + 1], quad[n * 4], quad[n * 4 + 1], 1});
                }
            }
        if (captured && capture != null) {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, capture.getColorTextureId());
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (float[] q : quads)
                for (int j = 0; j < 4; j++) buf.addVertex(m, q[j * 4], q[j * 4 + 1], 0).setUv(q[j * 4 + 2], q[j * 4 + 3]).setColor(1f, 1f, 1f, alpha);
            BufferUploader.drawWithShader(buf.buildOrThrow());
        } else {
            // No picture to break: the shards are glass.
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (float[] q : quads)
                for (int j = 0; j < 4; j++) buf.addVertex(m, q[j * 4], q[j * 4 + 1], 0).setColor(0.55f, 0.35f, 0.9f, 0.45f * alpha);
            BufferUploader.drawWithShader(buf.buildOrThrow());
        }
        drawLines(m, edges, 1.2f, 0.95f, 0.88f, 1f, 0.85f * alpha);
        // A flash as it breaks.
        float flash = Math.max(0, 1 - s / 0.22f);
        if (flash > 0) {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            float a = 0.55f * flash * flash;
            buf.addVertex(m, 0, 0, 0).setColor(0.9f, 0.8f, 1f, a);
            buf.addVertex(m, 0, h, 0).setColor(0.9f, 0.8f, 1f, a);
            buf.addVertex(m, w, h, 0).setColor(0.9f, 0.8f, 1f, a);
            buf.addVertex(m, w, 0, 0).setColor(0.9f, 0.8f, 1f, a);
            BufferUploader.drawWithShader(buf.buildOrThrow());
        }
    }

    /** Lines (x0, y0, x1, y1, strength each) as thin quads, {@code width} GUI units across. */
    private static void drawLines(Matrix4f m, List<float[]> lines, float width, float r, float g, float b, float alpha) {
        if (lines.isEmpty() || alpha <= 0.003f) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (float[] l : lines) {
            float dx = l[2] - l[0], dy = l[3] - l[1], len = (float) Math.hypot(dx, dy);
            if (len < 0.01f) continue;
            float nx = -dy / len * width / 2, ny = dx / len * width / 2;
            float a = alpha * Math.max(0, Math.min(1, l[4]));
            buf.addVertex(m, l[0] - nx, l[1] - ny, 0).setColor(r, g, b, a);
            buf.addVertex(m, l[2] - nx, l[3] - ny, 0).setColor(r, g, b, a);
            buf.addVertex(m, l[2] + nx, l[3] + ny, 0).setColor(r, g, b, a);
            buf.addVertex(m, l[0] + nx, l[1] + ny, 0).setColor(r, g, b, a);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    /** A soft round glow: a fan, bright in the middle, clear at its edge. */
    private static void glow(Matrix4f m, float x, float y, float radius, float r, float g, float b, float alpha) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        int n = 32;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            buf.addVertex(m, x, y, 0).setColor(r, g, b, alpha);
            buf.addVertex(m, x + (float) Math.cos(a1) * radius, y + (float) Math.sin(a1) * radius, 0).setColor(r, g, b, 0f);
            buf.addVertex(m, x + (float) Math.cos(a0) * radius, y + (float) Math.sin(a0) * radius, 0).setColor(r, g, b, 0f);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }
}
