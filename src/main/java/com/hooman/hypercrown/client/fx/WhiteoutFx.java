package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.CatastropheGem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Whiteout in the world ({@code ability.Whiteout}), as anyone sees it: the storm a towering wall of driven snow about the
 * wearer, the great icicles falling from it and where they land; and, as it ends, a ring of frost rushing out from the
 * wearer as everything in it freezes. What it does to the eyes of those inside is {@link WhiteoutClient}'s.
 */
final class WhiteoutFx {
    private WhiteoutFx() {}

    private static final float[] SNOW = Fx.rgb(0.93, 0.95, 0.98), SHADOW = Fx.rgb(0.78, 0.83, 0.9);

    private static float[] frost() {
        return Fx.color(CatastropheGem.FROST_TOPAZ);
    }

    /** The storm: a wall of blizzard at its edge, two layers turning against each other, and the freeze at its end. */
    static void storm(FxDraw d, FxEffect e, Vec3 pos, float age, float k) {
        Minecraft mc = Minecraft.getInstance();
        Entity caster = mc.level == null ? null : mc.level.getEntity(Math.round(e.extra(CrownVisuals.HEADER, -1)));
        float partial = d.time - (float) Math.floor(d.time);
        Vec3 c = caster != null ? caster.getPosition(partial) : pos;
        float strength = WhiteoutClient.storm(age);
        double radius = CrownTuning.WHITEOUT_RADIUS * Math.min(1, (age + 10) / (CrownTuning.WHITEOUT_BUILD_TICKS + 10.0));
        if (strength > 0.01f) {
            // Five layers turning against each other, so their billows fill each other's gaps: a solid wall of driven snow.
            for (int i = 0; i < 5; i++) {
                double r = radius * (0.95 + 0.03 * i);
                float[] tone = i % 2 == 0 ? SNOW : SHADOW;
                float spin = (i % 2 == 0 ? 1 : -1) * (0.015f + 0.006f * i);
                d.wall(FxLayer.SMOKE, c, r, r * (1.02 + 0.02 * i), -8, 34 + 2 * i, tone, (0.95f - 0.08f * i) * strength * k, d.time * spin + i * 1.7f,
                        (i % 2 == 0 ? 0.3f : -0.3f), 96);
            }
            d.wall(FxLayer.SMOKE, c, radius * 1.05, radius * 0.6, 34, 50, SNOW, 0.7f * strength * k, d.time * 0.015f, 0.5f, 72);
        }
        // The end: a ring of frost rushing out over the ground, a flash, and cold air everywhere.
        float since = age - CrownTuning.WHITEOUT_TICKS;
        if (since >= 0 && since < 24) {
            float t = since / 24f, fade = (1 - t) * (1 - t);
            double r = CrownTuning.WHITEOUT_RADIUS * Fx.easeOut(t);
            d.ring(FxLayer.BAND, c, Math.max(0, r - 3), r, 0.15, frost(), 0.8f * fade * k, d.time * 0.05f, 128);
            d.ring(FxLayer.ARC, c, Math.max(0, r - 0.6), r, 0.2, SNOW, fade * k, 0, 128);
            if (since < 6) d.billboard(FxLayer.DISC, c.add(0, 1.2, 0), 4 + since, SNOW, (1 - since / 6f) * k, 0);
        }
    }

    /**
     * A great icicle: first forming in the storm, growing from a point over {@link CrownTuning#ICEFALL_FORM_TICKS}; a mark
     * on the ground where it will land, closing in as it comes; the icicle itself falling from the
     * storm, faster and faster, a streak of light behind it; then a burst where it lands: a flash, a ring of frost, the
     * icicle in pieces, and cold air rolling out. (Whether it blasts a crater or stands as a spire is the server's, in
     * real blocks.)
     */
    static void icefall(FxDraw d, FxEffect e, Vec3 pos, float age, float k) {
        float form = CrownTuning.ICEFALL_FORM_TICKS, fall = CrownTuning.ICEFALL_FALL_TICKS;
        Vec3 down = new Vec3(0, -1, 0), up = new Vec3(0, 1, 0);
        double length = 6.5, height = 44;
        if (age < form) {
            // Forming in the storm: the icicle grows from a point (its root up in the cloud, its tip reaching down), with
            // cold air about it, while its mark appears on the ground below.
            float g = age / form;
            d.ring(FxLayer.BAND, pos, 3.0, 3.4, 0.06, frost(), 0.25f * g * k, d.time * 0.1f, 40);
            Vec3 root = pos.add(0, height + length, 0);
            if (!d.visible(root.subtract(0, length * 0.5, 0), length + 3)) return;
            IceFx.spike(d, root, down, length, 0.75, e.seed, g, k, 0.45f);
            IceFx.mist(d, root.subtract(0, length * 0.6, 0), 2.2, e.seed, age + 20, k * 0.8f, 2);
            return;
        }
        age -= form;
        if (age < fall) {
            float t = age / fall;
            // The mark: a ring of frost on the ground, closing in.
            d.ring(FxLayer.BAND, pos, 0.4 + 2.6 * (1 - t), 0.6 + 2.8 * (1 - t), 0.06, frost(), 0.5f * t * k, d.time * 0.1f, 40);
            Vec3 tip = pos.add(0, height * (1 - t * t), 0);
            if (!d.visible(tip.add(0, length * 0.5, 0), length + 2)) return;
            IceFx.spike(d, tip.add(0, length, 0), down, length, 0.75, e.seed, 1, k, 0.45f);
            d.beam(FxLayer.BAND, tip.add(0, length, 0), tip.add(0, length + 8 + 10 * t, 0), 0.35, SNOW, 0.35f * k, 0.1f, 0.9f);
            return;
        }
        float since = age - fall;
        if (!d.visible(pos, 8)) return;
        if (since < 5) d.billboard(FxLayer.DISC, pos.add(0, 0.8, 0), 2.5 + since * 0.6, SNOW, (1 - since / 5f) * k, 0);
        if (since < 10) {
            float t = since / 10f;
            double r = (CrownTuning.ICEFALL_REACH + 1) * Fx.easeOut(t);
            d.ring(FxLayer.BAND, pos, Math.max(0, r - 1.2), r, 0.1, frost(), 0.8f * (1 - t) * k, d.time * 0.1f, 56);
            d.ring(FxLayer.ARC, pos, Math.max(0, r - 0.3), r, 0.12, SNOW, (1 - t) * k, 0, 56);
        }
        IceFx.shatter(d, pos.add(0, 0.2, 0), up, 3.2, e.seed, since / 20f, k, 7);
        IceFx.mist(d, pos, 2.4, e.seed, since + 8, k * (1 - Fx.clamp01((since - 20) / 30)), 3);
    }
}
