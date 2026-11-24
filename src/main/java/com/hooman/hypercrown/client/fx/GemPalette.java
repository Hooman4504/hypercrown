package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.gem.CatastropheGem;

/** Each gem's colour for screens and HUDs: the same one its effects use, retinted by the Developer Workshop if set. */
public final class GemPalette {
    private GemPalette() {}

    /** 0xAARRGGBB with the given alpha (0 to 255). */
    public static int argb(CatastropheGem gem, int alpha) {
        float[] c = Fx.color(gem);
        return (Math.max(0, Math.min(255, alpha)) << 24) | (channel(c[0]) << 16) | (channel(c[1]) << 8) | channel(c[2]);
    }

    /** The colour mixed toward white by {@code amount} (0 to 1). */
    public static int light(CatastropheGem gem, double amount, int alpha) {
        float[] c = Fx.mix(Fx.color(gem), Fx.WHITE, amount);
        return (Math.max(0, Math.min(255, alpha)) << 24) | (channel(c[0]) << 16) | (channel(c[1]) << 8) | channel(c[2]);
    }

    private static int channel(float value) {
        return Math.max(0, Math.min(255, Math.round(value * 255)));
    }
}
