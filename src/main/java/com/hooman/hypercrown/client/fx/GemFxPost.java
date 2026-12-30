package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/**
 * Restrained screen-space accents (impact flash, heat shimmer, Time Quartz desaturation, Void Emerald lensing) applied once per frame after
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
    /** An impact frame is two very short beats, measured in real time so it reads the same at any frame rate. */
    private static final long IMPACT_MIN_GAP_NANOS = 1_000_000_000L;
    private static final double IMPACT_RANGE = 64;
    private static long impactStart = Long.MIN_VALUE / 2;
    private static Vec3 impactAt;
    private static float[] impactColor = Fx.WHITE;
    private static float impactX = 0.5f, impactY = 0.5f;

    /**
     * Overdrive's impact frames, which go on: each beat's length in milliseconds, whether it is a negative, and how it is
     * drawn (-1: not at all, a glimpse of the real picture; 0: as an ordinary one; 1: with lightning cracked across it;
     * 2: that, in the blow's colour).
     */
    private static final int[][] OVERDRIVEN = {{70, 0, 1}, {60, 1, 1}, {70, 0, 2}, {50, 1, 0}, {60, 1, 2}, {90, 0, -1}, {60, 1, 1}, {70, 0, 2}, {130, 0, -1}, {60, 0, 1}, {60, 1, 2}};
    private static final int[][] ORDINARY = {{55, 0, 0}, {55, 1, 0}};
    private static int[][] impactBeats = ORDINARY;

    private GemFxPost() {}

    static void accents(GemFxPainters.Accents accents) { current = accents; }

    /**
     * The whole screen becomes a stark ink drawing for an instant, then its negative, with speed lines running out from
     * the blow. Needs screen effects on and flashes not turned down; never fires more than once a second.
     */
    static void impactFrame(Vec3 at, float[] color) {
        impactFrames(at, at, color, ORDINARY);
    }

    /** As {@link #impactFrame}, but over the top, for those near any of a beam from {@code at} along {@code along}. */
    static void overdriven(Vec3 at, Vec3 along, float[] color) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        double length = Math.max(0.01, along.length());
        double s = Math.max(0, Math.min(length, mc.player.position().subtract(at).dot(along) / length));
        impactStart = Math.min(impactStart, System.nanoTime() - IMPACT_MIN_GAP_NANOS); // whatever came just before gives way to it
        impactFrames(at, at.add(along.scale(s / length)), color, OVERDRIVEN);
    }

    /** Which beat of the impact frames it is now, or null if they are over. */
    private static int[] beat(long since) {
        for (int[] beat : impactBeats) {
            since -= beat[0] * 1_000_000L;
            if (since < 0) return beat;
        }
        return null;
    }

    private static void impactFrames(Vec3 at, Vec3 nearest, float[] color, int[][] beats) {
        Minecraft mc = Minecraft.getInstance();
        if (!HypercrownClientConfig.get(HypercrownClientConfig.IMPACT_FRAMES, true)
                || !HypercrownClientConfig.get(HypercrownClientConfig.SCREEN_EFFECTS, true)
                || HypercrownClientConfig.get(HypercrownClientConfig.FLASH_INTENSITY, 1.0) < 0.5
                || mc.player == null || mc.player.position().distanceTo(nearest) > IMPACT_RANGE) return;
        long now = System.nanoTime();
        if (now - impactStart < IMPACT_MIN_GAP_NANOS) return;
        impactStart = now;
        impactBeats = beats;
        impactAt = at;
        impactColor = color;
        impactX = impactY = 0.5f;
    }

    /** Puts the speed lines' center on the blow, if it is on screen. */
    static void aimImpact(FxDraw d) {
        if (impactAt == null || beat(System.nanoTime() - impactStart) == null) return;
        float[] p = d.project(impactAt);
        if (p == null) return;
        impactX = Fx.clamp01(p[0]);
        impactY = Fx.clamp01(p[1]);
    }

    /** Resources reloaded: drop the chain; it is rebuilt on next use. */
    static void invalidate() {
        if (chain != null) {
            try { chain.close(); } catch (RuntimeException ignored) { }
        }
        chain = null;
        failed = false;
    }

    static void render(float deltaTicks) {
        // Whiteout's blizzard on the eyes is the move itself, not decoration: drawn whatever the visual settings say.
        float whiteout = WhiteoutClient.whiteness();
        GemFxPainters.Accents a = current;
        boolean accents = a != null && HypercrownClientConfig.get(HypercrownClientConfig.SCREEN_EFFECTS, true)
                && HypercrownClientConfig.get(HypercrownClientConfig.SHADER_EFFECTS, true);
        if (!accents) a = new GemFxPainters.Accents();
        if (failed || (!accents && whiteout < 0.003f)) return;
        float flash = Math.min(MAX_FLASH, a.flash) * (float) HypercrownClientConfig.get(HypercrownClientConfig.FLASH_INTENSITY, 1.0);
        float heat = Math.min(1f, a.heat);
        float desaturate = Math.min(0.8f, a.desaturate);
        float warp = Math.min(1f, a.warp);
        float tunnel = Math.min(1f, a.tunnel);
        long sinceImpact = System.nanoTime() - impactStart;
        int[] beat = accents ? beat(sinceImpact) : null;
        boolean impact = beat != null && beat[2] >= 0;
        boolean rippling = a.ripples[0][0] > 0.003f || a.ripples[1][0] > 0.003f;
        if (!impact && !rippling && flash < 0.003f && heat < 0.003f && desaturate < 0.003f && warp < 0.003f && tunnel < 0.003f && whiteout < 0.003f) return;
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
            chain.setUniform("Warp", warp);
            chain.setUniform("WarpX", a.warpX);
            chain.setUniform("WarpY", a.warpY);
            chain.setUniform("WarpWidth", a.warpWidth);
            chain.setUniform("WarpHeight", a.warpHeight);
            chain.setUniform("WarpRoll", a.warpRoll);
            chain.setUniform("Tunnel", tunnel);
            for (int i = 0; i < 2; i++) {
                String name = i == 0 ? "RippleA" : "RippleB";
                float[] ripple = a.ripples[i];
                chain.setUniform(name, ripple[0]);
                chain.setUniform(name + "X", ripple[1]);
                chain.setUniform(name + "Y", ripple[2]);
                chain.setUniform(name + "Radius", ripple[3]);
                chain.setUniform(name + "Width", ripple[4]);
                chain.setUniform(name + "Pinch", ripple[5]);
            }
            chain.setUniform("Whiteout", whiteout);
            chain.setUniform("WhiteoutTime", (float) ((System.nanoTime() / 1e9) % 1000.0));
            chain.setUniform("Impact", impact ? 1f : 0f);
            chain.setUniform("ImpactInvert", impact ? beat[1] : 0f);
            chain.setUniform("ImpactStyle", impact ? beat[2] : 0f);
            chain.setUniform("ImpactSeed", (float) (sinceImpact / 1_000_000L / 45 % 64));
            chain.setUniform("ImpactX", impactX);
            chain.setUniform("ImpactY", impactY);
            chain.setUniform("ImpactR", impactColor[0]);
            chain.setUniform("ImpactG", impactColor[1]);
            chain.setUniform("ImpactB", impactColor[2]);
            // Its passes draw a full-screen quad; with depth writes left on (Sodium leaves them on here, vanilla doesn't) that
            // quad's flat depth would overwrite the world's, and nothing drawn after (Whiteout's players) could be placed in it.
            com.mojang.blaze3d.systems.RenderSystem.depthMask(false);
            try {
                chain.process(deltaTicks);
            } finally {
                com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
            }
        } catch (Exception e) {
            failed = true;
            HypercrownMod.LOGGER.warn("Hypercrown gem screen effects are disabled for this session: {}", e.toString());
        } finally {
            mc.getMainRenderTarget().bindWrite(false);
        }
    }
}
