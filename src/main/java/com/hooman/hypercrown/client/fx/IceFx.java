package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.gem.CatastropheGem;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Ice, the Frost Topaz's look: shards of real faceted geometry, clear and reflective, with sharp edges.
 *
 * <p>A shard ({@link #spike}) is a tapering prism of five to seven uneven sides in up to three stages, each narrower than
 * the last, ending in a sharp point set a little off its middle; every facet is flat, so it catches the light as one
 * plane. A cluster ({@link #cluster}) is a spray of them from one base, like ice spikes: one tall in the middle, the rest
 * leaning out and shorter the further they lean. Shards grow out of the ground (fastest at first), and break
 * ({@link #shatter}) into small double-pointed pieces that fly, tumble, land and fade.</p>
 *
 * <p>How it looks is the ice shader's ({@code gem_ice.fsh}): nearly clear looking straight through a facet, with the
 * world behind bent a little and tinted (the frame is copied just before the ice is drawn; not under a shader pack, where
 * it is a pale see-through wash instead), turning to mirror at a glancing angle, showing the sky; the sun, and at night
 * the moon, glinting off facets that catch it; every edge a fine bright line; and a faint cold light in each shard's
 * base, so ice shows on a dark night.</p>
 */
public final class IceFx {
    private IceFx() {}

    private static final float[] TINT = Fx.color(CatastropheGem.FROST_TOPAZ);
    /** How hard falling pieces fall, in blocks a second squared. */
    private static final double GRAVITY = 22;
    /** How long a broken shard's pieces last, in seconds (they fade over the last part). */
    public static final float SHATTER_SECONDS = 1.6f;

    // ------------------------------------------------------------------ the frame

    private static TextureTarget scene;
    private static boolean used, refract;
    private static float sunX, sunY = 1, sunZ, daylight = 1;
    private static float[] sunColor = {1, 0.95f, 0.88f}, sky = {0.5f, 0.7f, 1}, horizon = {0.75f, 0.85f, 1};

    /** Before a frame's effects are drawn: the sun, the sky and how light it is, for the ice to reflect. */
    static void frame(ClientLevel level, Camera camera, float partial) {
        used = false;
        refract = false;
        double angle = level.getTimeOfDay(partial) * Math.PI * 2;
        sunX = (float) -Math.sin(angle);
        sunY = (float) Math.cos(angle);
        sunZ = 0;
        daylight = Fx.clamp01((level.getSkyDarken(partial) - 0.2) / 0.8);
        float[] fog = RenderSystem.getShaderFogColor();
        horizon = new float[]{fog[0], fog[1], fog[2]};
        if (level.dimensionType().hasSkyLight()) {
            Vec3 s = level.getSkyColor(camera.getPosition(), partial);
            sky = new float[]{(float) s.x, (float) s.y, (float) s.z};
            float up = smooth(-0.06, 0.08, sunY);
            float[] warm = Fx.mix(Fx.rgb(1, 0.96, 0.88), Fx.rgb(1, 0.6, 0.3), 1 - smooth(0.0, 0.35, sunY));
            sunColor = new float[]{warm[0] * up, warm[1] * up, warm[2] * up};
        } else {
            sky = horizon;
            sunColor = new float[]{0, 0, 0};
            daylight = 0;
        }
    }

    private static float smooth(double from, double to, double x) {
        float t = Fx.clamp01((x - from) / (to - from));
        return t * t * (3 - 2 * t);
    }

    /** Some ice is in this frame's batch that wasn't built here ({@link IceWeapons}). */
    static void markUsed() {
        used = true;
    }

    /** Whether any ice was drawn this frame (then {@link #copyScene} and the ice batch follow). */
    static boolean used() {
        return used;
    }

    /**
     * Copies what has been drawn of the world so far, for the ice to show bent through it. Not under a shader pack (its
     * picture isn't in the main target while the world is drawn), where ice is drawn as a see-through wash instead.
     */
    static void copyScene() {
        if (GemFxRenderer.shaderPackInUse()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (scene == null) scene = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        else if (scene.width != main.width || scene.height != main.height) scene.resize(main.width, main.height, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, scene.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, main.frameBufferId);
        main.bindWrite(false);
        refract = true;
    }

    /**
     * Ice held in the hand ({@link IceWeapons}), drawn after the world is finished: the world is copied just then (so it
     * shows bent through the ice with everything in it), then set up as any ice.
     */
    static void setupHandShader() {
        copyScene();
        setupShader();
    }

        /** The ice render type's own setup: the copied world, and the light to reflect. */
    static void setupShader() {
        ShaderInstance shader = GemFxShaders.ice;
        if (shader == null) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        RenderSystem.setShaderTexture(0, refract && scene != null ? scene.getColorTextureId() : 0);
        shader.safeGetUniform("IceScreen").set((float) main.width, (float) main.height);
        shader.safeGetUniform("SunDir").set(sunX, sunY, sunZ);
        shader.safeGetUniform("SunColor").set(sunColor[0], sunColor[1], sunColor[2]);
        shader.safeGetUniform("SkyColor").set(sky[0], sky[1], sky[2]);
        shader.safeGetUniform("HorizonColor").set(horizon[0], horizon[1], horizon[2]);
        shader.safeGetUniform("IceTint").set(TINT[0], TINT[1], TINT[2]);
        shader.safeGetUniform("Daylight").set(daylight);
        shader.safeGetUniform("Refract").set(refract ? 1f : 0f);
    }

    // ------------------------------------------------------------------ shapes

    /** The same sink at a lower detail (never higher than its own): for ice that is many, small or far. */
    static IceSink atDetail(IceSink d, float detail) {
        float own = Math.min(detail, d.detail());
        return new IceSink() {
            @Override
            public float detail() { return own; }

            @Override
            public float lightAt(double x, double y, double z) { return d.lightAt(x, y, z); }

            @Override
            public void iceFacet(double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz,
                                 double nx, double ny, double nz, float glowA, float glowB, float glowC, float shade, float light, float alpha) {
                d.iceFacet(ax, ay, az, bx, by, bz, cx, cy, cz, nx, ny, nz, glowA, glowB, glowC, shade, light, alpha);
            }

            @Override
            public float lightAt(Vec3 p) { return d.lightAt(p); }

            @Override
            public void iceFacet(Vec3 a, Vec3 b, Vec3 c, Vec3 normal, float glowA, float glowB, float glowC, float shade, float light, float alpha) {
                d.iceFacet(a, b, c, normal, glowA, glowB, glowC, shade, light, alpha);
            }
        };
    }

    private static final float[] MIST = Fx.mix(TINT, Fx.WHITE, 0.75);

    /**
     * Cold air off ice: puffs of white mist that leave it partway up, sink (cold air is heavier than the air about it) and
     * spread along the ground, then thin to nothing, one after another while it lasts ({@code age} in ticks). {@code puffs}
     * at a time, each a single soft quad: what it costs is the screen it covers, so few and faint.
     */
    static void mist(FxDraw d, Vec3 base, double size, long seed, float age, float alpha, int puffs) {
        if (alpha <= 0.01f) return;
        for (int i = 0; i < puffs; i++) {
            double life = 36 + 16 * Fx.unit(seed, i, 61);
            double t = ((age + Fx.unit(seed, i, 62) * life) % life) / life;
            double a = Math.PI * 2 * Fx.unit(seed, i, 63);
            Vec3 c = base.add(Math.cos(a) * size * (0.15 + 0.6 * t), size * (0.55 - 0.45 * t) + 0.15, Math.sin(a) * size * (0.15 + 0.6 * t));
            double r = size * (0.35 + 0.5 * t) + 0.25;
            float fade = (float) Math.sin(Math.PI * t);
            d.mist(c, r, MIST, alpha * 0.32f * fade, (float) (Fx.unit(seed, i, 64) * 6.28 + t * 0.6), (int) (Fx.unit(seed, i, 65) * 40));
        }
    }

    /** How much light a packed light value (as the game hands to what it draws) gives (0..1), as {@link #lightAt}. */
    static float lightOf(int packed) {
        return Math.max(LightTexture.block(packed) / 15f, LightTexture.sky(packed) / 15f * (0.18f + 0.82f * daylight));
    }

        /** How much light reaches a point (0..1), from blocks or from the sky (less at night), whichever is more. */
    static float lightAt(Vec3 p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return 1;
        int packed = LevelRenderer.getLightColor(level, BlockPos.containing(p));
        return Math.max(LightTexture.block(packed) / 15f, LightTexture.sky(packed) / 15f * (0.18f + 0.82f * daylight));
    }

    /** Two directions across {@code axis}, square to it and each other. */
    private static Vec3[] across(Vec3 axis) {
        Vec3 helper = Math.abs(axis.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = axis.cross(helper).normalize();
        return new Vec3[]{u, axis.cross(u).normalize()};
    }

    /**
     * One shard of ice from {@code base} along {@code axis} (a unit vector), {@code length} long and {@code radius} thick
     * at its base, its shape fixed by {@code seed}. {@code grow} (0..1) is how far it has come out; {@code glow} the light
     * in its base (0..1).
     */
    static void spike(IceSink d, Vec3 base, Vec3 axis, double length, double radius, long seed, float grow, float alpha, float glow) {
        spike(d, base, axis, length, radius, seed, grow, alpha, glow, 0);
    }

    /** The same, with {@code sides} sides (0: as many as the detail gives, five to seven at full). */
    static void spike(IceSink d, Vec3 base, Vec3 axis, double length, double radius, long seed, float grow, float alpha, float glow, int sides) {
        if (grow <= 0.001f || alpha <= 0.002f || !GemFxShaders.iceReady()) return;
        used = true;
        float g = Fx.easeOut(grow);
        double len = length * g, r = radius * (0.35 + 0.65 * g);
        Vec3[] uw = across(axis);
        if (sides <= 0) sides = d.detail() < 0.6f ? 4 + (int) (Fx.unit(seed, 0, 1) * 2) : 5 + (int) (Fx.unit(seed, 0, 1) * 2.99);
        double turn = Fx.unit(seed, 0, 2) * Math.PI * 2;
        Vec3[] ring = new Vec3[sides]; // the cross-section, as offsets at full width
        for (int i = 0; i < sides; i++) {
            double a = turn + Math.PI * 2 * (i + 0.38 * (Fx.unit(seed, i, 3) - 0.5)) / sides;
            double k = r * (0.78 + 0.4 * Fx.unit(seed, i, 4));
            ring[i] = uw[0].scale(Math.cos(a) * k).add(uw[1].scale(Math.sin(a) * k));
        }
        // Stages: sunk a little into what it grows from, then narrower and narrower, then the point (below full detail one
        // stage fewer: the shard keeps its taper and point with a third fewer facets).
        double sunk = -Math.min(0.3, 0.12 * len) / Math.max(len, 1e-3);
        double[] at = d.detail() < 0.8f ? new double[]{sunk, 0.45 + 0.2 * Fx.unit(seed, 1, 5)}
                : new double[]{sunk, 0.3 + 0.2 * Fx.unit(seed, 1, 5), 0.6 + 0.17 * Fx.unit(seed, 1, 6)};
        double[] width = d.detail() < 0.8f ? new double[]{1.0, 0.6 + 0.15 * Fx.unit(seed, 1, 7)}
                : new double[]{1.0, 0.8 + 0.12 * Fx.unit(seed, 1, 7), 0.5 + 0.2 * Fx.unit(seed, 1, 8)};
        Vec3 tip = base.add(axis.scale(len))
                .add(uw[0].scale((Fx.unit(seed, 2, 1) - 0.5) * r * 0.5)).add(uw[1].scale((Fx.unit(seed, 2, 2) - 0.5) * r * 0.5));
        Vec3[][] rings = new Vec3[at.length][sides];
        Vec3[] centers = new Vec3[at.length];
        for (int s = 0; s < at.length; s++) {
            centers[s] = base.add(axis.scale(len * at[s]));
            for (int i = 0; i < sides; i++) rings[s][i] = centers[s].add(ring[i].scale(width[s]));
        }
        float light = d.lightAt(base.add(axis.scale(Math.min(len, 1.0) * 0.5)));
        for (int s = 0; s + 1 < at.length; s++) {
            Vec3 inside = centers[s].add(centers[s + 1]).scale(0.5);
            float g0 = glow * glowAt(at[s]), g1 = glow * glowAt(at[s + 1]);
            for (int i = 0; i < sides; i++) {
                int j = (i + 1) % sides;
                float shade = (float) Fx.unit(seed, i, 10 + s);
                quad(d, rings[s][i], rings[s][j], rings[s + 1][j], rings[s + 1][i], inside, g0, g1, shade, light, alpha);
            }
        }
        Vec3 top = centers[at.length - 1];
        Vec3 inside = top.add(tip.subtract(top).scale(0.25));
        float gTop = glow * glowAt(at[at.length - 1]);
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            Vec3 a = rings[at.length - 1][i], c = rings[at.length - 1][j];
            d.iceFacet(a, tip, c, outward(a, tip, c, inside), gTop, 0, gTop, (float) Fx.unit(seed, i, 20), light, alpha);
        }
    }

    private static float glowAt(double along) {
        double t = Math.max(0, along);
        return (float) ((1 - t) * (1 - t));
    }

    /** A four-sided facet {@code b0 b1 t1 t0} (two along the bottom, two along the top), all four of its edges drawn. */
    private static void quad(IceSink d, Vec3 b0, Vec3 b1, Vec3 t1, Vec3 t0, Vec3 inside, float gBottom, float gTop, float shade, float light, float alpha) {
        Vec3 n = outward(b0, b1, t0, inside);
        d.iceFacet(b0, b1, t1, n, gBottom, gBottom, gTop, shade, light, alpha);
        d.iceFacet(t1, t0, b0, n, gTop, gTop, gBottom, shade, light, alpha);
    }

    /** The normal of the plane through three points, turned to face away from a point inside the shape. */
    static Vec3 outward(Vec3 a, Vec3 b, Vec3 c, Vec3 inside) {
        Vec3 n = b.subtract(a).cross(c.subtract(a));
        double len = n.length();
        if (len < 1e-9) return a.subtract(inside).normalize();
        n = n.scale(1 / len);
        Vec3 middle = a.add(b).add(c).scale(1 / 3.0);
        return n.dot(middle.subtract(inside)) < 0 ? n.scale(-1) : n;
    }

    /** One shard of a cluster: where it starts, which way it points, how long and thick it is, and when it comes out. */
    record Shard(Vec3 base, Vec3 axis, double length, double radius, long seed, float delay) {}

    private static Shard[] layout(Vec3 base, Vec3 up, double size, long seed, float detail, int spikes) {
        int count = spikes > 0 ? spikes : Math.max(5, Math.round((11 + (int) (Fx.unit(seed, 0, 30) * 6)) * Math.min(1f, detail + 0.2f)));
        Vec3[] uw = across(up);
        Shard[] shards = new Shard[count];
        for (int i = 0; i < count; i++) {
            long s = seed * 31 + i;
            double lean, along;
            double azimuth = Math.PI * 2 * (i + 0.6 * (Fx.unit(seed, i, 31) - 0.5)) / Math.max(1, count - 1);
            if (i == 0) {
                lean = Math.toRadians(8 * Fx.unit(seed, i, 32));
                along = size * (0.95 + 0.15 * Fx.unit(seed, i, 33));
            } else {
                // Inner ones stand up and are long; outer ones lean out and are short, as ice spikes grow.
                lean = Math.toRadians(10 + 58 * Math.pow(Fx.unit(seed, i, 32), 0.8));
                along = size * (0.3 + 0.62 * Fx.unit(seed, i, 33)) * (1 - 0.45 * lean / Math.toRadians(68));
            }
            Vec3 out = uw[0].scale(Math.cos(azimuth)).add(uw[1].scale(Math.sin(azimuth)));
            Vec3 axis = up.scale(Math.cos(lean)).add(out.scale(Math.sin(lean))).normalize();
            Vec3 from = base.add(out.scale(i == 0 ? 0 : size * 0.16 * Fx.unit(seed, i, 34)));
            double radius = along * (0.065 + 0.04 * Fx.unit(seed, i, 35)) + size * 0.012;
            shards[i] = new Shard(from, axis, along, radius, s, i == 0 ? 0 : 0.08f + 0.3f * (float) Fx.unit(seed, i, 36));
        }
        return shards;
    }

    /**
     * A cluster of ice spikes about {@code base}, standing on a surface facing {@code up}, about {@code size} blocks high.
     * {@code grow} (0..1) brings the spikes out, the middle one first.
     */
    public static void cluster(IceSink d, Vec3 base, Vec3 up, double size, long seed, float grow, float alpha) {
        cluster(d, base, up, size, seed, grow, alpha, 0);
    }

    /** A cluster of just {@code spikes} spikes (0: as many as a full cluster has), for many small ones at once. */
    public static void cluster(IceSink d, Vec3 base, Vec3 up, double size, long seed, float grow, float alpha, int spikes) {
        grow(d, layout(base, up, size, seed, d.detail(), spikes), grow, alpha, 0.35f);
    }

    /** These shards, {@code grow} (0..1) of the way out, each after its own delay. */
    static void grow(IceSink d, Shard[] shards, float grow, float alpha, float glow) {
        for (Shard s : shards) {
            float g = Fx.clamp01((grow - s.delay()) / (1 - s.delay()));
            spike(d, s.base(), s.axis(), s.length(), s.radius(), s.seed(), g, alpha, glow);
        }
    }

    /**
     * A spray of {@code count} shards from one spot on a surface facing {@code up}, thrown out along {@code out} (a unit
     * vector along the surface) and up off it: the middle one longest and steepest, the rest fanned out to each side,
     * lower and shorter, their roots a little behind the spot so they meet in one knot of ice.
     */
    static Shard[] fan(Vec3 base, Vec3 up, Vec3 out, double size, long seed, int count) {
        Vec3 side = up.cross(out).normalize();
        Shard[] shards = new Shard[count];
        for (int i = 0; i < count; i++) {
            double spread = i == 0 ? 0 : (i % 2 == 1 ? 1 : -1) * (0.3 + 0.32 * Fx.unit(seed, i, 41) + 0.34 * ((i - 1) / 2));
            double rise = Math.toRadians(i == 0 ? 36 + 16 * Fx.unit(seed, i, 42) : 18 + 20 * Fx.unit(seed, i, 42));
            Vec3 flat = out.scale(Math.cos(spread)).add(side.scale(Math.sin(spread)));
            Vec3 axis = flat.scale(Math.cos(rise)).add(up.scale(Math.sin(rise))).normalize();
            double length = size * (i == 0 ? 1.0 + 0.2 * Fx.unit(seed, i, 43) : 0.45 + 0.3 * Fx.unit(seed, i, 43));
            double radius = length * (0.085 + 0.04 * Fx.unit(seed, i, 44)) + size * 0.02;
            Vec3 from = base.subtract(flat.scale(size * 0.1)).add(side.scale((Fx.unit(seed, i, 45) - 0.5) * size * 0.15));
            shards[i] = new Shard(from, axis, length, radius, seed * 31 + i, i == 0 ? 0 : 0.12f * (float) Fx.unit(seed, i, 46));
        }
        return shards;
    }

    /**
     * The same cluster, broken {@code age} seconds ago: each spike in pieces, flying out and up, tumbling, landing on the
     * surface and fading by {@link #SHATTER_SECONDS}.
     */
    public static void shatter(IceSink d, Vec3 base, Vec3 up, double size, long seed, float age, float alpha) {
        shatter(d, base, up, size, seed, age, alpha, 0);
    }

    /** The same, for a cluster of {@code spikes} spikes. */
    public static void shatter(IceSink d, Vec3 base, Vec3 up, double size, long seed, float age, float alpha, int spikes) {
        if (age < 0 || age > SHATTER_SECONDS || !GemFxShaders.iceReady()) return;
        shatter(d, layout(base, up, size, seed, d.detail(), spikes), base, up, size, age, alpha, 7, SHATTER_SECONDS);
    }

    /** These shards broken {@code age} seconds ago, each in at most {@code most} pieces. */
    static void shatter(IceSink d, Shard[] shards, Vec3 base, Vec3 up, double size, float age, float alpha, int most, float seconds) {
        if (age < 0 || age > seconds || !GemFxShaders.iceReady()) return;
        float fade = alpha * (1 - Fx.clamp01((age - seconds * 0.55) / (seconds * 0.45)));
        for (Shard s : shards) {
            // As many pieces as it is long for its width (at most {@code most}); a spike under a block long, when few are
            // asked for, in one.
            int pieces = most <= 2 && s.length() < 1 ? 1 : Math.max(Math.min(2, most), Math.min(most, (int) Math.round(s.length() / (s.radius() * 1.6))));
            double ax = s.axis().x, ay = s.axis().y, az = s.axis().z;
            for (int p = 0; p < pieces; p++) {
                long ps = s.seed() * 17 + p;
                double along = s.length() * (p + 0.5) / pieces;
                double sx = s.base().x + ax * along, sy = s.base().y + ay * along, sz = s.base().z + az * along;
                // Out from the middle, along the surface.
                double ox = sx - base.x, oy = sy - base.y, oz = sz - base.z;
                double height = ox * up.x + oy * up.y + oz * up.z;
                ox -= up.x * height;
                oy -= up.y * height;
                oz -= up.z * height;
                double olen = Math.sqrt(ox * ox + oy * oy + oz * oz);
                if (olen < 1e-3) {
                    Vec3 any = across(up)[0];
                    ox = any.x;
                    oy = any.y;
                    oz = any.z;
                } else {
                    ox /= olen;
                    oy /= olen;
                    oz /= olen;
                }
                // Smaller clusters throw their pieces less far.
                double spray = 0.45 + 0.55 * Math.min(1, size / 3);
                double kOut = (0.8 + 2.2 * Fx.unit(ps, 0, 1)) * spray, kUp = (1.5 + 3 * Fx.unit(ps, 0, 2)) * spray, kAxis = (0.3 + 1.2 * Fx.unit(ps, 0, 3)) * spray;
                double vx = ox * kOut + up.x * kUp + ax * kAxis, vy = oy * kOut + up.y * kUp + ay * kAxis, vz = oz * kOut + up.z * kUp + az * kAxis;
                // Up the surface's normal it rises and falls back; it stops where it lands.
                double rise = vx * up.x + vy * up.y + vz * up.z;
                double landed = (rise + Math.sqrt(rise * rise + 2 * GRAVITY * Math.max(0.02, height))) / GRAVITY;
                double t = Math.min(age, landed), drop = 0.5 * GRAVITY * t * t;
                double spin = (4 + 10 * Fx.unit(ps, 0, 4)) * t;
                double piece = Math.min(0.3, s.radius() * (0.65 + 0.55 * Fx.unit(ps, 0, 5)));
                fragment(d, sx + vx * t - up.x * drop, sy + vy * t - up.y * drop, sz + vz * t - up.z * drop, piece, ps, spin, fade);
            }
        }
    }

    /** A small double-pointed piece of ice, {@code size} across, turned {@code spin} radians about its own axis of tumble. */
    static void fragment(IceSink d, Vec3 center, double size, long seed, double spin, float alpha) {
        fragment(d, center.x, center.y, center.z, size, seed, spin, alpha);
    }

    /**
     * The same, at a point given as plain numbers, and worked out in plain numbers: a slam breaks into hundreds of these,
     * every frame, so nothing is made for them but the facets themselves.
     */
    static void fragment(IceSink d, double cx, double cy, double cz, double size, long seed, double spin, float alpha) {
        if (alpha <= 0.002f) return;
        used = true;
        // Its axis of tumble, and its own axis turned about it by the spin.
        double tx = Fx.unit(seed, 1, 1) - 0.5, ty = Fx.unit(seed, 1, 2) - 0.5, tz = Fx.unit(seed, 1, 3) - 0.5;
        double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (tl < 1e-3) { tx = 0; ty = 1; tz = 0; } else { tx /= tl; ty /= tl; tz /= tl; }
        double kx = Fx.unit(seed, 2, 1) - 0.5, ky = 1, kz = Fx.unit(seed, 2, 2) - 0.5;
        double kl = Math.sqrt(kx * kx + ky * ky + kz * kz);
        kx /= kl; ky /= kl; kz /= kl;
        double cos = Math.cos(spin), sin = Math.sin(spin), dot = tx * kx + ty * ky + tz * kz;
        double ax = kx * cos + (ty * kz - tz * ky) * sin + tx * dot * (1 - cos);
        double ay = ky * cos + (tz * kx - tx * kz) * sin + ty * dot * (1 - cos);
        double az = kz * cos + (tx * ky - ty * kx) * sin + tz * dot * (1 - cos);
        // Two directions across it.
        double hx = Math.abs(ay) < 0.9 ? 0 : 1, hy = Math.abs(ay) < 0.9 ? 1 : 0;
        double ux = ay * 0 - az * hy, uy = az * hx - ax * 0, uz = ax * hy - ay * hx;
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        double wx = ay * uz - az * uy, wy = az * ux - ax * uz, wz = ax * uy - ay * ux;
        int sides = d.detail() < 0.8f ? 3 : 3 + (int) (Fx.unit(seed, 3, 1) * 1.99);
        double up = size * (0.9 + 0.8 * Fx.unit(seed, 3, 2)), down = size * (0.5 + 0.6 * Fx.unit(seed, 3, 3));
        double topX = cx + ax * up, topY = cy + ay * up, topZ = cz + az * up;
        double botX = cx - ax * down, botY = cy - ay * down, botZ = cz - az * down;
        double[] ring = new double[sides * 3];
        for (int i = 0; i < sides; i++) {
            double angle = Math.PI * 2 * (i + 0.3 * (Fx.unit(seed, i, 4) - 0.5)) / sides;
            double k = size * (0.4 + 0.25 * Fx.unit(seed, i, 5)), c = Math.cos(angle) * k, s = Math.sin(angle) * k;
            ring[i * 3] = cx + ux * c + wx * s;
            ring[i * 3 + 1] = cy + uy * c + wy * s;
            ring[i * 3 + 2] = cz + uz * c + wz * s;
        }
        float light = d.lightAt(cx, cy, cz);
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            double px = ring[i * 3], py = ring[i * 3 + 1], pz = ring[i * 3 + 2], qx = ring[j * 3], qy = ring[j * 3 + 1], qz = ring[j * 3 + 2];
            float shade = (float) Fx.unit(seed, i, 6);
            facet(d, px, py, pz, topX, topY, topZ, qx, qy, qz, cx, cy, cz, 0.1f, 0, 0.1f, shade, light, alpha);
            facet(d, botX, botY, botZ, px, py, pz, qx, qy, qz, cx, cy, cz, 0.15f, 0.1f, 0.1f, 1 - shade, light, alpha);
        }
    }

    /** A facet given as plain numbers, its normal worked out to face away from a point inside the shape (as {@link #outward}). */
    private static void facet(IceSink d, double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz,
                              double ix, double iy, double iz, float glowA, float glowB, float glowC, float shade, float light, float alpha) {
        double e1x = bx - ax, e1y = by - ay, e1z = bz - az, e2x = cx - ax, e2y = cy - ay, e2z = cz - az;
        double nx = e1y * e2z - e1z * e2y, ny = e1z * e2x - e1x * e2z, nz = e1x * e2y - e1y * e2x;
        double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-9) {
            nx = ax - ix; ny = ay - iy; nz = az - iz;
            len = Math.max(1e-9, Math.sqrt(nx * nx + ny * ny + nz * nz));
        }
        nx /= len; ny /= len; nz /= len;
        double mx = (ax + bx + cx) / 3 - ix, my = (ay + by + cy) / 3 - iy, mz = (az + bz + cz) / 3 - iz;
        if (nx * mx + ny * my + nz * mz < 0) { nx = -nx; ny = -ny; nz = -nz; }
        d.iceFacet(ax, ay, az, bx, by, bz, cx, cy, cz, nx, ny, nz, glowA, glowB, glowC, shade, light, alpha);
    }

    /**
     * One link of an ice chain: a flat lozenge of ice, {@code length} long along {@code axis}, {@code width} across,
     * turned {@code twist} radians about the axis (each link a quarter turn from the last, as a chain's are).
     */
    static void link(IceSink d, Vec3 center, Vec3 axis, double length, double width, double twist, long seed, float alpha) {
        if (alpha <= 0.002f || !GemFxShaders.iceReady()) return;
        used = true;
        Vec3[] uw = across(axis);
        Vec3 wide = rotate(uw[0], axis, twist), thin = rotate(uw[1], axis, twist);
        Vec3 front = center.add(axis.scale(length / 2)), back = center.subtract(axis.scale(length / 2));
        Vec3[] ring = {center.add(wide.scale(width / 2)), center.add(thin.scale(width * 0.22)),
                center.subtract(wide.scale(width / 2)), center.subtract(thin.scale(width * 0.22))};
        float light = d.lightAt(center);
        for (int i = 0; i < 4; i++) {
            Vec3 a = ring[i], b = ring[(i + 1) % 4];
            float shade = (float) Fx.unit(seed, i, 7);
            d.iceFacet(a, front, b, outward(a, front, b, center), 0.15f, 0.05f, 0.15f, shade, light, alpha);
            d.iceFacet(back, a, b, outward(back, a, b, center), 0.15f, 0.15f, 0.15f, 1 - shade, light, alpha);
        }
    }

    private static Vec3 rotate(Vec3 v, Vec3 k, double angle) {
        double cos = Math.cos(angle), sin = Math.sin(angle);
        return v.scale(cos).add(k.cross(v).scale(sin)).add(k.scale(k.dot(v) * (1 - cos)));
    }

    // ------------------------------------------------------------------ a showcase, for the screenshot tool

    /**
     * What the screenshot tool ({@code client.dev.UiShots}, its {@code ice} mode) asks to be shown: a cluster growing or
     * breaking, or a row of single shards. Never set in a normal game.
     */
    public static final class Demo {
        public Vec3 base = Vec3.ZERO;
        public double size = 3.0;
        public long seed = 7;
        public float grow = 1, shatterAge = -1;
        public boolean row;
    }

    public static volatile Demo demo;

    static void paintDemo(FxDraw d) {
        Demo s = demo;
        if (s == null) return;
        Vec3 up = new Vec3(0, 1, 0);
        if (!s.row) {
            if (s.shatterAge >= 0) shatter(d, s.base, up, s.size, s.seed, s.shatterAge, 1);
            else cluster(d, s.base, up, s.size, s.seed, s.grow, 1);
            return;
        }
        // Single shards, small to large, then one lying on its side and one thrown at an angle (as a projectile would be).
        double[] lengths = {0.6, 1.1, 1.7, 2.4};
        for (int i = 0; i < lengths.length; i++) {
            Vec3 at = s.base.add(-3 + i * 1.6, 0, 0);
            spike(d, at, up, lengths[i], lengths[i] * 0.14 + 0.05, s.seed + i, s.grow, 1, 0.35f);
        }
        spike(d, s.base.add(-2.6, 0.45, 2.2), new Vec3(1, 0.05, -0.2).normalize(), 2.2, 0.32, s.seed + 9, s.grow, 1, 0.2f);
        spike(d, s.base.add(2.2, 1.3, 1.8), new Vec3(-0.6, 0.45, -0.66).normalize(), 1.6, 0.22, s.seed + 11, s.grow, 1, 0.2f);
    }
}
