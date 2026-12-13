package com.hooman.hypercrown.client;

import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.client.fx.GemPalette;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownStyle;
import com.hooman.hypercrown.network.CrownStylePayload;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * The Crown Atelier: how the Hypercrown you are wearing looks. Its skin, its gems' glints and aura and the blades on your
 * back on the left; you wearing it in the middle (drag to turn), with its gems in the crown's order beneath (click one
 * to switch to it, drag one to move it: the studs, the halo's stars and the blades follow the order); and its halo,
 * aura, ability design and colours on the right. Every choice shows at once and is sent to the server as you make it.
 * Nothing here changes what the crown does: there are no numbers to tune, only looks ({@link CrownStyle}).
 */
public final class CrownAtelierScreen extends FittedScreen {
    private static final int GOLD = 0xFFE9B95E, TEXT = 0xFFE8E2F3, MUTED = 0xFF9C94B4, PANEL = 0xFF14131F, EDGE = 0xFF3A3550;

    /** Something to click: a labelled chip, a skin row, or a colour swatch. A toggle turns on and off; the rest are picked. */
    private record Choice(int x, int y, int w, int h, Component label, ItemStack icon, int swatch, boolean rainbow, BooleanSupplier selected, Runnable action,
                          boolean toggle) {
        boolean contains(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private record Heading(int x, int y, Component text) {}

    private final List<Choice> choices = new ArrayList<>();
    private final List<Heading> headings = new ArrayList<>();
    private CrownStyle style;
    private int stageX, stageY, stageW, stageH;
    private int previewX, previewY, previewW, previewH;
    private float turn = 25f;
    private long lastDrag;
    private boolean dragging;
    private int ticks;
    /** The strip of the crown's gems: a slot's size, and the slot pressed (-1 for none) and where. */
    private static final int ORDER_SLOT = 18;
    private int pressedSlot = -1;
    private double pressedX;

    private CrownAtelierScreen() {
        super(Component.translatable("screen.hypercrown.atelier.title"));
    }

    /** Opens the atelier for the Hypercrown the player is wearing. */
    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && CrownHelper.isHypercrown(mc.player)) mc.setScreen(new CrownAtelierScreen());
    }

    @Override protected int minWidth() { return 440; }
    @Override protected int minHeight() { return 270; }
    @Override public boolean isPauseScreen() { return false; }

    private ItemStack crown() {
        return minecraft == null || minecraft.player == null ? ItemStack.EMPTY : CrownHelper.wornCrown(minecraft.player);
    }

