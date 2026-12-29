package com.hooman.hypercrown.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Afterimages of a player anywhere in the world, in any pose, holding what they hold: the same glowing copies as the Thunder
 * Diamond's aura leaves ({@link AuraLight#ghost}), but laid out here rather than as the player is drawn, so they can stand
 * where the player isn't.
 */
final class Afterimages {
    private Afterimages() {}

    private static PlayerModel<AbstractClientPlayer> wide, slim;

    /** How an afterimage stands: which way it faces (degrees), how its legs are, and how far through a swing it is (0 to 1; 0: none). */
    record Pose(float yaw, float pitch, float limb, float limbAmount, float swing) {
        static Pose striking(float yaw, float swing) { return new Pose(yaw, 8, 2.2f, 0.75f, swing); }
        static Pose running(float yaw, float limb) { return new Pose(yaw, 12, limb, 1, 0); }
    }

    private static PlayerModel<AbstractClientPlayer> model(AbstractClientPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        if (wide == null) {
            wide = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
            slim = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
        }
        return player.getSkin().model() == PlayerSkin.Model.SLIM ? slim : wide;
    }

    /** One afterimage of {@code player} with its feet at {@code at}, {@code strength} 0 to 1. */
    static void draw(FxDraw d, AbstractClientPlayer player, Vec3 at, Pose how, int color, float strength) {
        if (strength <= 0.02f || !d.visible(at.add(0, 1, 0), 1.6)) return;
        PlayerModel<AbstractClientPlayer> model = model(player);
        model.setAllVisible(true);
        model.young = false;
        model.riding = false;
        model.crouching = false;
        model.swimAmount = 0;
        model.attackTime = how.swing();
        HumanoidArm arm = player.getMainArm();
        ItemStack held = player.getMainHandItem();
        HumanoidModel.ArmPose holding = held.isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        model.rightArmPose = arm == HumanoidArm.RIGHT ? holding : HumanoidModel.ArmPose.EMPTY;
        model.leftArmPose = arm == HumanoidArm.LEFT ? holding : HumanoidModel.ArmPose.EMPTY;
        model.setupAnim(player, how.limb(), how.limbAmount(), 0, 0, how.pitch());

        Vec3 eye = d.camera();
        PoseStack pose = new PoseStack();
        pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
        pose.mulPose(Axis.YP.rotationDegrees(180 - how.yaw()));
        pose.scale(-0.9375f, -0.9375f, 0.9375f); // as the game's own player renderer has it
        pose.translate(0, -1.501f, 0);
        AuraLight.ghost(model, pose, player.getSkin().texture(), color, strength);
        weapon(player, model, held, arm, pose, color, strength);
    }

    /** What they hold, glowing the same. (Not things drawn by code of their own, which have no texture to glow with.) */
    private static void weapon(AbstractClientPlayer player, PlayerModel<?> model, ItemStack held, HumanoidArm arm, PoseStack pose, int color, float strength) {
        if (held.isEmpty()) return;
        var items = Minecraft.getInstance().getItemRenderer();
        BakedModel baked = items.getModel(held, player.level(), player, 0);
        if (baked.isCustomRenderer()) return;
        var out = AuraLight.ghostQuads(TextureAtlas.LOCATION_BLOCKS, color, strength);
        if (out == null) return;
        ItemStack plain = held.copy();
        plain.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false); // its glint would be taken down as a second item
        boolean left = arm == HumanoidArm.LEFT;
        pose.pushPose();
        model.translateToHand(arm, pose);
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.translate((left ? -1 : 1) / 16f, 0.125f, -0.625f);
        items.render(plain, left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, left, pose, type -> out,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, baked);
        pose.popPose();
    }

    /** The yaw that faces along a direction. */
    static float facing(Vec3 way) {
        return (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90;
    }
}
