package com.hooman.hypercrown.client;

import com.hooman.hypercrown.client.ManualBook.Block;
import com.hooman.hypercrown.client.ManualBook.Chapter;
import com.hooman.hypercrown.client.ManualBook.Page;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Crown Field Manual: chapters down the left (with a search box), the page on the right, scrolled with the wheel
 * or the keys. Items shown on a page can be clicked to open their own page. Opened by using the manual, or by the
 * manual key over any of the mod's items (see {@link #openFor}), and in that case closing it returns to the screen it
 * was opened from. Fits any window and GUI scale (see {@link FittedScreen}).
 */
public final class CrownManualScreen extends FittedScreen {
    private static final int FRAME = 0xFFE3B85E, INK = 0xF20B1020, PAPER = 0xCC101629, SIDEBAR = 0xEE0E1224, DIM = 0xFF8E89A8, TEXT = 0xFFE4E0EF;
    private static final int HEADER = 24, FOOTER = 22, ROW = 13, SCROLL_STEP = 14;

    private final @Nullable Screen parent;
    private final List<Chapter> chapters = ManualBook.chapters();
    private int chapter, page;
    private double scroll, sideScroll;
    /** How far the page and the side list could scroll when last drawn: scrolling stops dead there (never past and back). */
    private double scrollMax, sideScrollMax;
    private EditBox search;
    private String query = "";

    // Layout, in this screen's coordinates.
    private int panelX, panelY, panelW, panelH, sideW, bodyX, bodyY, bodyW, bodyH;
    private int contentHeight;
    private final List<Hit> hits = new ArrayList<>();
    private final List<SideRow> sideRows = new ArrayList<>();

    /** Something on screen that can be clicked: a page link (an item, a sidebar row) or a button. */
    private record Hit(int x0, int y0, int x1, int y1, Runnable action) {
        boolean contains(double x, double y) { return x >= x0 && x < x1 && y >= y0 && y < y1; }
    }

    private record SideRow(Component label, int color, @Nullable ItemStack icon, int chapter, int page, int indent) {}

