package com.hooman.hypercrown.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Draws an item's real 3D model in a screen, turned about its upright axis (as a dropped item turns) and tipped a
 * little toward or away from the viewer, rather than the flat icon. A flat item shows its thickness as it turns edge-on.
 */
public final class GemModel {
    private GemModel() {}

    /**
     * @param size    how many pixels across the model is
     * @param degrees how far round it has turned
     * @param tilt    how far it tips forward, in degrees
     */
    public static void render(GuiGraphics g, ItemStack stack, float cx, float cy, float size, float degrees, float tilt, float z) {
        Minecraft mc = Minecraft.getInstance();
        ItemRenderer items = mc.getItemRenderer();
        BakedModel model = items.getModel(stack, mc.level, mc.player, 0);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 150 + z + size);
        pose.scale(size, -size, size);
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        pose.mulPose(Axis.YP.rotationDegrees(degrees));
        Lighting.setupForEntityInInventory();
        items.render(stack, ItemDisplayContext.FIXED, false, pose, g.bufferSource(), 0xF000F0, OverlayTexture.NO_OVERLAY, model);
        g.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
    }
}
