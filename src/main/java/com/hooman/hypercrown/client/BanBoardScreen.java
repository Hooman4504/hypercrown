package com.hooman.hypercrown.client;

import com.hooman.hypercrown.ban.Ban;
import com.hooman.hypercrown.ban.BanAction;
import com.hooman.hypercrown.ban.BanRecord;
import com.hooman.hypercrown.ban.BanState;
import com.hooman.hypercrown.ban.BanTarget;
import com.hooman.hypercrown.ban.BanText;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The ban board ({@code /bans}): the votes open, with buttons to vote; everything banned, until when, by what vote and
 * why, with a button to call a vote to lift it; the recent history; and, at the bottom, calling a vote on the held
 * item or its mod, for one of the lengths on offer, with a reason. The rules in force are spelled out at the top, and
 * the line at the bottom says when this player can next call a vote, or why they can't.
 */
public final class BanBoardScreen extends FittedScreen {
    private static final int BG = 0xFF0B0A12, PANEL = 0xFF14131F, PANEL_HI = 0xFF1E1B2E, EDGE = 0xFF3A3550, GOLD = 0xFFE9B95E,
            TEXT = 0xFFE8E2F3, MUTED = 0xFF9C94B4, RED = 0xFFFF5A52, GREEN = 0xFF5FD38A, YELLOW = 0xFFF2C14E;
    private static final int ROW = 30, LINE = 11, CALL_H = 88;

    /** Kept while the game runs, so closing and reopening the board doesn't lose a reason being typed. */
    private static String reason = "";
    private static int chosenHours = Integer.MIN_VALUE;
    private static Mode mode = Mode.ITEM;
    /** Whether the vote being set up is to ban it only from crafting (it can still be used), not from use. */
    private static boolean craftOnly;
    /** Which of the held item's tags the Tag choice is on (clicking it again moves to the next). */
    private static int tagIndex;

    private EditBox reasonBox;
    private int left, right, top, listTop, listBottom, callTop;
    private double scroll;
    private int contentHeight;
    private final List<Hit> hits = new ArrayList<>();
    private Component notice = Component.empty();
    private long noticeAt;

    private record Hit(int x0, int y0, int x1, int y1, Runnable action, Component tip) {
        boolean in(double x, double y) { return x >= x0 && x < x1 && y >= y0 && y < y1; }
    }

