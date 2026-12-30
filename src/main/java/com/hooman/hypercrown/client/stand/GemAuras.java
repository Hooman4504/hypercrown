package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.fx.AuraLight;
import com.hooman.hypercrown.client.fx.GemFxRenderer;
import com.hooman.hypercrown.config.HypercrownClientConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * Gem auras: an enhanced catastrophe gem held in the offhand wraps its holder in effects in its stand's theme (lightning
 * and afterimages, a great clock, orbiting rubies...), close about them so they stay the one you look at. So does the gem
 * a worn Hypercrown is switched to, enhanced or not (unless the crown's look turns it off); a crown's wearer gets no aura
 * from a gem they carry. They gather as the gem is taken up (or switched to) and fade when it is put down, and flare when
 * its ability or ultimate, or the crown's move, is used. Only for show, and
 * shown or not on each client (with stands, see {@code enhancedGems} in the client config and the gem look key). Drawn as
 * part of the player, so never in your own first-person view, and not in inventory previews.
 */
public final class GemAuras {
    private GemAuras() {}

    /** One gem's aura. */
    interface Aura {
        /**
         * Draws its solid parts, in its holder's body space: pixels of their model (they are 32 tall), y up from their feet,
         * +x to their left, facing -z, turning with their body. {@code a.forward()} and {@code a.side()} are how fast they
         * move. (Called twice a frame, for the boxes and for their halos.)
         */
        default void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a, Place place) {}

        /** Lays out its light (glows, lightning, flames, smoke...), in the same space, for the aura shader. */
        default void light(PoseStack pose, AuraLight.Sink light, GemStands.Anim a, Place place) {}

        /** Anything drawn with the player's own model (afterimages), in the player's model space. */
        default void model(Layer layer, PoseStack pose, AbstractClientPlayer player, GemStands.Anim a) {}
    }

    /**
     * Where an aura's holder is this frame, in their body space. {@code groundY} is the height of the ground under them
     * (0 standing on it, above that crouching, below it in the air) and {@code ground} how near it is: 1 on it, falling
     * to 0 a couple of blocks above it, and 0 with no ground in reach or with the body not upright (swimming, gliding).
     * What stands on the ground goes there and fades with it, so it neither sinks in nor rides along under them.
     * {@code trail} is where their feet were over the last few ticks, newest first ({@code trailPoints} of them, x y z
     * in turn, the first where they are now), for anything left behind them as they move.
     */
    record Place(float groundY, float ground, float[] trail, int trailPoints) {
        static final Place NONE = new Place(0, 0, new float[3], 1);
    }

    private static final Map<CatastropheGem, Aura> AURAS = new EnumMap<>(CatastropheGem.class);

    static {
        AURAS.put(CatastropheGem.CELESTIAL_SAPPHIRE, new CelestialAura());
        AURAS.put(CatastropheGem.APOCALYPTIC_RUBY, new RubyAura());
        AURAS.put(CatastropheGem.VOID_EMERALD, new VoidAura());
        AURAS.put(CatastropheGem.THUNDER_DIAMOND, new ThunderAura());
        AURAS.put(CatastropheGem.FROST_TOPAZ, new FrostAura());
        AURAS.put(CatastropheGem.SOLAR_OPAL, new SolarAura());
        AURAS.put(CatastropheGem.SHADOW_AMETHYST, new ShadowAura());
        AURAS.put(CatastropheGem.TECTONIC_JADE, new JadeAura());
        AURAS.put(CatastropheGem.WIND_SAPPHIRE, new WindAura());
        AURAS.put(CatastropheGem.TIME_QUARTZ, new TimeAura());
    }

    /** How long an aura takes to gather, and to fade, in ticks. */
    private static final float GATHER_TICKS = 14, FADE_TICKS = 9;
    /** How strong the halos are under a shader pack (its bloom already spreads bright light). */
    private static final float SHADER_HALO = 0.35f;

    /** How far above the ground a ground effect still shows (fading from the first to the second), and how far down to look, in blocks. */
    private static final double GROUND_FULL = 0.5, GROUND_GONE = 2.5;
    private static final int GROUND_REACH = 4;
    /** How many ticks back a trail reaches. */
    private static final int TRAIL_TICKS = 7;

    private static final class State {
        Aura aura;
        float presence, abilityTime, ultimateTime;
        double lastFrame = Double.NaN;
        /** Where the ground was, kept from the last frame drawn from the camera (a shader pack's shadow pass has its own). */
        float groundY, ground;
        /** Where the feet were at each of the last ticks (x y z in turn, newest first), and the tick the newest is from. */
        final double[] trail = new double[TRAIL_TICKS * 3];
        int trailCount;
        long trailTick = Long.MIN_VALUE;

        void remember(Vec3 feet, long tick) {
            if (trailCount > 0 && feet.distanceToSqr(trail[0], trail[1], trail[2]) > 64) trailCount = 0; // a teleport, not a move
            if (tick == trailTick) return;
            trailTick = tick;
            System.arraycopy(trail, 0, trail, 3, trail.length - 3);
            trail[0] = feet.x;
            trail[1] = feet.y;
            trail[2] = feet.z;
            trailCount = Math.min(TRAIL_TICKS, trailCount + 1);
        }
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    /**
     * The aura about a player: that of the gem their Hypercrown is switched to (any gem set in it, enhanced or not, unless
     * the crown's look turns it off), or else of the enhanced gem in their offhand. A worn crown holds the gems' power, so
     * a gem carried with it calls up nothing.
     */
    private static Aura held(AbstractClientPlayer player) {
        if (com.hooman.hypercrown.ability.CrownHelper.sealsGems(player)) {
            net.minecraft.world.item.ItemStack crown = com.hooman.hypercrown.ability.CrownHelper.wornCrown(player);
            com.hooman.hypercrown.crown.CrownGems.Socketed active = com.hooman.hypercrown.crown.CrownGems.active(crown);
            return active != null && com.hooman.hypercrown.crown.CrownStyle.of(crown).gemAura() ? AURAS.get(active.gem()) : null;
        }
        return player.getOffhandItem().getItem() instanceof CatastropheGemItem gem && gem.isEnhanced() ? AURAS.get(gem.gem()) : null;
    }

    private static double now(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() + (double) partial;
    }

    /**
     * The middle of the holder's head as the model has it posed this frame, in body space (pixels, y up from the feet):
     * lower when crouching, forward when looking down. Set before each aura is drawn, for those that sit on the head.
     */
    static final Vector3f HEAD = new Vector3f(0, 28, 0);

    private static void head(net.minecraft.client.model.geom.ModelPart part) {
        // The head turns about the neck (its pivot); its middle is 4 pixels up from there. Model space has y down, from the
        // neck when standing, the feet 24 pixels below.
        Vector3f middle = new org.joml.Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot).transform(new Vector3f(0, -4, 0))
                .add(part.x, part.y, part.z);
        HEAD.set(middle.x, 24.016f - middle.y, middle.z);
    }

    /** The layer that draws a player's aura. */
    public static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        /** The player's model, posed as it is this frame (for afterimages). */
        PlayerModel<AbstractClientPlayer> model() { return getParentModel(); }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (!HypercrownClientConfig.get(HypercrownClientConfig.GEM_AURAS, true) || player.isInvisible() || player.isSpectator()) return;
            if (pose.last().pose().getScale(new Vector3f()).x > 4) return; // a player drawn in a screen
            Aura held = held(player);
            State s = STATES.get(player.getId());
            if (held == null && s == null) return;
            double now = now(partialTick);
            if (s == null) {
                STATES.values().removeIf(old -> now - old.lastFrame > 1200 || old.lastFrame > now + 1);
                STATES.put(player.getId(), s = new State());
            }
            float dt = Double.isNaN(s.lastFrame) ? 0 : (float) Mth.clamp(now - s.lastFrame, 0, 1000);
            s.lastFrame = now;
            if (held != null && held != s.aura) {
                s.aura = held;
                s.presence = 0;
            }
            s.presence = held != null ? Math.min(1, s.presence + dt / GATHER_TICKS) : Math.max(0, s.presence - dt / FADE_TICKS);
            if (s.aura == null || s.presence <= 0) {
                // Faded away: forgotten. (Just taken up, it is still there, gathering from nothing.)
                if (held == null) STATES.remove(player.getId());
                return;
            }

            GemStands.Action action = GemStands.action(player.getId(), now);
            // How fast the player moves, in their body's frame (+forward, +toward their left), in blocks a tick. (From
            // where they were a tick ago, which other players have as well as you; their motion they don't.)
            float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
            Vec3 motion = new Vec3(player.getX() - player.xo, player.getY() - player.yo, player.getZ() - player.zo);
            double yaw = Math.toRadians(bodyYaw);
            float forward = (float) (-motion.x * Math.sin(yaw) + motion.z * Math.cos(yaw));
            float side = (float) (motion.x * Math.cos(yaw) + motion.z * Math.sin(yaw));
            float t = (float) ((now + Math.floorMod(player.getId() * 131, 997)) % 60000.0);
            GemStands.Anim anim = new GemStands.Anim(t, s.presence, action.ability(), action.ticks(), action.ultimate(), action.ticks(),
                    s.abilityTime, s.ultimateTime, forward, side, 0);
            s.abilityTime += anim.abilityPose() * dt;
            s.ultimateTime += anim.ultimatePose() * dt;

            Aura aura = s.aura;
            float formed = Voxels.easeOut(s.presence);
            pose.pushPose();
            // Model space (y down from about the neck, feet at 1.501) to body space: pixels, y up from the feet. It
            // gathers in toward the middle of the body as it forms.
            pose.translate(0, 1.501f, 0);
            pose.scale(1 / 16f, -1 / 16f, 1 / 16f);
            pose.translate(0, 16, 0);
            pose.scale(formed, formed, formed);
            pose.translate(0, -16, 0);
            Place place = place(pose, player, partialTick, s, now);
            head(getParentModel().head);
            Voxels.Sink solid = new Voxels.Sink(buffers.getBuffer(RenderType.entityCutoutNoCull(Voxels.TEXTURE)), false);
            solid.glow = auraGlow(anim);
            solid.packedLight = light;
            aura.render(pose, solid, anim, place);
            if (!GemFxRenderer.shadowPass()) {
                Voxels.Sink glow = new Voxels.Sink(buffers.getBuffer(RenderType.lightning()), true);
                glow.glow = auraGlow(anim);
                glow.alpha = s.presence;
                if (GemFxRenderer.shaderPackInUse()) glow.halo = SHADER_HALO;
                aura.render(pose, glow, anim, place);
            }
            if (AuraLight.available()) aura.light(pose, AuraLight.sink(s.presence, auraGlow(anim)), anim, place);
            pose.popPose();
            if (!GemFxRenderer.shadowPass()) aura.model(this, pose, player, anim);
        }
    }

    /**
     * Where the player is, in the body space {@code pose} has now: the ground under them, and where their feet have been.
     * Worked out from the camera's frames only (a shader pack's shadow pass is drawn from elsewhere, and keeps the last).
     */
    private static Place place(PoseStack pose, AbstractClientPlayer player, float partial, State s, double now) {
        Matrix4f toWorld = pose.last().pose();
        if (Math.abs(toWorld.determinant()) < 1e-12f) return Place.NONE;
        Matrix4f toBody = new Matrix4f(toWorld).invert();
        Vec3 feet = player.getPosition(partial);
        boolean fromCamera = !GemFxRenderer.shadowPass();
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (fromCamera) {
            s.remember(feet, (long) Math.floor(now));
            // No ground for the feet of a body lying, swimming or gliding.
            Vector3f up = toWorld.transformDirection(new Vector3f(0, 1, 0)).normalize();
            double top = up.y() > 0.9f ? groundBelow(player, feet) : Double.NaN;
            if (Double.isNaN(top)) {
                s.ground = 0;
            } else {
                s.groundY = toBody.transformPosition((float) (feet.x - eye.x), (float) (top - eye.y), (float) (feet.z - eye.z), new Vector3f()).y();
                s.ground = 1 - Voxels.smoother((float) ((feet.y - top - GROUND_FULL) / (GROUND_GONE - GROUND_FULL)));
            }
        }
        int n = fromCamera ? s.trailCount + 1 : 1;
        float[] trail = new float[n * 3];
        Vector3f at = new Vector3f();
        for (int i = 0; i < n; i++) {
            double x = i == 0 ? feet.x : s.trail[(i - 1) * 3], y = i == 0 ? feet.y : s.trail[(i - 1) * 3 + 1], z = i == 0 ? feet.z : s.trail[(i - 1) * 3 + 2];
            toBody.transformPosition((float) (x - eye.x), (float) (y - eye.y), (float) (z - eye.z), at);
            trail[i * 3] = at.x();
            trail[i * 3 + 1] = at.y();
            trail[i * 3 + 2] = at.z();
        }
        return new Place(s.groundY, s.ground, trail, n);
    }

    /**
     * The top of the ground under a player: the highest surface below their feet, under their middle or near any corner
     * of where they stand, within a few blocks; NaN if there is none.
     */
    private static double groundBelow(AbstractClientPlayer player, Vec3 feet) {
        Level level = player.level();
        double best = Double.NaN, reach = player.getBbWidth() * 0.35;
        double[][] columns = {{0, 0}, {reach, reach}, {-reach, reach}, {reach, -reach}, {-reach, -reach}};
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (double[] column : columns) {
            int x = Mth.floor(feet.x + column[0]), z = Mth.floor(feet.z + column[1]), from = Mth.floor(feet.y + 0.05);
            for (int y = from; y >= from - GROUND_REACH; y--) {
                pos.set(x, y, z);
                VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
                if (shape.isEmpty()) continue;
                double surface = y + shape.max(Direction.Axis.Y);
                // (A block standing higher than the feet is beside them, not under them: nothing to stand on there.)
                if (surface <= feet.y + 0.05 && (Double.isNaN(best) || surface > best)) best = surface;
                break;
            }
        }
        return best;
    }

    /** A little softer than a stand's: brighter while acting, not in a flash as it appears. */
    private static float auraGlow(GemStands.Anim a) {
        return 1f + 1.2f * a.abilityPose() + 1.8f * a.ultimatePose();
    }

    // ------------------------------------------------------------------ shared pieces

    /** A box from one point to another, {@code w} thick (half), lengthwise along the line (reaching {@code w} past each end, so chains join). */
    static void beam(PoseStack pose, Voxels.Sink sink, float x0, float y0, float z0, float x1, float y1, float z1, float w, int color, Voxels.Kind kind) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1e-3f) return;
        pose.pushPose();
        pose.translate(x0, y0, z0);
        pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, dx / length, dy / length, dz / length));
        sink.box(pose, -w, -w, -w, w, length + w, w, color, kind);
        pose.popPose();
    }

    /**
     * Motes rising from about the feet and fading: {@code count} of them, each taking {@code period} ticks to rise
     * {@code height}, from somewhere within {@code radius} of the middle, shrinking from {@code size} as they go.
     */
    static void rising(PoseStack pose, Voxels.Sink sink, float t, int count, float period, float radius, float y0, float height,
                       float size, int color, int color2, int seed) {
        for (int i = 0; i < count; i++) {
            float shifted = t + period * i / count;
            int cycle = (int) Math.floor(shifted / period);
            float phase = Voxels.frac(shifted / period);
            float angle = Voxels.hash(cycle * 31 + i, seed) * Mth.TWO_PI, r = radius * (0.35f + 0.65f * Voxels.hash(cycle * 17 + i, seed + 1));
            float drift = (Voxels.hash(cycle * 7 + i, seed + 2) - 0.5f) * 3;
            float s = size * (1 - phase) * (0.6f + 0.4f * Voxels.hash(i, seed + 3));
            if (s < 0.05f) continue;
            float x = (float) Math.cos(angle) * r + drift * phase, z = (float) Math.sin(angle) * r, y = y0 + height * phase;
            sink.box(pose, x - s, y - s, z - s, x + s, y + s, z + s, i % 2 == 0 ? color : color2, Voxels.Kind.GLOW);
        }
    }

    /**
     * Motes of light rising from about the feet and fading, as {@link #rising} but drawn by the aura shader: {@code size}
     * is their glow's reach.
     */
    static void risingLight(PoseStack pose, AuraLight.Sink light, float t, int count, float period, float radius, float y0, float height,
                            float size, int color, int color2, int seed, AuraLight.Style style, float strength) {
        for (int i = 0; i < count; i++) {
            float shifted = t + period * i / count;
            int cycle = (int) Math.floor(shifted / period);
            float phase = Voxels.frac(shifted / period);
            float angle = Voxels.hash(cycle * 31 + i, seed) * Mth.TWO_PI, r = radius * (0.35f + 0.65f * Voxels.hash(cycle * 17 + i, seed + 1));
            float drift = (Voxels.hash(cycle * 7 + i, seed + 2) - 0.5f) * 3;
            float s = size * (0.6f + 0.4f * Voxels.hash(i, seed + 3));
            float fade = Mth.sin(phase * Mth.PI);
            if (fade < 0.02f) continue;
            float x = (float) Math.cos(angle) * r + drift * phase, z = (float) Math.sin(angle) * r, y = y0 + height * phase;
            light.sprite(pose, x, y, z, s, 0, style, cycle * 7 + i, i % 2 == 0 ? color : color2, strength * fade);
        }
    }

    /** A circle's points about the body's upright axis, {@code from} to {@code to} degrees (0 to the left, 90 in front). */
    static float[] arcPoints(float radius, float y, float from, float to, int count) {
        float[] points = new float[count * 3];
        for (int i = 0; i < count; i++) {
            float a = (float) Math.toRadians(from + (to - from) * i / (count - 1));
            points[i * 3] = (float) Math.cos(a) * radius;
            points[i * 3 + 1] = y;
            points[i * 3 + 2] = -(float) Math.sin(a) * radius;
        }
        return points;
    }

    /** The point on a ring about the body's upright axis at this angle (degrees; 0 to the left, 90 in front). */
    static void onRing(PoseStack pose, float angle, float radius, float y) {
        float a = (float) Math.toRadians(angle);
        pose.translate((float) Math.cos(a) * radius, y, -(float) Math.sin(a) * radius);
    }
}
