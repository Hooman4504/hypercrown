package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.item.CatastropheGemItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Where the gems players hold are, as their models draw them this frame: so the glow of a held gem sits on the gem, in
 * whichever hand holds it, and swings with the arm. A layer on the player notes each one as the player is drawn (the
 * world's effects are drawn after the players); {@link #at} gives it back.
 */
public final class HeldGems {
    private HeldGems() {}

    /** Per player: frame time, then the gem's place in the world in each hand (right, left), or null. */
    private static final class Seen {
        double frame;
        final Vec3[] arms = new Vec3[2];
    }

    private static final Map<Integer, Seen> SEEN = new HashMap<>();

    /** The held gem in this arm, where it was drawn this frame; null if that player was not drawn (or holds none there). */
    static Vec3 at(Player player, HumanoidArm arm, double frame) {
        Seen seen = SEEN.get(player.getId());
        if (seen == null || Math.abs(seen.frame - frame) > 0.5) return null;
        return seen.arms[arm.ordinal()];
    }

    /** The hand held in this arm (the main hand is in the main arm). */
    static InteractionHand hand(Player player, HumanoidArm arm) {
        return arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    private static double frame(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() + (double) partial;
    }

    /** Notes where each held gem is as the player is drawn. Draws nothing. */
    public static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            // A player drawn in a screen (the inventory) is not in the world.
            if (pose.last().pose().getScale(new Vector3f()).x > 4) return;
            boolean any = false;
            for (HumanoidArm arm : HumanoidArm.values()) any |= player.getItemInHand(hand(player, arm)).getItem() instanceof CatastropheGemItem;
            if (!any) {
                SEEN.remove(player.getId());
                return;
            }
            double frame = frame(partialTick);
            if (SEEN.size() > 64) SEEN.values().removeIf(s -> Math.abs(s.frame - frame) > 200);
            Seen seen = SEEN.computeIfAbsent(player.getId(), id -> new Seen());
            seen.frame = frame;
            // A player's pose here is the world about the camera (the camera's turn is applied apart from it).
            Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            for (HumanoidArm arm : HumanoidArm.values()) {
                if (!(player.getItemInHand(hand(player, arm)).getItem() instanceof CatastropheGemItem)) {
                    seen.arms[arm.ordinal()] = null;
                    continue;
                }
                // As the held item layer places the item in the hand, then the middle of the gem (item/held_gem.json's third person translation).
                pose.pushPose();
                getParentModel().translateToHand(arm, pose);
                pose.mulPose(Axis.XP.rotationDegrees(-90));
                pose.mulPose(Axis.YP.rotationDegrees(180));
                pose.translate((arm == HumanoidArm.LEFT ? -1 : 1) / 16f, 0.125f - 2 / 16f, -0.625f - 2.2f / 16f);
                Vector3f at = pose.last().pose().transformPosition(0, 0, 0, new Vector3f());
                pose.popPose();
                seen.arms[arm.ordinal()] = camera.add(at.x, at.y, at.z);
            }
        }
    }
}
