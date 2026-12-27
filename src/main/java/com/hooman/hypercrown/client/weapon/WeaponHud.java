package com.hooman.hypercrown.client.weapon;

import com.hooman.hypercrown.client.gun.GunView;
import com.hooman.hypercrown.client.fx.GemFxRenderer;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.item.weapon.DiamondbackItem;
import com.hooman.hypercrown.client.gun.Gun;
import com.hooman.hypercrown.item.weapon.HelioscopeItem;
import com.hooman.hypercrown.network.HorizonLockPayload;
import com.hooman.hypercrown.weapon.Diamondback;
import com.hooman.hypercrown.weapon.SolarRay;
import com.hooman.hypercrown.weapon.WeaponTrace;
import com.hooman.hypercrown.weapon.WeaponTuning;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Locale;

/**
 * The Diamondback's fire-control display, up whenever the gun is in hand: a reticle that closes in as it charges,
 * the four capacitor stages with their diamond cost, ammunition, range and target read-outs, and a full scope when
 * aiming. The Helioscope gets the diamond of its frame. Everything is drawn from what this client already knows; the
 * server decides what a shot actually does.
 */
public final class WeaponHud {
    private static final int CYAN = 0xFF5FE8FF, BRIGHT = 0xFFC8F6FF, DIM = 0x9933B8D8, FAINT = 0x4433B8D8;
    private static final int AMBER = 0xFFFFB347, RED = 0xFFFF5050, WHITE = 0xFFFFFFFF, PANEL = 0x99061821, EDGE = 0xCC2FA8C8;
    private static final int GOLD = 0xFFFFC84A, GOLD_DIM = 0x88C8821E;
    private static final int VIOLET = 0xFFC48CFF, VIOLET_DIM = 0x998A5CC8;
    private static final String[] NUMERALS = {"I", "II", "III", "IV"};
    private static final double RANGE_FINDER = 128;
    private static final int BOOT_TICKS = 14;

    private static long equippedAt = -1;
    private static int lastStage = -1;
    private static float pingAge = 99;

