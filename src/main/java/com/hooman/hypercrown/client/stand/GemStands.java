package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.fx.GemFxRenderer;
import com.hooman.hypercrown.config.HypercrownClientConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.network.StandActionPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * Gem stands: an enhanced catastrophe gem held in the offhand calls up a figure of the gem behind its holder's right
 * shoulder. It rises when the gem is taken up and sinks away when it is put down, drifts while idle, and acts out the
 * gem's ability and ultimate when they are used (the server says when, with {@link StandActionPayload}). It is not
 * fixed to its holder: it floats after them a moment late, turns after them, and leans into the way it is pulled. Only
 * for show: nothing about a stand touches the game. Every gem has one. Drawn as part of the player, so never in your own
 * first-person view, and not in inventory previews.
 */
public final class GemStands {
    private GemStands() {}

    /** A stand's figure: how it is built and how it moves. */
    interface Figure {
        void render(PoseStack pose, Voxels.Sink sink, Anim anim);

        /** What its boxes of this colour are made of, unless a part says otherwise (glowing boxes are always light). */
        default Voxels.Mat material(int color) { return Voxels.Mat.SMOOTH; }
    }

    /**
     * Where a stand is in its life, for one frame.
     *
     * @param t             time in ticks for idle motion (it wraps around about every 50 minutes)
     * @param summon        0 as it appears (or once it has sunk away), 1 once it has risen
     * @param ability       how far into the ability's movement, 0 to 1 (0 when not acting)
     * @param abilityTicks  how long that movement is
     * @param ultimate      how far into the ultimate's movement, 0 to 1 (0 when not acting)
     * @param ultimateTicks how long that movement is
     * @param abilityTime   ticks spent in {@link #abilityPose()} so far, summed: for things that speed up while it acts,
     *                      which must not be time multiplied by a speed (a speed that changes would spin them wildly)
     * @param ultimateTime  the same for {@link #ultimatePose()}
     * @param forward       how fast it is being pulled forward, in blocks a tick (back if below 0)
     * @param side          how fast it is being pulled toward its left, in blocks a tick
     * @param turn          how fast it is turning, in degrees a tick (toward its right if above 0)
     */
    record Anim(float t, float summon, float ability, float abilityTicks, float ultimate, float ultimateTicks,
                float abilityTime, float ultimateTime, float forward, float side, float turn) {
        /** How strongly it is acting out the ability: rises in a few ticks, holds, falls away at the end. */
        float abilityPose() { return envelope(ability, abilityTicks, 3.5f, 6); }
        float ultimatePose() { return envelope(ultimate, ultimateTicks, 8, 12); }
        /** How brightly it glows: brighter while acting, and in a flash as it appears. */
        float glow() { return 1f + 1.4f * abilityPose() + 2.2f * ultimatePose() + 2.5f * (1 - summon); }
        /** How far its loose parts (cloth, arms) trail behind as it is pulled forward, in degrees. */
        float drag() { return Mth.clamp(forward * 70, -15, 30); }
        /** The same for being pulled sideways. */
        float sideDrag() { return Mth.clamp(side * 70, -25, 25); }

        private static float envelope(float progress, float ticks, float in, float out) {
            if (progress <= 0 || progress >= 1) return 0;
            return Voxels.smoother(Math.min(progress * ticks / in, (1 - progress) * ticks / out));
        }
    }

    private static final Map<CatastropheGem, Figure> FIGURES = new EnumMap<>(CatastropheGem.class);

