package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.entity.StarWheelEntity;
import com.hooman.hypercrown.network.ModNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Star Wheel (the Celestial Sapphire's first move): the key throws a spinning star of energy that flies out and comes back
 * ({@link StarWheelEntity}), bouncing off what it meets. Pressed again while it is out, the key opens a short catch window: if
 * the star reaches them before it closes (a window shorter each throw), it is struck straight back out, faster and harder, up to
 * {@link CrownTuning#STAR_THROWS} throws. Pressed too soon, the window closes first and the star fizzles out at the hand. The cooldown starts when the run ends, however it ends.
 *
 * <p>With Guiding Light it homes on what the light would guide a shot onto. Thrown from a shooting star in flight it is a
 * comet instead ({@link StarWheelEntity#launchComet}): it takes all their speed, stopping them dead, and fires straight
 * ahead faster for it, bursting in a shockwave on what it meets and never coming back. (A star already out when the
 * flight starts still carries the flight's speed when struck back, and each strike back gives the flight a burst.)</p>
 */
@EventBusSubscriber(modid = com.hooman.hypercrown.HypercrownMod.MODID)
public final class StarWheel {
    private StarWheel() {}

    public enum Result { NONE, THROWN, ARMED, CAUGHT }

    private static final Map<UUID, StarWheelEntity> STARS = new HashMap<>();

    /** The star a player has out, or null. */
    public static @Nullable StarWheelEntity star(ServerPlayer p) {
        StarWheelEntity star = STARS.get(p.getUUID());
        if (star != null && star.isRemoved()) {
            STARS.remove(p.getUUID());
            return null;
        }
        return star;
    }

    /** The key: throws a star, or catches the one coming back and throws it again. */
    public static Result use(ServerPlayer p, CrownPlayerData d, long now) {
        StarWheelEntity star = star(p);
        if (star != null) {
            if (star.state() == StarWheelEntity.HELD) {
                rethrow(p, star); // a late press, while it waits at the hand
                return Result.CAUGHT;
            }
            if (!star.openWindow()) return Result.NONE;
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_CLUSTER_STEP, SoundSource.PLAYERS, 0.8f, 1.8f);
            return Result.ARMED;
        }
        long left = d.remaining(Ability.STAR_WHEEL, now);
        if (left > 0) {
            p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                    Component.translatable(Ability.STAR_WHEEL.langKey()), CrownHelper.timeLeft(left)), true);
            return Result.NONE;
        }
        star = new StarWheelEntity(p);
        if (ShootingStar.active(p) && p.isFallFlying()) {
            // From a shooting star in flight: a comet, taking all their speed (they stop dead) and never coming back.
            double flight = StarWheelEntity.flight(p).length();
            star.launchComet(p, flight);
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true; // the flight is the player's own game's: it is told they have stopped
            p.serverLevel().addFreshEntity(star);
            STARS.put(p.getUUID(), star);
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.PLAYERS, 1.2f, 1.4f);
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.2f, 0.7f);
            return Result.THROWN;
        }
        star.launch(p, 1);
        p.serverLevel().addFreshEntity(star);
        STARS.put(p.getUUID(), star);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1f, 1.3f);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 1.2f);
        return Result.THROWN;
    }

    /**
     * Met inside the catch window: struck straight back out where they look, faster and harder, from where it is (a parry,
     * not a catch and a throw: so no throwing sound, only a ringing strike).
     */
    public static void rethrow(ServerPlayer p, StarWheelEntity star) {
        int next = star.throwNumber() + 1;
        catchBoost(p);
        star.launch(p, next);
        var level = p.serverLevel();
        level.playSound(null, star.getX(), star.getY(), star.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.9f, 0.9f + 0.25f * next);
        level.playSound(null, star.getX(), star.getY(), star.getZ(), SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 1f, 1.6f + 0.1f * next);
        // A small burst a block out along the new throw (at the hand itself it would fill its thrower's view).
        var at = star.position().add(p.getLookAngle().scale(1.2));
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, at.x, at.y, at.z, 4, 0.05, 0.05, 0.05, 0.04);
    }

    /** A shooting star catching it surges ahead. */
    private static void catchBoost(ServerPlayer p) {
        if (!ShootingStar.active(p) || !p.isFallFlying()) return;
        double speed = Math.min(ShootingStar.TOP, StarWheelEntity.flight(p).length() + CrownTuning.STAR_FLIGHT_BOOST);
        Vec3 look = p.getLookAngle();
        p.setDeltaMovement(look.scale(speed));
        p.hurtMarked = true; // the flight is the player's own game's: it is told of the new speed
    }

    /** A run has ended (caught after its last throw, missed, or the star is gone): its cooldown starts. Once per star. */
    public static void finished(ServerPlayer p, StarWheelEntity star, boolean caught) {
        if (STARS.get(p.getUUID()) != star) return;
        STARS.remove(p.getUUID());
        CrownPlayerData d = CrownHelper.data(p);
        long now = CrownHelper.serverTime(p);
        d.startCooldown(Ability.STAR_WHEEL, now, ActiveAbilities.cooldown(p, Ability.STAR_WHEEL));
        ModNetwork.syncTo(p);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        STARS.clear();
    }
}
