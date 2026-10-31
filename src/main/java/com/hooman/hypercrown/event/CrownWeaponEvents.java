package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;

/** Forging progress, as logged when a weapon is taken from the Crown Forge. */
public final class CrownWeaponEvents {
    private CrownWeaponEvents() {}

    public enum ForgingStage {
        INITIATE,
        HEAT_TEMPER,
        INCARNATE_FORM,
        FINAL_BINDING
    }

    public static void triggerEvent(ForgingStage stage, String weaponName) {
        HypercrownMod.LOGGER.info("Forging {}: {}", stage, weaponName);
    }
}
