package com.hooman.hypercrown.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Per-player visual settings (config/hypercrown-client.toml), editable from the Mods screen. These only change how
 * gem effects look on this client; they never affect gameplay.
 */
public final class HypercrownClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue SHADER_EFFECTS, SCREEN_EFFECTS, IMPACT_FRAMES;
    public static final ModConfigSpec.DoubleValue FLASH_INTENSITY, CAMERA_SHAKE, EFFECT_BRIGHTNESS;
    public static final ModConfigSpec.EnumValue<Quality> QUALITY;

    public enum Quality { LOW, MEDIUM, HIGH }

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Catastrophe gem visuals. These settings affect only this client.").push("gemVisuals");
        SHADER_EFFECTS = b.comment("Draw gem effects (rings, beams, blasts, zones) with Hypercrown's shaders.",
                "If false, gems show no mod visuals; sounds and warnings still play.").define("shaderEffects", true);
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

    public static Quality quality() {
        try { return QUALITY.get(); } catch (RuntimeException e) { return Quality.HIGH; }
    }
}
