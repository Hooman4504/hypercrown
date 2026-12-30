package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.client.weapon.WeaponClient;
import com.hooman.hypercrown.entity.SingularityMissile;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.RiftShape;
import com.hooman.hypercrown.item.weapon.ApocalypseBladeItem;
import com.hooman.hypercrown.item.weapon.ChargedMeleeItem;
import com.hooman.hypercrown.item.weapon.HelioscopeItem;
import com.hooman.hypercrown.item.weapon.LastHourItem;
import com.hooman.hypercrown.weapon.SolarRay;
import com.hooman.hypercrown.weapon.WeaponTrace;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shader treatments for what the forged weapons do. Like {@link GemFxPainters}, events are pure functions of the server's
 * message and the time. The held effects (a charging railgun, the Helioscope's ray) need no message at all: every client
 * works them out from what it can already see of the wielder.
 */
final class WeaponFxPainters {
    private static final double HELD_RANGE = 96, COIL_SIZE = 0.2;
    /** The Diamondback's barrel in first-person hand space, from its model's display transform (see weapon_models.py). */
    private static final double[] RAIL_BREECH = {0.4704, -0.071, -1.112}, RAIL_TIP = {0.4234, -0.071, -2.0105};
    /** The same two points on the model itself, in its pixels. */
    private static final org.joml.Vector3f RAIL_BREECH_PX = new org.joml.Vector3f(8, 10, 8), RAIL_TIP_PX = new org.joml.Vector3f(8, 10, -16);
    /** A coil's radius around the rails, in the model's pixels: just outside the copper clamps. */
    private static final float COIL_PX = 5.2f;

    private WeaponFxPainters() {}

    static void paint(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view, GemFxPainters.Accents accents) {
        int mode = Math.round(e.radius2);
        switch (e.gem) {
            case CELESTIAL_SAPPHIRE -> {
                if (mode >= WeaponTuning.MODE_STAR_SHOCK) starShock(d, e, pos, age, t, color, k, view, accents, mode - WeaponTuning.MODE_STAR_SHOCK);
                else starShell(d, e, pos, age, t, color, k);
            }
            case APOCALYPTIC_RUBY -> {
                if (mode == WeaponTuning.MODE_BLAZE_ARC) blazeArc(d, e, pos, age, t, k);
                else fireball(d, e, pos, t, k);
            }
            case FROST_TOPAZ -> shardWave(d, e, pos, age, color, k);
            case SHADOW_AMETHYST -> {
                switch (mode) {
                    case WeaponTuning.MODE_HOLE -> blackHole(d, e, pos, age, t, color, k, view, accents);
                    case WeaponTuning.MODE_HOLE_BLAST -> holeBlast(d, e, pos, age, t, color, k, view, accents);
                    default -> launchBlast(d, e, pos, age, t, color, k, accents);
                }
            }
            case VOID_EMERALD -> {
                switch (mode) {
                    case WeaponTuning.MODE_CROWN_HOLE -> crownHole(d, e, pos, age, t, color, k, view, accents);
                    case WeaponTuning.MODE_CROWN_HOLE_CLOSE -> crownHoleClose(d, e, pos, age, t, color, k, view, accents);
                    default -> holeBlast(d, e, pos, age, t, color, k, view, accents);
                }
            }
            case TECTONIC_JADE -> quake(d, e, pos, age, t, color, k);
            case WIND_SAPPHIRE -> {
                if (mode == WeaponTuning.MODE_GUST) gust(d, e, pos, age, t, color, k);
                else airStep(d, e, pos, t, color, k);
            }
            case TIME_QUARTZ -> {
                switch (mode) {
                    case WeaponTuning.MODE_CLOCK -> clock(d, e, pos, age, t, color, k, accents);
                    case WeaponTuning.MODE_COLLAPSE -> collapse(d, e, pos, age, t, color, k, view, accents);
                    case WeaponTuning.MODE_ECHO -> echoClock(d, e, pos, t, color, k);
                    default -> echoStrike(d, e, pos, t, color, k);
                }
            }
            case SOLAR_OPAL -> {
                switch (mode) {
                    case WeaponTuning.MODE_FLARE_STAR -> flareStar(d, e, pos, age, t, color, k);
                    case WeaponTuning.MODE_FLARE_BLAST -> flareBlast(d, e, pos, age, t, color, k, view, accents);
                    default -> flareRay(d, e, age, t, color, k, accents);
                }
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ Helioscope's flare

    /** Players whose flare is on, by entity id, with the game tick it was last drawn: their held ray isn't drawn as well. */
    private static final java.util.Map<Integer, Long> FLARING = new java.util.HashMap<>();

    /** The player an effect belongs to (its first extra), or null if it isn't here. */
    private static Player owner(FxEffect e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || e.extra == null || e.extra.length < 1) return null;
        return mc.level.getEntity((int) e.extra[0]) instanceof Player player ? player : null;
    }

    /** True for your own effect while you see through your own eyes: the hand view draws it there instead. */
    private static boolean ownView(Player player) {
        Minecraft mc = Minecraft.getInstance();
        return player == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }

    /** About where a player's glass is, as others see it. */
    private static Vec3 glassOf(Player player, float partial) {
        Vec3 look = player.getViewVector(partial), right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        // With the flare out it is put to the eye, before the eye on the side of the hand that holds it.
        double side = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
        return player.getEyePosition(partial).add(look.scale(0.5)).add(right.scale(0.1 * side));
    }

    /** The ray's layers, from the core out: how wide against the core, their color, and how strong. */
    private static final double[] RAY_WIDTHS = {1, 1.8, 2.8, 4.2, 6};
    private static final float[][] RAY_COLORS = {{1, 1, 1}, {1, 0.94f, 0.62f}, {1, 0.76f, 0.26f}, {1, 0.5f, 0.1f}, {0.85f, 0.24f, 0.05f}};
    private static final float[] RAY_ALPHAS = {1, 0.7f, 0.45f, 0.3f, 0.16f};

    /**
     * A ray of light: a white core in layers that are each wider, deeper in color and fainter, so it reads as white hot
     * at the middle going to gold, orange and red at its edges. Where it leaves it swells, the width curving out to
     * {@code 1 + bell} times over about {@code bellLength} blocks, as if the light were bursting out of the glass.
     */
    static void layeredRay(FxDraw d, Vec3 start, Vec3 end, double core, double bell, double bellLength, float alpha, float scroll) {
        Vec3 axis = end.subtract(start);
        double length = axis.length();
        if (length < 1e-3 || alpha <= 0.002f) return;
        Vec3 dir = axis.scale(1 / length);
        // Close together where it curves, then one long run.
        double[] at = {0, 0.08, 0.2, 0.36, 0.56, 0.8, 1.1, 1.5, 2, 2.7, 3.6};
        for (int layer = RAY_WIDTHS.length - 1; layer >= 0; layer--) {
            double w = core * RAY_WIDTHS[layer];
            float a = alpha * RAY_ALPHAS[layer];
            double prev = 0;
            for (int i = 1; i <= at.length; i++) {
                double x = i < at.length ? at[i] * bellLength : length;
                if (x > length) x = length;
                if (x <= prev) continue;
                double w0 = w * (1 + bell * Math.exp(-prev / bellLength)), w1 = w * (1 + bell * Math.exp(-x / bellLength));
                if (i == at.length) w1 = w;
                d.taperedBeam(FxLayer.BAND, start.add(dir.scale(prev)), start.add(dir.scale(x)), w0, w1, RAY_COLORS[layer], a,
                        scroll + (float) prev * 0.2f, scroll + (float) x * 0.2f);
                prev = x;
                if (x >= length) break;
            }
        }
    }

    /** The star at the glass while a flare charges: four points of light, growing until it is full, then beating. */
    private static void flareStar(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k) {
        Player player = owner(e);
        if (player != null) FLARING.put(player.getId(), Minecraft.getInstance().level.getGameTime());
        if (player != null && ownView(player)) return;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 at = player != null ? glassOf(player, partial) : pos;
        float charge = Math.min(1f, age / WeaponTuning.FLARE_CHARGE);
        float grow = Fx.easeOut(charge);
        float bright = (0.35f + 0.65f * grow) * (charge >= 1 ? 1.05f + 0.12f * (float) Math.sin(d.time * 0.9) : 1);
        drawStar(d, at, grow, bright * k, color);
    }

    /** Four points of light about {@code at}, facing the camera, {@code grow} from 0 to 1 (and past, for a flash). */
    private static void drawStar(FxDraw d, Vec3 at, float grow, float bright, float[] color) {
        Vec3 toCamera = d.camera().subtract(at).normalize();
        Vec3 right = RiftShape.rightOf(toCamera), up = right.cross(toCamera).normalize();
        float[] hot = Fx.mix(color, Fx.WHITE, 0.8);
        double size = (0.35 + 0.9 * grow) * (0.92 + 0.08 * Math.sin(d.time * 2.3));
        for (Vec3 arm : new Vec3[]{right, up, right.scale(-1), up.scale(-1)}) {
            d.beam(FxLayer.ARC, at, at.add(arm.scale(size)), 0.06 + 0.04 * grow, hot, bright, 0, 1);
            d.beam(FxLayer.BAND, at, at.add(arm.scale(size * 0.7)), 0.18, color, 0.5f * bright, 0, 1);
        }
        d.billboard(FxLayer.DISC, at, 0.25 + 0.35 * grow, hot, bright * d.flash, d.time * 0.1f);
    }

    /**
     * The flare's plume on a spyglass, as others see it: as if a rocket engine burned at the glass from just beyond it,
     * its flame splashing on the glass and curling round the frame back past the one holding it.
     */
    private static void plume(FxDraw d, Vec3 glass, Vec3 look, float burn, long seed) {
        Vec3 right = RiftShape.rightOf(look), up = right.cross(look).normalize();
        double half = 0.22, reach = half * 2.4;
        Vec3 nozzle = glass.add(look.scale(reach));
        int streams = Math.max(8, Math.round(14 * d.detail)), segs = 6;
        for (int i = 0; i < streams; i++) {
            double theta = Math.PI * 2 * (i + 0.5) / streams + Math.PI / 4;
            double cos = Math.cos(theta), sin = Math.sin(theta);
            // The frame stands at 45 degrees: its edge along this way.
            double edge = half / Math.max(Math.abs(Math.cos(theta - Math.PI / 4)), Math.abs(Math.sin(theta - Math.PI / 4)));
            double wobble = 0.85 + 0.15 * Math.sin(d.time * (0.9 + 0.07 * i) + i * 2.1);
            Vec3 u = right.scale(cos).add(up.scale(sin));
            Vec3 p0 = nozzle.add(u.scale(half * 0.12)), p1 = glass.add(look.scale(half * 0.25)).add(u.scale(edge * 1.15));
            Vec3 p2 = glass.subtract(look.scale(reach * 0.8 * wobble)).add(u.scale(edge * (1.6 + 0.3 * wobble)));
            Vec3 prev = p0;
            for (int k = 1; k <= segs; k++) {
                double s = k / (double) segs, r = 1 - s;
                Vec3 p = p0.scale(r * r).add(p1.scale(2 * r * s)).add(p2.scale(s * s));
                float alpha = burn * (float) Math.pow(1 - (s - 0.5 / segs), 0.8) * (0.75f + 0.25f * (float) Math.sin(s * 9 - d.time * 1.3 + i));
                float[] c = s < 0.4 ? Fx.rgb(1.0, 0.92, 0.65) : s < 0.7 ? Fx.rgb(1.0, 0.62, 0.2) : Fx.rgb(1.0, 0.32, 0.07);
                d.beam(FxLayer.BAND, prev, p, half * (0.25 + 0.5 * Math.sin(Math.PI * Math.min(1, s * 1.15))), c, alpha, 0, 1);
                prev = p;
            }
        }
        d.billboard(FxLayer.DISC, glass.add(look.scale(reach * 0.35)), half * 1.8, Fx.rgb(1.0, 0.95, 0.8), burn * d.flash, d.time * 0.2f);
    }

    /** Where the flare lands: a white flash, a shock ring over the ground, a scorch, and embers thrown up. */
    private static void flareBlast(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view, GemFxPainters.Accents accents) {
        float[] hot = Fx.mix(color, Fx.WHITE, 0.75);
        double r = e.radius;
        float f = Fx.fade(t);
        if (age < 6) {
            float flash = Fx.fade(age / 6);
            d.billboard(FxLayer.DISC, pos, 1.5 + r * 0.9 * Fx.easeOut(age / 6), hot, flash * k * d.flash, 0);
            d.billboard(FxLayer.DISC, pos, 3 + r * 1.4 * Fx.easeOut(age / 6), color, 0.5f * flash * k * d.flash, d.time * 0.05f);
            accents.flash(0.3f * flash * view, Fx.rgb(1.0, 0.85, 0.5));
        }
        Vec3 east = new Vec3(1, 0, 0), south = new Vec3(0, 0, 1);
        double ring = 0.5 + r * 1.6 * Fx.easeOut(Math.min(1f, age / 10));
        if (age < 10) d.hoop(FxLayer.ARC, pos, east, south, ring * 0.9, ring, hot, Fx.fade(age / 10) * k, d.time * 0.4f, 64);
        d.hoop(FxLayer.SMOKE, pos.add(0, -0.3, 0), east, south, 0, r * 0.7, Fx.rgb(0.08, 0.04, 0.02), 0.55f * f * k, 0, 48);
        d.hoop(FxLayer.BAND, pos.add(0, -0.25, 0), east, south, r * 0.2, r * 0.55, Fx.rgb(1.0, 0.35, 0.08), 0.5f * f * k, d.time * 0.2f, 48);
        int embers = Math.round(18 * d.detail);
        for (int i = 0; i < embers; i++) {
            double phase = Math.min(1, age / 18.0 * (0.7 + 0.5 * Fx.unit(e.seed, i, 61)));
            double angle = Fx.unit(e.seed, i, 62) * Math.PI * 2, out = r * (0.4 + 0.8 * Fx.unit(e.seed, i, 63));
            Vec3 dir = new Vec3(Math.cos(angle) * out, 1.5 + 2.5 * Fx.unit(e.seed, i, 64), Math.sin(angle) * out);
            Vec3 at = pos.add(dir.scale(phase)).add(0, -2.5 * phase * phase, 0);
            d.beam(FxLayer.BAND, at, at.add(dir.normalize().scale(0.35)), 0.07, hot, Fx.fade((float) phase) * k, 0, 1);
        }
        accents.heat = Math.max(accents.heat, 0.5f * f * view);
    }

    /**
     * The flare's ray: far thicker and brighter than the held ray, from the glass to where it lands (it passes through
     * creatures), with a blinding glare and a spray of sparks there. Followed from the wielder's own view, as the held
     * ray is.
     */
    private static void flareRay(FxDraw d, FxEffect e, float age, float t, float[] color, float k, GemFxPainters.Accents accents) {
        Player player = owner(e);
        if (player == null) return;
        Minecraft mc = Minecraft.getInstance();
        FLARING.put(player.getId(), mc.level.getGameTime());
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        boolean self = ownView(player);
        Vec3 eye = player.getEyePosition(partial), look = player.getViewVector(partial);
        net.minecraft.world.phys.BlockHitResult hit = player.level().clip(new net.minecraft.world.level.ClipContext(eye, eye.add(look.scale(WeaponTuning.RAY_RANGE)),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        Vec3 end = hit.getLocation();
        Vec3 right = RiftShape.rightOf(look), up = right.cross(look).normalize();
        // From your own eyes it leaves the middle of the glass, now before you, just under the sight.
        Vec3 start = self ? eye.add(look.scale(1.5)).add(up.scale(-0.12)) : glassOf(player, partial);
        float on = Math.min(1f, age / 2f) * (1 - Fx.clamp01((age - (e.duration - 3)) / 3f));
        if (!self) {
            // The star flashes as the flare goes, and the plume wraps the glass while it burns.
            if (age < 4) drawStar(d, start, 1 + 0.6f * (1 - age / 4), 1.6f * (1 - age / 4) * k, color);
            plume(d, start, look, on * k, e.seed);
        }
        float flicker = 0.9f + 0.1f * (float) Math.sin(d.time * 4.7);
        float[] hot = Fx.mix(color, Fx.WHITE, 0.8);
        float a = on * flicker * k;
        if (self) {
            d.beam(FxLayer.SMOKE, start, end, 1.4, Fx.rgb(0.5, 0.22, 0.05), 0.2f * a, d.time * 0.1f, d.time * 0.1f + 6);
            layeredRay(d, start, end, 0.12, 1.0, 0.6, a, d.time * 0.8f);
        } else {
            d.beam(FxLayer.SMOKE, start, end, 3.2, Fx.rgb(0.5, 0.22, 0.05), 0.25f * a, d.time * 0.1f, d.time * 0.1f + 6);
            layeredRay(d, start, end, 0.36, 0.7, 0.6, a, d.time * 0.8f);
        }
        d.billboard(FxLayer.DISC, end, self ? 0.9 : 2.4, hot, a * d.flash, d.time * 0.15f);
        d.billboard(FxLayer.DISC, end, self ? 2.2 : 4.6, color, 0.4f * a * d.flash, -d.time * 0.1f);
        long seed = e.seed;
        int sparks = Math.round(14 * d.detail);
        for (int i = 0; i < sparks; i++) {
            double phase = (d.time * (0.12 + 0.08 * Fx.unit(seed, i, 111)) + Fx.unit(seed, i, 112)) % 1.0;
            double angle = Fx.unit(seed, i, 113) * Math.PI * 2;
            Vec3 out = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle))).add(look.scale(-0.8)).normalize().scale(phase * 3);
            Vec3 at = end.add(out).add(0, -phase * phase * 1.5, 0);
            d.beam(FxLayer.BAND, at, at.add(out.normalize().scale(0.3)), 0.07, hot, Fx.fade((float) phase) * a, 0, 1);
        }
        float view = (float) Math.max(0, 1 - d.camera().distanceTo(end) / 80);
        accents.heat = Math.max(accents.heat, 0.55f * on * Math.max(view, self ? 0.6f : 0));
        accents.flash(0.07f * on * flicker, Fx.rgb(1.0, 0.8, 0.45));
    }

    // ------------------------------------------------------------------ Starcaster

    /** The sapphire's blue for a star, turning white and then gold as the tier climbs. */
    private static float[] starColor(float[] color, int tier) {
        return tier == 0 ? color : Fx.mix(color, Fx.rgb(1.0, 0.82, 0.45), tier == 1 ? 0.35 : 0.8);
    }

    /** The star itself, at the tip of the channel's descending beam. */
    static void starFall(FxDraw d, Vec3 star, float t, float[] color, float k, int tier) {
        float[] tint = starColor(color, tier), hot = Fx.mix(tint, Fx.WHITE, 0.7);
        double size = (2 + 2.5 * tier) * (0.5 + 0.8 * t);
        d.billboard(FxLayer.DISC, star, size * 2.2, tint, 0.55f * k * d.flash, d.time * 0.05f);
        d.billboard(FxLayer.DISC, star, size, Fx.WHITE, k * d.flash, 0);
        d.beam(FxLayer.BAND, star, star.add(0, 18 + 12 * tier, 0), size, hot, 0.5f * k, 0, 4);
    }

    /** The shockwave: a dome and a dust-raising front run outward, with the flash of the star's arrival behind them. */
    private static void starShock(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view, GemFxPainters.Accents accents, int tier) {
        float[] tint = starColor(color, tier), hot = Fx.mix(tint, Fx.WHITE, 0.7);
        double r = Math.min(e.radius, age * WeaponTuning.SHOCK_SPEED);
        float f = Fx.fade(t);
        d.sphere(FxLayer.BAND, pos, r, false, tint, 0.3f * f * k, d.time * 0.04f, 40);
        d.ring(FxLayer.ARC, pos, Math.max(0, r - 0.5), r + 0.5, 0.3, hot, f * k, d.time * 0.5f, 120);
        d.ring(FxLayer.BAND, pos, Math.max(0, r - 2.2), r + 2.2, 0.8, tint, 0.6f * f * k, 0, 120);
        d.ring(FxLayer.SMOKE, pos, Math.max(0, r - 5), r, 1.2, Fx.rgb(0.55, 0.55, 0.6), 0.45f * f * k, d.time * 0.03f, 64);
        if (age < 16) {
            float flash = Fx.fade(age / 16);
            d.billboard(FxLayer.DISC, pos.add(0, 3, 0), (18 + 12 * tier) * Math.sqrt(flash), Fx.WHITE, flash * k * d.flash, 0);
            d.beam(FxLayer.BAND, pos.add(0, 96, 0), pos, (6 + 6 * tier) * flash, hot, 0.8f * flash * k, 0, 6);
            accents.flash((0.3f + 0.2f * tier) * flash * view, Fx.mix(tint, Fx.WHITE, 0.6));
        }
    }

    private static void starShell(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k) {
        float[] hot = Fx.mix(color, Fx.WHITE, 0.7);
        float f = Fx.fade(t);
        if (age < 7) {
            float fall = Fx.fade(age / 7);
            d.beam(FxLayer.ARC, pos.add(0, 40, 0), pos, 0.2 + 0.7 * fall, hot, fall * k, d.time * 0.5f, d.time * 0.5f + 8);
            d.beam(FxLayer.BAND, pos.add(0, 40, 0), pos, 2.4 * fall, color, 0.5f * fall * k, 0, 4);
        }
        d.billboard(FxLayer.DISC, pos.add(0, 0.8, 0), e.radius * 0.9 * f, hot, f * k * d.flash, 0);
        double r = e.radius * Fx.easeOut(t);
        d.ring(FxLayer.ARC, pos, Math.max(0, r - 0.2), r + 0.2, 0.2, hot, f * k, d.time * 0.5f, 56);
        d.ring(FxLayer.BAND, pos, Math.max(0, r - 0.7), r + 0.7, 0.15, color, 0.6f * f * k, 0, 56);
    }

    // ------------------------------------------------------------------ Apocalypse Blade

    /** A crescent of flame sweeping out from the wielder, in the plane of the swing. */
    private static void blazeArc(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float k) {
        Vec3 axis = e.aux.normalize(), right = RiftShape.rightOf(axis), normal = right.cross(axis).normalize();
        float[] white = Fx.rgb(1.0, 0.9, 0.6), orange = Fx.rgb(1.0, 0.42, 0.08), smoke = Fx.rgb(0.2, 0.09, 0.06);
        double radius = e.radius * Fx.easeOut(t * 1.4);
        float f = Fx.fade(t);
        double half = Math.toRadians(WeaponTuning.BLAZE_HALF_ANGLE);
        int pieces = 18;
        Vec3 last = null;
        for (int i = 0; i <= pieces; i++) {
            double x = (double) i / pieces * 2 - 1, a = x * half;
            // The sweep tilts as it goes, so it reads as a swing rather than a flat ring.
            Vec3 point = pos.add(axis.scale(Math.cos(a) * radius)).add(right.scale(Math.sin(a) * radius)).add(normal.scale(x * radius * 0.18));
            if (last != null) {
                double taper = Math.max(0.15, 1 - x * x);
                d.beam(FxLayer.SMOKE, last, point, 2.0 * taper, smoke, 0.35f * f * k, d.time * 0.05f, d.time * 0.05f + 1);
                d.beam(FxLayer.BAND, last, point, 1.4 * taper, orange, 0.85f * f * k, d.time * 0.3f, d.time * 0.3f + 1);
                d.beam(FxLayer.ARC, last, point, 0.35 * taper, white, f * k, d.time * 0.6f, d.time * 0.6f + 1);
            }
            last = point;
        }
    }

    private static void fireball(FxDraw d, FxEffect e, Vec3 pos, float t, float k) {
        float[] white = Fx.rgb(1.0, 0.9, 0.65), orange = Fx.rgb(1.0, 0.42, 0.08);
        float f = Fx.fade(t), grow = Fx.easeOut(t);
        d.billboard(FxLayer.DISC, pos, e.radius * 1.2 * f, white, f * k * d.flash, 0);
        d.sphere(FxLayer.BAND, pos, e.radius * grow, false, orange, 0.7f * f * k, d.time * 0.1f, 20);
        d.sphere(FxLayer.SMOKE, pos, e.radius * (0.5 + 0.7 * grow), false, Fx.rgb(0.22, 0.1, 0.07), 0.55f * f * k, d.time * 0.03f, 16);
    }

    // ------------------------------------------------------------------ Frostmaw

    /** The ring of shards from a rain-dive: a white front, with blades of ice flung outward where it has passed. */
    private static void shardWave(FxDraw d, FxEffect e, Vec3 pos, float age, float[] color, float k) {
        float[] hot = Fx.mix(color, Fx.WHITE, 0.7);
        double front = Math.min(e.radius, age * WeaponTuning.FROST_WAVE_SPEED);
        float life = Fx.fade((age - e.radius / WeaponTuning.FROST_WAVE_SPEED) / 18);
        d.ring(FxLayer.ARC, pos, Math.max(0, front - 0.25), front + 0.25, 0.15, hot, life * k, d.time * 0.4f, 72);
        d.ring(FxLayer.BAND, pos, Math.max(0, front - 1.2), front + 0.8, 0.1, color, 0.6f * life * k, 0, 72);
        d.ring(FxLayer.SMOKE, pos, Math.max(0, front - 2.5), front + 1, 0.5, Fx.rgb(0.85, 0.93, 1.0), 0.3f * life * k, d.time * 0.05f, 56);
        int shards = Math.round(46 * d.detail);
        for (int i = 0; i < shards; i++) {
            double reach = 1.5 + Fx.unit(e.seed, i, 61) * (e.radius - 1.5);
            float since = (float) (age - reach / WeaponTuning.FROST_WAVE_SPEED);
            if (since < 0 || since > 16) continue;
            double angle = Fx.unit(e.seed, i, 62) * Math.PI * 2;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 base = pos.add(out.scale(reach + since * 0.25)).add(0, since * 0.28 - 0.016 * since * since, 0);
            Vec3 tip = base.add(out.scale(0.55)).add(0, 1.1 + 0.8 * Fx.unit(e.seed, i, 63), 0);
            float f = Fx.fade(since / 16);
            d.beam(FxLayer.BAND, base, tip, 0.5, color, 0.8f * f * k, 0, 1);
            d.beam(FxLayer.ARC, base, tip, 0.14, hot, f * k, 0, 1);
        }
    }

    // ------------------------------------------------------------------ Event Horizon

    /** A dark core rimmed with light, a turning disk of matter, streaks falling in, and space bending around it. */
    private static void blackHole(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view, GemFxPainters.Accents accents) {
        float closing = Fx.clamp01((t - 0.92) / 0.08);
        // A pearl's little hole has a core to match its reach.
        double core = WeaponTuning.HOLE_HORIZON * Math.min(1, e.radius / WeaponTuning.HOLE_RADIUS) * Fx.easeOut(age / 14) * (1 - 0.92 * closing);
        drawHole(d, e, pos, core, e.radius, color, k, view, accents, closing, 3.4);
    }

    /**
     * The crown's Black Hole (Void Emerald): the same hole, growing. {@code aux} is its horizon at the start and full
     * grown, and how long it grows; full grown, it shudders until the server collapses it.
     */
    private static void crownHole(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view, GemFxPainters.Accents accents) {
        double grow = Fx.clamp01(age / Math.max(1, e.aux.z)), eased = grow * grow * (3 - 2 * grow);
        double core = (e.aux.x + (e.aux.y - e.aux.x) * eased) * Fx.easeOut(age / 10);
        if (grow >= 1) core *= 1 + 0.07 * Math.sin(d.time * 2.3) + 0.03 * Math.sin(d.time * 5.1);
        drawHole(d, e, pos, core, e.radius * (0.28 + 0.72 * eased), color, k, view, accents, 0, CROWN_HOLE_WARP);
    }

    /** The crown's Black Hole closed early: it shrinks to nothing. {@code radius} is its horizon then, {@code aux.x} its reach. */
    private static void crownHoleClose(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view, GemFxPainters.Accents accents) {
        float left = 1 - Fx.easeOut(t);
        drawHole(d, e, pos, e.radius * left, Math.max(1, e.aux.x) * left, color, k * Fx.fade(t * 0.6), view, accents, t, CROWN_HOLE_WARP);
    }

    /** How far the crown's Black Hole bends the screen around it, in horizons: half the Event Horizon's, which looms over the wearer's view. */
    private static final double CROWN_HOLE_WARP = 1.7;

    /**
     * A hole with a horizon of {@code core}, matter falling in from {@code reach}, and space bending around it out to
     * {@code warp} horizons, less as {@code closing} nears 1.
     */
    private static void drawHole(FxDraw d, FxEffect e, Vec3 pos, double core, double reach, float[] color, float k, float view,
                                 GemFxPainters.Accents accents, float closing, double warp) {
        float[] hot = Fx.mix(color, Fx.WHITE, 0.65);
        Vec3 toCamera = d.camera().subtract(pos).normalize();
        Vec3 right = RiftShape.rightOf(toCamera), up = right.cross(toCamera).normalize();
        // Close enough to fall in, it isn't seen from outside any more: the world closes to a circle of light in the dark.
        double distance = d.camera().distanceTo(pos);
        float inside = core <= 0 ? 0 : Fx.clamp01((core * 2.4 - distance) / (core * 1.6)) * (1 - closing);
        if (inside > accents.tunnel) accents.tunnel = inside;
        float outside = k * (1 - inside);
        // Nothing comes back from inside: true black, with a thread of light where it bends around the edge. Square with
        // the line to the camera, as the hoops are, so the two stay together wherever on screen it is.
        d.solidDisc(pos, right, up, core, Fx.rgb(0, 0, 0), Math.min(1f, k * 2) * Fx.clamp01(1 - inside * 2.5));
        d.hoop(FxLayer.ARC, pos, right, up, core * 0.99, core * 1.05, hot, outside, d.time * 0.4f, 72);
        d.hoop(FxLayer.BAND, pos, right, up, core, core * 1.45, color, 0.4f * outside, -d.time * 0.3f, 72);
        k *= 1 - 0.85f * inside;
        // The disk of infalling matter, white-hot within and duller without, crosses in front of the black and goes behind it.
        double tilt = 0.32 + 0.1 * Math.sin(d.time * 0.02);
        Vec3 a = new Vec3(Math.cos(d.time * 0.008), 0, Math.sin(d.time * 0.008));
        Vec3 b = a.cross(new Vec3(0, 1, 0)).scale(Math.cos(tilt)).add(0, Math.sin(tilt), 0);
        d.accretionDisk(FxLayer.SMOKE, pos, a, b, core * 2.6, core * 4.6, core, Fx.rgb(0.1, 0.03, 0.16), 0.45f * k, -d.time * 0.15f, 72);
        d.accretionDisk(FxLayer.BAND, pos, a, b, core * 1.9, core * 3.6, core, color, 0.75f * k, -d.time * 0.35f, 96);
        d.accretionDisk(FxLayer.BAND, pos, a, b, core * 1.35, core * 2.1, core, hot, 0.95f * k, -d.time * 0.6f, 96);
        d.accretionDisk(FxLayer.ARC, pos, a, b, core * 1.3, core * 1.5, core, Fx.WHITE, k, -d.time * 0.8f, 96);
        int streaks = Math.round(36 * d.detail);
        for (int i = 0; i < streaks; i++) {
            double phase = (d.time * (0.018 + 0.02 * Fx.unit(e.seed, i, 71)) + Fx.unit(e.seed, i, 72)) % 1.0;
            double lat = (Fx.unit(e.seed, i, 73) - 0.5) * Math.PI, lon = Fx.unit(e.seed, i, 74) * Math.PI * 2 + phase * 2.4;
            Vec3 dir = new Vec3(Math.cos(lat) * Math.cos(lon), Math.sin(lat), Math.cos(lat) * Math.sin(lon));
            double r = core * 1.2 + (reach - core * 1.2) * (1 - phase), r2 = core * 1.2 + (r - core * 1.2) * 0.82;
            d.beam(FxLayer.BAND, pos.add(dir.scale(r)), pos.add(dir.scale(r2)), 0.1, color, Fx.window(phase, 0.3, 0.85) * 0.7f * k, 0, 1);
        }
        GemFxPainters.warp(d, accents, pos, right, up, core * warp, core * warp, 0.95f * view * k * (1 - closing));
    }

    /** A launcher going off: the flash at the muzzle, shock rings ahead of it, and the backblast out behind the shooter. */
    private static void launchBlast(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, GemFxPainters.Accents accents) {
        Vec3 axis = e.aux.normalize(), right = RiftShape.rightOf(axis), normal = right.cross(axis).normalize();
        float[] hot = Fx.mix(color, Fx.WHITE, 0.7);
        float f = Fx.fade(t);
        if (age < 5) d.billboard(FxLayer.DISC, pos, 1.5 * Fx.fade(age / 5), hot, Fx.fade(age / 5) * k * d.flash, 0);
        for (int i = 0; i < 3; i++) {
            float a = age - i * 2;
            if (a < 0 || a > 12) continue;
            double r = 0.4 + 3 * Fx.easeOut(a / 12);
            d.hoop(FxLayer.ARC, pos.add(axis.scale(i * 0.7 + a * 0.08)), right, normal, r * 0.9, r, hot, Fx.fade(a / 12) * k, d.time * 0.4f, 32);
        }
        Vec3 back = pos.subtract(axis.scale(2)), end = back.subtract(axis.scale(7 * Fx.easeOut(t)));
        d.beam(FxLayer.SMOKE, back, end, 4 * Fx.easeOut(t), Fx.rgb(0.12, 0.06, 0.18), 0.6f * f * k, d.time * 0.03f, d.time * 0.03f + 1);
        d.beam(FxLayer.BAND, back, end, 2.2 * f, color, 0.7f * f * k, d.time * 0.4f, d.time * 0.4f + 2);
        accents.flash(0.14f * Fx.fade(age / 4), Fx.rgb(0.75, 0.5, 1.0));
    }

    /** The motor of a missile in flight: a tapering plume of violet fire, with bright knots of shock down its length. */
    static void missileThrust(FxDraw d, Camera camera, float partial) {
        float k = Fx.intensity(CatastropheGem.SHADOW_AMETHYST);
        if (k <= 0) return;
        float[] color = Fx.color(CatastropheGem.SHADOW_AMETHYST), hot = Fx.mix(color, Fx.WHITE, 0.65);
        for (SingularityMissile missile : WeaponClient.missiles()) {
            Vec3 pos = missile.getPosition(partial), motion = missile.getDeltaMovement();
            if (motion.lengthSqr() < 1e-4 || pos.distanceToSqr(camera.getPosition()) > 240 * 240) continue;
            Vec3 dir = motion.normalize(), nozzle = pos.subtract(dir.scale(WeaponTuning.ROCKET_TAIL));
            double flame = 3.2 + 0.7 * Math.sin(d.time * 2.3 + missile.getId()) + 0.4 * Math.sin(d.time * 5.1);
            int pieces = 6;
            for (int i = 0; i < pieces; i++) {
                double x0 = (double) i / pieces, x1 = (double) (i + 1) / pieces, width = 1 - x0;
                Vec3 a = nozzle.subtract(dir.scale(x0 * flame)), b = nozzle.subtract(dir.scale(x1 * flame));
                float fade = (float) (1 - x0 * x0);
                d.beam(FxLayer.BAND, a, b, 0.95 * width + 0.1, color, 0.8f * fade * k, -d.time * 0.9f, -d.time * 0.9f + 0.5f);
                if (x0 < 0.6) d.beam(FxLayer.BAND, a, b, 0.45 * width, hot, fade * k, -d.time * 1.4f, -d.time * 1.4f + 0.5f);
                if (x0 < 0.35) d.beam(FxLayer.ARC, a, b, 0.14, Fx.WHITE, fade * k, -d.time * 1.8f, -d.time * 1.8f + 0.5f);
            }
            for (int i = 1; i <= 3; i++) {
                Vec3 knot = nozzle.subtract(dir.scale(flame * i * 0.2));
                d.billboard(FxLayer.DISC, knot, 0.34 - 0.06 * i, hot, (0.75f - 0.15f * i) * k * d.flash, 0);
            }
            d.billboard(FxLayer.DISC, nozzle, 0.6, hot, k * d.flash, d.time * 0.3f);
            d.billboard(FxLayer.DISC, nozzle, 1.8, color, 0.35f * k * d.flash, -d.time * 0.2f);
        }
    }

    private static void holeBlast(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view, GemFxPainters.Accents accents) {
        float[] hot = Fx.mix(color, Fx.WHITE, 0.7);
        float f = Fx.fade(t), grow = Fx.easeOut(t);
        d.billboard(FxLayer.DISC, pos, e.radius * 1.3 * Fx.fade(age / 8), Fx.WHITE, Fx.fade(age / 8) * k * d.flash, 0);
        d.sphere(FxLayer.BAND, pos, e.radius * grow, false, hot, 0.6f * f * k, d.time * 0.1f, 36);
        d.sphere(FxLayer.SMOKE, pos, e.radius * 0.8 * grow, false, Fx.rgb(0.1, 0.03, 0.16), 0.6f * f * k, d.time * 0.03f, 28);
        Vec3 a = new Vec3(1, 0, 0), b = new Vec3(0, 0, 1);
        double r = e.radius * 1.3 * grow;
        d.hoop(FxLayer.ARC, pos, a, b, Math.max(0, r - 0.3), r + 0.3, hot, f * k, d.time * 0.5f, 80);
        accents.flash(0.4f * Fx.fade(age / 7) * view, Fx.rgb(0.75, 0.5, 1.0));
    }

    // ------------------------------------------------------------------ Tectonic Breaker

    /** Rings through the ground and real blocks of it thrown up (extra: offset and state id per block). */
    private static void quake(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k) {
        float f = Fx.fade(t);
        for (int i = 0; i < 2; i++) {
            float a = age - i * 4;
            if (a < 0 || a > 16) continue;
            double r = e.radius * Fx.easeOut(a / 16);
            float g = Fx.fade(a / 16) * k;
            d.ring(FxLayer.BAND, pos, Math.max(0, r - 0.7), r + 0.7, 0.15, color, 0.85f * g, d.time * 0.1f, 64);
            d.ring(FxLayer.SMOKE, pos, Math.max(0, r - 1.8), r + 1.8, 0.5, Fx.rgb(0.45, 0.37, 0.27), 0.5f * g, d.time * 0.05f, 56);
        }
        if (age < 6) d.billboard(FxLayer.DISC, pos.add(0, 0.5, 0), e.radius * 0.5 * Fx.fade(age / 6), Fx.mix(color, Fx.WHITE, 0.6), Fx.fade(age / 6) * k * d.flash, 0);
        if (e.extra == null) return;
        int step = d.detail < 0.6f ? 2 : 1;
        for (int i = 0; i + 3 < e.extra.length; i += 4 * step) {
            Vec3 from = pos.add(e.extra[i], e.extra[i + 1], e.extra[i + 2]);
            Vec3 out = from.subtract(pos);
            out = out.horizontalDistanceSqr() < 0.01 ? Vec3.ZERO : new Vec3(out.x, 0, out.z).normalize();
            Vec3 v = out.scale(0.05 + 0.1 * Fx.unit(e.seed, i, 81)).add(0, 0.28 + 0.22 * Fx.unit(e.seed, i, 82), 0);
            Vec3 at = from.add(v.scale(age)).add(0, -0.022 * age * age, 0);
            float spin = (float) (Fx.unit(e.seed, i, 83) - 0.5) * 0.6f * age;
            d.block(Block.stateById((int) e.extra[i + 3]), at, 0.85f * f, spin, spin * 0.7f);
        }
    }

    // ------------------------------------------------------------------ Gale Dancer

    private static void gust(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k) {
        Vec3 axis = e.aux.normalize(), right = RiftShape.rightOf(axis), normal = right.cross(axis).normalize();
        float f = Fx.fade(t);
        double half = Math.toRadians(WeaponTuning.GUST_HALF_ANGLE);
        // Pale arcs of pushed air, one after another.
        for (int wave = 0; wave < 3; wave++) {
            float a = age - wave * 2.5f;
            if (a < 0 || a > 10) continue;
            double r = 1.5 + (e.radius - 1.5) * Fx.easeOut(a / 10);
            float g = Fx.fade(a / 10);
            Vec3 last = null;
            for (int i = 0; i <= 12; i++) {
                double x = i / 12.0 * 2 - 1, angle = x * half;
                Vec3 point = pos.add(axis.scale(Math.cos(angle) * r)).add(right.scale(Math.sin(angle) * r));
                if (last != null) {
                    d.beam(FxLayer.SMOKE, last, point, 1.3 * Math.max(0.2, 1 - x * x), Fx.rgb(0.85, 0.92, 0.97), 0.3f * g * k, d.time * 0.1f, d.time * 0.1f + 1);
                    d.beam(FxLayer.BAND, last, point, 0.25 * Math.max(0.2, 1 - x * x), color, 0.6f * g * k, 0, 1);
                }
                last = point;
            }
        }
        // Streaks of wind racing along the cone.
        int streaks = Math.round(18 * d.detail);
        for (int i = 0; i < streaks; i++) {
            double angle = (Fx.unit(e.seed, i, 91) - 0.5) * 2 * half, lift = (Fx.unit(e.seed, i, 92) - 0.5) * 2 * half;
            Vec3 dir = axis.scale(Math.cos(angle)).add(right.scale(Math.sin(angle))).add(normal.scale(Math.sin(lift))).normalize();
            double s = e.radius * Fx.easeOut(age / 8 * (0.6 + 0.6 * Fx.unit(e.seed, i, 93)));
            d.beam(FxLayer.BAND, pos.add(dir.scale(Math.max(0, s - 3))), pos.add(dir.scale(s)), 0.09, color, 0.8f * f * k, 0, 1);
        }
    }

    private static void airStep(FxDraw d, FxEffect e, Vec3 pos, float t, float[] color, float k) {
        Vec3 axis = e.aux.normalize(), right = RiftShape.rightOf(axis), normal = right.cross(axis).normalize();
        float f = Fx.fade(t);
        double r = e.radius * Fx.easeOut(t);
        Vec3 at = pos.add(axis.scale(-0.8 - t));
        d.hoop(FxLayer.BAND, at, right, normal, Math.max(0, r - 0.25), r + 0.1, color, 0.8f * f * k, 0, 32);
        d.hoop(FxLayer.SMOKE, at, right, normal, r * 0.5, r + 0.5, Fx.rgb(0.85, 0.92, 0.97), 0.3f * f * k, d.time * 0.1f, 28);
    }

    // ------------------------------------------------------------------ The Last Hour

    /** The sphere holds still while a clock face inside it runs out of time, gathering speed but always legible. */
    private static void clock(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, GemFxPainters.Accents accents) {
        float rise = Fx.easeOut(t * 3);
        d.sphere(FxLayer.BAND, pos, e.radius * rise, false, color, (0.25f + 0.4f * t) * k, d.time * 0.02f, 40);
        Vec3 a = new Vec3(1, 0, 0), b = new Vec3(0, 0, 1);
        d.hoop(FxLayer.BAND, pos, a, b, e.radius * 0.94 * rise, e.radius * rise, color, 0.8f * k, d.time * 0.03f, 96);
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI * 2 * i / 12;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            d.beam(FxLayer.BAND, pos.add(out.scale(e.radius * 0.8 * rise)), pos.add(out.scale(e.radius * 0.93 * rise)), 0.35, color, 0.9f * k, 0, 1);
        }
        GemFxPainters.clockHands(d, pos.add(0, -0.15, 0), e.radius * 0.8 * rise, Fx.mix(color, Fx.WHITE, 0.5), k, age * 1.5f + age * age * 0.09f);
        if (d.camera().distanceTo(pos) < e.radius) accents.desaturate = Math.max(accents.desaturate, 0.7f * rise);
    }

    /** Everything drawn in to a point in an instant, then the blast of it. */
    private static void collapse(FxDraw d, FxEffect e, Vec3 pos, float age, float t, float[] color, float k, float view, GemFxPainters.Accents accents) {
        float[] hot = Fx.mix(color, Fx.WHITE, 0.75);
        if (age < 6) d.sphere(FxLayer.BAND, pos, e.radius * Fx.fade(age / 6), false, hot, k, d.time * 0.1f, 40);
        float a = age - 4;
        if (a > 0) {
            float f = Fx.fade(a / 40), grow = Fx.easeOut(a / 22);
            d.billboard(FxLayer.DISC, pos, e.radius * 1.6 * Fx.fade(a / 10), Fx.WHITE, Fx.fade(a / 10) * k * d.flash, 0);
            d.sphere(FxLayer.BAND, pos, e.radius * 1.4 * grow, false, hot, 0.7f * f * k, d.time * 0.08f, 40);
            d.sphere(FxLayer.SMOKE, pos, e.radius * 1.15 * grow, false, Fx.rgb(0.55, 0.52, 0.6), 0.5f * f * k, d.time * 0.03f, 32);
            for (int i = 0; i < 3; i++) {
                double r = e.radius * (1.1 + 0.5 * i) * Fx.easeOut((a - i * 2) / 20);
                if (r <= 0) continue;
                d.ring(FxLayer.ARC, pos, Math.max(0, r - 0.25), r + 0.25, 0, hot, f * k, d.time * 0.3f, 96);
            }
            long roll = e.seed ^ ((long) age / 2);
            int arcs = Math.round(8 * d.detail);
            if (a < 26) for (int i = 0; i < arcs; i++) {
                double angle = Fx.unit(roll, i, 95) * Math.PI * 2, tilt = (Fx.unit(roll, i, 96) - 0.5) * Math.PI;
                Vec3 out = new Vec3(Math.cos(angle) * Math.cos(tilt), Math.sin(tilt), Math.sin(angle) * Math.cos(tilt)).scale(e.radius * 1.2);
                d.lightning(pos, pos.add(out), roll + i, 0.09, color, Fx.fade(a / 26) * k, 7);
            }
        }
        accents.flash(0.5f * Fx.fade(age / 8) * view, Fx.rgb(0.9, 0.85, 1.0));
        if (d.camera().distanceTo(pos) < e.radius * 2.5) accents.desaturate = Math.max(accents.desaturate, 0.7f * Fx.fade(age / 20));
    }

    /** A blow on its way: from the moment of the hit, a clock over the target sweeps once around, and at twelve it lands. */
    private static void echoClock(FxDraw d, FxEffect e, Vec3 pos, float t, float[] color, float k) {
        float[] hot = Fx.mix(color, Fx.WHITE, 0.6);
        Vec3 look = pos.subtract(d.camera()).normalize();
        Vec3 right = RiftShape.rightOf(look), up = right.cross(look).normalize();
        double r = e.radius * Fx.easeOut(Math.min(1f, t * 8));
        d.hoop(FxLayer.ARC, pos, right, up, r, r + 0.07, hot, k, d.time * 0.3f, 48);
        d.hoop(FxLayer.BAND, pos, right, up, Math.max(0, r - 0.08), r + 0.2, color, 0.5f * k, 0, 48);
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            Vec3 out = right.scale(Math.sin(a)).add(up.scale(Math.cos(a)));
            d.beam(FxLayer.BAND, pos.add(out.scale(r * 0.82)), pos.add(out.scale(r * 0.96)), 0.1, color, k, 0, 1);
        }
        double sweep = Math.PI * 2 * t, hour = sweep / 12;
        Vec3 minuteHand = right.scale(Math.sin(sweep)).add(up.scale(Math.cos(sweep)));
        Vec3 hourHand = right.scale(Math.sin(hour)).add(up.scale(Math.cos(hour)));
        d.beam(FxLayer.ARC, pos, pos.add(minuteHand.scale(r * 0.9)), 0.1, hot, k, 0, 1);
        d.beam(FxLayer.ARC, pos, pos.add(hourHand.scale(r * 0.55)), 0.14, hot, k, 0, 1);
    }

    /** The blow arriving: the clock's ring closes on the target and strikes. */
    private static void echoStrike(FxDraw d, FxEffect e, Vec3 pos, float t, float[] color, float k) {
        float f = Fx.fade(t);
        float[] hot = Fx.mix(color, Fx.WHITE, 0.6);
        Vec3 toCamera = d.camera().subtract(pos).normalize();
        Vec3 right = RiftShape.rightOf(toCamera), up = right.cross(toCamera).normalize();
        double r = e.radius * (1 - Fx.easeOut(t * 2.5)) + 0.3;
        d.hoop(FxLayer.ARC, pos, right, up, r, r + 0.12, hot, f * k, d.time * 0.3f, 40);
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            Vec3 out = right.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
            d.beam(FxLayer.BAND, pos.add(out.scale(r + 0.2)), pos.add(out.scale(r + 0.5)), 0.1, color, f * k, 0, 1);
        }
        d.billboard(FxLayer.DISC, pos, 1.3 * Fx.window(t, 0.3, 0.6), hot, Fx.window(t, 0.3, 0.6) * k * d.flash, 0);
    }

    // ------------------------------------------------------------------ held effects

    /** Everything that follows a wielder rather than a server message. */
    static void heldEffects(FxDraw d, ClientLevel level, Camera camera, float partial, GemFxPainters.Accents accents) {
        Vec3 eye = camera.getPosition();
        Minecraft mc = Minecraft.getInstance();
        for (Player player : level.players()) {
            if (player.position().distanceToSqr(eye) > HELD_RANGE * HELD_RANGE) continue;
            boolean self = player == camera.getEntity() && !camera.isDetached();
            float charge = WeaponClient.chargeTicks(player, partial);
            // A Diamondback in your own hands lights up on the gun itself, in the hand's pass (see GunView.chargeGlow).
            boolean drawnInHand = self && com.hooman.hypercrown.client.gun.GunView.handScale() > 0;
            if (charge >= 0 && !drawnInHand && !(self && WeaponClient.railScoped(player))) railCoils(d, player, charge, partial, self, accents);
            if (!player.isUsingItem()) continue;
            if (player.getUseItem().getItem() instanceof HelioscopeItem) solarRay(d, player, partial, self, accents);
            else if (player.getUseItem().getItem() instanceof ChargedMeleeItem melee)
                windUp(d, player, melee, partial, self, accents);
        }
    }

    /** Coils light along the barrel, one set per stage reached, with the slug's glow growing at the muzzle. */
    private static void railCoils(FxDraw d, Player player, float charge, float partial, boolean self, GemFxPainters.Accents accents) {
        float k = Fx.intensity(CatastropheGem.THUNDER_DIAMOND);
        if (k <= 0) return;
        float[] color = Fx.color(CatastropheGem.THUNDER_DIAMOND), hot = Fx.mix(color, Fx.WHITE, 0.7);
        Vec3 axis = player.getViewVector(partial), right = RiftShape.rightOf(axis), up = right.cross(axis).normalize();
        Vec3 eye = player.getEyePosition(partial);
        if (!self) {
            sightLine(d, player, eye, axis, right, up, charge, hot, k);
            return;
        }
        // Only when GunView has not drawn the gun this frame (it lights the gun itself then).
        Vec3 breech = heldPoint(eye, axis, right, up, player, RAIL_BREECH), tip = heldPoint(eye, axis, right, up, player, RAIL_TIP);
        // This is the half behind the gun, which it covers; overHand draws the half in front of it.
        double size = coilSize(player);
        WeaponTuning.RailStage[] stages = WeaponTuning.RAIL_STAGES;
        int coils = railCoilsLit(charge);
        Vec3[] ring = barrelRing(breech, tip, up);
        for (int i = 0; i < coils; i++) {
            Vec3 at = breech.lerp(tip, i / 3.0);
            double r = size * (1 - i * 0.08);
            d.hoop(FxLayer.ARC, at, ring[0], ring[1], r * 0.8, r, hot, 0.9f * k, d.time * 0.5f, 24);
        }
        float top = stages[WeaponTuning.railStages() - 1].chargeTicks();
        float full = Fx.clamp01(charge / top);
        Vec3 muzzle = breech.lerp(tip, 1.15);
        d.billboard(FxLayer.DISC, muzzle, 0.05 + 0.22 * full, hot, (0.4f + 0.6f * full) * k * d.flash, d.time * 0.2f);
        if (full > 0.2f) {
            long roll = player.getId() * 31L + (long) (d.time / 2);
            d.lightning(muzzle.add(right.scale(-0.14)), muzzle.add(right.scale(0.14)), roll, 0.012 + 0.012 * full, hot, 0.8f * k, 4);
        }
        if (full >= 1) GemFxPainters.warp(d, accents, muzzle, right, up, 0.5, 0.5, 0.25f * k);
    }

    /**
     * What others see of a Diamondback charging: only a faint sight line from its muzzle, stronger as the charge builds,
     * fading out with distance (and when seen end-on, where it would squash into a starburst).
     */
    private static void sightLine(FxDraw d, Player player, Vec3 eye, Vec3 axis, Vec3 right, Vec3 up, float charge, float[] hot, float k) {
        double side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        // Shouldered in both hands (see GunPose): the muzzle is out ahead, beside the eyes and a little below them.
        Vec3 muzzle = eye.add(right.scale(0.3 * side)).add(up.scale(-0.3)).add(axis.scale(1.4));
        float full = Fx.clamp01(charge / WeaponTuning.RAIL_STAGES[WeaponTuning.railStages() - 1].chargeTicks());
        Vec3 camera = d.camera();
        float near = (float) net.minecraft.util.Mth.clamp(1 - (camera.distanceTo(muzzle) - 8) / 40, 0, 1);
        double endOn = Math.abs(axis.dot(camera.subtract(muzzle).normalize()));
        float across = (float) net.minecraft.util.Mth.clamp((0.95 - endOn) / 0.25, 0, 1);
        float alpha = (0.12f + 0.2f * full) * k * near * across;
        if (alpha > 0.005f) d.beam(FxLayer.ARC, muzzle, muzzle.add(axis.scale(40)), 0.015 + 0.02 * full, hot, alpha, d.time * 0.8f, d.time * 0.8f + 20);
    }

    private static int railCoilsLit(float charge) {
        int coils = 0;
        for (int i = 0; i < WeaponTuning.railStages(); i++) if (charge >= WeaponTuning.RAIL_STAGES[i].chargeTicks()) coils++;
        return coils;
    }

    /** Whether the wielder's view has anything for {@link #overHand}: a Diamondback charging, scope down. */
    static boolean drawsOverHand(Player player, float partial) {
        return WeaponClient.chargeTicks(player, partial) >= 0 && !WeaponClient.railScoped(player) && com.hooman.hypercrown.client.gun.GunView.handScale() <= 0;
    }

    /** The near half of each coil, crossing in front of the barrel, so the rings wrap around the gun instead of hiding behind it. */
    static void overHand(FxDraw d, Player player, float partial) {
        float k = Fx.intensity(CatastropheGem.THUNDER_DIAMOND);
        if (k <= 0) return;
        float[] hot = Fx.mix(Fx.color(CatastropheGem.THUNDER_DIAMOND), Fx.WHITE, 0.7);
        Vec3 axis = player.getViewVector(partial), right = RiftShape.rightOf(axis), up = right.cross(axis).normalize();
        Vec3 eye = player.getEyePosition(partial);
        Vec3 breech = heldPoint(eye, axis, right, up, player, RAIL_BREECH), tip = heldPoint(eye, axis, right, up, player, RAIL_TIP);
        double size = coilSize(player);
        int coils = railCoilsLit(WeaponClient.chargeTicks(player, partial));
        Vec3[] ring = barrelRing(breech, tip, up);
        for (int i = 0; i < coils; i++) {
            double r = size * (1 - i * 0.08);
            d.hoopFront(FxLayer.ARC_OVER, breech.lerp(tip, i / 3.0), ring[0], ring[1], r * 0.8, r, hot, 0.9f * k, d.time * 0.5f, 24);
        }
    }

    /** Two directions square to the barrel, so the coils wrap around it rather than facing the camera. */
    private static Vec3[] barrelRing(Vec3 breech, Vec3 tip, Vec3 up) {
        Vec3 along = tip.subtract(breech).normalize();
        Vec3 a = along.cross(up);
        a = a.lengthSqr() < 1e-6 ? along.cross(new Vec3(1, 0, 0)).normalize() : a.normalize();
        return new Vec3[]{a, a.cross(along).normalize()};
    }

    /** A point of the held model given in first-person hand space, placed in the world so the two line up on screen. */
    private static Vec3 heldPoint(Vec3 eye, Vec3 axis, Vec3 right, Vec3 up, Player player, double[] hand) {
        // Where the gun was really drawn, if it was: GunView moves it about.
        double[] drawn = com.hooman.hypercrown.client.gun.GunView.handPoint(hand == RAIL_TIP ? RAIL_TIP_PX : RAIL_BREECH_PX);
        if (drawn != null) {
            double spread = handSpread(player);
            return eye.add(right.scale(drawn[0] * spread)).add(up.scale(drawn[1] * spread)).add(axis.scale(-drawn[2]));
        }
        double spread = handSpread(player);
        double side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        return eye.add(right.scale(hand[0] * side * spread)).add(up.scale(hand[1] * spread)).add(axis.scale(-hand[2]));
    }

    /** A coil's radius around the gun in your hands, sized to the gun as it is really drawn. */
    private static double coilSize(Player player) {
        float scale = com.hooman.hypercrown.client.gun.GunView.handScale();
        return (scale > 0 ? COIL_PX / 16 * scale : COIL_SIZE) * handSpread(player);
    }

    /** The hand is always drawn at a 70 degree view and the world at the player's own, so sideways offsets are scaled across. */
    private static double handSpread(Player player) {
        float modifier = player instanceof AbstractClientPlayer client ? client.getFieldOfViewModifier() : 1f;
        double fov = Minecraft.getInstance().options.fov().get() * modifier;
        return Math.tan(Math.toRadians(fov / 2)) / Math.tan(Math.toRadians(35));
    }

    private static void solarRay(FxDraw d, Player player, float partial, boolean self, GemFxPainters.Accents accents) {
        if (HelioscopeItem.sun(player.getUseItem()) <= 0) return;
        // A flare charging or going drowns it out.
        if (FLARING.getOrDefault(player.getId(), Long.MIN_VALUE) >= player.level().getGameTime() - 1) return;
        if (self && com.hooman.hypercrown.client.gun.GunView.helioFlaring()) return;
        float k = Fx.intensity(CatastropheGem.SOLAR_OPAL);
        if (k <= 0) return;
        float[] color = Fx.color(CatastropheGem.SOLAR_OPAL), hot = Fx.mix(color, Fx.WHITE, 0.75);
        Vec3 eye = player.getEyePosition(partial), look = player.getViewVector(partial);
        HitResult hit = WeaponTrace.look(player, eye, look, WeaponTuning.RAY_RANGE, WeaponTuning.RAY_INFLATE);
        Vec3 end = hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(WeaponTuning.RAY_RANGE)) : hit.getLocation();
        Vec3 right = RiftShape.rightOf(look), up = right.cross(look).normalize();
        // Looking down the ray from behind would pile all its light on the aim point, so through the scope it comes in
        // thin from the side, and the glare where it lands stays small enough to see the target.
        Vec3 start = self ? eye.add(look.scale(1.6)).add(up.scale(-0.3)).add(right.scale(0.28))
                : eye.add(look.scale(0.9)).add(up.scale(-0.1)).add(right.scale(0.2));
        float focus = SolarRay.focus(player.getTicksUsingItem());
        boolean sunlit = SolarRay.sunlit(player.level(), player);
        float flux = sunlit ? 1f : 0.75f;
        float flicker = 0.92f + 0.08f * (float) Math.sin(d.time * 3.1);
        if (!self) d.beam(FxLayer.SMOKE, start, end, 1.6 - 0.5 * focus, Fx.rgb(0.45, 0.2, 0.05), 0.18f * flux * k, d.time * 0.1f, d.time * 0.1f + 6);
        layeredRay(d, start, end, self ? 0.035 + 0.015 * focus : 0.13 + 0.06 * focus, self ? 0.8 : 1.2, self ? 0.4 : 0.6,
                (self ? 0.8f : 1f) * flux * flicker * k, d.time * 0.5f);
        if (!self) {
            d.billboard(FxLayer.DISC, start, 0.25 + 0.2 * focus, hot, 0.8f * k * d.flash, d.time * 0.1f);
        }
        if (hit.getType() != HitResult.Type.MISS) {
            d.billboard(FxLayer.DISC, end, self ? 0.2 + 0.1 * focus : 1.0 + 1.1 * focus, hot, (self ? 0.5f : flicker) * k * d.flash, d.time * 0.15f);
            d.billboard(FxLayer.DISC, end, self ? 0.5 + 0.2 * focus : 2.2 + 1.6 * focus, color, (self ? 0.12f : 0.45f) * k * d.flash, -d.time * 0.1f);
            long seed = player.getId() * 131L;
            // A glowing scorch where it lands, and smoke boiling off it.
            d.billboard(FxLayer.DISC, end, (self ? 0.8 : 1.6) + 0.8 * focus, Fx.rgb(1.0, 0.3, 0.05), 0.4f * k * d.flash, d.time * 0.05f);
            int puffs = Math.round(5 * d.detail);
            for (int i = 0; i < puffs; i++) {
                double phase = (d.time * 0.03 + Fx.unit(seed, i, 105)) % 1.0;
                Vec3 at = end.add((Fx.unit(seed, i, 106) - 0.5) * 0.8, phase * 2.5, (Fx.unit(seed, i, 107) - 0.5) * 0.8);
                d.sphere(FxLayer.SMOKE, at, 0.25 + phase * 0.6, false, Fx.rgb(0.12, 0.1, 0.09), 0.35f * Fx.fade((float) phase) * k, d.time * 0.02f, 10);
            }
            int embers = Math.round(14 * d.detail);
            for (int i = 0; i < embers; i++) {
                double phase = (d.time * (0.05 + 0.05 * Fx.unit(seed, i, 101)) + Fx.unit(seed, i, 102)) % 1.0;
                double angle = Fx.unit(seed, i, 103) * Math.PI * 2;
                Vec3 out = new Vec3(Math.cos(angle) * 0.9, 1 + Fx.unit(seed, i, 104), Math.sin(angle) * 0.9).scale(phase * 2.2);
                d.beam(FxLayer.BAND, end.add(out), end.add(out.scale(1.25)), 0.08, color, Fx.fade(phase) * k, 0, 1);
            }
        }
        float view = (float) Math.max(0, 1 - d.camera().distanceTo(end) / 60);
        accents.heat = Math.max(accents.heat, (self ? 0.1f : 0.25f) * (0.4f + 0.6f * focus) * view);
    }

    /** A heavy weapon being raised: the blade's heat builds around the hand, or a clock winds around the wielder. */
    private static void windUp(FxDraw d, Player player, ChargedMeleeItem melee, float partial, boolean self, GemFxPainters.Accents accents) {
        float full = Fx.clamp01((float) player.getTicksUsingItem() / melee.chargeTicks());
        Vec3 at = player.getPosition(partial);
        if (melee instanceof ApocalypseBladeItem) {
            float k = Fx.intensity(CatastropheGem.APOCALYPTIC_RUBY);
            Vec3 core = player.getEyePosition(partial).add(player.getViewVector(partial).scale(1.1)).add(0, -0.15, 0);
            float[] orange = Fx.rgb(1.0, 0.42, 0.08), white = Fx.rgb(1.0, 0.9, 0.65);
            d.billboard(FxLayer.DISC, core, 0.15 + 0.5 * full, Fx.mix(orange, white, full), (0.3f + 0.7f * full) * k * d.flash, d.time * 0.1f);
            d.ring(FxLayer.BAND, at, 1.2 - 0.5 * full, 1.4 - 0.5 * full, 0.1, orange, 0.8f * full * k, d.time * 0.2f, 32);
            accents.heat = Math.max(accents.heat, 0.35f * full * (self ? 1f : 0.5f));
        } else if (melee instanceof LastHourItem) {
            float k = Fx.intensity(CatastropheGem.TIME_QUARTZ);
            float[] color = Fx.color(CatastropheGem.TIME_QUARTZ);
            double r = 2.6 - 1.2 * full;
            d.ring(FxLayer.BAND, at, r - 0.12, r + 0.12, 0.1, color, 0.8f * full * k, d.time * 0.1f, 48);
            // Half a turn a second, rising to one and a half as the charge fills, and holding there.
            float used = player.getTicksUsingItem() + partial, charge = melee.chargeTicks(), ramped = Math.min(used, charge);
            GemFxPainters.clockHands(d, at, r, color, 0.9f * k, used * 1.5f + 1.5f * ramped * ramped / charge + 3f * (used - ramped));
            accents.desaturate = Math.max(accents.desaturate, (self ? 0.35f : 0f) * full);
        }
    }
}