    @Override
    protected void layout() {
        style = CrownStyle.of(crown());
        choices.clear();
        headings.clear();
        stageW = Math.min(width - 16, 640);
        stageH = Math.min(height - 8, 360);
        stageX = (width - stageW) / 2;
        stageY = (height - stageH) / 2;
        int top = stageY + 34, bottom = stageY + stageH - 26;
        int leftW = Mth.clamp(stageW * 24 / 100, 104, 150), rightW = Mth.clamp(stageW * 33 / 100, 150, 210);
        int rightX = stageX + stageW - rightW;
        int row = Mth.clamp((bottom - top) * 10 / 135, 13, 18), head = row - 2, gap = Math.max(2, row / 5);
        previewX = stageX + leftW + 10;
        previewW = rightX - 10 - previewX;
        previewY = top;
        previewH = bottom - top;

        // Left: the crown itself.
        int y = top;
        headings.add(new Heading(stageX, y, Component.translatable("screen.hypercrown.atelier.skin")));
        y += head;
        for (CrownStyle.Skin skin : CrownStyle.Skin.values()) {
            ItemStack icon = new ItemStack(ModRegistries.HYPERCROWN.get());
            icon.set(ModRegistries.CROWN_STYLE.get(), CrownStyle.DEFAULT.withSkin(skin.ordinal()));
            int value = skin.ordinal();
            choices.add(new Choice(stageX, y, leftW, 20, name("skin", skin), icon, 0, false, () -> style.skin() == value, () -> set(style.withSkin(value)), false));
            y += 21;
        }
        y += gap;
        // The gems' own looks: their glints on the crown, and the aura of the one it is switched to.
        headings.add(new Heading(stageX, y, Component.translatable("screen.hypercrown.atelier.gems")));
        y += head;
        int half = (leftW - 2) / 2;
        choices.add(toggle(stageX, y, half, row, Component.translatable("screen.hypercrown.atelier.gems.glints"), () -> style.glints(),
                () -> set(style.withGlints(!style.glints()))));
        choices.add(toggle(stageX + half + 2, y, leftW - half - 2, row, Component.translatable("screen.hypercrown.atelier.gems.aura"), () -> style.gemAura(),
                () -> set(style.withGemAura(!style.gemAura()))));
        y += row + 1 + gap;
        y = chips(stageX, y, leftW, row, head, gap, "blades", CrownStyle.Blades.values(), 3);

        // Right: its light, and the look of what it does.
        y = top;
        y = chips(rightX, y, rightW, row, head, gap, "halo", CrownStyle.Halo.values(), 2);
        y = chips(rightX, y, rightW, row, head, gap, "aura", CrownStyle.Aura.values(), 3);
        y = chips(rightX, y, rightW, row, head, gap, "beam", CrownStyle.Beam.values(), 3);
        y = swatches(rightX, y, rightW, row, head, gap, "primary", 0);
        swatches(rightX, y, rightW, row, head, gap, "secondary", 1);

        int buttonY = stageY + stageH - 22;
        addRenderableWidget(Button.builder(Component.translatable("screen.hypercrown.atelier.reset"), b -> set(CrownStyle.DEFAULT))
                .bounds(width / 2 - 104, buttonY, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.hypercrown.atelier.replay_intro"), b -> {
            onClose();
            CrownIntro.play();
        }).bounds(stageX, buttonY, Math.min(96, width / 2 - 112 - stageX), 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(width / 2 + 4, buttonY, 100, 20).build());
        int powersW = Math.min(96, stageX + stageW - (width / 2 + 112));
        addRenderableWidget(Button.builder(Component.translatable("screen.hypercrown.atelier.powers"), b -> CrownPowersScreen.open())
                .bounds(stageX + stageW - powersW, buttonY, powersW, 20).build());
    }

    private static Component name(String group, Enum<?> value) {
        return Component.translatable("screen.hypercrown.atelier." + group + "." + value.name().toLowerCase(Locale.ROOT));
    }

    private static Choice chip(int x, int y, int w, int h, Component label, BooleanSupplier selected, Runnable action) {
        return new Choice(x, y, w, h, label, ItemStack.EMPTY, 0, false, selected, action, false);
    }

    private static Choice toggle(int x, int y, int w, int h, Component label, BooleanSupplier on, Runnable flip) {
        return new Choice(x, y, w, h, label, ItemStack.EMPTY, 0, false, on, flip, true);
    }

    /** A heading and a grid of chips, one for each value. Returns the y below them. */
    private int chips(int x, int y, int w, int row, int head, int gap, String group, Enum<?>[] values, int perRow) {
        headings.add(new Heading(x, y, Component.translatable("screen.hypercrown.atelier." + group)));
        y += head;
        int cell = (w - (perRow - 1) * 2) / perRow;
        for (int i = 0; i < values.length; i++) {
            int value = i;
            BooleanSupplier selected = switch (group) {
                case "halo" -> () -> style.halo() == value;
                case "aura" -> () -> style.aura() == value;
                case "blades" -> () -> style.blades() == value;
                default -> () -> style.beam() == value;
            };
            Runnable action = switch (group) {
                case "halo" -> () -> set(style.withHalo(value));
                case "aura" -> () -> set(style.withAura(value));
                case "blades" -> () -> set(style.withBlades(value));
                default -> () -> set(style.withBeam(value));
            };
            choices.add(chip(x + (i % perRow) * (cell + 2), y + (i / perRow) * (row + 1), cell, row, name(group, values[i]), selected, action));
        }
        return y + ((values.length + perRow - 1) / perRow) * (row + 1) + gap;
    }

