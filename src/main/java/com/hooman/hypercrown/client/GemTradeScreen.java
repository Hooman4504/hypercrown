package com.hooman.hypercrown.client;

import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.hypercrown.network.TradeActionPayload;
import com.hooman.hypercrown.network.TradeStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * The gem trade window (see {@code GemTrades}): your gems on the left to pick one from, the other player's pick on the
 * right, both offers side by side in the middle with their quality, and Confirm / Cancel. The server keeps the state;
 * this only shows it and sends what is clicked. Closing it cancels the trade.
 */
public final class GemTradeScreen extends Screen {
    private static final int W = 300, H = 176, CELL = 22;
    private static final int PANEL = 0xF0141019, EDGE = 0xFF5A3F7A, EDGE_LIGHT = 0xFF9C7AD0, TEXT = 0xFFEDE6F7, MUTED = 0xFF9A8FAE,
            GOOD = 0xFF6FE39A, BAD = 0xFFFF6A6A, PICK = 0xFFF2C14E;

    private TradeStatePayload state;
    private boolean closingByServer;
    private @Nullable Button confirm;
    private final long opened = System.currentTimeMillis();

    private GemTradeScreen(TradeStatePayload state) {
        super(Component.translatable("screen.hypercrown.trade.title"));
        this.state = state;
    }

