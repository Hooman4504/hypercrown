package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.client.GuidingLightClient;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.CatastropheGem;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Guiding Light's visuals ({@code ability.GuidingLight}): a shaft of light coming down onto its wearer as it starts, then
 * light gathered about their weapon hand while it lasts; each blow landing as a streak of light from the hand and a star
 * flashing where it struck; and, on the wearer's own screen only, a ring of light on whoever their next swing would hit.
 */
final class GuideFxPainters {
    private GuideFxPainters() {}

    private static final Vec3 X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1);

    /** The light about a guided wearer (it follows them): the opening shaft, then a glow and motes at the weapon hand. */
    static void aura(FxDraw d, FxEffect e, float age, float[] a, float[] b, float k) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity entity = mc.level.getEntity(Math.round(e.extra(CrownVisuals.HEADER, -1)));
        if (!(entity instanceof LivingEntity wearer) || wearer.isRemoved() || wearer.isInvisible()) return;
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 feet = wearer.getPosition(partial);
        float[] hot = Fx.mix(a, Fx.WHITE, 0.65);
        float end = Fx.clamp01((e.duration - age) / 12f);
        boolean own = wearer == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();

        // The shaft of light that opens it: down from above onto them, narrowing as it fades, and a ring at their feet.
        if (age < 16) {
            float s = age / 16f;
            float fade = Fx.fade(s);
            double width = 1.3 * (1 - 0.6 * s);
            Vec3 top = feet.add(0, 9, 0);
            if (!own) d.beam(FxLayer.BAND, top, feet, width, a, 0.55f * fade * k, d.time * 0.2f, d.time * 0.2f + 3);
            d.beam(FxLayer.ARC, top, feet, 0.18 * fade, hot, (own ? 0.3f : 0.8f) * fade * k, d.time, d.time + 4);
            double r = 0.4 + 1.6 * Fx.easeOut(s);
            d.ring(FxLayer.BAND, feet, r * 0.8, r, 0.05, a, 0.8f * fade * k, d.time * 0.05f, 40);
        }
        if (own) return; // first person: nothing about their own hand, so it never clouds their view

        // The light gathered about the weapon hand, pulsing, with three motes circling it.
        float yaw = Mth.lerp(partial, wearer.yBodyRotO, wearer.yBodyRot) * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw)), forward = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        boolean rightHanded = !(wearer instanceof Player player) || player.getMainArm() == HumanoidArm.RIGHT;
        // Where the hand was last drawn (so the light follows it through a swing); where it hangs at rest if not drawn lately.
        Vec3 hand = com.hooman.hypercrown.client.HandTracker.hand(wearer, partial);
        if (hand == null) hand = feet.add(right.scale(rightHanded ? 0.4 : -0.4)).add(forward.scale(0.15)).add(0, wearer.getBbHeight() * 0.42, 0);
        float pulse = 0.75f + 0.25f * Mth.sin(d.time * 0.3f);
        float rise = Fx.clamp01(age / 10f);
        float glow = rise * end * k;
        d.billboard(FxLayer.DISC, hand, 0.32 * pulse, hot, 0.6f * glow, d.time * 0.02f);
        d.sphere(FxLayer.BAND, hand, 0.2 + 0.03 * pulse, false, a, 0.4f * glow, d.time * 0.1f, 14);
        for (int i = 0; i < 3; i++) {
            double angle = d.time * 0.15 + i * Math.PI * 2 / 3;
            Vec3 mote = hand.add(Math.cos(angle) * 0.38, Math.sin(angle * 1.3 + i) * 0.16, Math.sin(angle) * 0.38);
            d.billboard(FxLayer.DISC, mote, 0.07, i == 0 ? hot : b, 0.85f * glow, 0);
        }
    }

    /** A guided blow landing at {@code pos}: a streak of light from the hand (aux) and a four-pointed star where it struck. */
    static void hit(FxDraw d, FxEffect e, Vec3 pos, float age, float[] a, float[] b, float k) {
        float[] hot = Fx.mix(a, Fx.WHITE, 0.7);
        float t = age / 8f;
        if (t >= 1) return;
        Vec3 from = e.aux;
        if (from.distanceToSqr(pos) > 1e-4 && from.distanceToSqr(pos) < 40 * 40) {
            Vec3 tail = from.lerp(pos, Fx.clamp01(t * 1.5));
            float fade = Fx.fade(t);
            d.beam(FxLayer.BAND, tail, pos, 0.4 * fade, a, 0.55f * fade * k, d.time * 0.3f, d.time * 0.3f + 2);
            d.beam(FxLayer.ARC, tail, pos, 0.08, hot, 0.95f * fade * k, d.time, d.time + 2);
        }
        // The star: bright at once, then shrinking away.
        float flare = t < 0.12f ? t / 0.12f : Fx.fade((t - 0.12f) / 0.88f);
        Vec3 toCamera = d.camera().subtract(pos);
        if (toCamera.lengthSqr() < 1e-4) return;
        toCamera = toCamera.normalize();
        Vec3 across = toCamera.cross(new Vec3(0, 1, 0));
        if (across.lengthSqr() < 1e-4) across = X;
        across = across.normalize();
        Vec3 up = across.cross(toCamera).normalize();
        double length = 0.95 * flare;
        float alpha = flare * k * d.flash;
        d.beam(FxLayer.ARC, pos.subtract(across.scale(length)), pos.add(across.scale(length)), 0.09 * flare, hot, alpha, 0, 1);
        d.beam(FxLayer.ARC, pos.subtract(up.scale(length * 1.25)), pos.add(up.scale(length * 1.25)), 0.09 * flare, hot, alpha, 0, 1);
        Vec3 diagA = across.add(up).normalize(), diagB = across.subtract(up).normalize();
        d.beam(FxLayer.ARC, pos.subtract(diagA.scale(length * 0.45)), pos.add(diagA.scale(length * 0.45)), 0.06 * flare, a, alpha * 0.8f, 0, 1);
        d.beam(FxLayer.ARC, pos.subtract(diagB.scale(length * 0.45)), pos.add(diagB.scale(length * 0.45)), 0.06 * flare, a, alpha * 0.8f, 0, 1);
        d.billboard(FxLayer.DISC, pos, 0.5 * flare, hot, alpha, 0);
    }

    /**
     * On the guided wearer's own screen only: a ring of light about whoever their next swing would hit, at their feet and
     * about their middle, so they can see whom the light has picked.
     */
    static void mark(FxDraw d, float partial) {
        LivingEntity target = GuidingLightClient.mark();
        if (target == null || target.isRemoved()) return;
        float[] a = Fx.color(CatastropheGem.CELESTIAL_SAPPHIRE), hot = Fx.mix(a, Fx.WHITE, 0.6);
        Vec3 feet = target.getPosition(partial);
        double r = target.getBbWidth() * 0.75 + 0.3;
        float pulse = 0.8f + 0.2f * Mth.sin(d.time * 0.25f);
        d.ring(FxLayer.BAND, feet, r * 0.8, r, 0.04, a, 0.8f * pulse, d.time * 0.05f, 40);
        d.ring(FxLayer.ARC, feet, r * 0.93, r, 0.05, hot, 0.6f * pulse, d.time * 0.05f, 40);
        double bob = target.getBbHeight() * (0.45 + 0.08 * Mth.sin(d.time * 0.12f));
        d.hoopFront(FxLayer.BAND, feet.add(0, bob, 0), X, Z, r * 0.92, r * 1.0, hot, 0.35f * pulse, d.time * 0.08f, 36);
    }
}
