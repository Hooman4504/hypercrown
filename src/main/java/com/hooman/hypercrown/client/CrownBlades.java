package com.hooman.hypercrown.client;

import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.client.fx.AuraLight;
import com.hooman.hypercrown.client.fx.GemFxRenderer;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The blades on a Hypercrown wearer's back: a blade of light for each gem set in the crown, in its colour and in the
 * crown's order, standing in a slowly turning ring behind the shoulders, or (with two or more) as a pair of wings. Gliding
 * on an elytra they always take wing, spread wide, and the elytra itself is not drawn (they stand in for it); in flight
 * each blade's tip leaves a trail of its colour. Drawn by the aura shader with the auras' light (so only with the gem
 * effects' shaders on), on everyone's crown, and only for show: which form they take is the crown's look
 * ({@link CrownStyle#blades}), set in the Crown Atelier or with the blades key.
 */
public final class CrownBlades {
    private CrownBlades() {}

    private static final int MAX = 10;
    /** How many ticks back a flight trail reaches, and how long it may be at most (pixels; it is cut there, however fast). */
    private static final int TRAIL_TICKS = 8;
    private static final float TRAIL_LENGTH = 40;
    /** How long the blades take to gather when the crown goes on, and to turn from ring to wings, in ticks. */
    private static final float GATHER_TICKS = 12, MORPH_TICKS = 10, SPREAD_TICKS = 8;

    // Where things are, in back space: pixels, from the neck (the top of the torso), y up, +x the wearer's left, +z behind.
    /** The ring: its middle, how far out the blades start, and a blade's length, half width and half thickness. */
    private static final float RING_Y = -5f, RING_Z = 4.6f, RING_INNER = 2.6f;
    private static final float LENGTH = 8.8f, WIDTH = 1.05f, THICK = 0.42f;
    /** Where along a blade it is widest, and its bright spot (as in the shader). */
    private static final float WIDEST = 0.34f, SPOT = 0.76f;
    /** The light the facets catch: from above and behind. */
    private static final Vector3f LIGHT = new Vector3f(0.3f, 0.75f, 0.6f).normalize();

    private static final class State {
        float presence, wings = -1, flight, trails;
        double lastFrame = Double.NaN;
        /** Each blade tip's place in the world at each of the last ticks (x y z in turn, newest first). */
        final double[] trail = new double[MAX * TRAIL_TICKS * 3];
        int trailCount;
        long trailTick = Long.MIN_VALUE;
        Vec3 lastFeet;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    /** One blade, in back space: where its root is, which way it points and faces, and how long and wide it is. */
    private record Blade(Vector3f root, Vector3f dir, Vector3f normal, float length, float width) {}

    /** Whether this player's crown shows its blades now (which is also when they hide the elytra). */
    public static boolean shown(Player player) {
        if (player.isInvisible() || player.isSpectator() || player.isSleeping() || !CrownHelper.isHypercrown(player)
                || !CrownHelper.isCrownActive(player) || !AuraLight.enabled()) return false;
        ItemStack crown = CrownHelper.wornCrown(player);
        return CrownStyle.of(crown).bladesKind() != CrownStyle.Blades.OFF && CrownGems.count(crown) > 0;
    }

    /** The elytra layer, except on a player whose blades stand in for it. */
    public static final class Elytra extends ElytraLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public Elytra(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityModelSet models) {
            super(parent, models);
        }

        @Override
        public boolean shouldRender(ItemStack stack, AbstractClientPlayer entity) {
            return super.shouldRender(stack, entity) && !shown(entity);
        }
    }

    /** Puts {@link Elytra} in place of a player renderer's elytra layer. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void replaceElytra(net.minecraft.client.renderer.entity.player.PlayerRenderer renderer, EntityModelSet models) {
        try {
            java.lang.reflect.Field field = net.neoforged.fml.util.ObfuscationReflectionHelper.findField(
                    net.minecraft.client.renderer.entity.LivingEntityRenderer.class, "layers");
            List<RenderLayer> layers = (List<RenderLayer>) field.get(renderer);
            for (int i = 0; i < layers.size(); i++)
                if (layers.get(i).getClass() == ElytraLayer.class) layers.set(i, new Elytra(renderer, models));
        } catch (RuntimeException | IllegalAccessException e) {
            com.hooman.hypercrown.HypercrownMod.LOGGER.warn("Hypercrown couldn't hide the elytra under the crown's wings: {}", e.toString());
        }
    }

    /** The layer that draws a player's blades. */
    public static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            boolean screen = pose.last().pose().getScale(new Vector3f()).x > 4; // a player drawn in a menu
            if (!shown(player) || (screen ? !AuraLight.availableOnScreen() : !AuraLight.available())) return;
            ItemStack crown = CrownHelper.wornCrown(player);
            List<CrownGems.Socketed> gems = CrownGems.of(crown);
            int n = Math.min(MAX, gems.size());
            CrownStyle style = CrownStyle.of(crown);
            double now = Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime() + (double) partialTick;
            State s = STATES.get(player.getId());
            if (s == null) {
                STATES.values().removeIf(old -> now - old.lastFrame > 1200 || old.lastFrame > now + 1);
                STATES.put(player.getId(), s = new State());
            }
            float dt = Double.isNaN(s.lastFrame) || screen ? 0 : (float) Mth.clamp(now - s.lastFrame, 0, 20);
            if (!screen) s.lastFrame = now;

            boolean gliding = player.isFallFlying();
            boolean wingsWanted = n >= 2 && (gliding || style.bladesKind() == CrownStyle.Blades.WINGS);
            if (s.wings < 0) s.wings = wingsWanted ? 1 : 0;
            s.presence = screen ? 1 : Math.min(1, s.presence + dt / GATHER_TICKS);
            s.wings = approach(s.wings, wingsWanted ? 1 : 0, dt / MORPH_TICKS);
            s.flight = approach(s.flight, gliding ? 1 : 0, dt / SPREAD_TICKS);
            Vec3 motion = new Vec3(player.getX() - player.xo, player.getY() - player.yo, player.getZ() - player.zo);
            boolean flying = gliding || player.getAbilities().flying;
            float speed = (float) motion.length();
            s.trails = approach(s.trails, flying && s.wings > 0.5f ? Mth.clamp((speed - 0.2f) / 0.6f, 0, 1) : 0, dt / 6f);

            float t = (float) ((now + Math.floorMod(player.getId() * 131, 997)) % 60000.0);
            float wings = smooth(s.wings), flight = smooth(s.flight);
            AuraLight.Sink sink = screen ? AuraLight.screenSink(s.presence, 1) : AuraLight.sink(s.presence, 1);

            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            pose.scale(1 / 16f, -1 / 16f, 1 / 16f); // back space

            Blade[] blades = new Blade[n];
            for (int i = 0; i < n; i++) blades[i] = blend(ring(i, n, t), wing(i, n, t, flight), wings);
            for (int i = 0; i < n; i++) draw(pose, sink, blades[i], CrownGems.tint(gems.get(i).gem()), i, 1f);
            // The ring's own circle and the light at its middle, gone as it takes wing.
            if (wings < 0.98f) {
                int middle = CrownGems.tint(CrownGems.active(crown).gem());
                float ring = 1 - wings;
                float[] circle = new float[25 * 3];
                for (int i = 0; i < 25; i++) {
                    double a = Math.PI * 2 * i / 24 + t * 0.006;
                    circle[i * 3] = (float) Math.cos(a) * (RING_INNER - 0.4f);
                    circle[i * 3 + 1] = RING_Y + (float) Math.sin(a) * (RING_INNER - 0.4f);
                    circle[i * 3 + 2] = RING_Z;
                }
                sink.ribbon(pose, circle, 25, 0.28f, 0.28f, AuraLight.Style.ENERGY, 4, middle, 0.8f * ring);
                sink.sprite(pose, 0, RING_Y, RING_Z, 3.2f, 0, AuraLight.Style.MOTE, 3, middle, 0.7f * ring);
            }
            if (!screen && !GemFxRenderer.shadowPass()) trails(pose, sink, player, partialTick, s, blades, gems, now);
            pose.popPose();
            if (screen) AuraLight.flushScreen(buffers);
        }
    }

    private static float approach(float value, float target, float step) {
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }

    // ------------------------------------------------------------------ the two forms

    /** Blade {@code i} of {@code n} in the ring: the first straight up, the rest going round clockwise as seen from behind. */
    private static Blade ring(int i, int n, float t) {
        double a = Math.toRadians(90 + t * 0.35 + 360.0 * i / n);
        float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
        float breathe = 0.25f * Mth.sin(t * 0.09f + i * 1.3f);
        Vector3f dir = new Vector3f(cos, sin, 0);
        Vector3f root = new Vector3f(0, RING_Y, RING_Z).add(cos * (RING_INNER + breathe), sin * (RING_INNER + breathe), 0);
        return new Blade(root, dir, new Vector3f(0, 0, 1), LENGTH + 0.4f * Mth.sin(t * 0.07f + i * 2.1f), WIDTH);
    }

    /**
     * Blade {@code i} of {@code n} in the wings: gems in turn to the right wing and the left, top feather first (with an odd
     * number, the last stands up between them). {@code flight} spreads them for gliding: flatter, longer, swept less.
     */
    private static Blade wing(int i, int n, float t, float flight) {
        if (n % 2 == 1 && i == n - 1) {
            float lean = (float) Math.toRadians(20);
            Vector3f dir = new Vector3f(0, (float) Math.cos(lean), (float) Math.sin(lean));
            return new Blade(new Vector3f(0, -1.8f, 4.2f), dir, new Vector3f(0, -(float) Math.sin(lean), (float) Math.cos(lean)),
                    LENGTH * Mth.lerp(flight, 0.8f, 0.95f), WIDTH);
        }
        int pairs = n / 2, f = i / 2;
        float side = i % 2 == 0 ? -1 : 1;
        float u = pairs <= 1 ? 0.35f : f / (pairs - 1f);
        float beat = Mth.sin(t * 0.1f + f * 0.4f);
        // Gliding, the feathers fan out nearly as wide as at rest (rather than bunching into one streak), each lifted off
        // the back by its own amount (the top ones most), so the fan shows from behind too; and the two wings stand
        // further apart, rooted out toward the shoulders.
        float idle = Mth.lerp(u, 50, -38) + 4 * beat, glide = Mth.lerp(u, 32, -52) + 2 * Mth.sin(t * 0.35f + f * 0.5f);
        double angle = Math.toRadians(Mth.lerp(flight, idle, glide));
        double sweep = Math.toRadians(Mth.lerp(flight, 22, Mth.lerp(u, 34, 4)) + 3 * beat);
        Vector3f outward = new Vector3f(side * (float) Math.cos(sweep), 0, (float) Math.sin(sweep));
        Vector3f dir = new Vector3f(outward).mul((float) Math.cos(angle)).add(0, (float) Math.sin(angle), 0);
        Vector3f normal = new Vector3f(-side * (float) Math.sin(sweep), 0, (float) Math.cos(sweep));
        Vector3f root = new Vector3f(side * (1.6f + 0.5f * f + flight * (1.1f + 0.3f * f)), -2.2f - Mth.lerp(flight, 0.9f, 1.15f) * f, 3.7f + 0.25f * f);
        float length = LENGTH * Mth.lerp(flight, 1.35f - 0.5f * u, 1.5f - 0.5f * u);
        return new Blade(root, dir, normal, length, WIDTH * Mth.lerp(flight, 1f, 1.1f));
    }

    /** Partway from one form to the other. */
    private static Blade blend(Blade a, Blade b, float k) {
        if (k <= 0) return a;
        if (k >= 1) return b;
        Vector3f root = new Vector3f(a.root).lerp(b.root, k);
        Vector3f dir = new Vector3f(a.dir).lerp(b.dir, k);
        if (dir.lengthSquared() < 1e-6f) dir.set(b.dir);
        dir.normalize();
        Vector3f normal = new Vector3f(a.normal).lerp(b.normal, k);
        normal.sub(new Vector3f(dir).mul(normal.dot(dir)));
        if (normal.lengthSquared() < 1e-6f) normal.set(b.normal);
        normal.normalize();
        return new Blade(root, dir, normal, Mth.lerp(k, a.length, b.length), Mth.lerp(k, a.width, b.width));
    }

    // ------------------------------------------------------------------ drawing

    /**
     * One blade: eight facets, cut to a point at both ends and widest a third of the way out, each told by the shader how
     * lit it is, and a soft glow about its bright spot.
     */
    private static void draw(PoseStack pose, AuraLight.Sink sink, Blade b, int color, int index, float strength) {
        Vector3f across = new Vector3f(b.dir).cross(b.normal).normalize();
        Vector3f tip = new Vector3f(b.dir).mul(b.length).add(b.root);
        Vector3f widest = new Vector3f(b.dir).mul(b.length * WIDEST).add(b.root);
        float thick = b.width * THICK / WIDTH;
        int own = (index % 4) * 16;
        for (int sa = -1; sa <= 1; sa += 2) {
            for (int sn = -1; sn <= 1; sn += 2) {
                Vector3f edge = new Vector3f(across).mul(b.width * sa).add(widest);
                Vector3f ridge = new Vector3f(b.normal).mul(thick * sn).add(widest);
                Vector3f out = new Vector3f(across).mul(sa).add(new Vector3f(b.normal).mul(sn));
                int inner = lit(b.root, edge, ridge, out), outer = lit(tip, edge, ridge, out);
                sink.facet(pose, near(b.root, ridge), near(b.root, edge), edge, ridge, AuraLight.Style.BLADE, own + inner * 2, color, strength);
                sink.facet(pose, ridge, edge, near(tip, edge), near(tip, ridge), AuraLight.Style.BLADE, own + outer * 2 + 1, color, strength);
            }
        }
        Vector3f spot = new Vector3f(b.dir).mul(b.length * SPOT).add(b.root);
        sink.sprite(pose, spot.x, spot.y, spot.z, b.width * 2.4f, 0, AuraLight.Style.MOTE, index, color, 0.45f * strength);
    }

    /** A point just off a tip toward another: a face's two corners at a tip are kept apart, so its edges keep their own u. */
    private static Vector3f near(Vector3f tip, Vector3f toward) {
        return new Vector3f(tip).lerp(toward, 0.012f);
    }

    /** How lit a facet from a tip to an edge and a ridge is, 0 to 7: by how much it faces the light. */
    private static int lit(Vector3f tip, Vector3f edge, Vector3f ridge, Vector3f outward) {
        Vector3f normal = new Vector3f(edge).sub(tip).cross(new Vector3f(ridge).sub(tip));
        if (normal.lengthSquared() < 1e-9f) return 3;
        normal.normalize();
        if (normal.dot(outward) < 0) normal.negate();
        return Math.round(7 * Mth.clamp(0.3f + 0.7f * normal.dot(LIGHT), 0, 1));
    }

    /**
     * Each blade tip's trail in flight: where it has been over the last few ticks, kept in the world and drawn back in
     * back space, so it streams out behind however the wearer turns.
     */
    private static void trails(PoseStack pose, AuraLight.Sink sink, AbstractClientPlayer player, float partial, State s, Blade[] blades,
                               List<CrownGems.Socketed> gems, double now) {
        Matrix4f toWorld = pose.last().pose();
        if (Math.abs(toWorld.determinant()) < 1e-12f) return;
        Matrix4f toBack = new Matrix4f(toWorld).invert();
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 feet = player.getPosition(partial);
        int n = blades.length;
        long tick = (long) Math.floor(now);
        if (s.lastFeet != null && feet.distanceToSqr(s.lastFeet) > 64) s.trailCount = 0; // a teleport, not a flight
        s.lastFeet = feet;
        Vector3f at = new Vector3f();
        if (tick != s.trailTick) {
            s.trailTick = tick;
            for (int i = 0; i < n; i++) {
                int base = i * TRAIL_TICKS * 3;
                System.arraycopy(s.trail, base, s.trail, base + 3, (TRAIL_TICKS - 1) * 3);
                Blade b = blades[i];
                toWorld.transformPosition(new Vector3f(b.dir).mul(b.length).add(b.root), at);
                s.trail[base] = at.x + eye.x;
                s.trail[base + 1] = at.y + eye.y;
                s.trail[base + 2] = at.z + eye.z;
            }
            s.trailCount = Math.min(TRAIL_TICKS, s.trailCount + 1);
        }
        if (s.trails <= 0.01f || s.trailCount < 2) return;
        int all = s.trailCount + 1;
        float[] points = new float[all * 3];
        for (int i = 0; i < n; i++) {
            Blade b = blades[i];
            Vector3f now3 = new Vector3f(b.dir).mul(b.length).add(b.root);
            points[0] = now3.x;
            points[1] = now3.y;
            points[2] = now3.z;
            int base = i * TRAIL_TICKS * 3;
            for (int k = 0; k < s.trailCount; k++) {
                toBack.transformPosition((float) (s.trail[base + k * 3] - eye.x), (float) (s.trail[base + k * 3 + 1] - eye.y),
                        (float) (s.trail[base + k * 3 + 2] - eye.z), at);
                points[(k + 1) * 3] = at.x;
                points[(k + 1) * 3 + 1] = at.y;
                points[(k + 1) * 3 + 2] = at.z;
            }
            int count = cut(points, all, TRAIL_LENGTH);
            sink.ribbon(pose, points, count, 1.1f, 0.15f, AuraLight.Style.TRAIL, i, CrownGems.tint(gems.get(i).gem()), 1.1f * s.trails);
        }
    }

    /** Cuts a line of points (x y z in turn) at a length along it; returns how many points are left. */
    private static int cut(float[] points, int count, float length) {
        float along = 0;
        for (int k = 1; k < count; k++) {
            float dx = points[k * 3] - points[k * 3 - 3], dy = points[k * 3 + 1] - points[k * 3 - 2], dz = points[k * 3 + 2] - points[k * 3 - 1];
            float step = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (along + step >= length) {
                float f = step < 1e-5f ? 0 : (length - along) / step;
                points[k * 3] = points[k * 3 - 3] + dx * f;
                points[k * 3 + 1] = points[k * 3 - 2] + dy * f;
                points[k * 3 + 2] = points[k * 3 - 1] + dz * f;
                return k + 1;
            }
            along += step;
        }
        return count;
    }

    /** Eases a turn from one form to the other. */
    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
