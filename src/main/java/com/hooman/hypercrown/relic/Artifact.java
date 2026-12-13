package com.hooman.hypercrown.relic;

import java.util.Locale;

/**
 * The artifacts omens hand out (see {@link Artifacts}): one-of-a-kind things, almost all used up the moment they are
 * used. Each is its own item.
 */
public enum Artifact {
    /** Full health and food, harmful effects cleared, then regeneration and absorption. */
    GRANDMAS_LAST_COOKIE,
    /** Lightning, eight bolts of it, where you point. */
    POCKET_THUNDERSTORM,
    /** Strength II, Speed II, Haste II and Resistance I for three minutes. */
    THE_UNFAIR_ADVANTAGE,
    /** Skips to tomorrow morning, for everyone, and clears the sky. */
    BOTTLED_TUESDAY,
    /** The next thing you hit within a minute goes very high up. */
    RUBBER_CHICKEN_OF_DESTINY,
    /** Five minutes of the moon's gravity: great jumps, slow falls, no fall damage. */
    DEED_TO_THE_MOON,
    /** Two minutes of everything loose nearby flying to you. */
    SUSPICIOUSLY_LARGE_MAGNET,
    /** Swap places with another player, chosen at random. */
    MIRROR_OF_SOMEBODY_ELSE,
    /** Carried, it saves you from one death. */
    THE_SECOND_OPINION,
    /** One of eight things happens. Some of them are good. */
    CHAOS_DICE,
    /** Makes the gem in your offhand whole: Pristine, every charge back. */
    GEM_GLUE,
    /** For the crown's holder: ten more minutes held, and a full ward. No longer handed out (see {@link #handedOut}). */
    CROWN_POLISH,
    /** One enchantment, one level past its usual maximum: three offered, one picked (see {@link HyperBook}). */
    HYPER_ENCHANTED_BOOK;

    /** Whether omens and Starfall hand it out. Crown Polish was replaced by the Hyper Enchanted Book; those out there still work. */
    public boolean handedOut() { return this != CROWN_POLISH; }

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public static Artifact byId(String id) {
        for (Artifact artifact : values()) if (artifact.id().equals(id)) return artifact;
        return null;
    }
}
