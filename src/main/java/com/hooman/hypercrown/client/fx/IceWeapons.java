package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.ability.Glaciate;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Glaciate's weapons made of the same ice as the Frost Topaz's shards ({@link IceFx}): real faceted geometry, drawn with
 * the ice shader, so they are clear, bend the world behind them, mirror the sky at a glance, catch the sun and have
 * bright edges.
 *
 * <p>Each weapon is built once, in the item's own space (the 16 by 16 of its icon, laid out as the icon is), from the
 * same pieces as the rest of the ice: faceted rods, shards and a blade. Held in first person it is drawn with the hand
 * (the world copied first, to bend); held by anyone in the world it is kept as the game draws them and drawn with the
 * rest of the frame's ice, after the world behind it is copied. In screens, in item frames, under a shader pack or with
 * the visuals off, the flat icon does instead ({@code client.weapon.IceWeaponRenderer}).</p>
 */
public final class IceWeapons {
    private IceWeapons() {}

    private static final Map<Glaciate.Form, IceMesh> MESHES = new EnumMap<>(Glaciate.Form.class);
    private record Pending(IceMesh mesh, Matrix4f pose, Matrix3f normal, float light) {}
    private static final List<Pending> PENDING = new ArrayList<>();
    /** Ice held in first person under a shader pack, with the view the hand was drawn with, for {@link #paintHand}. */
    private record HandPending(IceMesh mesh, Matrix4f pose, Matrix3f normal, float light, Matrix4f projection, Matrix4f view) {}
    private static final List<HandPending> HAND = new ArrayList<>();
    private static boolean inWorld;

    /**
     * Draws a Glaciate weapon as ice, if it can be just now, in the item's own space (the pose already set by the game for
     * where it is shown); false when the flat icon has to do instead.
     */
    public static boolean render(Glaciate.Form form, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int packedLight, boolean braced,
                                 boolean wideArms) {
        if (repainting) return true;
        if (!drawable()) return false;
        float light = IceFx.lightOf(packedLight);
        pose.pushPose();
        try {
            // Held out, the spear slides forward through the hand, so it is gripped near its end and reaches far ahead.
            if (braced && form == Glaciate.Form.SPEAR) pose.translate(ALONG.x * BRACED_REACH, ALONG.y * BRACED_REACH, 0);
            // The shield's place on the arm (models/item/ice_shield.json) is set for slim arms: its middle half a pixel out
            // from the arm's outer side. A wide arm's outer side is half a pixel further out, so the shield goes with it
            // (out from the arm is the shield's own facing, in its space, before the hand's 0.9 scale).
            boolean held = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            if (wideArms && held && form == Glaciate.Form.SHIELD) pose.translate(0, 0, WIDE_ARM_OUT);
            return draw(context, pose, buffers, light, mesh(form));
        } finally {
            pose.popPose();
        }
    }

    /** How much further out the shield sits on a wide arm than a slim one: half a pixel, in the item's own space. */
    private static final double WIDE_ARM_OUT = 0.5 / 16 / 0.9;

    /** How far forward the spear is held when held out, in blocks of the item's own space. */
    private static final double BRACED_REACH = 7 / 16.0;

