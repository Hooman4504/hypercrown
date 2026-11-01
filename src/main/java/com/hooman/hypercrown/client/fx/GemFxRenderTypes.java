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
    public static final RenderType RIFT = translucent("hypercrown_gem_rift", () -> GemFxShaders.rift);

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
