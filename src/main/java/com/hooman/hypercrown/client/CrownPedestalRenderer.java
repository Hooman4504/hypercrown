package com.hooman.hypercrown.client;

import com.hooman.hypercrown.block.CrownPedestalBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;

/** A crown on a pedestal turns slowly above it, under a gold beam that can be seen from far away. */
public class CrownPedestalRenderer implements BlockEntityRenderer<CrownPedestalBlockEntity> {
    private static final ResourceLocation BEAM = ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");
    private static final int BEAM_COLOR = 0xFFFFC23A;
    private static final int BEAM_HEIGHT = 1024;

    public CrownPedestalRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(CrownPedestalBlockEntity pedestal, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!pedestal.holds() || pedestal.getLevel() == null) return;
        long time = pedestal.getLevel().getGameTime();
        float turn = (time % 360 + partialTick) * 1.5f;
        pose.pushPose();
        pose.translate(0.5, 1.35 + Math.sin((time + partialTick) / 12.0) * 0.06, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(turn));
        pose.scale(0.9f, 0.9f, 0.9f);
        Minecraft.getInstance().getItemRenderer().renderStatic(pedestal.crown(), ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, overlay,
                pose, buffers, pedestal.getLevel(), (int) pedestal.getBlockPos().asLong());
        pose.popPose();
        BeaconRenderer.renderBeaconBeam(pose, buffers, BEAM, partialTick, 1f, time, 1, BEAM_HEIGHT, BEAM_COLOR, 0.12f, 0.2f);
    }

    @Override
    public boolean shouldRenderOffScreen(CrownPedestalBlockEntity pedestal) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public AABB getRenderBoundingBox(CrownPedestalBlockEntity pedestal) {
        var pos = pedestal.getBlockPos();
        return new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + BEAM_HEIGHT, pos.getZ() + 1);
    }
}
