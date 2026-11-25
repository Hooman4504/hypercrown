package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.client.ClientEvents;
import com.hooman.hypercrown.config.HypercrownClientConfig;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownStyle;
import com.hooman.hypercrown.crown.CrownVisuals;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The Hypercrown's shader visuals: its abilities (from the server's {@link CrownVisuals} events), and the halo and
 * aura of everyone wearing one. Each is drawn in the crown's own colours and design ({@link CrownStyle}), which travel
 * with the event or the worn crown. Like the gem painters, every effect is a pure function of its event and the time,
 * so all viewers see the same thing, and nothing here is a particle.
 */
final class CrownFxPainters {
    private CrownFxPainters() {}

    private static final double AURA_RANGE = 64;
    private static final float[] DARK = Fx.rgb(0.05, 0.02, 0.09);

    private static float[] primary(FxEffect e) {
        return e.extra(1, -1) < 0 ? Fx.color(e.gem) : Fx.rgb(e.extra(1, 1), e.extra(2, 0.78f), e.extra(3, 0.2f));
    }

    private static float[] secondary(FxEffect e) {
        return Fx.rgb(e.extra(4, 0.64f), e.extra(5, 0.3f), e.extra(6, 1));
    }

    private static float[] rgb(int color) {
        return Fx.rgb(((color >> 16) & 0xFF) / 255.0, ((color >> 8) & 0xFF) / 255.0, (color & 0xFF) / 255.0);
    }

    static void paint(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float view, GemFxPainters.Accents accents) {
        float[] a = primary(e), b = secondary(e);
        float k = Fx.intensity(e.gem);
        switch (Math.round(e.extra(0, 0))) {
            case CrownVisuals.MODE_BEAM -> beam(d, e, pos, age, t, a, b, k, view, accents);
            case CrownVisuals.MODE_WARP -> warp(d, e, pos, t, a, b, k, view, accents);
            case CrownVisuals.MODE_STREAK -> streak(d, e, pos, t, a, b, k);
            case CrownVisuals.MODE_NOVA -> nova(d, e, pos, age, t, a, b, k, view, accents);
            case CrownVisuals.MODE_CHAIN -> chain(d, e, pos, age, t, a, k);
            case CrownVisuals.MODE_SNARE -> snare(d, e, pos, t, a, b, k, view, accents);
            case CrownVisuals.MODE_PERMAFROST -> permafrost(d, e, pos, t, a, b, k);
            case CrownVisuals.MODE_CORONA -> corona(d, e, pos, age, t, a, b, k, view, accents);
            case CrownVisuals.MODE_SIGIL -> sigil(d, e, pos, t, a, b, k);
            case CrownVisuals.MODE_TEMPEST -> tempest(d, e, pos, age, t, a, b, k, view, accents);
            case CrownVisuals.MODE_SOCKET -> socket(d, e, pos, t, Fx.color(e.gem), k);
            case CrownVisuals.MODE_REAP -> reap(d, e, pos, age, t, a, k, view, accents);
            case CrownVisuals.MODE_REAP_SNAP -> reapSnap(d, e, pos, age, t, k, view, accents);
            case CrownVisuals.MODE_SHADOW_BOX -> shadowBox(d, e, pos, age, t, a, b, k);
            case CrownVisuals.MODE_POCKET_GATE -> PocketFxPainters.gate(d, e, pos, age, a, b, k, view, accents);
            case CrownVisuals.MODE_STAR -> StarFxPainters.envelope(d, e, a, b, k);
            case CrownVisuals.MODE_STAR_BOOM -> StarFxPainters.boom(d, e, pos, age, t, a, k, view, accents);
            case CrownVisuals.MODE_STAR_CRASH -> StarFxPainters.crash(d, e, pos, age, t, a, k, view, accents);
            default -> { }
        }
    }

    /**
     * 0 with the camera at a point, rising to 1 once it is {@code range} blocks away. What bursts around a viewer is
     * dimmed by this, so the wearer's own abilities never white out their own screen.
     */
    private static float clear(FxDraw d, Vec3 point, double range) {
        return Fx.clamp01(d.camera().distanceTo(point) / Math.max(0.01, range));
    }

    /** The same, but never darker than {@code floor}: for shells the viewer may be standing inside. */
    private static float shell(FxDraw d, Vec3 center, double radius, float floor) {
        return floor + (1 - floor) * clear(d, center, radius * 1.2);
    }

    /** Two unit vectors across a direction. */
    private static Vec3[] basis(Vec3 axis) {
        Vec3 reference = Math.abs(axis.y) > 0.94 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = axis.cross(reference).normalize();
        return new Vec3[]{right, right.cross(axis).normalize()};
    }

    // ------------------------------------------------------------------ Energy Beam

