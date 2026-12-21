package com.hooman.hypercrown.client.trim;

import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.trim.TrimGlow;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.armortrim.ArmorTrim;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws a worn trim that glows (see {@link TrimGlow}) or is Prismatic, in place of the armor layer's own trim drawing
 * (hooked in by {@code HumanoidArmorLayerMixin}). A glowing trim is lit up to full brightness as its pattern says, and
 * drawn again for {@link TrimBloom}; a Prismatic trim's colour runs through the rainbow. Anything else is left to the game.
 */
public final class TrimGlowRender {
    private TrimGlowRender() {}

    /** The armor piece being drawn, set just before its trim is (the trim drawing itself is not told). */
    private static ItemStack piece = ItemStack.EMPTY;
    private static int wearer;

    public static void armorPiece(LivingEntity entity, EquipmentSlot slot) {
        piece = entity.getItemBySlot(slot);
        wearer = entity.getId();
    }

    /** Draws the trim if it is ours to draw; false leaves it to the game. */
    public static boolean renderTrim(TextureAtlas atlas, Holder<ArmorMaterial> material, PoseStack pose, MultiBufferSource buffers, int light,
                                     ArmorTrim trim, Model model, boolean inner) {
        ItemStack stack = piece;
        piece = ItemStack.EMPTY;
        TrimGlow glow = trim.equals(stack.get(DataComponents.TRIM)) ? stack.get(ModRegistries.TRIM_GLOW.get()) : null;
        boolean prismatic = trim.material().is(TrimGlow.PRISMATIC);
        if (glow == null && !prismatic) return false;

        TextureAtlasSprite sprite = atlas.getSprite(inner ? trim.innerTexture(material) : trim.outerTexture(material));
        Shade shade = new Shade(glow, prismatic, Util.getMillis() / 1000f, wearer);
        Matrix4f toModel = new Matrix4f(pose.last().pose()).invert();
        VertexConsumer main = sprite.wrap(buffers.getBuffer(TrimBloom.trimType()));
        model.renderToBuffer(pose, new Shaded(main, toModel, shade, false), light, OverlayTexture.NO_OVERLAY, -1);
        if (glow != null && TrimBloom.collecting())
            model.renderToBuffer(pose, new Shaded(sprite.wrap(TrimBloom.buffer()), toModel, shade, true), light, OverlayTexture.NO_OVERLAY, -1);
        return true;
    }

    /** How lit and what colour the trim is at a height on the body, now. Heights run from about -0.5 (the top of the head) to 1.5 (the feet). */
    record Shade(@Nullable TrimGlow glow, boolean prismatic, float time, int seed) {
        /** Spread finely over each face, so a wave or a rainbow runs smoothly across it rather than from corner to corner. */
        boolean fine() { return prismatic || glow == TrimGlow.WAVE; }

        static float along(float y) { return Mth.clamp((y + 0.55f) / 2.1f, 0, 1); }

        /** 0 (unlit) to 1 (fully lit). */
        float light(float y) {
            if (glow == null) return 0;
            return switch (glow) {
                case STEADY -> 1;
                case PULSE -> 0.2f + 0.8f * (0.5f - 0.5f * Mth.cos(time * Mth.PI)); // every 2 s
                case FLICKER -> flicker();
                case WAVE -> {
                    float at = (time / 1.8f) % 1f * 1.5f - 0.25f, d = along(y) - at;
                    yield 0.18f + 0.82f * (float) Math.exp(-d * d / (2 * 0.09f * 0.09f));
                }
            };
        }

        private float flicker() {
            float t = time + (seed % 97) * 0.37f;
            // Now and then a burst of stutters, as a tube struggles to strike...
            int burst = Mth.floor(t / 2.7f);
            if (hash(burst + 1000) < 0.35f && t - burst * 2.7f < 0.45f) return (Mth.floor(t * 30) & 1) == 0 ? 0.08f : 1f;
            // ...otherwise steady but for a rare blink, with a faint hum.
            if (hash(Mth.floor(t * 14)) < 0.06f) return 0.12f;
            return 0.9f + 0.1f * hash(Mth.floor(t * 24) + 5000);
        }

        private float hash(int n) {
            float x = Mth.sin(n * 12.9898f + seed * 78.233f) * 43758.547f;
            return x - Mth.floor(x);
        }

        /** The colour as 0xRRGGBB: white (the trim's own) unless Prismatic. */
        int rgb(float y) {
            if (!prismatic) return 0xFFFFFF;
            float hue = time * 0.2f - along(y) * (glow == TrimGlow.WAVE ? 0.8f : 0.35f);
            return Mth.hsvToRgb(hue - Mth.floor(hue), 0.8f, 1f);
        }
    }