    /** A heading and the colour swatches under it. {@code which}: 0 the main colour (with the "gem colours" choice), 1 the accent. */
    private int swatches(int x, int y, int w, int row, int head, int gap, String group, int which) {
        headings.add(new Heading(x, y, Component.translatable("screen.hypercrown.atelier." + group)));
        y += head;
        int size = row - 1, perRow = Math.max(1, (w + 2) / (size + 2)), index = 0;
        for (int color : CrownStyle.SWATCHES) {
            boolean gems = color == CrownStyle.GEM_COLORS;
            if (gems && which == 1) continue;
            int value = color;
            BooleanSupplier selected = which == 0 ? () -> style.primary() == value : () -> style.secondary() == value;
            Runnable action = which == 0 ? () -> set(style.withPrimary(value)) : () -> set(style.withSecondary(value));
            Component label = gems ? Component.translatable("screen.hypercrown.atelier.gem_colors") : Component.empty();
            choices.add(new Choice(x + (index % perRow) * (size + 2), y + (index / perRow) * (size + 2), size, size, label, ItemStack.EMPTY,
                    0xFF000000 | (color & 0xFFFFFF), gems, selected, action, false));
            index++;
        }
        return y + ((index + perRow - 1) / perRow) * (size + 2) + gap;
    }

