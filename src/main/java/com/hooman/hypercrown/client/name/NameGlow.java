package com.hooman.hypercrown.client.name;

import com.hooman.hypercrown.name.NameStyle;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.component.DataComponents;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FastColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws a neon name: each letter bobbing in a wave that runs along the name, coloured (the rainbow turning through it, or
 * one colour with a brighter crest riding the wave) and glowing. The same motion as the crown intro's HYPERCROWN.
 */
public final class NameGlow {
    private NameGlow() {}

    private record Glyph(int codepoint, Style style, int x, int width, int index) {}

    static float now() { return (Util.getMillis() % 3_600_000L) / 1000f; }

    /** How high letter {@code index} is now, from -1 to 1 (up is negative on screen, so this is subtracted). */
    static float lift(int index, float t) { return Mth.sin(t * 3f + index * 0.65f); }

    /** Letter {@code index}'s colour now, as 0xRRGGBB. */
    static int color(NameStyle style, int index, int length, float t) {
        if (style.rainbow()) return NameStyle.rainbowColor(t * 0.25f + index * NameStyle.hueStep(length));
        // One colour: dimmer in the troughs, toward white on the crests.
        float crest = 0.5f + 0.5f * Mth.sin(t * 3f + index * 0.65f);
        int r = style.color() >> 16 & 0xFF, g = style.color() >> 8 & 0xFF, b = style.color() & 0xFF;
        float dim = 0.75f + 0.25f * crest, white = 0.35f * crest * crest;
        r = (int) Mth.lerp(white, r * dim, 255);
        g = (int) Mth.lerp(white, g * dim, 255);
        b = (int) Mth.lerp(white, b * dim, 255);
        return r << 16 | g << 8 | b;
    }

    private static List<Glyph> glyphs(Font font, FormattedText text) {
        List<Glyph> out = new ArrayList<>();
        int[] x = {0}, index = {0};
        FormattedCharSequence sequence = Language.getInstance().getVisualOrder(text);
        sequence.accept((position, style, codepoint) -> {
            int width = font.width(FormattedCharSequence.codepoint(codepoint, style));
            out.add(new Glyph(codepoint, style, x[0], width, index[0]++));
            x[0] += width;
            return true;
        });
        return out;
    }

    /** Draws {@code text} in the GUI with its top left at (x, y), faded by {@code alpha} (0 to 1). */
    public static void drawGui(GuiGraphics g, Font font, FormattedText text, NameStyle style, float x, float y, float alpha) {
        if (alpha <= 0.02f) return;
        float t = now();
        List<Glyph> glyphs = glyphs(font, text);
        int a = Mth.clamp((int) (alpha * 255), 4, 255);
        for (Glyph glyph : glyphs) {
            int rgb = color(style, glyph.index(), glyphs.size(), t);
            FormattedCharSequence letter = FormattedCharSequence.codepoint(glyph.codepoint(), glyph.style().withColor(rgb));
            g.pose().pushPose();
            g.pose().translate(x + glyph.x(), y - lift(glyph.index(), t), 0);
            // The glow: faint copies of the letter round it, so it follows the letter's own shape like a neon tube's.
            if (!Character.isWhitespace(glyph.codepoint()))
                for (float[] o : HALO) {
                    int ha = Math.max(4, (int) (a * o[2]));
                    g.pose().pushPose();
                    g.pose().translate(o[0], o[1], 0);
                    g.drawString(font, letter, 0, 0, FastColor.ARGB32.color(ha, rgb), false);
                    g.pose().popPose();
                }
            g.drawString(font, letter, 0, 0, FastColor.ARGB32.color(a, rgb), false);
            g.pose().popPose();
        }
    }

    /**
     * Where the glow's copies of a letter go (x, y, in text pixels) and how strong each is: three rings, fainter outward, on
     * whole pixels so they don't smear the letter's own edges (copies a fraction of a pixel off made it look blurry).
     */
    private static final float[][] HALO = halo();

    private static float[][] halo() {
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        float[] strength = {0.16f, 0.08f, 0.035f};
        float[][] out = new float[dirs.length * strength.length][];
        int n = 0;
        for (int ring = 0; ring < strength.length; ring++)
            for (int[] d : dirs)
                out[n++] = new float[] {d[0] * (ring + 1), d[1] * (ring + 1), strength[ring]};
        return out;
    }

    /**
     * The name popping up above the hotbar on switching to an item, drawn in neon when the item has a style (as the game
     * would place and fade it). False leaves it to the game.
     */
    public static boolean selectedItemName(GuiGraphics g, Minecraft mc, Font font, ItemStack stack, int timer, int yShift) {
        if (timer <= 0 || stack.isEmpty()) return false;
        NameStyle style = stack.get(ModRegistries.NAME_STYLE.get());
        if (style == null) return false;
        MutableComponent name = Component.empty().append(stack.getHoverName()).withStyle(stack.getRarity().getStyleModifier());
        if (stack.has(DataComponents.CUSTOM_NAME)) name.withStyle(ChatFormatting.ITALIC);
        Component line = stack.getHighlightTip(name);
        int width = font.width(line);
        int x = (g.guiWidth() - width) / 2;
        int y = g.guiHeight() - Math.max(yShift, 59);
        if (!mc.gameMode.canHurtPlayer()) y += 14;
        float alpha = Math.min(1f, timer * 256f / 10f / 255f);
        drawGui(g, font, line, style, x, y, alpha);
        return true;
    }

    /**
     * Draws an entity's floating name in neon, where the game puts a name tag (over a dropped item or an item frame): lit
     * by nothing but itself, each letter glowing in its own colour.
     */
    public static void drawWorld(Entity entity, Component name, NameStyle style, PoseStack pose, MultiBufferSource buffers, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 at = entity.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, entity.getViewYRot(partialTick));
        if (at == null) return;
        Font font = mc.font;
        float t = now();
        pose.pushPose();
        pose.translate(at.x, at.y + 0.5, at.z);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(0.025f, -0.025f, 0.025f);
        Matrix4f matrix = pose.last().pose();
        List<Glyph> glyphs = glyphs(font, name);
        float left = -font.width(name) / 2f;
        // The glow (faint copies round each letter) drawn as ordinary text, the letters themselves pulled forward over it
        // with a polygon offset, as the game draws a glowing sign's outline and text: right whatever order they're drawn in.
        for (Glyph glyph : glyphs) {
            int rgb = color(style, glyph.index(), glyphs.size(), t);
            float x = left + glyph.x(), y = -lift(glyph.index(), t) * 1.2f;
            FormattedCharSequence letter = FormattedCharSequence.codepoint(glyph.codepoint(), glyph.style().withColor(rgb));
            if (!Character.isWhitespace(glyph.codepoint()))
                for (float[] o : HALO)
                    font.drawInBatch(letter, x + o[0], y + o[1], Math.max(4, (int) (255 * o[2])) << 24 | rgb, false,
                            matrix, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            font.drawInBatch(letter, x, y, 0xFF000000 | rgb, false, matrix, buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
    }
}