    /** A new state from the server: opens the window, updates it, or closes it. */
    public static void update(TradeStatePayload state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof GemTradeScreen screen) {
            if (!state.open()) {
                screen.closingByServer = true;
                screen.onClose();
                return;
            }
            screen.state = state;
            screen.refreshButtons();
        } else if (state.open()) {
            mc.setScreen(new GemTradeScreen(state));
        }
    }

    @Override
    protected void init() {
        int x = left(), y = top();
        confirm = addRenderableWidget(Button.builder(Component.empty(), b -> send(TradeActionPayload.CONFIRM, 0))
                .bounds(x + W / 2 - 104, y + H - 28, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.hypercrown.trade.cancel"), b -> onClose())
                .bounds(x + W / 2 + 4, y + H - 28, 100, 20).build());
        refreshButtons();
    }

    private void refreshButtons() {
        if (confirm == null) return;
        boolean ready = state.picked() >= 0 && !state.theirs().isEmpty() && sameQuality();
        confirm.active = ready;
        confirm.setMessage(Component.translatable(state.confirmed() ? "screen.hypercrown.trade.unconfirm" : "screen.hypercrown.trade.confirm"));
    }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2; }

    private ItemStack mine() {
        int at = state.slots().indexOf(state.picked());
        return at < 0 ? ItemStack.EMPTY : state.gems().get(at);
    }

    private boolean sameQuality() {
        ItemStack mine = mine(), theirs = state.theirs();
        return mine.isEmpty() || theirs.isEmpty() || GemQuality.of(mine) == GemQuality.of(theirs);
    }

    private static void send(int action, int slot) {
        PacketDistributor.sendToServer(new TradeActionPayload(action, slot));
    }

    @Override
    public void onClose() {
        if (!closingByServer) send(TradeActionPayload.CANCEL, 0);
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0x99000000);
        int x = left(), y = top();
        g.fill(x - 2, y - 2, x + W + 2, y + H + 2, EDGE);
        g.fill(x - 1, y - 1, x + W + 1, y, EDGE_LIGHT);
        g.fill(x, y, x + W, y + H, PANEL);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int slot = gemAt(mouseX, mouseY);
        if (slot != Integer.MIN_VALUE) {
            send(TradeActionPayload.PICK, slot == state.picked() ? -1 : slot);
            Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                    net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_HIT, 1.4f));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** The inventory slot of the gem under the mouse in your list, or MIN_VALUE. */
    private int gemAt(double mouseX, double mouseY) {
        int gx = left() + 10, gy = top() + 34;
        for (int i = 0; i < state.slots().size(); i++) {
            int cx = gx + (i % 3) * CELL, cy = gy + (i / 3) * CELL;
            if (mouseX >= cx && mouseX < cx + CELL - 2 && mouseY >= cy && mouseY < cy + CELL - 2) return state.slots().get(i);
        }
        return Integer.MIN_VALUE;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial); // the backdrop, the panel and the buttons
        int x = left(), y = top();
        float t = (System.currentTimeMillis() - opened) / 1000f;
        g.drawCenteredString(font, Component.translatable("screen.hypercrown.trade.with", state.other()), x + W / 2, y + 8, TEXT);

        // Your gems, to pick from.
        g.drawString(font, Component.translatable("screen.hypercrown.trade.your_gems"), x + 10, y + 22, MUTED, false);
        int gx = x + 10, gy = y + 34;
        ItemStack hovered = ItemStack.EMPTY;
        for (int i = 0; i < state.slots().size(); i++) {
            int cx = gx + (i % 3) * CELL, cy = gy + (i / 3) * CELL;
            boolean picked = state.slots().get(i) == state.picked();
            boolean over = mouseX >= cx && mouseX < cx + CELL - 2 && mouseY >= cy && mouseY < cy + CELL - 2;
            g.fill(cx, cy, cx + CELL - 2, cy + CELL - 2, picked ? 0x80F2C14E : over ? 0x50FFFFFF : 0x30FFFFFF);
            if (picked) outline(g, cx, cy, CELL - 2, CELL - 2, PICK);
            g.renderItem(state.gems().get(i), cx + 2, cy + 2);
            if (over) hovered = state.gems().get(i);
        }
        if (state.slots().isEmpty()) g.drawString(font, Component.translatable("screen.hypercrown.trade.no_gems"), gx, gy + 4, MUTED, false);

        // The two offers, facing each other.
        int ox = x + 86, oy = y + 26, ow = W - 96;
        offer(g, ox, oy, ow / 2 - 4, mine(), Component.translatable("screen.hypercrown.trade.you"), state.confirmed(), t);
        offer(g, ox + ow / 2 + 4, oy, ow / 2 - 4, state.theirs(), state.other(), state.theyConfirmed(), t + 0.5f);
        // The arrows between them.
        int ax = ox + ow / 2, ay = oy + 40;
        float swing = Mth.sin(t * 3f) * 1.5f;
        g.drawCenteredString(font, "⇄", ax, ay + Math.round(swing), PICK);

        // What is holding it up.
        Component status;
        int color = MUTED;
        if (!sameQuality()) { status = Component.translatable("screen.hypercrown.trade.quality"); color = BAD; }
        else if (state.picked() < 0) status = Component.translatable("screen.hypercrown.trade.pick");
        else if (state.theirs().isEmpty()) status = Component.translatable("screen.hypercrown.trade.waiting_pick", state.other());
        else if (state.confirmed() && !state.theyConfirmed()) status = Component.translatable("screen.hypercrown.trade.waiting_confirm", state.other());
        else if (state.theyConfirmed() && !state.confirmed()) { status = Component.translatable("screen.hypercrown.trade.they_confirmed", state.other()); color = GOOD; }
        else status = Component.translatable("screen.hypercrown.trade.ready");
        g.drawCenteredString(font, status, ox + ow / 2, y + H - 44, color);

        if (!hovered.isEmpty()) g.renderTooltip(font, hovered, mouseX, mouseY);
    }

    /** One side's offer: the gem large, its name and quality, a tick when confirmed. */
    private void offer(GuiGraphics g, int x, int y, int w, ItemStack gem, Component who, boolean confirmed, float t) {
        int h = 96;
        g.fill(x, y, x + w, y + h, confirmed ? 0x402E8B57 : 0x40FFFFFF);
        outline(g, x, y, w, h, confirmed ? GOOD : 0xFF3A2F4A);
        g.drawCenteredString(font, who, x + w / 2, y + 5, confirmed ? GOOD : TEXT);
        if (gem.isEmpty()) {
            g.drawCenteredString(font, "?", x + w / 2, y + 38, MUTED);
        } else {
            float bob = Mth.sin(t * 2.4f) * 2f;
            g.pose().pushPose();
            g.pose().translate(x + w / 2f - 16, y + 22 + bob, 0);
            g.pose().scale(2, 2, 1);
            g.renderItem(gem, 0, 0);
            g.pose().popPose();
            var lines = font.split(gem.getHoverName(), w - 6);
            int ly = y + 60;
            for (int i = 0; i < Math.min(2, lines.size()); i++, ly += 10) g.drawCenteredString(font, lines.get(i), x + w / 2, ly, TEXT);
            g.drawCenteredString(font, GemQuality.of(gem).label(), x + w / 2, y + h - 12, TEXT);
        }
        if (confirmed) g.drawString(font, "✔", x + w - 10, y + 4, GOOD, false);
    }

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }
}
