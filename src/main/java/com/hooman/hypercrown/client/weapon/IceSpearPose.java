package com.hooman.hypercrown.client.weapon;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;

/**
 * Glaciate's ice spear held out (right-click held, {@code ability.Glaciate#brace}): the arm straight out ahead, a little
 * low, following where they look, the spear along it like a lance.
 */
public final class IceSpearPose {
    private IceSpearPose() {}

    /** The pose, added to the game's arm poses by {@code META-INF/enumextensions.json}, which names this field. */
    public static final EnumProxy<HumanoidModel.ArmPose> BRACE = new EnumProxy<>(HumanoidModel.ArmPose.class, false,
            (IArmPoseTransformer) IceSpearPose::poseArm);

    private static void poseArm(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        part.xRot = -1.35f + model.head.xRot * 0.7f;
        part.yRot = model.head.yRot * 0.7f + 0.12f * side;
        part.zRot = 0;
    }

    /** Whether this entity is holding this spear out. */
    public static boolean braced(LivingEntity entity, ItemStack stack) {
        return entity != null && entity.isUsingItem() && entity.getUseItem() == stack;
    }
}
