package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The starter screen's music: an ambient loop made for it (tools/soundgen/starter_music.py), on the Music volume. It
 * fades in when the screen opens and out when it closes, and the game's own music keeps quiet while it plays.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class StarterMusic extends AbstractTickableSoundInstance {
    private static final SoundEvent TRACK = SoundEvent.createVariableRangeEvent(HypercrownMod.id("music.starter"));
    /** Seconds to fade in, and out. */
    private static final float FADE_IN = 3f, FADE_OUT = 2f;
    private static @Nullable StarterMusic playing;

    private float level;

    private StarterMusic() {
        super(TRACK, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
        looping = true;
        delay = 0;
        relative = true;
        attenuation = Attenuation.NONE;
        volume = 0.001f;
    }

    /** Starts it, unless it is already playing (or still fading out, in which case it comes back up). */
    public static void start() {
        Minecraft mc = Minecraft.getInstance();
        if (playing != null && !playing.isStopped() && mc.getSoundManager().isActive(playing)) return;
        mc.getMusicManager().stopPlaying();
        playing = new StarterMusic();
        mc.getSoundManager().play(playing);
    }

    @Override
    public boolean canStartSilent() { return true; }

    @Override
    public void tick() {
        boolean open = Minecraft.getInstance().screen instanceof StarterGemScreen;
        level += open ? 1 / (FADE_IN * 20) : -1 / (FADE_OUT * 20);
        level = Math.max(0, Math.min(1, level));
        volume = Math.max(0.001f, level * level);
        if (!open && level <= 0) {
            stop();
            if (playing == this) playing = null;
        }
    }

    /** The game's music stays away while this plays. */
    @SubscribeEvent
    public static void onSelectMusic(SelectMusicEvent event) {
        if (playing != null && !playing.isStopped()) event.setMusic(null);
    }
}
