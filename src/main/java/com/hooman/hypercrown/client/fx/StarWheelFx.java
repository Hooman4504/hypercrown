package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.entity.StarWheelEntity;
import com.hooman.hypercrown.gem.CatastropheGem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * Star Wheel's star, seen and heard by everyone near ({@link StarWheelEntity}): a spinning five-pointed star of sapphire
 * light with a white-hot heart, a streak of light behind it, spinning faster and burning whiter with each throw of a run.
 * Coming back within reach of a catch, a ring closes on it for its thrower (the moment to press the key); waiting at the
 * hand, it pulses. A hum follows it, higher with each throw.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class StarWheelFx {
    private StarWheelFx() {}

    private static final float[] SAPPHIRE = Fx.color(CatastropheGem.CELESTIAL_SAPPHIRE);
    private static final float[] ICE = Fx.mix(SAPPHIRE, Fx.WHITE, 0.55);
    private static final int TRAIL = 7;

    /** Where each star was these last ticks, newest last, for its streak. */
    private static final Map<Integer, ArrayDeque<Vec3>> TRAILS = new HashMap<>();
    private static final Map<Integer, Hum> HUMS = new HashMap<>();

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            TRAILS.clear();
            HUMS.clear();
            return;
        }
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof StarWheelEntity star)) continue;
            seen.add(star.getId());
            ArrayDeque<Vec3> trail = TRAILS.computeIfAbsent(star.getId(), id -> new ArrayDeque<>());
            if (star.state() == StarWheelEntity.HELD) trail.clear();
            trail.addLast(star.position());
            while (trail.size() > TRAIL) trail.removeFirst();
            Hum hum = HUMS.get(star.getId());
            if (hum == null || hum.isStopped()) {
                hum = new Hum(star);
                HUMS.put(star.getId(), hum);
                mc.getSoundManager().play(hum);
            }
        }
        TRAILS.keySet().retainAll(seen);
        HUMS.keySet().retainAll(seen);
    }

    /** Every star in sight, drawn with the other gem effects. */
    static void paint(FxDraw d, ClientLevel level, Camera camera, float partial) {
        Vec3 eye = camera.getPosition();
        Minecraft mc = Minecraft.getInstance();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof StarWheelEntity star)) continue;
            Vec3 at = star.getPosition(partial);
            if (at.distanceToSqr(eye) > 128 * 128 || !d.visible(at, 2)) continue;
            int number = star.throwNumber();
            float heat = (number - 1) / (float) Math.max(1, CrownTuning.STAR_THROWS - 1); // 0 on the first throw, 1 on the last
            float[] edge = Fx.mix(SAPPHIRE, ICE, heat * 0.6f);
            float[] hot = Fx.mix(ICE, Fx.WHITE, 0.5f + 0.5f * heat);
            boolean held = star.state() == StarWheelEntity.HELD;
            double size = (held ? 0.32 : 0.5) * (1 + 0.15 * heat);
            float spin = (star.tickCount + partial) * (0.55f + 0.3f * number);

            // Its streak: from where it was a few ticks ago up to where it is now, thinning and fading toward the tail.
            ArrayDeque<Vec3> trail = TRAILS.get(star.getId());
            if (trail != null && trail.size() > 1 && !held) {
                Vec3[] points = trail.toArray(new Vec3[0]);
                points[points.length - 1] = at;
                for (int i = 1; i < points.length; i++) {
                    float f = i / (float) (points.length - 1);
                    if (points[i - 1].distanceToSqr(points[i]) < 1e-4) continue;
                    d.taperedBeam(FxLayer.BAND, points[i - 1], points[i], size * 0.5 * (f - 0.15), size * 0.5 * f, edge, 0.55f * f, d.time * 0.1f, d.time * 0.1f + 1);
                }
            }

            // The star: five long points and five short between, in the plane facing the viewer, spinning.
            Vec3 toEye = eye.subtract(at);
            if (toEye.lengthSqr() < 1e-6) continue;
            Vec3[] across = basis(toEye.normalize());
            for (int i = 0; i < 10; i++) {
                double angle = spin + i * Math.PI / 5;
                boolean point = i % 2 == 0;
                Vec3 out = across[0].scale(Math.cos(angle)).add(across[1].scale(Math.sin(angle)));
                Vec3 tip = at.add(out.scale(size * (point ? 1.0 : 0.5)));
                d.taperedBeam(FxLayer.ARC, at, tip, size * (point ? 0.34 : 0.22), 0.0, point ? hot : edge, 0.95f * d.flash, 0, 1);
            }
            d.billboard(FxLayer.DISC, at, size * 0.6, hot, d.flash, -spin * 0.3f);
            d.billboard(FxLayer.DISC, at, size * 2.6, edge, 0.45f * d.flash, spin * 0.1f);

            // For its thrower: a ring closing on it when a catch would take, and a pulse while it waits at the hand.
            if (star.getOwner() == mc.player) {
                if (held) {
                    float pulse = 0.5f + 0.5f * (float) Math.sin(d.time * 1.4);
                    d.hoop(FxLayer.BAND, at, across[0], across[1], size * 1.4, size * 1.7, Fx.WHITE, 0.4f + 0.5f * pulse, d.time * 0.2f, 32);
                } else if (star.state() == StarWheelEntity.BACK && mc.player != null && near(star, mc.player, partial)) {
                    d.hoop(FxLayer.BAND, at, across[0], across[1], size * 1.5, size * 1.85, Fx.WHITE, 0.85f, d.time * 0.2f, 32);
                }
            }
        }
    }

    /** Whether a star on its way back is within catching distance of its thrower's hand (as the server judges, near enough). */
    private static boolean near(StarWheelEntity star, Entity owner, float partial) {
        double distance = star.getPosition(partial).distanceTo(StarWheelEntity.hand((net.minecraft.world.entity.LivingEntity) owner));
        double speed = star.getDeltaMovement().length();
        return distance <= CrownTuning.STAR_CATCH_REACH || distance <= speed * CrownTuning.STAR_CATCH_TICKS;
    }

    private static Vec3[] basis(Vec3 axis) {
        Vec3 reference = Math.abs(axis.y) > 0.94 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = axis.cross(reference).normalize();
        return new Vec3[]{right, right.cross(axis).normalize()};
    }

    /** The star's hum, following it, higher with each throw; it stops when the star is gone. */
    private static final class Hum extends AbstractTickableSoundInstance {
        private final StarWheelEntity star;

        Hum(StarWheelEntity star) {
            super(SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.star = star;
            looping = true;
            delay = 0;
            volume = 0.9f;
            pitch = 1.6f;
            x = star.getX();
            y = star.getY();
            z = star.getZ();
        }

        @Override
        public void tick() {
            if (star.isRemoved()) {
                stop();
                return;
            }
            x = star.getX();
            y = star.getY();
            z = star.getZ();
            pitch = Math.min(2f, 1.4f + 0.15f * star.throwNumber());
        }

        @Override
        public boolean canStartSilent() { return true; }
    }
}
