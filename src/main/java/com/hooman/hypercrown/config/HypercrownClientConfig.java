package com.hooman.hypercrown.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Per-player visual settings (config/hypercrown-client.toml), editable from the Mods screen. These only change how
 * gem effects look on this client; they never affect gameplay.
 */
public final class HypercrownClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue SHADER_EFFECTS, SCREEN_EFFECTS, IMPACT_FRAMES, ICE_WEAPONS_WITH_SHADER_PACKS;
    public static final ModConfigSpec.DoubleValue FLASH_INTENSITY, CAMERA_SHAKE, EFFECT_BRIGHTNESS, DIALOGUE_CLICK;
    public static final ModConfigSpec.EnumValue<Quality> QUALITY;
    public static final ModConfigSpec.BooleanValue CROWN_AURA_FIRST_PERSON, CROWN_GEM_BAR, GEM_STANDS, GEM_AURAS, TRIM_BLOOM;

    public enum Quality { LOW, MEDIUM, HIGH }

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Catastrophe gem visuals. These settings affect only this client.").push("gemVisuals");
        SHADER_EFFECTS = b.comment("Draw gem effects (rings, beams, blasts, zones, and the light of gem auras) with Hypercrown's shaders.",
                "If false, gems show no mod visuals (auras keep only their solid parts); sounds and warnings still play.").define("shaderEffects", true);
        SCREEN_EFFECTS = b.comment("Allow brief screen-space accents: impact flash, heat shimmer, Time Quartz desaturation.")
                .define("screenEffects", true);
        IMPACT_FRAMES = b.comment("Allow impact frames: for an instant after a forged weapon's biggest blows, the screen turns to stark black and white.",
                "They flash hard, so they are also off whenever screenEffects is off or flashIntensity is below 0.5.")
                .define("impactFrames", true);
        FLASH_INTENSITY = b.comment("Scales impact flashes, both on screen and the bright cores in the world (0 = no flashes).")
                .defineInRange("flashIntensity", 1.0, 0.0, 1.0);
        CAMERA_SHAKE = b.comment("Scales camera shake from gems (0 = no shake).").defineInRange("cameraShake", 1.0, 0.0, 1.0);
        EFFECT_BRIGHTNESS = b.comment("Overall brightness of gem effects.").defineInRange("effectBrightness", 1.0, 0.25, 1.5);
        QUALITY = b.comment("Geometry detail of gem effects. LOW uses fewer segments, ember streaks and arcs.")
                .defineEnum("quality", Quality.HIGH);
        ICE_WEAPONS_WITH_SHADER_PACKS = b.comment("Draw the Frost Topaz's ice weapons (Glaciate's hammer, spear and shield, the Permafrost Bow) as 3D ice",
                "while a shader pack is on, as the rest of its ice is: drawn over the pack's finished picture (held in first person, just",
                "before the HUD). If false, they show their flat icons under a shader pack. Without a shader pack they are always 3D.")
                .define("iceWeaponsWithShaderPacks", true);
        b.pop();
        b.comment("The Hypercrown on this client.").push("crown");
        CROWN_AURA_FIRST_PERSON = b.comment("Draw your own crown's aura around you in first person. Off by default, so it never gets in the way of your view;",
                "you always see it in third person, and other players always see it.").define("auraInFirstPerson", false);
        CROWN_GEM_BAR = b.comment("Show the Hypercrown's gem bar on the left of the screen: its gems, the one it is switched to, and that gem's moves.")
                .define("gemBar", true);
        b.pop();
        b.comment("What an enhanced gem in the offhand calls up around its holder (only for show). The gem look key cycles these in game.")
                .push("enhancedGems");
        GEM_AURAS = b.comment("Draw gem auras: effects in the gem's theme around its holder, yours and everyone else's (and the aura of the gem a",
                "Hypercrown is switched to).").define("auras", true);
        GEM_STANDS = b.comment("Draw gem stands: a figure of the gem looming behind its holder's shoulder, yours and everyone else's.")
                .define("stands", false);
        b.pop();
        b.comment("Neon armor trims (put on at a smithing table with a Glow Ink Sac).").push("trims");
        TRIM_BLOOM = b.comment("Draw a glow (bloom) around neon trims. Off, they still light up. Always off while an Iris shader pack is in use.")
                .define("trimBloom", true);
        b.pop();
        b.comment("Messages to you alone, above the hotbar.").push("dialogue");
        DIALOGUE_CLICK = b.comment("Volume of the click as one appears (0 = none).").defineInRange("clickVolume", 0.5, 0.0, 1.0);
        b.pop();
        SPEC = b.build();
    }

    private HypercrownClientConfig() {}

    /** Safe read for render code: falls back to the default if the config is not loaded yet. */
    public static double get(ModConfigSpec.DoubleValue value, double fallback) {
        try { return value.get(); } catch (RuntimeException e) { return fallback; }
    }

    public static boolean get(ModConfigSpec.BooleanValue value, boolean fallback) {
        try { return value.get(); } catch (RuntimeException e) { return fallback; }
    }

    /** Sets whether auras and stands are drawn, and saves it (for the gem look key). */
    public static void setGemLook(boolean auras, boolean stands) {
        try {
            GEM_AURAS.set(auras);
            GEM_STANDS.set(stands);
            GEM_AURAS.save();
        } catch (RuntimeException ignored) { } // config not loaded yet
    }

    public static Quality quality() {
        try { return QUALITY.get(); } catch (RuntimeException e) { return Quality.HIGH; }
    }
}
