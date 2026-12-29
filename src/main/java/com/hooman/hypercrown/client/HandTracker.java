package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Where a humanoid's weapon hand really is, as last drawn: read off its arm as the model posed it (swinging, raised,
 * held out), so an effect held in the hand goes where the hand goes rather than hanging at the hip.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class HandTracker {
    private HandTracker() {}

    /** The hand, from where the body is drawn, and the frame it was read on. */
    private record Seen(Vec3 offset, long frame) {}

    private static final Map<Integer, Seen> HANDS = new HashMap<>();
    private static long frame;

    @SubscribeEvent
    public static void onRender(RenderLivingEvent.Post<?, ?> event) {
        if (!(event.getRenderer().getModel() instanceof HumanoidModel<?> model)) return;
        LivingEntity entity = event.getEntity();
        float partial = event.getPartialTick();
        boolean right = !(entity instanceof Player player) || player.getMainArm() == HumanoidArm.RIGHT;
        ModelPart arm = right ? model.rightArm : model.leftArm;
        // The hand: the end of the arm, 10 pixels down it from the shoulder, in the model's own space (y down)...
        Vector3f p = new Vector3f(right ? -1 : 1, 10, 0);
        new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).transform(p);
        p.add(arm.x, arm.y, arm.z).div(16);
        // ...then out of it as the renderer puts the model in the world: lifted 1.501, flipped, scaled, turned to the body.
        float scale = entity.getScale() * (entity instanceof Player ? 0.9375f : 1);
        Vector3f world = new Vector3f(-p.x, -(p.y - 1.501f), p.z).mul(scale);
        float body = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
        new Quaternionf().rotationY((180 - body) * Mth.DEG_TO_RAD).transform(world);
        Vec3 offset = new Vec3(world.x, world.y, world.z);
        if (entity.isCrouching()) offset = offset.add(0, -0.125, 0);
        HANDS.put(entity.getId(), new Seen(offset, frame));
    }

    @SubscribeEvent
    public static void onFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
        frame++;
        if (frame % 200 == 0) {
            Minecraft mc = Minecraft.getInstance();
            HANDS.entrySet().removeIf(e -> frame - e.getValue().frame > 100 || mc.level == null || mc.level.getEntity(e.getKey()) == null);
        }
    }

    /** Where {@code entity}'s weapon hand is now, if it has been drawn in the last few frames; otherwise null. */
    public static Vec3 hand(LivingEntity entity, float partial) {
        Seen seen = HANDS.get(entity.getId());
        if (seen == null || frame - seen.frame > 3) return null;
        return entity.getPosition(partial).add(seen.offset);
    }
}
