package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.ability.ShootingStar;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.HashSet;
import java.util.Set;

/**
 * The rush of a shooting star's flight, following the flier for as long as their glow lasts (Shooting Star's crown visual):
 * silent on the ground, and louder and higher the faster they fly. Everyone near hears it, the flier too; since it comes
 * from the glow, it is heard in a replay as well.
 */
final class StarFlightSound extends AbstractTickableSoundInstance {
    /** How loud it starts, which sets how far it carries (16 blocks for each), and so is heard from 48 blocks. */
    private static final float RANGE_VOLUME = 3f;
    /** Each flier's glow, by effect id, that already has its sound. */
    private static final Set<Integer> PLAYING = new HashSet<>();

    private final int effect, flier;
    private float loud;

    /** Starts the sound for a shooting star's glow, if it has none yet. */
    static void start(int effectId, int flierId) {
        if (!PLAYING.add(effectId)) return;
        Minecraft.getInstance().getSoundManager().play(new StarFlightSound(effectId, flierId));
    }

    private StarFlightSound(int effect, int flier) {
        super(ModRegistries.STAR_FLIGHT.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.effect = effect;
        this.flier = flier;
        looping = true;
        delay = 0;
        volume = RANGE_VOLUME;
        pitch = 0.8f;
        Entity e = entity();
        if (e != null) {
            x = e.getX();
            y = e.getY() + e.getBbHeight() / 2;
            z = e.getZ();
        }
    }

    private Entity entity() {
        var level = Minecraft.getInstance().level;
        return level == null ? null : level.getEntity(flier);
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        Entity e = entity();
        if (!GemFxClient.has(effect) || e == null || e.isRemoved()) {
            PLAYING.remove(effect);
            stop();
            return;
        }
        x = e.getX();
        y = e.getY() + e.getBbHeight() / 2;
        z = e.getZ();
        double speed = e.position().subtract(e.xo, e.yo, e.zo).length();
        boolean flying = e instanceof Player p && p.isFallFlying();
        // From a quiet rush at gliding speed up to full at the top speed; nothing at all off the wing.
        float fast = (float) Mth.clamp((speed - 0.3) / (ShootingStar.TOP - 0.3), 0, 1);
        float target = flying ? 0.3f + 0.7f * (float) Math.sqrt(fast) : 0f;
        loud += (target - loud) * (target > loud ? 0.25f : 0.15f);
        volume = loud;
        pitch = 0.78f + 0.5f * fast;
    }
}