    /**
     * Passes the model's vertices on with the shade applied: in the trim's own pass, its colour and light (a glowing trim's
     * block light raised to how lit it is); in the bloom pass, its colour scaled by how lit it is. In the bloom pass, faces
     * are split into a grid first when the shade varies across the body, so a wave or rainbow runs smoothly through the glow.
     */
    static final class Shaded implements VertexConsumer {
        private static final int SPLIT = 4;
        private final VertexConsumer out;
        private final Matrix4f toModel;
        private final Shade shade;
        private final boolean bloom;
        private final float[][] quad = new float[4][8]; // x y z u v nx ny nz
        private final int[] packed = new int[4 * 3];    // colour, overlay, light
        private int count;
        private final Vector3f local = new Vector3f();
        /**
         * How far (in blocks) each face is pushed out along its normal, off the armor it lies on, so it is in front even
         * when the armor was drawn by other code (Sodium's) whose depths differ in the last bits. The glow, drawn over the
         * trim by another shader again, is pushed twice as far.
         */
        private final float push;

        Shaded(VertexConsumer out, Matrix4f toModel, Shade shade, boolean bloom) {
            this.out = out;
            this.toModel = toModel;
            this.shade = shade;
            this.bloom = bloom;
            this.push = bloom ? 2f / 512 : 1f / 512;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            float[] q = quad[count];
            q[0] = x; q[1] = y; q[2] = z; q[3] = u; q[4] = v; q[5] = nx; q[6] = ny; q[7] = nz;
            packed[count * 3] = color;
            packed[count * 3 + 1] = overlay;
            packed[count * 3 + 2] = light;
            if (++count < 4) return;
            count = 0;
            // Only the glow is split: the trim itself must keep the model's own faces, or it no longer lies exactly on
            // the armor beneath and shows through in streaks.
            if (!bloom || !shade.fine()) {
                for (int i = 0; i < 4; i++) emit(quad[i], packed[i * 3], packed[i * 3 + 1], packed[i * 3 + 2]);
                return;
            }
            float[] p = new float[8];
            for (int a = 0; a < SPLIT; a++)
                for (int b = 0; b < SPLIT; b++) {
                    float s0 = a / (float) SPLIT, s1 = (a + 1) / (float) SPLIT, t0 = b / (float) SPLIT, t1 = (b + 1) / (float) SPLIT;
                    corner(s0, t0, p); emit(p, packed[0], packed[1], packed[2]);
                    corner(s1, t0, p); emit(p, packed[0], packed[1], packed[2]);
                    corner(s1, t1, p); emit(p, packed[0], packed[1], packed[2]);
                    corner(s0, t1, p); emit(p, packed[0], packed[1], packed[2]);
                }
        }

        /** The point at (s, t) across the quad: s from corner 0 to 1 (and 3 to 2), t from edge 0-1 to edge 3-2. */
        private void corner(float s, float t, float[] p) {
            for (int k = 0; k < 8; k++) {
                float top = Mth.lerp(s, quad[0][k], quad[1][k]), bottom = Mth.lerp(s, quad[3][k], quad[2][k]);
                p[k] = Mth.lerp(t, top, bottom);
            }
        }

        private void emit(float[] p, int color, int overlay, int light) {
            toModel.transformPosition(p[0], p[1], p[2], local);
            float lit = shade.light(local.y);
            int rgb = shade.rgb(local.y);
            int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, b = rgb & 0xFF;
            int alpha = color >>> 24;
            if (bloom) {
                float k = lit * 0.6f;
                r = (int) (r * k); g = (int) (g * k); b = (int) (b * k);
            } else if (shade.glow() != null) {
                int block = Math.max(LightTexture.block(light), Math.round(15 * lit));
                light = LightTexture.pack(block, LightTexture.sky(light));
            }
            out.addVertex(p[0] + p[5] * push, p[1] + p[6] * push, p[2] + p[7] * push, alpha << 24 | r << 16 | g << 8 | b, p[3], p[4], overlay, light, p[5], p[6], p[7]);
        }

        // Single-step calls are not used by models; pass them on as they are.
        @Override public VertexConsumer addVertex(float x, float y, float z) { return out.addVertex(x, y, z); }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return out.setColor(r, g, b, a); }
        @Override public VertexConsumer setUv(float u, float v) { return out.setUv(u, v); }
        @Override public VertexConsumer setUv1(int u, int v) { return out.setUv1(u, v); }
        @Override public VertexConsumer setUv2(int u, int v) { return out.setUv2(u, v); }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return out.setNormal(x, y, z); }
    }
}
