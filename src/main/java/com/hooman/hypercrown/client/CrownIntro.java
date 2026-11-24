package com.hooman.hypercrown.client;

import com.hooman.hypercrown.client.fx.GemFxRenderTypes;
import com.hooman.hypercrown.client.fx.GemFxShaders;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The Hypercrown's title sequence, played the first time a player puts one on (the server says when): the screen
 * flashes white and washes over with turning rainbow, which clears from the middle to leave a rim of colour, rays and
 * sparks, while HYPERCROWN drops in letter by letter, each with a chime, and the ten gems' shards circle it. A chord as
 * the title finishes, a ring rolling out, a line telling how to switch the crown's gems, and it all fades away. Only
 * for show; it waits for any open screen to close, and it can be replayed from the Crown Atelier.
 */
public final class CrownIntro {
    private CrownIntro() {}

    /** How long it lasts, and when it starts to fade, in seconds. */
    private static final float LENGTH = 5.0f, FADE = 3.9f;
    /** When the first letter drops in, the time between letters, and how long a letter takes to land. */
    private static final float FIRST_LETTER = 0.55f, LETTER_GAP = 0.085f, LETTER_TIME = 0.28f;
    /** Where the title stands, down the screen. */
    private static final float TITLE_Y = 0.42f;
    /** The scale the letters chime along. */
    private static final float[] SCALE = {0.5f, 0.56f, 0.63f, 0.75f, 0.84f, 1.0f, 1.12f, 1.26f, 1.5f, 1.68f};

    private static boolean pending;
    private static long startedAt = -1;
    private static int cuesPlayed;
    /** For a screenshot: the sequence held at this many seconds, or -1. */
    private static float heldAt = -1;

    /** Plays the sequence (as soon as no screen is open). */
    public static void play() {
        pending = true;
        startedAt = -1;
        heldAt = -1;
    }

    /** Holds the sequence at a moment, for screenshots (-1 lets it run). */
    public static void holdAt(float seconds) {
        pending = false;
        startedAt = System.currentTimeMillis();
        heldAt = seconds;
        cuesPlayed = Integer.MAX_VALUE; // no sounds for a still
    }

