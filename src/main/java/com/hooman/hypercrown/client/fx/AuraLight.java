package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownClientConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The light of gem auras, drawn by the aura shader: what an aura makes of light rather than of boxes (glows and stars,
 * lightning, flames, smoke and shadow, frost, a clock's face...). An aura lays its light out while its holder is drawn,
 * in its holder's body space, and it is drawn with the other gem effects once the world's things are, so it composes
 * with Fabulous graphics, goes on top of a shader pack's finished image like the rest, and whatever is in front of it
 * (its holder above all) hides it. Each quad says itself which shape it is: see {@code gem_aura.fsh}.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class AuraLight {
    private AuraLight() {}

    /** The shapes the aura shader draws. Those from {@code PUFF} on are alpha blended (smoke, shadow, snow); the rest add light. */
    public enum Style {
        MOTE(0), STAR(1), ARC(2), TRAIL(3), FLAME(4), RUNES(5), FROST(6), CRACKS(7), VORTEX(8), SUNBURST(9), NEBULA(10),
        CLOCK_FACE(11), CLOCK_RING(12), CLOCK_RUNES(13), CLOCK_HOURS(14), HAND(15), WIND(16), AURA(17), THREAD(18),
        PULSE(19), ENERGY(20), BLADE(21),
        PUFF(32), SMOKE(33), POOL(34), DARK_AURA(35), FLAKE(36);

        final int id;

        Style(int id) { this.id = id; }

        boolean shade() { return id >= 32; }
    }

    /** What stirs the edge of an {@link Style#AURA} (its seed). */
    public static final int FLAMES = 0, STATIC = 1, MIST = 2, RADIANCE = 3;

    /** At most this many vertices a frame, for all auras together (each takes a few hundred). */
    private static final int MAX_VERTICES = 1 << 17;
    private static final int FLOATS = 9;

    /** Quads laid out this frame, waiting to be drawn. */
    private static final class Quads {
        float[] data = new float[FLOATS * 4 * 512];
        int vertices;

        boolean full() { return vertices + 4 > MAX_VERTICES; }

        void put(Vector3f p, float u, float v, float r, float g, float b, float a) {
            int at = vertices * FLOATS;
            if (at + FLOATS > data.length) data = java.util.Arrays.copyOf(data, Math.min(MAX_VERTICES * FLOATS, data.length * 2));
            data[at] = p.x;
            data[at + 1] = p.y;
            data[at + 2] = p.z;
            data[at + 3] = u;
            data[at + 4] = v;
            data[at + 5] = r;
            data[at + 6] = g;
            data[at + 7] = b;
            data[at + 8] = a;
            vertices++;
        }

        void drawInto(VertexConsumer out) {
            for (int i = 0, at = 0; i < vertices; i++, at += FLOATS)
                out.addVertex(data[at], data[at + 1], data[at + 2]).setUv(data[at + 3], data[at + 4])
                        .setColor(data[at + 5], data[at + 6], data[at + 7], data[at + 8]);
        }
    }

    private static final Quads LIGHT = new Quads(), SHADE = new Quads();
    /** Light laid out for a player drawn in a screen, drawn there at once ({@link #flushScreen}). */
    private static final Quads SCREEN = new Quads();
    /** Afterimages laid out this frame, by the texture they are drawn with. */
    private static final Map<ResourceLocation, Quads> GHOSTS = new LinkedHashMap<>();

    /**
     * An afterimage: {@code model}, as it is posed now and where {@code pose} has it, drawn again as light added over the
     * world, its {@code texture} glowing in {@code color}, {@code strength} 0 to 1 strong. It is drawn with the auras'
     * light, after a shader pack has made its image, so no pack can turn it into a dark shape as it fades.
     */
    public static void ghost(Model model, PoseStack pose, ResourceLocation texture, int color, float strength) {
        if (strength <= 0.01f || !available() || !GemFxShaders.ghostReady()) return;
        float brightness = (float) HypercrownClientConfig.get(HypercrownClientConfig.EFFECT_BRIGHTNESS, 1.0);
        Quads into = GHOSTS.computeIfAbsent(texture, key -> new Quads());
        model.renderToBuffer(pose, new Capture(into, Sink.rgb(color), Math.min(1, strength * brightness)), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, -1);
    }

    /** Something to draw into that makes an afterimage of whatever is drawn with {@code texture}; null if none can be drawn now. */
    static VertexConsumer ghostQuads(ResourceLocation texture, int color, float strength) {
        if (strength <= 0.01f || !available() || !GemFxShaders.ghostReady()) return null;
        float brightness = (float) HypercrownClientConfig.get(HypercrownClientConfig.EFFECT_BRIGHTNESS, 1.0);
        return new Capture(GHOSTS.computeIfAbsent(texture, key -> new Quads()), Sink.rgb(color), Math.min(1, strength * brightness));
    }

    /** Takes down a model's quads as it draws them (each corner where it lands, and where on its texture). */
    private static final class Capture implements VertexConsumer {
        private final Quads into;
        private final float[] rgb;
        private final float alpha;
        private final Vector3f at = new Vector3f();
        /** Whether the quad being taken down fits (a quad is kept whole or not at all). */
        private boolean keeping = true;

        Capture(Quads into, float[] rgb, float alpha) {
            this.into = into;
            this.rgb = rgb;
            this.alpha = alpha;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            if (into.vertices % 4 == 0) keeping = !into.full();
            if (keeping) into.put(at.set(x, y, z), u, v, rgb[0], rgb[1], rgb[2], alpha);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            addVertex(x, y, z, -1, 0, 0, 0, 0, 0, 1, 0);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (keeping && into.vertices > 0) {
                into.data[(into.vertices - 1) * FLOATS + 3] = u;
                into.data[(into.vertices - 1) * FLOATS + 4] = v;
            }
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) { return this; }

        @Override
        public VertexConsumer setUv1(int u, int v) { return this; }

        @Override
        public VertexConsumer setUv2(int u, int v) { return this; }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    /** Whether aura light can be drawn this frame: the gem effects are on and their shaders loaded, and this is no shadow pass. */
    public static boolean available() {
        return enabled() && !GemFxRenderer.shadowPass();
    }

    /** Whether aura light is drawn at all: the gem effects are on and the aura shader loaded. */
    public static boolean enabled() {
        return GemFxRenderer.drawing() && GemFxShaders.auraReady();
    }

    /** Whether aura light can be drawn on a player in a screen (a menu's preview). */
    public static boolean availableOnScreen() {
        return GemFxRenderer.drawing() && GemFxShaders.auraGuiReady();
    }

    /**
     * Something to lay light out with on a player drawn in a screen: it is drawn into the screen's own buffers by
     * {@link #flushScreen}, at once, seen straight on (the screen's view has no eye at a point).
     */
    public static Sink screenSink(float alpha, float glow) {
        float brightness = (float) HypercrownClientConfig.get(HypercrownClientConfig.EFFECT_BRIGHTNESS, 1.0);
        Sink sink = new Sink(new Vector3f(-1, 0, 0), new Vector3f(0, 1, 0), alpha, glow * brightness);
        sink.screen = true;
        return sink;
    }

    /** Draws what was laid out with a {@link #screenSink} into a screen's buffers. */
    public static void flushScreen(MultiBufferSource buffers) {
        if (SCREEN.vertices == 0) return;
        if (GemFxShaders.auraGuiReady()) SCREEN.drawInto(buffers.getBuffer(GemFxRenderTypes.AURA_GUI));
        SCREEN.vertices = 0;
    }

    /**
     * Something to lay an aura's light out with, as it is drawn: everything it lays out is {@code alpha} strong (0 to 1,
     * as the aura gathers) and its light {@code glow} times as bright.
     */
    public static Sink sink(float alpha, float glow) {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        float brightness = (float) HypercrownClientConfig.get(HypercrownClientConfig.EFFECT_BRIGHTNESS, 1.0);
        return new Sink(camera.getLeftVector(), camera.getUpVector(), alpha, glow * brightness);
    }

    /** Draws the light the auras laid out this frame, in the gem effects' pass, and forgets it. */
    static void paint(MultiBufferSource.BufferSource buffers) {
        if (SHADE.vertices > 0) {
            SHADE.drawInto(buffers.getBuffer(GemFxRenderTypes.AURA_SHADE));
            buffers.endBatch(GemFxRenderTypes.AURA_SHADE);
        }
        if (LIGHT.vertices > 0) {
            LIGHT.drawInto(buffers.getBuffer(GemFxRenderTypes.AURA_LIGHT));
            buffers.endBatch(GemFxRenderTypes.AURA_LIGHT);
        }
        if (GemFxShaders.ghostReady()) {
            for (Map.Entry<ResourceLocation, Quads> ghost : GHOSTS.entrySet()) {
                if (ghost.getValue().vertices == 0) continue;
                RenderType type = GemFxRenderTypes.ghost(ghost.getKey());
                ghost.getValue().drawInto(buffers.getBuffer(type));
                buffers.endBatch(type);
            }
        }
        clear();
    }

    private static void clear() {
        LIGHT.vertices = 0;
        SHADE.vertices = 0;
        GHOSTS.clear();
    }

    /** Whatever a frame laid out and did not draw (the effects were off, or it was laid out after their pass) goes. */
    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        clear();
    }

    /**
     * Lays out an aura's light: shapes in its holder's body space (pixels, as {@code PoseStack} has it as the holder is
     * drawn), turned into the world's (camera relative) as they are laid out. Sizes are in the same pixels. Strength is
     * how strong a shape is: for light 1 is full and 2 twice as bright, for smoke and snow it is how opaque.
     */
    public static final class Sink {
        private final Vector3f left, up;
        private final float alpha, glow;
        /** Laid out for a screen ({@link #screenSink}): seen straight on, along -z. */
        private boolean screen;
        private final Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f(), d = new Vector3f();

        private Sink(Vector3f left, Vector3f up, float alpha, float glow) {
            this.left = new Vector3f(left);
            this.up = new Vector3f(up);
            this.alpha = alpha;
            this.glow = glow;
        }

        /** A shape facing the viewer at a point, {@code size} pixels from its middle to its side, turned {@code spin} degrees. */
        public void sprite(PoseStack pose, float x, float y, float z, float size, float spin, Style style, int seed, int color, float strength) {
            backdrop(pose, x, y, z, size, size, 0, spin, style, seed, color, strength);
        }

        /**
         * A shape facing the viewer, upright on their screen (turned {@code spin} degrees), {@code halfWidth} by
         * {@code halfHeight} about a point, set {@code behind} pixels further from them (behind its holder, whatever side
         * they are seen from).
         */
        public void backdrop(PoseStack pose, float x, float y, float z, float halfWidth, float halfHeight, float behind, float spin,
                             Style style, int seed, int color, float strength) {
            Quads into = into(style);
            if (into == null) return;
            Matrix4f m = pose.last().pose();
            float s = scale(m);
            Vector3f mid = m.transformPosition(x, y, z, new Vector3f());
            float far = mid.length();
            if (behind != 0 && far > 1e-4f) mid.mul(1 + behind * s / far);
            float r = (float) Math.toRadians(spin), cos = (float) Math.cos(r), sin = (float) Math.sin(r);
            Vector3f side = new Vector3f(left).mul(-cos).add(up.x * sin, up.y * sin, up.z * sin).mul(halfWidth * s);
            Vector3f upward = new Vector3f(up).mul(cos).add(left.x * sin, left.y * sin, left.z * sin).mul(halfHeight * s);
            a.set(mid).sub(side).sub(upward);
            b.set(mid).add(side).sub(upward);
            c.set(mid).add(side).add(upward);
            d.set(mid).sub(side).add(upward);
            quad(into, style, seed, color, strength);
        }

        /** A flat shape in the pose's own x-y plane, about its origin. */
        public void plane(PoseStack pose, float halfWidth, float halfHeight, Style style, int seed, int color, float strength) {
            Quads into = into(style);
            if (into == null) return;
            Matrix4f m = pose.last().pose();
            m.transformPosition(-halfWidth, -halfHeight, 0, a);
            m.transformPosition(halfWidth, -halfHeight, 0, b);
            m.transformPosition(halfWidth, halfHeight, 0, c);
            m.transformPosition(-halfWidth, halfHeight, 0, d);
            quad(into, style, seed, color, strength);
        }

        /** A flat disc on the ground (in the body's x-z plane) about {@code (x, y, z)}, {@code radius} pixels, turned {@code turn} degrees. */
        public void ground(PoseStack pose, float x, float y, float z, float radius, float turn, Style style, int seed, int color, float strength) {
            pose.pushPose();
            pose.translate(x, y, z);
            pose.mulPose(Axis.YP.rotationDegrees(turn));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            plane(pose, radius, radius, style, seed, color, strength);
            pose.popPose();
        }

        /**
         * A ribbon facing the viewer along a line of {@code count} points ({@code x, y, z} in turn), {@code w0} pixels
         * from its middle to its edge at the first and {@code w1} at the last. Its u runs 0 to 1 along it.
         */
        public void ribbon(PoseStack pose, float[] points, int count, float w0, float w1, Style style, int seed, int color, float strength) {
            Quads into = into(style);
            if (into == null || count < 2) return;
            Matrix4f m = pose.last().pose();
            float s = scale(m);
            Vector3f[] at = new Vector3f[count];
            float[] along = new float[count];
            for (int i = 0; i < count; i++) {
                at[i] = m.transformPosition(points[i * 3], points[i * 3 + 1], points[i * 3 + 2], new Vector3f());
                along[i] = i == 0 ? 0 : along[i - 1] + at[i].distance(at[i - 1]);
            }
            float total = along[count - 1];
            if (total < 1e-5f) return;
            Vector3f[] side = new Vector3f[count];
            for (int i = 0; i < count; i++) {
                Vector3f tangent = new Vector3f(at[Math.min(i + 1, count - 1)]).sub(at[Math.max(i - 1, 0)]);
                Vector3f across = tangent.cross(screen ? new Vector3f(0, 0, 1) : at[i], new Vector3f());
                if (across.lengthSquared() < 1e-12f) across.set(left);
                float w = w0 + (w1 - w0) * i / (count - 1);
                side[i] = across.normalize(Math.max(1e-4f, w * s));
            }
            float[] rgb = rgb(color);
            float alphaOut = strength(style, strength);
            for (int i = 0; i + 1 < count && !into.full(); i++) {
                float u0 = along[i] / total, u1 = along[i + 1] / total;
                put(into, a.set(at[i]).sub(side[i]), style, seed, u0, 0, rgb, alphaOut);
                put(into, b.set(at[i + 1]).sub(side[i + 1]), style, seed, u1, 0, rgb, alphaOut);
                put(into, c.set(at[i + 1]).add(side[i + 1]), style, seed, u1, 1, rgb, alphaOut);
                put(into, d.set(at[i]).add(side[i]), style, seed, u0, 1, rgb, alphaOut);
            }
        }

        /**
         * A band about the body's upright axis, from {@code y0} (where it is {@code r0} pixels out) up to {@code y1}
         * ({@code r1}), turned {@code turn} degrees, in {@code segments} pieces. Its u runs 0 to 1 around it, v up it.
         */
        public void band(PoseStack pose, float r0, float r1, float y0, float y1, float turn, int segments, Style style, int seed, int color, float strength) {
            Quads into = into(style);
            if (into == null || segments < 3) return;
            Matrix4f m = pose.last().pose();
            float[] rgb = rgb(color);
            float alphaOut = strength(style, strength);
            for (int j = 0; j < segments && !into.full(); j++) {
                double t0 = Math.toRadians(turn + 360.0 * j / segments), t1 = Math.toRadians(turn + 360.0 * (j + 1) / segments);
                float c0 = (float) Math.cos(t0), s0 = (float) Math.sin(t0), c1 = (float) Math.cos(t1), s1 = (float) Math.sin(t1);
                float u0 = (float) j / segments, u1 = (float) (j + 1) / segments;
                put(into, m.transformPosition(c0 * r0, y0, -s0 * r0, a), style, seed, u0, 0, rgb, alphaOut);
                put(into, m.transformPosition(c1 * r0, y0, -s1 * r0, b), style, seed, u1, 0, rgb, alphaOut);
                put(into, m.transformPosition(c1 * r1, y1, -s1 * r1, c), style, seed, u1, 1, rgb, alphaOut);
                put(into, m.transformPosition(c0 * r1, y1, -s0 * r1, d), style, seed, u0, 1, rgb, alphaOut);
            }
        }

        /**
         * A quad through four points in the pose's space: u 0 to 1 from {@code p0} to {@code p1} (and {@code p3} to
         * {@code p2}), v 0 to 1 from {@code p0} to {@code p3}.
         */
        public void facet(PoseStack pose, Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3, Style style, int seed, int color, float strength) {
            Quads into = into(style);
            if (into == null) return;
            Matrix4f m = pose.last().pose();
            m.transformPosition(p0, a);
            m.transformPosition(p1, b);
            m.transformPosition(p2, c);
            m.transformPosition(p3, d);
            quad(into, style, seed, color, strength);
        }

        private Quads into(Style style) {
            if (screen && style.shade()) return null;
            Quads into = screen ? SCREEN : style.shade() ? SHADE : LIGHT;
            return alpha <= 0.004f || into.full() ? null : into;
        }

        /** The four corners {@code a b c d} as a quad, u and v 0 to 1 from {@code a} (to {@code b} along u, {@code d} along v). */
        private void quad(Quads into, Style style, int seed, int color, float strength) {
            float[] rgb = rgb(color);
            float alphaOut = strength(style, strength);
            put(into, a, style, seed, 0, 0, rgb, alphaOut);
            put(into, b, style, seed, 1, 0, rgb, alphaOut);
            put(into, c, style, seed, 1, 1, rgb, alphaOut);
            put(into, d, style, seed, 0, 1, rgb, alphaOut);
        }

        private float strength(Style style, float strength) {
            return Math.max(0, Math.min(1, style.shade() ? strength * alpha : strength * alpha * glow * 0.5f));
        }

        private static void put(Quads into, Vector3f p, Style style, int seed, float u, float v, float[] rgb, float alpha) {
            into.put(p, style.id * 2 + u, Math.floorMod(seed, 64) * 2 + v, rgb[0], rgb[1], rgb[2], alpha);
        }

        static float[] rgb(int color) {
            return new float[]{(color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f};
        }

        /** How long a pixel of the body is in the world, as the pose has it now. */
        private static float scale(Matrix4f m) {
            return (float) Math.sqrt(m.m00() * m.m00() + m.m01() * m.m01() + m.m02() * m.m02());
        }
    }
}