    /**
     * A lance of light: a white-hot core in a coloured sheath, shock rings thrown off along its length, and a burst
     * where it ends. The design changes what wraps the core: plain rings, a twin helix, or crawling lightning.
     */
    private static void beam(FxDraw d, FxEffect e, Vec3 from, float age, float t, float[] a, float[] b, float k, float view, GemFxPainters.Accents accents) {
        Vec3 span = e.aux;
        double length = span.length();
        if (length < 0.01) return;
        Vec3 axis = span.scale(1 / length);
        Vec3 to = from.add(span);
        Vec3[] across = basis(axis);
        float charge = Math.max(0.2f, e.extra(CrownVisuals.HEADER, 1));
        float blast = e.extra(CrownVisuals.HEADER + 1, 4);
        int design = Math.round(e.extra(7, 0));
        // The beam itself burns for the first half and thins away; what it threw off lingers.
        float burn = Fx.fade(t / 0.55f);
        float strike = Fx.fade(t / 0.18f);
        double width = e.radius * (0.9 + 0.8 * strike) * (0.35 + 0.65 * burn);
        float[] hot = Fx.mix(a, Fx.WHITE, 0.7);
        float scroll = d.time * 0.9f;
        if (burn > 0) {
            d.beam(FxLayer.BAND, from, to, width * 4.5, a, 0.55f * burn * k, scroll * 0.2f, scroll * 0.2f + (float) length * 0.15f);
            d.beam(FxLayer.BAND, from, to, width * 2.2, Fx.mix(a, b, 0.5), 0.8f * burn * k, -scroll * 0.3f, -scroll * 0.3f + (float) length * 0.2f);
            d.beam(FxLayer.ARC, from, to, width * 1.1, hot, (0.7f + 0.3f * strike) * burn * k, scroll, scroll + (float) length * 0.5f);
            switch (design) {
                case 1 -> helix(d, from, axis, across, length, width, b, burn * k, d.time);
                case 2 -> {
                    int arcs = Math.max(2, (int) (length / 7));
                    long flicker = e.seed + (long) (age / 2);
                    for (int i = 0; i < arcs; i++) {
                        double s0 = length * i / arcs, s1 = length * (i + 1) / arcs;
                        Vec3 p0 = from.add(axis.scale(s0)).add(offset(across, flicker, i, width * 2.4));
                        Vec3 p1 = from.add(axis.scale(s1)).add(offset(across, flicker, i + 1, width * 2.4));
                        d.lightning(p0, p1, flicker * 31 + i, 0.16 + 0.1 * charge, b, 0.85f * burn * k, 7);
                    }
                }
                default -> { }
            }
        }
        // Shock rings: thrown off the line as the beam passes, widening and fading. They give the beam its volume
        // from every angle, including straight down its length.
        int rings = Math.min(d.segments(22), Math.max(3, (int) (length / 3.2)));
        float open = Fx.easeOut(t);
        for (int i = 0; i < rings; i++) {
            double along = length * (i + 0.5) / rings;
            float lag = (float) (along / length) * 0.25f;
            float rt = Fx.clamp01((t - lag * 0.3f) / 0.8f);
            if (rt <= 0 || rt >= 1) continue;
            double r = e.radius * (1.2 + 3.2 * Fx.easeOut(rt)) * (design == 0 ? 1.15 : 0.9);
            Vec3 center = from.add(axis.scale(along));
            d.hoop(FxLayer.BAND, center, across[0], across[1], r * 0.86, r, i % 2 == 0 ? a : b, 0.5f * Fx.fade(rt) * k * (0.25f + 0.75f * clear(d, center, 7)),
                    d.time * 0.05f + i, 28);
        }
        // Muzzle: a flare and two rings opening around the wearer's brow.
        float muzzle = clear(d, from, 5);
        d.billboard(FxLayer.DISC, from, (0.9 + 1.8 * charge) * (0.4 + 0.6 * strike), hot, 0.9f * Fx.fade(t / 0.4f) * k * d.flash * muzzle, d.time * 0.02f);
        for (int i = 0; i < 2; i++) {
            double r = (0.5 + i * 0.55) * (0.6 + 1.6 * open) * (0.6 + 0.4 * charge);
            d.hoop(FxLayer.BAND, from.add(axis.scale(0.2 + i * 0.5)), across[0], across[1], r * 0.8, r, i == 0 ? hot : b, 0.7f * Fx.fade(t / 0.7f) * k * (0.3f + 0.7f * muzzle),
                    (i == 0 ? 1 : -1) * d.time * 0.08f, 36);
        }
        // Impact: a fireball of light, a ring across the beam, and sparks flying off.
        double burstR = blast * (0.25 + 0.75 * open);
        float burst = shell(d, to, blast, 0.3f);
        d.sphere(FxLayer.BAND, to, burstR, false, a, 0.75f * Fx.fade(t) * k * burst, d.time * 0.03f, 28);
        d.sphere(FxLayer.BAND, to, burstR * 0.6, false, b, 0.5f * Fx.fade(t / 0.7f) * k * burst, -d.time * 0.05f, 20);
        d.billboard(FxLayer.DISC, to, blast * (0.8 + 1.2 * strike), hot, Fx.fade(t / 0.45f) * k * d.flash * clear(d, to, blast * 2.5), d.time * 0.01f);
        d.hoop(FxLayer.BAND, to.subtract(axis.scale(0.2)), across[0], across[1], burstR * 1.1, burstR * 1.35, hot, 0.8f * Fx.fade(t) * k, d.time * 0.02f, 48);
        int sparks = d.segments(18);
        for (int i = 0; i < sparks; i++) {
            Vec3 dir = new Vec3(Fx.unit(e.seed, i, 1) - 0.5, Fx.unit(e.seed, i, 2) - 0.3, Fx.unit(e.seed, i, 3) - 0.5).normalize();
            double reach = blast * (0.6 + 1.4 * Fx.unit(e.seed, i, 4)) * open;
            Vec3 tip = to.add(dir.scale(reach));
            d.beam(FxLayer.ARC, tip.subtract(dir.scale(Math.min(reach, 0.9 + 0.8 * charge))), tip, 0.09, i % 3 == 0 ? b : hot, 0.9f * Fx.fade(t) * k, i, i + 1);
        }
        float near = (float) Math.max(0, 1 - d.camera().distanceTo(to) / 70.0);
        accents.flash(0.2f * charge * strike * Math.max(view * 0.5f, near), hot);
        accents.heat = Math.max(accents.heat, 0.35f * burn * near);
        float[] screen = d.screenDisc(to, blast * (0.4 + 1.6 * open));
        if (screen != null) accents.ripple(0.8f * charge * Fx.fade(t) * near, screen[0], screen[1], screen[2], 0.02f + screen[2] * 0.22f, 0);
    }

    private static Vec3 offset(Vec3[] across, long seed, int i, double reach) {
        return across[0].scale((Fx.unit(seed, i, 5) - 0.5) * 2 * reach).add(across[1].scale((Fx.unit(seed, i, 6) - 0.5) * 2 * reach));
    }

    /** Two ribbons winding around a line in opposite phase. */
    private static void helix(FxDraw d, Vec3 from, Vec3 axis, Vec3[] across, double length, double width, float[] color, float alpha, float time) {
        int steps = Math.min(d.segments(110), Math.max(12, (int) (length * 2.2)));
        double r = width * 1.7 + 0.12;
        for (int strand = 0; strand < 2; strand++) {
            Vec3 prev = null;
            for (int i = 0; i <= steps; i++) {
                double along = length * i / steps;
                double angle = along * 1.15 - time * 0.55 + strand * Math.PI;
                Vec3 p = from.add(axis.scale(along)).add(across[0].scale(Math.cos(angle) * r)).add(across[1].scale(Math.sin(angle) * r));
                if (prev != null) d.beam(FxLayer.BAND, prev, p, 0.2 + width * 0.35, color, 0.85f * alpha, i * 0.2f, i * 0.2f + 0.2f);
                prev = p;
            }
        }
    }

    // ------------------------------------------------------------------ teleports

    /**
     * Space folding around a teleport. Leaving, it falls in on the point the wearer stood at; arriving, it snaps back
     * outward as a shock sphere. On screen the picture itself bends around the point: pinched inward, then a ring of
     * refraction running out.
     */
    private static void warp(FxDraw d, FxEffect e, Vec3 pos, float t, float[] a, float[] b, float k, float view, GemFxPainters.Accents accents) {
        boolean arriving = e.extra(CrownVisuals.HEADER, 1) > 0.5f;
        float near = (float) Math.max(0, 1 - d.camera().distanceTo(pos) / 60.0);
        float[] hot = Fx.mix(a, Fx.WHITE, 0.6);
        if (arriving) {
            float open = Fx.easeOut(t);
            double r = e.radius * (0.15 + 0.85 * open);
            float around = shell(d, pos, e.radius, 0.2f);
            d.sphere(FxLayer.BAND, pos, r, false, a, 0.42f * Fx.fade(t) * k * around, d.time * 0.04f, 30);
            d.sphere(FxLayer.BAND, pos, r * 0.62, false, b, 0.3f * Fx.fade(t / 0.75f) * k * around, -d.time * 0.06f, 22);
            d.ring(FxLayer.BAND, pos, r * 0.9, r * 1.15, -0.85, hot, 0.7f * Fx.fade(t) * k, d.time * 0.03f, 56);
            d.billboard(FxLayer.DISC, pos, 0.8 + e.radius * 0.5 * Fx.fade(t / 0.35f), hot, Fx.fade(t / 0.35f) * k * d.flash * clear(d, pos, e.radius * 2.5), 0);
            d.beam(FxLayer.BAND, pos.add(0, -0.9, 0), pos.add(0, 2.2 + 3 * open, 0), 0.7 * Fx.fade(t), b, 0.5f * Fx.fade(t) * k, d.time * 0.2f, d.time * 0.2f + 2);
            float[] screen = d.screenDisc(pos, e.radius * (0.2 + 1.5 * open));
            if (screen != null) accents.ripple(Fx.fade(t) * near, screen[0], screen[1], screen[2], 0.015f + screen[2] * 0.2f, 0.9f * Fx.fade(t / 0.3f));
        } else {
            float close = Fx.easeIn(t);
            double r = e.radius * (1 - close);
            d.sphere(FxLayer.BAND, pos, r, false, b, 0.7f * Fx.window(t, 0.15, 0.6) * k * shell(d, pos, e.radius, 0.25f), -d.time * 0.08f, 26);
            d.sphere(FxLayer.SMOKE, pos, 0.25 + 0.6 * Fx.window(t, 0.3, 0.6), false, DARK, 0.85f * Fx.window(t, 0.2, 0.7) * k, d.time * 0.02f, 16);
            for (int i = 0; i < 3; i++) {
                double ring = r * (0.5 + 0.25 * i);
                d.ring(FxLayer.BAND, pos, ring * 0.85, ring, -0.6 + 0.6 * i, i == 1 ? hot : a, 0.6f * Fx.window(t, 0.1, 0.7) * k, d.time * 0.1f * (i + 1), 44);
            }
            float[] screen = d.screenDisc(pos, e.radius * 0.9);
            if (screen != null) accents.ripple(Fx.window(t, 0.25, 0.6) * near, screen[0], screen[1], screen[2] * (1 - 0.6f * close), 0.01f + screen[2] * 0.18f,
                    1.2f * Fx.window(t, 0.3, 0.6));
        }
    }

