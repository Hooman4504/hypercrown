package com.hooman.hypercrown.client.fx;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/**
 * Render types for gem effects. All use the custom core shaders, no culling, depth testing against the world but no
 * depth writes (so effects never hide each other or terrain behind them), and the particles target, so they compose
 * correctly with Fabulous graphics. Glow families blend additively; smoke uses normal alpha blending.
 */
public final class GemFxRenderTypes extends RenderType {
    private static final int BUFFER = 1 << 18;

    public static final RenderType BAND = additive("hypercrown_gem_band", () -> GemFxShaders.band);
    public static final RenderType ARC = additive("hypercrown_gem_arc", () -> GemFxShaders.arc);
    public static final RenderType DISC = additive("hypercrown_gem_disc", () -> GemFxShaders.disc);
    public static final RenderType SMOKE = translucent("hypercrown_gem_smoke", () -> GemFxShaders.smoke);
    /**
     * Ice: faceted shards with a normal per facet, alpha-blended and sorted back to front, reading the world behind them
     * (copied just before they are drawn) to bend it ({@link IceFx}).
     */
    public static final RenderType ICE = create("hypercrown_gem_ice", DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, VertexFormat.Mode.QUADS, BUFFER, false, true,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> GemFxShaders.ice))
                    .setTexturingState(new TexturingStateShard("hypercrown_ice_scene", IceFx::setupShader, () -> {}))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOutputState(PARTICLES_TARGET)
                    .createCompositeState(false));
    /**
     * Ice held in first person ({@link IceWeapons}): the same, but drawn with the hand, after the world is finished (the
     * world copied just before it), straight into the main picture.
     */
    public static final RenderType ICE_HAND = create("hypercrown_gem_ice_hand", DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, VertexFormat.Mode.QUADS, 1 << 16, false, true,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> GemFxShaders.ice))
                    .setTexturingState(new TexturingStateShard("hypercrown_ice_hand_scene", IceFx::setupHandShader, () -> {}))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOutputState(MAIN_TARGET)
                    .createCompositeState(false));
    /**
     * A held weapon's ice, its depth only, drawn before its ice ({@link IceWeapons}): so of its own facets only the nearest
     * shows (a shard through the head goes into it instead of showing over it), and effects behind it are hidden by it.
     */
    public static final RenderType ICE_DEPTH = iceDepth("hypercrown_gem_ice_depth", PARTICLES_TARGET);
    public static final RenderType ICE_HAND_DEPTH = iceDepth("hypercrown_gem_ice_hand_depth", MAIN_TARGET);

    private static RenderType iceDepth(String name, OutputStateShard target) {
        return create(name, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, VertexFormat.Mode.QUADS, 1 << 16, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> GemFxShaders.ice))
                        .setTexturingState(new TexturingStateShard(name + "_setup", IceFx::setupShader, () -> {}))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(DEPTH_WRITE)
                        .setLightmapState(NO_LIGHTMAP)
                        .setOutputState(target)
                        .createCompositeState(false));
    }

    public static final RenderType RIFT = translucent("hypercrown_gem_rift", () -> GemFxShaders.rift);
    /** Gem auras' light, and their smoke, shadow and snow (one shader; which a quad is, it says itself). */
    public static final RenderType AURA_LIGHT = additive("hypercrown_gem_aura_light", () -> GemFxShaders.aura);
    public static final RenderType AURA_SHADE = translucent("hypercrown_gem_aura_shade", () -> GemFxShaders.aura);
    /** Aura light on a player drawn in a screen: added to the screen at once, not composed with a world. */
    public static final RenderType AURA_GUI = create("hypercrown_gem_aura_gui", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1 << 16, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> GemFxShaders.auraGui))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .setLightmapState(NO_LIGHTMAP)
                    .createCompositeState(false));
    /**
     * Light on a gun in your hands (its charge and muzzle flash): added like lightning, but it writes no depth, so the gun
     * behind it still draws instead of leaving a hole through to the world.
     */
    public static final RenderType GUN_GLOW = create("hypercrown_gun_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 16, false, true,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));
    /** The Hypercrown's title sequence: a full-screen shader, its light added over the screen. */
    public static final RenderType INTRO = create("hypercrown_crown_intro", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> GemFxShaders.intro))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .setLightmapState(NO_LIGHTMAP)
                    .createCompositeState(false));
    /** Additive light for screens, without a shader of its own (vertex colours). */
    public static final RenderType GUI_GLOW = create("hypercrown_gui_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 14, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));
    /** Afterimages: a model drawn again as added light, with its own texture (one type for each, as vanilla's eyes). */
    private static final java.util.function.Function<net.minecraft.resources.ResourceLocation, RenderType> GHOST = net.minecraft.Util.memoize(texture ->
            create("hypercrown_gem_ghost", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1 << 16, false, false,
                    CompositeState.builder()
                            .setShaderState(new ShaderStateShard(() -> GemFxShaders.ghost))
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setCullState(CULL)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .setLightmapState(NO_LIGHTMAP)
                            .setOutputState(PARTICLES_TARGET)
                            .createCompositeState(false)));

    public static RenderType ghost(net.minecraft.resources.ResourceLocation texture) {
        return GHOST.apply(texture);
    }

    /**
     * Whiteout's players drawn again over a shader pack's finished image: their textures with the game's plain textured
     * shader (the one menus use, which no pack takes over), no lighting, fading as the storm's fog takes them, against the
     * world's depth. One type for each texture, as vanilla's entity types.
     */
    private static final java.util.function.Function<net.minecraft.resources.ResourceLocation, RenderType> REPAINT = net.minecraft.Util.memoize(texture ->
            create("hypercrown_whiteout_repaint", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1 << 16, true, false,
                    CompositeState.builder()
                            .setShaderState(new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader))
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_DEPTH_WRITE)
                            .setLightmapState(NO_LIGHTMAP)
                            .createCompositeState(false)));

    public static RenderType repaint(net.minecraft.resources.ResourceLocation texture) {
        return REPAINT.apply(texture);
    }

    /** For the pass after the hand: the world's depth is gone by then and the particles target has been composed. */
    public static final RenderType ARC_OVER = create("hypercrown_gem_arc_over", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, BUFFER, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> GemFxShaders.arc))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .setLightmapState(NO_LIGHTMAP)
                    .createCompositeState(false));

    private static RenderType translucent(String name, java.util.function.Supplier<net.minecraft.client.renderer.ShaderInstance> shader) {
        return create(name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, BUFFER, false, true,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(shader))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .setLightmapState(NO_LIGHTMAP)
                        .setOutputState(PARTICLES_TARGET)
                        .createCompositeState(false));
    }

    private static RenderType additive(String name, java.util.function.Supplier<net.minecraft.client.renderer.ShaderInstance> shader) {
        return create(name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, BUFFER, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(shader))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .setLightmapState(NO_LIGHTMAP)
                        .setOutputState(PARTICLES_TARGET)
                        .createCompositeState(false));
    }

    private GemFxRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling,
                             boolean sort, Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear); // never instantiated: holder for the types
    }
}