    private WeaponHud() {}

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson()) return;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        if (player.getMainHandItem().getItem() instanceof DiamondbackItem) rail(g, mc, player, partial);
        else equippedAt = -1;
        // The sights come up as the gun reaches the eye.
        float sight = com.hooman.hypercrown.client.gun.GunView.scopeAlpha(partial);
        if (sight <= 0) return;
        RenderSystem.setShaderColor(1, 1, 1, sight);
        if (WeaponClient.helioScoped(player)) helio(g, mc, player);
        HorizonLockPayload seeker = WeaponClient.horizonLock();
        if (seeker != null) horizon(g, mc, player, seeker, partial);
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    // ------------------------------------------------------------------ Diamondback

    private static void rail(GuiGraphics g, Minecraft mc, LocalPlayer player, float partial) {
        long now = mc.level.getGameTime();
        if (equippedAt < 0) equippedAt = now;
        float boot = Math.min(1f, (now - equippedAt + partial) / BOOT_TICKS);
        int w = g.guiWidth(), h = g.guiHeight();
        float cx = w / 2f, cy = h / 2f;
        float time = now + partial;

        float ticks = WeaponClient.chargeTicks(player, partial);
        boolean charging = ticks >= 0;
        int ammo = Diamondback.ammo(player);
        int stage = charging ? Diamondback.stage((int) ticks, ammo) : -1;
        if (stage > lastStage && stage > 0) pingAge = 0;
        lastStage = stage;
        pingAge += 0.35f;
        ItemStack gun = player.getMainHandItem();
        float cooling = player.getCooldowns().getCooldownPercent(gun.getItem(), partial);
        float scope = com.hooman.hypercrown.client.gun.GunView.scopeAlpha(partial);
        boolean scoped = scope >= 1;

        Vec3 eye = player.getEyePosition(partial);
        HitResult aim = WeaponTrace.look(player, eye, player.getViewVector(partial), RANGE_FINDER, 0);
        double range = aim.getType() == HitResult.Type.MISS ? -1 : aim.getLocation().distanceTo(eye);
        LivingEntity target = aim instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living ? living : null;
        int shown = Math.max(0, stage);
        double damage = WeaponTuning.RAIL_STAGES[shown].shot().primary() * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        boolean lethal = target != null && charging && damage >= target.getHealth();

        Matrix4f m = g.pose().last().pose();
        if (scope > 0) {
            RenderSystem.setShaderColor(1, 1, 1, scope);
            begin();
            scope(m, cx, cy, w, h, time);
            end();
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }
        begin();
        corners(m, w, h, boot);
        reticle(m, cx, cy, ticks, stage, cooling, time, lethal, target != null);
        end();

        Font font = mc.font;
        capacitor(g, font, w, h, boot, ticks, stage, ammo, time);
        magazine(g, font, h, boot, ammo, charging, stage, ticks, cooling);
        telemetry(g, font, boot, time, range, stage, scoped);
        if (target != null) lock(g, font, w, boot, target, damage, lethal, time);
        hint(g, font, mc, w, h, scoped);
    }

    private static void scope(Matrix4f m, float cx, float cy, int w, int h, float time) {
        float radius = h * 0.46f;
        float far = Math.max(w, h) * 1.2f;
        ring(m, cx, cy, radius, far, 0, 360, 0xFF000000, 72);
        ring(m, cx, cy, radius - 5, radius, 0, 360, 0xCC001018, 72);
        ring(m, cx, cy, radius - 6, radius - 5, 0, 360, DIM, 72);
        // Glass tint and scan lines inside the ring.
        ring(m, cx, cy, 0, radius - 5, 0, 360, 0x14103040, 48);
        for (float y = cy - radius; y < cy + radius; y += 3) {
            float half = (float) Math.sqrt(Math.max(0, radius * radius - (y - cy) * (y - cy))) - 6;
            if (half > 0) rect(m, cx - half, y, cx + half, y + 1, 0x0C5FE8FF);
        }
        // The cross hairs stop short of the middle, with graduations down each arm.
        float gap = 26;
        rect(m, cx - radius + 8, cy - 0.5f, cx - gap, cy + 0.5f, DIM);
        rect(m, cx + gap, cy - 0.5f, cx + radius - 8, cy + 0.5f, DIM);
        rect(m, cx - 0.5f, cy - radius + 8, cx + 0.5f, cy - gap, DIM);
        rect(m, cx - 0.5f, cy + gap, cx + 0.5f, cy + radius - 8, DIM);
        for (int i = 1; (gap + i * 12) < radius - 10; i++) {
            float d = gap + i * 12, size = i % 5 == 0 ? 5 : 2.5f;
            rect(m, cx - d - 0.5f, cy - size, cx - d + 0.5f, cy + size, DIM);
            rect(m, cx + d - 0.5f, cy - size, cx + d + 0.5f, cy + size, DIM);
            rect(m, cx - size, cy + d - 0.5f, cx + size, cy + d + 0.5f, DIM);
            rect(m, cx - size, cy - d - 0.5f, cx + size, cy - d + 0.5f, DIM);
        }
        // Two slow, counter-turning graticules.
        for (int i = 0; i < 12; i++) {
            float a = i * 30 + time * 0.6f;
            ring(m, cx, cy, radius - 18, radius - 15, a, a + 16, FAINT, 4);
        }
        for (int i = 0; i < 4; i++) {
            float a = i * 90 + 20 - time * 1.1f;
            ring(m, cx, cy, radius * 0.55f, radius * 0.55f + 1.5f, a, a + 50, DIM, 8);
        }
    }

    private static void corners(Matrix4f m, int w, int h, float boot) {
        float size = 22 * boot, inset = 8, t = 1;
        int c = DIM;
        rect(m, inset, inset, inset + size, inset + t, c);
        rect(m, inset, inset, inset + t, inset + size, c);
        rect(m, w - inset - size, inset, w - inset, inset + t, c);
        rect(m, w - inset - t, inset, w - inset, inset + size, c);
    }

    private static void reticle(Matrix4f m, float cx, float cy, float ticks, int stage, float cooling, float time, boolean lethal, boolean onTarget) {
        int stages = WeaponTuning.railStages();
        float top = WeaponTuning.RAIL_STAGES[stages - 1].chargeTicks();
        float full = ticks < 0 ? 0 : Math.min(1f, ticks / top);
        int accent = lethal ? RED : stageColor(stage, time);
        // Four chevrons close in as the capacitors fill.
        float d = 17 - 10 * full;
        for (int i = 0; i < 4; i++) {
            float a = (float) Math.toRadians(i * 90 + 45);
            chevron(m, cx + (float) Math.cos(a) * d, cy + (float) Math.sin(a) * d, a, 4f, onTarget ? accent : CYAN);
        }
        // One arc per stage, each filling on its way to that stage.
        float r0 = 21, r1 = 23.5f;
        for (int i = 0; i < stages; i++) {
            float start = -90 + i * 360f / stages + 4, sweep = 360f / stages - 8;
            ring(m, cx, cy, r0, r1, start, start + sweep, FAINT, 16);
            float fill = stageFill(i, ticks);
            if (fill > 0) ring(m, cx, cy, r0, r1, start, start + sweep * fill, i <= stage ? accent : DIM, 16);
        }
        if (cooling > 0) ring(m, cx, cy, 26, 27.5f, -90, -90 + 360 * cooling, AMBER, 48);
        if (pingAge < 6) { // a stage has just come up: a ring pings outward
            float grow = pingAge / 6, r = 24 + 26 * grow;
            ring(m, cx, cy, r, r + 1.2f, 0, 360, withAlpha(accent, 1 - grow), 48);
        }
        rect(m, cx - 0.5f, cy - 0.5f, cx + 0.5f, cy + 0.5f, stage >= 0 ? WHITE : CYAN);
    }

    private static float stageFill(int i, float ticks) {
        if (ticks < 0) return 0;
        int from = i == 0 ? 0 : WeaponTuning.RAIL_STAGES[i - 1].chargeTicks(), to = WeaponTuning.RAIL_STAGES[i].chargeTicks();
        if (to <= from) return 1;
        return Math.max(0, Math.min(1, (ticks - from) / (to - from)));
    }

    private static int stageColor(int stage, float time) {
        return switch (stage) {
            case 2 -> AMBER;
            case 3 -> (time % 4) < 2 ? WHITE : BRIGHT;
            default -> CYAN;
        };
    }

    private static void capacitor(GuiGraphics g, Font font, int w, int h, float boot, float ticks, int stage, int ammo, float time) {
        int pw = 112, ph = 66;
        int x = w - pw - 10 + Math.round((1 - boot) * (pw + 12)), y = h - ph - 10;
        panel(g, x, y, pw, ph);
        g.drawString(font, label("CAPACITOR BANK"), x + 5, y + 4, CYAN, false);
        for (int i = 0; i < WeaponTuning.railStages(); i++) {
            int row = y + 15 + i * 12;
            WeaponTuning.RailStage rail = WeaponTuning.RAIL_STAGES[i];
            boolean affordable = ammo >= rail.diamonds();
            boolean reached = i <= stage;
            int color = !affordable ? RED : reached ? stageColor(i, time) : DIM;
            g.drawString(font, label(NUMERALS[i]), x + 5, row, color, false);
            int bx = x + 22, bw = 60;
            g.fill(bx, row + 1, bx + bw, row + 7, 0x66102A36);
            if (!affordable) {
                for (int s = 0; s < bw; s += 4) g.fill(bx + s, row + 1, bx + s + 2, row + 7, 0x66FF5050);
            } else {
                int segments = 12;
                float fill = stageFill(i, ticks);
                for (int s = 0; s < segments; s++) {
                    if ((s + 0.5f) / segments > fill) break;
                    int sx = bx + s * bw / segments;
                    g.fill(sx, row + 1, sx + bw / segments - 1, row + 7, reached ? color : CYAN);
                }
            }
            g.drawString(font, label(String.format(Locale.ROOT, "x%02d", rail.diamonds())), x + pw - 24, row, affordable ? color : RED, false);
        }
    }

    private static void magazine(GuiGraphics g, Font font, int h, float boot, int ammo, boolean charging, int stage, float ticks, float cooling) {
        int pw = 96, ph = 44;
        int x = 10 - Math.round((1 - boot) * (pw + 12)), y = h - ph - 10;
        panel(g, x, y, pw, ph);
        g.renderItem(new ItemStack(Items.DIAMOND), x + 5, y + 5);
        String count = ammo == Integer.MAX_VALUE ? "INF" : String.format(Locale.ROOT, "%03d", Math.min(999, ammo));
        g.pose().pushPose();
        g.pose().translate(x + 25, y + 5, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(font, count, 0, 0, ammo < WeaponTuning.RAIL_STAGES[0].diamonds() ? RED : BRIGHT, false);
        g.pose().popPose();
        g.drawString(font, label("DIAMOND ROUNDS"), x + 5, y + 23, DIM, false);
        String status;
        int color;
        if (ammo < WeaponTuning.RAIL_STAGES[0].diamonds()) { status = "NO AMMUNITION"; color = RED; }
        else if (cooling > 0) { status = String.format(Locale.ROOT, "VENTING %02d%%", Math.round(cooling * 100)); color = AMBER; }
        else if (charging) {
            int top = WeaponTuning.RAIL_STAGES[WeaponTuning.railStages() - 1].chargeTicks();
            status = String.format(Locale.ROOT, "CHARGING %03d%%", Math.round(Math.min(1, ticks / top) * 100));
            color = stage >= 2 ? AMBER : CYAN;
        } else { status = "ARMED"; color = CYAN; }
        g.drawString(font, label(status), x + 5, y + 33, color, false);
    }

    private static void telemetry(GuiGraphics g, Font font, float boot, float time, double range, int stage, boolean scoped) {
        int x = 14, y = 14;
        int alpha = Math.round(boot * 255);
        if (alpha < 8) return;
        g.drawString(font, label("DIAMONDBACK RG-4"), x, y, withAlpha(CYAN, boot), false);
        String distance = range < 0 ? "RNG  ---.- M" : String.format(Locale.ROOT, "RNG  %05.1f M", range);
        g.drawString(font, label(distance), x, y + 11, withAlpha(BRIGHT, boot), false);
        g.drawString(font, label(scoped ? "MAG  x4.0" : "MAG  x1.0"), x, y + 21, withAlpha(DIM, boot), false);
        int shown = Math.max(0, stage);
        double damage = WeaponTuning.RAIL_STAGES[shown].shot().primary() * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        g.drawString(font, label(String.format(Locale.ROOT, "YLD  %03.0f", damage)), x, y + 31, withAlpha(stage >= 2 ? AMBER : DIM, boot), false);
        // A slowly scrolling diagnostics column, for the look of a system that is working.
        long seed = (long) (time / 6);
        for (int i = 0; i < 5; i++) {
            long v = (seed + i) * 0x9E3779B97F4A7C15L;
            String hex = String.format(Locale.ROOT, "%04X %04X", (v >>> 16) & 0xFFFF, (v >>> 40) & 0xFFFF);
            g.drawString(font, label(hex), x, y + 46 + i * 9, withAlpha(FAINT, boot), false);
        }
    }

    private static void lock(GuiGraphics g, Font font, int w, float boot, LivingEntity target, double damage, boolean lethal, float time) {
        int pw = 112, ph = 36;
        int x = w - pw - 10 + Math.round((1 - boot) * (pw + 12)), y = 10;
        panel(g, x, y, pw, ph);
        int color = lethal ? ((time % 6) < 3 ? RED : AMBER) : CYAN;
        g.drawString(font, label(lethal ? "TARGET // LETHAL" : "TARGET LOCK"), x + 5, y + 4, color, false);
        String name = target.getDisplayName().getString().toUpperCase(Locale.ROOT);
        g.drawString(font, label(name.length() > 20 ? name.substring(0, 20) : name), x + 5, y + 14, BRIGHT, false);
        int bx = x + 5, by = y + 26, bw = pw - 10;
        g.fill(bx, by, bx + bw, by + 4, 0x66102A36);
        float hp = Math.max(0, target.getHealth() / Math.max(1, target.getMaxHealth()));
        g.fill(bx, by, bx + Math.round(bw * hp), by + 4, color);
        float after = (float) Math.max(0, target.getHealth() - damage) / Math.max(1, target.getMaxHealth());
        if (after < hp) g.fill(bx + Math.round(bw * after), by, bx + Math.round(bw * hp), by + 4, 0xAAFFFFFF);
    }

    private static void hint(GuiGraphics g, Font font, Minecraft mc, int w, int h, boolean scoped) {
        String attack = mc.options.keyAttack.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
        String use = mc.options.keyUse.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
        Component text = label("HOLD " + attack + " CHARGE / RELEASE FIRE  -  HOLD " + use + (scoped ? " SCOPED" : " SCOPE"));
        g.drawString(font, text, w / 2 - font.width(text) / 2, h - 58, FAINT, false);
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + w, y + 1, EDGE);
        g.fill(x, y + h - 1, x + 12, y + h, EDGE);
        g.fill(x + w - 1, y, x + w, y + 8, EDGE);
    }

    /** The slim, even font reads as instrument lettering. */
    private static Component label(String text) {
        return Component.literal(text).withStyle(Style.EMPTY.withFont(Minecraft.UNIFORM_FONT));
    }

    // ------------------------------------------------------------------ Helioscope

    /**
     * Looking through the Helioscope: its square frame stands as a diamond before the eye (matching where GunView puts the
     * spyglass itself), with the world outside it in shade. Inside, the stored sunlight is a square bar running round the
     * glass, a little in from the gold; sun rays close in on the middle as the ray focuses.
     */
    private static void helio(GuiGraphics g, Minecraft mc, LocalPlayer player) {
        ItemStack stack = player.getUseItem();
        if (!(stack.getItem() instanceof HelioscopeItem)) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float cx = w / 2f, cy = h / 2f;
        float time = mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false);
        float frame = h / 2f * Gun.HELIO_REACH, glass = frame * Gun.HELIO_GLASS_HALF / Gun.HELIO_FRAME_HALF;
        float sun = (float) HelioscopeItem.sun(stack) / WeaponTuning.SUN_MAX;
        float focus = SolarRay.focus(player.getTicksUsingItem());
        boolean sunlit = SolarRay.sunlit(mc.level, player);

        begin();
        Matrix4f m = g.pose().last().pose();
        diamond(m, cx, cy, frame, Math.max(w, h) * 2f, 0, 1, 0xC0120A04);
        // The flare's plume curls out from under the frame, so it goes before it.
        float burn = GunView.helioBurn();
        if (burn > 0) plume(m, cx, cy, frame, h, burn, time);
        diamond(m, cx, cy, 0, glass, 0, 1, 0x16FFE0A0);
        diamond(m, cx, cy, glass, frame, 0, 1, 0xFFD8A640);
        diamond(m, cx, cy, frame - 1.5f, frame, 0, 1, 0xFFFFE292);
        diamond(m, cx, cy, glass, glass + 1.5f, 0, 1, 0xFF7A521A);
        float bar = glass - 4, width = 3;
        diamond(m, cx, cy, bar - width, bar, 0, 1, 0x60FFC84A);
        if (sun > 0) diamond(m, cx, cy, bar - width, bar, 0, sun, GOLD);
        for (int i = 0; i < 12; i++) { // sun rays, closing in as the ray focuses
            float a = i * 30 + time * 0.8f, d = 34 - 16 * focus;
            ring(m, cx, cy, d, d + 7, a - 3, a + 3, withAlpha(GOLD, 0.5f + 0.5f * focus), 2);
        }
        diamond(m, cx, cy, 8 - 4 * focus, 9.5f - 4 * focus, 0, 1, GOLD);
        // A flare: the star comes up in the middle of the glass as it charges, the glass whitens as it fires, and while
        // the ray burns its plume curls out round the frame on every side.
        float star = GunView.helioStar();
        if (star > 0) {
            float size = glass * 0.55f * star, half = size * 0.12f;
            for (int i = 0; i < 4; i++) {
                float angle = time * 0.06f + i * (float) Math.PI / 2, dx = (float) Math.cos(angle), dy = (float) Math.sin(angle);
                buffer.addVertex(m, cx - dy * half, cy + dx * half, 0).setColor(withAlpha(0xFFFFFFFF, Math.min(1, star)));
                buffer.addVertex(m, cx + dy * half, cy - dx * half, 0).setColor(withAlpha(0xFFFFFFFF, Math.min(1, star)));
                buffer.addVertex(m, cx + dx * size, cy + dy * size, 0).setColor(withAlpha(GOLD, 0));
                buffer.addVertex(m, cx + dx * size, cy + dy * size, 0).setColor(withAlpha(GOLD, 0));
            }
            ring(m, cx, cy, 0, size * 0.2f, 0, 360, withAlpha(0xFFFFF4D0, Math.min(1, star)), 16);
        }
        float fired = GunView.helioFireAge();
        if (fired < 0.3f) diamond(m, cx, cy, 0, glass, 0, 1, withAlpha(0xFFFFF0C8, 0.75f * (1 - fired / 0.3f)));
        if (burn > 0) diamond(m, cx, cy, 0, glass, 0, 1, withAlpha(0xFFFFE8B0, 0.22f * burn));
        end();

        Font font = mc.font;
        Component reserve = label(String.format(Locale.ROOT, "SOLAR RESERVE %03d%%", Math.round(sun * 100)));
        g.drawString(font, reserve, w / 2 - font.width(reserve) / 2, (int) (cy + glass * 0.5f), GOLD, false);
        Component state = label(sunlit ? "SUNLIT // FULL FLUX" : "STORED LIGHT ONLY");
        g.drawString(font, state, w / 2 - font.width(state) / 2, (int) (cy + glass * 0.5f) - 10, sunlit ? GOLD : GOLD_DIM, false);
    }

    /** A point on a diamond of half-diagonal {@code r}, {@code f} of the way round it clockwise from its top corner. */
    private static float[] onDiamond(float r, float f) {
        int edge = Math.min(3, (int) (f * 4));
        float t = f * 4 - edge;
        float[][] corner = {{0, -r}, {r, 0}, {0, r}, {-r, 0}};
        float[] from = corner[edge], to = corner[(edge + 1) % 4];
        return new float[]{from[0] + (to[0] - from[0]) * t, from[1] + (to[1] - from[1]) * t};
    }

    /** The band between two diamonds round (cx, cy), from {@code from} to {@code to} of the way round (0 to 1). */
    /**
     * The flare's plume as seen through the glass: flames licking out from every side of the frame and curling away,
     * white-gold at the frame, orange to nothing at their tips. {@code frame} is the frame's outer size and {@code h}
     * the screen's height.
     */
    private static void plume(Matrix4f m, float cx, float cy, float frame, float h, float burn, float time) {
        int streams = 14, segs = 12;
        for (int i = 0; i < streams; i++) {
            // Uneven tongues: each its own length, lean and flicker.
            float jitter = (float) (Math.sin(i * 12.9898) * 43758.5453 % 1 + 1) % 1;
            float theta = (float) (Math.PI * 2 * (i + 0.5 * jitter) / streams);
            float cos = (float) Math.cos(theta), sin = (float) Math.sin(theta);
            float base = frame / (Math.abs(cos) + Math.abs(sin));
            float wobble = 0.75f + 0.25f * (float) Math.sin(time * (0.8f + 0.05f * i) + i * 1.7f);
            float flick = 0.5f + 0.5f * (float) Math.sin(time * (1.3f + 0.4f * jitter) + i * 2.7f);
            float length = h * (0.2f + 0.25f * jitter + 0.1f * flick) * burn, swirl = (0.3f + 0.3f * jitter) * wobble;
            float px = 0, py = 0, pw = 0;
            int pc = 0;
            for (int k = 0; k <= segs; k++) {
                float s = k / (float) segs;
                float a = theta + swirl * s * s, r = base - 6 + length * s;
                float x = cx + (float) Math.cos(a) * r, y = cy + (float) Math.sin(a) * r;
                float width = (16 + 14 * jitter) * (1 - s) * (float) Math.sqrt(Math.min(1, s * 3 + 0.35f)) * (0.6f + 0.4f * wobble) + 0.5f;
                float alpha = 0.85f * burn * (1 - s * s) * (0.6f + 0.4f * (float) Math.sin(s * 9 - time * 1.5f + i * 1.3f));
                int color = withAlpha(s < 0.15f ? 0xFFFFE6A0 : s < 0.45f ? 0xFFFFA238 : s < 0.75f ? 0xFFFF6A18 : 0xFFD8300C, alpha);
                // Square across the flame's way.
                float nx = -(float) Math.sin(a), ny = (float) Math.cos(a);
                if (k > 0) {
                    float pnx = -(float) Math.sin(theta + swirl * (s - 1f / segs) * (s - 1f / segs)), pny = (float) Math.cos(theta + swirl * (s - 1f / segs) * (s - 1f / segs));
                    buffer.addVertex(m, px - pnx * pw, py - pny * pw, 0).setColor(pc);
                    buffer.addVertex(m, px + pnx * pw, py + pny * pw, 0).setColor(pc);
                    buffer.addVertex(m, x + nx * width, y + ny * width, 0).setColor(color);
                    buffer.addVertex(m, x - nx * width, y - ny * width, 0).setColor(color);
                }
                px = x; py = y; pw = width; pc = color;
            }
        }
    }

    private static void diamond(Matrix4f m, float cx, float cy, float inner, float outer, float from, float to, int color) {
        float a = from;
        while (a < to - 1e-4f) {
            float b = Math.min(to, (float) Math.floor(a * 4 + 1e-4f) / 4 + 0.25f);
            float[] i0 = onDiamond(inner, a), o0 = onDiamond(outer, a), o1 = onDiamond(outer, b), i1 = onDiamond(inner, b);
            buffer.addVertex(m, cx + i0[0], cy + i0[1], 0).setColor(color);
            buffer.addVertex(m, cx + i1[0], cy + i1[1], 0).setColor(color);
            buffer.addVertex(m, cx + o1[0], cy + o1[1], 0).setColor(color);
            buffer.addVertex(m, cx + o0[0], cy + o0[1], 0).setColor(color);
            a = b;
        }
    }

    // ------------------------------------------------------------------ Event Horizon

    /** The sight: brackets close on what the seeker is working on, and a lock is marked in red wherever it is. */
    private static void horizon(GuiGraphics g, Minecraft mc, LocalPlayer player, HorizonLockPayload seeker, float partial) {
        int w = g.guiWidth(), h = g.guiHeight();
        float cx = w / 2f, cy = h / 2f, radius = h * 0.46f;
        boolean seeking = seeker.progress() > 0 && seeker.progress() < 1;
        float[] seek = seeking ? mark(mc, seeker.seekId(), seeker.seekPos(), partial) : null;
        float[] locked = seeker.locked() ? mark(mc, seeker.lockId(), seeker.lockPos(), partial) : null;
        float time = mc.level.getGameTime() + partial;

        begin();
        Matrix4f m = g.pose().last().pose();
        ring(m, cx, cy, radius, Math.max(w, h) * 1.2f, 0, 360, 0xF4060210, 72);
        ring(m, cx, cy, 0, radius, 0, 360, 0x121A0A30, 48);
        ring(m, cx, cy, radius - 3, radius, 0, 360, VIOLET_DIM, 72);
        rect(m, cx - radius + 8, cy - 0.5f, cx - 14, cy + 0.5f, VIOLET_DIM);
        rect(m, cx + 14, cy - 0.5f, cx + radius - 8, cy + 0.5f, VIOLET_DIM);
        rect(m, cx - 0.5f, cy - radius + 8, cx + 0.5f, cy - 14, VIOLET_DIM);
        rect(m, cx - 0.5f, cy + 14, cx + 0.5f, cy + radius - 8, VIOLET_DIM);
        rect(m, cx - 1, cy - 1, cx + 1, cy + 1, WHITE);
        if (seek != null) brackets(m, seek[0] * w, seek[1] * h, 34 - 20 * seeker.progress(), VIOLET);
        if (locked != null) {
            float pulse = 13 + (float) Math.sin(time * 1.2f) * 1.5f;
            brackets(m, locked[0] * w, locked[1] * h, pulse, RED);
            ring(m, locked[0] * w, locked[1] * h, pulse * 0.35f, pulse * 0.35f + 1, 0, 360, RED, 16);
        }
        end();

        Font font = mc.font;
        String state = seeker.locked() ? "LOCKED" : seeking ? String.format(Locale.ROOT, "TRACKING %03d%%", Math.round(seeker.progress() * 100)) : "NO TARGET";
        Component top = label(state);
        g.drawString(font, top, w / 2 - font.width(top) / 2, (int) (cy - radius + 14), seeker.locked() ? RED : seeking ? VIOLET : VIOLET_DIM, false);
        Component order = label(seeker.locked() ? "RELEASE: FIRE AND FORGET" : "RELEASE: FIRE, STEER WITH YOUR AIM");
        g.drawString(font, order, w / 2 - font.width(order) / 2, (int) (cy + radius - 24), VIOLET_DIM, false);
    }

    /** Where a seeker's target is on the screen right now; null if it is behind you or no longer here. */
    private static float[] mark(Minecraft mc, int id, Vector3f pos, float partial) {
        if (id < 0) return GemFxRenderer.toScreen(new Vec3(pos));
        Entity entity = mc.level.getEntity(id);
        return entity == null ? null : GemFxRenderer.toScreen(entity.getPosition(partial).add(0, entity.getBbHeight() / 2, 0));
    }

    private static void brackets(Matrix4f m, float x, float y, float size, int color) {
        float arm = size * 0.4f, t = 1;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                float ox = x + sx * size, oy = y + sy * size;
                rect(m, Math.min(ox, ox - sx * arm), oy - t / 2, Math.max(ox, ox - sx * arm), oy + t / 2, color);
                rect(m, ox - t / 2, Math.min(oy, oy - sy * arm), ox + t / 2, Math.max(oy, oy - sy * arm), color);
            }
        }
    }

    // ------------------------------------------------------------------ drawing

    private static BufferBuilder buffer;

    private static void begin() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void end() {
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    private static void rect(Matrix4f m, float x0, float y0, float x1, float y1, int color) {
        buffer.addVertex(m, x0, y1, 0).setColor(color);
        buffer.addVertex(m, x1, y1, 0).setColor(color);
        buffer.addVertex(m, x1, y0, 0).setColor(color);
        buffer.addVertex(m, x0, y0, 0).setColor(color);
    }

    /** An annulus sector; angles in degrees, clockwise from the right, in screen coordinates. */
    private static void ring(Matrix4f m, float cx, float cy, float inner, float outer, float from, float to, int color, int segments) {
        for (int i = 0; i < segments; i++) {
            float a0 = (float) Math.toRadians(from + (to - from) * i / segments), a1 = (float) Math.toRadians(from + (to - from) * (i + 1) / segments);
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            buffer.addVertex(m, cx + c0 * inner, cy + s0 * inner, 0).setColor(color);
            buffer.addVertex(m, cx + c1 * inner, cy + s1 * inner, 0).setColor(color);
            buffer.addVertex(m, cx + c1 * outer, cy + s1 * outer, 0).setColor(color);
            buffer.addVertex(m, cx + c0 * outer, cy + s0 * outer, 0).setColor(color);
        }
    }

    /** A small V pointing at the center of the reticle. */
    private static void chevron(Matrix4f m, float x, float y, float angle, float size, int color) {
        float dx = (float) Math.cos(angle), dy = (float) Math.sin(angle);
        float sx = -dy, sy = dx, t = 0.75f;
        for (int side = -1; side <= 1; side += 2) {
            float ex = x + (dx + sx * side) * size, ey = y + (dy + sy * side) * size;
            buffer.addVertex(m, x - sx * t * side, y - sy * t * side, 0).setColor(color);
            buffer.addVertex(m, ex - sx * t * side, ey - sy * t * side, 0).setColor(color);
            buffer.addVertex(m, ex + sx * t * side, ey + sy * t * side, 0).setColor(color);
            buffer.addVertex(m, x + sx * t * side, y + sy * t * side, 0).setColor(color);
        }
    }

    private static int withAlpha(int color, float alpha) {
        int a = Math.round((color >>> 24) * Math.max(0, Math.min(1, alpha)));
        return a << 24 | color & 0xFFFFFF;
    }
}