    public BanBoardScreen() {
        super(Component.translatable("screen.hypercrown.bans.title"));
    }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof BanBoardScreen board) board.refresh();
        else mc.setScreen(new BanBoardScreen());
    }

    /** For screenshots: which choice the "Call a vote" panel is on (ITEM, TAG, SET or MOD). */
    public static void previewChoice(String choice) {
        mode = Mode.valueOf(choice);
    }

    /** For screenshots: set up a vote on a crafting ban, or on a ban on use. */
    public static void previewCraftOnly(boolean craft) {
        craftOnly = craft;
    }

    void refresh() {
        Component received = BanClient.state().notice();
        if (!received.getString().isEmpty()) {
            notice = received;
            noticeAt = Util.getMillis();
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override protected int minWidth() { return 340; }

    @Override protected int minHeight() { return 220; }

    @Override
    protected void layout() {
        int w = Math.min(width - 16, 470);
        left = (width - w) / 2;
        right = left + w;
        top = 8;
        listTop = top + 34;
        callTop = height - 8 - CALL_H;
        listBottom = callTop - 6;
        reasonBox = new EditBox(font, left + 8, callTop + 53, w - 16, 14, Component.translatable("screen.hypercrown.bans.reason"));
        reasonBox.setMaxLength(80);
        reasonBox.setValue(reason);
        reasonBox.setResponder(text -> reason = text);
        reasonBox.setHint(Component.translatable("screen.hypercrown.bans.reason").withStyle(ChatFormatting.DARK_GRAY));
        addRenderableWidget(reasonBox);
        refresh();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // Drawn in renderFitted, at this screen's own scale.
    }

    @Override
    protected void renderFitted(GuiGraphics g, int mouseX, int mouseY, float partial) {
        BanState state = BanClient.state();
        long now = BanClient.now();
        hits.clear();
        g.fill(0, 0, width, height, BG);
        GuiShapes.glow(g, width / 2f, 20, width * 0.45f, 0x30E9B95E, 0x00000000);

        g.drawCenteredString(font, title, width / 2, top, GOLD);
        int lineY = top + 12;
        for (var line : font.split(rulesLine(state), right - left - 8)) {
            g.drawCenteredString(font, line, width / 2, lineY, MUTED);
            lineY += 10;
        }
        if (!state.rules().enabled()) {
            g.drawCenteredString(font, Component.translatable("screen.hypercrown.bans.off"), width / 2, lineY, RED);
            lineY += 10;
        }
        listTop = Math.max(top + 34, lineY + 8);

        // The lists, scrolled.
        scissor(g, left, listTop, right, listBottom);
        int y = listTop - (int) scroll;
        y = heading(g, y, Component.translatable("screen.hypercrown.bans.votes", state.votes().size()));
        if (state.votes().isEmpty()) {
            g.drawString(font, Component.translatable("screen.hypercrown.bans.no_votes"), left + 6, y + 2, MUTED, false);
            y += LINE + 4;
        }
        for (BanState.VoteView vote : state.votes()) {
            drawVote(g, vote, state, y, now, mouseX, mouseY);
            y += ROW + 3;
        }
        y += 6;
        y = heading(g, y, Component.translatable("screen.hypercrown.bans.banned", state.bans().size()));
        if (state.bans().isEmpty()) {
            g.drawString(font, Component.translatable("screen.hypercrown.bans.none"), left + 6, y + 2, MUTED, false);
            y += LINE + 4;
        }
        for (Ban ban : state.bans()) {
            drawBan(g, ban, state, y, now, mouseX, mouseY);
            y += ROW + 3;
        }
        y += 6;
        if (!state.history().isEmpty()) {
            y = heading(g, y, Component.translatable("screen.hypercrown.bans.history"));
            for (BanRecord record : state.history()) {
                g.drawString(font, fit(Component.literal(BanClient.dateTime(record.at()) + "  ").withStyle(ChatFormatting.DARK_GRAY)
                        .append(historyLine(record).copy().withStyle(ChatFormatting.GRAY)), right - left - 12), left + 6, y, MUTED, false);
                y += LINE;
            }
        }
        contentHeight = y + (int) scroll - listTop;
        g.disableScissor();
        // Hits outside the visible part of the list don't count.
        hits.removeIf(hit -> hit.y1 <= listTop || hit.y0 >= listBottom);
        if (contentHeight > listBottom - listTop) {
            int track = listBottom - listTop;
            int thumb = Math.max(16, track * track / contentHeight);
            int at = listTop + (int) ((track - thumb) * (scroll / (contentHeight - track)));
            g.fill(right + 3, listTop, right + 5, listBottom, 0x40FFFFFF);
            g.fill(right + 3, at, right + 5, at + thumb, 0xC0E9B95E);
        }

        drawCall(g, state, now, mouseX, mouseY);
        super.renderFitted(g, mouseX, mouseY, partial);

        for (Hit hit : hits)
            if (hit.in(mouseX, mouseY) && !hit.tip.getString().isEmpty()) {
                g.renderTooltip(font, font.split(hit.tip, 220), mouseX, mouseY);
                break;
            }
    }

    private Component rulesLine(BanState state) {
        BanState.Rules r = state.rules();
        if (!r.votes()) return Component.translatable("screen.hypercrown.bans.rules_admin");
        return Component.translatable("screen.hypercrown.bans.rules", r.voteMinutes(), Math.round(r.passShare() * 100), r.needed(), r.online(),
                r.proposalCooldownHours());
    }

    private int heading(GuiGraphics g, int y, Component text) {
        g.drawString(font, text, left + 2, y, GOLD, false);
        g.fill(left + 2 + font.width(text) + 6, y + 4, right - 2, y + 5, 0x403A3550);
        return y + LINE + 2;
    }

    private void drawVote(GuiGraphics g, BanState.VoteView vote, BanState state, int y, long now, int mouseX, int mouseY) {
        panel(g, left, y, right, y + ROW, vote.lift() ? 0xFF3C7A55 : 0xFF8A6A2A);
        icon(g, vote.target(), left + 6, y + 7, false);
        Component what = vote.lift() ? Component.translatable("screen.hypercrown.bans.vote_lift", name(vote.target()))
                : Component.translatable(vote.craftOnly() ? "screen.hypercrown.bans.vote_ban_craft" : "screen.hypercrown.bans.vote_ban",
                        name(vote.target()), BanText.length(vote.hours()));
        int textRight = right - 150;
        g.drawString(font, fit(what, textRight - left - 30), left + 28, y + 5, TEXT, false);
        Component by = Component.translatable("screen.hypercrown.bans.called_by", vote.proposerName());
        if (!vote.reason().isEmpty()) by = by.copy().append(" · \"" + vote.reason() + "\"");
        g.drawString(font, fit(by, textRight - left - 30), left + 28, y + 17, MUTED, false);
        hits.add(new Hit(left, y, textRight, y + ROW, null, Component.empty().append(what).append("\n").append(by)));

        // The tally: yes and no as a bar against what the vote needs, and the time left.
        int bx = right - 144, bw = 64;
        int needed = Math.max(1, state.rules().needed()), cast = vote.yes() + vote.no();
        int scale = Math.max(needed, cast);
        g.drawString(font, Component.translatable("screen.hypercrown.bans.tally", vote.yes(), vote.no()), bx, y + 5, TEXT, false);
        g.fill(bx, y + 17, bx + bw, y + 21, 0xFF2A2638);
        int yesW = bw * vote.yes() / scale, noW = bw * vote.no() / scale;
        g.fill(bx, y + 17, bx + yesW, y + 21, GREEN);
        g.fill(bx + yesW, y + 17, bx + yesW + noW, y + 21, RED);
        int mark = bx + bw * needed / scale;
        g.fill(Math.min(bx + bw - 1, mark), y + 15, Math.min(bx + bw, mark + 1), y + 23, 0xFFFFFFFF);
        g.drawString(font, BanText.left(vote.closes() - now), bx + bw + 4, y + 15, YELLOW, false);
        hits.add(new Hit(bx, y + 3, bx + bw + 30, y + ROW - 3, null, Component.translatable("screen.hypercrown.bans.tally_tip",
                needed, Math.round(state.rules().passShare() * 100), cast)));

        boolean canVote = state.me().playMinutesLeft() <= 0 && state.rules().enabled();
        Component noVoteTip = state.me().playMinutesLeft() > 0
                ? Component.translatable("ban.hypercrown.refuse.playtime", state.me().playMinutesLeft()) : Component.empty();
        button(g, right - 44, y + 3, 38, 11, Component.translatable("ban.hypercrown.button.yes"), GREEN, vote.mine() == 1, canVote, mouseX, mouseY,
                () -> PacketDistributor.sendToServer(BanAction.vote(vote.id(), true)), noVoteTip);
        button(g, right - 44, y + 16, 38, 11, Component.translatable("ban.hypercrown.button.no"), RED, vote.mine() == 0, canVote, mouseX, mouseY,
                () -> PacketDistributor.sendToServer(BanAction.vote(vote.id(), false)), noVoteTip);
    }

    private void drawBan(GuiGraphics g, Ban ban, BanState state, int y, long now, int mouseX, int mouseY) {
        panel(g, left, y, right, y + ROW, ban.craftOnly() ? 0xFF8A5A22 : 0xFF7A2E2E);
        icon(g, ban.target(), left + 6, y + 7, !ban.craftOnly());
        boolean open = state.votes().stream().anyMatch(v -> v.target().equals(ban.target()));
        boolean allowed = state.rules().votes() && (ban.byVote() || state.rules().liftOperatorBans());
        int textRight = right - (allowed ? 52 : 8);
        Component name = ban.craftOnly() ? Component.translatable("screen.hypercrown.bans.craft_ban_name", name(ban.target())) : name(ban.target());
        Component timeLeft = BanText.remaining(ban, now);
        int timeW = font.width(timeLeft);
        g.drawString(font, fit(name, textRight - timeW - 8 - left - 28), left + 28, y + 5, ban.craftOnly() ? 0xFFFFC27A : 0xFFFF8A80, false);
        g.drawString(font, timeLeft, textRight - timeW, y + 5, ban.lasting() ? MUTED : YELLOW, false);
        Component since = Component.translatable("ban.hypercrown.tooltip.since", BanClient.dateTime(ban.since()));
        Component ends = ban.lasting() ? Component.translatable("ban.hypercrown.length.lasting")
                : Component.translatable("screen.hypercrown.bans.until", BanClient.dateTime(ban.until()));
        Component how = Component.empty().append(BanText.source(ban)).append(" · ").append(since).append(" · ").append(ends);
        if (!ban.reason().isEmpty()) how = how.copy().append(" · \"" + ban.reason() + "\"");
        g.drawString(font, fit(how, textRight - left - 28), left + 28, y + 17, MUTED, false);
        Component full = Component.empty().append(name).append("\n").append(BanText.source(ban)).append("\n").append(since).append("\n").append(ends);
        if (!ban.lasting()) full = full.copy().append("\n").append(timeLeft);
        if (!ban.reason().isEmpty()) full = full.copy().append("\n\"" + ban.reason() + "\"");
        hits.add(new Hit(left, y, textRight, y + ROW, null, full));

        if (!allowed) return;
        Component tip = open ? Component.translatable("ban.hypercrown.refuse.vote_open", name)
                : Component.translatable("screen.hypercrown.bans.lift_tip", reason.isBlank() ? Component.translatable("screen.hypercrown.bans.no_reason") : Component.literal(reason));
        button(g, right - 46, y + 9, 40, 12, Component.translatable("screen.hypercrown.bans.lift"), GREEN, false, !open, mouseX, mouseY,
                () -> PacketDistributor.sendToServer(BanAction.lift(ban.target(), reason)), tip);
    }

    private void drawCall(GuiGraphics g, BanState state, long now, int mouseX, int mouseY) {
        panel(g, left, callTop, right, callTop + CALL_H, EDGE);
        g.drawString(font, Component.translatable("screen.hypercrown.bans.call"), left + 8, callTop + 5, GOLD, false);
        // What kind of ban: on using it, or only on crafting it. Top right.
        Component useLabel = Component.translatable("screen.hypercrown.bans.kind_use"), craftLabel = Component.translatable("screen.hypercrown.bans.kind_craft");
        int craftW = font.width(craftLabel) + 10, useW = font.width(useLabel) + 10;
        chip(g, right - 8 - craftW, callTop + 1, craftW, craftLabel, craftOnly, mouseX, mouseY, () -> craftOnly = true,
                Component.translatable("screen.hypercrown.bans.kind_craft_tip"));
        chip(g, right - 8 - craftW - 3 - useW, callTop + 1, useW, useLabel, !craftOnly, mouseX, mouseY, () -> craftOnly = false,
                Component.translatable("screen.hypercrown.bans.kind_use_tip"));
        ItemStack held = minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getMainHandItem();

        // What to ban: the held item, one of its tags (click again for the next), the hotbar's items as a set, or its mod.
        List<TargetChoice> choices = new ArrayList<>();
        if (!held.isEmpty()) {
            choices.add(new TargetChoice(Mode.ITEM, BanTarget.item(held.getItem()), held.getHoverName(), Component.empty()));
            // Most specific first: the smallest tags that still hold other items, then by name; one-item tags last.
            List<net.minecraft.resources.ResourceLocation> tags = held.getTags().map(net.minecraft.tags.TagKey::location)
                    .sorted(java.util.Comparator.<net.minecraft.resources.ResourceLocation>comparingInt(id -> {
                        int size = BanTarget.tag(id).tagItems().size();
                        return size < 2 ? Integer.MAX_VALUE : size;
                    }).thenComparing(net.minecraft.resources.ResourceLocation::toString)).toList();
            if (!tags.isEmpty()) {
                tagIndex = Math.floorMod(tagIndex, tags.size());
                BanTarget tag = BanTarget.tag(tags.get(tagIndex));
                List<net.minecraft.world.item.Item> inTag = tag.tagItems();
                choices.add(new TargetChoice(Mode.TAG, tag, Component.translatable("screen.hypercrown.bans.tag", tag.name()),
                        Component.translatable("screen.hypercrown.bans.tag_tip", tag.name(), inTag.size(), itemList(inTag), tagIndex + 1, tags.size())));
            }
        }
        List<net.minecraft.world.item.Item> hotbar = new ArrayList<>();
        if (minecraft.player != null) for (int i = 0; i < 9; i++) hotbar.add(minecraft.player.getInventory().getItem(i).getItem());
        BanTarget set = BanTarget.set(hotbar);
        if (set != null && set.kind() == BanTarget.Kind.SET)
            choices.add(new TargetChoice(Mode.SET, set, Component.translatable("screen.hypercrown.bans.set", set.items().size()),
                    Component.translatable("screen.hypercrown.bans.set_tip", itemList(set.items()))));
        if (!held.isEmpty() && state.rules().modVotes()) {
            String mod = BuiltInRegistries.ITEM.getKey(held.getItem()).getNamespace();
            choices.add(new TargetChoice(Mode.MOD, BanTarget.mod(mod), Component.translatable("screen.hypercrown.bans.whole_mod", BanTarget.modName(mod)),
                    Component.empty()));
        }
        if (choices.stream().noneMatch(c -> c.mode == mode)) mode = choices.isEmpty() ? Mode.ITEM : choices.get(0).mode;

        int x = left + 8, y = callTop + 16;
        BanTarget target = null;
        if (held.isEmpty()) {
            Component hint = Component.translatable("screen.hypercrown.bans.hold");
            g.drawString(font, fit(hint, choices.isEmpty() ? right - left - 16 : (right - left) / 2), x, y + 3, MUTED, false);
            if (!choices.isEmpty()) x += Math.min(font.width(hint), (right - left) / 2) + 8;
        }
        int space = right - 8 - x, each = choices.isEmpty() ? 0 : (space - 4 * (choices.size() - 1)) / choices.size();
        for (TargetChoice choice : choices) {
            int w = Math.min(font.width(choice.label) + 10, each);
            boolean selected = choice.mode == mode;
            if (selected) target = choice.target;
            chip(g, x, y, w, choice.label, selected, mouseX, mouseY, () -> {
                if (mode == Mode.TAG && choice.mode == Mode.TAG) tagIndex++;
                mode = choice.mode;
            }, choice.tip);
            x += w + 4;
        }

        // The lengths on offer, and the button.
        int rowY = callTop + 34;
        List<Integer> lengths = state.rules().durations();
        if (!lengths.isEmpty() && !lengths.contains(chosenHours)) chosenHours = lengths.get(0);
        int lx = left + 8;
        for (int hours : lengths) {
            Component label = BanText.length(hours);
            int w = font.width(label) + 10;
            chip(g, lx, rowY, w, label, hours == chosenHours, mouseX, mouseY, () -> chosenHours = hours, Component.empty());
            lx += w + 3;
        }
        Component refusal = callRefusal(state, target, now);
        BanTarget chosen = target;
        int bw = 74, bx = right - 8 - bw;
        button(g, bx, rowY, bw, 14, Component.translatable("screen.hypercrown.bans.call_button"), GOLD, false, refusal == null, mouseX, mouseY,
                () -> {
                    if (chosen == null) return;
                    PacketDistributor.sendToServer(BanAction.propose(chosen, chosenHours, reason, craftOnly));
                    reason = "";
                    reasonBox.setValue("");
                }, refusal == null ? Component.translatable(craftOnly ? "screen.hypercrown.bans.call_tip_craft" : "screen.hypercrown.bans.call_tip",
                        name(chosen), BanText.length(chosenHours)) : refusal);

        // The reason box sits on the third row (placed in layout); then what stands in the way.
        Component status;
        int color;
        boolean recent = Util.getMillis() - noticeAt < 8000 && !notice.getString().isEmpty();
        if (recent) {
            status = notice;
            color = TEXT;
        } else if (refusal != null) {
            status = refusal;
            color = 0xFFE0A060;
        } else {
            status = Component.translatable(craftOnly ? "screen.hypercrown.bans.ready_target_craft" : "screen.hypercrown.bans.ready_target", name(target));
            color = GREEN;
        }
        g.drawString(font, fit(status, right - left - 16), left + 8, callTop + 73, color, false);
    }

    private enum Mode { ITEM, TAG, SET, MOD }

    private record TargetChoice(Mode mode, BanTarget target, Component label, Component tip) {}

    /** "A, B, C and 4 more" for a tooltip. */
    private static Component itemList(List<net.minecraft.world.item.Item> items) {
        net.minecraft.network.chat.MutableComponent list = Component.empty();
        int shown = Math.min(6, items.size());
        for (int i = 0; i < shown; i++) {
            if (i > 0) list.append(", ");
            list.append(items.get(i).getDescription());
        }
        if (items.size() > shown) list.append(Component.translatable("screen.hypercrown.bans.and_more", items.size() - shown));
        return list;
    }

    /** What the client can already tell stands in the way of calling this vote; the server checks it all again. */
    private @org.jetbrains.annotations.Nullable Component callRefusal(BanState state, BanTarget target, long now) {
        BanState.Rules r = state.rules();
        if (!r.enabled()) return Component.translatable("ban.hypercrown.refuse.disabled");
        if (!r.votes()) return Component.translatable("ban.hypercrown.refuse.no_votes");
        if (state.me().playMinutesLeft() > 0) return Component.translatable("ban.hypercrown.refuse.playtime", state.me().playMinutesLeft());
        if (target == null) return Component.translatable("screen.hypercrown.bans.hold");
        if (state.me().nextProposal() > now) return Component.translatable("ban.hypercrown.refuse.cooldown", BanText.left(state.me().nextProposal() - now));
        if (state.bans().stream().anyMatch(b -> b.target().equals(target))) return Component.translatable("ban.hypercrown.refuse.already_banned", name(target));
        if (state.votes().stream().anyMatch(v -> v.target().equals(target))) return Component.translatable("ban.hypercrown.refuse.vote_open", name(target));
        if (r.durations().isEmpty()) return Component.translatable("ban.hypercrown.refuse.duration", "-");
        return null;
    }

    // ------------------------------------------------------------------ pieces

    private static Component name(BanTarget target) {
        return target == null ? Component.empty() : target.label();
    }

    private static Component historyLine(BanRecord r) {
        Component name = r.craftOnly() ? Component.translatable("screen.hypercrown.bans.craft_ban_name", name(r.target())) : name(r.target());
        Component tally = Component.translatable("ban.hypercrown.tally", r.yes(), r.no());
        return switch (r.outcome()) {
            case BANNED -> Component.translatable(r.outcome().langKey(), name, BanText.length(r.hours()), tally);
            case ADMIN_BANNED -> Component.translatable(r.outcome().langKey(), name, BanText.length(r.hours()), r.who());
            case LIFTED, KEPT, STAYS -> Component.translatable(r.outcome().langKey(), name, tally);
            case ADMIN_LIFTED, CANCELLED -> Component.translatable(r.outcome().langKey(), name, r.who());
            case EXPIRED -> Component.translatable(r.outcome().langKey(), name);
        };
    }

    private void icon(GuiGraphics g, BanTarget target, int x, int y, boolean banned) {
        g.fill(x - 2, y - 2, x + 18, y + 18, 0xFF0E0D16);
        ItemStack icon = target.icon();
        g.renderItem(icon, x, y);
        if (banned) BanClient.drawCross(g, x, y);
        String badge = target.kind().badge();
        if (badge != null) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 250);
            g.fill(x - 2, y + 12, x + 18, y + 19, 0xE0101018);
            g.pose().scale(0.5f, 0.5f, 1);
            g.drawCenteredString(font, badge, (x + 8) * 2, (y + 13) * 2, GOLD);
            g.pose().popPose();
        }
    }

    private static void panel(GuiGraphics g, int x0, int y0, int x1, int y1, int accent) {
        g.fill(x0, y0, x1, y1, PANEL);
        g.fill(x0, y0, x1, y0 + 1, EDGE);
        g.fill(x0, y1 - 1, x1, y1, EDGE);
        g.fill(x0, y0, x0 + 1, y1, EDGE);
        g.fill(x1 - 1, y0, x1, y1, EDGE);
        g.fill(x0, y0, x0 + 2, y1, accent);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, Component label, int color, boolean chosen, boolean enabled, int mouseX, int mouseY,
                        Runnable action, Component tip) {
        boolean hover = enabled && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int fill = chosen ? GuiShapes.fade(color, 0.55f) : hover ? PANEL_HI : 0xFF181624;
        g.fill(x, y, x + w, y + h, fill);
        int edge = enabled ? (chosen || hover ? color : GuiShapes.fade(color, 0.6f)) : 0xFF3A3550;
        g.fill(x, y, x + w, y + 1, edge);
        g.fill(x, y + h - 1, x + w, y + h, edge);
        g.fill(x, y, x + 1, y + h, edge);
        g.fill(x + w - 1, y, x + w, y + h, edge);
        g.drawCenteredString(font, label, x + w / 2, y + (h - 8) / 2, enabled ? (chosen ? 0xFFFFFFFF : color) : 0xFF6A6380);
        hits.add(new Hit(x, y, x + w, y + h, enabled ? action : null, tip));
    }

    private void chip(GuiGraphics g, int x, int y, int w, Component label, boolean selected, int mouseX, int mouseY, Runnable action, Component tip) {
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 14;
        g.fill(x, y, x + w, y + 14, selected ? 0xFF2A2440 : hover ? PANEL_HI : PANEL);
        int edge = selected ? GOLD : hover ? 0xFFB4A4D5 : EDGE;
        g.fill(x, y, x + w, y + 1, edge);
        g.fill(x, y + 13, x + w, y + 14, edge);
        g.fill(x, y, x + 1, y + 14, edge);
        g.fill(x + w - 1, y, x + w, y + 14, edge);
        g.drawString(font, fit(label, w - 8), x + 5, y + 3, selected ? 0xFFFFFFFF : TEXT, false);
        hits.add(new Hit(x, y, x + w, y + 14, action, tip.getString().isEmpty() && font.width(label) > w - 8 ? label : tip));
    }

    /** Cuts a line to a width, with an ellipsis. */
    private Component fit(Component text, int width) {
        if (font.width(text) <= width) return text;
        String plain = font.plainSubstrByWidth(text.getString(), Math.max(0, width - font.width("…")));
        return Component.literal(plain + "…").withStyle(text.getStyle());
    }

    // ------------------------------------------------------------------ input

    @Override
    protected boolean fittedMouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (Hit hit : List.copyOf(hits)) {
                if (!hit.in(mouseX, mouseY) || hit.action == null) continue;
                hit.action.run();
                minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
                return true;
            }
        }
        return super.fittedMouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean fittedMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int visible = listBottom - listTop;
        scroll = Math.max(0, Math.min(Math.max(0, contentHeight - visible), scroll - scrollY * 16));
        return true;
    }
}
