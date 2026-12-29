package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.MinecartHopper;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The rules that make the one Hypercrown something a server fights over. With {@code crownContest} on, the world's crown
 * is always either worn or lying in the world: it is pulled onto its holder's head, cannot be stored in a container, an
 * item frame or on a mob, goes straight to whoever kills its holder, and belongs to whoever picks it up. A holder who
 * logs out leaves it hanging where they stood for a short grace, unless they had just been fighting another player, in
 * which case it falls at once. A crown on the ground keeps its chunk loaded, so it is never out of the world's reach.
 * The Dragon Egg, which the crown is made from, gets the same protection from being stored or destroyed.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class CrownContest {
    private CrownContest() {}

    // Optional server-side roles that cannot inherit a crown or draw power from the gems.
    private static java.util.function.Predicate<ServerPlayer> excluded = p -> false;
    public static void excludeRole(java.util.function.Predicate<ServerPlayer> role) { excluded = excluded.or(role); }
    public static boolean excluded(ServerPlayer p) { return excluded.test(p); }

    private static final TicketController CHUNKS = new TicketController(HypercrownMod.id("dropped_crown"));
    /** Tickets are held in this one name, so the crown's can be told apart from anything else keeping chunks loaded. */
    private static final UUID TICKET_OWNER = UUID.nameUUIDFromBytes("hypercrown:dropped_crown".getBytes());
    /** A loaded chunk is let go once the crown has not been seen in it for this long. */
    private static final int CHUNK_RELEASE_TICKS = 60;
    /** How long a mob that was made to give up the crown or the egg must wait to pick it up again. */
    private static final int MOB_PICKUP_DELAY = 100;
    private static long crownLastSeen = -1;
    /** Where the crown was last seen lying in the world, for the contest bar. */
    private static @Nullable Dropped lastDropped;
    private static long lastDroppedTick = -1;

    /** A crown lying in the world: where, until when it hangs for its holder (0 if it doesn't), and whose it is. */
    public record Dropped(ResourceKey<net.minecraft.world.level.Level> dimension, Vec3 position, long hangUntil, String owner) {}

    @EventBusSubscriber(modid = HypercrownMod.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent
        public static void onTickets(RegisterTicketControllersEvent event) {
            event.register(CHUNKS);
        }
    }

    public static boolean active() {
        return HypercrownConfig.SPEC.isLoaded() && HypercrownConfig.CROWN_CONTEST.get();
    }

    private static boolean guardsEgg() {
        return HypercrownConfig.SPEC.isLoaded() && HypercrownConfig.GUARD_DRAGON_EGG.get();
    }

    /** Whether this is the world's one forged Hypercrown, rather than a stale, reset or creative copy. */
    public static boolean isWorldCrown(MinecraftServer server, ItemStack stack) {
        if (!stack.is(ModRegistries.HYPERCROWN.get())) return false;
        UUID id = stack.get(ModRegistries.CROWN_ID.get());
        return id != null && id.equals(CrownWorldData.get(server).crownId());
    }

    /** Whether the contest rules keep this item out of containers and away from mobs. */
    public static boolean contested(MinecraftServer server, ItemStack stack) {
        return (active() && isWorldCrown(server, stack)) || (guardsEgg() && stack.is(Items.DRAGON_EGG))
                || com.hooman.hypercrown.gem.GemBinding.follows(stack);
    }

    /**
     * The only screens a bound gem may sit in: an anvil (to repair it), the Celestial Focusing Table (to enhance it) and
     * the Gem Reliquary (its owner's own vault, which takes only their gems).
     */
    private static boolean holdsGems(AbstractContainerMenu menu) {
        return menu instanceof net.minecraft.world.inventory.AnvilMenu
                || menu instanceof com.hooman.hypercrown.block.GemReliquaryBlock.Menu
                || menu instanceof com.hooman.hypercrown.block.CelestialFocusingTableBlock.FocusingCraftingMenu;
    }

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    private static void announce(MinecraftServer server, String key, Object... args) {
        server.getPlayerList().broadcastSystemMessage(Component.translatable(key, args).withStyle(ChatFormatting.GOLD), false);
    }

    // ------------------------------------------------------------------ ownership

    /** Makes this player the crown's owner and the world's recorded holder. */
    public static void claim(ServerPlayer player, ItemStack crown) {
        crown.remove(ModRegistries.HANG_UNTIL.get());
        crown.set(ModRegistries.OWNER.get(), new CrownOwner(player.getUUID(), player.getGameProfile().getName()));
        CrownWorldData world = CrownWorldData.get(player.getServer());
        // A new holder starts their time from nothing.
        if (!player.getUUID().equals(world.currentOwner())) world.resetHold();
        world.transferOwnership(player.getUUID());
    }

    /** Puts the crown on the player's head; whatever was there goes into their inventory, or at their feet. */
    public static void wear(ServerPlayer player, ItemStack crown) {
        ItemStack old = player.getItemBySlot(EquipmentSlot.HEAD);
        player.setItemSlot(EquipmentSlot.HEAD, crown);
        if (!old.isEmpty() && old != crown && !player.getInventory().add(old)) player.drop(old, false);
    }

    /** Called from the crown's inventory tick: a crown carried anywhere but the head is moved there. */
    public static void enforceWorn(ServerPlayer player, ItemStack crown) {
        if (!active() || player.isCreative() || player.isSpectator() || !isWorldCrown(player.getServer(), crown)) return;
        if (excluded(player)) {
            remove(player, crown);
            player.drop(crown, false);
            CrownWorldData.get(player.getServer()).resetHold();
            return;
        }
        if (player.getItemBySlot(EquipmentSlot.HEAD) == crown) return;
        Inventory inventory = player.getInventory();
        ItemStack old = player.getItemBySlot(EquipmentSlot.HEAD);
        int slot = -1;
        for (int i = 0; i < inventory.items.size(); i++) if (inventory.items.get(i) == crown) slot = i;
        if (slot >= 0) inventory.items.set(slot, old);
        else if (inventory.offhand.get(0) == crown) inventory.offhand.set(0, old);
        else return;
        player.setItemSlot(EquipmentSlot.HEAD, crown);
    }

    /** The world's crown wherever it is on this player, or empty. */
    private static ItemStack findCrown(ServerPlayer player) {
        for (ItemStack stack : player.getInventory().armor) if (isWorldCrown(player.getServer(), stack)) return stack;
        for (ItemStack stack : player.getInventory().items) if (isWorldCrown(player.getServer(), stack)) return stack;
        for (ItemStack stack : player.getInventory().offhand) if (isWorldCrown(player.getServer(), stack)) return stack;
        return ItemStack.EMPTY;
    }

    public static void remove(ServerPlayer player, ItemStack crown) {
        Inventory inventory = player.getInventory();
        for (var list : java.util.List.of(inventory.armor, inventory.items, inventory.offhand))
            for (int i = 0; i < list.size(); i++) if (list.get(i) == crown) list.set(i, ItemStack.EMPTY);
    }

    // ------------------------------------------------------------------ death, pickup and logging out

    /** The holder's killer takes the crown straight onto their head; any other death leaves it where they fell. */
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        MinecraftServer server = victim.getServer();
        event.getDrops().removeIf(drop -> {
            if (!isWorldCrown(server, drop.getItem())) return false;
            ServerPlayer killer = victim.getKillCredit() instanceof ServerPlayer p && p != victim && p.isAlive() && !p.hasDisconnected() ? p : null;
            if (killer == null || excluded(killer)) {
                CrownWorldData.get(server).resetHold();
                announce(server, "message.hypercrown.crown.fell", victim.getDisplayName());
                return false;
            }
            giveToKiller(victim, killer, drop.getItem());
            return true;
        });
    }

    public static void giveToKiller(ServerPlayer victim, ServerPlayer killer, ItemStack crown) {
        claim(killer, crown);
        wear(killer, crown);
        announce(killer.getServer(), "message.hypercrown.crown.taken", killer.getDisplayName(), victim.getDisplayName());
    }

    /** While the winner is ascended, no one else can pick up their crown. */
    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        if (!active() || !(event.getPlayer() instanceof ServerPlayer player) || !isWorldCrown(player.getServer(), event.getItemEntity().getItem())) return;
        if (excluded(player) || (CrownSeasons.ascending(player.getServer()) && !CrownSeasons.isAscendedWinner(player))) event.setCanPickup(TriState.FALSE);
    }

    @SubscribeEvent
    public static void onPickedUp(ItemEntityPickupEvent.Post event) {
        if (!active() || !(event.getPlayer() instanceof ServerPlayer player) || !event.getCurrentStack().isEmpty()) return;
        MinecraftServer server = player.getServer();
        if (!isWorldCrown(server, event.getOriginalStack())) return;
        CrownWorldData world = CrownWorldData.get(server);
        if (event.getItemEntity().getUUID().equals(world.hangingEntity())) world.clearHanging();
        ItemStack crown = findCrown(player);
        if (crown.isEmpty()) return;
        boolean wasTheirs = player.getUUID().equals(world.currentOwner());
        claim(player, crown);
        if (!wasTheirs) announce(server, "message.hypercrown.crown.claimed", player.getDisplayName());
        enforceWorn(player, crown);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!active() || !(event.getEntity() instanceof ServerPlayer player)) return;
        // The ascended winner's crown is theirs until the season ends; it leaves with them.
        if (CrownSeasons.isAscendedWinner(player)) return;
        ItemStack crown = findCrown(player);
        if (crown.isEmpty()) return;
        long sinceFight = now(player.getServer()) - CrownHelper.data(player).lastPvpTick;
        boolean fleeing = sinceFight <= HypercrownConfig.COMBAT_LOG_SECONDS.get() * 20L;
        // Out of a fight, a holder with a pedestal sends the crown home to it; in one, the pedestal doesn't help.
        if (!fleeing && com.hooman.hypercrown.block.CrownPedestalBlock.sendHome(player, crown)) return;
        leave(player, crown, fleeing);
    }

    /**
     * Takes the crown off a player who is leaving and puts it in the world where they stood. Out of a fight, it hangs
     * there for the grace period; in one, it falls at once.
     */
    public static ItemEntity leave(ServerPlayer player, ItemStack crown, boolean fleeingFight) {
        remove(player, crown);
        MinecraftServer server = player.getServer();
        ServerLevel level = player.serverLevel();
        int grace = HypercrownConfig.LOGOUT_GRACE_SECONDS.get();
        boolean hangs = !fleeingFight && grace > 0;
        if (hangs) crown.set(ModRegistries.HANG_UNTIL.get(), now(server) + grace * 20L);
        ItemEntity item = new ItemEntity(level, player.getX(), player.getY() + 1.0, player.getZ(), crown, 0, 0, 0);
        item.setNoPickUpDelay();
        item.setNoGravity(hangs);
        level.addFreshEntity(item);
        keepLoaded(level, item.chunkPosition());
        CrownWorldData world = CrownWorldData.get(server);
        if (hangs) {
            world.setHanging(player.getUUID(), level.dimension().location().toString(), item.getUUID());
            announce(server, "message.hypercrown.crown.hanging", player.getDisplayName(), grace);
        } else {
            world.clearHanging();
            world.resetHold();
            announce(server, fleeingFight ? "message.hypercrown.crown.combat_log" : "message.hypercrown.crown.left", player.getDisplayName());
        }
        return item;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) reclaimHanging(player);
    }

    /** Back in time: the crown still hanging where this player left it goes back on their head. */
    public static boolean reclaimHanging(ServerPlayer player) {
        if (!active()) return false;
        CrownWorldData world = CrownWorldData.get(player.getServer());
        if (excluded(player) || !player.getUUID().equals(world.hangingFor())) return false;
        ServerLevel level = player.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(world.hangingDim())));
        Entity entity = level == null ? null : level.getEntity(world.hangingEntity());
        world.clearHanging();
        if (!(entity instanceof ItemEntity item) || !item.isAlive() || !item.getItem().has(ModRegistries.HANG_UNTIL.get())) return false;
        ItemStack crown = item.getItem().copy();
        item.discard();
        claim(player, crown);
        wear(player, crown);
        player.displayClientMessage(Component.translatable("message.hypercrown.crown.reclaimed").withStyle(ChatFormatting.GOLD), false);
        return true;
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim) || !(event.getSource().getEntity() instanceof ServerPlayer attacker) || attacker == victim) return;
        long now = now(victim.getServer());
        CrownHelper.data(victim).lastPvpTick = now;
        CrownHelper.data(attacker).lastPvpTick = now;
    }

    // ------------------------------------------------------------------ keeping it out of storage

    /** A container screen can't take the crown or the egg: anything put in one comes straight back. */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;
        AbstractContainerMenu menu = player.containerMenu;
        if (menu == player.inventoryMenu) return;
        for (Slot slot : menu.slots) {
            // A result slot only shows what taking it would make; moving that out would copy it, not move it.
            if (slot.container instanceof Inventory || slot.container instanceof net.minecraft.world.inventory.ResultContainer) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty() || !contested(player.getServer(), stack)) continue;
            // A smithing table may trim the crown: it only ever hands back the crown it was given, trimmed or not.
            if (menu instanceof net.minecraft.world.inventory.SmithingMenu && stack.is(ModRegistries.HYPERCROWN.get())) continue;
            boolean gem = com.hooman.hypercrown.gem.GemBinding.follows(stack);
            if (gem && holdsGems(menu)) continue;
            slot.set(ItemStack.EMPTY);
            if (!player.getInventory().add(stack)) player.drop(stack, false); // a bound gem dropped this way goes home
            player.displayClientMessage(Component.translatable(gem ? "message.hypercrown.gem.cannot_store" : stack.is(Items.DRAGON_EGG)
                    ? "message.hypercrown.egg.cannot_store" : "message.hypercrown.crown.cannot_store").withStyle(ChatFormatting.RED), true);
            menu.broadcastChanges();
        }
    }

    /** Mobs and armor stands can't keep the crown or the egg; they let go of it. */
    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity instanceof Player || entity.level().isClientSide || event.getTo().isEmpty()) return;
        if (!contested(entity.getServer(), event.getTo())) return;
        ItemStack stack = event.getTo().copy();
        entity.setItemSlot(event.getSlot(), ItemStack.EMPTY);
        ItemEntity item = new ItemEntity(entity.level(), entity.getX(), entity.getY() + 0.5, entity.getZ(), stack);
        item.setPickUpDelay(MOB_PICKUP_DELAY);
        entity.level().addFreshEntity(item);
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        refuseFrame(event, event.getTarget());
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        refuseFrame(event, event.getTarget());
    }

    private static void refuseFrame(PlayerInteractEvent event, Entity target) {
        if (!(target instanceof ItemFrame) || event.getLevel().isClientSide || !contested(event.getEntity().getServer(), event.getItemStack())) return;
        if (event instanceof PlayerInteractEvent.EntityInteract interact) { interact.setCanceled(true); interact.setCancellationResult(InteractionResult.FAIL); }
        if (event instanceof PlayerInteractEvent.EntityInteractSpecific interact) { interact.setCanceled(true); interact.setCancellationResult(InteractionResult.FAIL); }
    }

    /** A decorated pot takes items without opening a screen, so it is refused directly. */
    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide || !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof DecoratedPotBlock)) return;
        if (contested(event.getEntity().getServer(), event.getItemStack())) event.setUseBlock(TriState.FALSE);
    }

    // ------------------------------------------------------------------ on the ground

    @SubscribeEvent
    public static void onItemTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ItemEntity item) || item.level().isClientSide || !guardsEgg() || !item.getItem().is(Items.DRAGON_EGG)) return;
        guardDropped(item);
    }

    /**
     * Keeps a dropped crown or egg in the world: it cannot be destroyed or despawn, will not fall out of the world or into
     * a hopper, and hangs still while its holder's grace lasts. Returns false; the item's own tick still runs.
     */
    public static boolean guardDropped(ItemEntity item) {
        if (CrownSeasons.retired(item.getServer(), item.getItem())) { // a past season's crown shatters where it lies
            item.discard();
            return true;
        }
        item.setUnlimitedLifetime();
        if (!item.isInvulnerable()) item.setInvulnerable(true); // fire, lava, cactus and explosions
        MinecraftServer server = item.getServer();
        ItemStack stack = item.getItem();
        boolean crown = active() && isWorldCrown(server, stack);
        boolean hover = false;
        Long until = stack.get(ModRegistries.HANG_UNTIL.get());
        if (until != null) {
            if (now(server) < until) {
                hover = true;
                item.setDeltaMovement(Vec3.ZERO);
            } else {
                stack.remove(ModRegistries.HANG_UNTIL.get());
                CrownWorldData.get(server).clearHanging();
                CrownWorldData.get(server).resetHold();
                announce(server, "message.hypercrown.crown.dropped");
            }
        }
        int minY = item.level().getMinBuildHeight();
        if (item.getY() < minY + 1) {
            Entity thrower = item.getOwner();
            if (thrower != null && thrower.level() == item.level()) item.teleportTo(thrower.getX(), thrower.getY() + 1, thrower.getZ());
            else item.setPos(item.getX(), minY + 1, item.getZ());
            item.setDeltaMovement(Vec3.ZERO);
        }
        if (item.getY() < minY + 1.5) hover = true; // stays floating above the void until someone comes for it
        double ceiling = hopperCeiling(item);
        if (!Double.isNaN(ceiling)) {
            if (item.getY() < ceiling) item.setPos(item.getX(), ceiling, item.getZ());
            item.setDeltaMovement(Vec3.ZERO);
            hover = true;
        }
        item.setNoGravity(hover);
        if (crown) {
            item.setGlowingTag(true);
            if (item.level() instanceof ServerLevel level) keepLoaded(level, item.chunkPosition());
            Long hang = stack.get(ModRegistries.HANG_UNTIL.get());
            CrownOwner owner = stack.get(ModRegistries.OWNER.get());
            lastDropped = new Dropped(item.level().dimension(), item.position(), hang == null ? 0 : hang, owner == null ? "?" : owner.name());
            lastDroppedTick = now(server);
        } else if (stack.is(Items.DRAGON_EGG)) {
            DragonEggTracker.seenDropped(item);
        }
        return false;
    }

    /** The top of any hopper's intake that this item is in, or NaN. Items above that height are out of its reach. */
    private static double hopperCeiling(ItemEntity item) {
        AABB box = item.getBoundingBox();
        double top = Double.NaN;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY - 2, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ)))
            if (item.level().getBlockEntity(pos) instanceof Hopper hopper) top = reach(hopper, box, top);
        for (MinecartHopper cart : item.level().getEntitiesOfClass(MinecartHopper.class, box.inflate(2))) top = reach(cart, box, top);
        return top;
    }

    private static double reach(Hopper hopper, AABB box, double top) {
        AABB intake = hopper.getSuckAabb().move(hopper.getLevelX() - 0.5, hopper.getLevelY() - 0.5, hopper.getLevelZ() - 0.5);
        if (!intake.intersects(box)) return top;
        return Double.isNaN(top) ? intake.maxY + 0.01 : Math.max(top, intake.maxY + 0.01);
    }

    /** Keeps the chunk where the crown lies, or rests on a pedestal, loaded, moving the ticket with it. */
    public static void keepLoaded(ServerLevel level, ChunkPos chunk) {
        CrownWorldData world = CrownWorldData.get(level.getServer());
        String dim = level.dimension().location().toString();
        crownLastSeen = now(level.getServer());
        if (dim.equals(world.crownChunkDim()) && chunk.toLong() == world.crownChunk()) return;
        releaseChunk(level.getServer());
        CHUNKS.forceChunk(level, TICKET_OWNER, chunk.x, chunk.z, true, true);
        world.setCrownChunk(dim, chunk.toLong());
    }

    public static void releaseChunk(MinecraftServer server) {
        CrownWorldData world = CrownWorldData.get(server);
        if (world.crownChunkDim() == null) return;
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(world.crownChunkDim())));
        ChunkPos chunk = new ChunkPos(world.crownChunk());
        if (level != null) CHUNKS.forceChunk(level, TICKET_OWNER, chunk.x, chunk.z, false, true);
        world.clearCrownChunk();
    }

    /** Lets go of the loaded chunk once the crown is no longer lying in it. */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long now = now(server);
        if (now % 20 != 0) return;
        if (crownLastSeen < 0) crownLastSeen = now; // just started: give the crown's chunk time to tick
        if (now - crownLastSeen > CHUNK_RELEASE_TICKS) releaseChunk(server);
    }

    /** The crown lying in the world, if it was seen there in the last couple of seconds. */
    public static @Nullable Dropped dropped(MinecraftServer server) {
        return lastDropped != null && now(server) - lastDroppedTick <= 40 ? lastDropped : null;
    }

    /** Throwing the crown down gives up the time held with it. */
    @SubscribeEvent
    public static void onToss(net.neoforged.neoforge.event.entity.item.ItemTossEvent event) {
        if (!active() || !(event.getPlayer() instanceof ServerPlayer player) || !isWorldCrown(player.getServer(), event.getEntity().getItem())) return;
        CrownWorldData.get(player.getServer()).resetHold();
        announce(player.getServer(), "message.hypercrown.crown.tossed", player.getDisplayName());
    }

    /** For game tests: the item entity holding the hanging crown, if there is one. */
    public static @Nullable ItemEntity hangingCrown(MinecraftServer server) {
        CrownWorldData world = CrownWorldData.get(server);
        if (world.hangingDim() == null) return null;
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(world.hangingDim())));
        return level != null && level.getEntity(world.hangingEntity()) instanceof ItemEntity item ? item : null;
    }
}
