package com.hooman.hypercrown.client.trim;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.client.fx.GemFxRenderer;
import com.hooman.hypercrown.config.HypercrownClientConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

/**
 * The bloom around neon trims. While the level's entities are drawn, each glowing trim is drawn a second time into a
 * buffer of its own ({@link #buffer}); once the level is done, that buffer is drawn alone into an off-screen target
 * (behind whatever hides it, using the level's depth), blurred across and down, and added onto the screen.
 * <p>
 * Off while an Iris shader pack is in use (the trims still glow at full brightness), with {@code trimBloom} off in the
 * client config, or for the session if the effect fails to load. Trims drawn outside the level (the inventory's player)
 * get no bloom.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class TrimBloom extends RenderType {
    private static final ResourceLocation CHAIN = HypercrownMod.id("shaders/post/trim_bloom.json");
    private static PostChain chain;
    private static RenderTarget target;
    private static boolean failed, collecting, ready, anything;
    private static int width, height;
    private static final Matrix4f modelView = new Matrix4f(), projection = new Matrix4f();
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 18));

    private static final OutputStateShard OUTPUT = new OutputStateShard("hypercrown_trim_bloom",
            () -> { if (target != null) target.bindWrite(false); },
            () -> Minecraft.getInstance().getMainRenderTarget().bindWrite(false));

    /** The armor trims' atlas (named here rather than taken from {@code Sheets}, which must not be loaded this early). */
    private static final ResourceLocation TRIM_ATLAS = ResourceLocation.withDefaultNamespace("textures/atlas/armor_trims.png");

    /** Light added by its own opacity, so the trim texture's clear parts add nothing. */
    private static final TransparencyStateShard GLOW_BLEND = new TransparencyStateShard("hypercrown_trim_glow_blend", () -> {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
    }, () -> {
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    });

    /**
     * Armor is drawn pulled a hair toward the camera (vanilla's view offset), and our trims a few depth steps more. The trim
     * is the armor's own surface drawn again; vanilla counts on both landing on exactly the same depths, but with Sodium the
     * armor goes through Sodium's own model code and a trim we draw through vanilla's, and they differ in the last bits:
     * without a nudge the trim z-fights with the armor under it, flickering in patches as the wearer moves. Together with
     * the push off the surface ({@link TrimGlowRender}), this covers both near (the push) and far (the depth steps). Only
     * constant steps: a slope-scaled offset would throw faces seen edge-on far forward, through the armor.
     */
    private static LayeringStateShard nudged(String name, float units) {
        return new LayeringStateShard(name, () -> {
            VIEW_OFFSET_Z_LAYERING.setupRenderState();
            RenderSystem.polygonOffset(0f, -units);
            RenderSystem.enablePolygonOffset();
        }, () -> {
            RenderSystem.polygonOffset(0f, 0f);
            RenderSystem.disablePolygonOffset();
            VIEW_OFFSET_Z_LAYERING.clearRenderState();
        });
    }

    private static final LayeringStateShard TRIM_LAYERING = nudged("hypercrown_trim_layering", 4f);
    private static final LayeringStateShard GLOW_LAYERING = nudged("hypercrown_trim_glow_layering", 8f);

    private static RenderType trimType;

    /**
     * What a glowing or Prismatic trim is drawn with: vanilla's armor trim type (lit, opaque, both sides), nudged toward the
     * camera. Always tested less-or-equal, also for a decal pattern (vanilla tests those equal, which a nudge would fail).
     */
    static RenderType trimType() {
        if (trimType == null) trimType = create("hypercrown_trim", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536,
                true, false, CompositeState.builder()
                        .setShaderState(RENDERTYPE_ARMOR_CUTOUT_NO_CULL_SHADER)
                        .setTextureState(new TextureStateShard(TRIM_ATLAS, false, false))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setLightmapState(LIGHTMAP)
                        .setOverlayState(OVERLAY)
                        .setLayeringState(TRIM_LAYERING)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .createCompositeState(true));
        return trimType;
    }

    private static RenderType type;

    /** Drawn as light (no shading), tested against the level's depth but leaving it alone. Made on first use. */
    private static RenderType type() {
        if (type == null) type = create("hypercrown_trim_bloom", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1 << 16,
                false, false, CompositeState.builder()
                        .setShaderState(RENDERTYPE_EYES_SHADER)
                        .setTextureState(new TextureStateShard(TRIM_ATLAS, false, false))
                        .setTransparencyState(GLOW_BLEND)
                        .setCullState(CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setLayeringState(GLOW_LAYERING)
                        .setOutputState(OUTPUT)
                        .createCompositeState(false));
        return type;
    }

    private TrimBloom() {
        super("hypercrown_unused", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, false, () -> {}, () -> {});
    }

    /** Whether trims drawn now should also go into the bloom: only while the level's entities are drawn. */
    static boolean collecting() { return collecting; }

    /** Where a trim's glow is drawn. */
    static VertexConsumer buffer() {
        anything = true;
        return BUFFERS.getBuffer(type());
    }

    private static boolean enabled() {
        return !failed && HypercrownClientConfig.get(HypercrownClientConfig.TRIM_BLOOM, true) && !GemFxRenderer.shaderPackInUse();
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            collecting = enabled() && ensureChain();
            ready = anything = false;
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            if (collecting) {
                // The matrices the entities were drawn with: the glow is drawn later with the same ones.
                modelView.set(RenderSystem.getModelViewMatrix());
                projection.set(RenderSystem.getProjectionMatrix());
                ready = true;
            }
            collecting = false;
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            boolean draw = ready && anything;
            ready = false;
            if (draw) compose(event.getPartialTick().getGameTimeDeltaPartialTick(false));
            else BUFFERS.endBatch(); // nothing should be there, but never let it pile up
        }
    }

    private static void compose(float partialTick) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (!ensureChain()) {
            BUFFERS.endBatch();
            return;
        }
        target.setClearColor(0, 0, 0, 0);
        target.clear(Minecraft.ON_OSX);
        // The level's depth, so the glow stays behind whatever hides the trim. The depth formats must match to copy.
        if (main.isStencilEnabled() && !target.isStencilEnabled()) target.enableStencil();
        target.copyDepthFrom(main);
        target.bindWrite(false);
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(modelView);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        // The glow is light, not lit surface: no fog over it (at this point the fog may be set for the sky or clouds).
        float fogStart = RenderSystem.getShaderFogStart();
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        BUFFERS.endBatch();
        RenderSystem.setShaderFogStart(fogStart);
        RenderSystem.restoreProjectionMatrix();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();

        chain.process(partialTick);
        main.bindWrite(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        target.blitToScreen(main.width, main.height, false);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        main.bindWrite(true);
    }

    private static boolean ensureChain() {
        if (failed) return false;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        try {
            if (chain == null) {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, CHAIN);
                width = height = -1;
            }
            if (width != main.width || height != main.height) {
                width = main.width;
                height = main.height;
                chain.resize(width, height);
                target = chain.getTempTarget("final");
            }
            return target != null;
        } catch (Exception e) {
            failed = true;
            HypercrownMod.LOGGER.error("Couldn't set up the glow around neon trims; they'll glow without it", e);
            if (chain != null) chain.close();
            chain = null;
            target = null;
            return false;
        }
    }
}
