package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.hooman.hypercrown.client.stand.Voxels.Part;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemTuning;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * The Tectonic Jade's stand, the Jade Colossus: a hulking golem of mossy stone, its small head sunk between huge
 * shoulders, jade crystals growing from its shoulders and back, glowing cracks across it, great fists and short thick
 * legs. Rocks circle it slowly. Its ability (Earthen Bulwark) crosses its forearms before its face, braced, as the rocks
 * gather into a shield; its ultimate (the quake) raises both fists through the rumble and hammers them down once for
 * every wave, each blow sending a ring of light across the ground.
 */
final class JadeColossus implements GemStands.Figure {
    private static final int STONE = 0x56645A, MOSS = 0x34463A, SLATE = 0x7B897E, DARK = 0x1F2B23, JADE = 0x3CFF7E, PALE = 0xB2FFCC;

    /** Rock, furred with moss. */
    @Override
    public Voxels.Mat material(int color) {
        return switch (color) {
            case STONE, SLATE, DARK -> Voxels.Mat.STONE;
            case MOSS -> Voxels.Mat.SHADOW;
            default -> Voxels.Mat.SMOOTH;
        };
    }

    private static final Part TORSO = new Part()
            .box(-6, 0, -3.6f, 6, 7, 3.6f, MOSS)
            .box(-7.5f, 6, -4.2f, 7.5f, 13, 4.2f, STONE)
            .box(-7, 12.5f, -3.8f, 7, 14, 3.8f, SLATE)                    // a ridge across its shoulders
            .box(-6.4f, 0, -3.85f, 6.4f, 1.6f, 3.85f, DARK)
            .glow(-4.5f, 9.5f, -4.45f, -1, 10.1f, -4.2f, JADE)            // glowing cracks across its chest
            .glow(-1.4f, 8, -4.45f, -0.8f, 10.1f, -4.2f, JADE)
            .glow(1.5f, 7.2f, -4.45f, 4.8f, 7.8f, -4.2f, JADE)
            .glow(3.6f, 7.8f, -4.45f, 4.2f, 11.5f, -4.2f, JADE)
            .glow(-2.5f, 3, -3.85f, 2, 3.6f, -3.6f, JADE)
            .box(-7.8f, 6.5f, -1.5f, -7.5f, 11, 1.5f, SLATE)              // plates on its flanks
            .box(7.5f, 6.5f, -1.5f, 7.8f, 11, 1.5f, SLATE)
            .pair(-9.6f, 12, -2.6f, -6.6f, 16, 1.6f, STONE, Kind.SOLID)   // shoulder rock
            .pair(-8.8f, 15, -1.8f, -6.8f, 19, 0.2f, JADE, Kind.GLOW)     // with jade growing from it
            .pair(-10.4f, 14.5f, 0, -9, 17.5f, 1.4f, JADE, Kind.GLOW)
            .pair(-7.4f, 16, 0.6f, -6.2f, 20.5f, 1.8f, PALE, Kind.GLOW)
            .glow(-2.2f, 9, 4.2f, 0, 16, 6.4f, JADE)                       // and from its back
            .glow(0.6f, 7, 4.2f, 2.2f, 12, 5.6f, JADE)
            .box(-4, 4, 4.2f, -2, 9, 5.4f, SLATE);

    private static final Part HEAD = new Part()
            .box(-3, -1, -3, 3, 4.5f, 3, SLATE)
            .box(-3.3f, 3, -3.5f, 3.3f, 4.6f, 2.2f, STONE)                // a heavy brow
            .glow(-2.3f, 1.6f, -3.25f, 2.3f, 2.4f, -3, JADE)              // its eyes, one slit
            .box(-2.4f, -1.4f, -3.3f, 2.4f, 0.6f, -2.8f, STONE)           // a jutting jaw
            .glow(-0.4f, 4.6f, -1.5f, 0.4f, 6.4f, -0.2f, JADE);          // a shard on its crown

