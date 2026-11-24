package com.hooman.hypercrown.client;

import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownStyle;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.List;

/**
 * How a worn Hypercrown is drawn on a player's head, on top of the ordinary armor layer:
 *
 * <ul>
 * <li>The two 3D skins draw the crown's own model sitting on the head (the armor layer draws nothing for them).</li>
 * <li>The flat gold skin is the armor layer's texture, and the netherite helmet skin is a plain netherite helmet.</li>
 * <li>Every gem set in the crown shows as a small stud of its colour on the band, with a twinkle over it: the first gem
 * front and centre, the next ones to either side of it, then down the sides and around the back. A crown dressed as a
 * netherite helmet shows none.</li>
 * </ul>
 */
public final class CrownRender {
    private CrownRender() {}

    /** How large the crown's model is drawn on the head: 10 model pixels of band become 7.4 pixels of head. */
    private static final float MODEL_SCALE = 0.74f;

    /** One socket: where on the band (in pixels), which way it faces, and how big its stud is. */
    private record Socket(float x, float y, float z, float nx, float nz, float size) {}

    /** On the 3D model, in its own pixels: the band runs 3..13 on x and z, 0..4 high, with its front at z = 3. */
    private static final List<Socket> MODEL_SOCKETS = List.of(
            new Socket(8, 2, 2.75f, 0, -1, 2.3f), // the first gem takes the place of the crown's own jewel
            new Socket(5, 2, 3, 0, -1, 0.8f), new Socket(11, 2, 3, 0, -1, 0.8f),
            new Socket(3, 2, 6.2f, -1, 0, 0.8f), new Socket(13, 2, 6.2f, 1, 0, 0.8f),
            new Socket(3, 2, 9.8f, -1, 0, 0.8f), new Socket(13, 2, 9.8f, 1, 0, 0.8f),
            new Socket(5, 2, 13, 0, 1, 0.8f), new Socket(11, 2, 13, 0, 1, 0.8f),
            new Socket(8, 2, 13, 0, 1, 0.8f));
    /** On the flat skin, in head pixels from the neck (y up is negative, the face is at -z): the band of the armor layer. */
    private static final List<Socket> FLAT_SOCKETS = List.of(
            new Socket(0, -6.6f, -5, 0, -1, 0.8f),
            new Socket(-2.7f, -6.6f, -5, 0, -1, 0.65f), new Socket(2.7f, -6.6f, -5, 0, -1, 0.65f),
            new Socket(-5, -6.6f, -1.8f, -1, 0, 0.65f), new Socket(5, -6.6f, -1.8f, 1, 0, 0.65f),
            new Socket(-5, -6.6f, 1.8f, -1, 0, 0.65f), new Socket(5, -6.6f, 1.8f, 1, 0, 0.65f),
            new Socket(-2.7f, -6.6f, 5, 0, 1, 0.65f), new Socket(2.7f, -6.6f, 5, 0, 1, 0.65f),
            new Socket(0, -6.6f, 5, 0, 1, 0.65f));

    /**
     * Draws the crown's own parts with {@code pose} at the head: origin at the neck, y pointing down, the face toward
     * -z, one unit a block (what {@code head.translateAndRotate} leaves).
     */
    public static void renderOnHead(PoseStack pose, MultiBufferSource buffers, int light, ItemStack crown, float time) {
        CrownStyle style = CrownStyle.of(crown);
        CrownStyle.Skin skin = style.skinKind();
        if (skin == CrownStyle.Skin.NETHERITE_HELMET) return;
        List<CrownGems.Socketed> gems = CrownGems.of(crown);
        if (skin == CrownStyle.Skin.GOLD_FLAT) {
            if (!style.glints() || gems.isEmpty()) return;
            pose.pushPose();
            pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
            glints(pose, buffers, gems, FLAT_SOCKETS, -1, time);
            pose.popPose();
            return;
        }
        pose.pushPose();
        pose.translate(0, -(0.47f + MODEL_SCALE * 0.5f), 0); // the band's foot just into the top of the head
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(MODEL_SCALE, -MODEL_SCALE, -MODEL_SCALE);
        Minecraft mc = Minecraft.getInstance();
        // Worn, the crown shines by its gems and its halo: the enchantment glint would only smear its metal.
        com.hooman.hypercrown.item.HypercrownItem.plain = true;
        try {
            mc.getItemRenderer().renderStatic(crown, ItemDisplayContext.HEAD, light, OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, 0);
        } finally {
            com.hooman.hypercrown.item.HypercrownItem.plain = false;
        }
        if (style.glints() && !gems.isEmpty()) {
            pose.translate(-0.5f, -0.5f, -0.5f);
            pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
            glints(pose, buffers, gems, MODEL_SOCKETS, 1, time);
        }
        pose.popPose();
    }

