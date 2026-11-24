package com.hooman.hypercrown.client.stand;

import com.hooman.hypercrown.client.stand.Voxels.Kind;
import com.hooman.hypercrown.client.stand.Voxels.Part;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * The Thunder Diamond's stand, the Voltaic Lancer: an angular figure of graphite and steel with a faceted diamond for
 * a head, bolt-shaped fins on its shoulders, a rail cannon for a right forearm, and a forked bolt of lightning for
 * legs. Sparks jump about it. Its ability (Arc Dash) lunges forward fist first, leaving afterimages; its ultimate (the
 * railgun) levels the cannon as its coils light one by one, fires, and is thrown back by the recoil.
 */
final class VoltaicLancer implements GemStands.Figure {
    private static final int GRAPHITE = 0x19212E, STEEL = 0x57667F, SILVER = 0xBAC8DC, CYAN = 0x58DEFF, WHITE = 0xE8FBFF;

    /** All plate. */
    @Override
    public Voxels.Mat material(int color) {
        return switch (color) {
            case GRAPHITE, STEEL, SILVER -> Voxels.Mat.METAL;
            default -> Voxels.Mat.SMOOTH;
        };
    }

    private static final Part TORSO = new Part()
            .box(-3.5f, 0, -2.4f, 3.5f, 4, 2.4f, GRAPHITE)
            .box(-4.5f, 4, -2.8f, 4.5f, 8, 2.8f, STEEL)
            .box(-6, 8, -3.2f, 6, 12, 3.2f, GRAPHITE)
            .box(-6.2f, 11.4f, -3.4f, 6.2f, 12.4f, 3.4f, SILVER)
            .glow(0.2f, 9, -3.45f, 1.4f, 11.4f, -3.2f, CYAN)                 // a bolt down its chest
            .glow(-1, 7.4f, -3.05f, 0.8f, 9.2f, -2.8f, CYAN)
            .glow(-1.8f, 5, -3.05f, -0.4f, 7.6f, -2.8f, CYAN)
            .glow(-0.6f, 2, -2.65f, 0.4f, 4, -2.4f, WHITE)
            .glow(-1.5f, 7, 3.2f, 1.5f, 10, 3.8f, CYAN)                      // a reactor in its back
            .pair(-9.5f, 9.5f, -3.4f, -5.8f, 13, 3.4f, STEEL, Kind.SOLID)    // shoulder plates
            .pair(-9.7f, 12.6f, -3.6f, -7, 13.4f, 3.6f, SILVER, Kind.SOLID)
            .pair(-9, 13, -0.5f, -7.6f, 15, 0.5f, CYAN, Kind.GLOW)           // and their bolt-shaped fins
            .pair(-10.2f, 14.6f, -0.5f, -8.6f, 16.4f, 0.5f, CYAN, Kind.GLOW)
            .pair(-11.2f, 16, -0.4f, -9.8f, 18.5f, 0.4f, WHITE, Kind.GLOW);

    // The faceted head, drawn turned 45 degrees so an edge faces forward.
    private static final Part HEAD = new Part()
            .box(-1, 0, -1, 1, 1, 1, STEEL)
            .box(-1.9f, 1, -1.9f, 1.9f, 2.5f, 1.9f, SILVER)
            .box(-2.5f, 2.5f, -2.5f, 2.5f, 5, 2.5f, SILVER)
            .box(-1.9f, 5, -1.9f, 1.9f, 6.5f, 1.9f, SILVER)
            .box(-1.1f, 6.5f, -1.1f, 1.1f, 8, 1.1f, STEEL)
            .glow(-0.45f, 8, -0.45f, 0.45f, 9.3f, 0.45f, CYAN)
            // a visor bent about the front edge (+x, -z here)
            .glow(-1.4f, 3.1f, -2.8f, 2.5f, 4.2f, -2.5f, CYAN)
            .glow(2.5f, 3.1f, -2.5f, 2.8f, 4.2f, 1.4f, CYAN)
            .glow(2.2f, 2.4f, -2.8f, 2.8f, 4.9f, -2.2f, WHITE);

    private static final Part UPPER_ARM = new Part()
            .box(-1.9f, -7, -1.9f, 1.9f, 0, 1.9f, STEEL)
            .box(-2.1f, -7.6f, -2.1f, 2.1f, -6.2f, 2.1f, GRAPHITE);
    // The right forearm is the cannon: a breech, a long barrel with rails of light, a muzzle.
    private static final Part CANNON = new Part()
            .box(-2.3f, -7, -2.3f, 2.3f, 0, 2.3f, GRAPHITE)
            .box(-1.3f, -13.5f, -1.3f, 1.3f, -7, 1.3f, STEEL)
            .box(-1.75f, -14.6f, -1.75f, 1.75f, -13.5f, 1.75f, SILVER)
            .glow(-1.55f, -12.8f, -0.35f, -1.3f, -7.5f, 0.35f, CYAN)
            .glow(1.3f, -12.8f, -0.35f, 1.55f, -7.5f, 0.35f, CYAN)
            .glow(-0.6f, -14.75f, -0.6f, 0.6f, -14.6f, 0.6f, WHITE);
    private static final Part GAUNTLET = new Part()
            .box(-2, -6.5f, -2, 2, 0, 2, GRAPHITE)
            .box(-1.7f, -9, -1.7f, 1.7f, -6.5f, 1.7f, STEEL)
            .glow(-1.4f, -9.3f, -1.95f, 1.4f, -8.5f, -1.7f, CYAN);