    private static final Part UPPER_ARM = new Part()
            .box(-2.8f, -8, -2.8f, 2.8f, 0, 2.8f, STONE)
            .glow(-2.95f, -6, -0.4f, -2.8f, -2.5f, 0.4f, JADE);
    private static final Part FOREARM = new Part()
            .box(-3, -6, -3, 3, 0, 3, MOSS)
            .box(-3.8f, -11.5f, -3.8f, 3.8f, -6, 3.8f, STONE)             // a great fist
            .box(-3.5f, -12, -4.1f, 3.5f, -10.4f, -3.8f, SLATE)           // its knuckles
            .glow(-3.95f, -10, -1, -3.8f, -7.4f, 1, JADE)
            .box(-4.1f, -9.5f, -2.5f, -3.8f, -6.5f, 2.5f, SLATE);
    private static final Part UPPER_ARM_L = UPPER_ARM.mirrored(), FOREARM_L = FOREARM.mirrored();
    private static final Part THIGH = new Part()
            .box(-2.6f, -7, -2.6f, 2.6f, 0, 2.6f, MOSS);
    private static final Part SHIN = new Part()
            .box(-2.8f, -7, -2.8f, 2.8f, 0, 2.8f, STONE)
            .box(-3.1f, -8.6f, -4.3f, 3.1f, -6.6f, 3, SLATE)              // a foot
            .glow(-0.4f, -4.5f, -2.95f, 0.4f, -1.5f, -2.8f, JADE);