    static {
        FIGURES.put(CatastropheGem.CELESTIAL_SAPPHIRE, new AstralHerald());
        FIGURES.put(CatastropheGem.APOCALYPTIC_RUBY, new CrimsonCatastrophe());
        FIGURES.put(CatastropheGem.VOID_EMERALD, new HollowCrescent());
        FIGURES.put(CatastropheGem.THUNDER_DIAMOND, new VoltaicLancer());
        FIGURES.put(CatastropheGem.FROST_TOPAZ, new RimeWarden());
        FIGURES.put(CatastropheGem.SOLAR_OPAL, new DawnRegent());
        FIGURES.put(CatastropheGem.SHADOW_AMETHYST, new UmbralShroud());
        FIGURES.put(CatastropheGem.TECTONIC_JADE, new JadeColossus());
        FIGURES.put(CatastropheGem.WIND_SAPPHIRE, new HowlingZephyr());
        FIGURES.put(CatastropheGem.TIME_QUARTZ, new EternalHourglass());
    }

    /** Whether this gem has a stand (all of them do now; a new gem might not at first). */
    public static boolean has(CatastropheGem gem) { return FIGURES.containsKey(gem); }

    /** How long a stand takes to rise, and to sink away, in ticks. */
    private static final float RISE_TICKS = 16, SINK_TICKS = 9;
    /** Where it floats, in the player's model space (+x their left, y down, +z behind them). */
    private static final float AT_X = -1.35f, AT_Y = -0.55f, AT_Z = 0.85f;
    /**
     * How it follows: springs pulling the point it floats from toward its holder's, and the way it faces toward theirs.
     * Rate in radians a tick, and damping (below 1 it swings a touch past before it settles).
     */
    private static final float FOLLOW_RATE = 0.6f, FOLLOW_DAMPING = 0.7f, TURN_RATE = 0.3f, TURN_DAMPING = 0.75f;
    /** It is never further behind than this (blocks, degrees); further than this and it was a teleport: it is just there. */
    private static final float MAX_LAG = 1.1f, MAX_TURN_LAG = 100, TELEPORT = 6;

    private static final class State {
        /** The stand being shown: kept a moment after the gem is put away, so it can sink away. */
        Figure figure;
        float presence;
        double lastFrame = Double.NaN, actionStart = -1e9;
        int action, actionTicks = 1;
        float abilityTime, ultimateTime;
        // Following: where the point it floats from is and how fast it moves, and the same for the way it faces.
        boolean placed;
        double x, y, z, vx, vy, vz;
        float yaw, yawSpeed;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    /** The server says a player's stand acts. */
    public static void act(int entity, int action, int ticks) {
        State state = state(entity, now(0));
        state.action = action;
        state.actionTicks = Math.max(1, ticks);
        state.actionStart = now(0);
    }

    /** What a player's gem is acting out just now (for its aura): how far into its ability or ultimate, and how long that is. */
    record Action(float ability, float ultimate, float ticks) {
        static final Action NONE = new Action(0, 0, 1);
    }

    static Action action(int entity, double now) {
        State state = STATES.get(entity);
        if (state == null) return Action.NONE;
        float progress = (float) ((now - state.actionStart) / state.actionTicks);
        if (progress < 0 || progress >= 1) return Action.NONE;
        return new Action(state.action == StandActionPayload.ABILITY ? progress : 0,
                state.action == StandActionPayload.ULTIMATE ? progress : 0, state.actionTicks);
    }

    /** For the screenshot harness: shows a stand acting without a server (action 0 stops it). */
    public static void preview(int entity, int action, int ticks) {
        act(entity, action, ticks);
    }

    private static double now(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() + (double) partial;
    }

    private static State state(int entity, double now) {
        State state = STATES.get(entity);
        if (state == null) {
            // Forget players not drawn for a while (gone, or from another world).
            STATES.values().removeIf(s -> Double.isNaN(s.lastFrame) ? Math.abs(now - s.actionStart) > 1200
                    : now - s.lastFrame > 1200 || s.lastFrame > now + 1);
            STATES.put(entity, state = new State());
        }
        return state;
    }

    private static Figure held(AbstractClientPlayer player) {
        // A worn Hypercrown holds the gems' power: a gem carried with it calls up nothing.
        if (com.hooman.hypercrown.ability.CrownHelper.sealsGems(player)) return null;
        return player.getOffhandItem().getItem() instanceof CatastropheGemItem gem && gem.isEnhanced() ? FIGURES.get(gem.gem()) : null;
    }

