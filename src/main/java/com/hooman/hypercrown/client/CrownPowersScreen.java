package com.hooman.hypercrown.client;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.crown.Hyperswap;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.network.CrownPowersPayload;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Crown Powers: what the Hypercrown you are wearing can do, and the two choices about it. On the left, its gems in the
 * crown's order (each with a pip for each of its moves, lit once unlocked); on the right, the chosen gem's four moves and
 * its passives. A gem's next locked move can be unlocked here with a Crown Upgrader of its tier from your inventory
 * (click it, then again to confirm), and its passives turned on or off, up to the crown's limit across all its gems.
 * Hover anything to read what it does. The server checks every request ({@code crown.CrownPowers}) and its answer shows
 * at the bottom; what it changes is on the crown, so it shows here as soon as the crown is updated.
 * <p>
 * Under the gems, the Hyperswap slot ({@link Hyperswap}): without the module, what it does and a button that sets one from
 * your inventory into the crown (click, then again to confirm); with it, its four keys (click one to pick it, the cross
 * clears it) and every move of the crown's gems, a row a gem, to put on the key picked.
 */
public final class CrownPowersScreen extends FittedScreen {
    private static final int GOLD = 0xFFE9B95E, TEXT = 0xFFE8E2F3, MUTED = 0xFF9C94B4, PANEL = 0xFF14131F, EDGE = 0xFF3A3550,
            READY = 0xFF84EDB4, LOCKED = 0xFF6E6884;
    private static final long CONFIRM_MS = 4000, NOTICE_MS = 6000;

    /** The last answer from the server (or a local refusal), and when it came. */
    private static Component notice;
    private static long noticeAt;

    /** Something to click this frame (laid out as the screen is drawn). */
    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private final List<Hit> hits = new ArrayList<>();
    private CatastropheGem selected;
    private int stageX, stageY, stageW, stageH, top, bottom, listW;
    private int confirmSlot = -1;
    private long confirmAt;
    /** Whether the Hyperswap slot is the one shown on the right, and which of its keys a move clicked goes on. */
    private boolean hyperswapPage;
    private int pickedKey;
    /** {@link #confirmSlot} while the module's install button is waiting for its second click. */
    private static final int INSTALL = 100;

    private CrownPowersScreen(@Nullable CatastropheGem gem, boolean hyperswap) {
        super(Component.translatable("screen.hypercrown.powers.title"));
        this.selected = gem;
        this.hyperswapPage = hyperswap;
    }

    /** Opens it for the Hypercrown the player is wearing, on the gem it is switched to. */
    public static void open() {
        open(null);
    }

    public static void open(@Nullable CatastropheGem gem) {
        open(gem, false);
    }

    /** Opens it at the Hyperswap slot (from the module, used while wearing the crown). */
    public static void openHyperswap() {
        open(null, true);
    }