    // Earthen Bulwark, over the ability's 18 ticks: a flinch, then forearms crossed before its face past where they
    // hold, braced; held, then lowered.
    private static final float[] GUARD = {0, 0, .1f, -.1f, .28f, 1.1f, .36f, 1, .75f, 1, 1, 0};
    /** A hammer blow: how long the fists take to come down, rest on the ground, and rise again, in ticks. */
    private static final float BLOW_DOWN = 6, BLOW_REST = 3, BLOW_UP = 10;
    private static final float RING_TICKS = 14;

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a) {
        float t = a.t(), p = a.ability(), u = a.ultimate();
        float guard = Voxels.keys(p, GUARD);
        // The quake, in ticks: raised through the rumble, then down once for each wave.
        float elapsed = u * a.ultimateTicks();
        int rumble = CatastropheGem.TECTONIC_JADE.channelTicks(), every = GemTuning.QUAKE_WAVE_INTERVAL, waves = GemTuning.QUAKE_WAVES;
        float raise = u > 0 ? Voxels.smoother(elapsed / (rumble * 0.7f)) * a.ultimatePose() : 0, down = 0;
        for (int i = 0; i < waves && u > 0; i++)
            down = Math.max(down, blow(elapsed - (rumble + i * every), i == waves - 1));
        down *= a.ultimatePose();
        float raised = raise * (1 - down);
        float tremor = u > 0 && elapsed < rumble ? (float) Math.sin(t * 3.1f) * 0.5f * raise : 0;
        float drag = a.drag();
        // Slow, heavy: a ponderous bob.
        float bob = Voxels.wave(t, 0.03f, 0.5f);
        float jolt = 0;
        for (int i = 0; i < waves && u > 0; i++) {
            float since = elapsed - (rumble + i * every);
            if (since >= 0 && since < 6) jolt = (float) Math.sin(Math.PI * since / 6) * (1 - since / 6);
        }
        float hover = bob - 2 * guard - 3 * down - 2.5f * jolt;
        pose.pushPose();
        pose.translate(tremor, hover, 0);
        pose.mulPose(Axis.XP.rotationDegrees(bob - 8 * guard + 8 * raised - 18 * down));
        pose.mulPose(Axis.ZP.rotationDegrees(1.2f * Voxels.wave(t, 0.02f, 3)));

        // Short thick legs, dangling and swaying a beat behind; braced for the guard, bent by each blow.
        for (int side = -1; side <= 1; side += 2) {
            float swing = 3 * Voxels.wave(t - 8, 0.035f, side * 1.3f);
            float hip = 8 + swing - 0.6f * drag + 22 * guard + 20 * down - 6 * raised;
            float knee = -(14 + 2 * swing + 30 * guard + 30 * down);
            Voxels.limb(pose, sink, side * 3.6f, 0.5f, 0, hip, 0, side * (3 + 4 * guard) - 0.3f * a.sideDrag(), THIGH, 7, knee, SHIN, null);
        }

        sink.draw(pose, TORSO);

        // The head, sunk low, turning slowly a beat behind; it ducks behind the guard and glares up at its raised fists.
        pose.pushPose();
        Voxels.turn(pose, 0, 13, -1.2f, 1.2f * Voxels.wave(t - 6, 0.03f, 0.5f) - 10 * guard + 14 * raised - 8 * down,
                Voxels.wave(t, 0.008f, 2) * 16 * (1 - raise) * (1 - Math.min(1, guard)), 0);
        sink.draw(pose, HEAD);
        pose.popPose();

        // Huge arms, hanging heavy and swaying a beat behind; forearms crossed before its face for the guard; raised
        // overhead with fists together for the quake, and hammered down in front for each wave.
        for (int side = -1; side <= 1; side += 2) {
            float swing = Voxels.wave(t - 7, 0.035f, side * 1.6f) * 3;
            float rx = 4 + swing - 0.4f * drag + 62 * guard + 168 * raised + 52 * down;
            float ry = side * (42 * guard + 22 * down);
            float rz = side * (12 + 14 * raised - 5 * down);
            float elbow = Math.max(0, 14 + 2 * Voxels.wave(t - 12, 0.035f, side) + 78 * guard + 10 * raised - 12 * down);
            Voxels.limb(pose, sink, side * 9.4f, 11.5f, 0, rx, ry, rz, side < 0 ? UPPER_ARM : UPPER_ARM_L, 8, elbow,
                    side < 0 ? FOREARM : FOREARM_L, null);
        }
        pose.popPose();

        rocks(pose, sink, t, a, guard, raised);

        // A ring of light and broken stone across the ground from each blow.
        for (int i = 0; i < waves && u > 0; i++) {
            float since = elapsed - (rumble + i * every);
            if (since < 0 || since > RING_TICKS) continue;
            float k = since / RING_TICKS, radius = 7 + 26 * Voxels.easeOut(k), fade = 1 - k;
            pose.pushPose();
            pose.translate(0, -31, 0);
            pose.mulPose(Axis.YP.rotationDegrees(i * 17));
            Voxels.ring(pose, sink, radius, 0, 24, 1.6f, 0.25f * fade + 0.05f, 0.5f, JADE, Kind.GLOW);
            float pop = (float) Math.sin(Math.PI * k) * 3;
            for (int j = 0; j < 10; j++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(j * 36 + 9));
                pose.translate(radius - 1.5f, pop * (0.6f + 0.6f * Voxels.hash(i, j)), 0);
                pose.mulPose(Axis.ZP.rotationDegrees(40 * Voxels.hash(j, i)));
                float s = 0.9f + 0.5f * Voxels.hash(j, i + 7);
                sink.box(pose, -s, -s, -s, s, s, s, j % 3 == 0 ? SLATE : STONE, Kind.SOLID);
                pose.popPose();
            }
            pose.popPose();
        }
    }

    /**
     * How far down the fists are, {@code since} ticks after a blow lands: they fall faster and faster (so they strike
     * hard, not easing in), rest a moment, and rise again, unless it is the last blow.
     */
    private static float blow(float since, boolean last) {
        if (since < -BLOW_DOWN) return 0;
        if (since < 0) {
            float q = (since + BLOW_DOWN) / BLOW_DOWN;
            return q * q * q;
        }
        if (since < BLOW_REST || last) return 1;
        return 1 - Voxels.smoother((since - BLOW_REST) / BLOW_UP);
    }

    /** Rocks circling it slowly, tumbling; they gather before it into a shield for the guard, and rise with its fists. */
    private static void rocks(PoseStack pose, Voxels.Sink sink, float t, GemStands.Anim a, float guard, float raised) {
        float g = Voxels.clamp01(guard);
        for (int i = 0; i < 4; i++) {
            float angle = (float) Math.toRadians(t * 0.7f + a.ultimateTime() * 2.5f + i * 90);
            float radius = 14 + Voxels.wave(t, 0.02f, i * 2);
            float ox = (float) Math.cos(angle) * radius, oz = -(float) Math.sin(angle) * radius;
            float oy = 6 + 5 * Voxels.wave(t, 0.03f, i * 1.6f) + 6 * raised;
            // In the shield: a wall of four before it.
            float sx = (i - 1.5f) * 4.6f, sy = 6 + (i % 2) * 4.5f, sz = -10;
            pose.pushPose();
            pose.translate(Mth.lerp(g, ox, sx), Mth.lerp(g, oy, sy), Mth.lerp(g, oz, sz));
            pose.mulPose(Axis.YP.rotationDegrees((t * (1.5f + i * 0.4f) + i * 70) * (1 - g)));
            pose.mulPose(Axis.XP.rotationDegrees((t * (1.1f + i * 0.3f) + i * 40) * (1 - g)));
            float s = 1.6f + 0.4f * (i % 2) + 0.5f * g;
            sink.box(pose, -s, -s * 0.8f, -s, s, s * 0.8f, s, i % 2 == 0 ? STONE : SLATE, Kind.SOLID);
            sink.box(pose, -s * 0.6f, s * 0.8f, -s * 0.7f, s * 0.5f, s * 1.3f, s * 0.4f, MOSS, Kind.SOLID);
            if (i % 2 == 0) sink.box(pose, s - 0.2f, -0.5f, -0.5f, s + 0.4f, 0.6f, 0.5f, JADE, Kind.GLOW);
            pose.popPose();
        }
    }
}