    /** Moves the point it floats from after its holder's feet, and the way it faces after where they look. */
    private static void follow(State s, Vec3 target, float yaw, float dt) {
        double dx = s.x - target.x, dy = s.y - target.y, dz = s.z - target.z;
        if (!s.placed || dt > 10 || dx * dx + dy * dy + dz * dz > TELEPORT * TELEPORT) {
            s.x = target.x;
            s.y = target.y;
            s.z = target.z;
            s.vx = s.vy = s.vz = 0;
            s.yaw = yaw;
            s.yawSpeed = 0;
            s.placed = true;
            return;
        }
        if (dt <= 0) return;
        int steps = Mth.ceil(dt / 0.5f);
        float h = dt / steps, pull = FOLLOW_RATE * FOLLOW_RATE, brake = 2 * FOLLOW_DAMPING * FOLLOW_RATE;
        float twist = TURN_RATE * TURN_RATE, twistBrake = 2 * TURN_DAMPING * TURN_RATE;
        for (int i = 0; i < steps; i++) {
            s.vx += (pull * (target.x - s.x) - brake * s.vx) * h;
            s.vy += (pull * (target.y - s.y) - brake * s.vy) * h;
            s.vz += (pull * (target.z - s.z) - brake * s.vz) * h;
            s.x += s.vx * h;
            s.y += s.vy * h;
            s.z += s.vz * h;
            s.yawSpeed += (twist * Mth.wrapDegrees(yaw - s.yaw) - twistBrake * s.yawSpeed) * h;
            s.yaw = Mth.wrapDegrees(s.yaw + s.yawSpeed * h);
        }
        dx = s.x - target.x;
        dy = s.y - target.y;
        dz = s.z - target.z;
        double lag = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (lag > MAX_LAG) { // fast flight, a long fall: it keeps up
            double k = MAX_LAG / lag;
            s.x = target.x + dx * k;
            s.y = target.y + dy * k;
            s.z = target.z + dz * k;
        }
        float behind = Mth.wrapDegrees(s.yaw - yaw);
        if (Math.abs(behind) > MAX_TURN_LAG) s.yaw = Mth.wrapDegrees(yaw + Math.copySign(MAX_TURN_LAG, behind));
    }

    /** The layer that draws a player's stand. */
    public static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        /** How big a stand is: a pixel of it is this many of the player's. */
        private static final float SCALE = 0.95f;
        /** How strong the halos are under a shader pack. */
        private static final float SHADER_HALO = 0.35f;

        public Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (!HypercrownClientConfig.get(HypercrownClientConfig.GEM_STANDS, false) || player.isInvisible() || player.isSpectator()) return;
            // A player drawn in a screen (the inventory) is drawn many times larger: no stand there, it wouldn't fit.
            if (pose.last().pose().getScale(new Vector3f()).x > 4) return;
            Figure held = held(player);
            if (held == null && !STATES.containsKey(player.getId())) return;
            double now = now(partialTick);
            State s = state(player.getId(), now);
            float dt = Double.isNaN(s.lastFrame) ? 0 : (float) Mth.clamp(now - s.lastFrame, 0, 1000);
            s.lastFrame = now;

            // Rising when the gem is taken up (again, for a different gem), sinking away when it is put down.
            if (held != null && held != s.figure) {
                s.figure = held;
                s.presence = 0;
            }
            s.presence = held != null ? Math.min(1, s.presence + dt / RISE_TICKS) : Math.max(0, s.presence - dt / SINK_TICKS);
            if (s.figure == null || s.presence <= 0) {
                s.figure = null;
                return;
            }

