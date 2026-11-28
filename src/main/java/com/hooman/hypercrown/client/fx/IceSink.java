package com.hooman.hypercrown.client.fx;

import net.minecraft.world.phys.Vec3;

/**
 * Where {@link IceFx}'s shapes go: drawn into the world at once ({@link FxDraw}), or kept as a model of their own to be
 * drawn wherever it is held ({@link IceWeapons}).
 */
interface IceSink {
    /** How much detail to build (the quality setting, 0.45..1). */
    float detail();

    /** How much light reaches a point (0..1). */
    float lightAt(Vec3 p);

    /** One facet: see {@link FxDraw#iceFacet}. */
    void iceFacet(Vec3 a, Vec3 b, Vec3 c, Vec3 normal, float glowA, float glowB, float glowC, float shade, float light, float alpha);

    /** The same, given as plain numbers (for what is built every frame: no objects made for it where the sink needs none). */
    default void iceFacet(double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz,
                          double nx, double ny, double nz, float glowA, float glowB, float glowC, float shade, float light, float alpha) {
        iceFacet(new Vec3(ax, ay, az), new Vec3(bx, by, bz), new Vec3(cx, cy, cz), new Vec3(nx, ny, nz), glowA, glowB, glowC, shade, light, alpha);
    }

    /** {@link #lightAt}, at a point given as plain numbers. */
    default float lightAt(double x, double y, double z) {
        return lightAt(new Vec3(x, y, z));
    }
}