    /** The cut a Phase Dash leaves: a ribbon of shadow edged with light, closing from the end it started at. */
    private static void streak(FxDraw d, FxEffect e, Vec3 from, float t, float[] a, float[] b, float k) {
        Vec3 span = e.aux;
        double length = span.length();
        if (length < 0.01) return;
        Vec3 axis = span.scale(1 / length);
        Vec3 tail = from.add(span.scale(Fx.clamp01(t * 1.3 - 0.15)));
        Vec3 to = from.add(span);
        float alpha = Fx.fade(t) * k;
        d.beam(FxLayer.SMOKE, tail, to, e.radius * 1.5, DARK, 0.8f * alpha, 0, 1);
        d.beam(FxLayer.BAND, tail, to, e.radius * 2.6, b, 0.6f * alpha, d.time * 0.4f, d.time * 0.4f + (float) length * 0.2f);
        d.beam(FxLayer.ARC, tail, to, 0.14, Fx.mix(a, Fx.WHITE, 0.5), 0.9f * alpha, d.time, d.time + (float) length);
        Vec3[] across = basis(axis);
        int cuts = Math.max(3, (int) (length / 2.2));
        for (int i = 0; i < cuts; i++) {
            double along = length * (i + 0.5) / cuts;
            if (along < length * (t * 1.3 - 0.15)) continue;
            double r = e.radius * (0.5 + 0.9 * t);
            d.hoop(FxLayer.BAND, from.add(axis.scale(along)), across[0], across[1], r * 0.8, r, i % 2 == 0 ? a : b, 0.5f * alpha, i, 24);
        }
    }

    // ------------------------------------------------------------------ area abilities

