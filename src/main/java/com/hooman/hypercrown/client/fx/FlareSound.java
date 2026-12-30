package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.HashSet;
import java.util.Set;

/**
 * The Helioscope flare's engine, following the one holding it for as long as its visual lasts: while it charges, a
 * rumble and turbine whine that spool up as the star fills and hold there once it is full; while the ray burns, the roar
 * of a rocket at full burn, easing off at the end. Everyone near hears it, the wielder too.
 */
final class FlareSound extends AbstractTickableSoundInstance {
    /** How loud each starts, which sets how far it carries (16 blocks for each). */
    private static final float CHARGE_VOLUME = 2.5f, ROAR_VOLUME = 4f;
    private static final Set<Integer> PLAYING = new HashSet<>();

    private final int effect, holder, ticks;
    private final boolean roar;
    private int age;

    /** Starts the charge's spool-up for a flare's star effect. */
    static void charge(int effectId, int holderId) {
        if (PLAYING.add(effectId)) Minecraft.getInstance().getSoundManager().play(new FlareSound(effectId, holderId, false, 0));
    }

    /** Starts the roar for a flare's ray effect, which lasts {@code ticks}. */
    static void roar(int effectId, int holderId, int ticks) {
        if (PLAYING.add(effectId)) Minecraft.getInstance().getSoundManager().play(new FlareSound(effectId, holderId, true, ticks));
    }

    private FlareSound(int effect, int holder, boolean roar, int ticks) {
        super(roar ? ModRegistries.HELIO_ROAR.get() : ModRegistries.HELIO_CHARGE.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.effect = effect;
        this.holder = holder;
        this.roar = roar;
        this.ticks = ticks;
        looping = true;
        delay = 0;
        volume = roar ? ROAR_VOLUME : 0.3f;
        pitch = roar ? 0.9f : 0.55f;
        follow();
    }

    private Entity entity() {
        var level = Minecraft.getInstance().level;
        return level == null ? null : level.getEntity(holder);
    }

    private void follow() {
        Entity e = entity();
        if (e == null) return;
        x = e.getX();
        y = e.getEyeY();
        z = e.getZ();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        Entity e = entity();
        if (!GemFxClient.has(effect) || e == null || e.isRemoved() || (roar && age > ticks + 4)) {
            PLAYING.remove(effect);
            stop();
            return;
        }
        age++;
        follow();
        if (roar) {
            // Full at once, a slight surge and sag, easing off over the last half second.
            float fade = Mth.clamp((ticks + 4 - age) / 10f, 0, 1);
            volume = ROAR_VOLUME * fade;
            pitch = 0.9f + 0.04f * Mth.sin(age * 0.7f) - 0.15f * (1 - fade);
        } else {
            // Spooling up as the star fills, then held, throbbing, once it is full.
            float charge = Mth.clamp(age / (float) WeaponTuning.FLARE_CHARGE, 0, 1);
            volume = CHARGE_VOLUME * (0.15f + 0.85f * charge);
            pitch = 0.55f + 0.55f * charge * charge + (charge >= 1 ? 0.03f * Mth.sin(age * 0.9f) : 0);
        }
    }
}
