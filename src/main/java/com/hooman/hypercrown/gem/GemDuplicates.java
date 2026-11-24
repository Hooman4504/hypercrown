package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Keeps every bound gem to one copy, however a copy came to be: a grave or corpse mod that copies the inventory on death
 * while the gem goes home on its own, a restored backup, a creative middle-click, another mod's bug.
 *
 * <p>Each bound gem carries a {@link GemIdentity}: an id for its whole life and a seal that changes whenever it is sent home
 * (on death, when it is dropped, when someone else picks it up). The {@link GemLedger} knows each gem's current seal. So a
 * copy left behind (in a corpse, say) has the old seal, and once it turns up again it is known for what it is. A player's
 * gems are looked over ({@link #audit}): their inventory, their reliquary vault and the gems waiting for them, twice a
 * second, whenever a copy that isn't genuine ticks in their inventory, and before a gem is delivered, enhanced, recharged
 * or socketed (so a copy can't be used up before it is noticed).</p>
 *
 * <ul>
 * <li>Of the copies of one gem, the genuine one stays. A second copy with the same seal (an exact twin) goes too.</li>
 * <li>If none of a player's copies is genuine and the gem hasn't been used up, the first is taken as genuine: the world
 * may have been saved before the player was, in a crash, and a real gem must never be lost to that.</li>
 * <li>A gem used up (enhanced, socketed, spent recharging another) has no genuine copy left: any copy that turns up goes.</li>
 * <li>Gems bound before identities existed have nothing to tell copies apart. With {@code removeOldDuplicates}, a player
 * keeps one of each such gem (the best: a gem with an identity, else the highest quality and most charges).</li>
 * </ul>
 *
 * Nothing taken is destroyed: it goes into the ledger, where an operator can see it and give it back
 * ({@code /hypercrown gems setaside} and {@code restore}).
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class GemDuplicates {
    private GemDuplicates() {}

    /** How often every online player's gems are looked over, in ticks. */
    private static final int AUDIT_TICKS = 10;

    /** Why a copy was taken away (also the reason kept with it). */
    public enum Reason {
        /** A copy left behind when the gem moved on. */
        LEFT_BEHIND("left_behind"),
        /** An exact second copy. */
        TWIN("twin"),
        /** A copy of a gem that has been used up. */
        USED_UP("used_up"),
        /** A second of the same gem from before identities. */
        OLD_DUPLICATE("old_duplicate");

        public final String id;

        Reason(String id) { this.id = id; }
    }

    // ------------------------------------------------------------------ identities

    /** Gives a gem that has just been bound its identity (nothing for an unbound gem, or one that has one). */
    public static void stamp(MinecraftServer server, ItemStack stack) {
        CrownOwner owner = GemBinding.owner(stack);
        if (owner == null || stack.has(ModRegistries.GEM_IDENTITY.get())) return;
        GemIdentity identity = new GemIdentity(UUID.randomUUID(), newSeal());
        stack.set(ModRegistries.GEM_IDENTITY.get(), identity);
        GemLedger.get(server).record(identity.id(), owner.id(), identity.seal());
    }

    private static long newSeal() {
        long seal;
        do seal = ThreadLocalRandom.current().nextLong(); while (seal == 0);
        return seal;
    }

    /**
     * Whether this copy may be used up (enhanced, recharged with, socketed): an unbound gem, binding off, or a bound gem
     * with an identity whose seal is the ledger's and that hasn't been used up. A bound gem without an identity hasn't been
     * looked over yet, and isn't.
     */
    public static boolean verified(MinecraftServer server, ItemStack stack) {
        if (!GemBinding.follows(stack)) return true;
        GemIdentity identity = stack.get(ModRegistries.GEM_IDENTITY.get());
        if (identity == null) return false;
        GemLedger.Entry entry = GemLedger.get(server).entry(identity.id());
        return entry == null || (!entry.spent() && entry.seal() == identity.seal());
    }

    /** Whether two stacks are copies of one gem. */
    public static boolean sameGem(ItemStack a, ItemStack b) {
        GemIdentity x = a.get(ModRegistries.GEM_IDENTITY.get()), y = b.get(ModRegistries.GEM_IDENTITY.get());
        return x != null && y != null && x.id().equals(y.id());
    }

    /** This gem has been used up: from now on no copy of it is genuine. */
    public static void spend(MinecraftServer server, ItemStack stack) {
        if (!GemBinding.follows(stack)) return;
        GemIdentity identity = stack.get(ModRegistries.GEM_IDENTITY.get());
        if (identity != null) GemLedger.get(server).spend(identity.id());
    }

    /**
     * A gem is being sent home. If it is the genuine copy it gets a new seal, so any copy left behind (in a corpse, say)
     * no longer is, and this returns true. A copy that isn't genuine is set aside instead, and this returns false. A gem
     * from before identities is left as it is: it is looked over once it reaches its owner.
     */
    public static boolean reseal(MinecraftServer server, ItemStack stack) {
        CrownOwner owner = GemBinding.owner(stack);
        GemIdentity identity = stack.get(ModRegistries.GEM_IDENTITY.get());
        if (owner == null || identity == null || !GemBinding.enabled()) return true;
        GemLedger ledger = GemLedger.get(server);
        GemLedger.Entry entry = ledger.entry(identity.id());
        if (entry != null && (entry.spent() || entry.seal() != identity.seal())) {
            setAside(server, owner.id(), null, stack, entry.spent() ? Reason.USED_UP : Reason.LEFT_BEHIND);
            return false;
        }
        GemIdentity next = new GemIdentity(identity.id(), newSeal());
        stack.set(ModRegistries.GEM_IDENTITY.get(), next);
        ledger.record(next.id(), owner.id(), next.seal());
        return true;
    }

    // ------------------------------------------------------------------ looking over a player's gems

    /** Where one of a player's gems is, and how to take it out of there. */
    private record Place(ItemStack stack, int order, Runnable take) {}

    /**
     * Called from a gem's inventory tick: a bound gem of the holder's that has no identity yet, or isn't the genuine copy,
     * has their gems looked over at once. True if this stack was taken away.
     */
    public static boolean check(ServerPlayer holder, ItemStack stack) {
        if (!GemBinding.follows(stack) || !GemBinding.ownedBy(stack, holder)) return false;
        GemIdentity identity = stack.get(ModRegistries.GEM_IDENTITY.get());
        if (identity != null) {
            GemLedger.Entry entry = GemLedger.get(holder.getServer()).entry(identity.id());
            if (entry != null && !entry.spent() && entry.seal() == identity.seal()) return false;
        }
        audit(holder);
        return stack.isEmpty() || !stillHeld(holder, stack);
    }

    private static boolean stillHeld(ServerPlayer holder, ItemStack stack) {
        Inventory inventory = holder.getInventory();
        for (var list : List.of(inventory.items, inventory.armor, inventory.offhand))
            for (ItemStack held : list) if (held == stack) return true;
        return false;
    }

    /**
     * Looks over this player's gems, everywhere they can be (inventory, reliquary vault, waiting for them), and takes
     * away every copy that isn't genuine (see the class notes). Returns how many were taken.
     */
    public static int audit(ServerPlayer owner) {
        if (!GemBinding.enabled() || owner.getServer() == null) return 0;
        MinecraftServer server = owner.getServer();
        List<Place> places = places(owner);
        if (places.isEmpty()) return 0;
        GemLedger ledger = GemLedger.get(server);
        int taken = 0;

        // Gems with an identity: by gem, the genuine copy stays.
        Map<UUID, List<Place>> byId = new LinkedHashMap<>();
        List<Place> old = new ArrayList<>();
        for (Place place : places) {
            GemIdentity identity = place.stack().get(ModRegistries.GEM_IDENTITY.get());
            if (identity == null) old.add(place);
            else byId.computeIfAbsent(identity.id(), id -> new ArrayList<>()).add(place);
        }
        Set<Item> kept = new HashSet<>();
        for (var group : byId.entrySet()) {
            GemLedger.Entry entry = ledger.entry(group.getKey());
            Place keep = null;
            Reason reason = Reason.TWIN;
            if (entry != null && entry.spent()) reason = Reason.USED_UP;
            else {
                if (entry != null)
                    for (Place place : group.getValue())
                        if (place.stack().get(ModRegistries.GEM_IDENTITY.get()).seal() == entry.seal()) {
                            keep = place;
                            break;
                        }
                if (keep == null) {
                    // Unknown to the ledger, or none of these is the genuine copy (the world may have been saved before
                    // the player): the first is taken as the genuine one.
                    keep = group.getValue().get(0);
                    GemIdentity identity = keep.stack().get(ModRegistries.GEM_IDENTITY.get());
                    if (entry != null) HypercrownMod.LOGGER.warn("Gem {} of {}: no carried copy had the recorded seal; keeping the first one.",
                            identity.id(), owner.getGameProfile().getName());
                    ledger.record(identity.id(), owner.getUUID(), identity.seal());
                }
                kept.add(keep.stack().getItem());
            }
            for (Place place : group.getValue()) {
                if (place == keep) continue;
                Reason why = reason == Reason.TWIN && keep != null
                        && place.stack().get(ModRegistries.GEM_IDENTITY.get()).seal() != keep.stack().get(ModRegistries.GEM_IDENTITY.get()).seal()
                        ? Reason.LEFT_BEHIND : reason;
                take(server, owner, place, why);
                taken++;
            }
        }

        // Gems from before identities: one of each kind stays (if old duplicates are to be removed), and gets an identity.
        if (!old.isEmpty()) {
            boolean removeOld = HypercrownConfig.SPEC.isLoaded() && HypercrownConfig.GEM_REMOVE_OLD_DUPLICATES.get();
            Map<Item, List<Place>> byItem = new LinkedHashMap<>();
            for (Place place : old) byItem.computeIfAbsent(place.stack().getItem(), item -> new ArrayList<>()).add(place);
            for (var group : byItem.entrySet()) {
                if (!removeOld) {
                    for (Place place : group.getValue()) stamp(server, place.stack());
                    continue;
                }
                Place best = kept.contains(group.getKey()) ? null : best(group.getValue());
                for (Place place : group.getValue()) {
                    if (place == best) stamp(server, place.stack());
                    else {
                        take(server, owner, place, Reason.OLD_DUPLICATE);
                        taken++;
                    }
                }
            }
        }
        return taken;
    }

    /** The one to keep of several old copies: the highest quality, then the most charges, then the first. */
    private static Place best(List<Place> places) {
        Place best = places.get(0);
        for (Place place : places) if (better(place.stack(), best.stack())) best = place;
        return best;
    }

    private static boolean better(ItemStack a, ItemStack b) {
        int quality = Integer.compare(GemQuality.of(a).tier(), GemQuality.of(b).tier());
        if (quality != 0) return quality > 0;
        boolean spentA = GemActivationHandler.spent(a), spentB = GemActivationHandler.spent(b);
        if (spentA != spentB) return spentB;
        return a.getDamageValue() < b.getDamageValue();
    }

    /** Every bound gem of this player's: their offhand, their inventory, their armor, their vault, then those waiting. */
    private static List<Place> places(ServerPlayer owner) {
        List<Place> places = new ArrayList<>();
        int order = 0;
        Inventory inventory = owner.getInventory();
        for (var list : List.of(inventory.offhand, inventory.items, inventory.armor))
            for (int i = 0; i < list.size(); i++) {
                ItemStack stack = list.get(i);
                int slot = i;
                if (isGem(stack, owner)) places.add(new Place(stack, order, () -> {
                    if (list.get(slot) == stack) list.set(slot, ItemStack.EMPTY);
                }));
                order++;
            }
        SimpleContainer vault = CrownHelper.data(owner).reliquary;
        for (int i = 0; i < vault.getContainerSize(); i++) {
            ItemStack stack = vault.getItem(i);
            int slot = i;
            if (isGem(stack, owner)) places.add(new Place(stack, order, () -> {
                if (vault.getItem(slot) == stack) vault.setItem(slot, ItemStack.EMPTY);
            }));
            order++;
        }
        CrownWorldData world = CrownWorldData.get(owner.getServer());
        for (ItemStack stack : List.copyOf(world.returningGems(owner.getUUID())))
            if (isGem(stack, owner)) places.add(new Place(stack, order++, () -> world.removeReturningGem(owner.getUUID(), stack)));
        return places;
    }

    private static boolean isGem(ItemStack stack, ServerPlayer owner) {
        return stack.getItem() instanceof CatastropheGemItem && GemBinding.ownedBy(stack, owner);
    }

    private static void take(MinecraftServer server, ServerPlayer owner, Place place, Reason reason) {
        place.take().run();
        setAside(server, owner.getUUID(), owner, place.stack(), reason);
    }

    /** Keeps a taken copy in the ledger, tells its owner if they are here, and logs it. */
    private static void setAside(MinecraftServer server, UUID owner, @Nullable ServerPlayer online, ItemStack stack, Reason reason) {
        GemLedger.get(server).setAside(owner, stack, reason.id, server.overworld().getGameTime());
        GemIdentity identity = stack.get(ModRegistries.GEM_IDENTITY.get());
        HypercrownMod.LOGGER.info("Took a copy of {} (gem {}) from {}: {}.", stack.getHoverName().getString(),
                identity == null ? "from before identities" : identity.id(), online != null ? online.getGameProfile().getName() : owner, reason.id);
        ServerPlayer player = online != null ? online : server.getPlayerList().getPlayer(owner);
        if (player != null)
            player.displayClientMessage(Component.translatable("message.hypercrown.gem.duplicate." + reason.id, stack.getHoverName())
                    .withStyle(ChatFormatting.LIGHT_PURPLE), false);
    }

    // ------------------------------------------------------------------ when

    /** Twice a second, every online player's gems are looked over. */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % AUDIT_TICKS != 0 || !GemBinding.enabled()) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) audit(player);
    }

    // ------------------------------------------------------------------ operators

    /**
     * /hypercrown gems setaside &lt;player&gt; lists what was taken from them; /hypercrown gems restore &lt;player&gt;
     * &lt;n&gt; gives one back (as a gem of its own); /hypercrown gems audit &lt;players&gt; looks their gems over now.
     */
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hypercrown").requires(s -> s.hasPermission(2))
                .then(Commands.literal("gems")
                        .then(Commands.literal("setaside").then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                            ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
                            List<GemLedger.SetAside> copies = GemLedger.get(ctx.getSource().getServer()).setAside(player.getUUID());
                            if (copies.isEmpty()) {
                                ctx.getSource().sendSuccess(() -> Component.translatable("message.hypercrown.gem.setaside.none", player.getDisplayName()), false);
                                return 0;
                            }
                            long now = ctx.getSource().getServer().overworld().getGameTime();
                            ctx.getSource().sendSuccess(() -> Component.translatable("message.hypercrown.gem.setaside.header", player.getDisplayName(), copies.size()), false);
                            for (int i = 0; i < copies.size(); i++) {
                                GemLedger.SetAside copy = copies.get(i);
                                int index = i;
                                long minutes = Math.max(0, (now - copy.when()) / 1200);
                                ctx.getSource().sendSuccess(() -> Component.translatable("message.hypercrown.gem.setaside.line", index,
                                        copy.stack().getHoverName(), GemQuality.of(copy.stack()).label(),
                                        Component.translatable("message.hypercrown.gem.setaside.reason." + copy.reason()), minutes), false);
                            }
                            return copies.size();
                        })))
                        .then(Commands.literal("restore").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("index", IntegerArgumentType.integer(0)).executes(ctx -> {
                                    ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
                                    int index = IntegerArgumentType.getInteger(ctx, "index");
                                    ItemStack restored = restore(player, index);
                                    if (restored.isEmpty()) {
                                        ctx.getSource().sendFailure(Component.translatable("message.hypercrown.gem.setaside.missing", index));
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.translatable("message.hypercrown.gem.setaside.restored",
                                            restored.getHoverName(), player.getDisplayName()), true);
                                    return 1;
                                }))))
                        .then(Commands.literal("audit").then(Commands.argument("players", EntityArgument.players()).executes(ctx -> {
                            Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "players");
                            int taken = 0;
                            for (ServerPlayer player : players) taken += audit(player);
                            int total = taken;
                            ctx.getSource().sendSuccess(() -> Component.translatable("message.hypercrown.gem.audit.done", players.size(), total), true);
                            return total;
                        })))));
    }

    /**
     * Gives a set-aside copy back to its owner as a gem of its own (a new identity, so it is never taken for a copy of
     * the one they have). Empty if there was nothing at that index.
     */
    public static ItemStack restore(ServerPlayer owner, int index) {
        MinecraftServer server = owner.getServer();
        GemLedger.SetAside copy = GemLedger.get(server).release(owner.getUUID(), index);
        if (copy == null) return ItemStack.EMPTY;
        ItemStack stack = copy.stack().copy();
        stack.remove(ModRegistries.GEM_IDENTITY.get());
        stack.set(ModRegistries.OWNER.get(), new CrownOwner(owner.getUUID(), owner.getGameProfile().getName()));
        stamp(server, stack);
        GemBinding.sendHome(server, stack);
        return stack;
    }
}