    private static void open(@Nullable CatastropheGem gem, boolean hyperswap) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !CrownHelper.isHypercrown(mc.player)) return;
        notice = null;
        // Switched to the Hyperswap slot, it opens there.
        mc.setScreen(new CrownPowersScreen(gem, hyperswap || gem == null && Hyperswap.on(CrownHelper.wornCrown(mc.player))));
    }

    /** The server's answer to a request: shown here if this screen is open, on the action bar if not. */
    public static void notice(Component message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof CrownPowersScreen) {
            notice = message;
            noticeAt = System.currentTimeMillis();
        } else if (mc.player != null) {
            mc.player.displayClientMessage(message, true);
        }
    }

    @Override protected int minWidth() { return 460; }
    @Override protected int minHeight() { return 260; }
    @Override public boolean isPauseScreen() { return false; }

    private ItemStack crown() {
        return minecraft == null || minecraft.player == null ? ItemStack.EMPTY : CrownHelper.wornCrown(minecraft.player);
    }

    @Override
    protected void layout() {
        stageW = Math.min(width - 16, 600);
        stageH = Math.min(height - 8, 330);
        stageX = (width - stageW) / 2;
        stageY = (height - stageH) / 2;
        top = stageY + 50;
        bottom = stageY + stageH - 46;
        listW = Mth.clamp(stageW * 28 / 100, 120, 160);
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 - 50, stageY + stageH - 22, 100, 20).build());
    }

    @Override
    public void tick() {
        if (crown().isEmpty()) onClose(); // the crown came off
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // Drawn in renderFitted, at this screen's own scale.
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void renderFitted(GuiGraphics g, int mouseX, int mouseY, float partial) {
        hits.clear();
        ItemStack crown = crown();
        List<CrownGems.Socketed> gems = CrownGems.of(crown);
        g.fill(0, 0, width, height, 0xFF0B0A12);
        GuiShapes.glow(g, width / 2f, stageY + stageH * 0.5f, stageW * 0.5f, 0x38342C55, 0x00000000);
        g.drawCenteredString(font, title, width / 2, stageY + 6, GOLD);
        int on = CrownGems.passivesOn(crown).size(), limit = CrownGems.passiveLimit();
        Component subtitle = CrownMoves.progression()
                ? Component.translatable("screen.hypercrown.powers.subtitle", on, limit)
                : Component.translatable("screen.hypercrown.powers.subtitle_open", on, limit);
        g.drawCenteredString(font, subtitle, width / 2, stageY + 18, MUTED);
        List<Component> tooltip = null;
        if (gems.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("screen.hypercrown.powers.no_gems"), width / 2, (top + bottom) / 2, MUTED);
        } else {
            if (selected == null || !CrownGems.has(crown, selected)) {
                CrownGems.Socketed active = CrownGems.active(crown);
                selected = active == null ? gems.get(0).gem() : active.gem();
            }
            tooltip = drawList(g, crown, gems, mouseX, mouseY);
            List<Component> panelTip = hyperswapPage ? drawHyperswap(g, crown, gems, mouseX, mouseY) : drawPanel(g, crown, mouseX, mouseY);
            if (panelTip != null) tooltip = panelTip;
        }
        drawFooter(g);
        super.renderFitted(g, mouseX, mouseY, partial);
        if (tooltip != null) {
            List<FormattedCharSequence> lines = new ArrayList<>();
            for (int i = 0; i < tooltip.size(); i++) {
                if (i == 0) lines.add(tooltip.get(0).getVisualOrderText());
                else lines.addAll(font.split(tooltip.get(i), 220));
            }
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.renderTooltip(font, lines, mouseX, mouseY);
            g.pose().popPose();
        }
    }

    /** The crown's gems, the chosen one framed, each with its moves' pips. Returns the tooltip of the one under the pointer. */
    private @Nullable List<Component> drawList(GuiGraphics g, ItemStack crown, List<CrownGems.Socketed> gems, int mouseX, int mouseY) {
        g.drawString(font, Component.translatable("screen.hypercrown.powers.gems"), stageX, top - 12, GOLD, false);
        int row = Mth.clamp((bottom - top) / (gems.size() + 1), 14, 22);
        List<Component> tip = null;
        for (int i = 0; i < gems.size(); i++) {
            CrownGems.Socketed socketed = gems.get(i);
            CatastropheGem gem = socketed.gem();
            int y = top + i * row, h = row - 1;
            boolean chosen = gem == selected && !hyperswapPage, hover = mouseX >= stageX && mouseX < stageX + listW && mouseY >= y && mouseY < y + h;
            int color = 0xFF000000 | CrownGems.tint(gem);
            g.fill(stageX, y, stageX + listW, y + h, chosen ? GuiShapes.fade(color, 0.28f) : hover ? 0xFF1E1B2E : PANEL);
            frame(g, stageX, y, listW, h, chosen ? GOLD : hover ? 0xFFB4A4D5 : EDGE);
            var item = socketed.enhanced() ? ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(gem) : ModRegistries.CATASTROPHE_GEMS.get(gem);
            // The icon shrinks with the rows when all ten gems have to fit a small window.
            float iconScale = Math.min(1f, (h - 1) / 16f);
            g.pose().pushPose();
            g.pose().translate(stageX + 2, y + (h - 16 * iconScale) / 2f, 0);
            g.pose().scale(iconScale, iconScale, 1);
            g.renderItem(new ItemStack(item.get()), 0, 0);
            g.pose().popPose();
            int pipsW = CrownMoves.COUNT * 5 + 2;
            fitted(g, Component.translatable("item.hypercrown." + gem.id()), stageX + 20, y + (h - 8) / 2, listW - 24 - pipsW,
                    chosen ? 0xFFFFFFFF : TEXT, false);
            int unlocked = CrownMoves.unlocked(crown, gem);
            for (int slot = 0; slot < CrownMoves.COUNT; slot++) {
                int px = stageX + listW - pipsW + slot * 5, py = y + h / 2 - 2;
                boolean made = CrownMoves.move(gem, slot) != null;
                int pip = !made ? 0xFF2C2838 : slot < unlocked ? color : 0xFF4A4460;
                g.fill(px, py, px + 4, py + 4, pip);
                if (made && slot >= unlocked) g.fill(px + 1, py + 1, px + 3, py + 3, 0xFF0B0A12);
            }
            hits.add(new Hit(stageX, y, listW, h, () -> {
                selected = gem;
                hyperswapPage = false;
                confirmSlot = -1;
                click(1.2f);
            }));
            if (hover) tip = List.of(Component.translatable("item.hypercrown." + gem.id()).withColor(CrownGems.tint(gem)),
                    Component.translatable("screen.hypercrown.powers.gem_hint", unlocked, CrownMoves.COUNT));
        }
        // The Hyperswap slot, after the gems (as on the gem bar), a little apart from them.
        int y = top + gems.size() * row + 3, h = row - 1;
        boolean installed = Hyperswap.installed(crown);
        boolean hover = mouseX >= stageX && mouseX < stageX + listW && mouseY >= y && mouseY < y + h;
        int color = rainbow(0);
        g.fill(stageX, y, stageX + listW, y + h, hyperswapPage ? GuiShapes.fade(color, 0.22f) : hover ? 0xFF1E1B2E : PANEL);
        frame(g, stageX, y, listW, h, hyperswapPage ? GOLD : hover ? 0xFFB4A4D5 : EDGE);
        float iconScale = Math.min(1f, (h - 1) / 16f);
        g.pose().pushPose();
        g.pose().translate(stageX + 2, y + (h - 16 * iconScale) / 2f, 0);
        g.pose().scale(iconScale, iconScale, 1);
        g.renderFakeItem(new ItemStack(ModRegistries.HYPERSWAP_MODULE.get()), 0, 0);
        g.pose().popPose();
        int pipsW = CrownMoves.COUNT * 5 + 2;
        fitted(g, Component.translatable("hud.hypercrown.hyperswap"), stageX + 20, y + (h - 8) / 2, listW - 24 - pipsW,
                installed ? hyperswapPage ? 0xFFFFFFFF : TEXT : MUTED, false);
        // A pip a key: lit in the colour of the gem whose move is on it.
        Ability[] keys = Hyperswap.keys(crown);
        for (int slot = 0; slot < CrownMoves.COUNT; slot++) {
            int px = stageX + listW - pipsW + slot * 5, py = y + h / 2 - 2;
            CatastropheGem source = keys[slot] == null ? null : CrownGems.source(keys[slot]);
            g.fill(px, py, px + 4, py + 4, !installed ? 0xFF2C2838 : source == null ? 0xFF4A4460 : 0xFF000000 | CrownGems.tint(source));
            if (installed && source == null) g.fill(px + 1, py + 1, px + 3, py + 3, 0xFF0B0A12);
        }
        hits.add(new Hit(stageX, y, listW, h, () -> {
            hyperswapPage = true;
            confirmSlot = -1;
            click(1.35f);
        }));
        if (hover) tip = List.of(Component.translatable("hud.hypercrown.hyperswap").withColor(color & 0xFFFFFF),
                Component.translatable(installed ? "screen.hypercrown.powers.hyperswap_hint" : "screen.hypercrown.powers.hyperswap_hint_missing"));
        return tip;
    }

    /** A colour going slowly round the rainbow, {@code offset} of the way on: the Hyperswap slot's. */
    private static int rainbow(float offset) {
        return 0xFF000000 | Mth.hsvToRgb(((System.currentTimeMillis() % 6000L) / 6000f + offset) % 1f, 0.5f, 1f);
    }

    /**
     * The Hyperswap slot: without the module, what it does and the button that sets one in; with it, its four keys and
     * every move of the crown's gems to put on them. Returns the tooltip of whatever is under the pointer.
     */
    private @Nullable List<Component> drawHyperswap(GuiGraphics g, ItemStack crown, List<CrownGems.Socketed> gems, int mouseX, int mouseY) {
        int x = stageX + listW + 12, w = stageX + stageW - x;
        g.drawString(font, Component.translatable("hud.hypercrown.hyperswap"), x, top - 12, rainbow(0), false);
        List<Component> tip = null;
        if (!Hyperswap.installed(crown)) {
            int y = top + 2;
            for (FormattedCharSequence line : font.split(Component.translatable("screen.hypercrown.powers.hyperswap_about"), w - 4)) {
                g.drawString(font, line, x, y, TEXT, false);
                y += 10;
            }
            y += 8;
            Item module = ModRegistries.HYPERSWAP_MODULE.get();
            boolean carrying = minecraft.player.getAbilities().instabuild || count(module) > 0;
            int bw = Math.min(w, 220), rowH = 20;
            if (carrying) {
                boolean confirming = confirmSlot == INSTALL && System.currentTimeMillis() - confirmAt < CONFIRM_MS;
                boolean over = mouseX >= x && mouseX < x + bw && mouseY >= y && mouseY < y + rowH;
                g.fill(x, y, x + bw, y + rowH, confirming ? 0xFF3A2E18 : over ? 0xFF2A2440 : 0xFF1E1B2E);
                frame(g, x, y, bw, rowH, confirming || over ? GOLD : 0xFF8F7A4A);
                g.renderFakeItem(new ItemStack(module), x + 2, y + 2);
                Component label = confirming ? Component.translatable("screen.hypercrown.powers.confirm_install", module.getDescription())
                        : Component.translatable("screen.hypercrown.powers.install", module.getDescription());
                fitted(g, label, x + 21, y + 6, bw - 25, confirming ? 0xFFFFE9A5 : TEXT, false);
                hits.add(new Hit(x, y, bw, rowH, this::install));
            } else {
                g.renderFakeItem(new ItemStack(module), x + 2, y + 2);
                fitted(g, Component.translatable("screen.hypercrown.powers.needs", module.getDescription()), x + 21, y + 6, bw - 25, LOCKED, false);
            }
            return null;
        }

        // Its four keys: click one to pick it; the cross clears it.
        g.drawString(font, Component.translatable("screen.hypercrown.powers.hyperswap_keys"), x, top + 2, GOLD, false);
        Ability[] keys = Hyperswap.keys(crown);
        int y = top + 14, rowH = 18;
        pickedKey = Mth.clamp(pickedKey, 0, CrownMoves.COUNT - 1);
        for (int slot = 0; slot < CrownMoves.COUNT; slot++) {
            Ability move = keys[slot];
            boolean picked = slot == pickedKey;
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + rowH - 1;
            int color = move == null ? 0xFF4A4460 : 0xFF000000 | CrownGems.tint(CrownGems.source(move));
            g.fill(x, y, x + w, y + rowH - 1, picked ? GuiShapes.fade(rainbow(slot * 0.25f), 0.2f) : move != null ? GuiShapes.fade(color, 0.12f) : PANEL);
            frame(g, x, y, w, rowH - 1, picked ? GOLD : hover ? 0xFFB4A4D5 : EDGE);
            String key = ClientSetup.MOVE_KEYS.get(slot).getTranslatedKeyMessage().getString();
            key = key.length() <= 3 ? key.toUpperCase(Locale.ROOT) : key.substring(0, 3);
            g.drawString(font, key, x + 5, y + 4, 0xFFFFE9A5, false);
            int nameX = x + 5 + Math.max(12, font.width(key) + 6);
            Component name = move == null ? Component.translatable("hud.hypercrown.hyperswap.empty") : Component.translatable(move.langKey());
            fitted(g, name, nameX, y + 4, w - (nameX - x) - 60, move == null ? 0xFF6E6884 : color, false);
            int keySlot = slot;
            if (move != null) {
                // The cross that clears it.
                int cx = x + w - 14, cy = y + 2;
                boolean overCross = mouseX >= cx && mouseX < cx + 12 && mouseY >= cy && mouseY < cy + 13;
                g.drawString(font, "×", cx + 3, cy + 2, overCross ? 0xFFFF7A7A : 0xFF9C94B4, false);
                hits.add(new Hit(cx, cy, 12, 13, () -> assign(keySlot, null)));
                if (overCross && tip == null) tip = List.of(Component.translatable("screen.hypercrown.powers.clear_key", key));
            }
            hits.add(new Hit(x, y, w, rowH - 1, () -> {
                pickedKey = keySlot;
                click(1.25f);
            }));
            if (hover && tip == null && move != null) tip = List.of(name.copy().withColor(color & 0xFFFFFF),
                    Component.translatable("manual.crown.active." + move.key(), ManualBook.abilityNumbers(move)));
            y += rowH;
        }

        // Every move of the crown's gems, a row a gem: click one to put it on the key picked.
        y += 5;
        String picked = ClientSetup.MOVE_KEYS.get(pickedKey).getTranslatedKeyMessage().getString();
        g.drawString(font, Component.translatable("screen.hypercrown.powers.hyperswap_pick", picked.length() <= 3 ? picked.toUpperCase(Locale.ROOT) : picked),
                x, y, GOLD, false);
        y += 11;
        int cellH = Mth.clamp((bottom - y) / Math.max(1, gems.size()), 9, 14);
        int iconW = cellH + 2, cellW = (w - iconW) / CrownMoves.COUNT;
        for (CrownGems.Socketed socketed : gems) {
            CatastropheGem gem = socketed.gem();
            int color = 0xFF000000 | CrownGems.tint(gem);
            var item = socketed.enhanced() ? ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(gem) : ModRegistries.CATASTROPHE_GEMS.get(gem);
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(cellH / 16f, cellH / 16f, 1);
            g.renderItem(new ItemStack(item.get()), 0, 0);
            g.pose().popPose();
            for (int slot = 0; slot < CrownMoves.COUNT; slot++) {
                Ability move = CrownMoves.move(gem, slot);
                int cx = x + iconW + slot * cellW, cw = cellW - 2;
                boolean open = move != null && Hyperswap.assignable(crown, move);
                boolean hover = mouseX >= cx && mouseX < cx + cw && mouseY >= y && mouseY < y + cellH - 1;
                int on = move == null ? -1 : Hyperswap.keyOf(crown, move);
                g.fill(cx, y, cx + cw, y + cellH - 1, move == null ? 0xFF100F18 : open ? GuiShapes.fade(color, hover ? 0.4f : on >= 0 ? 0.3f : 0.14f) : PANEL);
                if (hover && open) frame(g, cx, y, cw, cellH - 1, GOLD);
                else if (on >= 0) frame(g, cx, y, cw, cellH - 1, color);
                if (move == null) continue;
                // The key it is on, if any, at its right.
                int badge = 0;
                if (on >= 0) {
                    String k = ClientSetup.MOVE_KEYS.get(on).getTranslatedKeyMessage().getString();
                    k = k.length() <= 1 ? k.toUpperCase(Locale.ROOT) : k.substring(0, 1);
                    badge = font.width(k) + 3;
                    g.drawString(font, k, cx + cw - badge, y + (cellH - 9) / 2 + 1, 0xFFFFE9A5, false);
                }
                float textScale = Math.min(1f, (cellH - 2) / 9f);
                g.pose().pushPose();
                g.pose().translate(cx + 2, y + (cellH - 1 - 8 * textScale) / 2f, 0);
                g.pose().scale(textScale, textScale, 1);
                Component name = Component.translatable(move.langKey());
                int room = Math.round((cw - 4 - badge) / textScale);
                fitted(g, name, 0, 0, room, open ? TEXT : LOCKED, false);
                g.pose().popPose();
                if (open) {
                    Ability chosen = move;
                    hits.add(new Hit(cx, y, cw, cellH - 1, () -> assign(pickedKey, chosen)));
                }
                if (hover && tip == null) {
                    List<Component> lines = new ArrayList<>();
                    lines.add(name.copy().withColor(color & 0xFFFFFF));
                    lines.add(Component.translatable("manual.crown.active." + move.key(), ManualBook.abilityNumbers(move)));
                    lines.add(Component.translatable(open ? "screen.hypercrown.powers.hyperswap_put" : "screen.hypercrown.powers.hyperswap_locked", picked));
                    tip = lines;
                }
            }
            y += cellH;
        }
        return tip;
    }

    /** The chosen gem's moves and passives. Returns the tooltip of whatever is under the pointer. */
    private @Nullable List<Component> drawPanel(GuiGraphics g, ItemStack crown, int mouseX, int mouseY) {
        CatastropheGem gem = selected;
        int color = 0xFF000000 | CrownGems.tint(gem);
        int x = stageX + listW + 12, w = stageX + stageW - x;
        List<Component> tip = null;
        g.drawString(font, Component.translatable("item.hypercrown." + gem.id()), x, top - 12, color, false);
        g.drawString(font, Component.translatable("screen.hypercrown.powers.moves"), x, top + 2, GOLD, false);
        int unlocked = CrownMoves.unlocked(crown, gem);
        boolean creative = minecraft.player.getAbilities().instabuild;
        int y = top + 14;
        int rowH = 20;
        for (int slot = 0; slot < CrownMoves.COUNT; slot++) {
            Ability move = CrownMoves.move(gem, slot);
            boolean open = slot < unlocked;
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + rowH - 1;
            g.fill(x, y, x + w, y + rowH - 1, open && move != null ? GuiShapes.fade(color, 0.16f) : PANEL);
            frame(g, x, y, w, rowH - 1, hover ? 0xFFB4A4D5 : EDGE);
            String key = ClientSetup.MOVE_KEYS.get(slot).getTranslatedKeyMessage().getString();
            key = key.length() <= 3 ? key.toUpperCase(Locale.ROOT) : key.substring(0, 3);
            g.drawString(font, key, x + 5, y + 5, move == null ? 0xFF5E5872 : 0xFFFFE9A5, false);
            int nameX = x + 5 + Math.max(12, font.width(key) + 6);
            Component name = Component.translatable(CrownMoves.langKey(gem, slot));
            // The state, or the button that unlocks it, on the right.
            int stateW = Math.min(170, w / 2);
            int sx = x + w - stateW - 2;
            fitted(g, name, nameX, y + 5, sx - nameX - 4, move == null ? 0xFF6E6884 : open ? TEXT : 0xFFB8B0CC, false);
            if (move == null) {
                rightText(g, Component.translatable("screen.hypercrown.powers.not_made"), x + w - 6, y + 5, 0xFF5E5872);
            } else if (open) {
                rightText(g, Component.translatable(slot == 0 ? "screen.hypercrown.powers.always" : "screen.hypercrown.powers.unlocked"), x + w - 6, y + 5, READY);
            } else {
                int tier = CrownMoves.tier(slot);
                Item upgrader = ModRegistries.upgrader(tier);
                boolean next = slot == unlocked;
                boolean carrying = creative || count(upgrader) > 0;
                if (next && carrying) {
                    boolean confirming = confirmSlot == slot && System.currentTimeMillis() - confirmAt < CONFIRM_MS;
                    boolean over = mouseX >= sx && mouseX < sx + stateW && mouseY >= y + 1 && mouseY < y + rowH - 2;
                    g.fill(sx, y + 1, sx + stateW, y + rowH - 2, confirming ? 0xFF3A2E18 : over ? 0xFF2A2440 : 0xFF1E1B2E);
                    frame(g, sx, y + 1, stateW, rowH - 3, confirming || over ? GOLD : 0xFF8F7A4A);
                    g.pose().pushPose();
                    g.pose().translate(sx + 2, y + 2, 0);
                    g.pose().scale(0.95f, 0.95f, 1);
                    g.renderItem(new ItemStack(upgrader), 0, 0);
                    g.pose().popPose();
                    Component label = confirming ? Component.translatable("screen.hypercrown.powers.confirm", upgrader.getDescription())
                            : Component.translatable("screen.hypercrown.powers.unlock", upgrader.getDescription());
                    fitted(g, label, sx + 20, y + 5, stateW - 24, confirming ? 0xFFFFE9A5 : TEXT, false);
                    int unlockSlot = slot;
                    hits.add(new Hit(sx, y + 1, stateW, rowH - 3, () -> unlock(gem, unlockSlot)));
                } else {
                    Component needs = next ? Component.translatable("screen.hypercrown.powers.needs", upgrader.getDescription())
                            : Component.translatable("screen.hypercrown.powers.after", upgrader.getDescription());
                    g.renderItem(new ItemStack(upgrader), sx + 2, y + 1);
                    fitted(g, needs, sx + 20, y + 5, stateW - 24, LOCKED, false);
                    lock(g, x + w - 9, y + 5);
                }
            }
            if (hover && tip == null) {
                tip = new ArrayList<>();
                tip.add(name.copy().withColor(color & 0xFFFFFF));
                if (move == null) tip.add(Component.translatable("screen.hypercrown.powers.not_made_hint"));
                else tip.add(Component.translatable("manual.crown.active." + move.key(), ManualBook.abilityNumbers(move)));
            }
            y += rowH;
        }

        // Its passives: each a toggle, on or off; the limit counts across the whole crown.
        y += 6;
        List<Ability> passivesOn = CrownGems.passivesOn(crown);
        int limit = CrownGems.passiveLimit();
        g.drawString(font, Component.translatable("screen.hypercrown.powers.passives", passivesOn.size(), limit), x, y, GOLD, false);
        y += 12;
        List<Ability> passives = CrownGems.grant(gem).passives();
        int chipW = (w - 4) / 2;
        for (int i = 0; i < passives.size(); i++) {
            Ability passive = passives.get(i);
            int cx = x + (i % 2) * (chipW + 4), cy = y + (i / 2) * 22;
            boolean isOn = passivesOn.contains(passive);
            boolean hover = mouseX >= cx && mouseX < cx + chipW && mouseY >= cy && mouseY < cy + 20;
            g.fill(cx, cy, cx + chipW, cy + 20, isOn ? 0xFF2A2440 : hover ? 0xFF1E1B2E : PANEL);
            frame(g, cx, cy, chipW, 20, isOn ? GOLD : hover ? 0xFFB4A4D5 : EDGE);
            // A box ticked when on.
            g.fill(cx + 5, cy + 6, cx + 13, cy + 14, isOn ? 0xFFFFE9A5 : 0xFF4A4460);
            g.fill(cx + 6, cy + 7, cx + 12, cy + 13, isOn ? GuiShapes.fade(color, 1f) : 0xFF0B0A12);
            fitted(g, Component.translatable(passive.langKey()), cx + 18, cy + 6, chipW - 22, isOn ? 0xFFFFE9A5 : hover ? TEXT : MUTED, false);
            hits.add(new Hit(cx, cy, chipW, 20, () -> toggle(passive)));
            if (hover && tip == null) tip = List.of(Component.translatable(passive.langKey()).withColor(color & 0xFFFFFF),
                    Component.translatable("manual.crown.passive." + passive.key(), ManualBook.abilityNumbers(passive)),
                    Component.translatable(isOn ? "screen.hypercrown.powers.passive_on" : "screen.hypercrown.powers.passive_off"));
        }
        return tip;
    }

    /** At the bottom: the server's last answer (or a hint), and the Crown Upgraders you carry. */
    private void drawFooter(GuiGraphics g) {
        int y = bottom + 6;
        boolean fresh = notice != null && System.currentTimeMillis() - noticeAt < NOTICE_MS;
        Component line = fresh ? notice : Component.translatable("screen.hypercrown.powers.hint");
        fitted(g, line, width / 2, y, stageW - 8, fresh ? TEXT : 0xFF8F88A8, true);
        if (!CrownMoves.progression()) return;
        // What you carry, at the left of the Done button.
        int x = stageX;
        for (int tier = 1; tier <= 3; tier++) {
            Item upgrader = ModRegistries.upgrader(tier);
            g.renderItem(new ItemStack(upgrader), x, stageY + stageH - 20);
            String count = "×" + count(upgrader);
            g.drawString(font, count, x + 17, stageY + stageH - 15, count(upgrader) > 0 ? TEXT : 0xFF5E5872, false);
            x += 22 + font.width(count);
        }
        if (!Hyperswap.installed(crown())) {
            Item module = ModRegistries.HYPERSWAP_MODULE.get();
            g.renderFakeItem(new ItemStack(module), x, stageY + stageH - 20);
            String count = "×" + count(module);
            g.drawString(font, count, x + 17, stageY + stageH - 15, count(module) > 0 ? TEXT : 0xFF5E5872, false);
        }
    }

    // ------------------------------------------------------------------ actions

    /** The module's install button: the first click asks, the second (within a few seconds) sets it in. */
    private void install() {
        long now = System.currentTimeMillis();
        if (confirmSlot == INSTALL && now - confirmAt < CONFIRM_MS) {
            confirmSlot = -1;
            PacketDistributor.sendToServer(CrownPowersPayload.install());
            click(0.8f);
        } else {
            confirmSlot = INSTALL;
            confirmAt = now;
            click(1.4f);
        }
    }

    /** Puts a move on one of the Hyperswap slot's keys (null clears it); the next key is picked after. */
    private void assign(int slot, @Nullable Ability move) {
        PacketDistributor.sendToServer(CrownPowersPayload.assign(slot, move == null ? null : move.key()));
        if (move != null) pickedKey = (slot + 1) % CrownMoves.COUNT;
        click(move == null ? 0.9f : 1.5f);
    }

    /** A locked move's button: the first click asks, the second (within a few seconds) spends the upgrader. */
    private void unlock(CatastropheGem gem, int slot) {
        long now = System.currentTimeMillis();
        if (confirmSlot == slot && now - confirmAt < CONFIRM_MS) {
            confirmSlot = -1;
            PacketDistributor.sendToServer(CrownPowersPayload.unlock(gem.ordinal(), slot));
            click(0.8f);
        } else {
            confirmSlot = slot;
            confirmAt = now;
            click(1.4f);
        }
    }

    /** Turns a passive on or off; turning one on with the crown's limit reached asks for another to be turned off first. */
    private void toggle(Ability passive) {
        ItemStack crown = crown();
        List<Ability> on = new ArrayList<>(CrownGems.passivesOn(crown));
        if (on.contains(passive)) {
            on.remove(passive);
        } else {
            if (on.size() >= CrownGems.passiveLimit()) {
                notice = Component.translatable("message.hypercrown.powers.full", CrownGems.passiveLimit());
                noticeAt = System.currentTimeMillis();
                click(0.6f);
                return;
            }
            on.add(passive);
        }
        PacketDistributor.sendToServer(CrownPowersPayload.passives(on.stream().map(Ability::key).toList()));
        click(1.3f);
    }

    @Override
    protected boolean fittedMouseClicked(double mouseX, double mouseY, int button) {
        if (super.fittedMouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0) return false;
        for (Hit hit : List.copyOf(hits)) {
            if (hit.contains(mouseX, mouseY)) {
                hit.action().run();
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ helpers

    private int count(Item item) {
        int n = 0;
        var inventory = minecraft.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) if (inventory.getItem(i).is(item)) n += inventory.getItem(i).getCount();
        return n;
    }

    private void click(float pitch) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, pitch, 0.5f));
    }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    /** A small padlock. */
    private static void lock(GuiGraphics g, int x, int y) {
        g.fill(x + 1, y, x + 5, y + 1, LOCKED);
        g.fill(x + 1, y, x + 2, y + 3, LOCKED);
        g.fill(x + 4, y, x + 5, y + 3, LOCKED);
        g.fill(x, y + 3, x + 6, y + 8, LOCKED);
        g.fill(x + 2, y + 5, x + 4, y + 6, 0xFF0B0A12);
    }

    private void rightText(GuiGraphics g, Component text, int right, int y, int color) {
        g.drawString(font, text, right - font.width(text), y, color, false);
    }

    /** Text squeezed to fit a width if it is too long. */
    private void fitted(GuiGraphics g, Component text, int x, int y, int maxWidth, int color, boolean centered) {
        int w = font.width(text);
        float scale = w > maxWidth && maxWidth > 0 ? maxWidth / (float) w : 1f;
        g.pose().pushPose();
        g.pose().translate(x, y + (1 - scale) * 4, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, centered ? -w / 2 : 0, 0, color, false);
        g.pose().popPose();
    }
}
