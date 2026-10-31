package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.world.item.ItemStack;

/**
 * The ten rare gems and their timing. Cooldowns are stored per player. Every number a tooltip shows comes from
 * here or from {@link GemTuning}, so the text cannot drift from the behavior.
 */
public enum CatastropheGem {
    //                  id                    cooldown s  channel t  target block  consumed  charges  radius
    CELESTIAL_SAPPHIRE("celestial_sapphire",  360,        60,        true,         false,    10,      30),
    APOCALYPTIC_RUBY("apocalyptic_ruby",      900,        140,       true,         false,    5,       50),
    VOID_EMERALD("void_emerald",              240,        20,        false,        false,    12,      50),
    THUNDER_DIAMOND("thunder_diamond",        90,         20,        false,        false,    3,       100),
    FROST_TOPAZ("frost_topaz",                600,        40,        false,        false,    20,      18),
    SOLAR_OPAL("solar_opal",                  600,        40,        false,        false,    15,      28),
    SHADOW_AMETHYST("shadow_amethyst",        720,        60,        false,        false,    20,      16),
    TECTONIC_JADE("tectonic_jade",            480,        20,        false,        false,    15,      32),
    WIND_SAPPHIRE("wind_sapphire",            600,        40,        false,        false,    25,      8),
    TIME_QUARTZ("time_quartz",                900,        20,        false,        true,     1,       24);

    private final String id;
    private final int cooldownSeconds;
    private final int channelTicks;
    private final boolean targetBlock;
    private final boolean consumed;
    private final int charges;
    private final int radius;

    CatastropheGem(String id, int cooldownSeconds, int channelTicks, boolean targetBlock, boolean consumed,
                   int charges, int radius) {
        this.id = id;
        this.cooldownSeconds = cooldownSeconds;
        this.channelTicks = channelTicks;
        this.targetBlock = targetBlock;
        this.consumed = consumed;
        this.charges = charges;
        this.radius = radius;
    }

    public String id() { return id; }
    public int cooldownSeconds() { return cooldownSeconds; }
    /** Total channel time before the effect fires (includes the Apocalyptic Ruby's fuse). */
    public int channelTicks() { return channelTicks; }
    public boolean targetBlock() { return targetBlock; }
    public boolean consumed() { return consumed; }
    /** Uses per gem (item durability); 1 for consumed gems. */
    public int charges() { return charges; }
    /** Effect radius used for protection checks, warnings and tooltips (line length for line gems). */
    public int radius() { return radius; }
    public boolean requiresConfirmation() { return this == CELESTIAL_SAPPHIRE || this == APOCALYPTIC_RUBY; }

    /** Only the two "nuke" gems can hurt their own caster, and then only at {@code casterDamageMultiplier}. */
    public boolean harmsCaster() { return this == CELESTIAL_SAPPHIRE || this == APOCALYPTIC_RUBY; }

    /**
     * Zone gems scale duration or radius when enhanced (+25%); the rest scale damage (1.5x). Both get 0.8x cooldown.
     */
    public boolean zoneGem() {
        return this == FROST_TOPAZ || this == SHADOW_AMETHYST || this == WIND_SAPPHIRE || this == TIME_QUARTZ;
    }

    /**
     * Effective cooldown: base x enhanced (0.8) x server multiplier, never below half of the base cooldown, so later
     * modifiers cannot compress it to nothing.
     */
    public int cooldownTicks(boolean enhanced) {
        double ticks = cooldownSeconds * 20.0;
        if (enhanced && HypercrownConfig.GEM_ENHANCEMENTS_ENABLED.get()) ticks *= 0.8;
        ticks *= HypercrownConfig.GEM_COOLDOWN_MULTIPLIER.get();
        return (int) Math.round(Math.max(cooldownSeconds * 10.0, ticks));
    }

    public ItemStack stack() {
        return new ItemStack(ModRegistries.CATASTROPHE_GEMS.get(this).get());
    }

    public static CatastropheGem byId(String id) {
        for (CatastropheGem gem : values()) if (gem.id.equals(id)) return gem;
        return null;
    }
}