    public static boolean playing() {
        return pending || startedAt >= 0;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (pending && mc.screen == null && mc.player != null) {
            pending = false;
            startedAt = System.currentTimeMillis();
            cuesPlayed = 0;
        }
        if (startedAt < 0) return;
        float t = heldAt >= 0 ? heldAt : (System.currentTimeMillis() - startedAt) / 1000f;
        if (t >= LENGTH) {
            startedAt = -1;
            heldAt = -1;
            return;
        }
        cues(mc, t);
        float alpha = 1 - Mth.clamp((t - FADE) / (LENGTH - FADE), 0, 1);
        int w = g.guiWidth(), h = g.guiHeight();
        g.pose().pushPose();
        g.pose().translate(0, 0, 400); // above the rest of the HUD
        // HUD layers are only ever stacked in depth, but some mods slide the HUD's layers off toward the screen's edges
        // while they hide it (Diegesis does, sizing each layer by what it draws): the intro holds the middle regardless.
        Matrix4f layer = g.pose().last().pose();
        layer.m30(0).m31(0);
        backdrop(g, t, alpha, w, h);
        // The backdrop is drawn at once, by its own shader; the letters, shards and line would otherwise wait in the batch
        // until the whole HUD is drawn, under whatever state other mods' layers leave behind (a shader colour, depth
        // written over the screen), which can hide them while the backdrop still shows. So they start from a clean
        // slate and are drawn here, within this layer.
        g.flush();
        float[] shaderColor = RenderSystem.getShaderColor().clone();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        float titleY = h * TITLE_Y;
        shards(g, t, alpha, w / 2f, titleY, w);
        title(g, mc.font, t, alpha, w / 2f, titleY, w);
        g.flush();
        RenderSystem.setShaderColor(shaderColor[0], shaderColor[1], shaderColor[2], shaderColor[3]);
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ sound

    /** The sounds, each at its moment: a burst, a chime a letter, a chord, a shimmer as it goes. */
    private static void cues(Minecraft mc, float t) {
        String title = Component.translatable("intro.hypercrown.title").getString();
        int letters = title.length();
        // cue 0: the flash; 1..letters: a letter each; then the chord, then the shimmer
        while (cuesPlayed < letters + 3) {
            float at = cuesPlayed == 0 ? 0 : cuesPlayed <= letters ? FIRST_LETTER + LETTER_GAP * (cuesPlayed - 1) + 0.12f
                    : cuesPlayed == letters + 1 ? FIRST_LETTER + LETTER_GAP * letters + 0.18f : FADE - 0.2f;
            if (t < at) return;
            if (cuesPlayed == 0) {
                sound(mc, SoundEvents.BEACON_ACTIVATE, 1.5f, 1.0f);
                sound(mc, SoundEvents.TOTEM_USE, 1.6f, 0.35f);
                sound(mc, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8f, 1.0f);
            } else if (cuesPlayed <= letters) {
                int i = cuesPlayed - 1;
                if (!Character.isWhitespace(title.charAt(i))) {
                    float pitch = SCALE[i % SCALE.length] * 1.0f + 0.5f * (i / SCALE.length);
                    sound(mc, SoundEvents.NOTE_BLOCK_CHIME.value(), Math.min(2, pitch), 0.55f);
                    sound(mc, SoundEvents.AMETHYST_BLOCK_CHIME, Math.min(2, pitch * 1.5f), 0.6f);
                }
            } else if (cuesPlayed == letters + 1) {
                sound(mc, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0.75f);
                sound(mc, SoundEvents.NOTE_BLOCK_BELL.value(), 0.5f, 0.7f);
                sound(mc, SoundEvents.NOTE_BLOCK_BELL.value(), 0.75f, 0.6f);
            } else {
                sound(mc, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.3f, 0.6f);
                sound(mc, SoundEvents.BEACON_POWER_SELECT, 1.6f, 0.5f);
            }
            cuesPlayed++;
        }
    }

    private static void sound(Minecraft mc, SoundEvent sound, float pitch, float volume) {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ------------------------------------------------------------------ light

    /** The flash, the rainbow wash and its rim, rays, sparks and ring: one quad over the screen, by the intro shader. */
    private static void backdrop(GuiGraphics g, float t, float alpha, int w, int h) {
        if (!GemFxShaders.introReady() || !com.hooman.hypercrown.client.fx.GemFxRenderer.drawing()) {
            // Plainer without the shader: the flash, then a band of colour, fading.
            float flash = Mth.clamp(t / 0.06f, 0, 1) * (1 - Mth.clamp((t - 0.1f) / 0.75f, 0, 1));
            int hue = 0xFF000000 | Mth.hsvToRgb((t * 0.3f) % 1f, 0.8f, 1f);
            g.fill(0, 0, w, h, GuiShapes.fade(0xFFFFFFFF, flash * alpha));
            float band = Mth.clamp((t - 0.3f) * 3, 0, 1) * (1 - Mth.clamp((t - 1.4f) / 0.6f, 0, 1)) * alpha;
            g.fillGradient(0, 0, w, h, GuiShapes.fade(hue, 0.55f * band), GuiShapes.fade(0xFF8A5BEA, 0.4f * band));
            return;
        }
        g.flush();
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(GemFxRenderTypes.INTRO);
        float time = Math.round(t * 240) * 2f, aspect = Math.round((float) w / h * 100) * 2f;
        vc.addVertex(m, 0, 0, 0).setUv(time, aspect).setColor(TITLE_Y, 0, 0, alpha);
        vc.addVertex(m, 0, h, 0).setUv(time, aspect + 1).setColor(TITLE_Y, 0, 0, alpha);
        vc.addVertex(m, w, h, 0).setUv(time + 1, aspect + 1).setColor(TITLE_Y, 0, 0, alpha);
        vc.addVertex(m, w, 0, 0).setUv(time + 1, aspect).setColor(TITLE_Y, 0, 0, alpha);
        g.flush();
    }

    /** The ten gems' shards, circling the title on a tilted ring, flung outward as it ends. */
    private static void shards(GuiGraphics g, float t, float alpha, float cx, float cy, int w) {
        float gather = easeOut(Mth.clamp((t - 0.35f) / 0.9f, 0, 1));
        float burst = easeIn(Mth.clamp((t - (FADE - 0.25f)) / 1.1f, 0, 1));
        if (gather <= 0) return;
        CatastropheGem[] gems = CatastropheGem.values();
        float radius = w * (0.34f * gather + 0.5f * burst + (1 - gather) * 0.4f);
        for (int i = 0; i < gems.length; i++) {
            double a = t * 0.9 + Math.PI * 2 * i / gems.length;
            float x = cx + (float) Math.cos(a) * radius, y = cy + (float) Math.sin(a) * radius * 0.28f;
            // The far side of the ring is behind the title: smaller and dimmer.
            float near = 0.65f + 0.35f * (float) Math.sin(a);
            int color = 0xFF000000 | CrownGems.tint(gems[i]);
            float size = (3.2f + 2.2f * near) * (1 + burst);
            float k = alpha * gather * (1 - burst) * (0.45f + 0.55f * near);
            GuiShapes.glow(g, x, y, size * 3.2f, GuiShapes.fade(color, 0.5f * k), color & 0xFFFFFF);
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(45 + t * 120 + i * 36));
            g.pose().scale(size * 0.55f, size, 1);
            g.fill(-1, -1, 1, 1, GuiShapes.fade(color, k));
            g.fill(-1, -1, 0, 0, GuiShapes.fade(0xFFFFFFFF, 0.7f * k));
            g.pose().popPose();
        }
    }

    /** HYPERCROWN, each letter dropping in with its own chime and wave of colour, a line beneath, and the hint under it. */
    private static void title(GuiGraphics g, Font font, float t, float alpha, float cx, float cy, int w) {
        String text = Component.translatable("intro.hypercrown.title").getString();
        int textWidth = font.width(text);
        float scale = Math.min(6f, w * 0.6f / Math.max(1, textWidth));
        float x = cx - textWidth * scale / 2f;
        float hueOffset = t * 0.25f;
        for (int i = 0; i < text.length(); i++) {
            String letter = text.substring(i, i + 1);
            float land = Mth.clamp((t - FIRST_LETTER - LETTER_GAP * i) / LETTER_TIME, 0, 1);
            float letterW = font.width(letter);
            if (land > 0) {
                float k = easeOutBack(land);
                int color = 0xFF000000 | Mth.hsvToRgb((hueOffset + i * 0.075f) % 1f, 0.85f, 1f);
                float wave = Mth.sin(t * 3f + i * 0.65f) * 1.1f;
                float lx = x + (letterW / 2f) * scale, ly = cy + (wave - (1 - k) * 14) * scale * 0.5f;
                float s = scale * (1 + (1 - land) * 1.4f);
                float a = alpha * Mth.clamp(land * 1.6f, 0, 1);
                GuiShapes.glow(g, lx, ly, scale * 7f, GuiShapes.fade(color, 0.32f * a), color & 0xFFFFFF);
                g.pose().pushPose();
                g.pose().translate(lx, ly, 1);
                g.pose().scale(s, s, 1);
                // A dark edge first, so it reads over the bright wash.
                int edge = GuiShapes.fade(0xFF1A0F2E, 0.85f * a);
                g.drawString(font, letter, -letterW / 2f + 0.6f, -3.4f, edge, false);
                g.drawString(font, letter, -letterW / 2f, -4f, textColor(color, a), false);
                g.pose().popPose();
            }
            x += letterW * scale;
        }
        float done = FIRST_LETTER + LETTER_GAP * text.length() + 0.1f;
        float line = easeOut(Mth.clamp((t - done) / 0.5f, 0, 1));
        if (line > 0) {
            float half = textWidth * scale * 0.5f * line, y = cy + 6.5f * scale;
            GuiShapes.bar(g, cx - half, y, cx, y + 1, 0x00FFE9A5, GuiShapes.fade(0xFFFFE9A5, alpha));
            GuiShapes.bar(g, cx, y, cx + half, y + 1, GuiShapes.fade(0xFFFFE9A5, alpha), 0x00FFE9A5);
            Component hint = Component.translatable("intro.hypercrown.hint", ClientSetup.GEM_SWITCH.getTranslatedKeyMessage());
            float hintAlpha = alpha * Mth.clamp((t - done - 0.25f) / 0.4f, 0, 1);
            if (hintAlpha > 0.02f) {
                g.pose().pushPose();
                float hs = Math.max(1, scale * 0.3f);
                g.pose().translate(cx, y + 5, 1);
                g.pose().scale(hs, hs, 1);
                g.drawString(font, hint, -font.width(hint) / 2, 0, textColor(0xFFFFF4DC, hintAlpha), true);
                g.pose().popPose();
            }
        }
    }

    private static int textColor(int color, float alpha) {
        return (Math.max(5, Math.round(255 * alpha)) << 24) | (color & 0xFFFFFF);
    }

    private static float easeOut(float x) { return 1 - (1 - x) * (1 - x); }

    private static float easeIn(float x) { return x * x; }

    private static float easeOutBack(float x) {
        float c = 1.7f;
        return 1 + (c + 1) * (float) Math.pow(x - 1, 3) + c * (float) Math.pow(x - 1, 2);
    }
}
