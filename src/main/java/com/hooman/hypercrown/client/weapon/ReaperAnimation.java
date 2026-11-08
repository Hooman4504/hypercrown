package com.hooman.hypercrown.client.weapon;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.item.weapon.VoidReaperItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * How the Void Reaper is swung: a long two-handed cut across the body, starting at once (the rift leaves with the click) and
 * ending slowly, in place of the jab every other weapon makes. Cuts take turns falling and rising. Vanilla's swing lasts a
 * third of the time this does, so each player's cut is timed here, from the moment their swing is seen to begin.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class ReaperAnimation {
    /** The pose, added to the game's arm poses by {@code META-INF/enumextensions.json}, which names this field. */
    public static final EnumProxy<HumanoidModel.ArmPose> REAP_POSE = new EnumProxy<>(HumanoidModel.ArmPose.class, false, (IArmPoseTransformer) ReaperAnimation::poseArms);

    private static final float CUT_TICKS = 11;
    /** The share of the cut spent on the blade's travel; after that it comes back to rest. */
    private static final float STRIKE = 0.36f;
    /** A new swing this far through the old one takes over; any sooner and clicking fast would only make it stutter. */
    private static final float RESTART_AFTER = 0.7f;
    private static final float RADIANS = Mth.DEG_TO_RAD;
    private static final Map<Player, Cut> CUTS = new WeakHashMap<>();

    private ReaperAnimation() {}

    /** One player's current cut and what is needed to notice the next. */
    private static final class Cut {
        long start = Long.MIN_VALUE;
        boolean rises, wasSwinging;
        int lastSwingTime;

        /** How far through the cut this is, from 0 to 1, or -1 if there is no cut under way. */
        float progress(long now, float partial) {
            if (start == Long.MIN_VALUE) return -1;
            float t = (now - start + partial) / CUT_TICKS;
            return t >= 1 ? -1 : Math.max(0, t);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        for (Player player : level.players()) {
            ItemStack stack = player.getMainHandItem();
            if (!(stack.getItem() instanceof VoidReaperItem)) {
                CUTS.remove(player);
                continue;
            }
            Cut cut = CUTS.computeIfAbsent(player, p -> new Cut());
            boolean began = player.swinging && player.swingingArm == InteractionHand.MAIN_HAND && (!cut.wasSwinging || player.swingTime < cut.lastSwingTime);
            cut.wasSwinging = player.swinging;
            cut.lastSwingTime = player.swingTime;
            float t = cut.progress(level.getGameTime(), 0);
            if (began && (t < 0 || t >= RESTART_AFTER)) {
                cut.start = level.getGameTime();
                cut.rises = VoidReaperItem.nextCutRises(stack);
            }
            if (VoidReaperItem.sharpened(stack)) sharpenedWisps(level, player);
        }
    }

    /** The void leaks out of a honed blade, up in the air above the hand, wherever the player is seen from. */
    private static void sharpenedWisps(ClientLevel level, Player player) {
        if (level.getRandom().nextInt(3) != 0) return;
        Vec3 look = player.getViewVector(1), side = look.cross(new Vec3(0, 1, 0)).normalize().scale(player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1);
        Vec3 at = player.getEyePosition().add(side.scale(0.55)).add(look.scale(0.5)).add(0, -0.6 + level.getRandom().nextDouble() * 1.7, 0);
        level.addParticle(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, side.x * 0.02, 0.02, side.z * 0.02);
    }

    private static float eased(float t) {
        float rest = 1 - Mth.clamp(t, 0, 1);
        return 1 - rest * rest * rest;
    }

    /** How far the blade has travelled, 0 to 1, in a cut {@code t} of the way through. */
    private static float travel(float t) {
        return eased(t / STRIKE);
    }

    /** How far the weapon has come back to rest, 0 to 1. */
    private static float recovery(float t) {
        return Mth.clamp((t - STRIKE) / (1 - STRIKE), 0, 1);
    }

    /** First person. Returns false, leaving the game's own transform in place, when there is no cut under way. */
    public static boolean transformHand(PoseStack pose, Player player, HumanoidArm arm, float partial, float equip) {
        Cut cut = CUTS.get(player);
        if (cut == null || arm != player.getMainArm()) return false;
        float t = cut.progress(player.level().getGameTime(), partial);
        if (t < 0) return false;
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float travel = travel(t), rest = Mth.sin(recovery(t) * Mth.HALF_PI);
        // A falling cut comes from high on the weapon arm's side to low on the other; a rising one from low to high.
        float roll = Mth.lerp(rest, Mth.lerp(travel, cut.rises ? -92f : -40f, cut.rises ? 32f : 88f), 0);
        float reach = Mth.lerp(rest, Mth.sin(travel * Mth.PI) * 0.22f + 0.05f, 0);
        float across = Mth.lerp(rest, Mth.lerp(travel, 0.12f, -0.62f), 0);
        float height = Mth.lerp(rest, Mth.lerp(travel, cut.rises ? -0.12f : 0.12f, cut.rises ? 0.14f : -0.16f), 0);
        float tip = Mth.lerp(rest, -34f, 0);
        pose.translate(side * (0.56f + across), -0.52f + height + equip * -0.6f, -0.72f - reach);
        pose.mulPose(Axis.ZP.rotationDegrees(side * roll));
        pose.mulPose(Axis.XP.rotationDegrees(tip));
        return true;
    }

    /** Third person: both hands to the haft, the shoulders turning into the cut. Replaces the game's attack animation altogether. */
    private static void poseArms(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        ModelPart weapon = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        ModelPart other = arm == HumanoidArm.RIGHT ? model.leftArm : model.rightArm;
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        boolean freeHand = entity.getOffhandItem().isEmpty();
        // At rest, with the haft held out to the side and the other hand across on it.
        float pitch = weapon.xRot * 0.5f - 0.65f, yaw = -0.12f * side, twist = 0;
        Cut cut = entity instanceof Player player ? CUTS.get(player) : null;
        float t = cut == null ? -1 : cut.progress(entity.level().getGameTime(), Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
        if (t >= 0) {
            float travel = travel(t), rest = Mth.sin(recovery(t) * Mth.HALF_PI);
            pitch = Mth.lerp(rest, Mth.lerp(travel, cut.rises ? -0.3f : -2.7f, cut.rises ? -2.2f : -0.45f), pitch);
            yaw = Mth.lerp(rest, Mth.lerp(travel, 0.65f, -0.95f) * side, yaw);
            twist = Mth.lerp(rest, Mth.lerp(travel, 0.7f, -0.8f) * side, 0);
        }
        weapon.xRot = pitch;
        weapon.yRot = yaw + twist;
        weapon.zRot = 0;
        if (freeHand) {
            other.xRot = pitch * 0.7f - 0.45f;
            other.yRot = yaw + twist + 0.62f * side;
            other.zRot = 0;
        }
        // The rest of what the game's attack animation does, without its arm swing: the shoulders go round with the body.
        model.body.yRot = twist;
        model.rightArm.z = Mth.sin(twist) * 5;
        model.rightArm.x = -Mth.cos(twist) * 5;
        model.leftArm.z = -Mth.sin(twist) * 5;
        model.leftArm.x = Mth.cos(twist) * 5;
        model.attackTime = 0;
    }
}
