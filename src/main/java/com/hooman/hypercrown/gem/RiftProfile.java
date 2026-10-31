package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.weapon.WeaponTuning;

/**
 * The numbers that make one kind of rift: the Void Emerald's long, block-swallowing cut, or the Void Reaper's short,
 * fast slash. Lengths are in blocks and speed in blocks per tick. Server and client read the same profile, so the
 * damage always matches what is drawn.
 */
public record RiftProfile(double length, double speed, double start, double halfWidth, double halfHeight,
                          double openDistance, double damage, double pullRadius, double pull, boolean cutsTerrain,
                          int scarTicks) {
    public static final RiftProfile GEM = new RiftProfile(GemTuning.VOID_LENGTH, GemTuning.VOID_SPEED, GemTuning.VOID_START,
            GemTuning.VOID_HALF_WIDTH, GemTuning.VOID_HALF_HEIGHT, GemTuning.VOID_OPEN_DISTANCE, GemTuning.VOID_DAMAGE,
            GemTuning.VOID_PULL_RADIUS, GemTuning.VOID_PULL, true, GemTuning.VOID_SCAR_TICKS);
    public static final RiftProfile SLASH = new RiftProfile(WeaponTuning.SLASH_LENGTH, WeaponTuning.SLASH_SPEED, WeaponTuning.SLASH_START,
            WeaponTuning.SLASH_HALF_WIDTH, WeaponTuning.SLASH_HALF_HEIGHT, WeaponTuning.SLASH_OPEN_DISTANCE, WeaponTuning.SLASH_DAMAGE,
            WeaponTuning.SLASH_PULL_RADIUS, WeaponTuning.SLASH_PULL, false, WeaponTuning.SLASH_SCAR_TICKS);

    /** How far open the rift is after travelling {@code s} blocks (0..1). */
    public double openness(double s) {
        return 0.35 + 0.65 * Math.max(0, Math.min(1, s / openDistance));
    }

    public double halfWidth(double s) { return halfWidth * openness(s); }
    public double halfHeight(double s) { return halfHeight * openness(s); }
}
