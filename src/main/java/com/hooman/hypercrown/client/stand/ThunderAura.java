package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.fx.AuraLight;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * The Thunder Diamond's aura, the Voltaic Lancer's energy worn by its holder: short bolts leap from their body to the air
 * and the ground, sparks crackle over them, a static glow flickers behind them, and now and then glowing blue
 * afterimages of them flicker a little to the side and fade. Arc Dash leaves a string of afterimages behind and charges
 * their arms; the railgun throws bolts all about. All of it light, but the afterimages.
 */
final class ThunderAura implements GemAuras.Aura {
    private static final int CYAN = 0x58DEFF, WHITE = 0xE8FBFF, DEEP = 0x2A8FD6, SHEATH = 0x3C9BFF;
    /** A beat of the lightning, in ticks: each bolt lives within one. */
    private static final float BEAT = 5, BOLT_TICKS = 3;
    /** How often afterimages may come, and how long they last, in ticks. */
    private static final float ECHO_EVERY = 34, ECHO_TICKS = 12;
    /** The afterimages' blue. */
    private static final int GHOST = 0x52C7FF;

    @Override
    public void light(PoseStack pose, AuraLight.Sink light, GemStands.Anim a, GemAuras.Place place) {
        float t = a.t(), act = Math.max(a.abilityPose(), a.ultimatePose());
        int beat = (int) Math.floor(t / BEAT);
        float into = t - beat * BEAT;
        // Bolts: a few chances a beat (more while it acts), each a jagged line from the body out into the air or down to
        // the ground, a white core in a blue glow, gone in three ticks.
        int chances = 3 + Math.round(3 * act);
        for (int i = 0; i < chances; i++) {
            if (Voxels.hash(beat, i) > 0.55f + 0.35f * act) continue;
            float life = into - Voxels.hash(beat, i + 20) * (BEAT - BOLT_TICKS);
            if (life < 0 || life > BOLT_TICKS) continue;
            bolt(pose, light, beat * 13 + i, 1 - life / BOLT_TICKS, place);
        }
        // Sparks crackling over the body, a new few every two ticks.
        int flick = (int) Math.floor(t / 2);
        for (int i = 0; i < 5 + Math.round(5 * act); i++) {
            float x = (Voxels.hash(flick, i) - 0.5f) * 12, y = 2 + Voxels.hash(flick, i + 40) * 28, z = (Voxels.hash(flick, i + 80) - 0.5f) * 8;
            float s = 1.6f + 1.6f * Voxels.hash(flick, i + 120);
            light.sprite(pose, x, y, z, s, 45 * Voxels.hash(flick, i + 160), AuraLight.Style.STAR, flick + i, i % 3 == 0 ? WHITE : CYAN, 0.9f);
        }
        // A charge crackling down the arms while it acts.
        if (act > 0.05f) {
            for (int side = -1; side <= 1; side += 2) {
                float[] points = new float[5 * 3];
                for (int k = 0; k < 5; k++) {
                    float f = k / 4f;
                    points[k * 3] = side * (8.6f + 0.8f * (Voxels.hash(flick, k + side * 7) - 0.5f));
                    points[k * 3 + 1] = 23 - 11 * f;
                    points[k * 3 + 2] = (Voxels.hash(flick, k + 30 + side) - 0.5f) * 2;
                }
                light.ribbon(pose, points, 5, 1.4f, 1.4f, AuraLight.Style.ARC, flick + side, CYAN, act);
            }
        }
        // A static glow behind them, flickering.
        light.backdrop(pose, 0, 15, 0, 14, 21, 8, 0, AuraLight.Style.AURA, AuraLight.STATIC, SHEATH, 0.95f + 0.6f * act);
    }

