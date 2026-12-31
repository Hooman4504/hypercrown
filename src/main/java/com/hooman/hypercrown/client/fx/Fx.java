package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.client.DeveloperToolClient;
import com.hooman.hypercrown.dev.DeveloperWorkspace;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.CraterProfile;

/** Small math and colour helpers for gem effect painters. */
public final class Fx {
    private Fx() {}

    static float clamp01(double v) { return (float) Math.max(0, Math.min(1, v)); }
    static float easeOut(double t) { double c = clamp01(t); return (float) (1 - Math.pow(1 - c, 3)); }
    static float easeIn(double t) { double c = clamp01(t); return (float) (c * c); }
    /** 1 at t=0 falling to 0 at t=1. */
    static float fade(double t) { return 1 - clamp01(t); }
    /** Rises over [0, in] and falls over [out, 1]. */
    static float window(double t, double in, double out) {
        if (t < 0 || t > 1) return 0;
        float up = in <= 0 ? 1 : clamp01(t / in);
        float down = out >= 1 ? 1 : clamp01((1 - t) / (1 - out));
        return Math.min(up, down);
    }
    static double unit(long seed, int a, int b) { return CraterProfile.unit(seed, a, b); }

    static float[] rgb(double r, double g, double b) { return new float[]{(float) r, (float) g, (float) b}; }
    static float[] mix(float[] a, float[] b, double t) {
        float f = clamp01(t);
        return new float[]{a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f};
    }

    static final float[] WHITE = rgb(1, 1, 1);

    /**
     * The gem's primary colour. The Developer Workshop's gem profile (synced from the server) can retint it; the
     * defaults match each gem's theme.
     */
    static float[] color(CatastropheGem gem) {
        DeveloperWorkspace.VisualEffect profile = DeveloperToolClient.gemVisualProfile(gem);
        if (profile != null) return rgb(profile.red, profile.green, profile.blue);
        return defaultColor(gem);
    }

    /** A gem's colour as 0xRRGGBB. */
    public static int hue(CatastropheGem gem) {
        float[] c = color(gem);
        return (int) (Math.min(1, c[0]) * 255) << 16 | (int) (Math.min(1, c[1]) * 255) << 8 | (int) (Math.min(1, c[2]) * 255);
    }

    static float[] defaultColor(CatastropheGem gem) {
        return switch (gem) {
            case CELESTIAL_SAPPHIRE -> rgb(0.35, 0.62, 1.0);
            case APOCALYPTIC_RUBY -> rgb(1.0, 0.32, 0.08);
            case VOID_EMERALD -> rgb(0.55, 0.18, 1.0);
            case THUNDER_DIAMOND -> rgb(0.45, 0.85, 1.0);
            case FROST_TOPAZ -> rgb(0.55, 0.88, 1.0);
            case SOLAR_OPAL -> rgb(1.0, 0.72, 0.22);
            case SHADOW_AMETHYST -> rgb(0.5, 0.15, 0.85);
            case TECTONIC_JADE -> rgb(0.3, 0.9, 0.45);
            case WIND_SAPPHIRE -> rgb(0.75, 0.92, 1.0);
            case TIME_QUARTZ -> rgb(0.85, 0.78, 1.0);
        };
    }

    /** Developer Workshop intensity (0 disables the gem's visuals); 1 by default. */
    static float intensity(CatastropheGem gem) {
        DeveloperWorkspace.VisualEffect profile = DeveloperToolClient.gemVisualProfile(gem);
        if (profile == null) return 1f;
        if (!profile.enabled) return 0f;
        return (float) Math.max(0, Math.min(2, profile.density));
    }
}
