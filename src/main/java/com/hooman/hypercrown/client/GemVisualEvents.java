package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.minecraft.client.Minecraft;

@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class GemVisualEvents {
    private static int shakeTicks;
    private static float shakeStrength;
    private static long frame;

    private GemVisualEvents() {
    }

    /** Server-requested shake, scaled by the player's cameraShake setting (0 turns it off). */
    public static void shake(int ticks, float strength) {
        float scale = (float) com.hooman.hypercrown.config.HypercrownClientConfig.get(
                com.hooman.hypercrown.config.HypercrownClientConfig.CAMERA_SHAKE, 1.0);
        if (scale <= 0) return;
        shakeTicks = Math.max(shakeTicks, ticks);
        shakeStrength = Math.max(shakeStrength, strength * scale);
    }

    private static long punchAt;
    private static float punchStrength;

    /**
     * A blast's shake: one sharp jolt (the view kicked up and to a side, springing back within a quarter of a second),
     * then a low rumble that dies away over about a second. Scaled by the cameraShake setting; a weaker blast doesn't
     * cut short a stronger one still going.
     */
    public static void punch(float strength) {
        float scale = (float) com.hooman.hypercrown.config.HypercrownClientConfig.get(
                com.hooman.hypercrown.config.HypercrownClientConfig.CAMERA_SHAKE, 1.0);
        if (scale <= 0 || strength <= 0) return;
        float now = punchNow();
        if (now < 1.2f && punchStrength * (1 - now / 1.2f) > strength * scale) return;
        punchAt = System.nanoTime();
        punchStrength = strength * scale;
    }

    private static float punchNow() { return (System.nanoTime() - punchAt) / 1e9f; }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (shakeTicks > 0) {
            shakeTicks--;
            shakeStrength *= 0.975f;
        } else shakeStrength = 0;
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (Minecraft.getInstance().screen != null) return;
        float s = punchNow();
        if (punchStrength > 0 && s < 1.4f) {
            // The jolt: a damped spring, kicked once. The rumble: uneven low shaking that eases off.
            float kick = punchStrength * 3.2f * (float) (Math.exp(-s * 13) * Math.cos(s * 34));
            float rumble = punchStrength * 0.55f * (float) Math.exp(-s * 3.2) * (1 - s / 1.4f);
            double n1 = Math.sin(s * 71) + 0.6 * Math.sin(s * 113 + 1.3), n2 = Math.sin(s * 83 + 2.1) + 0.6 * Math.sin(s * 127 + 0.4);
            event.setPitch(event.getPitch() - kick + (float) n1 * rumble);
            event.setYaw(event.getYaw() + kick * 0.35f + (float) n2 * rumble);
            event.setRoll(event.getRoll() + kick * 0.5f + (float) (Math.sin(s * 59 + 0.7)) * rumble * 0.6f);
        }
        if (shakeTicks <= 0 || shakeStrength <= 0) return;
        frame++;
        double phase = frame * 2.73;
        float amount = shakeStrength * 1.25f;
        event.setYaw(event.getYaw() + (float) Math.sin(phase) * amount);
        event.setPitch(event.getPitch() + (float) Math.cos(phase * 1.31) * amount);
        event.setRoll(event.getRoll() + (float) Math.sin(phase * 0.77) * amount * 0.6f);
    }
}
