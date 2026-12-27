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
 * Star Wheel (the Celestial Sapphire's first move): the key throws a spinning star of energy that flies out and curves back
 * ({@link StarWheelEntity}). Pressed again as it comes back to the hand, the key catches it and throws it straight out again,
 * twice as fast and harder, up to {@link CrownTuning#STAR_THROWS} throws; each run back is quicker to react to. Missing a
 * catch lets it fade. The cooldown starts when the run ends, however it ends.
 *
 * <p>With Guiding Light it homes on what the light would guide a shot onto. Thrown from a shooting star it carries the
 * flight's speed, comes back however fast they fly, and each catch gives the flight a burst of speed.</p>
 */
@EventBusSubscriber(modid = com.hooman.hypercrown.HypercrownMod.MODID)
public final class StarWheel {
    private StarWheel() {}

    public enum Result { NONE, THROWN, CAUGHT }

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
            if (!star.catchable(p)) return Result.NONE;
            int next = star.throwNumber() + 1;
            catchBoost(p);
            star.launch(p, next);
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f,
                    0.9f + 0.25f * next);
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1f, 1.2f + 0.15f * next);
            return Result.CAUGHT;
        }
        long left = d.remaining(Ability.STAR_WHEEL, now);
        if (left > 0) {
            p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                    Component.translatable(Ability.STAR_WHEEL.langKey()), CrownHelper.timeLeft(left)), true);
            return Result.NONE;
        }
        star = new StarWheelEntity(p);
        star.launch(p, 1);
        p.serverLevel().addFreshEntity(star);
        STARS.put(p.getUUID(), star);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1f, 1.3f);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 1.2f);
        return Result.THROWN;
    }

    /** A shooting star catching it surges ahead. */
    private static void catchBoost(ServerPlayer p) {
        if (!ShootingStar.active(p) || !p.isFallFlying()) return;
        double speed = Math.min(ShootingStar.TOP, StarWheelEntity.velocity(p).length() + CrownTuning.STAR_FLIGHT_BOOST);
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
