package com.hooman.hypercrown.client.gun;

import com.hooman.hypercrown.client.weapon.WeaponClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.AnimationUtils;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;

/**
 * How a gun is held as others see it: in both hands, aimed along the head while aiming, charging or just after a shot,
 * and lowered to the ready otherwise (lower still at a sprint). A shot kicks both arms up.
 */
public final class GunPose {
    /** The pose, added to the game's arm poses by {@code META-INF/enumextensions.json}, which names this field. */
    public static final EnumProxy<HumanoidModel.ArmPose> POSE = new EnumProxy<>(HumanoidModel.ArmPose.class, true, (IArmPoseTransformer) GunPose::pose);
    /** Set while {@link GunView} draws your own arms on the gun, which it places itself. */
    static boolean firstPerson;

    private GunPose() {}

    private static void pose(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        if (firstPerson) return;
        AnimationUtils.animateCrossbowHold(model.rightArm, model.leftArm, model.head, arm == HumanoidArm.RIGHT);
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float kick = GunView.thirdPersonKick(entity);
        boolean ready = entity.isUsingItem() || WeaponClient.chargeTicks(entity, partial) >= 0 || kick > 0.05f;
        if (!ready) {
            float lower = entity.isSprinting() ? 0.95f : 0.5f;
            model.rightArm.xRot += lower;
            model.leftArm.xRot += lower;
        }
        model.rightArm.xRot -= kick * 0.55f;
        model.leftArm.xRot -= kick * 0.55f;
    }
}