    // A forked bolt for legs: each length a little to the side of the last, burning brighter toward its tip.
    private static final Part TAIL = new Part()
            .box(-3.2f, -4, -2.2f, 3.2f, 0, 2.2f, GRAPHITE)
            .box(-3.4f, -1, -2.4f, 3.4f, 0, 2.4f, SILVER)
            .box(-1.2f, -9, -1.8f, 3.6f, -4, 1.8f, STEEL)
            .glow(-0.2f, -8.2f, -1.95f, 2.6f, -4.8f, -1.8f, CYAN)
            .box(-3.4f, -13, -1.4f, 0.8f, -9, 1.4f, GRAPHITE)
            .glow(-0.6f, -17, -1, 2.6f, -13, 1, CYAN)
            .glow(-1.6f, -20, -0.6f, 0.4f, -17, 0.6f, WHITE);

    // Arc Dash, over the ability's 18 ticks: crouched back, then a lunge past where it holds, held, and drawn back.
    private static final float[] DASH = {0, 0, .12f, -.25f, .26f, 1.15f, .34f, 1, .6f, 1, .9f, 0};
    // The railgun (its charge is the first two fifths): the cannon raised and levelled a little past true, held as the
    // coils light; then the shot, and the recoil throwing it back before it settles; then lowered.
    private static final float[] AIM = {0, 0, .14f, 1.06f, .2f, 1, .82f, 1, 1, 0};
    private static final float[] RECOIL = {0, 0, .4f, 0, .43f, 1, .5f, .6f, .72f, 0};
    private static final float[] BEAM = {0, 0, .4f, 0, .41f, 1, .53f, 0};
    /** When during the ultimate the shot is fired. */
    private static final float FIRE = 0.4f;

    @Override
    public void render(PoseStack pose, Voxels.Sink sink, GemStands.Anim a) {
        float t = a.t(), p = a.ability();
        float dash = Voxels.keys(p, DASH);
        // Afterimages strung out behind the lunge.
        if (dash > 0.3f) {
            for (int i = 2; i >= 1; i--) {
                pose.pushPose();
                pose.translate(0, 0, 4.5f * i * dash);
                body(pose, sink.ghost(CYAN, (dash - 0.3f) * (i == 1 ? 0.9f : 0.5f)), a, Voxels.keys(p - 0.04f * i, DASH));
                pose.popPose();
            }
        }
        body(pose, sink, a, dash);
        sparks(pose, sink, t, a, dash);
    }

