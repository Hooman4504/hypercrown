package com.hooman.hypercrown.trade;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.gem.GemBinding;
import com.hooman.hypercrown.gem.GemDuplicates;
import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.network.TradeActionPayload;
import com.hooman.hypercrown.network.TradeStatePayload;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Trading gems: one catastrophe gem for another, between two players.
 *
 * <ul>
 * <li>{@code /trade <player>} asks them; they accept with {@code /trade accept} (or the [Accept] in chat), or by asking
 * back. A request lasts {@link #REQUEST_SECONDS} seconds. {@code /trade deny} and {@code /trade cancel} end it.</li>
 * <li>Accepted, both get the trade window: each picks one of their own gems (it stays in their inventory) and sees the
 * other's pick. Both gems must be the same quality. Changing a pick takes back both confirmations.</li>
 * <li>When both have confirmed, the gems swap, each into the slot the other's came from, and each is bound to its new
 * owner (a new identity, so no copy of the old one is genuine).</li>
 * <li>Closing the window, leaving, dying or the other doing so ends the trade; nothing has moved.</li>
 * </ul>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class GemTrades {
    private GemTrades() {}

    public static final int REQUEST_SECONDS = 60;
    private static final int REFRESH_TICKS = 10;

    record Request(UUID from, UUID to, long until) {}

    /** A trade under way: each side's pick (an inventory slot, -1 for none, and the gem as it was picked) and confirmation. */
    static final class Trade {
        final UUID a, b;
        int slotA = -1, slotB = -1;
        ItemStack pickA = ItemStack.EMPTY, pickB = ItemStack.EMPTY;
        boolean okA, okB;

        Trade(UUID a, UUID b) { this.a = a; this.b = b; }

        UUID other(UUID id) { return id.equals(a) ? b : a; }
        int slot(UUID id) { return id.equals(a) ? slotA : slotB; }
        ItemStack pick(UUID id) { return id.equals(a) ? pickA : pickB; }
        boolean ok(UUID id) { return id.equals(a) ? okA : okB; }

        void pick(UUID id, int slot, ItemStack stack) {
            if (id.equals(a)) { slotA = slot; pickA = stack.copy(); } else { slotB = slot; pickB = stack.copy(); }
            okA = okB = false;
        }

        void confirm(UUID id, boolean ok) {
            if (id.equals(a)) okA = ok; else okB = ok;
        }
    }

    /** Requests by who they are to. */
    private static final Map<UUID, List<Request>> REQUESTS = new HashMap<>();
    /** Trades under way, under both players. */
    private static final Map<UUID, Trade> TRADES = new HashMap<>();

    // ------------------------------------------------------------------ commands

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("trade")
                .then(Commands.literal("accept").executes(ctx -> accept(ctx.getSource().getPlayerOrException(), null))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> accept(ctx.getSource().getPlayerOrException(), EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("deny").executes(ctx -> deny(ctx.getSource().getPlayerOrException(), null))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> deny(ctx.getSource().getPlayerOrException(), EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("cancel").executes(ctx -> cancel(ctx.getSource().getPlayerOrException())))
                .then(Commands.argument("player", EntityArgument.player()).executes(GemTrades::ask)));
    }

    private static int ask(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return request(ctx.getSource().getPlayerOrException(), EntityArgument.getPlayer(ctx, "player")) ? 1 : 0;
    }

    /** {@code from} asks {@code to} to trade. If {@code to} has already asked them, that is accepting. Returns whether it went. */
    public static boolean request(ServerPlayer from, ServerPlayer to) {
        if (from == to) return fail(from, "message.hypercrown.trade.self");
        if (TRADES.containsKey(from.getUUID())) return fail(from, "message.hypercrown.trade.busy");
        if (TRADES.containsKey(to.getUUID())) return fail(from, "message.hypercrown.trade.they_busy", to.getDisplayName());
        if (gems(from).isEmpty()) return fail(from, "message.hypercrown.trade.no_gems");
        if (find(from.getUUID(), to.getUUID()) != null) return accept(from, to) > 0;
        List<Request> theirs = REQUESTS.computeIfAbsent(to.getUUID(), k -> new ArrayList<>());
        theirs.removeIf(r -> r.from().equals(from.getUUID()));
        theirs.add(new Request(from.getUUID(), to.getUUID(), now(from.getServer()) + REQUEST_SECONDS * 20L));
        from.sendSystemMessage(Component.translatable("message.hypercrown.trade.sent", to.getDisplayName(), REQUEST_SECONDS).withStyle(ChatFormatting.GRAY), true);
        String name = from.getGameProfile().getName();
        MutableComponent yes = button("message.hypercrown.trade.accept_button", "/trade accept " + name, ChatFormatting.GREEN);
        MutableComponent no = button("message.hypercrown.trade.deny_button", "/trade deny " + name, ChatFormatting.RED);
        to.sendSystemMessage(Component.translatable("message.hypercrown.trade.asked", from.getDisplayName(), REQUEST_SECONDS)
                .withStyle(ChatFormatting.LIGHT_PURPLE).append(" ").append(yes).append(" ").append(no));
        to.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.8f, 1.4f);
        return true;
    }

    private static MutableComponent button(String key, String command, ChatFormatting color) {
        return Component.translatable(key).withStyle(style -> style.withColor(color).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(command))));
    }

    /** {@code to} accepts the request from {@code from} (or their only one, if null), opening the trade window for both. */
    public static int accept(ServerPlayer to, @Nullable ServerPlayer from) {
        Request request = from == null ? only(to) : find(to.getUUID(), from.getUUID());
        if (request == null) return fail(to, from == null ? "message.hypercrown.trade.no_request" : "message.hypercrown.trade.no_request_from",
                from == null ? Component.empty() : from.getDisplayName()) ? 1 : 0;
        remove(request);
        ServerPlayer asker = to.getServer().getPlayerList().getPlayer(request.from());
        if (asker == null) asker = from;
        if (asker == null || asker.hasDisconnected()) return fail(to, "message.hypercrown.trade.gone") ? 1 : 0;
        if (TRADES.containsKey(asker.getUUID()) || TRADES.containsKey(to.getUUID())) return fail(to, "message.hypercrown.trade.they_busy", asker.getDisplayName()) ? 1 : 0;
        open(asker, to);
        return 1;
    }

    /** Opens a trade between two players straight away. */
    public static void open(ServerPlayer a, ServerPlayer b) {
        REQUESTS.remove(a.getUUID());
        REQUESTS.remove(b.getUUID());
        Trade trade = new Trade(a.getUUID(), b.getUUID());
        TRADES.put(a.getUUID(), trade);
        TRADES.put(b.getUUID(), trade);
        send(a, trade);
        send(b, trade);
    }

    private static int deny(ServerPlayer to, @Nullable ServerPlayer from) {
        Request request = from == null ? only(to) : find(to.getUUID(), from.getUUID());
        if (request == null) return fail(to, "message.hypercrown.trade.no_request", Component.empty()) ? 1 : 0;
        remove(request);
        to.sendSystemMessage(Component.translatable("message.hypercrown.trade.denied_you").withStyle(ChatFormatting.GRAY), true);
        ServerPlayer asker = to.getServer().getPlayerList().getPlayer(request.from());
        if (asker != null) asker.sendSystemMessage(Component.translatable("message.hypercrown.trade.denied", to.getDisplayName()).withStyle(ChatFormatting.GRAY), true);
        return 1;
    }

    private static int cancel(ServerPlayer player) {
        if (TRADES.containsKey(player.getUUID())) {
            end(player.getServer(), TRADES.get(player.getUUID()), "message.hypercrown.trade.cancelled", player);
            return 1;
        }
        boolean any = false;
        for (List<Request> list : REQUESTS.values()) any |= list.removeIf(r -> r.from().equals(player.getUUID()));
        player.sendSystemMessage(Component.translatable(any ? "message.hypercrown.trade.withdrawn" : "message.hypercrown.trade.nothing").withStyle(ChatFormatting.GRAY), true);
        return any ? 1 : 0;
    }

    private static boolean fail(ServerPlayer player, String key, Object... args) {
        player.sendSystemMessage(Component.translatable(key, args).withStyle(ChatFormatting.RED), true);
        return false;
    }

    private static @Nullable Request find(UUID to, UUID from) {
        List<Request> list = REQUESTS.get(to);
        if (list == null) return null;
        for (Request r : list) if (r.from().equals(from)) return r;
        return null;
    }

    private static @Nullable Request only(ServerPlayer to) {
        List<Request> list = REQUESTS.get(to.getUUID());
        return list == null || list.isEmpty() ? null : list.get(list.size() - 1);
    }

    private static void remove(Request request) {
        List<Request> list = REQUESTS.get(request.to());
        if (list != null) list.remove(request);
    }

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    // ------------------------------------------------------------------ the window

    /** The gems a player can offer: catastrophe gems in their inventory that are theirs (or unbound), by slot. */
    public static List<Integer> gems(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.getItem() instanceof CatastropheGemItem && (GemBinding.owner(stack) == null || GemBinding.ownedBy(stack, player)))
                slots.add(i);
        }
        return slots;
    }

    /** What one player's window shows. */
    private static void send(ServerPlayer player, Trade trade) {
        MinecraftServer server = player.getServer();
        UUID other = trade.other(player.getUUID());
        ServerPlayer them = server.getPlayerList().getPlayer(other);
        List<Integer> slots = gems(player);
        List<ItemStack> stacks = new ArrayList<>();
        for (int slot : slots) stacks.add(player.getInventory().getItem(slot).copy());
        Component name = them == null ? Component.literal("?") : them.getDisplayName();
        PacketDistributor.sendToPlayer(player, new TradeStatePayload(true, name, slots, stacks, trade.slot(player.getUUID()),
                trade.pick(other), trade.ok(player.getUUID()), trade.ok(other)));
    }

    /** Ends a trade: both windows close, and both are told why ({@code who} is whoever ended it, or null). */
    static void end(MinecraftServer server, Trade trade, String key, @Nullable ServerPlayer who) {
        TRADES.remove(trade.a);
        TRADES.remove(trade.b);
        for (UUID id : new UUID[] {trade.a, trade.b}) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) continue;
            PacketDistributor.sendToPlayer(player, TradeStatePayload.CLOSED);
            if (key != null) player.sendSystemMessage(Component.translatable(key, who == null ? Component.empty() : who.getDisplayName()).withStyle(ChatFormatting.GRAY), true);
        }
    }

    /** A player's action in their window. */
    public static void handle(ServerPlayer player, TradeActionPayload action) {
        Trade trade = TRADES.get(player.getUUID());
        if (trade == null) return;
        MinecraftServer server = player.getServer();
        switch (action.action()) {
            case TradeActionPayload.PICK -> {
                int slot = action.slot();
                if (slot >= 0 && !gems(player).contains(slot)) return;
                trade.pick(player.getUUID(), slot, slot < 0 ? ItemStack.EMPTY : player.getInventory().getItem(slot));
            }
            case TradeActionPayload.CONFIRM -> {
                if (trade.slot(player.getUUID()) < 0 || trade.slot(trade.other(player.getUUID())) < 0) return;
                trade.confirm(player.getUUID(), !trade.ok(player.getUUID()));
                if (trade.okA && trade.okB) {
                    swap(server, trade);
                    return;
                }
            }
            case TradeActionPayload.CANCEL -> {
                end(server, trade, "message.hypercrown.trade.cancelled", player);
                return;
            }
            default -> { return; }
        }
        refresh(server, trade);
    }

    private static void refresh(MinecraftServer server, Trade trade) {
        for (UUID id : new UUID[] {trade.a, trade.b}) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) send(player, trade);
        }
    }

    /** Whether a side's pick is still where it was picked, as it was. */
    private static boolean stillThere(ServerPlayer player, int slot, ItemStack pick) {
        return slot >= 0 && slot < player.getInventory().getContainerSize()
                && ItemStack.isSameItemSameComponents(player.getInventory().getItem(slot), pick) && gems(player).contains(slot);
    }

    /** Both have confirmed: checks it all once more and swaps the gems. Returns whether they swapped. */
    static boolean swap(MinecraftServer server, Trade trade) {
        ServerPlayer a = server.getPlayerList().getPlayer(trade.a), b = server.getPlayerList().getPlayer(trade.b);
        if (a == null || b == null) {
            end(server, trade, "message.hypercrown.trade.gone", null);
            return false;
        }
        return swap(server, trade, a, b);
    }

    static boolean swap(MinecraftServer server, Trade trade, ServerPlayer a, ServerPlayer b) {
        if (!stillThere(a, trade.slotA, trade.pickA) || !stillThere(b, trade.slotB, trade.pickB)) {
            trade.okA = trade.okB = false;
            fail(a, "message.hypercrown.trade.moved");
            fail(b, "message.hypercrown.trade.moved");
            if (!stillThere(a, trade.slotA, trade.pickA)) trade.pick(trade.a, -1, ItemStack.EMPTY);
            if (!stillThere(b, trade.slotB, trade.pickB)) trade.pick(trade.b, -1, ItemStack.EMPTY);
            refresh(server, trade);
            return false;
        }
        ItemStack fromA = a.getInventory().getItem(trade.slotA), fromB = b.getInventory().getItem(trade.slotB);
        if (GemQuality.of(fromA) != GemQuality.of(fromB)) {
            trade.okA = trade.okB = false;
            fail(a, "message.hypercrown.trade.quality");
            fail(b, "message.hypercrown.trade.quality");
            refresh(server, trade);
            return false;
        }
        a.getInventory().setItem(trade.slotA, ItemStack.EMPTY);
        b.getInventory().setItem(trade.slotB, ItemStack.EMPTY);
        a.getInventory().setItem(trade.slotA, rebind(server, fromB, a));
        b.getInventory().setItem(trade.slotB, rebind(server, fromA, b));
        TRADES.remove(trade.a);
        TRADES.remove(trade.b);
        for (ServerPlayer player : new ServerPlayer[] {a, b}) {
            ServerPlayer other = player == a ? b : a;
            PacketDistributor.sendToPlayer(player, TradeStatePayload.CLOSED);
            player.sendSystemMessage(Component.translatable("message.hypercrown.trade.done",
                    player.getInventory().getItem(player == a ? trade.slotA : trade.slotB).getHoverName(), other.getDisplayName()).withStyle(ChatFormatting.GREEN), true);
            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 1.2f);
        }
        return true;
    }

    /** A gem changing hands: bound to its new owner, with a new identity (so no copy of the old one is genuine). */
    static ItemStack rebind(MinecraftServer server, ItemStack gem, ServerPlayer owner) {
        if (GemBinding.owner(gem) == null) return gem;
        GemDuplicates.spend(server, gem);
        gem.remove(ModRegistries.GEM_IDENTITY.get());
        gem.set(ModRegistries.OWNER.get(), new CrownOwner(owner.getUUID(), owner.getGameProfile().getName()));
        GemDuplicates.stamp(server, gem);
        return gem;
    }

    // ------------------------------------------------------------------ the tick, and leaving

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long now = now(server);
        if (now % 20 == 0) {
            for (Iterator<List<Request>> lists = REQUESTS.values().iterator(); lists.hasNext(); ) {
                List<Request> list = lists.next();
                for (Iterator<Request> it = list.iterator(); it.hasNext(); ) {
                    Request r = it.next();
                    if (now < r.until()) continue;
                    it.remove();
                    ServerPlayer from = server.getPlayerList().getPlayer(r.from()), to = server.getPlayerList().getPlayer(r.to());
                    if (from != null) from.sendSystemMessage(Component.translatable("message.hypercrown.trade.expired",
                            to == null ? Component.literal("?") : to.getDisplayName()).withStyle(ChatFormatting.GRAY), true);
                }
                if (list.isEmpty()) lists.remove();
            }
        }
        if (now % REFRESH_TICKS != 0) return;
        for (Trade trade : new java.util.HashSet<>(TRADES.values())) {
            ServerPlayer a = server.getPlayerList().getPlayer(trade.a), b = server.getPlayerList().getPlayer(trade.b);
            if (a == null || b == null) {
                end(server, trade, "message.hypercrown.trade.gone", null);
                continue;
            }
            // A pick that has moved or changed is no longer a pick.
            boolean changed = false;
            if (trade.slotA >= 0 && !stillThere(a, trade.slotA, trade.pickA)) { trade.pick(trade.a, -1, ItemStack.EMPTY); changed = true; }
            if (trade.slotB >= 0 && !stillThere(b, trade.slotB, trade.pickB)) { trade.pick(trade.b, -1, ItemStack.EMPTY); changed = true; }
            if (changed || now % 40 == 0) refresh(server, trade);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        REQUESTS.remove(id);
        for (List<Request> list : REQUESTS.values()) list.removeIf(r -> r.from().equals(id));
        Trade trade = TRADES.get(id);
        if (trade != null && event.getEntity() instanceof ServerPlayer player) end(player.getServer(), trade, "message.hypercrown.trade.left", player);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Trade trade = TRADES.get(player.getUUID());
        if (trade != null) end(player.getServer(), trade, "message.hypercrown.trade.left", player);
    }

    // ------------------------------------------------------------------ for tests

    static @Nullable Trade trade(UUID player) { return TRADES.get(player); }

    static void clear() {
        REQUESTS.clear();
        TRADES.clear();
    }
}