            // It turns after where its holder looks, not their body (which can be far off that while they stand still):
            // so it stays behind them as their camera sees them, never between.
            Vec3 feet = player.getPosition(partialTick);
            float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
            follow(s, feet, Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot), dt);

            float progress = (float) ((now - s.actionStart) / s.actionTicks);
            boolean acting = progress >= 0 && progress < 1;
            float ability = acting && s.action == StandActionPayload.ABILITY ? progress : 0;
            float ultimate = acting && s.action == StandActionPayload.ULTIMATE ? progress : 0;

            // From the world into the player's model space (what this pose is in): turned by their body, x and y
            // flipped, and scaled to their size.
            float toModel = (float) Math.toRadians(bodyYaw - 180), k = 1 / (0.9375f * player.getScale());
            Vector3f lag = new Vector3f((float) (s.x - feet.x), (float) (s.y - feet.y), (float) (s.z - feet.z)).rotateY(toModel).mul(-k, -k, k);
            float turned = Mth.wrapDegrees(s.yaw - bodyYaw);
            Vector3f pull = new Vector3f((float) s.vx, (float) s.vy, (float) s.vz).rotateY(toModel).mul(-k, -k, k)
                    .rotateY((float) Math.toRadians(-turned));
            // Each player's stand drifts out of step with the others'.
            float t = (float) ((now + Math.floorMod(player.getId() * 131, 997)) % 60000.0);
            Anim anim = new Anim(t, s.presence, ability, s.actionTicks, ultimate, s.actionTicks, s.abilityTime, s.ultimateTime,
                    -pull.z, pull.x, s.yawSpeed);
            s.abilityTime += anim.abilityPose() * dt;
            s.ultimateTime += anim.ultimatePose() * dt;

            float formed = Voxels.easeOut(s.presence), size = SCALE / 16f * Voxels.easeOutBack(s.presence);
            if (size < 1e-4f) return;
            pose.pushPose();
            // Model space: y down from the shoulders, the face toward -z, +x the player's left. Where it would be if it
            // kept up, moved by how far behind it is, and turned about the player by how far its facing lags theirs.
            pose.translate(lag.x, lag.y, lag.z);
            pose.mulPose(Axis.YP.rotationDegrees(turned));
            // It looms behind the right shoulder, out to the side so it can be seen from the front as well as behind;
            // rising into place, it comes up from below and turns as it forms.
            pose.translate(AT_X, AT_Y + (1 - formed) * 1.1f, AT_Z);
            pose.mulPose(Axis.YP.rotationDegrees((1 - formed) * 140));
            pose.scale(size, -size, size);
            // Figure space from here: pixels, y up, facing -z. It leans into the way it is being pulled.
            pose.translate(0, 4, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-Mth.clamp(anim.forward() * 45, -16, 16)));
            pose.mulPose(Axis.ZP.rotationDegrees(-Mth.clamp(anim.side() * 45, -16, 16)));
            pose.translate(0, -4, 0);

            // Its boxes are textured and lit as any entity is, so a shader pack lights and shadows them as it does the
            // player; then the light about its glowing parts, which only adds (and casts no shadow).
            Figure figure = s.figure;
            Voxels.Sink solid = new Voxels.Sink(buffers.getBuffer(RenderType.entityCutoutNoCull(Voxels.TEXTURE)), false);
            solid.glow = anim.glow();
            solid.packedLight = light;
            solid.materials = figure::material;
            figure.render(pose, solid, anim);
            if (!GemFxRenderer.shadowPass()) {
                Voxels.Sink glow = new Voxels.Sink(buffers.getBuffer(RenderType.lightning()), true);
                glow.glow = anim.glow();
                glow.alpha = 0.4f + 0.6f * s.presence;
                // A shader pack's bloom already spreads the light of bright boxes; full halos on top of that blaze.
                if (GemFxRenderer.shaderPackInUse()) glow.halo = SHADER_HALO;
                figure.render(pose, glow, anim);
            }
            pose.popPose();
        }
    }
}
