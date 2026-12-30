package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownClientConfig;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import java.lang.reflect.Method;

/**
 * Draws active gem effects as world-space shader geometry right after particles (so they sit in the particles
 * target and compose with Fabulous graphics), or after the level when a shader pack is in use, then feeds any screen
 * accents to {@link GemFxPost}. A rendering error
 * disables gem visuals for the session with a single log line; it never touches gameplay and never falls back to
 * particles.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class GemFxRenderer {
    private static final double AURA_RANGE = 48;
    private static boolean disabledByError;
    private static boolean irisChecked;
    private static Object irisApi;
    private static Method irisPackInUse, irisShadowPass;
    /** The view of the frame's world, kept for the pass after the hand and for HUD marks on things in the world. */
    private static final Matrix4f FRAME_PROJECTION = new Matrix4f(), FRAME_MODEL_VIEW = new Matrix4f();
    private static float framePartial;
    /** For the screenshot tool only ({@code -PuiShotsOnly=bowpack}): everything drawn as it is under a shader pack, without one. */
    public static boolean pretendShaderPack;
    /** Whether this frame's world has started (so the solid blocks' stage doesn't start it twice). */
    private static boolean worldStarted;

    private GemFxRenderer() {}

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        // The world's turn to be drawn starts (the sky's stage, or the solid blocks' if a shader pack's pipeline skips that).
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            IceWeapons.worldStarts();
            worldStarted = true;
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS && !worldStarted) {
            IceWeapons.worldStarts();
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) worldStarted = false;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            IceWeapons.worldDone();
            FRAME_PROJECTION.set(event.getProjectionMatrix());
            FRAME_MODEL_VIEW.set(event.getModelViewMatrix());
            framePartial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            if (shaderPackInUse()) paintOverFinishedImage(event);
            GemFxPost.render(event.getPartialTick().getGameTimeDeltaTicks());
            WhiteoutClient.repaintPlayers(event, shaderPackInUse());
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES && !shaderPackInUse()) paint(event);
    }

    /**
     * The hand is drawn after the level with the depth cleared, so nothing from the level can cross in front of a held
     * weapon. The GUI's turn comes after the hand, so what has to is drawn there, in the frame's own view.
     */
    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (!disabledByError) IceWeapons.paintHand(event.getGuiGraphics());
        if (mc.level == null || mc.player == null || disabledByError || !GemFxShaders.ready() || !mc.options.getCameraType().isFirstPerson()
                || !HypercrownClientConfig.get(HypercrownClientConfig.SHADER_EFFECTS, true)) return;
        if (!WeaponFxPainters.drawsOverHand(mc.player, framePartial)) return;
        event.getGuiGraphics().flush();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        modelView.mul(FRAME_MODEL_VIEW);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(FRAME_PROJECTION, VertexSorting.DISTANCE_TO_ORIGIN);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        try {
            WeaponFxPainters.overHand(draw(buffers, mc.gameRenderer.getMainCamera(), mc.level.getGameTime() + framePartial, FRAME_PROJECTION, FRAME_MODEL_VIEW), mc.player, framePartial);
            buffers.endBatch(GemFxRenderTypes.ARC_OVER);
        } catch (RuntimeException e) {
            disabledByError = true;
            HypercrownMod.LOGGER.error("Hypercrown gem visuals failed and are disabled for this session; gameplay is unaffected.", e);
            try { buffers.endBatch(); } catch (RuntimeException ignored) { }
        } finally {
            RenderSystem.restoreProjectionMatrix();
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /** Whether gem effects are being drawn (they are on, their shaders loaded, and nothing has gone wrong drawing them). */
    public static boolean drawing() {
        return !disabledByError && GemFxShaders.ready() && HypercrownClientConfig.get(HypercrownClientConfig.SHADER_EFFECTS, true);
    }

    /** Where a world point lands on the screen this frame (0..1, origin top left), or null if it is behind the camera. */
    public static float[] toScreen(Vec3 point) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        org.joml.Vector4f clip = new Matrix4f(FRAME_PROJECTION).mul(FRAME_MODEL_VIEW)
                .transform(new org.joml.Vector4f((float) (point.x - eye.x), (float) (point.y - eye.y), (float) (point.z - eye.z), 1f));
        if (clip.w < 0.05f) return null;
        return new float[]{clip.x / clip.w * 0.5f + 0.5f, 0.5f - clip.y / clip.w * 0.5f};
    }

    /**
     * The effect pass's own buffers: one for each of its kinds of geometry, so each kind is drawn once, in the order the pass
     * ends them (smoke, ice, then the glows), however the effects interleave them. With the game's shared buffer, every
     * change of kind drew what came before at once: many small draws, ice drawn before the world behind it was copied (so
     * without it), and each part of the ice sorted on its own.
     */
    private static MultiBufferSource.BufferSource fxBuffers;

    private static MultiBufferSource.BufferSource fxBuffers() {
        if (fxBuffers == null) {
            java.util.SequencedMap<net.minecraft.client.renderer.RenderType, com.mojang.blaze3d.vertex.ByteBufferBuilder> own =
                    new it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap<>();
            for (net.minecraft.client.renderer.RenderType type : java.util.List.of(GemFxRenderTypes.ICE_DEPTH, GemFxRenderTypes.SMOKE,
                    GemFxRenderTypes.ICE, GemFxRenderTypes.RIFT, GemFxRenderTypes.DISC, GemFxRenderTypes.BAND, GemFxRenderTypes.ARC,
                    GemFxRenderTypes.AURA_SHADE, GemFxRenderTypes.AURA_LIGHT))
                own.put(type, new com.mojang.blaze3d.vertex.ByteBufferBuilder(type.bufferSize()));
            fxBuffers = MultiBufferSource.immediateWithBuffers(own, new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 18));
        }
        return fxBuffers;
    }

    private static FxDraw draw(MultiBufferSource buffers, Camera camera, float time, Matrix4f projection, Matrix4f modelView) {
        float detail = switch (HypercrownClientConfig.quality()) {
            case LOW -> 0.45f;
            case MEDIUM -> 0.7f;
            case HIGH -> 1.0f;
        };
        float brightness = (float) HypercrownClientConfig.get(HypercrownClientConfig.EFFECT_BRIGHTNESS, 1.0);
        float flash = (float) HypercrownClientConfig.get(HypercrownClientConfig.FLASH_INTENSITY, 1.0);
        return new FxDraw(buffers, camera, detail, brightness, flash, time, new Matrix4f(projection).mul(modelView));
    }

    /**
     * A shader pack builds its image from its own buffers after the level is drawn, so anything drawn with our shaders
     * during the level is painted over. Once the pack is done, its image is in the main target (with the world's depth,
     * which it shares), so the effects go on top of that. The model view has been reset by then and has to be restored.
     */
    private static void paintOverFinishedImage(RenderLevelStageEvent event) {
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(event.getProjectionMatrix(), VertexSorting.DISTANCE_TO_ORIGIN);
        try {
            paint(event);
        } finally {
            RenderSystem.restoreProjectionMatrix();
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /** Whether a shader pack is drawing the world (Iris is optional and has no compile dependency here, so its API is looked up once by name). */
    public static boolean shaderPackInUse() {
        if (pretendShaderPack) return true;
        reachIris();
        if (irisPackInUse == null) return false;
        try {
            return (boolean) irisPackInUse.invoke(irisApi);
        } catch (ReflectiveOperationException e) {
            irisPackInUse = null;
            return false;
        }
    }

    /** Whether a shader pack is drawing its shadows just now (what is drawn then only casts a shadow). */
    public static boolean shadowPass() {
        reachIris();
        if (irisShadowPass == null) return false;
        try {
            return (boolean) irisShadowPass.invoke(irisApi);
        } catch (ReflectiveOperationException e) {
            irisShadowPass = null;
            return false;
        }
    }

    private static void reachIris() {
        if (irisChecked) return;
        irisChecked = true;
        if (!ModList.get().isLoaded("iris")) return;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            irisApi = api.getMethod("getInstance").invoke(null);
            irisPackInUse = api.getMethod("isShaderPackInUse");
            irisShadowPass = api.getMethod("isRenderingShadowPass");
        } catch (ReflectiveOperationException | LinkageError e) {
            HypercrownMod.LOGGER.warn("Could not reach the Iris API; gem visuals may be hidden by shader packs. {}", e.toString());
        }
    }

    /**
     * Numbers for the screenshot tool's runs only (-Dhypercrown.uiShots): every 20 frames with ice in them, the effect
     * pass's CPU time (building and handing over its geometry) and how many ice facets it drew, written to the log.
     */
    private static final boolean STATS = System.getProperty("hypercrown.uiShots") != null;
    static int iceFacets;
    static long keptNanos, statKept;
    private static long built, iceDraw, statBuild, statIce, statSort;
    private static long statNanos, statFacets;
    private static int statFrames, statMaxFacets;

    private static void stats(long nanos) {
        statNanos += nanos;
        statBuild += built - (System.nanoTime() - nanos);
        statIce += iceDraw;
        statSort += IceBatch.sortNanos;
        statKept += keptNanos;
        keptNanos = 0;
        IceBatch.sortNanos = 0;
        statFacets += iceFacets;
        statMaxFacets = Math.max(statMaxFacets, iceFacets);
        if (++statFrames < 20) return;
        if (statFacets > 0)
            HypercrownMod.LOGGER.info("[fx stats] effect pass {} ms a frame (building {}, drawing the ice {}, of which sorting {}; kept ice copied {}), ice facets {} a frame (most {}), {} fps",
                    String.format(java.util.Locale.ROOT, "%.3f", statNanos / 1e6 / statFrames), String.format(java.util.Locale.ROOT, "%.3f", statBuild / 1e6 / statFrames),
                    String.format(java.util.Locale.ROOT, "%.3f", statIce / 1e6 / statFrames),
                    String.format(java.util.Locale.ROOT, "%.3f", statSort / 1e6 / statFrames),
                    String.format(java.util.Locale.ROOT, "%.3f", statKept / 1e6 / statFrames), statFacets / statFrames, statMaxFacets, Minecraft.getInstance().getFps());
        statNanos = statFacets = statBuild = statIce = statSort = statKept = 0;
        statFrames = statMaxFacets = 0;
    }

    private static void paint(RenderLevelStageEvent event) {
        long started = System.nanoTime();
        iceFacets = 0;
        IceBatch.discard();
        built = started;
        iceDraw = 0;
        GemFxPainters.Accents accents = new GemFxPainters.Accents();
        GemFxPost.accents(accents);
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || disabledByError || !GemFxShaders.ready()
                || !HypercrownClientConfig.get(HypercrownClientConfig.SHADER_EFFECTS, true)) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long now = level.getGameTime();
        Camera camera = event.getCamera();
        MultiBufferSource.BufferSource buffers = fxBuffers();
        FxDraw draw = draw(buffers, camera, now + partial, event.getProjectionMatrix(), event.getModelViewMatrix());
        net.minecraft.client.renderer.culling.Frustum frustum = new net.minecraft.client.renderer.culling.Frustum(event.getModelViewMatrix(), event.getProjectionMatrix());
        frustum.prepare(camera.getPosition().x, camera.getPosition().y, camera.getPosition().z);
        draw.cull(frustum);
        Vec3 eye = camera.getPosition();
        IceFx.frame(level, camera, partial);
        try {
            IceWeapons.paintHeldDepth(buffers);
            for (FxEffect effect : GemFxClient.effects()) {
                Vec3 pos = effect.position(now, partial);
                double reach = Math.max(effect.radius, effect.aux.length()) + 220;
                if (pos.distanceToSqr(eye) > reach * reach) continue;
                GemFxPainters.paint(draw, effect, now, partial, accents);
            }
            heldGemAuras(draw, level, camera, partial);
            GuideFxPainters.mark(draw, partial);
            CrownFxPainters.auras(draw, level, camera, partial);
            PocketFxPainters.scenery(draw, level, camera, accents);
            RelicFxPainters.fallenStars(draw, level, camera, partial);
            StarWheelFx.paint(draw, level, camera, partial);
            WeaponFxPainters.heldEffects(draw, level, camera, partial, accents);
            WeaponFxPainters.missileThrust(draw, camera, partial);
            GemFxPost.aimImpact(draw);
            IceFx.paintDemo(draw);
            IceWeapons.paintHeld(buffers, draw);
            built = System.nanoTime();
            // Holes into the End first, then smoke, so additive glow reads on top of both.
            buffers.endBatch(net.minecraft.client.renderer.RenderType.endPortal());
            buffers.endBatch(GemFxRenderTypes.SMOKE);
            // Ice after smoke and before the glows (so frost light reads on top of it), with the world behind it copied first.
            if (IceFx.used()) {
                IceFx.copyScene();
                long t = System.nanoTime();
                IceBatch.draw();
                buffers.endBatch(GemFxRenderTypes.ICE);
                iceDraw = System.nanoTime() - t;
            }
            buffers.endBatch(GemFxRenderTypes.RIFT);
            buffers.endBatch(GemFxRenderTypes.DISC);
            buffers.endBatch(GemFxRenderTypes.BAND);
            buffers.endBatch(GemFxRenderTypes.ARC);
            // The auras' light, laid out as their holders were drawn.
            if (GemFxShaders.auraReady()) AuraLight.paint(buffers);
            buffers.endBatch(); // whatever real block models the effects drew (swallowed debris)
        } catch (RuntimeException e) {
            disabledByError = true;
            HypercrownMod.LOGGER.error("Hypercrown gem visuals failed and are disabled for this session; gameplay is unaffected.", e);
            try { buffers.endBatch(); } catch (RuntimeException ignored) { }
        }
        GemFxPost.accents(accents);
        if (STATS) stats(System.nanoTime() - started);
    }

    private static void heldGemAuras(FxDraw draw, ClientLevel level, Camera camera, float partial) {
        Vec3 eye = camera.getPosition();
        for (Player player : level.players()) {
            if (player.position().distanceToSqr(eye) > AURA_RANGE * AURA_RANGE) continue;
            if (player == camera.getEntity() && !camera.isDetached()) continue; // not in your own first-person view
            // A glow on each gem held, in the hand that holds it.
            for (HumanoidArm arm : HumanoidArm.values()) {
                ItemStack stack = player.getItemInHand(HeldGems.hand(player, arm));
                if (!(stack.getItem() instanceof CatastropheGemItem gem)) continue;
                Vec3 hand = HeldGems.at(player, arm, level.getGameTime() + (double) partial);
                if (hand == null) hand = roughHand(player, arm, partial); // not drawn this frame (or drawn by another mod)
                GemFxPainters.heldAura(draw, hand, gem.gem(), gem.isEnhanced(), draw.time);
            }
        }
    }

    /** About where a hand at a player's side is, from their body alone. */
    private static Vec3 roughHand(Player player, HumanoidArm arm, float partial) {
        float body = (float) Math.toRadians(player.yBodyRotO + (player.yBodyRot - player.yBodyRotO) * partial);
        double out = arm == HumanoidArm.RIGHT ? 0.4 : -0.4;
        Vec3 base = player.getPosition(partial).add(0, player.getBbHeight() * 0.45, 0);
        return base.add(-Math.cos(body) * out, 0, -Math.sin(body) * out).add(-Math.sin(body) * 0.25, 0, Math.cos(body) * 0.25);
    }
}
