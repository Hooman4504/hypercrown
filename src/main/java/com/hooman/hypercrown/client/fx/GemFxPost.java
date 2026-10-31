package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;

/**
 * Restrained screen-space accents (impact flash, heat shimmer, Time Quartz desaturation) applied once per frame after
 * the level and before the hand and HUD, so the HUD is never tinted. It runs only while an accent is active, is
 * capped well below full-screen white, and respects the client's flash and screen-effect settings. If the post chain
 * fails to load it is disabled for the session; world-space gem effects keep working.
 */
final class GemFxPost {
    private static final ResourceLocation CHAIN = HypercrownMod.id("shaders/post/gem_accent.json");
    private static final float MAX_FLASH = 0.6f;
    private static PostChain chain;
    private static boolean failed;
    private static int width, height;
    private static GemFxPainters.Accents current = new GemFxPainters.Accents();

    private GemFxPost() {}

    static void accents(GemFxPainters.Accents accents) { current = accents; }

    /** Resources reloaded: drop the chain; it is rebuilt on next use. */
    static void invalidate() {
        if (chain != null) {
            try { chain.close(); } catch (RuntimeException ignored) { }
        }
        chain = null;
        failed = false;
    }

    static void render(float deltaTicks) {
        GemFxPainters.Accents a = current;
        if (a == null || failed || !HypercrownClientConfig.get(HypercrownClientConfig.SCREEN_EFFECTS, true)
                || !HypercrownClientConfig.get(HypercrownClientConfig.SHADER_EFFECTS, true)) return;
        float flash = Math.min(MAX_FLASH, a.flash) * (float) HypercrownClientConfig.get(HypercrownClientConfig.FLASH_INTENSITY, 1.0);
        float heat = Math.min(1f, a.heat);
        float desaturate = Math.min(0.8f, a.desaturate);
        if (flash < 0.003f && heat < 0.003f && desaturate < 0.003f) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (chain == null) {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), mc.getMainRenderTarget(), CHAIN);
                width = height = -1;
            }
            int w = mc.getWindow().getWidth(), h = mc.getWindow().getHeight();
            if (w != width || h != height) {
                chain.resize(w, h);
                width = w; height = h;
            }
            chain.setUniform("Flash", flash);
            chain.setUniform("FlashR", a.flashColor[0]);
            chain.setUniform("FlashG", a.flashColor[1]);
            chain.setUniform("FlashB", a.flashColor[2]);
            chain.setUniform("Heat", heat);
            chain.setUniform("Desaturate", desaturate);
            chain.process(deltaTicks);
        } catch (Exception e) {
            failed = true;
            HypercrownMod.LOGGER.warn("Hypercrown gem screen effects are disabled for this session: {}", e.toString());
        } finally {
            mc.getMainRenderTarget().bindWrite(false);
        }
    }
}
