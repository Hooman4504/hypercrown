package com.hooman.hypercrown.client.weapon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;

/** Draws a flying forged weapon or missile with its item's 3D model, which points along its own +Y, tip forward. */
public final class HeldItemEntityRenderer<T extends Entity> extends EntityRenderer<T> {
    private final ItemRenderer items;
    private final Supplier<ItemStack> stack;
    private final float rollPerTick;

    public HeldItemEntityRenderer(EntityRendererProvider.Context context, Supplier<ItemStack> stack) {
        this(context, stack, 0);
    }

    /** {@code rollPerTick} turns it around its own length, in degrees, as a fin-stabilized missile does. */
    public HeldItemEntityRenderer(EntityRendererProvider.Context context, Supplier<ItemStack> stack, float rollPerTick) {
        super(context);
        this.rollPerTick = rollPerTick;
        this.items = context.getItemRenderer();
        this.stack = stack;
    }

    @Override
    public void render(T entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partial, entity.yRotO, entity.getYRot()) - 90));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partial, entity.xRotO, entity.getXRot()) - 90));
        if (rollPerTick != 0) pose.mulPose(Axis.YP.rotationDegrees((entity.tickCount + partial) * rollPerTick));
        items.renderStatic(stack.get(), ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, entity.level(), entity.getId());
        pose.popPose();
        super.render(entity, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
