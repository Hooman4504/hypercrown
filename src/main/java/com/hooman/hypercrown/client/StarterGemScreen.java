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
 * Awakening your first gem. The gems are listed on the left; the one selected is described in the middle; on the right
 * it turns above an altar. Touching the gem awakens yours: the server picks it (at random, or the one selected if the
 * server lets players pick) and the screen reveals it, spinning through the gems until it lands on yours. The gem is
 * given by the server the moment it is picked, so closing the screen mid-reveal loses nothing. Closing it before
 * awakening leaves the choice open: /startergem brings it back.
 */
public final class StarterGemScreen extends FittedScreen {
    private enum Phase { BROWSE, SUMMON, SPIN, REVEAL, REFUSED }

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
    private int contentHeight;
    private float[] sparks;

    // Layout: everything sits on a centred stage, so a large window doesn't spread it thin.
    private int stageX, stageY, stageW, stageH;
    private int listX, listY, listW, rowH, infoX, infoY, infoW, infoH, altarX, altarY, altarW, altarH;
    private final List<Runnable> clicks = new ArrayList<>();
    private final List<int[]> clickAreas = new ArrayList<>();

    private StarterGemScreen(List<CatastropheGem> offered, boolean pick) {
        super(Component.translatable("screen.hypercrown.starter.title"));
        this.offered = offered;
        this.pick = pick;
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
        stageW = Math.min(width - 16, 660);
        stageH = Math.min(height - 8, 380);
        stageX = (width - stageW) / 2;
        stageY = (height - stageH) / 2;
        int top = stageY + 34, bottom = stageY + stageH - 22;
        listX = stageX;
        listW = Mth.clamp(stageW * 26 / 100, 108, 160);
        rowH = Mth.clamp((bottom - top) / Math.max(1, offered.size()), 14, 22);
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
        g.fill(0, 0, width, height, 0xFF060812);
        stars(g, time);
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

    private void stars(GuiGraphics g, float time) {
        RandomSource random = RandomSource.create(1983);
        for (int i = 0; i < 70; i++) {
            int x = random.nextInt(Math.max(1, width)), y = random.nextInt(Math.max(1, height));
            float twinkle = 0.35f + 0.65f * (0.5f + 0.5f * Mth.sin(time * 0.07f + i * 1.7f));
            g.fill(x, y, x + 1, y + 1, GuiShapes.fade(0xFFBFD4FF, twinkle * 0.6f));
        }
    }

    private void list(GuiGraphics g, int mouseX, int mouseY, boolean interactive) {
        g.fill(listX - 2, listY - 2, listX + listW + 2, listY + offered.size() * rowH + 2, 0xAA0D1226);
        for (int i = 0; i < offered.size(); i++) {
            CatastropheGem gem = offered.get(i);
            int y = listY + i * rowH;
            boolean over = interactive && mouseX >= listX && mouseX < listX + listW && mouseY >= y && mouseY < y + rowH;
            int color = GemPalette.argb(gem, 255);
            if (i == selected) g.fill(listX, y, listX + listW, y + rowH, GuiShapes.fade(color, 0.28f));
            else if (over) g.fill(listX, y, listX + listW, y + rowH, 0x30FFFFFF);
            if (i == selected) g.fill(listX, y, listX + 2, y + rowH, color);
            float iconScale = (rowH - 2) / 16f;
            g.pose().pushPose();
            g.pose().translate(listX + 4, y + 1, 0);
            g.pose().scale(iconScale, iconScale, 1);
            g.renderItem(gem.stack(), 0, 0);
            g.pose().popPose();
            Component name = Component.translatable("item.hypercrown." + gem.id());
            g.drawString(font, clip(name, listW - rowH - 8), listX + rowH + 6, y + (rowH - 8) / 2, i == selected ? 0xFFFFFFFF : 0xFFC4CADB, false);
            int index = i;
            if (interactive) click(listX, y, listX + listW, y + rowH, () -> { selected = index; scroll = 0; sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.4f, 0.25f); });
        }
    }

    private void info(GuiGraphics g) {
        CatastropheGem gem = phase == Phase.BROWSE ? offered.get(selected) : shown();
        g.fill(infoX - 4, infoY - 2, infoX + infoW + 4, infoY + infoH + 2, 0xAA0D1226);
        int color = GemPalette.light(gem, 0.35, 255);
        g.drawString(font, clip(Component.translatable("item.hypercrown." + gem.id()), infoW), infoX, infoY + 3, color, false);
        int top = infoY + 16, bottom = infoY + infoH;
        g.fill(infoX, top - 3, infoX + infoW, top - 2, GuiShapes.fade(color, 0.5f));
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
        for (Object[] part : parts) {
            if (y + 10 > top - 12 && y < bottom) g.drawString(font, clip((Component) part[0], infoW), infoX, y, (int) part[1], false);
            y += 12;
            contentHeight += 12;
            for (FormattedCharSequence line : font.split((Component) part[2], infoW)) {
                if (y + 10 > top - 12 && y < bottom) g.drawString(font, line, infoX, y, 0xFFDCE1EE, false);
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
        scroll = Mth.clamp(scroll, 0, Math.max(0, contentHeight - (bottom - top)));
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
        for (int i = 0; i < 6; i++) {
            double a = time * (spinning ? 0.16 : 0.035) + i * Math.PI / 3;
            float sx = cx + (float) Math.cos(a) * r * 0.78f, sy = cy + (float) Math.sin(a) * r * 0.78f * 0.55f;
            float size = Math.max(1, r * 0.035f);
            g.fill((int) (sx - size), (int) (sy - size), (int) (sx + size), (int) (sy + size), GuiShapes.fade(light, 0.85f));
        }
        float scale = r * 0.95f / 16f * (over ? 1.08f : 1f) * (phase == Phase.REVEAL ? 1f + 0.15f * Math.max(0, 1 - (time - landedAt) / 8f) : 1f);
        float bob = Mth.sin(time * 0.08f) * r * 0.04f;
        g.pose().pushPose();
        g.pose().translate(cx - 8 * scale, cy - 8 * scale + bob, 50);
        g.pose().scale(scale, scale, 1);
        g.renderItem(gem.stack(), 0, 0);
        g.pose().popPose();
        if (interactive) {
            Component caption = Component.translatable(pick ? "screen.hypercrown.starter.touch_pick" : "screen.hypercrown.starter.touch");
            int alpha = over ? 0xFF : (int) (0x99 + 0x44 * pulse);
            g.drawCenteredString(font, caption, (int) cx, (int) (cy + r + 4), (alpha << 24) | (light & 0xFFFFFF));
            click((int) (cx - r), (int) (cy - r), (int) (cx + r), (int) (cy + r), this::awaken);
        } else if (spinning) {
            g.drawCenteredString(font, Component.translatable("screen.hypercrown.starter.awakening"), (int) cx, (int) (cy + r + 6), GuiShapes.fade(light, 0.6f + 0.4f * pulse));
        }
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
        if (phase == Phase.BROWSE && mouseX < listX + listW) selected = Mth.clamp(selected - (int) Math.signum(scrollY), 0, offered.size() - 1);
        else scroll -= scrollY * 20;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (phase == Phase.BROWSE) {
            if (keyCode == 265) { selected = Math.max(0, selected - 1); scroll = 0; return true; }              // up
            if (keyCode == 264) { selected = Math.min(offered.size() - 1, selected + 1); scroll = 0; return true; } // down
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
    }

    public @Nullable ItemStack previewGem() { return shown().stack(); }
}
