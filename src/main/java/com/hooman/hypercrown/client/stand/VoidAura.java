package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.fx.AuraLight;
import com.hooman.hypercrown.client.fx.AuraLight.Style;
import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * The Void Emerald's aura, the Hollow Crescent's emptiness: a broken ring of violet light tilted about its holder's waist,
 * turning slowly, its ends burning green; a pair of emerald shards circling their head; the ground at their feet gone dark
 * and turning in on itself; and motes of the void spiralling in to vanish against them. Fold draws the ring in tight and
 * spins it; the rift flings it wide.
 */
final class VoidAura implements GemAuras.Aura {
    private static final int VOID = 0x0B0614, DUSK = 0x25133C, VIOLET = 0x9A42FF, EMERALD = 0x38FFA4;

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t();
        // Two emerald shards circling the head, with dark shards trailing them.
        for (int i = 0; i < 2; i++) {
            pose.pushPose();
            shardAt(pose, t, i);
            pose.mulPose(Axis.YP.rotationDegrees(t * 3));
            pose.mulPose(Axis.ZP.rotationDegrees(45));
            sink.box(pose, -0.45f, -0.45f, -0.45f, 0.45f, 0.45f, 0.45f, EMERALD, Kind.GLOW);
            pose.popPose();
            pose.pushPose();
            GemAuras.onRing(pose, -t * 2 + i * 180 + 25, 7.4f, 30.5f);
            pose.mulPose(Axis.YP.rotationDegrees(-t * 2));
            sink.box(pose, -0.35f, -0.8f, -0.25f, 0.35f, 0.8f, 0.25f, DUSK, Kind.SOLID);
            pose.popPose();
        }
    }

    private static void shardAt(PoseStack pose, float t, int i) {
        GemAuras.onRing(pose, -t * 2 + i * 180, 7, 30 + 1.2f * Voxels.wave(t, 0.07f, i * 2));
    }

    @Override
    public void light(PoseStack pose, AuraLight.Sink light, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t(), fold = a.abilityPose(), rift = a.ultimatePose();

        // The broken ring: two thirds of a circle of violet light, flickering apart here and there, its ends burning.
        pose.pushPose();
        pose.translate(0, 13 + Voxels.wave(t, 0.04f, 3), 0);
        pose.mulPose(Axis.ZP.rotationDegrees(14 + 4 * Voxels.wave(t, 0.03f, 1)));
        pose.mulPose(Axis.XP.rotationDegrees(-8));
        float radius = 11.5f - 6 * fold + 6 * rift;
        float turn = t * 0.8f + a.abilityTime() * 30 + a.ultimateTime() * 4;
        light.ribbon(pose, GemAuras.arcPoints(radius, 0, turn, turn + 240, 36), 36, 2f, 2f, Style.ENERGY, 1, VIOLET, 1.7f + 0.3f * fold);
        for (float end : new float[]{turn, turn + 240}) {
            pose.pushPose();
            GemAuras.onRing(pose, end, radius, 0);
            light.sprite(pose, 0, 0, 0, 2.4f, t * 3, Style.STAR, 3, EMERALD, 1.1f);
            pose.popPose();
        }
        pose.popPose();

        // The shards' glow.
        for (int i = 0; i < 2; i++) {
            pose.pushPose();
            shardAt(pose, t, i);
            light.sprite(pose, 0, 0, 0, 3, 0, Style.MOTE, i, EMERALD, 0.5f);
            pose.popPose();
        }

        // The ground at their feet gone dark, turning in on itself.
        float spread = 11 - 2 * fold + 5 * rift, ground = place.ground(), floor = place.groundY();
        if (ground > 0.02f) {
            light.ground(pose, 0, floor + 0.04f, 0, spread, 0, Style.POOL, 4, VOID, 0.8f * ground);
            light.ground(pose, 0, floor + 0.07f, 0, spread + 1.5f, -t * 1.6f - a.abilityTime() * 8, Style.VORTEX, 0, EMERALD,
                    (1f + 0.5f * fold + 0.5f * rift) * ground);
        }

        // Motes of the void spiralling in from all about, smaller as they near, gone at the chest: violet light, or dark.
        for (int i = 0; i < 10; i++) {
            float period = 60, shifted = t + period * i / 10;
            float phase = Voxels.frac(shifted / period);
            int cycle = (int) Math.floor(shifted / period);
            float start = Voxels.hash(cycle * 11 + i, 5) * 360, r = 15 * (1 - phase) + 1;
            float y = 16 + (Voxels.hash(cycle * 13 + i, 6) - 0.5f) * 20 * (1 - phase);
            float size = 0.6f + 1.4f * (1 - phase), fade = Math.min(1, phase * 6) * (1 - phase * phase);
            float rad = (float) Math.toRadians(start + phase * 220);
            float x = (float) Math.cos(rad) * r, z = -(float) Math.sin(rad) * r;
            if (i % 3 == 0) light.sprite(pose, x, y, z, size * 1.6f, 0, Style.MOTE, cycle + i, VIOLET, fade);
            else light.sprite(pose, x, y, z, size, 0, Style.PUFF, cycle + i, DUSK, 0.7f * fade);
        }
    }
}
