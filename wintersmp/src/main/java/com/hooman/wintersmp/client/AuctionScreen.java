package com.hooman.wintersmp.client;

import com.hooman.wintersmp.combat.Combat;
import com.hooman.wintersmp.network.AuctionActionPayload;
import com.hooman.wintersmp.network.AuctionStatePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.UUID;

/**
 * The auction, for leaders and anyone watching ({@code /auction}): the player up for bids in the middle, with the bid
 * and the clock; each team down one side, with its leader, budget, what it can still bid and who it has drafted. A leader
 * gets bid buttons; a leader or an operator, with no one up, the list of players still unsold to put one up.
 */
public final class AuctionScreen extends Screen {
    private static final int ROWS = 6;
    /** The teams' panels and the middle column, sized to the window: 150 and 220 wide where there's room. */
    private int side = 150, centre = 220;
    private EditBox amount;
    private int scroll;

    public AuctionScreen() {
        super(Component.translatable("screen.wintersmp.auction"));
    }

    @Override
    protected void init() {
        boolean typing = amount != null && amount.isFocused();
        String typed = amount == null ? "" : amount.getValue();
        AuctionStatePayload state = WinterClient.auction;
        int cx = width / 2;
        side = Math.max(90, Math.min(150, (width - 24 - 200) / 2));
        centre = Math.max(160, Math.min(220, width - 2 * side - 24));
        amount = null;
        if (state == null) return;
        int y = 118;
        if (state.lot().isPresent() && state.leads() >= 0) {
            AuctionStatePayload.LotView lot = state.lot().get();
            int min = lot.minimum();
            int[] bids = {min, min + 5 * state.minRaise(), min + 10 * state.minRaise()};
            int x = cx - centre / 2, w = (centre - 8) / 3;
            for (int i = 0; i < bids.length; i++) {
                int bid = bids[i];
                addRenderableWidget(Button.builder(Component.translatable("screen.wintersmp.bid", bid), b -> send(true, bid, lot.player()))
                        .bounds(x + i * (w + 4), y, w, 20).build());
            }
            amount = new EditBox(font, x, y + 24, centre - 80, 20, Component.translatable("screen.wintersmp.amount"));
            amount.setFilter(s -> s.matches("\\d{0,7}"));
            amount.setValue(typed);
            amount.setHint(Component.translatable("screen.wintersmp.amount").withStyle(ChatFormatting.DARK_GRAY));
            addRenderableWidget(amount);
            if (typing) setFocused(amount);
            addRenderableWidget(Button.builder(Component.translatable("screen.wintersmp.bid_typed"), b -> {
                if (!amount.getValue().isEmpty()) send(true, Integer.parseInt(amount.getValue()), lot.player());
            }).bounds(x + centre - 72, y + 24, 72, 20).build());
        }
        if (state.open() && state.lot().isEmpty() && state.canPutUp()) {
            List<AuctionStatePayload.PickView> pool = state.pool();
            scroll = Math.max(0, Math.min(scroll, pool.size() - ROWS));
            for (int i = 0; i < Math.min(ROWS, pool.size() - scroll); i++) {
                AuctionStatePayload.PickView pick = pool.get(scroll + i);
                addRenderableWidget(Button.builder(Component.translatable("screen.wintersmp.put_up"), b -> send(false, 0, pick.player()))
                        .bounds(cx + centre / 2 - 60, 60 + i * 22, 60, 20).build());
            }
        }
    }

    /** New state from the server: rebuild the buttons. */
    void refresh() {
        clearWidgets();
        init();
    }

    private void send(boolean bid, int amount, UUID who) {
        PacketDistributor.sendToServer(new AuctionActionPayload(bid, amount, who == null ? new UUID(0, 0) : who));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll -= (int) Math.signum(dy);
        refresh();
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        AuctionStatePayload state = WinterClient.auction;
        int cx = width / 2;
        g.drawCenteredString(font, title.copy().withStyle(ChatFormatting.BOLD), cx, 8, 0xFFFFD86B);
        if (state == null) {
            g.drawCenteredString(font, Component.translatable("screen.wintersmp.waiting"), cx, height / 2, 0xFFAAAAAA);
            return;
        }
        g.drawCenteredString(font, Component.translatable(state.open() ? "screen.wintersmp.open" : "screen.wintersmp.closed"), cx, 20,
                state.open() ? 0xFF7CFC9A : 0xFFAAAAAA);
        for (int i = 0; i < state.teams().size(); i++) team(g, state, i, i == 0 ? 8 : width - 8 - side, 36);

        int x = cx - centre / 2;
        if (state.lot().isPresent()) lot(g, state, state.lot().get(), x, 36);
        else if (state.open() && state.canPutUp()) {
            g.drawString(font, Component.translatable("screen.wintersmp.unsold", state.pool().size()), x, 42, 0xFFFFFFFF, true);
            for (int i = 0; i < Math.min(ROWS, state.pool().size() - scroll); i++) {
                AuctionStatePayload.PickView pick = state.pool().get(scroll + i);
                int y = 60 + i * 22;
                g.fill(x, y, x + centre, y + 20, 0x60000000);
                face(g, pick.player(), pick.name(), x + 2, y + 2, 16);
                g.drawString(font, pick.name(), x + 22, y + 6, 0xFFFFFFFF, true);
                g.drawString(font, "$" + pick.value(), x + centre - 100, y + 6, 0xFFFFD86B, true);
            }
            if (state.pool().isEmpty()) g.drawCenteredString(font, Component.translatable("screen.wintersmp.all_drafted"), cx, 70, 0xFFAAAAAA);
        } else {
            g.drawCenteredString(font, Component.translatable(state.open() ? "screen.wintersmp.nobody_up" : "screen.wintersmp.not_open"), cx, 70, 0xFFAAAAAA);
            g.drawCenteredString(font, Component.translatable("screen.wintersmp.unsold", state.pool().size()), cx, 84, 0xFF888888);
        }
        if (state.leads() >= 0) {
            AuctionStatePayload.TeamView mine = state.teams().get(state.leads());
            g.drawCenteredString(font, Component.translatable("screen.wintersmp.you_lead", Component.literal(mine.name()).withColor(mine.color())),
                    cx, height - 14, 0xFFCCCCCC);
        }
    }

