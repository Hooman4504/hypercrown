package com.hooman.hypercrown.client.fx;

/** Shader families used by gem effects. */
enum FxLayer {
    /** Additive soft band: rings, fronts, beams, rims. */
    BAND,
    /** Additive electric core: lightning, rails, the orbital column. */
    ARC,
    /** Additive radial disc: flashes, cores, sun discs, engraved faces. */
    DISC,
    /** Alpha-blended billowing volume: plumes, rifts, funnels, scorch. */
    SMOKE,
    /** Alpha-blended tear in space: the Void Emerald's opening (see {@link FxDraw#lens}). */
    RIFT
}