    private static void body(PoseStack pose, Voxels.Sink sink, GemStands.Anim a, float dash) {
        float t = a.t(), u = a.ultimate();
        float aim = Voxels.keys(u, AIM), recoil = Voxels.keys(u, RECOIL);
        float drag = a.drag();
        // Restless: it twitches now and then rather than drifting.
        float twitch = Voxels.hash((int) (t / 9), 3) > 0.8f ? (float) Math.sin(t * 2.3f) * 0.25f : 0;
        float hover = Voxels.wave(t, 0.06f, 1.9f) * 1.2f - 2 * dash;
        pose.pushPose();
        pose.translate(twitch, hover, -9 * dash + 5 * recoil);
        pose.mulPose(Axis.YP.rotationDegrees(-14 * aim));
        pose.mulPose(Axis.XP.rotationDegrees(1.4f * Voxels.wave(t, 0.05f, 1) - 24 * dash + 12 * recoil));

        // The bolt for legs sways a beat behind, lags as it turns, and streams back as it is pulled or lunges.
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.clamp(-a.turn() * 1.5f, -25, 25)));
        pose.mulPose(Axis.ZP.rotationDegrees(Voxels.wave(t - 10, 0.06f, 2) * 4 - a.sideDrag()));
        pose.mulPose(Axis.XP.rotationDegrees(-8 - drag - 30 * Math.max(0, dash) - 10 * recoil));
        sink.draw(pose, TAIL);
        pose.popPose();

        sink.draw(pose, TORSO);

        // The head jerks about in small steps; it sights down the cannon, and is snapped back by the recoil.
        int beat = (int) Math.floor(t / 23);
        float step = Voxels.smoother((t - beat * 23) / 4);
        float look = ((Voxels.hash(beat - 1, 7) - 0.5f) * (1 - step) + (Voxels.hash(beat, 7) - 0.5f) * step) * 34
                * (1 - aim) * (1 - Math.min(1, Math.abs(dash)));
        pose.pushPose();
        Voxels.turn(pose, 0, 12.4f, 0, 2 * Voxels.wave(t - 4, 0.05f, 1) - 5 * aim - 10 * dash + 14 * recoil, look + 12 * aim, 0);
        pose.mulPose(Axis.YP.rotationDegrees(45));
        sink.draw(pose, HEAD);
        pose.popPose();

        // Arms: hanging, swaying a beat behind; for the dash the left fist leads and the cannon is swept back; for the
        // railgun the cannon is levelled with the left hand under it, and kicked up by the shot.
        for (int side = -1; side <= 1; side += 2) {
            boolean right = side < 0;
            float swing = Voxels.wave(t - 6, 0.05f, side * 0.9f) * 4;
            float lunge = right ? -45 * dash : 75 * dash;
            float rx = 5 + swing - 0.5f * drag + lunge + (right ? 85 * aim + 24 * recoil : 62 * aim);
            float ry = right ? -6 * aim : 44 * aim;
            float rz = side * (10 - 6 * aim + (right ? 6 * Math.max(0, dash) : 0));
            float elbow = Math.max(0, 16 + 3 * Voxels.wave(t - 11, 0.05f, side + 1) + (right ? -16 * aim + 10 * dash : 46 * aim - 12 * dash));
            Voxels.limb(pose, sink, side * 7.6f, 10.5f, 0, rx, ry, rz, UPPER_ARM, 7, elbow, right ? CANNON : GAUNTLET,
                    right ? hand -> coils(hand, sink, a) : null);
        }
        pose.popPose();
    }

    /** The cannon's coils, lit one by one through the charge, the muzzle swelling with light, and the shot. */
    private static void coils(PoseStack pose, Voxels.Sink sink, GemStands.Anim a) {
        float u = a.ultimate(), t = a.t();
        float charged = u > 0 && u < FIRE ? u / FIRE : 0;
        for (int i = 0; i < 3; i++) {
            boolean lit = charged > 0.25f + 0.22f * i;
            float y = -8.6f - 1.7f * i, r = 1.85f;
            int color = lit ? WHITE : STEEL;
            Kind kind = lit ? Kind.GLOW : Kind.SOLID;
            sink.box(pose, -r, y - 0.35f, -r, r, y + 0.35f, -r + 0.45f, color, kind);
            sink.box(pose, -r, y - 0.35f, r - 0.45f, r, y + 0.35f, r, color, kind);
            sink.box(pose, -r, y - 0.35f, -r + 0.45f, -r + 0.45f, y + 0.35f, r - 0.45f, color, kind);
            sink.box(pose, r - 0.45f, y - 0.35f, -r + 0.45f, r, y + 0.35f, r - 0.45f, color, kind);
        }
        if (charged > 0.75f) {
            float s = 0.4f + 1.4f * (charged - 0.75f) / 0.25f;
            pose.pushPose();
            pose.translate(0, -15.3f, 0);
            pose.mulPose(Axis.YP.rotationDegrees(t * 12));
            Voxels.star(pose, sink, s, WHITE, CYAN);
            pose.popPose();
        }
        float beam = Voxels.keys(u, BEAM);
        if (beam > 0.01f) {
            float w = 0.95f * beam;
            sink.box(pose, -w, -14.6f - 70, -w, w, -14.6f, w, WHITE, Kind.GLOW);
            sink.box(pose, -w * 2.2f, -14.6f - 70, -w * 2.2f, w * 2.2f, -14.6f, w * 2.2f, CYAN, Kind.GLASS);
            pose.pushPose();
            pose.translate(0, -15.5f, 0);
            Voxels.star(pose, sink, 3.2f * beam, WHITE, CYAN);
            pose.popPose();
        }
    }

    /** Sparks jumping about it: short bent strokes of light, a few at a time, more as it acts. */
    private static void sparks(PoseStack pose, Voxels.Sink sink, float t, GemStands.Anim a, float dash) {
        int beat = (int) Math.floor(t / 2);
        int count = 2 + Math.round(4 * a.abilityPose() + 5 * a.ultimatePose());
        for (int i = 0; i < count; i++) {
            if (Voxels.hash(beat, i * 5 + 1) < 0.35f) continue;
            float angle = 360 * Voxels.hash(beat, i * 5 + 2), radius = 6 + 7 * Voxels.hash(beat, i * 5 + 3);
            float y = -12 + 30 * Voxels.hash(beat, i * 5 + 4);
            pose.pushPose();
            pose.translate(0, 0, -9 * dash);
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.translate(radius, y, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(360 * Voxels.hash(beat, i * 5 + 5)));
            float len = 1.5f + 2 * Voxels.hash(beat, i * 7);
            sink.box(pose, -0.15f, 0, -0.15f, 0.15f, len, 0.15f, WHITE, Kind.GLOW);
            pose.translate(0, len, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(70));
            sink.box(pose, -0.15f, 0, -0.15f, 0.15f, len * 0.7f, 0.15f, CYAN, Kind.GLOW);
            pose.popPose();
        }
    }
}