    private CrownManualScreen(@Nullable Screen parent, int chapter, int page) {
        super(Component.translatable("manual.title"));
        this.parent = parent;
        this.chapter = Mth.clamp(chapter, 0, chapters.size() - 1);
        this.page = Mth.clamp(page, 0, chapters.get(this.chapter).pages().size() - 1);
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new CrownManualScreen(null, 0, 0));
    }

    /** Opens a chapter (by its id) at one of its pages. */
    public static void openAt(String chapterId, int page) {
        List<Chapter> book = ManualBook.chapters();
        int chapter = 0;
        for (int i = 0; i < book.size(); i++) if (book.get(i).id().equals(chapterId)) chapter = i;
        Minecraft.getInstance().setScreen(new CrownManualScreen(null, chapter, page));
    }

    /**
     * Opens the page of this item, returning to {@code parent} when closed. True if the item has a page; otherwise the
     * manual opens at its start and says there is no page for it.
     */
    public static boolean openFor(ItemStack stack, @Nullable Screen parent) {
        List<Chapter> book = ManualBook.chapters();
        ManualBook.Location where = ManualBook.pageFor(book, stack);
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(where == null ? new CrownManualScreen(parent, 0, 0) : new CrownManualScreen(parent, where.chapter(), where.page()));
        if (where == null && !stack.isEmpty() && mc.player != null)
            mc.player.displayClientMessage(Component.translatable("manual.no_page", stack.getHoverName()).withStyle(ChatFormatting.GRAY), true);
        return where != null;
    }

    @Override protected int minWidth() { return 400; }
    @Override protected int minHeight() { return 240; }

    @Override
    protected void layout() {
        panelW = Math.min(width - 12, 660);
        panelH = Math.min(height - 12, 400);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        sideW = Mth.clamp(panelW * 3 / 10, 116, 170);
        bodyX = panelX + sideW + 14;
        bodyW = panelX + panelW - 12 - bodyX - 6;
        bodyY = panelY + HEADER + 34;
        bodyH = panelY + panelH - FOOTER - 6 - bodyY;
        search = new EditBox(font, panelX + 8, panelY + HEADER + 4, sideW - 8, 14, Component.translatable("manual.search"));
        search.setHint(Component.translatable("manual.search").withStyle(ChatFormatting.DARK_GRAY));
        search.setValue(query);
        search.setResponder(value -> { query = value; sideScroll = 0; });
        addRenderableWidget(search);
    }

    private Page current() { return chapters.get(chapter).pages().get(page); }

    private void go(int chapter, int page) {
        this.chapter = Mth.clamp(chapter, 0, chapters.size() - 1);
        this.page = Mth.clamp(page, 0, chapters.get(this.chapter).pages().size() - 1);
        scroll = 0;
    }

    private void step(int delta) {
        int flat = 0, total = 0;
        for (int c = 0; c < chapters.size(); c++) {
            if (c < chapter) flat += chapters.get(c).pages().size();
            total += chapters.get(c).pages().size();
        }
        int target = Mth.clamp(flat + page + delta, 0, total - 1);
        for (int c = 0; c < chapters.size(); c++) {
            int size = chapters.get(c).pages().size();
            if (target < size) { go(c, target); return; }
            target -= size;
        }
    }

    private int flatIndex() {
        int flat = 0;
        for (int c = 0; c < chapter; c++) flat += chapters.get(c).pages().size();
        return flat + page;
    }

    private int pageCount() {
        return chapters.stream().mapToInt(c -> c.pages().size()).sum();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void renderFitted(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        g.fill(0, 0, width, height, 0xA0000000);
        frame(g);
        header(g, mouseX, mouseY);
        sidebar(g, mouseX, mouseY);
        body(g, mouseX, mouseY);
        footer(g, mouseX, mouseY);
        for (var renderable : renderables) renderable.render(g, mouseX, mouseY, partialTick);
        hoverTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBlurredBackground(float partialTick) {}

    private int color() { return chapters.get(chapter).color(); }

    private void frame(GuiGraphics g) {
        int x = panelX, y = panelY, r = panelX + panelW, b = panelY + panelH;
        g.fill(x, y, r, b, FRAME);
        g.fill(x + 1, y + 1, r - 1, b - 1, 0xFF201D36);
        g.fill(x + 2, y + 2, r - 2, b - 2, INK);
        g.fill(x + 2, y + 2, r - 2, y + HEADER, 0xFF17152C);
        g.fill(x + 2, y + HEADER, r - 2, y + HEADER + 1, 0xFF51436E);
        g.fill(x + 4, y + HEADER + 1, x + sideW + 4, b - FOOTER - 2, SIDEBAR);
        g.fill(x + sideW + 4, y + HEADER + 1, x + sideW + 5, b - FOOTER - 2, 0xFF3A3354);
        g.fill(x + 2, b - FOOTER - 2, r - 2, b - FOOTER - 1, 0xFF51436E);
        g.fill(x + 2, y + 2, x + 6, y + 14, 0xFFE8BF68);
        g.fill(r - 6, b - 14, r - 2, b - 2, 0xFFC7A0F4);
    }

    private void header(GuiGraphics g, int mouseX, int mouseY) {
        g.renderItem(new ItemStack(ModRegistries.CROWN_MANUAL.get()), panelX + 5, panelY + 4);
        g.drawString(font, Component.translatable("manual.title"), panelX + 25, panelY + 8, 0xFFFFD980, false);
        Component crumb = chapters.get(chapter).title().copy().append("  ›  ").append(current().title());
        int crumbX = panelX + 25 + font.width(Component.translatable("manual.title")) + 12;
        int crumbMax = panelX + panelW - 30 - crumbX;
        if (crumbMax > 40) g.drawString(font, clip(crumb, crumbMax), crumbX, panelY + 8, DIM, false);
        int closeX = panelX + panelW - 20;
        boolean over = mouseX >= closeX && mouseX < closeX + 14 && mouseY >= panelY + 5 && mouseY < panelY + 19;
        g.fill(closeX, panelY + 5, closeX + 14, panelY + 19, over ? 0xFF4A3D66 : 0xFF342B4D);
        g.drawCenteredString(font, "×", closeX + 7, panelY + 8, 0xFFE2D7F1);
        hits.add(new Hit(closeX, panelY + 5, closeX + 14, panelY + 19, this::onClose));
    }

    private void sidebar(GuiGraphics g, int mouseX, int mouseY) {
        sideRows.clear();
        String q = query.trim().toLowerCase(Locale.ROOT);
        for (int c = 0; c < chapters.size(); c++) {
            Chapter ch = chapters.get(c);
            if (q.isEmpty()) {
                sideRows.add(new SideRow(ch.title(), ch.color(), ch.icon(), c, -1, 0));
                if (c == chapter) for (int p = 0; p < ch.pages().size(); p++) sideRows.add(new SideRow(ch.pages().get(p).title(), ch.color(), null, c, p, 1));
            } else {
                for (int p = 0; p < ch.pages().size(); p++)
                    if (matches(ch.pages().get(p), q)) sideRows.add(new SideRow(ch.pages().get(p).title(), ch.color(), ch.pages().get(p).icon(), c, p, 0));
            }
        }
        int top = panelY + HEADER + 22, bottom = panelY + panelH - FOOTER - 4, left = panelX + 6, right = panelX + sideW + 2;
        int total = sideRows.size() * ROW;
        sideScrollMax = Math.max(0, total - (bottom - top));
        sideScroll = Mth.clamp(sideScroll, 0, sideScrollMax);
        scissor(g, left, top, right, bottom);
        for (int i = 0; i < sideRows.size(); i++) {
            SideRow row = sideRows.get(i);
            int y = top + i * ROW - (int) sideScroll;
            if (y + ROW < top || y > bottom) continue;
            boolean selected = row.chapter() == chapter && (row.page() == page || row.page() < 0 && !q.isEmpty());
            boolean header = row.page() < 0;
            boolean over = mouseX >= left && mouseX < right && mouseY >= Math.max(y, top) && mouseY < Math.min(y + ROW, bottom);
            if (selected && !header || over) g.fill(left, y, right, y + ROW, selected && !header ? 0xFF2C2645 : 0xFF221E38);
            if (selected && !header) g.fill(left, y, left + 2, y + ROW, row.color());
            int textX = left + 4 + row.indent() * 8;
            if (row.icon() != null) {
                g.pose().pushPose();
                g.pose().translate(textX, y + 1, 0);
                g.pose().scale(0.6875f, 0.6875f, 1);
                g.renderItem(row.icon(), 0, 0);
                g.pose().popPose();
                textX += 14;
            }
            int color = header ? row.color() : selected ? 0xFFFFFFFF : 0xFFC9C3DA;
            g.drawString(font, clip(row.label(), right - textX - 2), textX, y + 3, color, false);
            int chapterIndex = row.chapter(), pageIndex = Math.max(0, row.page());
            if (over) hits.add(new Hit(left, Math.max(y, top), right, Math.min(y + ROW, bottom), () -> go(chapterIndex, pageIndex)));
        }
        g.disableScissor();
        if (sideRows.isEmpty()) g.drawString(font, Component.translatable("manual.search_none"), left + 4, top + 3, DIM, false);
        scrollbar(g, right + 1, top, bottom, sideScroll, total);
    }

    private static boolean matches(Page page, String query) {
        if (page.title().getString().toLowerCase(Locale.ROOT).contains(query)) return true;
        for (Block block : page.blocks())
            if (block instanceof ManualBook.Text text && text.text().getString().toLowerCase(Locale.ROOT).contains(query)) return true;
        for (Block block : page.blocks())
            if (block instanceof ManualBook.Commands commands) for (ManualBook.Command row : commands.rows())
                if (row.usage().toLowerCase(Locale.ROOT).contains(query) || row.what().getString().toLowerCase(Locale.ROOT).contains(query)) return true;
        return false;
    }

    private void body(GuiGraphics g, int mouseX, int mouseY) {
        Page p = current();
        // The page's own heading: a large icon and its title.
        int titleY = panelY + HEADER + 6;
        g.pose().pushPose();
        g.pose().translate(bodyX, titleY, 0);
        g.pose().scale(1.5f, 1.5f, 1);
        g.renderItem(p.icon(), 0, 0);
        g.pose().popPose();
        g.drawString(font, clip(p.title(), bodyW - 30), bodyX + 30, titleY + 3, color(), false);
        g.drawString(font, Component.translatable("manual.page_counter", flatIndex() + 1, pageCount()), bodyX + 30, titleY + 14, DIM, false);
        g.fill(bodyX, bodyY - 4, bodyX + bodyW, bodyY - 3, 0xFF3A3354);

        int y = bodyY - (int) scroll;
        contentHeight = 0;
        scissor(g, bodyX - 2, bodyY - 2, bodyX + bodyW + 2, bodyY + bodyH);
        for (Block block : p.blocks()) {
            int used = drawBlock(g, block, bodyX, y, bodyW, mouseX, mouseY);
            y += used;
            contentHeight += used;
        }
        g.disableScissor();
        scrollMax = Math.max(0, contentHeight - bodyH);
        scroll = Mth.clamp(scroll, 0, scrollMax);
        scrollbar(g, bodyX + bodyW + 3, bodyY, bodyY + bodyH, scroll, contentHeight);
    }

    /** Draws one block at the top of {@code y} and returns the height it took. */
    private int drawBlock(GuiGraphics g, Block block, int x, int y, int w, int mouseX, int mouseY) {
        boolean visible = y < bodyY + bodyH && y > bodyY - 400;
        if (block instanceof ManualBook.Heading heading) {
            if (visible) {
                g.drawString(font, clip(heading.text(), w), x, y + 5, heading.color(), false);
                g.fill(x, y + 15, x + Math.min(w, font.width(heading.text())), y + 16, (heading.color() & 0x00FFFFFF) | 0x66000000);
            }
            return 19;
        }
        if (block instanceof ManualBook.Text text) {
            List<FormattedCharSequence> lines = font.split(text.text(), w);
            for (int i = 0; i < lines.size(); i++)
                if (y + i * 10 < bodyY + bodyH && y + i * 10 > bodyY - 12) g.drawString(font, lines.get(i), x, y + i * 10, TEXT, false);
            return lines.size() * 10 + 6;
        }
        if (block instanceof ManualBook.Commands commands) {
            // Each command on its own line, what it does beneath; a click puts it in the chat box.
            int used = 0;
            for (ManualBook.Command row : commands.rows()) {
                Component usage = Component.literal(row.usage());
                List<FormattedCharSequence> head = font.split(usage, w - 6), what = font.split(row.what(), w - 10);
                int top = y + used, height = head.size() * 10 + 2 + what.size() * 10;
                boolean shown = top < bodyY + bodyH && top + height > bodyY;
                boolean over = shown && mouseX >= x && mouseX < x + w && mouseY >= Math.max(top - 2, bodyY) && mouseY < Math.min(top + height, bodyY + bodyH);
                if (shown) {
                    g.fill(x, top - 2, x + w, top + head.size() * 10, over ? 0x553A3354 : 0x331A1730);
                    g.fill(x, top - 2, x + 2, top + head.size() * 10, color());
                    for (int i = 0; i < head.size(); i++) g.drawString(font, head.get(i), x + 5, top + i * 10, over ? 0xFFFFFFFF : color(), false);
                    for (int i = 0; i < what.size(); i++) g.drawString(font, what.get(i), x + 8, top + head.size() * 10 + 2 + i * 10, TEXT, false);
                    String fill = row.fill();
                    hits.add(new Hit(x, Math.max(top - 2, bodyY), x + w, Math.min(top + height, bodyY + bodyH),
                            () -> minecraft.setScreen(new net.minecraft.client.gui.screens.ChatScreen(fill))));
                }
                used += height + 6;
            }
            return used + 2;
        }
        if (block instanceof ManualBook.Facts facts) {
            int labelW = 0;
            for (Component[] row : facts.rows()) labelW = Math.max(labelW, font.width(row[0]));
            labelW = Math.min(labelW + 8, w / 2);
            int used = 0;
            for (Component[] row : facts.rows()) {
                List<FormattedCharSequence> value = font.split(row[1], Math.max(40, w - labelW));
                if (y + used < bodyY + bodyH && y + used > bodyY - 12) {
                    g.drawString(font, clip(row[0], labelW - 4), x, y + used, DIM, false);
                    for (int i = 0; i < value.size(); i++) g.drawString(font, value.get(i), x + labelW, y + used + i * 10, TEXT, false);
                }
                used += Math.max(1, value.size()) * 10 + 1;
            }
            return used + 6;
        }
        if (block instanceof ManualBook.Recipe recipe) {
            int gridX = x + Math.max(0, (w - 116) / 2), top = y + 2;
            for (int i = 0; i < 9; i++) slot(g, recipe.grid().get(i), gridX + (i % 3) * 20, top + (i / 3) * 20, mouseX, mouseY);
            g.drawString(font, "›", gridX + 66, top + 26, 0xFFFFD980, false);
            slot(g, recipe.result(), gridX + 80, top + 20, mouseX, mouseY);
            g.drawString(font, recipe.station(), gridX, top + 63, DIM, false);
            return 80;
        }
        if (block instanceof ManualBook.Flow flow) {
            int count = flow.items().size();
            int span = count * 20 + (count - 1) * 14;
            int left = x + Math.max(0, (w - span) / 2), top = y + 4;
            for (int i = 0; i < count; i++) {
                int slotX = left + i * 34;
                slot(g, flow.items().get(i), slotX, top, mouseX, mouseY);
                if (i < flow.joins().size()) g.drawCenteredString(font, flow.joins().get(i), slotX + 27, top + 6, 0xFFFFD980);
            }
            List<FormattedCharSequence> caption = font.split(flow.caption(), w);
            for (int i = 0; i < caption.size(); i++) g.drawString(font, caption.get(i), x, top + 26 + i * 10, DIM, false);
            return 32 + caption.size() * 10;
        }
        return 0;
    }

    private ItemStack hovered = ItemStack.EMPTY;

    /** An item in a slot frame. Hovering shows its tooltip; clicking opens its page, if it has one. */
    private void slot(GuiGraphics g, ItemStack stack, int x, int y, int mouseX, int mouseY) {
        if (y + 20 < bodyY || y > bodyY + bodyH) return;
        g.fill(x, y, x + 20, y + 20, 0xFF25243B);
        g.fill(x, y, x + 20, y + 1, 0xFF6B5B86);
        g.fill(x, y + 19, x + 20, y + 20, 0xFF6B5B86);
        if (stack.isEmpty()) return;
        g.renderItem(stack, x + 2, y + 2);
        boolean over = mouseX >= x && mouseX < x + 20 && mouseY >= Math.max(y, bodyY) && mouseY < Math.min(y + 20, bodyY + bodyH);
        if (!over) return;
        g.fill(x + 1, y + 1, x + 19, y + 19, 0x40FFFFFF);
        hovered = stack;
        ManualBook.Location where = ManualBook.pageFor(chapters, stack);
        if (where != null) hits.add(new Hit(x, y, x + 20, y + 20, () -> go(where.chapter(), where.page())));
    }

    private void hoverTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (hovered.isEmpty()) return;
        g.renderTooltip(font, hovered, mouseX, mouseY);
        hovered = ItemStack.EMPTY;
    }

    private void scrollbar(GuiGraphics g, int x, int top, int bottom, double offset, int total) {
        int track = bottom - top;
        if (total <= track) return;
        int thumb = Math.max(12, track * track / total);
        int thumbY = top + (int) ((track - thumb) * offset / (total - track));
        g.fill(x, top, x + 2, bottom, 0xFF2A2640);
        g.fill(x, thumbY, x + 2, thumbY + thumb, color());
    }

    private void footer(GuiGraphics g, int mouseX, int mouseY) {
        int y = panelY + panelH - FOOTER + 2;
        int buttonW = Math.min(80, (panelW - 40) / 4);
        navButton(g, panelX + 6, y, buttonW, Component.translatable("manual.previous"), flatIndex() > 0, mouseX, mouseY, () -> step(-1));
        navButton(g, panelX + panelW - 6 - buttonW, y, buttonW, Component.translatable("manual.next"), flatIndex() < pageCount() - 1, mouseX, mouseY, () -> step(1));
        Component hint = Component.translatable("manual.navigation_hint", ClientSetup.MANUAL_PAGE.getTranslatedKeyMessage());
        int hintW = panelW - 2 * buttonW - 24;
        if (hintW > 60) g.drawCenteredString(font, clip(hint, hintW), panelX + panelW / 2, y + 5, DIM);
    }

    private void navButton(GuiGraphics g, int x, int y, int w, Component label, boolean enabled, int mouseX, int mouseY, Runnable action) {
        boolean over = enabled && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 16;
        g.fill(x, y, x + w, y + 16, !enabled ? 0xFF171725 : over ? 0xFF43365F : 0xFF2C2642);
        g.fill(x, y + 15, x + w, y + 16, enabled ? 0xFF8D6BBC : 0xFF373348);
        g.drawCenteredString(font, clip(label, w - 4), x + w / 2, y + 4, enabled ? 0xFFE8E0F4 : 0xFF77758A);
        if (enabled) hits.add(new Hit(x, y, x + w, y + 16, action));
    }

    /** The text, cut to fit {@code pixels} with an ellipsis if it doesn't. */
    private FormattedCharSequence clip(Component text, int pixels) {
        if (font.width(text) <= pixels) return text.getVisualOrderText();
        net.minecraft.network.chat.FormattedText cut = font.substrByWidth(text, Math.max(0, pixels - font.width("…")));
        return net.minecraft.locale.Language.getInstance().getVisualOrder(net.minecraft.network.chat.FormattedText.composite(cut, Component.literal("…")));
    }

    // ------------------------------------------------------------------ input

    @Override
    protected boolean fittedMouseClicked(double mouseX, double mouseY, int button) {
        if (super.fittedMouseClicked(mouseX, mouseY, button)) return true;
        // A click anywhere else takes the keyboard back from the search box.
        search.setFocused(false);
        setFocused(null);
        if (button != 0) return false;
        for (int i = hits.size() - 1; i >= 0; i--) {
            if (!hits.get(i).contains(mouseX, mouseY)) continue;
            hits.get(i).action().run();
            return true;
        }
        return false;
    }

    /** Scrolls the page, stopping dead at its ends. */
    private void scrollBy(double by) {
        scroll = Mth.clamp(scroll + by, 0, scrollMax);
    }

    @Override
    protected boolean fittedMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX < panelX + sideW + 4) sideScroll = Mth.clamp(sideScroll - scrollY * ROW * 2, 0, sideScrollMax);
        else scrollBy(-scrollY * SCROLL_STEP * 2);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (search.isFocused() && keyCode != 256) return super.keyPressed(keyCode, scanCode, modifiers);
        switch (keyCode) {
            case 263 -> { step(-1); return true; }        // left
            case 262 -> { step(1); return true; }         // right
            case 265 -> { scrollBy(-SCROLL_STEP); return true; }  // up
            case 264 -> { scrollBy(SCROLL_STEP); return true; }   // down
            case 266 -> { scrollBy(-(bodyH - 20)); return true; } // page up
            case 267 -> { scrollBy(bodyH - 20); return true; }    // page down
            case 268 -> { go(0, 0); return true; }        // home
            default -> { }
        }
        if (ClientSetup.MANUAL_PAGE.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