    /** Applies a look: on this client at once, so the preview shows it, and on the server, which has the last word. */
    private void set(CrownStyle next) {
        ItemStack crown = crown();
        if (crown.isEmpty()) return;
        style = next.sanitized();
        if (style.equals(CrownStyle.DEFAULT)) crown.remove(ModRegistries.CROWN_STYLE.get());
        else crown.set(ModRegistries.CROWN_STYLE.get(), style);
        PacketDistributor.sendToServer(new CrownStylePayload(style));
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.3f, 0.5f));
    }

    @Override
    public void tick() {
        ticks++;
        if (crown().isEmpty()) onClose(); // the crown came off
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // Drawn in renderFitted, at this screen's own scale.
    }

    /** For a screenshot: the pointer held over this gem of the order strip (-1: the real pointer). */
    private static int previewHover = -1;

    public static void previewHover(int slot) {
        previewHover = slot;
    }

    @Override
    protected void renderFitted(GuiGraphics g, int mouseX, int mouseY, float partial) {
        if (previewHover >= 0 && previewHover < CrownGems.count(crown())) {
            mouseX = orderX() + previewHover * ORDER_SLOT + ORDER_SLOT / 2;
            mouseY = orderY() + ORDER_SLOT / 2;
        }
        g.fill(0, 0, width, height, 0xFF0B0A12);
        GuiShapes.glow(g, width / 2f, stageY + stageH * 0.5f, stageW * 0.5f, 0x38342C55, 0x00000000);
        g.drawCenteredString(font, title, width / 2, stageY + 6, GOLD);
        g.drawCenteredString(font, Component.translatable("screen.hypercrown.atelier.subtitle"), width / 2, stageY + 18, MUTED);
        for (Heading heading : headings) g.drawString(font, heading.text, heading.x, heading.y, GOLD, false);
        Component tip = null;
        for (Choice choice : choices) {
            boolean hover = choice.contains(mouseX, mouseY), selected = choice.selected.getAsBoolean();
            drawChoice(g, choice, hover, selected);
            if (hover && choice.swatch != 0 && !choice.label.getString().isEmpty()) tip = choice.label;
        }
        drawPreview(g, partial, mouseX, mouseY);
        super.renderFitted(g, mouseX, mouseY, partial);
        // The order strip stands at z 300 to clear the player model, and its gems are drawn 150 above that, over where a
        // tooltip normally goes (400): the tooltips are lifted clear of them.
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        if (tip == null && orderSlot(mouseX, mouseY) >= 0 && pressedSlot < 0) {
            CrownGems.Socketed hovered = CrownGems.of(crown()).get(orderSlot(mouseX, mouseY));
            g.renderComponentTooltip(font, List.of(Component.translatable("item.hypercrown." + hovered.gem().id()).withColor(CrownGems.tint(hovered.gem())),
                    Component.translatable("screen.hypercrown.atelier.order_hint").withStyle(net.minecraft.ChatFormatting.GRAY)), mouseX, mouseY);
        }
        if (tip != null) g.renderTooltip(font, tip, mouseX, mouseY);
        g.pose().popPose();
    }

    private void drawChoice(GuiGraphics g, Choice c, boolean hover, boolean selected) {
        if (c.swatch != 0) { // a colour
            g.fill(c.x - 1, c.y - 1, c.x + c.w + 1, c.y + c.h + 1, selected ? 0xFFFFFFFF : hover ? 0xFFB4A4D5 : EDGE);
            if (c.rainbow) {
                int halfW = c.w / 2, halfH = c.h / 2;
                g.fill(c.x, c.y, c.x + halfW, c.y + halfH, 0xFF599EFF);
                g.fill(c.x + halfW, c.y, c.x + c.w, c.y + halfH, 0xFFFF5214);
                g.fill(c.x, c.y + halfH, c.x + halfW, c.y + c.h, 0xFF4DE673);
                g.fill(c.x + halfW, c.y + halfH, c.x + c.w, c.y + c.h, 0xFFFFB838);
            } else {
                g.fill(c.x, c.y, c.x + c.w, c.y + c.h, c.swatch);
                g.fill(c.x, c.y, c.x + c.w, c.y + 2, lighten(c.swatch, 0.35f));
            }
            return;
        }
        g.fill(c.x, c.y, c.x + c.w, c.y + c.h, selected ? 0xFF2A2440 : hover ? 0xFF1E1B2E : PANEL);
        int edge = selected ? GOLD : hover ? 0xFFB4A4D5 : EDGE;
        g.fill(c.x, c.y, c.x + c.w, c.y + 1, edge);
        g.fill(c.x, c.y + c.h - 1, c.x + c.w, c.y + c.h, edge);
        g.fill(c.x, c.y, c.x + 1, c.y + c.h, edge);
        g.fill(c.x + c.w - 1, c.y, c.x + c.w, c.y + c.h, edge);
        int color = selected ? 0xFFFFE9A5 : hover ? TEXT : MUTED;
        if (!c.icon.isEmpty()) {
            g.renderItem(c.icon, c.x + 2, c.y + 2);
            drawFitted(g, c.label, c.x + 21, c.y + (c.h - 8) / 2, c.w - 24, color, false);
        } else {
            drawFitted(g, c.label, c.x + c.w / 2, c.y + (c.h - 8) / 2, c.w - 4, color, true);
        }
    }

    /** Text squeezed to fit a width if it is too long, so every language fits its chip. */
    private void drawFitted(GuiGraphics g, Component text, int x, int y, int maxWidth, int color, boolean centered) {
        int w = font.width(text);
        float scale = w > maxWidth ? maxWidth / (float) w : 1f;
        g.pose().pushPose();
        g.pose().translate(x, y + (1 - scale) * 4, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, centered ? -w / 2 : 0, 0, color, false);
        g.pose().popPose();
    }

    private static int lighten(int argb, float amount) {
        int r = (argb >> 16) & 0xFF, gr = (argb >> 8) & 0xFF, b = argb & 0xFF;
        return 0xFF000000 | ((int) (r + (255 - r) * amount) << 16) | ((int) (gr + (255 - gr) * amount) << 8) | (int) (b + (255 - b) * amount);
    }

    private int primaryColor(float time) {
        if (style.primary() != CrownStyle.GEM_COLORS) return 0xFF000000 | style.primary();
        List<CrownGems.Socketed> gems = CrownGems.of(crown());
        if (gems.isEmpty()) return 0xFFFFC83A;
        return GemPalette.argb(gems.get((int) (time * 0.02f) % gems.size()).gem(), 255);
    }

    /** You, wearing the crown as it will look, with a sketch of its halo and aura, and of its abilities' design below. */
    private void drawPreview(GuiGraphics g, float partial, int mouseX, int mouseY) {
        LocalPlayer player = minecraft.player;
        if (player == null) return;
        float time = ticks + partial;
        int cx = previewX + previewW / 2;
        int beamH = 30;
        int bodyBottom = previewY + previewH - beamH - 6;
        // The view is centred a little under the top of the head, low enough to leave room for the crown and its halo.
        float scale = Math.min(previewW * 0.56f, (bodyBottom - previewY) * 0.56f);
        int headY = previewY + (int) ((bodyBottom - previewY) * 0.64f);
        boolean tall = style.skinKind() == CrownStyle.Skin.GOLD_3D || style.skinKind() == CrownStyle.Skin.NETHERITE_3D;
        int primary = primaryColor(time), secondary = 0xFF000000 | style.secondary();

        g.fill(previewX, previewY, previewX + previewW, previewY + previewH, 0x66100F1A);
        GuiShapes.glow(g, cx, headY, scale * 0.95f, GuiShapes.fade(primary, 0.16f), 0x00000000);
        if (!dragging && System.currentTimeMillis() - lastDrag > 2500) turn += 0.35f * minecraft.getTimer().getRealtimeDeltaTicks();

        scissor(g, previewX, previewY, previewX + previewW, bodyBottom);
        drawAura(g, cx, headY, scale, time, primary, secondary, false);
        drawPlayer(g, player, cx, headY, scale);
        drawAura(g, cx, headY, scale, time, primary, secondary, true);
        drawHalo(g, cx, headY - scale * (tall ? 0.93f : 0.67f), scale, time, primary, secondary);
        g.disableScissor();

        g.pose().pushPose();
        g.pose().translate(0, 0, 300); // over the player model, which is drawn with depth
        drawOrder(g, mouseX, mouseY);
        g.drawCenteredString(font, Component.translatable("screen.hypercrown.atelier.drag"), cx, bodyBottom - 10, 0xFF8F88A8);
        g.pose().popPose();
        drawBeam(g, previewX + 8, bodyBottom + 6, previewW - 16, beamH - 4, time, primary, secondary);
    }

    /** The player model, head and shoulders, turned by {@link #turn}. */
    private void drawPlayer(GuiGraphics g, LocalPlayer player, int cx, int headY, float scale) {
        float bodyRot = player.yBodyRot, bodyRotO = player.yBodyRotO, yRot = player.getYRot(), xRot = player.getXRot();
        float headO = player.yHeadRotO, head = player.yHeadRot, yRotO = player.yRotO, xRotO = player.xRotO;
        try {
            player.yBodyRot = player.yBodyRotO = 180 + turn;
            player.setYRot(180 + turn);
            player.yRotO = 180 + turn;
            player.setXRot(0);
            player.xRotO = 0;
            player.yHeadRot = player.yHeadRotO = 180 + turn;
            Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
            Quaternionf camera = new Quaternionf().rotateX((float) Math.toRadians(-8));
            pose.mul(camera);
            // The point the view is centred on: just under the top of the head, so head and crown fill the stage.
            InventoryScreen.renderEntityInInventory(g, cx, headY, scale, new Vector3f(0, player.getBbHeight() * 0.86f, 0), pose, camera, player);
        } finally {
            player.yBodyRot = bodyRot;
            player.yBodyRotO = bodyRotO;
            player.setYRot(yRot);
            player.yRotO = yRotO;
            player.setXRot(xRot);
            player.xRotO = xRotO;
            player.yHeadRot = head;
            player.yHeadRotO = headO;
        }
    }

    /** A flat sketch of the halo over the head: the real one is drawn in the world by the crown's shaders. */
    private void drawHalo(GuiGraphics g, float cx, float cy, float scale, float time, int primary, int secondary) {
        if (style.haloKind() == CrownStyle.Halo.OFF) return;
        float r = scale * 0.36f;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 300);
        g.pose().scale(1, 0.3f, 1);
        int hot = lighten(primary, 0.5f);
        switch (style.haloKind()) {
            case RING -> {
                GuiShapes.glow(g, 0, 0, r * 1.5f, GuiShapes.fade(primary, 0.22f), 0x00000000);
                GuiShapes.ring(g, 0, 0, r * 0.82f, r, hot, GuiShapes.fade(primary, 0.5f));
                GuiShapes.ring(g, 0, 0, r * 1.22f, r * 1.32f, GuiShapes.fade(secondary, 0.85f), GuiShapes.fade(secondary, 0.2f));
            }
            case SUNBURST -> {
                GuiShapes.glow(g, 0, 0, r * 1.7f, GuiShapes.fade(primary, 0.5f), 0x00000000);
                GuiShapes.rays(g, 0, 0, r * 0.9f, r * 1.9f, 12, time * 0.02, 0.08, hot, GuiShapes.fade(secondary, 0.1f));
                GuiShapes.ring(g, 0, 0, r * 0.72f, r * 0.88f, hot, GuiShapes.fade(primary, 0.5f));
            }
            case CONSTELLATION -> {
                List<CrownGems.Socketed> gems = CrownGems.of(crown());
                int stars = gems.isEmpty() ? 3 : gems.size();
                GuiShapes.ring(g, 0, 0, r * 1.12f, r * 1.16f, GuiShapes.fade(secondary, 0.5f), GuiShapes.fade(secondary, 0.15f));
                for (int i = 0; i < stars; i++) {
                    double angle = time * 0.02 + Math.PI * 2 * i / stars;
                    int color = gems.isEmpty() ? hot : GemPalette.light(gems.get(i).gem(), 0.25, 255);
                    float x = (float) Math.cos(angle) * r * 1.14f, y = (float) Math.sin(angle) * r * 1.14f;
                    g.pose().pushPose();
                    g.pose().translate(x, y, 0);
                    g.pose().scale(1, 1 / 0.3f, 1);
                    GuiShapes.glow(g, 0, 0, scale * 0.07f, color, GuiShapes.fade(color, 0f));
                    g.pose().popPose();
                }
            }
            default -> { }
        }
        g.pose().popPose();
    }

    /** A sketch of the aura around the body. {@code front}: the half of it that passes in front of the player. */
    private void drawAura(GuiGraphics g, float cx, float headY, float scale, float time, int primary, int secondary, boolean front) {
        if (style.auraKind() == CrownStyle.Aura.OFF) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, front ? 300 : 0);
        boolean motes = style.auraKind() == CrownStyle.Aura.MOTES;
        int count = motes ? 12 : 30;
        for (int i = 0; i < count; i++) {
            float life, angle, radius;
            if (motes) {
                life = (time * (0.006f + 0.003f * (i % 4)) + i * 0.37f) % 1f;
                angle = i * 2.4f + life * 1.6f * (i % 2 == 0 ? 1 : -1) + turn * 0.017f;
                radius = 0.42f + 0.06f * (i % 4);
            } else {
                int strand = i % 3;
                life = ((time * 0.006f + strand / 3f) % 1f) + (i / 3) * 0.035f;
                if (life > 1) continue;
                angle = strand * 2.1f + life * 7 + turn * 0.017f;
                radius = 0.44f;
            }
            if ((Math.sin(angle) > 0) != front) continue;
            float x = cx + (float) Math.cos(angle) * radius * scale;
            float y = headY + scale * (0.95f - 1.25f * life);
            float alpha = Math.min(1, Math.min(life / 0.2f, (1 - life) / 0.3f)) * (front ? 0.95f : 0.5f);
            int color = i % 3 == 0 ? secondary : primary;
            GuiShapes.glow(g, x, y, scale * (motes ? 0.035f : 0.022f), GuiShapes.fade(lighten(color, 0.3f), alpha), GuiShapes.fade(color, 0f));
        }
        g.pose().popPose();
    }

    /** The crown's abilities at a glance: a beam in its colours and its design. */
    private void drawBeam(GuiGraphics g, int x, int y, int w, int h, float time, int primary, int secondary) {
        g.fill(x - 4, y - 3, x + w + 4, y + h + 1, 0x99100F1A);
        g.drawString(font, Component.translatable("screen.hypercrown.atelier.beam_preview"), x, y - 1, MUTED, false);
        int my = y + h / 2 + 5, x0 = x + 6, x1 = x + w - 10;
        for (int i = 3; i >= 1; i--) g.fill(x0, my - i * 2, x1, my + i * 2, GuiShapes.fade(primary, 0.16f * (4 - i)));
        g.fill(x0, my - 1, x1, my + 1, lighten(primary, 0.75f));
        GuiShapes.glow(g, x0, my, 9, lighten(primary, 0.6f), GuiShapes.fade(primary, 0f));
        GuiShapes.glow(g, x1, my, 12, lighten(primary, 0.5f), GuiShapes.fade(secondary, 0f));
        switch (style.beamKind()) {
            case LANCE -> {
                for (int i = 0; i < 5; i++) {
                    float at = (time * 0.012f + i / 5f) % 1f;
                    int px = x0 + (int) ((x1 - x0) * at), r = 3 + (int) (5 * at);
                    g.fill(px, my - r, px + 1, my + r + 1, GuiShapes.fade(i % 2 == 0 ? primary : secondary, 1 - at));
                }
            }
            case HELIX -> {
                for (int px = x0; px < x1; px += 2) {
                    double phase = (px - x0) * 0.16 - time * 0.2;
                    g.fill(px, my + (int) Math.round(Math.sin(phase) * 6), px + 2, my + (int) Math.round(Math.sin(phase) * 6) + 1, secondary);
                    g.fill(px, my - (int) Math.round(Math.sin(phase) * 6), px + 2, my - (int) Math.round(Math.sin(phase) * 6) + 1, GuiShapes.fade(secondary, 0.6f));
                }
            }
            case STORM -> {
                long flicker = (long) (time / 3);
                int prev = my;
                for (int px = x0; px < x1; px += 5) {
                    int next = my + (int) ((Mth.frac(Math.sin((px + flicker * 37) * 12.9898) * 43758.5453) - 0.5) * 16);
                    int steps = 5;
                    for (int s = 0; s < steps; s++) g.fill(px + s, prev + (next - prev) * s / steps, px + s + 1, prev + (next - prev) * s / steps + 1, secondary);
                    prev = next;
                }
            }
        }
    }

    // ------------------------------------------------------------------ the gems' order

    /** Where the strip of the crown's gems is: a slot a gem, beneath the preview. */
    private int orderX() {
        return previewX + previewW / 2 - CrownGems.count(crown()) * ORDER_SLOT / 2;
    }

    private int orderY() {
        return previewY + previewH - 30 - 6 - 34;
    }

    /** The slot of the strip under a point, or -1. */
    private int orderSlot(double mouseX, double mouseY) {
        int count = CrownGems.count(crown()), x = orderX(), y = orderY();
        if (mouseY < y || mouseY >= y + ORDER_SLOT || mouseX < x || mouseX >= x + count * ORDER_SLOT) return -1;
        return (int) ((mouseX - x) / ORDER_SLOT);
    }

    /**
     * The crown's gems in its order, the one it is switched to framed in gold. One being dragged follows the pointer, and
     * the rest make room where it would land.
     */
    private void drawOrder(GuiGraphics g, int mouseX, int mouseY) {
        ItemStack crown = crown();
        List<CrownGems.Socketed> gems = CrownGems.of(crown);
        if (gems.isEmpty()) return;
        CrownGems.Socketed active = CrownGems.active(crown);
        int x0 = orderX(), y = orderY();
        boolean moving = pressedSlot >= 0 && pressedSlot < gems.size() && Math.abs(mouseX - pressedX) > 3;
        int landing = moving ? landing(mouseX, gems.size()) : -1;
        g.fill(x0 - 3, y - 3, x0 + gems.size() * ORDER_SLOT + 3, y + ORDER_SLOT + 3, 0xCC0B0A12);
        int at = 0;
        for (int i = 0; i < gems.size(); i++) {
            if (moving && i == pressedSlot) continue;
            if (moving && at == landing) at++;
            drawOrderSlot(g, gems.get(i), x0 + at * ORDER_SLOT, y, gems.get(i).gem() == active.gem() && !com.hooman.hypercrown.crown.Hyperswap.on(crown), orderSlot(mouseX, mouseY) == i && !moving);
            at++;
        }
        if (moving) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 50);
            drawOrderSlot(g, gems.get(pressedSlot), mouseX - ORDER_SLOT / 2, y - 3, gems.get(pressedSlot).gem() == active.gem(), true);
            g.pose().popPose();
        }
    }

    private void drawOrderSlot(GuiGraphics g, CrownGems.Socketed gem, int x, int y, boolean active, boolean hover) {
        int color = 0xFF000000 | CrownGems.tint(gem.gem());
        g.fill(x + 1, y + 1, x + ORDER_SLOT - 1, y + ORDER_SLOT - 1, active ? GuiShapes.fade(color, 0.35f) : hover ? 0xFF1E1B2E : PANEL);
        int edge = active ? GOLD : hover ? 0xFFB4A4D5 : EDGE;
        g.fill(x + 1, y, x + ORDER_SLOT - 1, y + 1, edge);
        g.fill(x + 1, y + ORDER_SLOT - 1, x + ORDER_SLOT - 1, y + ORDER_SLOT, edge);
        g.fill(x, y + 1, x + 1, y + ORDER_SLOT - 1, edge);
        g.fill(x + ORDER_SLOT - 1, y + 1, x + ORDER_SLOT, y + ORDER_SLOT - 1, edge);
        var item = gem.enhanced() ? ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(gem.gem()) : ModRegistries.CATASTROPHE_GEMS.get(gem.gem());
        g.renderItem(new ItemStack(item.get()), x + 1, y + 1);
    }

    /** Where a gem dragged to this point would land in the order. */
    private int landing(double mouseX, int count) {
        return Mth.clamp((int) Math.floor((mouseX - orderX()) / ORDER_SLOT), 0, count - 1);
    }

    // ------------------------------------------------------------------ input

    @Override
    protected boolean fittedMouseClicked(double mouseX, double mouseY, int button) {
        if (super.fittedMouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0) return false;
        for (Choice choice : choices) {
            if (!choice.contains(mouseX, mouseY)) continue;
            if (choice.toggle || !choice.selected.getAsBoolean()) choice.action.run();
            return true;
        }
        int slot = orderSlot(mouseX, mouseY);
        if (slot >= 0) {
            pressedSlot = slot;
            pressedX = mouseX;
            return true;
        }
        if (mouseX >= previewX && mouseX < previewX + previewW && mouseY >= previewY && mouseY < previewY + previewH) {
            dragging = true;
            return true;
        }
        return false;
    }

    @Override
    protected boolean fittedMouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (pressedSlot >= 0) return true;
        if (dragging) {
            turn += (float) dragX * 1.2f;
            lastDrag = System.currentTimeMillis();
            return true;
        }
        return super.fittedMouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    protected boolean fittedMouseReleased(double mouseX, double mouseY, int button) {
        if (pressedSlot >= 0) {
            List<CrownGems.Socketed> gems = CrownGems.of(crown());
            if (pressedSlot < gems.size() && minecraft.player != null) {
                CrownGems.Socketed gem = gems.get(pressedSlot);
                if (Math.abs(mouseX - pressedX) > 3) {
                    int to = landing(mouseX, gems.size());
                    if (to != pressedSlot) {
                        CrownBar.reorder(gem.gem(), to);
                        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.AMETHYST_CLUSTER_STEP, 1.4f, 0.8f));
                    }
                } else {
                    CrownBar.select(minecraft.player, gem.gem());
                }
            }
            pressedSlot = -1;
            return true;
        }
        if (dragging) lastDrag = System.currentTimeMillis();
        dragging = false;
        return super.fittedMouseReleased(mouseX, mouseY, button);
    }
}