    /** One bolt, {@code fade} 1 as it strikes and toward 0 as it goes. */
    private static void bolt(PoseStack pose, AuraLight.Sink light, int seed, float fade, GemAuras.Place place) {
        // From somewhere on the body: a shoulder, an arm, a hip.
        float fromX = (Voxels.hash(seed, 1) - 0.5f) * 10, fromY = 8 + Voxels.hash(seed, 2) * 18, fromZ = (Voxels.hash(seed, 3) - 0.5f) * 4;
        boolean ground = Voxels.hash(seed, 4) < 0.35f && place.ground() > 0.5f;
        float angle = Voxels.hash(seed, 5) * Mth.TWO_PI, reach = 9 + 7 * Voxels.hash(seed, 6);
        float toX = fromX + Mth.cos(angle) * reach, toZ = fromZ + Mth.sin(angle) * reach;
        float toY = ground ? place.groundY() : fromY + (Voxels.hash(seed, 7) - 0.3f) * 12;
        int segments = 6;
        float[] points = new float[(segments + 1) * 3];
        for (int k = 0; k <= segments; k++) {
            float f = (float) k / segments, jitter = k == 0 || k == segments ? 0 : 2;
            points[k * 3] = Mth.lerp(f, fromX, toX) + (Voxels.hash(seed, 10 + k) - 0.5f) * jitter * 2;
            points[k * 3 + 1] = Mth.lerp(f, fromY, toY) + (Voxels.hash(seed, 20 + k) - 0.5f) * jitter * 2;
            points[k * 3 + 2] = Mth.lerp(f, fromZ, toZ) + (Voxels.hash(seed, 30 + k) - 0.5f) * jitter * 2;
        }
        float w = 1.5f + 1.2f * fade;
        light.ribbon(pose, points, segments + 1, w, w, AuraLight.Style.ARC, seed, SHEATH, 0.6f + 0.9f * fade);
        // A fork off the middle of some bolts.
        if (Voxels.hash(seed, 40) < 0.5f) {
            float nx = points[6], ny = points[7], nz = points[8];
            float[] fork = {nx, ny, nz,
                    nx + (Voxels.hash(seed, 41) - 0.5f) * 5, ny - 1.5f - 2 * Voxels.hash(seed, 42), nz + (Voxels.hash(seed, 43) - 0.5f) * 5,
                    nx + (Voxels.hash(seed, 44) - 0.5f) * 9, ny - 3 - 3 * Voxels.hash(seed, 45), nz + (Voxels.hash(seed, 46) - 0.5f) * 9};
            light.ribbon(pose, fork, 3, w * 0.7f, w * 0.7f, AuraLight.Style.ARC, seed + 1, DEEP, 0.5f + 0.6f * fade);
        }
        // Where it lands on the ground, a flash.
        if (ground) light.ground(pose, toX, toY + 0.1f, toZ, 2.5f + 1.5f * fade, 0, AuraLight.Style.MOTE, seed, WHITE, 1.2f * fade * place.ground());
        else light.sprite(pose, toX, toY, toZ, 1.6f * fade, 0, AuraLight.Style.STAR, seed, WHITE, fade);
    }

    /**
     * Afterimages: glowing blue copies of the holder a few pixels to the side, fading out. Every so often a few at once;
     * while it dashes, a string of them behind.
     */
    @Override
    public void model(GemAuras.Layer layer, PoseStack pose, AbstractClientPlayer player, GemStands.Anim a) {
        float t = a.t();
        // Each is light added over the world, drawn with the auras' light: the player's own skin glowing blue, with the
        // swirl a charged creeper wears drifting over it.
        ResourceLocation skin = player.getSkin().texture();
        int cycle = (int) Math.floor(t / ECHO_EVERY);
        float start = Voxels.hash(cycle, 3) * (ECHO_EVERY - ECHO_TICKS), age = t - cycle * ECHO_EVERY - start;
        if (age >= 0 && age < ECHO_TICKS && Voxels.hash(cycle, 9) < 0.85f) {
            int count = 2 + (Voxels.hash(cycle, 4) < 0.5f ? 1 : 0);
            for (int i = 0; i < count; i++) {
                float side = (i % 2 == 0 ? 1 : -1) * (2.8f + 2.6f * Voxels.hash(cycle, 10 + i));
                float back = (Voxels.hash(cycle, 20 + i) - 0.3f) * 3, rise = (Voxels.hash(cycle, 30 + i) - 0.5f) * 1.2f;
                // They drift a little further out as they fade.
                float spread = 1 + 0.5f * age / ECHO_TICKS;
                echo(layer, pose, skin, side * spread, rise, back * spread, 0.55f * a.summon() * (1 - age / ECHO_TICKS));
            }
        }
        // Arc Dash: a trail of them behind, fading with distance.
        float dash = a.abilityPose();
        if (dash > 0.05f)
            for (int i = 1; i <= 3; i++) echo(layer, pose, skin, (Voxels.hash(i, 7) - 0.5f) * 3, 0, 4.5f * i, 0.6f * dash / i);
    }

    /** One afterimage, {@code strength} 0 to 1. */
    private static void echo(GemAuras.Layer layer, PoseStack pose, ResourceLocation skin, float x, float y, float z, float strength) {
        if (strength <= 0.01f) return;
        pose.pushPose();
        // Model space: pixels / 16, y down, +z behind.
        pose.translate(x / 16f, -y / 16f, z / 16f);
        AuraLight.ghost(layer.model(), pose, skin, GHOST, strength);
        pose.popPose();
    }
}
