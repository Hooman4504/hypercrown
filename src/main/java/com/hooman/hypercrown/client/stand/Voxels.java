package com.hooman.hypercrown.client.stand;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;

/**
 * Draws stands out of small coloured boxes, the way the reference art is built. Each box wears a pixel texture of what
 * it is made of (plate, cloth, stone, crystal...) tinted its colour, one texel to a pixel as on every mob, and is lit by
 * the world as an entity is (so shader packs light and shadow it as one). Neighbours are nudged in tone so they read
 * apart. Coordinates are in pixels (1/16 block), y up, the figure facing -z.
 *
 * <p>A figure is drawn in two passes, since a buffer source can only fill one kind of buffer at a time: first every
 * box, then the light (faint shells around glowing boxes, glass and afterimages).</p>
 */
final class Voxels {
    private Voxels() {}

    /** What a box is: solid, solid and glowing (with a halo), or glass (only seen as a faint tint). */
    enum Kind { SOLID, GLOW, GLASS }

    /**
     * What a box is made of: which tile of {@link #TEXTURE} it wears, in the texture's order (see
     * tools/texgen/stands.py). Each tile is grey, about {@code mean} bright on average; a box's colour is divided by that,
     * so a textured box is about as bright as its colour.
     */
    enum Mat {
        /** Skin, masks, cloud: barely any grain. */
        SMOOTH(0.93f),
        /** A weave with folds hanging down it. */
        CLOTH(0.86f),
        /** Brushed plate in bands, with seams and rivets. */
        METAL(0.84f),
        /** Blotched rock with cracks. */
        STONE(0.78f),
        /** Slanting facets with lit edges and glints. */
        CRYSTAL(0.84f),
        /** Soft smoke with motes of light. */
        SHADOW(0.62f),
        /** What every glowing box wears: near even. */
        GLOW(0.95f),
        PLAIN(1f);

        final float mean;

        Mat(float mean) { this.mean = mean; }
    }

    /** The stands' materials, one 32px tile each in a row. */
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("hypercrown", "textures/entity/stand_materials.png");
    private static final float TILE = 32, ATLAS_WIDTH = TILE * Mat.values().length, ATLAS_HEIGHT = TILE;
    /** How dark the foot of a box's side is against its top: a little shade where boxes meet, as blocks have. */
    private static final float FOOT = 0.86f;
    /**
     * Solid boxes are a touch brighter than their colour: entity lighting is darker than the face shading the palettes
     * were chosen under, and this keeps them about as bright as they were.
     */
    private static final float SOLID_BOOST = 1.12f;

    /** A box, and what it is made of (null: what its figure makes that colour of). */
    record Box(float x0, float y0, float z0, float x1, float y1, float z1, int color, Kind kind, Mat mat) {
        Box(float x0, float y0, float z0, float x1, float y1, float z1, int color, Kind kind) {
            this(x0, y0, z0, x1, y1, z1, color, kind, null);
        }
    }

    /** A group of boxes turned together about its pivot. */
    static final class Part {
        final List<Box> boxes = new ArrayList<>();
        private Mat mat;

        /** The boxes added from here on are made of this (null: what the figure makes their colour of). */
        Part mat(Mat mat) {
            this.mat = mat;
            return this;
        }

        Part box(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
            return add(x0, y0, z0, x1, y1, z1, color, Kind.SOLID);
        }

        Part glow(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
            return add(x0, y0, z0, x1, y1, z1, color, Kind.GLOW);
        }

        Part glass(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
            return add(x0, y0, z0, x1, y1, z1, color, Kind.GLASS);
        }

        /** The box, and its mirror image across x = 0. */
        Part pair(float x0, float y0, float z0, float x1, float y1, float z1, int color, Kind kind) {
            add(x0, y0, z0, x1, y1, z1, color, kind);
            return add(-x1, y0, z0, -x0, y1, z1, color, kind);
        }