    /** A stud and a twinkle for each gem. {@code up} is +1 where y points up (the model) and -1 where it points down (the head). */
    private static void glints(PoseStack pose, MultiBufferSource buffers, List<CrownGems.Socketed> gems, List<Socket> sockets, int up, float time) {
        Matrix4f matrix = pose.last().pose();
        VertexConsumer solid = buffers.getBuffer(RenderType.debugQuads());
        for (int i = 0; i < gems.size() && i < sockets.size(); i++) {
            Socket s = sockets.get(i);
            int color = CrownGems.tint(gems.get(i).gem());
            float r = ((color >> 16) & 0xFF) / 255f, g = ((color >> 8) & 0xFF) / 255f, b = (color & 0xFF) / 255f;
            float h = s.size * 0.5f;
            // The stud stands a little proud of the band.
            float cx = s.x + s.nx * h * 0.6f, cy = s.y, cz = s.z + s.nz * h * 0.6f;
            box(solid, matrix, cx - h, cy - h, cz - h, cx + h, cy + h, cz + h, r, g, b, up);
        }
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        for (int i = 0; i < gems.size() && i < sockets.size(); i++) {
            Socket s = sockets.get(i);
            int color = CrownGems.tint(gems.get(i).gem());
            float r = ((color >> 16) & 0xFF) / 255f, g = ((color >> 8) & 0xFF) / 255f, b = (color & 0xFF) / 255f;
            // Each gem catches the light in its own time: mostly a glimmer, now and then a flare.
            float beat = 0.5f + 0.5f * (float) Math.sin(time * 0.11 + i * 2.4);
            float flare = 0.3f + 0.7f * beat * beat * beat * beat;
            // The twinkle is the same size on every stone, however large the stone is.
            float reach = 0.9f * (1.1f + 1.7f * flare), thin = 0.2f;
            float px = s.x + s.nx * (s.size * 0.85f), pz = s.z + s.nz * (s.size * 0.85f);
            // In the plane of the band's face: along it (ux, uz) and up it.
            float ux = -s.nz, uz = s.nx;
            float a = 0.55f + 0.45f * flare;
            star(glow, matrix, px, s.y, pz, ux * reach, 0, uz * reach, 0, thin, 0, r, g, b, a);
            star(glow, matrix, px, s.y, pz, 0, reach, 0, ux * thin, 0, uz * thin, r, g, b, a);
        }
    }

    /** A thin diamond: bright where it is widest, fading to nothing at its two tips. Drawn both ways round. */
    private static void star(VertexConsumer vc, Matrix4f m, float x, float y, float z, float lx, float ly, float lz, float wx, float wy, float wz,
                             float r, float g, float b, float a) {
        for (int side = 0; side < 2; side++) {
            float s = side == 0 ? 1 : -1;
            vc.addVertex(m, x - lx, y - ly, z - lz).setColor(r, g, b, 0f);
            vc.addVertex(m, x - wx * s, y - wy * s, z - wz * s).setColor(1f, 1f, 1f, a);
            vc.addVertex(m, x + lx, y + ly, z + lz).setColor(r, g, b, 0f);
            vc.addVertex(m, x + wx * s, y + wy * s, z + wz * s).setColor(1f, 1f, 1f, a);
        }
    }

    /** A small lit box: its top face lighter, its underside darker, so it reads as a cut stone. */
    private static void box(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float b, int up) {
        float top = up > 0 ? y1 : y0, bottom = up > 0 ? y0 : y1;
        quad(vc, m, x0, top, z0, x1, top, z0, x1, top, z1, x0, top, z1, lighten(r, 0.55f), lighten(g, 0.55f), lighten(b, 0.55f));
        quad(vc, m, x0, bottom, z0, x1, bottom, z0, x1, bottom, z1, x0, bottom, z1, r * 0.45f, g * 0.45f, b * 0.45f);
        quad(vc, m, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, r, g, b);
        quad(vc, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r * 0.8f, g * 0.8f, b * 0.8f);
        quad(vc, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, lighten(r, 0.2f), lighten(g, 0.2f), lighten(b, 0.2f));
        quad(vc, m, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, r * 0.7f, g * 0.7f, b * 0.7f);
    }

    private static float lighten(float channel, float amount) { return channel + (1 - channel) * amount; }

    private static void quad(VertexConsumer vc, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                             float dx, float dy, float dz, float r, float g, float b) {
        vc.addVertex(m, ax, ay, az).setColor(r, g, b, 1f);
        vc.addVertex(m, bx, by, bz).setColor(r, g, b, 1f);
        vc.addVertex(m, cx, cy, cz).setColor(r, g, b, 1f);
        vc.addVertex(m, dx, dy, dz).setColor(r, g, b, 1f);
    }

    /** The layer that adds the crown's own parts to every player model. */
    public static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            ItemStack crown = player.getItemBySlot(EquipmentSlot.HEAD);
            if (!crown.is(ModRegistries.HYPERCROWN.get()) || player.isInvisible()) return;
            pose.pushPose();
            getParentModel().getHead().translateAndRotate(pose);
            renderOnHead(pose, buffers, light, crown, ageInTicks);
            pose.popPose();
        }
    }
}