    /** A blast of fire and light bursting off the wearer. */
    private static void nova(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] a, float[] b, float k, float view, GemFxPainters.Accents accents) {
        float open = Fx.easeOut(t);
        double r = e.radius * open;
        float[] hot = Fx.mix(a, Fx.WHITE, 0.65);
        float around = shell(d, pos, e.radius, 0.25f);
        d.sphere(FxLayer.BAND, pos, r, false, a, 0.85f * Fx.fade(t) * k * around, d.time * 0.03f, 36);
        d.sphere(FxLayer.BAND, pos, r * 0.7, false, b, 0.5f * Fx.fade(t / 0.8f) * k * around, -d.time * 0.05f, 28);
        d.sphere(FxLayer.SMOKE, pos, r * 0.45, false, Fx.mix(a, DARK, 0.6), 0.3f * Fx.window(t, 0.1, 0.5) * k * around, d.time * 0.02f, 20);
        d.ring(FxLayer.BAND, pos, r * 0.86, r * 1.06, -0.9, hot, 0.9f * Fx.fade(t) * k, d.time * 0.03f, 80);
        float second = Fx.clamp01((t - 0.18) / 0.82);
        if (second > 0) d.ring(FxLayer.BAND, pos, e.radius * Fx.easeOut(second) * 0.8, e.radius * Fx.easeOut(second) * 0.92, -0.85, b, 0.6f * Fx.fade(second) * k, -d.time * 0.04f, 64);
        d.billboard(FxLayer.DISC, pos, 1.5 + e.radius * 0.7 * Fx.fade(t / 0.4f), hot, Fx.fade(t / 0.4f) * k * d.flash * clear(d, pos, e.radius), d.time * 0.01f);
        int embers = d.segments(26);
        for (int i = 0; i < embers; i++) {
            double angle = Math.PI * 2 * Fx.unit(e.seed, i, 1);
            double lift = 0.15 + 0.8 * Fx.unit(e.seed, i, 2);
            Vec3 dir = new Vec3(Math.cos(angle), lift, Math.sin(angle)).normalize();
            double reach = e.radius * (0.5 + 0.7 * Fx.unit(e.seed, i, 3)) * open;
            Vec3 tip = pos.add(dir.scale(reach)).add(0, -2.2 * t * t, 0);
            d.beam(FxLayer.ARC, tip.subtract(dir.scale(Math.min(reach, 1.3))), tip, 0.1, i % 2 == 0 ? hot : b, 0.9f * Fx.fade(t) * k, i, i + 1);
        }
        accents.flash(0.22f * Fx.fade(t / 0.3f) * view, hot);
        accents.heat = Math.max(accents.heat, 0.5f * Fx.fade(t) * view);
        float[] screen = d.screenDisc(pos, e.radius * (0.2 + 0.9 * open));
        if (screen != null) accents.ripple(0.7f * Fx.fade(t) * view, screen[0], screen[1], screen[2], 0.02f + screen[2] * 0.15f, 0);
    }

    /** Lightning leaping from the wearer through each target in turn, re-forking every other tick. */
    /**
     * REAP (see Reap): a dark portal and a chain for each hold, in the order they come: the legs' from under the feet at
     * once, the arms' and head's from about the target a moment later (or one, for anything that isn't a player). Each
     * chain shoots out to its hold and wraps it; loose chain spools out of the portals and floats as if there were no
     * gravity, its swaying dying away; then the chains are reeled back hard and snap: pieces fly off and fade, and what
     * is left goes back into the portals, which close.
     */
    private static void reap(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] a, float k, float view, GemFxPainters.Accents accents) {
        int chains = Math.round((float) e.aux.z);
        if (e.extra == null || chains <= 0) return;
        float[] ink = Fx.rgb(0.03, 0.0, 0.05);
        boolean limbs = chains > 1;
        for (int i = 0; i < chains; i++) {
            int at = CrownVisuals.HEADER + i * 6;
            if (e.extra.length < at + 6) break;
            Vec3 portal = pos.add(e.extra[at], e.extra[at + 1], e.extra[at + 2]);
            Vec3 hold = pos.add(e.extra[at + 3], e.extra[at + 4], e.extra[at + 5]);
            float since = age - (limbs && i >= 2 ? com.hooman.hypercrown.crown.CrownTuning.REAP_ARMS_AT : 0);
            if (since < 0) continue;
            boolean underFoot = !limbs || i < 2;
            Vec3 facing = underFoot ? new Vec3(0, 1, 0) : hold.subtract(portal).normalize();
            float open = Fx.easeOut(since / 4) * Fx.fade((age - com.hooman.hypercrown.crown.CrownTuning.REAP_SNAP_AT - 8) / 8);
            reapPortal(d, portal, facing, (underFoot ? 0.3 : 0.42) * open, ink, a, k);
            reapChain(d, portal, hold, since, age, e.seed + i * 7919L, ink, k);
        }
    }

    /** A small dark portal: a black disc facing {@code facing}, rimmed in the crown's colour. */
    private static void reapPortal(FxDraw d, Vec3 c, Vec3 facing, double r, float[] ink, float[] rim, float k) {
        if (r <= 0.01) return;
        FxDraw.Frame f = FxDraw.Frame.tiltedTo(facing);
        d.hoop(FxLayer.SMOKE, c, f.x(), f.z(), 0, r, ink, 0.95f * k, 0, 24);
        d.hoop(FxLayer.BAND, c, f.x(), f.z(), r * 0.82, r * 1.12, rim, 0.85f * k, d.time * 0.2f, 24);
    }

    /** One of REAP's chains, from its portal to what it holds, {@code since} ticks after its portal opened (see {@link #reap}). */
    private static void reapChain(FxDraw d, Vec3 portal, Vec3 hold, float since, float age, long seed, float[] ink, float k) {
        int snap = com.hooman.hypercrown.crown.CrownTuning.REAP_SNAP_AT, reel = com.hooman.hypercrown.crown.CrownTuning.REAP_REEL_AT;
        Vec3 span = hold.subtract(portal);
        double length = span.length();
        if (length < 0.05) return;
        Vec3 dir = span.scale(1 / length);
        Vec3 side = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), lift = side.cross(dir).normalize();
        double phase = Fx.unit(seed, 0, 51) * Math.PI * 2;
        // Slack: chain spooling out from six ticks on, swaying less and less, and gone again as it is reeled in hard.
        double spool = Fx.clamp01((since - 6) / 30.0), sway = Math.exp(-0.06 * Math.max(0, since - 6));
        double reeled = Fx.clamp01((age - reel) / (double) (snap - reel)), slack = spool * (1 - reeled * reeled);
        double drift = d.time * 0.18;
        if (age < snap) {
            double reach = Fx.easeOut(since / 4);
            int links = Math.max(4, (int) (length * (1 + slack * 0.8) / 0.2));
            Vec3 prev = null;
            for (int j = 0; j <= links; j++) {
                double s = j / (double) links * reach;
                double bulge = Math.sin(Math.PI * s) * slack * (0.55 + 0.25 * sway * Math.sin(drift + phase));
                double wave = Math.sin(Math.PI * 2 * s + drift * 0.7 + phase) * 0.18 * slack * sway;
                Vec3 p = portal.add(span.scale(s)).add(lift.scale(bulge)).add(side.scale(wave));
                d.solidDisc(p, j % 2 == 0 ? 0.075 : 0.055, ink, k);
                if (prev != null) d.beam(FxLayer.SMOKE, prev, p, 0.12, ink, 0.7f * k, 0, 1);
                prev = p;
            }
            if (reach >= 0.99) { // wrapped round what it holds
                FxDraw.Frame f = FxDraw.Frame.tiltedTo(dir);
                for (int j = 0; j < 8; j++) {
                    double angle = Math.PI * 2 * j / 8 + d.time * 0.05;
                    d.solidDisc(f.at(hold, Math.cos(angle) * 0.2, 0, Math.sin(angle) * 0.2), 0.06, ink, k);
                }
            }
            if (slack > 0.02) { // loose chain floating out of the portal
                Vec3 out = dir.scale(-1).add(lift.scale(0.6)).normalize();
                double loose = 1.5 * slack;
                int n = Math.max(1, (int) (loose / 0.2));
                for (int j = 1; j <= n; j++) {
                    double s = j / (double) n;
                    Vec3 p = portal.add(out.scale(s * loose))
                            .add(side.scale(Math.sin(s * 4 + drift + phase) * 0.35 * s * (0.3 + sway)))
                            .add(lift.scale(Math.cos(s * 3 + drift * 0.8 + phase) * 0.25 * s * (0.3 + sway)));
                    d.solidDisc(p, j % 2 == 0 ? 0.06 : 0.045, ink, k * (float) (1 - 0.3 * s));
                }
            }
            return;
        }
        // Snapped: the half at the portal goes back in; the rest breaks into pieces that fly off and fade.
        float after = age - snap;
        Vec3 stub = portal.add(span.scale(0.5)).lerp(portal, Fx.clamp01(after / 6.0));
        int links = Math.max(2, (int) (portal.distanceTo(stub) / 0.2));
        for (int j = 0; j <= links; j++) d.solidDisc(portal.lerp(stub, j / (double) links), 0.065, ink, k);
        float fade = Fx.fade(after / 12f);
        if (fade <= 0) return;
        for (int j = 0; j < 6; j++) {
            Vec3 from = portal.add(span.scale(0.5 + 0.5 * j / 6.0));
            Vec3 fly = new Vec3(Fx.unit(seed, j, 52) - 0.5, Fx.unit(seed, j, 53) * 0.6, Fx.unit(seed, j, 54) - 0.5).normalize().add(dir.scale(0.6));
            d.solidDisc(from.add(fly.scale(after * 0.12)).add(0, -0.01 * after * after, 0), 0.07, ink, fade * k);
        }
    }

    /**
     * Shadow Summon's box (see ShadowSummon), in the crown's colours. A marked corner glows where it is, and its wearer
     * also sees the box run from it to the block they are looking at: red while that would be too big. Anything taken
     * into the shadows is wrapped in a box of billowing ink that flares, then folds in on itself and is gone; anything
     * summoned comes out of one that unfolds, then thins away.
     */
    private static void shadowBox(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] a, float[] b, float k) {
        int at = CrownVisuals.HEADER;
        Vec3 lo = pos, hi = pos.add(e.aux);
        if (e.extra(at, 0) < 0.5f) {
            boolean arriving = e.extra(at + 5, 0) > 0.5f;
            Vec3 c = lo.add(hi).scale(0.5);
            double side = Math.max(e.aux.x, Math.max(e.aux.y, e.aux.z));
            // Arriving, the ink is already wrapped round what came out (which is there at once), drawing in onto it.
            double scale = arriving ? 1 + 0.18 * (1 - Fx.easeOut(age / 4f)) : 1 - Fx.clamp01((age - 6) / 12.0) * Fx.clamp01((age - 6) / 12.0);
            Vec3 l = c.add(lo.subtract(c).scale(scale)), h = c.add(hi.subtract(c).scale(scale));
            float ink = arriving ? Fx.fade((age - 4) / 14f) : Fx.easeOut(age / 4f) * Fx.fade((age - 14) / 6f);
            inkBox(d, l, h, ink * 0.95f * k);
            float edges = Fx.easeOut(age / 3f) * Fx.fade((age - (arriving ? 4 : 8)) / 12f) * k;
            double width = Math.min(0.16, 0.05 + 0.012 * side);
            boxEdges(d, l, h, width * 2.2, a, 0.5f * edges);
            boxEdges(d, l, h, width, Fx.mix(a, Fx.WHITE, 0.55), edges);
            return;
        }
        float pulse = Fx.easeOut(age / 4f) * (0.8f + 0.2f * Mth.sin(d.time * 0.25f)) * k;
        Vec3 cornerLo = lo.subtract(0.02, 0.02, 0.02), cornerHi = lo.add(1.02, 1.02, 1.02);
        boxEdges(d, cornerLo, cornerHi, 0.16, b, 0.45f * pulse);
        boxEdges(d, cornerLo, cornerHi, 0.06, Fx.mix(b, Fx.WHITE, 0.5), pulse);
        Minecraft mc = Minecraft.getInstance();
        int owner = Math.round(e.extra(at + 1, -1)) | (Math.round(e.extra(at + 2, 0)) << 16);
        if (mc.player == null || mc.player.getId() != owner) return;
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(true);
        net.minecraft.world.phys.HitResult hit = mc.player.pick(e.extra(at + 4, 32), partial, false);
        if (!(hit instanceof net.minecraft.world.phys.BlockHitResult block) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return;
        net.minecraft.core.BlockPos c = net.minecraft.core.BlockPos.containing(pos.add(0.5, 0.5, 0.5)), o = block.getBlockPos();
        Vec3 boxLo = new Vec3(Math.min(c.getX(), o.getX()), Math.min(c.getY(), o.getY()), Math.min(c.getZ(), o.getZ())).subtract(0.03, 0.03, 0.03);
        Vec3 boxHi = new Vec3(Math.max(c.getX(), o.getX()) + 1, Math.max(c.getY(), o.getY()) + 1, Math.max(c.getZ(), o.getZ()) + 1).add(0.03, 0.03, 0.03);
        int cap = Math.round(e.extra(at + 3, 30));
        boolean tooBig = boxHi.x - boxLo.x > cap + 0.1 || boxHi.y - boxLo.y > cap + 0.1 || boxHi.z - boxLo.z > cap + 0.1;
        float[] color = tooBig ? Fx.rgb(0.95, 0.12, 0.12) : a;
        boxEdges(d, boxLo, boxHi, 0.18, color, 0.4f * pulse);
        boxEdges(d, boxLo, boxHi, 0.065, Fx.mix(color, Fx.WHITE, 0.5), 0.95f * pulse);
    }

    /** The six faces of a box, as billowing shadow. */
    private static void inkBox(FxDraw d, Vec3 lo, Vec3 hi, float alpha) {
        if (alpha <= 0.002f) return;
        float[] ink = Fx.rgb(0.035, 0.0, 0.06);
        double x0 = lo.x, y0 = lo.y, z0 = lo.z, x1 = hi.x, y1 = hi.y, z1 = hi.z;
        float u = (float) Math.max(1, Math.max(x1 - x0, z1 - z0) * 0.4);
        d.quad(FxLayer.SMOKE, new Vec3(x0, y0, z0), new Vec3(x1, y0, z0), new Vec3(x1, y1, z0), new Vec3(x0, y1, z0), ink, alpha, u);
        d.quad(FxLayer.SMOKE, new Vec3(x1, y0, z1), new Vec3(x0, y0, z1), new Vec3(x0, y1, z1), new Vec3(x1, y1, z1), ink, alpha, u);
        d.quad(FxLayer.SMOKE, new Vec3(x0, y0, z1), new Vec3(x0, y0, z0), new Vec3(x0, y1, z0), new Vec3(x0, y1, z1), ink, alpha, u);
        d.quad(FxLayer.SMOKE, new Vec3(x1, y0, z0), new Vec3(x1, y0, z1), new Vec3(x1, y1, z1), new Vec3(x1, y1, z0), ink, alpha, u);
        d.quad(FxLayer.SMOKE, new Vec3(x0, y1, z0), new Vec3(x1, y1, z0), new Vec3(x1, y1, z1), new Vec3(x0, y1, z1), ink, alpha, u);
        d.quad(FxLayer.SMOKE, new Vec3(x0, y0, z1), new Vec3(x1, y0, z1), new Vec3(x1, y0, z0), new Vec3(x0, y0, z0), ink, alpha, u);
    }

    /** The twelve edges of a box, as glowing lines. */
    private static void boxEdges(FxDraw d, Vec3 lo, Vec3 hi, double width, float[] color, float alpha) {
        if (alpha <= 0.002f) return;
        Vec3[] corners = new Vec3[8];
        for (int i = 0; i < 8; i++) corners[i] = new Vec3((i & 1) == 0 ? lo.x : hi.x, (i & 2) == 0 ? lo.y : hi.y, (i & 4) == 0 ? lo.z : hi.z);
        for (int i = 0; i < 8; i++)
            for (int bit = 1; bit < 8; bit <<= 1)
                if ((i & bit) == 0) {
                    Vec3 from = corners[i], to = corners[i | bit];
                    d.beam(FxLayer.BAND, from, to, width, color, alpha, 0, (float) from.distanceTo(to) * 0.25f);
                }
    }

    /** REAP's chains snapping at the target: a red burst if the blow landed, a white one if it was held off. */
    private static void reapSnap(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float k, float view, GemFxPainters.Accents accents) {
        boolean landed = e.aux.z > 0.5;
        float[] color = landed ? Fx.rgb(0.75, 0.04, 0.12) : Fx.WHITE;
        d.billboard(FxLayer.DISC, pos, 0.4 + 1.8 * Fx.easeOut(t), color, Fx.fade(t) * k * d.flash, d.time * 0.1f);
        d.billboard(FxLayer.DISC, pos, 0.3 + 0.8 * Fx.easeOut(t), Fx.mix(color, Fx.WHITE, 0.5), Fx.fade(t * 1.6) * k * d.flash, 0);
        if (age < 4) accents.flash(0.12f * view * Fx.fade(age / 4f), color);
    }

    private static void chain(FxDraw d, FxEffect e, Vec3 origin, float age, float t, float[] a, float k) {
        int count = (e.extra == null ? 0 : e.extra.length - CrownVisuals.HEADER) / 3;
        if (count < 2) return;
        float alpha = Fx.fade(t * t) * k;
        long flicker = e.seed + (long) (age / 2);
        float[] hot = Fx.mix(a, Fx.WHITE, 0.75);
        Vec3 prev = null;
        for (int i = 0; i < count; i++) {
            int at = CrownVisuals.HEADER + i * 3;
            Vec3 point = origin.add(e.extra(at, 0), e.extra(at + 1, 0), e.extra(at + 2, 0));
            if (prev != null) {
                d.lightning(prev, point, flicker * 17 + i, 0.5, a, 0.75f * alpha, 12);
                d.lightning(prev, point, flicker * 17 + i, 0.16, hot, alpha, 12);
                d.lightning(prev, point, flicker * 29 + i, 0.1, hot, 0.6f * alpha, 9);
                d.billboard(FxLayer.DISC, point, 1.1 + 0.6 * Fx.fade(t), hot, 0.9f * alpha * d.flash, i);
                d.hoop(FxLayer.BAND, point, new Vec3(1, 0, 0), new Vec3(0, 0, 1), 0.5 + 1.2 * t, 0.7 + 1.2 * t, a, 0.6f * alpha, i, 24);
            }
            prev = point;
        }
    }

    /** Time closing in: a clock face on the ground, rings falling inward on the wearer, and the dome it holds. */
    private static void snare(FxDraw d, FxEffect e, Vec3 pos, float t, float[] a, float[] b, float k, float view, GemFxPainters.Accents accents) {
        float alpha = Fx.window(t, 0.1, 0.6) * k;
        d.ground(FxLayer.DISC, pos, e.radius, 0.08, a, 0.55f * alpha, -d.time * 0.02f, true);
        d.sphere(FxLayer.BAND, pos, e.radius, true, b, 0.35f * alpha * shell(d, pos, e.radius, 0.4f), d.time * 0.01f, 40);
        for (int i = 0; i < 4; i++) {
            float rt = (t * 1.6f + i * 0.25f) % 1f;
            double r = e.radius * (1 - Fx.easeIn(rt) * 0.9);
            d.ring(FxLayer.BAND, pos, r - 0.25, r + 0.1, 0.12 + 0.05 * i, i % 2 == 0 ? a : b, 0.7f * Fx.window(rt, 0.15, 0.7) * alpha, d.time * 0.04f * (i % 2 == 0 ? 1 : -1), 72);
        }
        // The hands: two bars sweeping backward around the face.
        for (int i = 0; i < 2; i++) {
            double angle = -d.time * (i == 0 ? 0.25 : 0.04) + i;
            double reach = e.radius * (i == 0 ? 0.85 : 0.55);
            d.beam(FxLayer.BAND, pos.add(0, 0.2, 0), pos.add(Math.cos(angle) * reach, 0.2, Math.sin(angle) * reach), 0.35, Fx.mix(a, Fx.WHITE, 0.5), 0.7f * alpha, 0, 1);
        }
        accents.desaturate = Math.max(accents.desaturate, 0.45f * alpha * view);
    }

    /** Frost running out along the ground: a rolling front, the rime it leaves, and shards standing up behind it. */
    private static void permafrost(FxDraw d, FxEffect e, Vec3 pos, float t, float[] a, float[] b, float k) {
        float run = Fx.easeOut(Fx.clamp01(t / 0.4));
        double r = e.radius * run;
        float linger = Fx.fade(Fx.clamp01((t - 0.35) / 0.65));
        float[] pale = Fx.mix(a, Fx.WHITE, 0.7);
        d.ground(FxLayer.DISC, pos, r, 0.07, a, 0.6f * linger * k, d.time * 0.004f, true);
        if (run < 1) {
            d.ring(FxLayer.BAND, pos, r - 0.9, r + 0.3, 0.14, pale, 0.9f * k, d.time * 0.03f, 88);
            d.wall(FxLayer.BAND, pos, r, r * 0.97, 0.05, 1.5, a, 0.55f * k, d.time * 0.02f, 0.05f, 64);
        }
        int shards = d.segments(34);
        for (int i = 0; i < shards; i++) {
            double angle = Math.PI * 2 * Fx.unit(e.seed, i, 1);
            double at = e.radius * (0.2 + 0.8 * Math.sqrt(Fx.unit(e.seed, i, 2)));
            if (at > r) continue;
            float grown = Fx.clamp01((r - at) / 2.0);
            double height = (0.8 + 1.8 * Fx.unit(e.seed, i, 3)) * Fx.easeOut(grown);
            Vec3 base = pos.add(Math.cos(angle) * at, 0.05, Math.sin(angle) * at);
            Vec3 lean = new Vec3(Math.cos(angle) * 0.25, 1, Math.sin(angle) * 0.25).normalize();
            d.beam(FxLayer.BAND, base, base.add(lean.scale(height)), 0.3, i % 3 == 0 ? b : pale, 0.75f * linger * k, 0.2f, 0.8f);
            d.beam(FxLayer.ARC, base, base.add(lean.scale(height * 0.9)), 0.07, Fx.WHITE, 0.6f * linger * k, i, i + 0.5f);
        }
        d.sphere(FxLayer.BAND, pos, r, true, pale, 0.25f * Fx.fade(t / 0.5f) * k * shell(d, pos, e.radius, 0.4f), d.time * 0.01f, 36);
    }

    /** The burning mantle of the Corona: it follows its wearer, and shows how far it sears. */
    private static void corona(FxDraw d, FxEffect e, Vec3 fallback, float age, float t, float[] a, float[] b, float k, float view, GemFxPainters.Accents accents) {
        Minecraft mc = Minecraft.getInstance();
        Entity wearer = mc.level == null ? null : mc.level.getEntity(Math.round(e.extra(CrownVisuals.HEADER, -1)));
        float partial = d.time - (float) Math.floor(d.time);
        Vec3 pos = wearer == null ? fallback : wearer.getPosition(partial).add(0, wearer.getBbHeight() * 0.55, 0);
        boolean own = wearer != null && wearer == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
        float alpha = Fx.window(t, 0.06, 0.9) * k;
        float[] hot = Fx.mix(a, Fx.WHITE, 0.6);
        float pulse = 0.8f + 0.2f * (float) Math.sin(d.time * 0.5);
        // The reach, on the ground: what stands inside it burns.
        d.ring(FxLayer.BAND, pos, e.radius - 0.45, e.radius + 0.1, -0.8, a, 0.7f * alpha * pulse, d.time * 0.05f, 72);
        d.ring(FxLayer.BAND, pos, e.radius * 0.55, e.radius * 0.62, -0.82, b, 0.35f * alpha, -d.time * 0.07f, 56);
        for (int i = 0; i < 3; i++) {
            double tilt = d.time * 0.03 + i * 2.1;
            Vec3 u = new Vec3(Math.cos(tilt), 0.35 * Math.sin(tilt * 1.7 + i), Math.sin(tilt)).normalize();
            Vec3 v = u.cross(new Vec3(0, 1, 0)).normalize();
            double r = e.radius * (0.42 + 0.14 * i);
            d.hoop(FxLayer.BAND, pos, u, v, r * 0.93, r, i == 1 ? b : a, 0.5f * alpha, d.time * 0.06f * (i + 1), 48);
        }
        int tongues = d.segments(16);
        for (int i = 0; i < tongues; i++) {
            double angle = Math.PI * 2 * i / tongues + d.time * 0.05;
            float flick = (float) Fx.unit(e.seed + (long) (age / 3), i, 1);
            Vec3 foot = pos.add(Math.cos(angle) * e.radius * 0.95, -0.8, Math.sin(angle) * e.radius * 0.95);
            d.beam(FxLayer.BAND, foot, foot.add(0, 0.8 + 1.6 * flick, 0), 0.45, i % 2 == 0 ? a : hot, 0.55f * alpha, d.time * 0.3f, d.time * 0.3f + 1);
        }
        if (!own) { // nothing bright on the wearer's own eyes
            d.billboard(FxLayer.DISC, pos, 1.6 + 0.3 * pulse, hot, 0.55f * alpha * d.flash, d.time * 0.02f);
            d.sphere(FxLayer.BAND, pos, 1.25, false, a, 0.5f * alpha, d.time * 0.08f, 20);
        }
        accents.heat = Math.max(accents.heat, 0.3f * alpha * view);
    }

    /** The mark left where an anchor is set. */
    private static void sigil(FxDraw d, FxEffect e, Vec3 pos, float t, float[] a, float[] b, float k) {
        float alpha = Fx.window(t, 0.15, 0.6) * k;
        d.ground(FxLayer.DISC, pos, e.radius, 0.06, a, 0.7f * alpha, d.time * 0.03f, true);
        d.ring(FxLayer.BAND, pos, e.radius * 0.8, e.radius, 0.08, b, 0.7f * alpha, d.time * 0.05f, 48);
        d.ring(FxLayer.BAND, pos, e.radius * 1.4 * Fx.easeOut(t), e.radius * 1.4 * Fx.easeOut(t) + 0.25, 0.1, Fx.mix(a, Fx.WHITE, 0.5), 0.6f * Fx.fade(t) * k, 0, 48);
        d.beam(FxLayer.BAND, pos, pos.add(0, 5 * Fx.easeOut(t), 0), 0.5 * Fx.fade(t), a, 0.5f * Fx.fade(t) * k, d.time * 0.2f, d.time * 0.2f + 2);
    }

    /** The storm answering: wind wheeling out from the wearer, and a bolt from the sky on each foe it found. */
    private static void tempest(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] a, float[] b, float k, float view, GemFxPainters.Accents accents) {
        float open = Fx.easeOut(t);
        for (int i = 0; i < 4; i++) {
            double r = e.radius * open * (0.35 + 0.2 * i);
            d.ring(FxLayer.BAND, pos, r - 0.5, r, 0.2 + 0.5 * i, i % 2 == 0 ? a : b, 0.45f * Fx.fade(t) * k, d.time * 0.12f * (i % 2 == 0 ? 1 : -1), 72);
        }
        d.wall(FxLayer.BAND, pos, 1.2 + 2 * open, 2.4 + 5 * open, 0.1, 7 * open, a, 0.3f * Fx.fade(t) * k, d.time * 0.08f, 1.2f, 40);
        int count = (e.extra == null ? 0 : e.extra.length - CrownVisuals.HEADER) / 3;
        float strike = Fx.fade(t / 0.6f);
        long flicker = e.seed + (long) (age / 2);
        float[] hot = Fx.mix(a, Fx.WHITE, 0.8);
        for (int i = 0; i < count; i++) {
            int at = CrownVisuals.HEADER + i * 3;
            Vec3 ground = pos.add(e.extra(at, 0), e.extra(at + 1, 0), e.extra(at + 2, 0));
            Vec3 sky = ground.add((Fx.unit(e.seed, i, 1) - 0.5) * 10, 46, (Fx.unit(e.seed, i, 2) - 0.5) * 10);
            d.lightning(sky, ground, flicker * 13 + i, 1.1, a, 0.8f * strike * k, 16);
            d.lightning(sky, ground, flicker * 13 + i, 0.35, hot, strike * k, 16);
            d.billboard(FxLayer.DISC, ground.add(0, 0.6, 0), 2.6, hot, strike * k * d.flash, i);
            d.ring(FxLayer.BAND, ground, 1 + 3 * open, 1.5 + 3 * open, 0.12, b, 0.7f * Fx.fade(t) * k, i, 40);
        }
        if (count > 0) accents.flash(0.25f * Fx.fade(t / 0.25f) * view, hot);
    }

    /** A gem being set in the crown: motes of its colour spiral in to the brow, then a ring breaks from it. */
    private static void socket(FxDraw d, FxEffect e, Vec3 pos, float t, float[] gem, float k) {
        float[] hot = Fx.mix(gem, Fx.WHITE, 0.6);
        float gather = Fx.clamp01(t / 0.55);
        if (gather < 1) {
            for (int i = 0; i < 8; i++) {
                double angle = Math.PI * 2 * i / 8 + gather * 5;
                double r = e.radius * (1 - Fx.easeIn(gather));
                Vec3 p = pos.add(Math.cos(angle) * r, (1 - gather) * 0.8 * Math.sin(i * 1.7), Math.sin(angle) * r);
                d.billboard(FxLayer.DISC, p, 0.16 + 0.1 * gather, i % 2 == 0 ? gem : hot, 0.9f * k, i);
            }
        } else {
            float burst = (t - 0.55f) / 0.45f;
            double r = e.radius * 1.4 * Fx.easeOut(burst);
            d.ring(FxLayer.BAND, pos, r * 0.85, r, 0, gem, 0.9f * Fx.fade(burst) * k, d.time * 0.05f, 48);
            d.billboard(FxLayer.DISC, pos, 0.9 + 0.8 * Fx.fade(burst), hot, Fx.fade(burst) * k * d.flash, d.time * 0.03f);
            d.beam(FxLayer.BAND, pos, pos.add(0, 2.5 * Fx.easeOut(burst), 0), 0.3 * Fx.fade(burst), gem, 0.6f * Fx.fade(burst) * k, 0, 1);
        }
    }

    // ------------------------------------------------------------------ halo and aura

    /**
     * Every crowned player's halo and aura, and the Energy Beam gathering before the local player's eyes. Your own halo
     * and aura are not drawn in first person (unless the client setting asks for the aura), so nothing drifts across
     * your view.
     */
    static void auras(FxDraw d, ClientLevel level, Camera camera, float partial) {
        Vec3 eye = camera.getPosition();
        Minecraft mc = Minecraft.getInstance();
        for (Player player : level.players()) {
            if (player.isInvisible() || player.isSpectator() || !CrownHelper.isHypercrown(player) || !CrownHelper.isCrownActive(player)) continue;
            Vec3 feet = player.getPosition(partial);
            if (feet.distanceToSqr(eye) > AURA_RANGE * AURA_RANGE) continue;
            ItemStack crown = CrownHelper.wornCrown(player);
            CrownStyle style = CrownStyle.of(crown);
            List<CrownGems.Socketed> gems = CrownGems.of(crown);
            boolean own = player == camera.getEntity() && !camera.isDetached();
            // A crown with no gems only glimmers; each gem brightens it.
            float strength = 0.45f + 0.55f * (float) CrownGems.resonance(gems.size());
            float fade = (float) Math.max(0, 1 - feet.distanceTo(eye) / AURA_RANGE);
            float[] a = style.primary() == CrownStyle.GEM_COLORS ? gemBlend(gems, d.time) : rgb(style.primary());
            float[] b = rgb(style.secondary());
            if (!own) halo(d, player, feet, partial, style, gems, a, b, strength * fade);
            if (!own || HypercrownClientConfig.get(HypercrownClientConfig.CROWN_AURA_FIRST_PERSON, false)) aura(d, player, feet, style, a, b, strength * fade, own);
            if (player == mc.player && ClientEvents.isBeamCharging()) charging(d, player, partial, a, b, ClientEvents.beamChargeProgress(), own);
        }
    }

    /** With "gem colours" chosen, the halo drifts through the colours of the crown's gems. */
    private static float[] gemBlend(List<CrownGems.Socketed> gems, float time) {
        if (gems.isEmpty()) return Fx.rgb(1, 0.78, 0.23);
        float at = time * 0.02f % gems.size();
        int i = (int) at;
        return Fx.mix(Fx.color(gems.get(i).gem()), Fx.color(gems.get((i + 1) % gems.size()).gem()), at - i);
    }

    /**
     * Which way a player's body points from their feet to their head, as the player model is drawn: straight up, or, on an
     * elytra, turned toward where they look as the glide takes hold (and toward where they swim or crawl). The halo
     * follows it, so it stays over the head (it stayed over the feet while gliding).
     */
    static Vec3 bodyUp(Player player, float partial) {
        Vec3 up = new Vec3(0, 1, 0);
        float bodyYaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot), pitch = player.getViewXRot(partial);
        Vec3 toward;
        float share;
        if (player.isFallFlying() && !player.isAutoSpinAttack()) {
            float ticks = player.getFallFlyingTicks() + partial;
            share = Mth.clamp(ticks * ticks / 100f, 0, 1);
            toward = Vec3.directionFromRotation(pitch, bodyYaw);
        } else {
            share = player.getSwimAmount(partial);
            if (share <= 0) return up;
            toward = Vec3.directionFromRotation(player.isInWater() ? pitch : 0, bodyYaw);
        }
        if (share <= 0) return up;
        org.joml.Quaternionf turn = new org.joml.Quaternionf().rotationTo(new org.joml.Vector3f(0, 1, 0), toward.normalize().toVector3f());
        org.joml.Quaternionf part = new org.joml.Quaternionf().slerp(turn, share);
        return new Vec3(part.transform(new org.joml.Vector3f(0, 1, 0)));
    }

    private static void halo(FxDraw d, Player player, Vec3 feet, float partial, CrownStyle style, List<CrownGems.Socketed> gems, float[] a, float[] b, float k) {
        if (style.haloKind() == CrownStyle.Halo.OFF || player.isSleeping()) return;
        double bob = Math.sin(d.time * 0.06 + player.getId() * 0.71) * 0.03;
        // Over the head, and over the points of the 3D crown where that is what is worn: along the body, however it lies.
        boolean tall = style.skinKind() == CrownStyle.Skin.GOLD_3D || style.skinKind() == CrownStyle.Skin.NETHERITE_3D;
        Vec3 up = bodyUp(player, partial);
        FxDraw.Frame f = FxDraw.Frame.tiltedTo(up);
        // Lying along the body (gliding, swimming) the head is a standing height from the feet, not the low hitbox's.
        double body = player.isFallFlying() || player.getSwimAmount(partial) > 0
                ? player.getDimensions(net.minecraft.world.entity.Pose.STANDING).height() : player.getBbHeight();
        Vec3 c = f.at(feet, 0, body + (tall ? 0.68 : 0.42) + bob, 0);
        float spin = d.time * 0.03f + player.getId() * 0.71f;
        float[] hot = Fx.mix(a, Fx.WHITE, 0.55);
        switch (style.haloKind()) {
            case RING -> {
                // Two fine rings turning against each other, a faint disc of light between them, and the points of a
                // crown standing on the inner one.
                d.hoop(FxLayer.BAND, c, f.x(), f.z(), 0.33, 0.41, a, 0.95f * k, spin, 48);
                d.hoop(FxLayer.BAND, f.at(c, 0, 0.035, 0), f.x(), f.z(), 0.5, 0.55, b, 0.6f * k, -spin * 1.4f, 48);
                // A flat ring vanishes seen edge-on, so each ring also has a thin rim that faces sideways.
                d.wall(FxLayer.BAND, f, c, 0.37, 0.37, -0.035, 0.035, a, 0.8f * k, spin, 0, 48);
                d.wall(FxLayer.BAND, f, c, 0.525, 0.525, 0.01, 0.06, b, 0.5f * k, -spin * 1.4f, 0, 48);
                d.ground(FxLayer.DISC, f, c, 0.62, -0.01, a, 0.22f * k, spin * 0.3f, false);
                for (int i = 0; i < 5; i++) {
                    double angle = spin * 0.8 + Math.PI * 2 * i / 5;
                    Vec3 base = f.at(c, Math.cos(angle) * 0.37, 0, Math.sin(angle) * 0.37);
                    d.beam(FxLayer.BAND, base, f.at(base, 0, 0.17 + 0.03 * Math.sin(d.time * 0.1 + i), 0), 0.07, a, 0.8f * k, 0.25f, 0.75f);
                }
            }
            case SUNBURST -> {
                d.ground(FxLayer.DISC, f, c, 0.75, 0, a, 0.7f * k, spin * 0.5f, false);
                d.hoop(FxLayer.BAND, f.at(c, 0, 0.01, 0), f.x(), f.z(), 0.3, 0.36, hot, 0.9f * k, spin, 40);
                d.wall(FxLayer.BAND, f, c, 0.33, 0.33, -0.03, 0.04, a, 0.8f * k, spin, 0, 40);
                for (int i = 0; i < 12; i++) {
                    double angle = -spin * 0.5 + Math.PI * 2 * i / 12;
                    double reach = i % 2 == 0 ? 0.78 : 0.58;
                    d.beam(FxLayer.BAND, f.at(c, Math.cos(angle) * 0.38, 0.005, Math.sin(angle) * 0.38), f.at(c, Math.cos(angle) * reach, 0.005, Math.sin(angle) * reach),
                            i % 2 == 0 ? 0.08 : 0.05, i % 2 == 0 ? hot : b, 0.75f * k, 0.3f, 0.7f);
                }
            }
            case CONSTELLATION -> {
                // One star for each gem in the crown (three plain ones for a crown with none), circling and joined by threads.
                int stars = gems.isEmpty() ? 3 : gems.size();
                Vec3 first = null, prev = null;
                for (int i = 0; i < stars; i++) {
                    double angle = spin * 0.7 + Math.PI * 2 * i / stars;
                    double r = 0.46 + 0.06 * Math.sin(d.time * 0.05 + i * 1.9);
                    Vec3 star = f.at(c, Math.cos(angle) * r, 0.05 * Math.sin(d.time * 0.08 + i * 2.3), Math.sin(angle) * r);
                    float[] color = gems.isEmpty() ? hot : Fx.mix(Fx.color(gems.get(i).gem()), Fx.WHITE, 0.25);
                    float twinkle = 0.7f + 0.3f * (float) Math.sin(d.time * 0.25 + i * 1.3);
                    d.billboard(FxLayer.DISC, star, 0.11 + 0.03 * twinkle, color, 0.95f * twinkle * k, d.time * 0.02f + i);
                    if (prev != null) d.beam(FxLayer.BAND, prev, star, 0.025, b, 0.4f * k, 0.3f, 0.7f);
                    if (first == null) first = star;
                    prev = star;
                }
                if (stars > 2) d.beam(FxLayer.BAND, prev, first, 0.025, b, 0.4f * k, 0.3f, 0.7f);
            }
            default -> { }
        }
    }

    private static void aura(FxDraw d, Player player, Vec3 feet, CrownStyle style, float[] a, float[] b, float k, boolean own) {
        if (style.auraKind() == CrownStyle.Aura.OFF) return;
        double height = player.getBbHeight();
        // In your own first-person view the aura keeps to a wider circle and below the eyes.
        double inner = own ? 0.75 : 0.42, top = own ? height * 0.55 : height * 1.02;
        long seed = player.getId() * 7919L;
        if (style.auraKind() == CrownStyle.Aura.MOTES) {
            for (int i = 0; i < 12; i++) {
                float life = (d.time * (0.012f + 0.006f * (float) Fx.unit(seed, i, 1)) + (float) Fx.unit(seed, i, 2)) % 1f;
                double angle = Math.PI * 2 * Fx.unit(seed, i, 3) + life * 1.6 * (i % 2 == 0 ? 1 : -1);
                double r = inner + 0.24 * Fx.unit(seed, i, 4);
                Vec3 p = feet.add(Math.cos(angle) * r, 0.1 + top * life, Math.sin(angle) * r);
                d.billboard(FxLayer.DISC, p, 0.045 + 0.035 * Fx.unit(seed, i, 5), i % 3 == 0 ? b : a, 0.8f * Fx.window(life, 0.2, 0.7) * k, i);
            }
        } else {
            // Three soft ribbons, each curling most of the way round the body as it climbs.
            for (int strand = 0; strand < 3; strand++) {
                float life = (d.time * 0.008f + strand / 3f) % 1f;
                Vec3 prev = null;
                for (int i = 0; i <= 22; i++) {
                    float s = i / 22f;
                    double climb = life * 0.75 + s * 0.25;
                    double angle = strand * 2.1 + life * 5 + s * 4.6;
                    double r = inner + 0.1 + 0.06 * Math.sin(s * 5 + d.time * 0.04 + strand);
                    Vec3 p = feet.add(Math.cos(angle) * r, 0.05 + top * climb, Math.sin(angle) * r);
                    if (prev != null) d.beam(FxLayer.BAND, prev, p, 0.11, strand == 1 ? b : a, 0.3f * Fx.window(s, 0.35, 0.65) * Fx.window(life, 0.15, 0.8) * k, s * 2, s * 2 + 0.1f);
                    prev = p;
                }
            }
        }
    }

    /** The Energy Beam gathering: rings closing on a growing point of light just ahead of the wearer's brow. */
    private static void charging(FxDraw d, Player player, float partial, float[] a, float[] b, float charge, boolean own) {
        Vec3 forward = player.getViewVector(partial).normalize();
        Vec3[] across = basis(forward);
        // In first person it sits low in the view, clear of the crosshair.
        Vec3 c = player.getEyePosition(partial).add(forward.scale(own ? 1.5 : 0.9)).add(across[1].scale(own ? -0.32 : 0.05));
        float[] hot = Fx.mix(a, Fx.WHITE, 0.65);
        double scale = own ? 0.55 : 1;
        d.billboard(FxLayer.DISC, c, (0.12 + 0.3 * charge) * scale, hot, (0.5f + 0.5f * charge) * d.flash, d.time * 0.05f);
        for (int i = 0; i < 3; i++) {
            float phase = (d.time * 0.045f + i / 3f) % 1f;
            double r = (0.95 - 0.8 * Fx.easeIn(phase)) * (0.5 + 0.5 * charge) * scale;
            d.hoop(FxLayer.BAND, c, across[0], across[1], r * 0.86, r, i == 1 ? b : a, 0.7f * Fx.window(phase, 0.2, 0.7) * (0.4f + 0.6f * charge),
                    d.time * 0.1f * (i % 2 == 0 ? 1 : -1), 32);
        }
        if (charge >= 1) d.hoop(FxLayer.BAND, c, across[0], across[1], 0.5 * scale, 0.56 * scale, hot, 0.9f, d.time * 0.2f, 32);
    }
}
