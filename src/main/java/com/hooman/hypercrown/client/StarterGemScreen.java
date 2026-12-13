package com.hooman.hypercrown.client;

import com.hooman.hypercrown.client.fx.GemPalette;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.network.StarterGemChoicePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Awakening your first gem. The gems are cards on the left; the one selected sways slowly from side to side in the
 * middle, a real 3D gem that spins round once when you switch to it, and its moves slide in on the right one after
 * another. Its own music plays ({@link StarterMusic}). Behind it all, a
 * backdrop in the gem's colour: a glow, slow rays and drifting sparks, each layer shifting a little with the mouse. Touching the gem awakens yours: the server picks it (at random, or the one selected if the
 * server lets players pick) and the screen reveals it, spinning through the gems until it lands on yours. The gem is
 * given by the server the moment it is picked, so closing the screen mid-reveal loses nothing. Closing it before
 * awakening leaves the choice open: /startergem brings it back.
 */
public final class StarterGemScreen extends FittedScreen {
    private enum Phase { BROWSE, SUMMON, SPIN, REVEAL, REFUSED }

    /** How long one sway of the gem takes, there and back, while browsing; how far it turns each way; the switch spin. */
    static final float SWAY_SECONDS = 6f, SWAY_DEGREES = 30f, SWITCH_SPIN_TICKS = 14f;
    private static final int SPARKS = 46;
    private static final int SUMMON_TICKS = 12, MIN_SPIN_TICKS = 18, FLASH_TICKS = 10, WAVE_TICKS = 22, SPARK_TICKS = 34;

    private final List<CatastropheGem> offered;
    private final boolean pick;
    private int selected;
    private Phase phase = Phase.BROWSE;
    private int ticks, phaseStart, landedAt = -1;
    private int result = -2; // -2: not known yet; -1: refused
    private int spinIndex;
    private double nextSwitch;
    private final List<Double> schedule = new ArrayList<>();
    private double scroll;
    /** How far the description could scroll when last drawn: scrolling stops dead there (never past and back). */
    private double scrollMax;
    private int contentHeight;
    private float[] sparks;

    // Animation state, eased toward its target each frame (in ticks of time, so it settles the same at any frame rate).
    private float lastTime = -1, markerY = Float.NaN, parallaxX, parallaxY;
    private float[] hover, slide;
    private float selectedAt;
    private float tintR = -1, tintG, tintB;
    private final float[] drift = new float[SPARKS * 4];

    // Layout: everything sits on a centred stage, so a large window doesn't spread it thin.
    private int stageX, stageY, stageW, stageH;
    private int listX, listY, listW, rowH, infoX, infoY, infoW, infoH, altarX, altarY, altarW, altarH;
    private final List<Runnable> clicks = new ArrayList<>();
    private final List<int[]> clickAreas = new ArrayList<>();

    private StarterGemScreen(List<CatastropheGem> offered, boolean pick) {
        super(Component.translatable("screen.hypercrown.starter.title"));
        this.offered = offered;
        this.pick = pick;
        this.hover = new float[offered.size()];
        this.slide = new float[offered.size()];
        RandomSource random = RandomSource.create(7_303);
        for (int i = 0; i < SPARKS; i++) {
            drift[i * 4] = random.nextFloat();            // x, as a share of the width
            drift[i * 4 + 1] = random.nextFloat();        // y, as a share of the height
            drift[i * 4 + 2] = 0.25f + random.nextFloat(); // depth: nearer sparks are larger, faster and shift more
            drift[i * 4 + 3] = random.nextFloat() * 6.28f; // phase of its sway
        }
    }