        Part add(float x0, float y0, float z0, float x1, float y1, float z1, int color, Kind kind) {
            boxes.add(new Box(Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1), Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1),
                    color, kind, mat));
            return this;
        }

        /** The same boxes mirrored across x = 0 (the other arm). */
        Part mirrored() {
            Part part = new Part();
            for (Box b : boxes) part.mat(b.mat()).add(-b.x1(), b.y0(), b.z0(), -b.x0(), b.y1(), b.z1(), b.color(), b.kind());
            return part.mat(mat);
        }
    }

    /** Where boxes go this pass, and how bright the glow is. */
    static final class Sink {
        final VertexConsumer out;
        final boolean light;
        float glow = 1f, alpha = 1f;
        /** The world's light where the stand is (packed, as an entity's), for its solid boxes; glowing ones are lit fully. */
        int packedLight = LightTexture.FULL_BRIGHT;
        /** What the figure makes each of its colours of. */
        IntFunction<Mat> materials = color -> Mat.SMOOTH;
        /** How strong the halos are: less under a shader pack, whose bloom already makes bright boxes glow. */
        float halo = 1f;
        /** How many loose boxes it has drawn so far this frame. */
        private int loose;
        /** Whether the box being drawn glows: lit fully on every side, with no shade at its foot. */
        private boolean emissive;
        /** For an afterimage: every box drawn as a faint tint of this colour, in the light pass only (0: not a ghost). */
        private int ghostColor;
        private float ghostStrength;

        Sink(VertexConsumer out, boolean light) {
            this.out = out;
            this.light = light;
        }

        /** The same sink drawing afterimages: whatever is drawn through it is a faint tint, 0 to 1 strong. */
        Sink ghost(int color, float strength) {
            Sink ghost = new Sink(out, light);
            ghost.glow = glow;
            ghost.alpha = alpha;
            ghost.halo = halo;
            ghost.ghostColor = color | 0xFF000000;
            ghost.ghostStrength = clamp01(strength);
            return ghost;
        }

        void draw(PoseStack pose, Part part) {
            PoseStack.Pose p = pose.last();
            for (Box b : part.boxes) draw(p, b);
        }

        void draw(PoseStack.Pose p, Box b) {
            draw(p, b, hash(b));
        }

        /** {@code seed}, 0 to 1, picks its tone and where on its tile it lies: it must stay the same frame to frame. */
        private void draw(PoseStack.Pose p, Box b, float seed) {
            if (ghostColor != 0) {
                if (light && ghostStrength > 0)
                    shell(p.pose(), b.x0(), b.y0(), b.z0(), b.x1(), b.y1(), b.z1(), ghostColor, 0.2f * ghostStrength * alpha * halo);
                return;
            }
            if (!light) {
                if (b.kind() == Kind.GLASS) return;
                boolean glowing = b.kind() == Kind.GLOW;
                // Glowing boxes are always the glow tile (a part's material is for its solid boxes).
                Mat mat = glowing ? Mat.GLOW : b.mat() != null ? b.mat() : materials.apply(b.color());
                float boost = glowing ? Math.min(1.25f, 0.85f + 0.15f * glow) : SOLID_BOOST;
                emissive = glowing;
                textured(p, b, mat, seed, (0.93f + 0.14f * seed) * boost / mat.mean, glowing ? LightTexture.FULL_BRIGHT : packedLight);
            } else if (b.kind() == Kind.GLOW) {
                float grow = 0.2f + 0.12f * glow;
                shell(p.pose(), b.x0() - grow, b.y0() - grow, b.z0() - grow, b.x1() + grow, b.y1() + grow, b.z1() + grow, b.color(),
                        Math.min(0.32f, 0.09f * glow) * alpha * halo);
            } else if (b.kind() == Kind.GLASS) {
                shell(p.pose(), b.x0(), b.y0(), b.z0(), b.x1(), b.y1(), b.z1(), b.color(), 0.1f * alpha * Math.max(halo, 0.5f));
            }
        }

        /**
         * A loose box in the current pose, for things built as they are drawn (rings, sand). Many change size as they
         * move, so each is told apart by when it is drawn rather than by its corners (or its texture would boil).
         */
        void box(PoseStack pose, float x0, float y0, float z0, float x1, float y1, float z1, int color, Kind kind) {
            draw(pose.last(), new Box(x0, y0, z0, x1, y1, z1, color, kind), Voxels.hash(++loose, 7919));
        }

        /**
         * A solid box: each face a patch of its material's tile (a different patch each face, so neighbours don't match),
         * one texel to a pixel, with its side faces a little darker at their foot.
         */
        private void textured(PoseStack.Pose p, Box b, Mat mat, float which, float bright, int light) {
            int c = b.color();
            float r = ((c >> 16) & 0xFF) / 255f, g = ((c >> 8) & 0xFF) / 255f, bl = (c & 0xFF) / 255f;
            // Brightened no further than its brightest channel allows, so a strong colour keeps its hue (gold clipped
            // channel by channel turns olive).
            float most = Math.max(r, Math.max(g, bl));
            if (most * bright > 1) bright = 1 / most;
            r *= bright;
            g *= bright;
            bl *= bright;
            float x0 = b.x0(), y0 = b.y0(), z0 = b.z0(), x1 = b.x1(), y1 = b.y1(), z1 = b.z1();
            float w = x1 - x0, h = y1 - y0, d = z1 - z0, base = mat.ordinal() * TILE;
            int seed = Float.floatToIntBits(which * 977 + 1);
            // Each face's corners: top left, top right, bottom right, bottom left, as it lies on the texture.
            face(p, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, w, d, 0, 1, 0, seed, 0, base, r, g, bl, 1, light);       // top
            face(p, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, w, d, 0, -1, 0, seed, 1, base, r, g, bl, 1, light);      // bottom
            face(p, x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0, w, h, 0, 0, -1, seed, 2, base, r, g, bl, FOOT, light);   // front
            face(p, x1, y1, z1, x0, y1, z1, x0, y0, z1, x1, y0, z1, w, h, 0, 0, 1, seed, 3, base, r, g, bl, FOOT, light);    // back
            face(p, x0, y1, z1, x0, y1, z0, x0, y0, z0, x0, y0, z1, d, h, -1, 0, 0, seed, 4, base, r, g, bl, FOOT, light);   // -x
            face(p, x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0, d, h, 1, 0, 0, seed, 5, base, r, g, bl, FOOT, light);    // +x
        }

        private void face(PoseStack.Pose p, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                          float dx, float dy, float dz, float across, float down, float nx, float ny, float nz, int seed, int side,
                          float base, float r, float g, float b, float foot, int light) {
            // A patch of the tile as big as the face (squeezed, for a face wider than the tile), somewhere in it.
            float spanU = Math.min(across, TILE), spanV = Math.min(down, TILE);
            float u0 = base + (float) Math.floor(Voxels.hash(seed, side * 2) * (TILE - spanU)), v0 = (float) Math.floor(Voxels.hash(seed, side * 2 + 1) * (TILE - spanV));
            float uA = u0 / ATLAS_WIDTH, uB = (u0 + spanU) / ATLAS_WIDTH, vA = v0 / ATLAS_HEIGHT, vB = (v0 + spanV) / ATLAS_HEIGHT;
            vertex(p, ax, ay, az, r, g, b, uA, vA, light, nx, ny, nz);
            vertex(p, bx, by, bz, r, g, b, uB, vA, light, nx, ny, nz);
            if (emissive) foot = 1;
            vertex(p, cx, cy, cz, r * foot, g * foot, b * foot, uB, vB, light, nx, ny, nz);
            vertex(p, dx, dy, dz, r * foot, g * foot, b * foot, uA, vB, light, nx, ny, nz);
        }

        private void vertex(PoseStack.Pose p, float x, float y, float z, float r, float g, float b, float u, float v, int light,
                            float nx, float ny, float nz) {
            VertexConsumer vertex = out.addVertex(p, x, y, z).setColor(r, g, b, alpha).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light);
            // A glowing box's every face says it points straight up (in the world, whatever way the box is turned): the
            // way an entity is lit, that is the side lit fully, so it reads as giving light rather than taking it.
            if (emissive) vertex.setNormal(0, 1, 0);
            else vertex.setNormal(p, nx, ny, nz);
        }

        /** A box of light, added over what is behind it (the light pass: no texture, no shading). */
        private void shell(Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int color, float a) {
            if (a <= 0.002f) return;
            float r = ((color >> 16) & 0xFF) / 255f, g = ((color >> 8) & 0xFF) / 255f, b = (color & 0xFF) / 255f;
            quad(m, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, r, g, b, a);   // top
            quad(m, x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0, r, g, b, a);   // bottom
            quad(m, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, r, g, b, a);   // front (-z)
            quad(m, x0, y0, z1, x0, y1, z1, x1, y1, z1, x1, y0, z1, r, g, b, a);   // back
            quad(m, x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1, r, g, b, a);   // -x
            quad(m, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);   // +x
        }

        private void quad(Matrix4f m, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                          float dx, float dy, float dz, float r, float g, float b, float a) {
            out.addVertex(m, ax, ay, az).setColor(r, g, b, a);
            out.addVertex(m, bx, by, bz).setColor(r, g, b, a);
            out.addVertex(m, cx, cy, cz).setColor(r, g, b, a);
            out.addVertex(m, dx, dy, dz).setColor(r, g, b, a);
        }

        private static float hash(Box b) {
            int h = Float.floatToIntBits(b.x0() * 7.1f + b.y0() * 13.3f + b.z0() * 3.7f + b.x1() * 1.9f);
            h ^= h >>> 13;
            h *= 0x5bd1e995;
            h ^= h >>> 15;
            return (h & 0xFFFF) / 65535f;
        }
    }

    /**
     * Moves to a pivot and turns about it (degrees, applied z, y, x). In a figure's space a positive x turn swings a
     * hanging limb forward and tips anything above the pivot back (so a head looks up); a positive y turn brings the
     * figure's right side back; a positive z turn swings a hanging limb toward the figure's left (+x).
     */
    static void turn(PoseStack pose, float px, float py, float pz, float rx, float ry, float rz) {
        pose.translate(px, py, pz);
        if (rz != 0) pose.mulPose(Axis.ZP.rotationDegrees(rz));
        if (ry != 0) pose.mulPose(Axis.YP.rotationDegrees(ry));
        if (rx != 0) pose.mulPose(Axis.XP.rotationDegrees(rx));
    }

    /**
     * An arm (or a leg): its upper part turned at the shoulder as {@link #turn} does, its lower part bent forward by
     * {@code elbow} at {@code length} below. {@code hand}, if given, draws more in the lower part's frame (hanging down
     * along -y from the elbow). Leaves the pose as it found it.
     */
    static void limb(PoseStack pose, Sink sink, float px, float py, float pz, float rx, float ry, float rz,
                     Part upper, float length, float elbow, Part lower, Consumer<PoseStack> hand) {
        pose.pushPose();
        turn(pose, px, py, pz, rx, ry, rz);
        sink.draw(pose, upper);
        turn(pose, 0, -length, 0, elbow, 0, 0);
        sink.draw(pose, lower);
        if (hand != null) hand.accept(pose);
        pose.popPose();
    }

    /** A star of light: three crossed bars and a bright heart, so it reads as a star from any side. */
    static void star(PoseStack pose, Sink sink, float size, int color, int core) {
        if (size <= 0.02f) return;
        float bar = size * 0.22f;
        sink.box(pose, -size, -bar, -bar, size, bar, bar, color, Kind.GLOW);
        sink.box(pose, -bar, -size * 1.25f, -bar, bar, size * 1.25f, bar, color, Kind.GLOW);
        sink.box(pose, -bar, -bar, -size, bar, bar, size, color, Kind.GLOW);
        float heart = size * 0.42f;
        sink.box(pose, -heart, -heart, -heart, heart, heart, heart, core, Kind.GLOW);
    }

    /**
     * Boxes along an arc about the y axis, in the xz plane: at {@code radius}, from angle {@code from} to {@code to} in
     * degrees (0 is +x, the figure's left; 90 is its front), each {@code w} wide along the arc, {@code h} tall and
     * {@code d} deep (all half sizes).
     */
    static void arc(PoseStack pose, Sink sink, float radius, float from, float to, int count, float w, float h, float d, int color, Kind kind) {
        for (int i = 0; i < count; i++) {
            float angle = count == 1 ? from : from + (to - from) * i / (count - 1);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.translate(radius, 0, 0);
            sink.box(pose, -d, -h, -w, d, h, w, color, kind);
            pose.popPose();
        }
    }

    /** A whole ring of {@code count} boxes (the first at {@code start} degrees). */
    static void ring(PoseStack pose, Sink sink, float radius, float start, int count, float w, float h, float d, int color, Kind kind) {
        arc(pose, sink, radius, start, start + 360f * (count - 1) / count, count, w, h, d, color, kind);
    }

    /** A steady hash of two numbers, 0 to 1: for things that flicker the same way in both passes. */
    static float hash(int a, int b) {
        int h = a * 0x27d4eb2d + b * 0x165667b1;
        h ^= h >>> 15;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        return (h & 0xFFFF) / 65535f;
    }

    /** The fractional part, 0 to 1 (also for numbers below 0). */
    static float frac(float v) { return v - (float) Math.floor(v); }

    static float clamp01(float v) { return Math.max(0, Math.min(1, v)); }
    static float easeOut(float t) { t = clamp01(t); return 1 - (1 - t) * (1 - t) * (1 - t); }
    /** Eases in and out with no jolt at either end. */
    static float smoother(float t) { t = clamp01(t); return t * t * t * (t * (6 * t - 15) + 10); }
    /** Eases out a little past 1 (about 5%) and settles back. */
    static float easeOutBack(float t) { t = clamp01(t) - 1; return 1 + 2.2f * t * t * t + 1.2f * t * t; }

    /** Idle drift that never quite repeats: three sines at unrelated rates, about -1 to 1. */
    static float wave(float t, float rate, float seed) {
        return (float) (0.62 * Math.sin(t * rate + seed) + 0.28 * Math.sin(t * rate * 2.31 + seed * 1.7 + 1.1)
                + 0.1 * Math.sin(t * rate * 5.13 + seed * 2.9 + 2.3));
    }

    /**
     * A smooth curve through keyframes: {@code k} is time, value, time, value... with times rising from 0 to 1. It eases
     * into and out of every key where the motion turns back or holds, and flows on through the others, so a movement
     * overshoots or settles only where its keys say so. Before the first key and after the last it holds still.
     */
    static float keys(float p, float[] k) {
        int n = k.length / 2;
        if (p <= k[0]) return k[1];
        if (p >= k[2 * n - 2]) return k[2 * n - 1];
        int i = 0;
        while (p > k[2 * i + 2]) i++;
        float t0 = k[2 * i], v0 = k[2 * i + 1], v1 = k[2 * i + 3], span = k[2 * i + 2] - t0;
        float s = (p - t0) / span, s2 = s * s, s3 = s2 * s;
        return (2 * s3 - 3 * s2 + 1) * v0 + (s3 - 2 * s2 + s) * span * slope(k, i, n)
                + (3 * s2 - 2 * s3) * v1 + (s3 - s2) * span * slope(k, i + 1, n);
    }

    /** How steeply the curve passes key i: flat at the ends and wherever it turns back or holds. */
    private static float slope(float[] k, int i, int n) {
        if (i <= 0 || i >= n - 1) return 0;
        float before = (k[2 * i + 1] - k[2 * i - 1]) / (k[2 * i] - k[2 * i - 2]);
        float after = (k[2 * i + 3] - k[2 * i + 1]) / (k[2 * i + 2] - k[2 * i]);
        if (before * after <= 0) return 0;
        float m = (before + after) / 2, limit = 3 * Math.min(Math.abs(before), Math.abs(after));
        return Math.copySign(Math.min(Math.abs(m), limit), m);
    }
}
