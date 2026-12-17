package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * A bound gem belongs to its owner and follows them. It is only ever in its owner's inventory, or waiting for them in
 * the world's record (see {@link CrownWorldData#returningGems}) until they are online, alive and have room:
 *
 * <ul>
 * <li>When its owner dies it is taken out of the drops and given back on respawn, one quality tier lower
 * ({@link #onDeath}). With {@code keepInventory} it simply stays, and still loses the tier.</li>
 * <li>Any item entity of it, however it came to be (dropped, thrown, let go of by a mob, left in an old world), is
 * taken back the moment it would enter the world ({@link #onJoin}), so it can't be dropped, picked up or lost. The one
 * exception is a gem its owner drops near the Forging Altar: it floats to the altar, which only its owner can take it
 * from, and back to them (see {@code ForgingAltarBlockEntity#offer}).</li>
 * <li>In anyone else's inventory it goes back to its owner at the next tick ({@link #checkHolder}).</li>
 * <li>Containers, item frames, mobs and decorated pots refuse it (the same rules as the Hypercrown, in
 * {@code CrownContest}); only an anvil or the Celestial Focusing Table may hold it while its owner uses them.</li>
 * </ul>
 *
 * Each move takes the item out of where it was before putting it somewhere else, so nothing is ever copied or lost. And
 * since other mods (graves, corpses, backups) can still copy one, each gem also knows which copy is genuine, and any
 * other is taken away ({@link GemDuplicates}). With {@code ownerBinding} off, none of this applies and gems are ordinary
 * items.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class GemBinding {
    private GemBinding() {}

    private static final int DELIVER_TICKS = 20, WAITING_NOTICE_TICKS = 600;

    public static boolean enabled() {
        return HypercrownConfig.SPEC.isLoaded() && HypercrownConfig.GEM_OWNER_BINDING.get();
    }

    public static @Nullable CrownOwner owner(ItemStack stack) {
        return stack.getItem() instanceof CatastropheGemItem ? stack.get(ModRegistries.OWNER.get()) : null;
    }

    /** Whether this is a bound catastrophe gem that follows its owner (binding is on). */
    public static boolean follows(ItemStack stack) {
        return enabled() && owner(stack) != null;
    }

    public static boolean ownedBy(ItemStack stack, Player player) {
        CrownOwner owner = owner(stack);
        return owner != null && owner.id().equals(player.getUUID());
    }

    /** Whether this player may use the gem's powers: binding is off, or it is theirs. Unbound gems must be bound first. */
    public static boolean usableBy(ItemStack stack, Player player) {
        return !enabled() || ownedBy(stack, player);
    }

    // ------------------------------------------------------------------ sending a gem home

    /** Where {@link #sendHome} put a gem: with its owner, waiting for them, or set aside as a copy that isn't genuine. */
    public enum Destination { INVENTORY, WAITING, SET_ASIDE }

    /**
     * Gives a bound gem to its owner: into their inventory (or empty offhand) if they are online, alive and have room,
     * and otherwise into the world's record to wait for them. The caller must already have taken it out of wherever it
     * was. It gets a new seal on the way, so a copy of it left behind is known for one; a copy that is itself left behind
     * is set aside instead ({@link GemDuplicates#reseal}). Returns where it went.
     */
    public static Destination sendHome(MinecraftServer server, ItemStack stack) {
        CrownOwner owner = owner(stack);
        if (owner == null || stack.isEmpty()) return Destination.WAITING;
        if (!GemDuplicates.reseal(server, stack)) return Destination.SET_ASIDE;
        ServerPlayer player = server.getPlayerList().getPlayer(owner.id());
        if (player != null && give(player, stack)) return Destination.INVENTORY;
        CrownWorldData.get(server).addReturningGem(owner.id(), stack.copy());
        return Destination.WAITING;
    }

    /** Puts a gem into a living player's inventory, or their empty offhand. False (and the stack untouched) if there is no room. */
    private static boolean give(ServerPlayer player, ItemStack stack) {
        if (!player.isAlive() || player.isRemoved() || player.hasDisconnected()) return false;
        // Only into a free slot: vanilla's add() quietly deletes what doesn't fit for a creative player.
        if (player.getInventory().getFreeSlot() >= 0) {
            ItemStack copy = stack.copy();
            if (player.getInventory().add(copy) && copy.isEmpty()) return true;
        }
        if (player.getOffhandItem().isEmpty()) {
            player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, stack.copy());
            return true;
        }
        return false;
    }

    /**
     * Gives this player every gem waiting for them that they have room for (after taking away any that is a copy of one
     * they already have). Returns how many are still waiting.
     */
    public static int deliver(ServerPlayer player) {
        GemDuplicates.audit(player);
        CrownWorldData world = CrownWorldData.get(player.getServer());
        List<ItemStack> waiting = world.returningGems(player.getUUID());
        for (int i = waiting.size() - 1; i >= 0; i--) {
            ItemStack stack = waiting.get(i);
            if (!hasRoom(player)) break;
            ItemStack taken = world.takeReturningGem(player.getUUID(), i);
            if (give(player, taken)) {
                player.displayClientMessage(Component.translatable("message.hypercrown.gem.returned", taken.getHoverName()).withStyle(ChatFormatting.AQUA), false);
            } else {
                world.addReturningGem(player.getUUID(), taken); // no room after all: back to waiting, nothing lost
                break;
            }
        }
        int left = world.returningGems(player.getUUID()).size();
        CrownPlayerData data = CrownHelper.data(player);
        long now = player.getServer().overworld().getGameTime();
        if (left > 0 && player.isAlive() && now - data.gemReturnNotice >= WAITING_NOTICE_TICKS) {
            data.gemReturnNotice = now;
            player.displayClientMessage(Component.translatable("message.hypercrown.gem.waiting", left).withStyle(ChatFormatting.YELLOW), false);
        }
        return left;
    }

    private static boolean hasRoom(ServerPlayer player) {
        return player.isAlive() && (player.getInventory().getFreeSlot() >= 0 || player.getOffhandItem().isEmpty());
    }

    // ------------------------------------------------------------------ keeping it with its owner

    /** Called from the gem's inventory tick: in anyone's inventory but its owner's, it goes back to its owner. */
    public static void checkHolder(ServerPlayer holder, ItemStack stack) {
        if (!follows(stack) || ownedBy(stack, holder) || holder.isCreative()) return;
        if (!remove(holder.getInventory(), stack)) return;
        Component name = stack.getHoverName();
        CrownOwner owner = owner(stack);
        if (sendHome(holder.getServer(), stack) == Destination.SET_ASIDE) return;
        holder.displayClientMessage(Component.translatable("message.hypercrown.gem.returned_home", name, owner.name()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    /** Takes this exact stack out of an inventory. False if it wasn't there. */
    private static boolean remove(Inventory inventory, ItemStack stack) {
        for (var list : List.of(inventory.items, inventory.armor, inventory.offhand))
            for (int i = 0; i < list.size(); i++)
                if (list.get(i) == stack) {
                    list.set(i, ItemStack.EMPTY);
                    return true;
                }
        return false;
    }

    /** A bound gem never stays in the world as an item: it is taken back before the entity is added. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ItemEntity item) || !follows(item.getItem())) return;
        // The one exception: dropped by its owner near the Forging Altar, it floats to the altar (which sees it home).
        if (item.getAge() == 0 && item.getTags().contains(com.hooman.hypercrown.quest.ForgingQuests.OFFERING)) return;
        ItemStack stack = item.getItem().copy();
        item.setItem(ItemStack.EMPTY);
        event.setCanceled(true);
        Entity thrower = item.getOwner();
        Destination destination = sendHome(event.getLevel().getServer(), stack);
        if (destination != Destination.SET_ASIDE && thrower instanceof ServerPlayer player && ownedBy(stack, player))
            player.displayClientMessage(Component.translatable(destination == Destination.INVENTORY
                    ? "message.hypercrown.gem.cannot_drop" : "message.hypercrown.gem.cannot_drop_waiting").withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    /** Belt and braces: an item entity of a bound gem that got into the world anyway can't be picked up by anyone else. */
    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        if (follows(event.getItemEntity().getItem()) && !ownedBy(event.getItemEntity().getItem(), event.getPlayer()))
            event.setCanPickup(TriState.FALSE);
    }

    // ------------------------------------------------------------------ death

    /**
     * The owner died: every gem of theirs, carried or waiting, loses one quality tier. Once per death: a second death
     * event for the same player in the same tick does nothing. Not called for a death a totem prevented.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        degradeOnDeath(player);
    }

    /** Lowers the quality of this player's gems for one death. Returns how many gems lost a tier. */
    public static int degradeOnDeath(ServerPlayer player) {
        if (!HypercrownConfig.GEM_DEATH_QUALITY_LOSS.get()) return 0;
        CrownPlayerData data = CrownHelper.data(player);
        long now = player.getServer().overworld().getGameTime();
        if (data.gemLastDeathTick == now) return 0;
        data.gemLastDeathTick = now;
        int lowered = 0;
        Inventory inventory = player.getInventory();
        for (var list : List.of(inventory.items, inventory.armor, inventory.offhand))
            for (ItemStack stack : list) if (degradesWith(stack, player) && lower(player, stack)) lowered++;
        CrownWorldData world = CrownWorldData.get(player.getServer());
        for (ItemStack stack : world.returningGems(player.getUUID())) if (lower(player, stack)) lowered++;
        if (lowered > 0) world.markReturningChanged();
        return lowered;
    }

    private static boolean degradesWith(ItemStack stack, ServerPlayer player) {
        return stack.getItem() instanceof CatastropheGemItem && (enabled() ? ownedBy(stack, player) : true);
    }

    private static boolean lower(ServerPlayer player, ItemStack stack) {
        if (GemQuality.of(stack) == GemQuality.DORMANT) return false;
        GemQuality now = GemQuality.degrade(stack);
        player.displayClientMessage(Component.translatable(now.dormant() ? "message.hypercrown.gem.degraded_dormant" : "message.hypercrown.gem.degraded",
                stack.getHoverName(), now.label()).withStyle(ChatFormatting.RED), false);
        return true;
    }

    /** The owner's bound gems leave the drops and wait for them to respawn. Before grave mods, which listen later. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        takeFromDrops(player.getServer(), event.getDrops());
    }

    /** Takes every bound gem out of a list of drops and sends it home. Returns how many there were. */
    public static int takeFromDrops(MinecraftServer server, java.util.Collection<ItemEntity> drops) {
        int taken = 0;
        for (var it = drops.iterator(); it.hasNext(); ) {
            ItemEntity drop = it.next();
            if (!follows(drop.getItem())) continue;
            ItemStack stack = drop.getItem().copy();
            drop.setItem(ItemStack.EMPTY);
            it.remove();
            sendHome(server, stack);
            taken++;
        }
        return taken;
    }

    // ------------------------------------------------------------------ giving back

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) deliver(player);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) deliver(player);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) deliver(player);
    }

    /** Once a second, anything still waiting is given to its owner as soon as they have room. */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % DELIVER_TICKS != 0) return;
        CrownWorldData world = CrownWorldData.get(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (!world.returningGems(player.getUUID()).isEmpty()) deliver(player);
    }

    /** For tests and the status command: how many of this player's gems are waiting for them. */
    public static int waiting(MinecraftServer server, UUID player) {
        return CrownWorldData.get(server).returningGems(player).size();
    }
}
