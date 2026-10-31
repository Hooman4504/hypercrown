package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.gem.CatastropheGem;

/** Public access to each gem's theme colour (the same one the world effects use) for screens and HUD code. */
public final class GemColors {
    private GemColors() {}

    /** RGB in [0, 1]; follows the Developer Workshop tint when one is set. */
    public static float[] rgb(CatastropheGem gem) {
        return Fx.color(gem).clone();
    }

    /** Opaque ARGB int for text and fills. */
    public static int argb(CatastropheGem gem) {
        float[] c = rgb(gem);
        return 0xFF000000 | (Math.round(c[0] * 255) << 16) | (Math.round(c[1] * 255) << 8) | Math.round(c[2] * 255);
    }
}