    private static boolean draw(ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, float light, IceMesh... meshes) {
        if (context.firstPerson() && GemFxRenderer.shaderPackInUse()) {
            // A shader pack draws the hand in its own pipeline: the ice is kept, with the view it was given, and drawn over
            // the finished picture just before the HUD (paintHand).
            Matrix4f at = new Matrix4f(pose.last().pose());
            Matrix3f normal = new Matrix3f(pose.last().normal());
            Matrix4f projection = new Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix());
            Matrix4f view = new Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
            for (IceMesh m : meshes) if (HAND.size() < 16) HAND.add(new HandPending(m, at, normal, light, projection, view));
            return true;
        }
        if (context.firstPerson()) {
            // Its depth first, then its ice (each ends the other's batch, so they are drawn in that order).
            VertexConsumer depth = buffers.getBuffer(GemFxRenderTypes.ICE_HAND_DEPTH);
            for (IceMesh m : meshes) m.emit(depth, pose.last().pose(), pose.last().normal(), light);
            VertexConsumer ice = buffers.getBuffer(GemFxRenderTypes.ICE_HAND);
            for (IceMesh m : meshes) m.emit(ice, pose.last().pose(), pose.last().normal(), light);
            return true;
        }
        boolean held = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.GROUND || context == ItemDisplayContext.HEAD;
        if (!held || !inWorld) return false;
        return keep(pose, light, meshes);
    }

    /** Ice drawn in the world (by whatever draws it there, in the entity pass), kept for the frame's ice. */
    private static boolean keep(PoseStack pose, float light, IceMesh... meshes) {
        if (GemFxRenderer.shadowPass()) return true;
        Matrix4f at = new Matrix4f(pose.last().pose());
        Matrix3f normal = new Matrix3f(pose.last().normal());
        for (IceMesh m : meshes) if (PENDING.size() < 512) PENDING.add(new Pending(m, at, normal, light));
        return true;
    }

    // ------------------------------------------------------------------ the Permafrost Bow

    /**
     * The Permafrost Bow, as its icon lies (the string from corner to corner, bottom left to top right; the grip in the far
     * bend; arrows fly out through it, toward the top left), so the game's own bow poses and draw hold it as a bow.
     * {@code held}: ticks it has been drawn (-1 when it isn't); {@code arrows}: how many are left, for which shots it can
     * charge to.
     */
    public static boolean renderBow(ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int packedLight, int held, int arrows) {
        if (repainting) return true;
        if (!drawable()) return false;
        boolean world = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.GROUND || context == ItemDisplayContext.HEAD;
        if (!context.firstPerson() && !(world && inWorld)) return false;
        IceMesh body = bowBody();
        IceMesh drawn = held < 0 ? (bowAtRest != null ? bowAtRest : (bowAtRest = bowDrawn(-1, 0))) : bowDrawn(held, arrows);
        return draw(context, pose, buffers, IceFx.lightOf(packedLight), body, drawn);
    }

    /** An arrow of ice in flight, along +Z of {@code pose} (its point forward), for the shot it is (0, 1, 2). */
    public static boolean renderArrow(PoseStack pose, int shot, int packedLight) {
        // An arrow is an effect, as the hook and the shards are: drawn with them, a shader pack or not.
        if (!GemFxRenderer.drawing() || !GemFxShaders.iceReady() || !inWorld) return false;
        return keep(pose, IceFx.lightOf(packedLight), arrow(Math.max(0, Math.min(2, shot))));
    }

    /**
     * Whether the weapons can be drawn as ice just now: the gem visuals on and their ice shader loaded, and, under a shader
     * pack, the client's setting allowing it ({@code iceWeaponsWithShaderPacks}).
     */
    /**
     * While players are drawn again over Whiteout's white ({@link WhiteoutClient#repaintPlayers}), what they hold of ice
     * isn't drawn again (its ice was drawn with the frame's), nor drawn as its flat icon in its place.
     */
    static boolean repainting;

    private static boolean drawable() {
        if (!GemFxRenderer.drawing() || !GemFxShaders.iceReady()) return false;
        return !GemFxRenderer.shaderPackInUse() || com.hooman.hypercrown.config.HypercrownClientConfig.get(
                com.hooman.hypercrown.config.HypercrownClientConfig.ICE_WEAPONS_WITH_SHADER_PACKS, true);
    }

    /**
     * Along the string (bottom left to top right) and toward the grip (where arrows fly); the grip, where the hand holds it
     * (as a bow's icon has it, so the hand holds it there); how far each limb reaches along the string and how far back its
     * tip bends from the grip, in sixteenths (a third bigger than a bow's icon).
     */
    private static final Vec3 STRING = new Vec3(1, 1, 0).normalize(), FRONT = new Vec3(-1, 1, 0).normalize(),
            GRIP = px(new Vec3(8, 8, 8)).add(FRONT.scale(6.2 / 16));
    private static final double LIMB = 11.5, BEND = 7.4;

    /** A point of the bow's middle line, {@code t} from -1 (the bottom tip) through 0 (the grip) to 1 (the top tip). */
    private static Vec3 bow(double t) {
        return GRIP.add(STRING.scale(LIMB * t / 16)).subtract(FRONT.scale(BEND * Math.pow(Math.abs(t), 1.7) / 16));
    }

    /** Where the string meets the bow at rest: its middle. */
    private static final Vec3 NOCK = GRIP.subtract(FRONT.scale(BEND / 16));

    /** Which way the bow runs at {@code t} (toward the top tip). */
    private static Vec3 along(double t) {
        return bow(Math.min(1, t + 0.01)).subtract(bow(Math.max(-1, t - 0.01))).normalize();
    }

    /** Out of the bow's back at {@code t}: in its plane, square to it, away from the string. */
    private static Vec3 back(double t) {
        Vec3 n = OUT.cross(along(t)).normalize();
        return n.dot(FRONT) < 0 ? n.scale(-1) : n;
    }

    private static IceMesh bowBody, bowAtRest;

    /**
     * The bow itself, one piece: a four-sided body (a flattened diamond across, wider in the bow's plane than through it)
     * swept along its curve from tip to tip, thickest and densest at the grip, narrowing to a point at each tip, its back
     * toothed (each tooth rising toward the tip, then dropping). Only its long edges are drawn, so it reads as one bent,
     * jagged shard rather than a row of pieces; each ring is a little uneven, as ice is. A few short four-sided shards
     * stand off its back.
     */
    private static IceMesh bowBody() {
        if (bowBody != null) return bowBody;
        IceMesh m = new IceMesh();
        int steps = 60;
        Vec3[][] rings = new Vec3[steps + 1][];
        Vec3[] centers = new Vec3[steps + 1];
        float[] glow = new float[steps + 1];
        for (int i = 0; i <= steps; i++) {
            double t = -0.97 + 1.94 * i / steps;
            double r = (0.45 + 0.95 * Math.pow(1 - Math.abs(t), 1.3)) / 16 * (0.92 + 0.16 * Fx.unit(81, i, 1));
            Vec3 c = bow(t), w = back(t);
            centers[i] = c;
            // Its back is toothed: each tooth rising toward the tip, then dropping (not over the grip).
            double tooth = Math.abs(t) < 0.2 ? 0 : (Math.abs(t) * 6.5 + 0.35) % 1;
            rings[i] = new Vec3[]{c.add(w.scale(r * (1.1 + 1.1 * tooth))), c.add(OUT.scale(r * 0.75)), c.subtract(w.scale(r * 0.8)), c.subtract(OUT.scale(r * 0.75))};
            glow[i] = (float) (0.25 + 0.35 * Math.pow(1 - Math.abs(t), 3));
        }
        for (int i = 0; i < steps; i++) {
            Vec3 inside = centers[i].add(centers[i + 1]).scale(0.5);
            for (int k = 0; k < 4; k++) {
                int j = (k + 1) % 4;
                float shade = (float) Fx.unit(82, k, i / 10);
                // Two triangles a side, each drawing only its edge along the bow.
                m.facet(rings[i][k], rings[i][j], rings[i + 1][j], inside, glow[i], glow[i], glow[i + 1], shade, IceMesh.EDGE_BC);
                m.facet(rings[i + 1][j], rings[i + 1][k], rings[i][k], inside, glow[i + 1], glow[i + 1], glow[i], shade, IceMesh.EDGE_BC);
            }
        }
        // A point at each tip, where the string is tied.
        for (int end = 0; end <= steps; end += steps) {
            int side = end == 0 ? -1 : 1;
            Vec3 tip = bow(side).add(along(side).scale(side * 1.6 / 16));
            for (int k = 0; k < 4; k++) {
                int j = (k + 1) % 4;
                Vec3 a = rings[end][k], c = rings[end][j];
                m.facet(a, tip, c, centers[end], 0.2f, 0.05f, 0.2f, (float) Fx.unit(83, k, end));
            }
        }
        // Short shards off its back, leaning toward the tips.
        for (int side = -1; side <= 1; side += 2)
            for (double t : new double[]{0.32, 0.6}) {
                Vec3 lean = back(side * t).add(along(side * t).scale(side * 0.8)).normalize();
                IceFx.spike(m, bow(side * t), lean, (1.7 - t) / 16, 0.45 / 16, (long) (120 + side * 7 + t * 10), 1, 1, 0.25f, 4);
            }
        return bowBody = m;
    }

    /** The shards that grow on the bow as it is drawn: each where it stands along a limb ({@code t}), how big, and when it starts to grow. */
    private record Growth(double t, double length, double radius, int start, int ticks, long seed) {}

    /**
     * Shards build from the tips, where the string is tied, in toward the grip: toward the heavy shot (1.5 s) over the outer
     * part of each limb, then on toward the great shot (4 s) over the inner part, bigger; and the moment the great shot is
     * reached, big crystals burst from both tips and the grip.
     */
    private static final Growth[] HEAVY = growth(new double[]{0.95, 0.85, 0.75, 0.65, 0.56}, 1.5, 2.0, 0, 26),
            GREAT = growth(new double[]{0.48, 0.4, 0.32, 0.24, 0.16}, 2.1, 2.7, 30, 44);

    private static Growth[] growth(double[] at, double from, double to, int start, int span) {
        Growth[] g = new Growth[at.length];
        for (int i = 0; i < at.length; i++)
            g[i] = new Growth(at[i], (from + (to - from) * i / (at.length - 1.0)) / 16, (0.5 + 0.1 * i) / 16,
                    start + span * i / at.length, 6, 140 + i * 13L + start);
        return g;
    }

    /**
     * What changes as it is drawn: the string (pulled back to a point), the arrow on it, and the shards growing on the bow:
     * those toward the heavy shot only with two arrows left, those toward the great shot and the burst only with all four.
     */
    private static IceMesh bowDrawn(int held, int arrows) {
        IceMesh m = new IceMesh();
        float pull = held < 0 ? 0 : com.hooman.hypercrown.ability.PermafrostBow.draw(held);
        Vec3 nock = NOCK.subtract(FRONT.scale(pull * 5.5 / 16));
        Vec3 top = bow(1), bottom = bow(-1);
        rod(m, bottom, nock, 0.14 / 16, 4, 71, 0.9f);
        rod(m, nock, top, 0.14 / 16, 4, 72, 0.9f);
        if (held < 0) return m;
        int s = com.hooman.hypercrown.ability.PermafrostBow.shotFor(held, arrows).ordinal();
        IceFx.spike(m, nock.subtract(FRONT.scale(0.6 / 16)), FRONT, (11 + 2.5 * s) / 16, (0.4 + 0.2 * s) / 16, 73, 1, 1, 0.35f, 4);
        int heavyAt = com.hooman.hypercrown.crown.CrownTuning.BOW_HEAVY_TICKS, greatAt = com.hooman.hypercrown.crown.CrownTuning.BOW_GREAT_TICKS;
        if (arrows >= 2) grow(m, HEAVY, held, heavyAt);
        if (arrows >= com.hooman.hypercrown.crown.CrownTuning.BOW_ARROWS) {
            // Over the inner part, spread from the heavy shot to the great shot.
            grow(m, GREAT, held, greatAt);
            float burst = Math.max(0, Math.min(1, (held - greatAt) / 4f));
            if (burst > 0) {
                for (int side = -1; side <= 1; side += 2) {
                    Vec3 tip = bow(side);
                    IceFx.spike(m, tip, along(side).scale(side).add(back(side).scale(0.5)).normalize(), 4.2 / 16, 0.75 / 16, 180 + side, burst, 1, 0.5f, 4);
                    IceFx.spike(m, tip, back(side).add(along(side).scale(side * 0.3)).add(OUT.scale(0.4 * side)).normalize(), 3.0 / 16, 0.6 / 16, 183 + side, burst, 1, 0.5f, 4);
                }
                // Four from the grip, in an X across the bow, leaning back toward the archer.
                for (int a = -1; a <= 1; a += 2)
                    for (int b = -1; b <= 1; b += 2) {
                        Vec3 dir = OUT.scale(a * 0.75).add(along(0).scale(b * 0.75)).subtract(FRONT.scale(0.55)).normalize();
                        IceFx.spike(m, bow(0).add(dir.scale(0.5 / 16)), dir, 3.0 / 16, 0.6 / 16, 186 + a * 2 + b, burst, 1, 0.55f, 4);
                    }
            }
        }
        return m;
    }

    /** One set of growing shards on both limbs, {@code held} ticks into the draw: each grows over its own few ticks from its start. */
    private static void grow(IceMesh m, Growth[] set, int held, int by) {
        for (Growth g : set) {
            float grown = Math.max(0, Math.min(1, (held - g.start()) / (float) g.ticks()));
            if (grown <= 0) continue;
            for (int side = -1; side <= 1; side += 2) {
                double t = side * g.t();
                Vec3 out = back(t).add(along(t).scale(side * 0.55)).add(OUT.scale(side * (Fx.unit(g.seed(), 0, 1) - 0.5) * 0.8)).normalize();
                IceFx.spike(m, bow(t), out, g.length(), g.radius(), g.seed() + side, grown, 1, 0.35f, 4);
            }
        }
    }

    private static final IceMesh[] ARROWS = new IceMesh[3];

    /** An arrow of ice: a long shard, its point forward, and shards at its back for fletching; bigger and spikier for a bigger shot. */
    private static IceMesh arrow(int shot) {
        if (ARROWS[shot] != null) return ARROWS[shot];
        IceMesh m = new IceMesh();
        double length = new double[]{1.0, 1.3, 1.9}[shot], radius = new double[]{0.055, 0.075, 0.12}[shot];
        Vec3 forward = new Vec3(0, 0, 1);
        Vec3 back = new Vec3(0, 0, -length * 0.55);
        IceFx.spike(m, back, forward, length, radius, 200 + shot, 1, 1, 0.35f);
        int fins = 3 + shot;
        for (int i = 0; i < fins; i++) {
            double a = Math.PI * 2 * i / fins;
            Vec3 side = new Vec3(Math.cos(a), Math.sin(a), 0);
            IceFx.spike(m, back.add(side.scale(radius * 0.5)).add(forward.scale(length * 0.12)), side.scale(0.7).subtract(forward.scale(0.7)).normalize(),
                    length * (0.22 + 0.06 * shot), radius * 0.55, 210 + shot * 10 + i, 1, 1, 0.25f);
        }
        return ARROWS[shot] = m;
    }

    /** The world's turn to be drawn starts: what was kept from the last frame is dropped. */
    static void worldStarts() {
        PENDING.clear();
        HAND.clear();
        inWorld = true;
    }

    /**
     * Under a shader pack, the ice held in first person this frame, drawn over the finished picture just before the HUD, in
     * the view the hand was drawn with: the depth cleared first (only the ice's own facets hide each other), and again
     * after, for the HUD.
     */
    public static void paintHand(net.minecraft.client.gui.GuiGraphics graphics) {
        if (HAND.isEmpty()) return;
        try {
            graphics.flush();
            HandPending first = HAND.get(0);
            org.joml.Matrix4fStack view = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
            view.pushMatrix();
            view.identity();
            view.mul(first.view());
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
            com.mojang.blaze3d.systems.RenderSystem.backupProjectionMatrix();
            com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(first.projection(), com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
            com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, net.minecraft.client.Minecraft.ON_OSX);
            MultiBufferSource.BufferSource buffers = net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource();
            try {
                VertexConsumer depth = buffers.getBuffer(GemFxRenderTypes.ICE_HAND_DEPTH);
                for (HandPending h : HAND) h.mesh().emit(depth, h.pose(), h.normal(), h.light());
                buffers.endBatch(GemFxRenderTypes.ICE_HAND_DEPTH);
                VertexConsumer ice = buffers.getBuffer(GemFxRenderTypes.ICE_HAND);
                for (HandPending h : HAND) h.mesh().emit(ice, h.pose(), h.normal(), h.light());
                buffers.endBatch(GemFxRenderTypes.ICE_HAND);
            } finally {
                com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, net.minecraft.client.Minecraft.ON_OSX);
                com.mojang.blaze3d.systems.RenderSystem.restoreProjectionMatrix();
                view.popMatrix();
                com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
            }
        } finally {
            HAND.clear();
        }
    }

    /** The world is drawn: what is drawn after this (the hand, screens) is not in it. */
    static void worldDone() {
        inWorld = false;
    }

    /**
     * The depth of the weapons held in the world this frame, before any effect is drawn: so the effects (other ice, the
     * crown's blades, auras) are hidden where a weapon is in front of them, and of a weapon's own facets only the nearest
     * shows when its ice is drawn ({@link #paintHeld}).
     */
    static void paintHeldDepth(MultiBufferSource.BufferSource buffers) {
        if (PENDING.isEmpty()) return;
        VertexConsumer vc = buffers.getBuffer(GemFxRenderTypes.ICE_DEPTH);
        for (Pending p : PENDING) p.mesh().emit(vc, p.pose(), p.normal(), p.light());
        buffers.endBatch(GemFxRenderTypes.ICE_DEPTH);
    }

    /** The weapons held in the world this frame, drawn with the frame's ice (the poses kept are already camera-relative). */
    static void paintHeld(MultiBufferSource buffers, FxDraw d) {
        if (PENDING.isEmpty()) return;
        // A thin wisp of cold air falling off each (one per weapon, not per piece of it).
        Matrix4f last = null;
        Vec3 eye = d.camera();
        org.joml.Vector3f at = new org.joml.Vector3f();
        for (Pending p : PENDING) {
            if (p.pose() == last) continue;
            last = p.pose();
            p.pose().transformPosition(0.5f, 0.5f, 0.5f, at);
            Vec3 middle = eye.add(at.x, at.y, at.z);
            if (middle.distanceToSqr(eye) > 32 * 32) continue;
            IceFx.mist(d, middle.subtract(0, 0.45, 0), 0.35, System.identityHashCode(p.mesh()) + (long) Math.floor(middle.x * 3), d.time, 0.8f, 1);
        }
        VertexConsumer vc = buffers.getBuffer(GemFxRenderTypes.ICE);
        for (Pending p : PENDING) p.mesh().emit(vc, p.pose(), p.normal(), p.light());
        PENDING.clear();
        IceFx.markUsed();
    }

    private static IceMesh mesh(Glaciate.Form form) {
        return MESHES.computeIfAbsent(form, f -> {
            IceMesh m = new IceMesh();
            switch (f) {
                case HAMMER -> hammer(m);
                case SPEAR -> spear(m);
                case SHIELD -> shield(m);
            }
            return m;
        });
    }

    // ------------------------------------------------------------------ the weapons, in sixteenths of a block

    /** Along the icon's diagonal (from the handle's end at the bottom left, up to the top right), across it, and out of it. */
    private static final Vec3 ALONG = new Vec3(1, 1, 0).normalize(), ACROSS = new Vec3(1, -1, 0).normalize(), OUT = new Vec3(0, 0, 1);

    /** A point of a tool laid along the icon's diagonal, in sixteenths: {@code u} along it, {@code v} across, {@code z} out. */
    private static Vec3 tool(double u, double v, double z) {
        return new Vec3(1.5 / 16, 1.5 / 16, 0.5).add(ALONG.scale(u / 16)).add(ACROSS.scale(v / 16)).add(OUT.scale(z / 16));
    }

    private static Vec3 px(Vec3 v) {
        return v.scale(1 / 16.0);
    }

    /** The spear: a long shaft of dense ice (reaching well back past the icon's corner), a short point at its end, a collar of small crystals, two barbs and a long flat blade. */
    private static void spear(IceMesh m) {
        rod(m, tool(-6.5, 0, 0), tool(11, 0, 0), 0.75 / 16, 6, 11, 0.55f);
        IceFx.spike(m, tool(-5.8, 0, 0), ALONG.scale(-1), 2.2 / 16, 0.8 / 16, 12, 1, 1, 0.45f);
        for (int i = 0; i < 3; i++) {
            double a = Math.PI * 2 * i / 3 + 0.4;
            Vec3 side = ACROSS.scale(Math.cos(a)).add(OUT.scale(Math.sin(a)));
            IceFx.spike(m, tool(10.2, 0, 0).add(px(side.scale(0.4))), ALONG.scale(0.75).add(side.scale(0.66)).normalize(), 1.7 / 16, 0.4 / 16, 20 + i, 1, 1, 0.3f);
        }
        for (int s = -1; s <= 1; s += 2)
            IceFx.spike(m, tool(11.8, 1.6 * s, 0), ALONG.scale(-0.55).add(ACROSS.scale(0.85 * s)).normalize(), 1.9 / 16, 0.42 / 16, 30 + s, 1, 1, 0.2f);
        blade(m, tool(10, 0, 0), tool(12.8, 0, 0), tool(18.6, 0, 0), ACROSS.scale(2.7 / 16), OUT.scale(0.95 / 16), 0.3f);
    }

    /**
     * The hammer, a war hammer: a long thin handle of dense ice with a stepped pommel and a collar under the head; the head
     * across its top a block of ice, joined by a narrower neck on each side to a tall flat striking plate, a small knob on
     * top. Every block has its edges and corners cut, and a low crystal is set into each plate's face and each face of the
     * middle block, where a war hammer's would be cut in.
     */
    private static void hammer(IceMesh m) {
        Vec3[] axes = {ALONG, ACROSS, OUT};
        rod(m, tool(-0.6, 0, 0), tool(11.4, 0, 0), 0.6 / 16, 6, 41, 0.55f);
        box(m, tool(0.1, 0, 0), axes, px3(0.8, 0.95, 0.95), 0.25 / 16, 40, 0.5f);
        box(m, tool(-1.5, 0, 0), axes, px3(0.8, 1.25, 1.25), 0.35 / 16, 39, 0.5f);
        box(m, tool(11, 0, 0), axes, px3(0.9, 0.9, 0.9), 0.25 / 16, 42, 0.45f);
        Vec3 head = tool(14.3, 0, 0);
        box(m, head, axes, px3(2.6, 2.3, 2.3), 0.5 / 16, 43, 0.3f);
        box(m, head.add(ALONG.scale((2.6 + 0.55) / 16)), axes, px3(0.6, 0.6, 0.6), 0.15 / 16, 44, 0.3f);
        for (int s = -1; s <= 1; s += 2) {
            box(m, head.add(ACROSS.scale(s * 3.3 / 16)), axes, px3(1.3, 1.05, 1.35), 0.25 / 16, 45 + s, 0.35f);
            Vec3 plate = head.add(ACROSS.scale(s * 5.2 / 16));
            box(m, plate, axes, px3(3.5, 0.85, 2.8), 0.45 / 16, 48 + s, 0.25f);
            IceFx.spike(m, plate.add(ACROSS.scale(s * 0.55 / 16)), ACROSS.scale(s), 1.0 / 16, 1.0 / 16, 51 + s, 1, 1, 0.2f);
            IceFx.spike(m, head.add(OUT.scale(s * 2.0 / 16)), OUT.scale(s), 1.1 / 16, 1.1 / 16, 54 + s, 1, 1, 0.2f);
        }
    }

    /** Half-sizes along, across and out, in sixteenths. */
    private static double[] px3(double along, double across, double out) {
        return new double[]{along / 16, across / 16, out / 16};
    }

    /**
     * A block of ice about {@code center}, square to {@code axes} (unit vectors, square to each other), {@code half} out
     * along each, its edges and corners cut back by {@code bevel}: six faces, twelve edges and eight corners, each its own
     * facet, so every one catches the light.
     */
    private static void box(IceMesh m, Vec3 center, Vec3[] axes, double[] half, double bevel, long seed, float glow) {
        int[][] signs = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        for (int k = 0; k < 3; k++) {
            int a = (k + 1) % 3, b = (k + 2) % 3;
            for (int sk = -1; sk <= 1; sk += 2) {
                Vec3[] face = new Vec3[4];
                for (int i = 0; i < 4; i++) face[i] = corner(center, axes, half, bevel, k, sk, a, signs[i][0], b, signs[i][1]);
                quad(m, face[0], face[1], face[2], face[3], center, glow, glow, (float) Fx.unit(seed, k, sk + 1));
                // The edge between this face and the next axis's face on each side of it.
                for (int sa = -1; sa <= 1; sa += 2) {
                    Vec3 p0 = corner(center, axes, half, bevel, k, sk, a, sa, b, -1), p1 = corner(center, axes, half, bevel, k, sk, a, sa, b, 1);
                    Vec3 q1 = corner(center, axes, half, bevel, a, sa, k, sk, b, 1), q0 = corner(center, axes, half, bevel, a, sa, k, sk, b, -1);
                    quad(m, p0, p1, q1, q0, center, glow, glow, (float) Fx.unit(seed, k * 4 + sa + 1, sk + 5));
                }
            }
        }
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sy = -1; sy <= 1; sy += 2)
                for (int sz = -1; sz <= 1; sz += 2) {
                                        Vec3 c0 = corner(center, axes, half, bevel, 0, sx, 1, sy, 2, sz), c1 = corner(center, axes, half, bevel, 1, sy, 2, sz, 0, sx),
                            c2 = corner(center, axes, half, bevel, 2, sz, 0, sx, 1, sy);
                    m.facet(c0, c1, c2, center, glow, glow, glow, (float) Fx.unit(seed, sx + 2, sy * 3 + sz + 9));
                }
    }

    /** A point of a bevelled block: on the face along axis {@code k} (side {@code sk}), toward the corner on sides {@code sa}, {@code sb}. */
    private static Vec3 corner(Vec3 center, Vec3[] axes, double[] half, double bevel, int k, int sk, int a, int sa, int b, int sb) {
        return center.add(axes[k].scale(sk * half[k])).add(axes[a].scale(sa * (half[a] - bevel))).add(axes[b].scale(sb * (half[b] - bevel)));
    }

    /** The shield: a kite of thick ice, faceted like a cut gem on its face, flatter behind, its rim set with short points. */
    private static void shield(IceMesh m) {
        // The outline, as the icon's: a flat top with its corners cut, straight sides, then down to a point.
        double[][] outline = {{-4.8, 15}, {4.8, 15}, {6.2, 13.8}, {6.2, 7}, {0, 0.4}, {-6.2, 7}, {-6.2, 13.8}};
        int n = outline.length;
        Vec3 center = px(new Vec3(8, 9.4, 8));
        Vec3[] front = new Vec3[n], back = new Vec3[n], frontIn = new Vec3[n], backIn = new Vec3[n];
        for (int i = 0; i < n; i++) {
            double x = 8 + outline[i][0], y = outline[i][1];
            front[i] = px(new Vec3(x, y, 8.6));
            back[i] = px(new Vec3(x, y, 7.4));
            frontIn[i] = px(new Vec3(8 + outline[i][0] * 0.55, 9.4 + (y - 9.4) * 0.55, 9.5));
            backIn[i] = px(new Vec3(8 + outline[i][0] * 0.6, 9.4 + (y - 9.4) * 0.6, 6.9));
        }
        Vec3 boss = px(new Vec3(8, 9.4, 10.1)), rear = px(new Vec3(8, 9.4, 6.5));
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float shade = (float) Fx.unit(61, i, 1);
            quad(m, front[i], front[j], frontIn[j], frontIn[i], center, 0.3f, 0.2f, shade);
            m.facet(boss, frontIn[i], frontIn[j], center, 0.15f, 0.2f, 0.2f, 1 - shade);
            quad(m, back[j], back[i], backIn[i], backIn[j], center, 0.3f, 0.25f, shade * 0.6f);
            m.facet(rear, backIn[j], backIn[i], center, 0.25f, 0.25f, 0.25f, shade);
            quad(m, back[i], back[j], front[j], front[i], center, 0.45f, 0.45f, (float) Fx.unit(61, i, 2));
        }
        IceFx.spike(m, px(new Vec3(8, 9.4, 9.7)), OUT, 1.7 / 16, 0.95 / 16, 62, 1, 1, 0.2f);
        for (int i = 0; i < n; i++) {
            Vec3 at = px(new Vec3(8 + outline[i][0], outline[i][1], 8));
            Vec3 dir = at.subtract(center).multiply(1, 1, 0).normalize();
            double length = i == 4 ? 2.6 : 1.5 + 0.6 * Fx.unit(63, i, 1);
            IceFx.spike(m, at.subtract(dir.scale(0.4 / 16)), dir, length / 16, 0.55 / 16, 64 + i, 1, 1, 0.3f);
        }
    }

    /** A faceted rod of ice from {@code a} to {@code b}, a little uneven, its long edges drawn. */
    private static void rod(IceMesh m, Vec3 a, Vec3 b, double radius, int sides, long seed, float glow) {
        Vec3 axis = b.subtract(a).normalize();
        Vec3 helper = Math.abs(axis.z) < 0.9 ? OUT : ALONG;
        Vec3 u = axis.cross(helper).normalize(), w = axis.cross(u).normalize();
        Vec3[] ra = new Vec3[sides], rb = new Vec3[sides];
        for (int i = 0; i < sides; i++) {
            double angle = Math.PI * 2 * (i + 0.25 * (Fx.unit(seed, i, 1) - 0.5)) / sides + 0.3;
            double k = radius * (0.88 + 0.24 * Fx.unit(seed, i, 2));
            Vec3 off = u.scale(Math.cos(angle) * k).add(w.scale(Math.sin(angle) * k));
            ra[i] = a.add(off);
            rb[i] = b.add(off);
        }
        Vec3 middle = a.add(b).scale(0.5);
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            quad(m, ra[i], ra[j], rb[j], rb[i], middle, glow, glow * 0.8f, (float) Fx.unit(seed, i, 3));
        }
    }

    /**
     * A flat blade: from a point at {@code back}, widening to {@code widest} ({@code wide} to each side, {@code thick}
     * thick, in six facets around), to its point at {@code tip}.
     */
    private static void blade(IceMesh m, Vec3 back, Vec3 widest, Vec3 tip, Vec3 wide, Vec3 thick, float glow) {
        Vec3[] ring = {widest.add(wide), widest.add(wide.scale(0.45)).add(thick), widest.subtract(wide.scale(0.45)).add(thick),
                widest.subtract(wide), widest.subtract(wide.scale(0.45)).subtract(thick), widest.add(wide.scale(0.45)).subtract(thick)};
        for (int i = 0; i < ring.length; i++) {
            int j = (i + 1) % ring.length;
            float shade = (float) Fx.unit(71, i, 1);
            m.facet(back, ring[i], ring[j], widest, glow, glow * 0.5f, glow * 0.5f, shade);
            m.facet(ring[i], tip, ring[j], widest, 0.1f, 0, 0.1f, 1 - shade);
        }
    }

    /** A four-sided facet, all four edges drawn (as IceFx's). */
    private static void quad(IceMesh m, Vec3 b0, Vec3 b1, Vec3 t1, Vec3 t0, Vec3 inside, float gBottom, float gTop, float shade) {
        Vec3 n = IceFx.outward(b0, b1, t0, inside);
        m.iceFacet(b0, b1, t1, n, gBottom, gBottom, gTop, shade, 1, 1);
        m.iceFacet(t1, t0, b0, n, gTop, gTop, gBottom, shade, 1, 1);
    }

}
