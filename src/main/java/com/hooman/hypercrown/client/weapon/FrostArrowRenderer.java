package com.hooman.hypercrown.client.weapon;

import com.hooman.hypercrown.client.fx.IceWeapons;
import com.hooman.hypercrown.entity.FrostArrow;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The Permafrost Bow's arrows: shards of the Frost Topaz's ice ({@link IceWeapons#renderArrow}), pointing the way they fly. */
public final class FrostArrowRenderer extends EntityRenderer<FrostArrow> {
    private static final ResourceLocation NONE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    public FrostArrowRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(FrostArrow arrow, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        // An arrow's turn follows its flight: yaw from atan2(x, z), pitch up from the level.
        pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partial, arrow.yRotO, arrow.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partial, arrow.xRotO, arrow.getXRot())));
        if (!IceWeapons.renderArrow(pose, arrow.shot().ordinal(), light)) {
            // The visuals off: the ice spear's flat icon, lying along its flight.
            pose.mulPose(Axis.YP.rotationDegrees(90));
            pose.mulPose(Axis.ZP.rotationDegrees(-45));
            net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderStatic(
                    new net.minecraft.world.item.ItemStack(com.hooman.hypercrown.registry.ModRegistries.ICE_SPEAR.get()),
                    net.minecraft.world.item.ItemDisplayContext.FIXED, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                    pose, buffers, arrow.level(), arrow.getId());
        }
        pose.popPose();
        super.render(arrow, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(FrostArrow arrow) {
        return NONE;
    }
}
