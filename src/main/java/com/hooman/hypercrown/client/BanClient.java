package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ban.Ban;
import com.hooman.hypercrown.ban.BanBook;
import com.hooman.hypercrown.ban.BanState;
import com.hooman.hypercrown.ban.BanTarget;
import com.hooman.hypercrown.ban.BanText;
import com.hooman.hypercrown.item.CraftedBy;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.IItemDecorator;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;

/**
 * The client's side of bans: the server's latest {@link BanState} (what the board shows, and the list every check on
 * this side uses), a red cross over banned items wherever items are drawn in slots, and tooltip lines saying what is
 * banned, until when and why, and what is being voted on. Also the "crafted by" line of signed gear.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class BanClient {
    private BanClient() {}

    private static BanState state = BanState.NONE;
    /** The server's clock minus this one's, so times left are the server's. */
    private static long offset;

    public static BanState state() { return state; }

    /** Now, by the server's clock (epoch ms). */
    public static long now() { return System.currentTimeMillis() + offset; }

    public static void receive(BanState received) {
        state = received;
        offset = received.serverNow() - System.currentTimeMillis();
        BanBook.setClient(new BanBook(received.bans()));
        if (received.open()) { if (!ReplayGuard.inReplay()) BanBoardScreen.open(); }
        else if (Minecraft.getInstance().screen instanceof BanBoardScreen board) board.refresh();
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        state = BanState.NONE;
        BanBook.setClient(BanBook.EMPTY);
    }

    // ------------------------------------------------------------------ tooltips

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> lines = event.getToolTip();
        Ban ban = BanBook.client().find(stack);
        int at = Math.min(1, lines.size());
        if (ban != null) {
            MutableComponent head = Component.literal("⛔ ").append(Component.translatable(ban.target().kind() != BanTarget.Kind.ITEM
                    ? "ban.hypercrown.tooltip.banned_group" : "ban.hypercrown.tooltip.banned", ban.target().label()))
                    .append(Component.literal(" · ")).append(BanText.remaining(ban, now())).withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
            MutableComponent how = Component.literal("   ").append(BanText.source(ban)).append(" · ")
                    .append(Component.translatable("ban.hypercrown.tooltip.since", date(ban.since())));
            if (!ban.reason().isEmpty()) how.append(Component.literal(" \"" + ban.reason() + "\""));
            lines.add(at++, head);
            lines.add(at++, how.withStyle(ChatFormatting.GRAY));
            lines.add(at++, Component.literal("   ").append(Component.translatable("ban.hypercrown.tooltip.cant_use")).withStyle(ChatFormatting.DARK_GRAY));
        }
        for (BanState.VoteView vote : state.votes()) {
            if (!matches(vote.target(), stack)) continue;
            lines.add(at++, Component.literal("⚖ ").append(Component.translatable(vote.lift() ? "ban.hypercrown.tooltip.vote_lift"
                            : vote.craftOnly() ? "ban.hypercrown.tooltip.vote_craft" : "ban.hypercrown.tooltip.vote",
                    BanText.left(vote.closes() - now()), vote.yes(), vote.no())).withStyle(ChatFormatting.GOLD));
        }
        Ban craft = BanBook.client().craftBan(stack);
        if (craft != null) {
            lines.add(at++, Component.literal("⛔ ").append(Component.translatable(craft.target().kind() != BanTarget.Kind.ITEM
                    ? "ban.hypercrown.tooltip.craft_banned_group" : "ban.hypercrown.tooltip.craft_banned", craft.target().label()))
                    .append(Component.literal(" · ")).append(BanText.remaining(craft, now())).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            MutableComponent how = Component.literal("   ").append(BanText.source(craft)).append(" · ")
                    .append(Component.translatable("ban.hypercrown.tooltip.since", date(craft.since())));
            if (!craft.reason().isEmpty()) how.append(Component.literal(" \"" + craft.reason() + "\""));
            lines.add(at++, how.withStyle(ChatFormatting.GRAY));
            lines.add(at++, Component.literal("   ").append(Component.translatable("ban.hypercrown.tooltip.cant_craft")).withStyle(ChatFormatting.DARK_GRAY));
        }
        CraftedBy maker = stack.get(ModRegistries.CRAFTED_BY.get());
        if (maker != null) lines.add(Component.translatable("tooltip.hypercrown.crafted_by", maker.name(), date(maker.at())).withStyle(ChatFormatting.GRAY));
    }

    private static boolean matches(BanTarget target, ItemStack stack) {
        return !stack.isEmpty() && target.matches(stack.getItem());
    }

    public static String date(long epochMs) {
        if (epochMs <= 0) return "?";
        return DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(epochMs));
    }

    public static String dateTime(long epochMs) {
        if (epochMs <= 0) return "?";
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(epochMs));
    }

    // ------------------------------------------------------------------ the cross over banned items

    /**
     * A crafting result banned from crafting gets the cross where it waits to be taken (a crafting grid's result, or a
     * smithing upgrade's), though not elsewhere: it may still be used.
     */
    @SubscribeEvent
    public static void onContainerForeground(net.neoforged.neoforge.client.event.ContainerScreenEvent.Render.Foreground event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || BanBook.client().isEmpty()) return;
        var menu = event.getContainerScreen().getMenu();
        for (int i = 0; i < menu.slots.size(); i++) {
            var slot = menu.slots.get(i);
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            boolean result = slot instanceof net.minecraft.world.inventory.ResultSlot
                    || (menu instanceof net.minecraft.world.inventory.SmithingMenu && i == net.minecraft.world.inventory.SmithingMenu.RESULT_SLOT
                    && !stack.is(menu.slots.get(net.minecraft.world.inventory.SmithingMenu.BASE_SLOT).getItem().getItem()));
            if (result && com.hooman.hypercrown.ban.BanEnforcer.craftBan(mc.player, stack) != null) drawCross(event.getGuiGraphics(), slot.x, slot.y);
        }
    }

    /** A red wash and a red stroke across the slot. */
    public static void drawCross(GuiGraphics g, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.fill(RenderType.guiOverlay(), x, y, x + 16, y + 16, 0x50FF1E1E);
        for (int i = 0; i < 15; i++) g.fill(RenderType.guiOverlay(), x + 15 - i, y + i + 1, x + 17 - i, y + i + 2, 0xFF3A0606);
        for (int i = 0; i < 15; i++) g.fill(RenderType.guiOverlay(), x + 14 - i, y + i, x + 16 - i, y + i + 2, 0xFFFF3B30);
        g.pose().popPose();
    }

    private static final IItemDecorator CROSS = (graphics, font, stack, x, y) -> {
        if (BanBook.client().isEmpty() || BanBook.client().find(stack) == null) return false;
        drawCross(graphics, x, y);
        return false;
    };

    @EventBusSubscriber(modid = HypercrownMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void onDecorations(RegisterItemDecorationsEvent event) {
            for (var item : BuiltInRegistries.ITEM) event.register(item, CROSS);
        }
    }
}
