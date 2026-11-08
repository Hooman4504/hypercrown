package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/** What a player hears and reads when an Event Horizon has them: a beep, and a line over the hotbar. Heard by the target alone. */
public final class MissileWarning {
    private MissileWarning() {}

    /** Ticks between beeps for a missile this far away: a slow pulse at range, a near-solid tone as it arrives. */
    public static int interval(double distance) {
        return (int) Math.max(2, Math.min(WeaponTuning.WARNING_SLOWEST, Math.round(distance / WeaponTuning.WARNING_RANGE_PER_TICK)));
    }

    /** Pitch for a missile this far away: it climbs as the missile closes. */
    public static float pitch(double distance) {
        return 0.9f + 0.8f * (float) (1 - Math.min(1, distance / WeaponTuning.WARNING_PITCH_RANGE));
    }

    public static void beep(ServerPlayer target, float pitch) {
        target.playNotifySound(ModRegistries.MISSILE_BEEP.get(), SoundSource.PLAYERS, 1f, pitch);
    }

    /** The seeker holds this player: a slow beep and who is aiming. */
    public static void locked(ServerPlayer target, Entity by, int age) {
        if (age % WeaponTuning.WARNING_SLOWEST != 0) return;
        beep(target, 0.9f);
        target.displayClientMessage(Component.translatable("message.hypercrown.horizon_locked", by.getDisplayName()), true);
    }

    /** A missile is on its way to this player. Returns true if it beeped, which resets the missile's count. */
    public static boolean incoming(ServerPlayer target, Entity missile, double distance, int sinceBeep) {
        if (missile.tickCount % 4 == 0)
            target.displayClientMessage(Component.translatable("message.hypercrown.horizon_incoming", Math.round(distance)), true);
        if (sinceBeep < interval(distance)) return false;
        beep(target, pitch(distance));
        return true;
    }
}