    private void lot(GuiGraphics g, AuctionStatePayload state, AuctionStatePayload.LotView lot, int x, int y) {
        g.fill(x, y, x + centre, y + 76, 0x80000000);
        face(g, lot.player(), lot.name(), x + 6, y + 6, 32);
        g.drawString(font, Component.literal(lot.name()).withStyle(ChatFormatting.BOLD), x + 46, y + 8, 0xFFFFFFFF, true);
        g.drawString(font, Component.translatable("screen.wintersmp.value", lot.value()), x + 46, y + 22, 0xFFAAAAAA, true);
        Component bid = lot.bidder() < 0 ? Component.translatable("screen.wintersmp.no_bids", lot.minimum())
                : Component.translatable("screen.wintersmp.high_bid", lot.bid(),
                        Component.literal(state.teams().get(lot.bidder()).name()).withColor(state.teams().get(lot.bidder()).color()));
        g.drawString(font, bid, x + 6, y + 46, 0xFFFFD86B, true);
        int left = (int) Math.max(0, lot.ticksLeft() - (Combat.ClientClock.now() - WinterClient.auctionAt));
        float part = Math.min(1f, left / (float) Math.max(1, lot.ticksTotal()));
        int barColor = left < 200 ? 0xFFFF5555 : 0xFFFFD86B;
        g.fill(x + 6, y + 62, x + centre - 6, y + 68, 0xFF333333);
        g.fill(x + 6, y + 62, x + 6 + Math.round((centre - 12) * part), y + 68, barColor);
        g.drawString(font, (left + 19) / 20 + "s", x + centre - 28, y + 8, barColor, true);
    }

    private void team(GuiGraphics g, AuctionStatePayload state, int i, int x, int y) {
        AuctionStatePayload.TeamView team = state.teams().get(i);
        int bottom = Math.min(height - 24, y + 70 + team.members().size() * 10 + 10);
        g.fill(x, y, x + side, bottom, 0x80000000);
        g.fill(x, y, x + side, y + 2, 0xFF000000 | team.color());
        g.drawString(font, Component.literal(team.name()).withStyle(ChatFormatting.BOLD).withColor(team.color()), x + 6, y + 6, 0xFFFFFFFF, true);
        g.drawString(font, Component.translatable("screen.wintersmp.leader", team.leader().isEmpty() ? "-" : team.leader()), x + 6, y + 18, 0xFFDDDDDD, true);
        g.drawString(font, Component.translatable("screen.wintersmp.budget", team.budget()), x + 6, y + 30, 0xFFFFD86B, true);
        g.drawString(font, team.placesLeft() > 0 ? Component.translatable("screen.wintersmp.can_bid", team.maxBid())
                : Component.translatable("screen.wintersmp.full"), x + 6, y + 42, 0xFFAAAAAA, true);
        g.drawString(font, Component.translatable("screen.wintersmp.places", team.placesLeft()), x + 6, y + 54, 0xFFAAAAAA, true);
        int row = y + 70;
        for (String member : team.members()) {
            if (row > bottom - 10) break;
            g.drawString(font, member, x + 10, row, 0xFFFFFFFF, true);
            row += 10;
        }
    }

    /** A player's face: their skin if they're online, otherwise the default skin for their id. */
    private void face(GuiGraphics g, UUID player, String name, int x, int y, int size) {
        Minecraft mc = Minecraft.getInstance();
        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(player);
        ResourceLocation skin = info != null ? info.getSkin().texture() : DefaultPlayerSkin.get(player).texture();
        PlayerFaceRenderer.draw(g, skin, x, y, size);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
