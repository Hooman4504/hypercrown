package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.fx.AuraLight;
import com.hooman.hypercrown.client.fx.AuraLight.Style;
import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * The Apocalyptic Ruby's aura, the Crimson Catastrophe's heat: four rubies circling its holder's waist, each turning on
 * its own point and glowing, low flames licking about their feet over ground cracked with fire, embers rising and a heat
 * standing up behind them like a fire's. Overheat raises the flames and sets the rubies racing; through the nuke's fuse
 * they climb in a tightening spiral.
 */
final class RubyAura implements GemAuras.Aura {
    private static final int RUBY = 0xFF2B3D, HOT = 0xFFD9C9, RED = 0x8E1521, EMBER = 0xFF7A2F, FIRE = 0xFF5A1E;

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a, GemAuras.Place place) {
        for (int i = 0; i < 4; i++) {
            pose.pushPose();
            rubyAt(pose, a, i);
            pose.mulPose(Axis.YP.rotationDegrees(a.t() * 5 + i * 40));
            pose.mulPose(Axis.ZP.rotationDegrees(18 * Voxels.wave(a.t(), 0.07f, i + 3)));
            ruby(pose, sink, 1 + 0.25f * a.abilityPose());
            pose.popPose();
        }
    }

    private static void rubyAt(PoseStack pose, GemStands.Anim a, int i) {
        float t = a.t(), fuse = a.ultimatePose();
        float orbit = t * 2.4f + a.abilityTime() * 10 + a.ultimateTime() * 14;
        float radius = 10 - 3 * fuse + 0.6f * Voxels.wave(t, 0.05f, i);
        float y = 13 + 2 * Voxels.wave(t, 0.06f, i * 1.7f) + fuse * (6 + i * 3);
        GemAuras.onRing(pose, orbit + i * 90, radius, y);
    }

    @Override
    public void light(PoseStack pose, AuraLight.Sink light, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t(), heat = a.abilityPose(), fuse = a.ultimatePose();
        // Each ruby's glow.
        for (int i = 0; i < 4; i++) {
            pose.pushPose();
            rubyAt(pose, a, i);
            light.sprite(pose, 0, 0, 0, 4.5f, 0, Style.MOTE, i, RUBY, 0.45f + 0.4f * heat);
            pose.popPose();
        }
        // Low flames about the feet, leaping up while it overheats, over ground cracked with fire.
        float ground = place.ground(), floor = place.groundY();
        if (ground > 0.02f) {
            float tall = (6.5f + 7 * heat + 4 * fuse) * (0.4f + 0.6f * ground);
            light.band(pose, 7.5f, 6.8f, floor, floor + tall, t * 0.6f, 28, Style.FLAME, 0, FIRE, (0.95f + 0.5f * heat) * ground);
            light.ground(pose, 0, floor + 0.06f, 0, 12 + 3 * heat, t * 0.3f, Style.CRACKS, 2, EMBER, (1f + 0.6f * heat + 0.4f * fuse) * ground);
        }
        // Embers rising: more and faster while it overheats.
        GemAuras.risingLight(pose, light, t * (1 + heat), 12 + Math.round(8 * heat), 55, 8, 1, 30, 1.1f, EMBER, RUBY, 23, Style.MOTE, 1.1f);
        // Heat standing up behind them like a fire's.
        light.backdrop(pose, 0, 15, 0, 14, 21, 8, 0, Style.AURA, AuraLight.FLAMES, RUBY, 0.6f + 0.6f * heat + 0.5f * fuse);
    }

    /** A cut ruby, point up and point down, with a hot heart. */
    private static void ruby(PoseStack pose, Voxels.Sink sink, float scale) {
        pose.pushPose();
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.YP.rotationDegrees(45));
        sink.box(pose, -0.9f, -0.6f, -0.9f, 0.9f, 0.6f, 0.9f, RUBY, Kind.GLOW);
        sink.box(pose, -0.55f, 0.6f, -0.55f, 0.55f, 1.5f, 0.55f, RUBY, Kind.GLOW);
        sink.box(pose, -0.55f, -1.5f, -0.55f, 0.55f, -0.6f, 0.55f, RED, Kind.SOLID);
        sink.box(pose, -0.25f, 1.5f, -0.25f, 0.25f, 2.1f, 0.25f, HOT, Kind.GLOW);
        sink.box(pose, -0.2f, -2, -0.2f, 0.2f, -1.5f, 0.2f, RED, Kind.SOLID);
        pose.popPose();
    }
}
