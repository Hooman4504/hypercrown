package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.fx.AuraLight;
import com.hooman.hypercrown.client.fx.AuraLight.Style;
import com.mojang.blaze3d.vertex.PoseStack;

/**
 * The Solar Opal's aura, the Dawn Regent's sun: a sunburst behind its holder's head from whatever side they are seen,
 * long rays and short turning slowly about a ring of gold, their tips shifting through the opal's colours, a warm glow
 * standing up behind them and motes rising about them. Radiant Flash throws the rays out in a burst with a star at their
 * heart; the solar flare grows them long and spins them. All of it light.
 */
final class SolarAura implements GemAuras.Aura {
    private static final int GOLD = 0xF0B030, SUN = 0xFFDF78, FLARE = 0xFFF7E0;

    @Override
    public void light(PoseStack pose, AuraLight.Sink light, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t(), flash = a.abilityPose(), flare = a.ultimatePose();
        float turn = t * 0.5f + a.ultimateTime() * 5;
        // Behind the head wherever it is (crouching, looking up or down), a little above its middle as before.
        float hx = GemAuras.HEAD.x, hy = GemAuras.HEAD.y - 0.5f, hz = GemAuras.HEAD.z;
        float size = 15 * (1 + 0.04f * Voxels.wave(t, 0.06f, 2) + 0.35f * flash + 0.5f * flare);
        // The sunburst, set behind the head from the viewer.
        light.backdrop(pose, hx, hy, hz, size, size, 7, turn, Style.SUNBURST, 0, GOLD, 1.15f + 0.5f * flash + 0.5f * flare);
        // The burst of Radiant Flash: a star at the heart of it.
        if (flash > 0.05f) light.backdrop(pose, hx, hy, hz, 10 * flash, 10 * flash, 6, 45 * flash, Style.STAR, 1, SUN, 1.3f * flash);
        // A warm glow standing up behind them, and motes rising about them.
        light.backdrop(pose, 0, 15, 0, 13, 20, 8, 0, Style.AURA, AuraLight.RADIANCE, GOLD, 0.6f + 0.5f * flash + 0.4f * flare);
        GemAuras.risingLight(pose, light, t, 10, 60, 9, 2, 32, 1, SUN, FLARE, 53, Style.MOTE, 0.9f);
    }
}