    /** Selects a gem (the description slides in again). */
    private void select(int index) {
        index = Mth.clamp(index, 0, offered.size() - 1);
        if (index == selected) return;
        selected = index;
        scroll = 0;
        selectedAt = ticks;
        sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.4f, 0.25f);
    }

    public static void open(List<Integer> gems, boolean pick) {
        List<CatastropheGem> offered = gems.stream().filter(i -> i >= 0 && i < CatastropheGem.values().length)
                .map(i -> CatastropheGem.values()[i]).toList();
        if (!offered.isEmpty()) Minecraft.getInstance().setScreen(new StarterGemScreen(offered, pick));
    }

    /** The server's answer: which gem the player received, or -1 for none. */
    public static void result(int gem) {
        if (Minecraft.getInstance().screen instanceof StarterGemScreen screen) screen.onResult(gem);
    }

    @Override protected int minWidth() { return 380; }
    @Override protected int minHeight() { return 240; }

    @Override
    protected void layout() {
        StarterMusic.start();
        stageW = Math.min(width - 16, 660);
        stageH = Math.min(height - 8, 380);
        stageX = (width - stageW) / 2;
        stageY = (height - stageH) / 2;
        int top = stageY + 34, bottom = stageY + stageH - 22;
        listX = stageX;
        listW = Mth.clamp(stageW * 26 / 100, 108, 160);
        rowH = Mth.clamp((bottom - top) / Math.max(1, offered.size()), 16, 26);
        listY = top;
        boolean threeColumns = stageW >= 460;
        if (threeColumns) {
            // The list on the left, the gem in the middle, its details on the right.
            infoW = Mth.clamp(stageW * 36 / 100, 150, 250);
            infoX = stageX + stageW - infoW;
            infoY = top;
            infoH = bottom - top;
            altarX = listX + listW + 10;
            altarW = infoX - 14 - altarX;
            altarY = top;
            altarH = bottom - top;
        } else {
            infoX = listX + listW + 12;
            infoW = stageX + stageW - infoX;
            altarX = infoX;
            altarW = infoW;
            altarY = top;
            altarH = Math.min(96, (bottom - top) / 2);
            infoY = altarY + altarH + 6;
            infoH = bottom - infoY;
        }
    }

    private CatastropheGem shown() {
        if (phase == Phase.BROWSE) return offered.get(selected);
        if (phase == Phase.REVEAL && result >= 0) return CatastropheGem.values()[result];
        return offered.get(Math.floorMod(spinIndex, offered.size()));
    }

    // ------------------------------------------------------------------ time

    @Override
    public void tick() {
        ticks++;
        if (phase == Phase.SUMMON && ticks - phaseStart >= SUMMON_TICKS) { phase = Phase.SPIN; phaseStart = ticks; nextSwitch = ticks; }
        if (phase == Phase.SPIN) spin();
    }

    private void spin() {
        if (result == -1) { phase = Phase.REFUSED; return; }
        // Until the answer is in and the wheel has spun a while, it spins fast; then it slows down to land on the gem.
        if (schedule.isEmpty() && result >= 0 && ticks - phaseStart >= MIN_SPIN_TICKS) plan();
        while (ticks >= nextSwitch) {
            if (!schedule.isEmpty()) {
                spinIndex++;
                nextSwitch = schedule.remove(0);
                float progress = 1 - schedule.size() / 16f;
                sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f + Mth.clamp(progress, 0, 1) * 0.9f, 0.5f);
                if (schedule.isEmpty()) land();
            } else if (result < 0 || ticks - phaseStart < MIN_SPIN_TICKS) {
                spinIndex++;
                nextSwitch += 2;
                sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.6f, 0.35f);
            } else break;
        }
        if (ticks - phaseStart > 200 && result == -2) { result = -1; phase = Phase.REFUSED; } // no answer from the server
    }

    /** The switches left before the wheel lands on the gem received, slowing as it goes. */
    private void plan() {
        int target = offered.indexOf(CatastropheGem.values()[result]);
        if (target < 0) target = 0;
        int n = offered.size();
        int steps = 12 + Math.floorMod(target - Math.floorMod(spinIndex, n) - 12, n);
        double at = ticks;
        for (int i = 0; i < steps; i++) {
            double t = steps == 1 ? 1 : i / (double) (steps - 1);
            at += 2 + 9 * t * t;
            schedule.add(at);
        }
        nextSwitch = schedule.remove(0);
    }

    private void land() {
        phase = Phase.REVEAL;
        landedAt = ticks;
        RandomSource random = RandomSource.create(ticks * 31L + result);
        sparks = new float[48 * 3];
        for (int i = 0; i < 48; i++) {
            sparks[i * 3] = (float) (random.nextDouble() * Math.PI * 2);
            sparks[i * 3 + 1] = 1.2f + random.nextFloat() * 3.2f;
            sparks[i * 3 + 2] = 1 + random.nextFloat() * 1.5f;
        }
        sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.8f);
        sound(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.7f, 1f);
    }

    private void onResult(int gem) {
        result = gem;
        if (gem < 0 && phase == Phase.BROWSE) phase = Phase.REFUSED;
    }

    private void awaken() {
        if (phase != Phase.BROWSE) return;
        phase = Phase.SUMMON;
        phaseStart = ticks;
        spinIndex = selected;
        sound(SoundEvents.BEACON_ACTIVATE, 1.4f, 0.8f);
        PacketDistributor.sendToServer(new StarterGemChoicePayload(pick ? offered.get(selected).ordinal() : -1));
    }

    private static void sound(net.minecraft.sounds.SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void renderFitted(GuiGraphics g, int mouseX, int mouseY, float partial) {
        clicks.clear();
        clickAreas.clear();
        float time = ticks + partial;
        float dt = lastTime < 0 ? 100 : Mth.clamp(time - lastTime, 0, 100);
        lastTime = time;
        animate(dt, mouseX, mouseY);
        backdrop(g, time);
        boolean browsing = phase == Phase.BROWSE;
        g.drawCenteredString(font, title, width / 2, stageY + 9, 0xFFFFD47B);
        g.drawCenteredString(font, clip(Component.translatable(pick ? "screen.hypercrown.starter.hint_pick" : "screen.hypercrown.starter.hint"), stageW),
                width / 2, stageY + 21, 0xFF9AA3BC);
        list(g, mouseX, mouseY, browsing);
        info(g);
        if (browsing) later(g, mouseX, mouseY);

        // The cutscene darkens everything else and brings the gem to the middle.
        float summon = phase == Phase.BROWSE ? 0 : Mth.clamp((time - phaseStartFor(Phase.SUMMON)) / SUMMON_TICKS, 0, 1);
        float ease = 1 - (1 - summon) * (1 - summon) * (1 - summon);
        // Above the list's item icons, which draw at a raised depth.
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        if (summon > 0) g.fill(0, 0, width, height, GuiShapes.fade(0xF2030409, ease));
        float cx0 = altarX + altarW / 2f, cy0 = altarY + altarH / 2f - 6;
        float r0 = Math.max(18, Math.min(altarW, altarH) / 2f - 14);
        float r1 = Math.min(width, height) * 0.3f;
        float cx = Mth.lerp(ease, cx0, width / 2f), cy = Mth.lerp(ease, cy0, height / 2f - (phase == Phase.REVEAL ? 26 : 0) * ease);
        float r = Mth.lerp(ease, r0, r1);
        altar(g, cx, cy, r, time, mouseX, mouseY, browsing);
        if (phase == Phase.REVEAL) reveal(g, cx, cy, r, time, mouseX, mouseY);
        if (phase == Phase.REFUSED) refused(g, mouseX, mouseY);
        g.pose().popPose();
    }

    private int summonStart = -1;

    private float phaseStartFor(Phase which) {
        if (summonStart < 0 && phase != Phase.BROWSE) summonStart = phaseStart;
        return summonStart;
    }

    /** How far toward a target to move in {@code dt} ticks, at {@code rate} per tick (frame-rate independent). */
    private static float ease(float dt, float rate) {
        return 1 - (float) Math.exp(-dt * rate);
    }

    private void animate(float dt, int mouseX, int mouseY) {
        // The tint follows the gem shown.
        int target = GemPalette.argb(shown(), 255);
        float tr = (target >> 16 & 255) / 255f, tg = (target >> 8 & 255) / 255f, tb = (target & 255) / 255f;
        float k = tintR < 0 ? 1 : ease(dt, phase == Phase.SPIN ? 0.6f : 0.18f);
        if (tintR < 0) tintR = tr;
        tintR += (tr - tintR) * k;
        tintG += (tg - tintG) * k;
        tintB += (tb - tintB) * k;
        // The mouse's pull on the layers: -1 to 1 across the screen.
        float px = width == 0 ? 0 : mouseX / (float) width * 2 - 1, py = height == 0 ? 0 : mouseY / (float) height * 2 - 1;
        float m = ease(dt, 0.12f);
        parallaxX += (Mth.clamp(px, -1, 1) - parallaxX) * m;
        parallaxY += (Mth.clamp(py, -1, 1) - parallaxY) * m;
        // The cards: hover glow, and the selected one sliding out; the marker gliding to it.
        float c = ease(dt, 0.35f);
        boolean browsing = phase == Phase.BROWSE;
        for (int i = 0; i < offered.size(); i++) {
            int y = listY + i * rowH;
            boolean over = browsing && mouseX >= listX && mouseX < listX + listW && mouseY >= y && mouseY < y + rowH;
            hover[i] += ((over ? 1 : 0) - hover[i]) * c;
            slide[i] += ((i == selected ? 1 : 0) - slide[i]) * c;
        }
        float to = listY + selected * rowH;
        markerY = Float.isNaN(markerY) ? to : markerY + (to - markerY) * ease(dt, 0.3f);
    }

    private int tint(float alpha) {
        return ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | ((int) (tintR * 255) << 16) | ((int) (tintG * 255) << 8) | (int) (tintB * 255);
    }

    private int tintLight(float amount, float alpha) {
        float r = tintR + (1 - tintR) * amount, gr = tintG + (1 - tintG) * amount, b = tintB + (1 - tintB) * amount;
        return ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | ((int) (r * 255) << 16) | ((int) (gr * 255) << 8) | (int) (b * 255);
    }

    /**
     * The backdrop, back to front: a deep gradient tinted by the gem, stars, a wide glow and slow rays behind the gem,
     * and sparks drifting up. Each layer shifts with the mouse, the nearer ones more.
     */
    private void backdrop(GuiGraphics g, float time) {
        g.fillGradient(0, 0, width, height, 0xFF05060E, blend(0xFF05060E, tint(1), 0.16f));
        float gx = altarX + altarW / 2f, gy = altarY + altarH / 2f - 6;
        // Stars: the farthest layer.
        RandomSource random = RandomSource.create(1983);
        for (int i = 0; i < 90; i++) {
            float depth = 0.3f + random.nextFloat() * 0.7f;
            float x = random.nextInt(Math.max(1, width)) - parallaxX * 6 * depth, y = random.nextInt(Math.max(1, height)) - parallaxY * 4 * depth;
            float twinkle = 0.35f + 0.65f * (0.5f + 0.5f * Mth.sin(time * 0.07f + i * 1.7f));
            g.fill((int) x, (int) y, (int) x + 1, (int) y + 1, GuiShapes.fade(0xFFBFD4FF, twinkle * 0.55f * depth));
        }
        // The glow and rays: a middle layer, centred behind the gem.
        float cx = gx - parallaxX * 10, cy = gy - parallaxY * 7;
        float reach = Math.max(width, height) * 0.75f;
        GuiShapes.glow(g, cx, cy, reach * 0.6f, tint(0.22f), tint(0));
        GuiShapes.glow(g, cx, cy, reach * 0.28f, tintLight(0.2f, 0.18f), tint(0));
        GuiShapes.rays(g, cx, cy, reach * 0.06f, reach, 14, time * 0.0035, 0.045, tintLight(0.3f, 0.09f), tint(0));
        GuiShapes.rays(g, cx, cy, reach * 0.04f, reach * 0.7f, 9, -time * 0.0022 + 0.4, 0.03, tintLight(0.5f, 0.06f), tint(0));
        // Sparks: the nearest layer, drifting up and swaying, in the gem's colour.
        for (int i = 0; i < SPARKS; i++) {
            float depth = drift[i * 4 + 2], phase = drift[i * 4 + 3];
            float rise = time * 0.0016f * depth;
            float y = ((drift[i * 4 + 1] - rise) % 1 + 1) % 1 * (height + 20) - 10 - parallaxY * 16 * depth;
            float x = drift[i * 4] * width + Mth.sin(time * 0.03f * depth + phase) * 8 * depth - parallaxX * 22 * depth;
            float size = 0.8f + depth * 1.4f;
            float life = Mth.clamp(Math.min(y / 40f, (height - y) / 60f), 0, 1);
            float flicker = 0.6f + 0.4f * Mth.sin(time * 0.15f + phase * 3);
            int color = i % 4 == 0 ? tintLight(0.75f, 0.8f * life * flicker) : tintLight(0.35f, 0.65f * life * flicker * depth);
            g.fill((int) x, (int) y, (int) (x + size), (int) (y + size), color);
            if (depth > 0.9f) GuiShapes.glow(g, x + size / 2, y + size / 2, size * 3, tint(0.18f * life), tint(0));
        }
        // A vignette pulls the eye to the middle.
        g.fillGradient(0, 0, width, height / 5, 0x99000000, 0x00000000);
        g.fillGradient(0, height - height / 5, width, height, 0x00000000, 0x99000000);
    }

    private static int blend(int from, int to, float amount) {
        int a = (int) Mth.lerp(amount, from >>> 24, to >>> 24), r = (int) Mth.lerp(amount, from >> 16 & 255, to >> 16 & 255);
        int gr = (int) Mth.lerp(amount, from >> 8 & 255, to >> 8 & 255), b = (int) Mth.lerp(amount, from & 255, to & 255);
        return a << 24 | r << 16 | gr << 8 | b;
    }

    /** The gems as cards: a glow when hovered, the selected one slid out with a marker that glides between them. */
    private void list(GuiGraphics g, int mouseX, int mouseY, boolean interactive) {
        int cardH = rowH - 3;
        // The marker behind the selected card, gliding to it.
        int color0 = GemPalette.argb(offered.get(selected), 255);
        int my = Math.round(markerY);
        g.fill(listX - 3, my, listX - 1, my + cardH, color0);
        for (int i = 0; i < offered.size(); i++) {
            CatastropheGem gem = offered.get(i);
            int y = listY + i * rowH;
            float h = hover[i], s = slide[i];
            int x = listX + Math.round(s * 7 + h * 2), w = listW - 7;
            int color = GemPalette.argb(gem, 255), light = GemPalette.light(gem, 0.45, 255);
            // The card, its glow and its edge.
            if (h > 0.01f || s > 0.01f) GuiShapes.glow(g, x + w / 2f, y + cardH / 2f, w * 0.62f, GuiShapes.fade(color, 0.16f * h + 0.14f * s), GuiShapes.fade(color, 0));
            g.fill(x, y, x + w, y + cardH, blend(0xC00C1022, GuiShapes.fade(color, 0.75f), 0.18f * s + 0.1f * h));
            GuiShapes.bar(g, x, y, x + w * (0.35f + 0.65f * s), y + cardH, GuiShapes.fade(color, 0.32f * s + 0.12f * h), GuiShapes.fade(color, 0));
            int edge = GuiShapes.fade(light, 0.18f + 0.35f * h + 0.5f * s);
            // Each edge drawn once, the sides between the top and bottom, so the corners don't double up.
            g.fill(x, y, x + w, y + 1, edge);
            g.fill(x, y + cardH - 1, x + w, y + cardH, GuiShapes.fade(edge, 0.5f));
            g.fill(x, y + 1, x + 1, y + cardH - 1, edge);
            g.fill(x + w - 1, y + 1, x + w, y + cardH - 1, GuiShapes.fade(edge, 0.5f));
            float iconScale = (cardH - 3) / 16f * (1 + 0.08f * h);
            g.pose().pushPose();
            g.pose().translate(x + 3, y + 1.5f - 0.6f * h, 0);
            g.pose().scale(iconScale, iconScale, 1);
            g.renderItem(gem.stack(), 0, 0);
            g.pose().popPose();
            Component name = Component.translatable("item.hypercrown." + gem.id());
            int text = blend(0xFFB4BBCF, 0xFFFFFFFF, Math.max(s, h));
            g.drawString(font, clip(name, w - cardH - 8), x + cardH + 4, y + (cardH - 8) / 2, text, false);
            int index = i;
            if (interactive) click(listX, y, listX + listW, y + rowH, () -> select(index));
        }
    }

    private void info(GuiGraphics g) {
        CatastropheGem gem = phase == Phase.BROWSE ? offered.get(selected) : shown();
        g.fill(infoX - 4, infoY - 2, infoX + infoW + 4, infoY + infoH + 2, 0x990A0D1C);
        g.fill(infoX - 4, infoY - 2, infoX + infoW + 4, infoY - 1, tint(0.5f));
        int color = GemPalette.light(gem, 0.35, 255);
        float titleIn = phase == Phase.BROWSE ? Mth.clamp((lastTime - selectedAt) / 5f, 0, 1) : 1;
        g.drawString(font, clip(Component.translatable("item.hypercrown." + gem.id()), infoW), infoX + Math.round((1 - titleIn) * 8), infoY + 3,
                GuiShapes.fade(color, Math.max(0.02f, titleIn)), false);
        int top = infoY + 16, bottom = infoY + infoH;
        g.fill(infoX, top - 3, infoX + Math.round(infoW * titleIn), top - 2, GuiShapes.fade(color, 0.5f));
        List<Object[]> parts = List.of(
                new Object[]{Component.translatable("screen.hypercrown.starter.passive", Component.translatable("passive.hypercrown.gem." + gem.id())), 0xFF9BE7C2,
                        CatastropheGemItem.passiveDescription(gem)},
                new Object[]{Component.translatable("screen.hypercrown.starter.ability", Component.translatable("ability.hypercrown.gem." + gem.id()),
                        ClientSetup.MOVE_KEYS.get(ClientSetup.GEM_ABILITY_SLOT).getTranslatedKeyMessage()), 0xFFF0A765, CatastropheGemItem.abilityDescription(gem)},
                new Object[]{Component.translatable("screen.hypercrown.starter.ultimate_named", Component.translatable("ultimate.hypercrown.gem." + gem.id()),
                        ClientSetup.MOVE_KEYS.get(ClientSetup.GEM_ULTIMATE_SLOT).getTranslatedKeyMessage()), 0xFFC9A5FF, CatastropheGemItem.description(gem)});
        int y = top - (int) scroll;
        contentHeight = 0;
        scissor(g, infoX - 2, top, infoX + infoW + 2, bottom);
        float since = phase == Phase.BROWSE ? lastTime - selectedAt : 100;
        for (int k = 0; k < parts.size(); k++) {
            Object[] part = parts.get(k);
            // Each move slides in after the one before it.
            float in = Mth.clamp((since - 2 - k * 3.5f) / 7f, 0, 1);
            float e = 1 - (1 - in) * (1 - in) * (1 - in);
            int dx = Math.round((1 - e) * 14);
            float alpha = Math.max(0.02f, e);
            int head = GuiShapes.fade((int) part[1], alpha);
            if (y + 10 > top - 12 && y < bottom) {
                g.fill(infoX + dx, y + 9, infoX + dx + Math.round(font.width((Component) part[0]) * e), y + 10, GuiShapes.fade((int) part[1], 0.35f * alpha));
                g.drawString(font, clip((Component) part[0], infoW), infoX + dx, y, head, false);
            }
            y += 13;
            contentHeight += 13;
            for (FormattedCharSequence line : font.split((Component) part[2], infoW)) {
                if (y + 10 > top - 12 && y < bottom) g.drawString(font, line, infoX + dx, y, GuiShapes.fade(0xFFDCE1EE, alpha), false);
                y += 10;
                contentHeight += 10;
            }
            y += 6;
            contentHeight += 6;
        }
        Component more = Component.translatable("screen.hypercrown.starter.more", ClientSetup.MANUAL_PAGE.getTranslatedKeyMessage());
        for (FormattedCharSequence line : font.split(more, infoW)) {
            if (y + 10 > top - 12 && y < bottom) g.drawString(font, line, infoX, y, 0xFF7D8499, false);
            y += 10;
            contentHeight += 10;
        }
        g.disableScissor();
        scrollMax = Math.max(0, contentHeight - (bottom - top));
        scroll = Mth.clamp(scroll, 0, scrollMax);
        if (contentHeight > bottom - top) {
            int track = bottom - top, thumb = Math.max(10, track * track / contentHeight);
            int thumbY = top + (int) ((track - thumb) * scroll / (contentHeight - track));
            g.fill(infoX + infoW + 2, top, infoX + infoW + 3, bottom, 0xFF2A2640);
            g.fill(infoX + infoW + 2, thumbY, infoX + infoW + 3, thumbY + thumb, color);
        }
    }

    private void later(GuiGraphics g, int mouseX, int mouseY) {
        Component label = Component.translatable("screen.hypercrown.starter.later");
        int w = font.width(label) + 12, x = listX, y = stageY + stageH - 18;
        boolean over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 14;
        g.fill(x, y, x + w, y + 14, over ? 0xFF2C2A44 : 0xFF1A1A2C);
        g.drawString(font, label, x + 6, y + 3, over ? 0xFFFFFFFF : 0xFF9AA3BC, false);
        click(x, y, x + w, y + 14, this::onClose);
    }

    /** The turning gem: a soft glow, slow rays, a pulsing ring, orbiting sparks, and the gem itself, bobbing. */
    private void altar(GuiGraphics g, float cx, float cy, float r, float time, int mouseX, int mouseY, boolean interactive) {
        CatastropheGem gem = shown();
        int color = GemPalette.argb(gem, 255), light = GemPalette.light(gem, 0.6, 255);
        boolean over = interactive && (mouseX - cx) * (mouseX - cx) + (mouseY - cy) * (mouseY - cy) <= r * r;
        boolean spinning = phase == Phase.SUMMON || phase == Phase.SPIN;
        float energy = over ? 1.6f : spinning ? 1.5f : 1.25f;
        float pulse = 0.5f + 0.5f * Mth.sin(time * 0.12f);
        GuiShapes.glow(g, cx, cy, r * 1.15f, GuiShapes.fade(color, 0.5f * energy), GuiShapes.fade(color, 0));
        double turn = time * (spinning ? 0.09 : 0.012);
        GuiShapes.rays(g, cx, cy, r * 0.28f, r * (0.95f + 0.05f * pulse), 12, turn, 0.07, GuiShapes.fade(light, 0.45f * energy), GuiShapes.fade(color, 0));
        float ringR = r * (0.6f + 0.04f * pulse);
        GuiShapes.ring(g, cx, cy, ringR, ringR + Math.max(1.5f, r * 0.03f), GuiShapes.fade(light, 0.7f), GuiShapes.fade(light, 0));
        orbit(g, cx, cy, r, time, spinning, light, false);
        float scale = r * 0.95f / 16f * (over ? 1.08f : 1f) * (phase == Phase.REVEAL ? 1f + 0.15f * Math.max(0, 1 - (time - landedAt) / 8f) : 1f);
        float bob = Mth.sin(time * 0.08f) * r * 0.05f;
        // Browsing, it sways slowly from side to side, and spins round once when you switch to it; awakening, it spins
        // fast; landed on your gem, it spins twice more, slowing, and settles into the sway.
        float sway = Mth.sin(time * Mth.TWO_PI / (SWAY_SECONDS * 20f)) * SWAY_DEGREES;
        float degrees;
        if (spinning) degrees = time * 24f;
        else if (phase == Phase.REVEAL) degrees = sway + 720f * (1 - (float) Math.exp(-(time - landedAt) / 10f));
        else {
            float p = Mth.clamp((time - selectedAt) / SWITCH_SPIN_TICKS, 0, 1);
            degrees = sway + 360f * (1 - (1 - p) * (1 - p) * (1 - p));
        }
        GemModel.render(g, gem.stack(), cx, cy + bob, scale * 16, degrees, -parallaxY * 8, 50);
        orbit(g, cx, cy, r, time, spinning, light, true);
        if (interactive) {
            Component caption = Component.translatable(pick ? "screen.hypercrown.starter.touch_pick" : "screen.hypercrown.starter.touch");
            int alpha = over ? 0xFF : (int) (0x99 + 0x44 * pulse);
            g.drawCenteredString(font, caption, (int) cx, (int) (cy + r + 4), (alpha << 24) | (light & 0xFFFFFF));
            click((int) (cx - r), (int) (cy - r), (int) (cx + r), (int) (cy + r), this::awaken);
        } else if (spinning) {
            g.drawCenteredString(font, Component.translatable("screen.hypercrown.starter.awakening"), (int) cx, (int) (cy + r + 6), GuiShapes.fade(light, 0.6f + 0.4f * pulse));
        }
    }

    /**
     * The six squares circling the gem on a tilted ring: those on the far side (the top of the ellipse) are drawn
     * behind it, those on the near side (the bottom) in front of it, a little larger.
     */
    private void orbit(GuiGraphics g, float cx, float cy, float r, float time, boolean spinning, int light, boolean front) {
        g.pose().pushPose();
        if (front) g.pose().translate(0, 0, 260 + r * 2.5f); // past the 3D gem's depth
        for (int i = 0; i < 6; i++) {
            double a = time * (spinning ? 0.16 : 0.035) + i * Math.PI / 3;
            float depth = (float) Math.sin(a); // -1 far, 1 near
            if ((depth > 0) != front) continue;
            float sx = cx + (float) Math.cos(a) * r * 0.78f, sy = cy + depth * r * 0.78f * 0.55f;
            float size = Math.max(1, r * 0.035f * (1 + 0.3f * depth));
            g.fill((int) (sx - size), (int) (sy - size), (int) (sx + size), (int) (sy + size), GuiShapes.fade(light, 0.7f + 0.2f * depth));
        }
        g.pose().popPose();
    }

    private void reveal(GuiGraphics g, float cx, float cy, float r, float time, int mouseX, int mouseY) {
        CatastropheGem gem = shown();
        int color = GemPalette.argb(gem, 255), light = GemPalette.light(gem, 0.6, 255);
        float since = time - landedAt;
        // A shock wave, sparks, and a white flash the moment it lands.
        float wave = Mth.clamp(since / WAVE_TICKS, 0, 1);
        if (wave < 1) {
            float wr = r * (0.6f + wave * 2.6f);
            GuiShapes.ring(g, cx, cy, wr, wr + 4 + 10 * (1 - wave), GuiShapes.fade(light, 0.9f * (1 - wave)), GuiShapes.fade(color, 0));
        }
        if (sparks != null && since < SPARK_TICKS) {
            float life = since / SPARK_TICKS;
            for (int i = 0; i < sparks.length / 3; i++) {
                float a = sparks[i * 3], speed = sparks[i * 3 + 1], size = sparks[i * 3 + 2];
                float d = r * 0.4f + speed * since * 2.2f;
                float sx = cx + Mth.cos(a) * d, sy = cy + Mth.sin(a) * d;
                g.fill((int) sx, (int) sy, (int) (sx + size), (int) (sy + size), GuiShapes.fade(i % 3 == 0 ? 0xFFFFFFFF : light, 1 - life));
            }
        }
        float flash = 1 - Mth.clamp(since / FLASH_TICKS, 0, 1);
        if (flash > 0) g.fill(0, 0, width, height, GuiShapes.fade(0xFFFFFFFF, flash * 0.85f));

        float text = Mth.clamp((since - 6) / 10f, 0, 1);
        if (text <= 0) return;
        Component name = Component.translatable("item.hypercrown." + gem.id());
        int textY = (int) (cy + r + 8);
        g.pose().pushPose();
        g.pose().translate(width / 2f, textY, 100);
        g.pose().scale(2, 2, 1);
        g.drawCenteredString(font, name, 0, 0, GuiShapes.fade(GemPalette.light(gem, 0.35, 255), text));
        g.pose().popPose();
        g.drawCenteredString(font, Component.translatable("screen.hypercrown.starter.yours"), width / 2, textY + 20, GuiShapes.fade(0xFFDCE1EE, text));
        Component layers = Component.translatable("screen.hypercrown.starter.layers", Component.translatable("passive.hypercrown.gem." + gem.id()),
                Component.translatable("ability.hypercrown.gem." + gem.id()), Component.translatable("ultimate.hypercrown.gem." + gem.id()));
        g.drawCenteredString(font, clip(layers, width - 20), width / 2, textY + 32, GuiShapes.fade(0xFF9AA3BC, text));
        if (since < 18) return;
        int buttonY = Math.min(height - 22, textY + 46), w = 110;
        button(g, width / 2 - w - 4, buttonY, w, Component.translatable("screen.hypercrown.starter.claim"), mouseX, mouseY, this::onClose);
        button(g, width / 2 + 4, buttonY, w, Component.translatable("screen.hypercrown.starter.read"), mouseX, mouseY,
                () -> CrownManualScreen.openFor(gem.stack(), null));
    }

    private void refused(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(0, 0, width, height, 0xE0030409);
        g.drawCenteredString(font, Component.translatable("screen.hypercrown.starter.refused"), width / 2, height / 2 - 10, 0xFFFF8585);
        button(g, width / 2 - 55, height / 2 + 6, 110, Component.translatable("screen.hypercrown.starter.close"), mouseX, mouseY, this::onClose);
    }

    private void button(GuiGraphics g, int x, int y, int w, Component label, int mouseX, int mouseY, Runnable action) {
        boolean over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 16;
        g.fill(x, y, x + w, y + 16, over ? 0xFF3A3560 : 0xFF221F3A);
        g.fill(x, y + 15, x + w, y + 16, 0xFF8D6BBC);
        g.drawCenteredString(font, clip(label, w - 6), x + w / 2, y + 4, over ? 0xFFFFFFFF : 0xFFDCE1EE);
        click(x, y, x + w, y + 16, action);
    }

    private void click(int x0, int y0, int x1, int y1, Runnable action) {
        clickAreas.add(new int[]{x0, y0, x1, y1});
        clicks.add(action);
    }

    private FormattedCharSequence clip(Component text, int pixels) {
        if (font.width(text) <= pixels) return text.getVisualOrderText();
        var cut = font.substrByWidth(text, Math.max(0, pixels - font.width("…")));
        return net.minecraft.locale.Language.getInstance().getVisualOrder(net.minecraft.network.chat.FormattedText.composite(cut, Component.literal("…")));
    }

    // ------------------------------------------------------------------ input

    @Override
    protected boolean fittedMouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        for (int i = clickAreas.size() - 1; i >= 0; i--) {
            int[] area = clickAreas.get(i);
            if (mouseX >= area[0] && mouseX < area[2] && mouseY >= area[1] && mouseY < area[3]) {
                clicks.get(i).run();
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean fittedMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (phase == Phase.BROWSE && mouseX < listX + listW) select(selected - (int) Math.signum(scrollY));
        else scroll = Mth.clamp(scroll - scrollY * 20, 0, scrollMax);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (phase == Phase.BROWSE) {
            if (keyCode == 265) { select(selected - 1); return true; } // up
            if (keyCode == 264) { select(selected + 1); return true; } // down
            if (keyCode == 257 || keyCode == 32) { awaken(); return true; }                                      // enter, space
        }
        if (keyCode == 256 && (phase == Phase.SUMMON || phase == Phase.SPIN)) {
            // Escape skips the rest of the spin once the answer is in; until then the screen waits for it.
            if (result >= 0) { spinIndex = offered.indexOf(CatastropheGem.values()[result]); schedule.clear(); land(); }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        super.onClose();
        if (phase == Phase.BROWSE && minecraft != null && minecraft.player != null) {
            minecraft.player.displayClientMessage(com.hooman.hypercrown.gem.StarterGems.reminder(), false);
            if (minecraft.getConnection() != null) PacketDistributor.sendToServer(new StarterGemChoicePayload(StarterGemChoicePayload.CLOSED));
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------------ for the screenshot harness

    /** Runs the reveal without asking the server, landing on {@code gem}. Development use only. */
    public void previewReveal(CatastropheGem gem) {
        awaken0();
        onResult(gem.ordinal());
    }

    private void awaken0() {
        phase = Phase.SUMMON;
        phaseStart = ticks;
        spinIndex = selected;
    }

    public void previewSelect(int index) {
        selected = Mth.clamp(index, 0, offered.size() - 1);
        selectedAt = ticks;
    }

    /** Lets the screenshot harness put the mouse somewhere and settle the animations, as if time had passed. */
    public void previewSettle(int mouseX, int mouseY) {
        for (int i = 0; i < 60; i++) animate(1, mouseX, mouseY);
        selectedAt = ticks - 100;
    }

    public @Nullable ItemStack previewGem() { return shown().stack(); }
}
