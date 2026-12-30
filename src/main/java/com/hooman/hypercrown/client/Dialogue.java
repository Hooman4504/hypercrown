package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownClientConfig;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * What the player alone is told, above the hotbar: a new message comes in at the bottom with a click and moves the ones
 * before it up, where they fade. It takes in every action bar message of this mod and of Winter SMP (any whose text comes
 * from their language files), so the server tells a player something with {@code displayClientMessage(text, true)}. Chat
 * is for what everyone is told, and for what has to be read again or clicked.
 *
 * <p>A message that only counts (a cooldown, a countdown) is changed where it stands instead of being said again. A voice
 * types its own lines with {@link #speak}, and makes its own sound instead of the click.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class Dialogue {
    private Dialogue() {}

    /** Lines shown at once, how wide they may be, and ticks between two that come at the same moment. */
    private static final int MOST = 4, WIDTH = 320, GAP = 7;
    private static final int FADE_IN = 3, FADE_OUT = 10;
    /** How bright a line is, by how many newer ones there are. */
    private static final double[] DEPTH = {1, 0.72, 0.48, 0.3, 0};
    /** Messages that say the state of one thing: a new one takes the place of the last, whatever its words. */
    private static final List<String> LIVE = List.of("message.hypercrown.soul.direction", "message.hypercrown.gem_look.", "message.hypercrown.blades.");

    private static final class Line {
        Component text;
        final String same;
        /** Ticks it stays, and ticks so far. */
        int stay, age;
        /** For a line someone speaks, when each letter appears, spaces left out, and how the letters look. */
        final int[] shown;
        final Ink ink;
        /** Pixels from the bottom of the stack to its foot, eased towards where it belongs, and how bright it is by its place. */
        double at, was, depth = 1, dimmed = 1;

        Line(Component text, String same, int stay, int age, int[] shown, Ink ink) {
            this.text = text;
            this.same = same;
            this.stay = stay;
            this.age = age;
            this.shown = shown;
            this.ink = ink;
        }

        boolean voiced() { return shown != null; }
    }

    /** The colour of a voice's letter, by its place in the line, the ticks since it appeared and the colour its text has. */
    @FunctionalInterface
    public interface Ink { int color(int letter, double since, int color); }

    /** Newest first. */
    private static final List<Line> lines = new ArrayList<>();
    private static final ArrayDeque<Component> waiting = new ArrayDeque<>();
    private static int sinceLast = GAP;

    // ------------------------------------------------------------------ what is said

    /** Says something with no voice of its own: it appears whole, with a click. */
    public static void say(Component text) {
        String same = same(text);
        for (Line line : lines) if (!line.voiced() && line.same.equals(same) && line.age < line.stay - FADE_OUT) {
            line.text = text;
            line.stay = line.age + stay(text);
            return;
        }
        if (waiting.stream().anyMatch(other -> same(other).equals(same))) return;
        waiting.add(text);
        next();
    }

    /**
     * A line someone speaks. Each letter that isn't a space appears at its tick in {@code shown}; {@code age} ticks have
     * passed already, and it is kept for {@code stay} in all. The speaker makes the sound.
     */
    public static void speak(Component text, int[] shown, Ink ink, int stay, int age) {
        add(new Line(text, "", stay, age, shown, ink));
    }

    /** Whoever was speaking has stopped: their lines go. */
    public static void hush() {
        for (Line line : lines) if (line.voiced()) line.stay = Math.min(line.stay, line.age + FADE_OUT);
    }

    /** Something said is over and done with: it goes. */
    public static void drop(Component text) {
        for (Line line : lines) if (!line.voiced() && line.same.equals(same(text))) line.stay = Math.min(line.stay, line.age + FADE_OUT);
    }

    /** The lines on screen, newest first. For the dev tools. */
    public static List<String> showing() { return lines.stream().map(line -> line.text.getString()).toList(); }

    private static int stay(Component text) { return Mth.clamp(55 + text.getString().length() * 3 / 2, 70, 200); }

    /** What makes two messages the same one, changed: their words without the numbers. */
    private static String same(Component text) {
        String key = key(text);
        for (String live : LIVE) if (key != null && key.startsWith(live)) return live;
        return text.getString().replaceAll("\\d[\\d.,:]*", "#");
    }

    /** The first translation key in it that is this mod's or Winter SMP's, or null. */
    private static String key(Component text) {
        if (text.getContents() instanceof TranslatableContents words && (words.getKey().contains(".hypercrown.") || words.getKey().contains(".wintersmp."))) return words.getKey();
        for (Component part : text.getSiblings()) {
            String key = key(part);
            if (key != null) return key;
        }
        return null;
    }

    private static void next() {
        while (!waiting.isEmpty() && (sinceLast >= GAP || waiting.size() > MOST)) {
            Component text = waiting.poll();
            add(new Line(text, same(text), stay(text), 0, null, null));
            float volume = HypercrownClientConfig.DIALOGUE_CLICK.get().floatValue();
            if (volume > 0) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModRegistries.DIALOGUE_CLICK.get(), 1f, volume));
        }
    }

    private static void add(Line line) {
        line.at = line.was = -height(line);
        lines.addFirst(line);
        sinceLast = 0;
    }

    @SubscribeEvent
    public static void onMessage(ClientChatReceivedEvent.System event) {
        if (!event.isOverlay() || key(event.getMessage()) == null) return;
        event.setCanceled(true);
        say(event.getMessage());
        Minecraft.getInstance().getNarrator().say(event.getMessage());
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        lines.clear();
        waiting.clear();
    }

    // ------------------------------------------------------------------ the stack

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        // Nothing is said to someone who can't see it yet.
        if (mc.level == null || mc.player == null || mc.isPaused() || mc.getOverlay() != null || mc.screen instanceof ReceivingLevelScreen
                || mc.screen instanceof StarterGemScreen) return;
        sinceLast++;
        next();
        lines.removeIf(line -> ++line.age >= line.stay);
        double foot = 0;
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            line.was = line.at;
            line.at += (foot - line.at) * 0.45;
            if (Math.abs(foot - line.at) < 0.2) line.at = foot;
            line.dimmed = line.depth;
            line.depth += (DEPTH[Math.min(i, MOST)] - line.depth) * 0.35;
            if (i >= MOST) line.stay = Math.min(line.stay, line.age + FADE_OUT);
            foot += height(line);
        }
    }

    private static List<FormattedCharSequence> rows(Line line) {
        Minecraft mc = Minecraft.getInstance();
        return mc.font.split(line.text, Math.min(mc.getWindow().getGuiScaledWidth() - 24, WIDTH));
    }

    private static int height(Line line) { return rows(line).size() * leading(line) + 3; }

    /** A voice's letters may be taller. */
    private static int leading(Line line) { return line.voiced() ? 13 : 10; }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (lines.isEmpty() || mc.options.hideGui) return;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        // Clear of the action bar, which other mods and the game itself still use, and of whatever is stacked on the hearts.
        int bottom = g.guiHeight() - (mc.getCameraEntity() == mc.player ? Math.max(72, Math.max(mc.gui.leftHeight, mc.gui.rightHeight) + 13) + 3 : 28);
        int shade = mc.options.getBackgroundColor(0f);
        for (Line line : lines) {
            double age = line.age + partial;
            double light = Mth.lerp(partial, line.dimmed, line.depth) * Mth.clamp(Math.min(line.voiced() ? 1 : (age + 1) / FADE_IN, (line.stay - age) / FADE_OUT), 0, 1);
            int alpha = (int) (255 * light);
            if (alpha < 8) continue;
            var rows = rows(line);
            int leading = leading(line);
            float y = (float) (bottom - Mth.lerp(partial, line.was, line.at) - rows.size() * leading);
            g.pose().pushPose();
            g.pose().translate(0, y, 0);
            int[] letter = {0};
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                int width = mc.font.width(row), x = (g.guiWidth() - width) / 2, top = i * leading;
                if (line.voiced() && (letter[0] >= line.shown.length || line.shown[letter[0]] > age)) break;
                if (shade != 0) g.fill(x - 2, top - 1, x + width + 2, top + leading - 1, net.minecraft.util.FastColor.ARGB32.multiply(shade, alpha << 24 | 0xffffff));
                else if (line.voiced()) { // Coloured letters need something dark behind them, as far as they have come.
                    int said = said(line, row, letter[0], age);
                    for (int soft = 0; soft < 4; soft++) g.fill(x - 9 + soft * 3, top - 2 + soft / 2, x + said + 9 - soft * 3, top + 12 - soft / 2, alpha * 26 / 255 << 24);
                }
                if (line.voiced()) g.drawManaged(() -> letters(g, line, row, x, top, age, alpha, letter));
                else g.drawString(mc.font, row, x, top, alpha << 24 | 0xffffff, true);
            }
            g.pose().popPose();
        }
    }

    /** How wide a row is up to its last letter that has appeared; {@code first} letters came in the rows before. */
    private static int said(Line line, FormattedCharSequence row, int first, double age) {
        int[] n = {first};
        double[] width = {0, 0};
        row.accept((index, style, point) -> {
            width[0] += Minecraft.getInstance().font.getSplitter().stringWidth(FormattedCharSequence.codepoint(point, style));
            if (!Character.isWhitespace(point) && (n[0] >= line.shown.length || line.shown[n[0]++] <= age)) width[1] = width[0];
            return true;
        });
        return (int) Math.ceil(width[1]);
    }

    /** One letter at a time, each in its own colour, on whole pixels of the screen so that it stays sharp. */
    private static void letters(GuiGraphics g, Line line, FormattedCharSequence row, int x, int y, double age, int alpha, int[] letter) {
        Minecraft mc = Minecraft.getInstance();
        double scale = mc.getWindow().getGuiScale();
        double[] at = {x};
        row.accept((index, style, point) -> {
            var one = FormattedCharSequence.codepoint(point, style.withColor((net.minecraft.network.chat.TextColor) null));
            if (!Character.isWhitespace(point)) {
                int n = letter[0]++;
                double since = n < line.shown.length ? age - line.shown[n] : age;
                if (since >= 0) {
                    int color = line.ink.color(n, since, style.getColor() == null ? 0xffffff : style.getColor().getValue());
                    g.drawString(mc.font, one, (float) (Math.round(at[0] * scale) / scale), y, alpha << 24 | color & 0xffffff, true);
                }
            }
            at[0] += mc.font.getSplitter().stringWidth(one);
            return true;
        });
    }
}
