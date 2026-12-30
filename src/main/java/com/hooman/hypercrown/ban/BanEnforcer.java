package com.hooman.hypercrown.ban;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What a ban means: the banned thing can't be used at all. Not used from the hand (eaten, drunk, thrown, fired, placed,
 * used on a block or a creature), not swung at anything, not mined with, not worn (it comes off at once), not a totem
 * that saves its holder; a banned block can't be used where it stands; a banned boat, minecart or end crystal can't be
 * ridden, used, hit or shot. Gems' powers, the crown's moves and passives and forged weapons' powers check here too
 * ({@link #ban}, {@link #gem}). It can still be crafted, carried, stored, dropped and traded, so nothing is lost.
 *
 * <p>A crafting ban is the other kind: the thing can be used as ever, but not crafted. Its result can't be taken from a
 * crafting grid or made by a smithing upgrade ({@link #mayCraft}, from the mixins on those).
 *
 * <p>Checks run on both sides (the client has the server's list) so nothing flickers; only the server tells the
 * player, on the action bar, at most once a second.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class BanEnforcer {
    private BanEnforcer() {}

    private static final Map<UUID, Long> LAST_TOLD = new HashMap<>();

    /** Players in creative mode (with exemptCreative) and spectators aren't held to bans. */
    public static boolean exempt(Player player) {
        if (player.isSpectator()) return true;
        return player.isCreative() && (!HypercrownConfig.SPEC.isLoaded() || HypercrownConfig.BAN_EXEMPT_CREATIVE.get());
    }

    /** The ban on this stack for this player, or null if they may use it. */
    public static @Nullable Ban ban(Player player, ItemStack stack) {
        if (stack.isEmpty() || exempt(player)) return null;
        BanBook book = BanBook.of(player.level());
        return book.isEmpty() ? null : book.find(stack);
    }

    /** The ban on a catastrophe gem's power for this player, or null. */
    public static @Nullable Ban gem(Player player, @Nullable CatastropheGem gem) {
        if (gem == null || exempt(player)) return null;
        BanBook book = BanBook.of(player.level());
        return book.isEmpty() ? null : book.gem(gem);
    }

    private static @Nullable Ban block(Player player, BlockState state) {
        if (exempt(player)) return null;
        BanBook book = BanBook.of(player.level());
        return book.isEmpty() ? null : book.find(state);
    }

    /** A boat, minecart, end crystal or the like (not a creature) is banned if the item it comes from is. */
    private static @Nullable Ban entity(Player player, Entity entity) {
        if (entity instanceof LivingEntity || exempt(player)) return null;
        BanBook book = BanBook.of(player.level());
        if (book.isEmpty()) return null;
        ItemStack from = entity.getPickResult();
        return from == null ? null : book.find(from);
    }

    /** The crafting ban on this stack for this player (it can be used, but not crafted), or null. */
    public static @Nullable Ban craftBan(Player player, ItemStack stack) {
        if (stack.isEmpty() || exempt(player)) return null;
        BanBook book = BanBook.of(player.level());
        return book.isEmpty() ? null : book.craftBan(stack);
    }

    /**
     * Whether this player may take this stack from a crafting result (a crafting grid's, or a smithing upgrade's): not
     * while it is banned from crafting, and they are told so. Asked on both sides; only the server tells.
     */
    public static boolean mayCraft(Player player, ItemStack result) {
        Ban ban = craftBan(player, result);
        if (ban == null) return true;
        tell(player, ban, result.getHoverName(), true);
        return false;
    }

    /** Tells the player (server side, once a second at most) that what they tried is banned. */
    public static void tell(Player player, Ban ban, Component what) {
        tell(player, ban, what, false);
    }

    /** As above; {@code crafting}: they tried to craft it, and it is banned from crafting. */
    private static void tell(Player player, Ban ban, Component what, boolean crafting) {
        if (!(player instanceof ServerPlayer sp)) return;
        long now = sp.getServer().getTickCount();
        Long last = LAST_TOLD.get(sp.getUUID());
        if (last != null && now - last < 20 && now >= last) return;
        LAST_TOLD.put(sp.getUUID(), now);
        String key = crafting ? "ban.hypercrown.blocked_craft" : "ban.hypercrown.blocked";
        Component line = ban.target().kind() != BanTarget.Kind.ITEM
                ? Component.translatable(key + ".group", what, ban.target().label(), BanText.remaining(ban, Bans.now()))
                : Component.translatable(key, what, BanText.remaining(ban, Bans.now()));
        sp.displayClientMessage(Component.literal("⛔ ").append(line).withStyle(ChatFormatting.RED), true);
        sp.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.5f, 0.6f);
    }

    /** {@link #ban}, telling the player if it is banned. */
    public static boolean refuse(Player player, ItemStack stack) {
        Ban ban = ban(player, stack);
        if (ban == null) return false;
        tell(player, ban, stack.getHoverName());
        return true;
    }

    // ------------------------------------------------------------------ hands

    @SubscribeEvent
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (!refuse(event.getEntity(), event.getItemStack())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
    }

    /**
     * A banned item can't be placed or used on a block, and doesn't go into one either (a pot, a campfire, a lectern, a
     * jukebox, a shelf): the block's own use with an item in hand is skipped too. The block's use with an empty hand
     * still happens, so a chest or a door still opens while holding something banned. A banned block can't be used.
     */
    @SubscribeEvent
    public static void onUseOnBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        boolean item = refuse(player, event.getItemStack());
        BlockState state = event.getLevel().getBlockState(event.getPos());
        Ban block = block(player, state);
        if (block != null && !item) tell(player, block, state.getBlock().getName());
        if (!item) {
            if (block != null) event.setUseBlock(TriState.FALSE);
            return;
        }
        // The item is banned: nothing of it is used. Only the block's empty-handed use is left (not while sneaking, as
        // in vanilla when something is held), and not for a banned block.
        event.setUseItem(TriState.FALSE);
        event.setUseBlock(TriState.FALSE);
        event.setCanceled(true);
        InteractionResult result = InteractionResult.FAIL;
        if (block == null && !player.isSecondaryUseActive()) {
            InteractionResult used = state.useWithoutItem(event.getLevel(), player, event.getHitVec());
            if (used.consumesAction()) result = used;
        }
        event.setCancellationResult(result);
    }

    @SubscribeEvent
    public static void onUseOnEntity(PlayerInteractEvent.EntityInteract event) {
        if (refusedOn(event.getEntity(), event.getItemStack(), event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onUseOnEntityAt(PlayerInteractEvent.EntityInteractSpecific event) {
        if (refusedOn(event.getEntity(), event.getItemStack(), event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    private static boolean refusedOn(Player player, ItemStack held, Entity target) {
        if (refuse(player, held)) return true;
        Ban ban = entity(player, target);
        if (ban == null) return false;
        tell(player, ban, target.getName());
        return true;
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (refuse(player, player.getMainHandItem())) {
            event.setCanceled(true);
            return;
        }
        Ban ban = entity(player, event.getTarget());
        if (ban != null) {
            tell(player, ban, event.getTarget().getName());
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onShot(ProjectileImpactEvent event) {
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit) || !(event.getProjectile() instanceof Projectile projectile)
                || !(projectile.getOwner() instanceof Player player)) return;
        Ban ban = entity(player, hit.getEntity());
        if (ban != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onMine(PlayerEvent.BreakSpeed event) {
        if (refuse(event.getEntity(), event.getEntity().getMainHandItem())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (refuse(event.getPlayer(), event.getPlayer().getMainHandItem())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Ban ban = block(player, event.getPlacedBlock());
        if (ban == null) return;
        tell(player, ban, event.getPlacedBlock().getBlock().getName());
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onStartUsing(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player && refuse(player, event.getItem())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onKeepUsing(LivingEntityUseItemEvent.Tick event) {
        if (event.getEntity() instanceof Player player && ban(player, event.getItem()) != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTotem(LivingUseTotemEvent event) {
        if (event.getEntity() instanceof Player player && ban(player, event.getTotem()) != null) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ worn

    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** Banned armor, elytra or crowns come off: into the inventory, or dropped at the player's feet if it is full. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0 || BanBook.server().isEmpty()) return;
        takeOffBanned(player);
    }

    /** Takes off whatever banned thing this player wears. Returns how many came off. */
    public static int takeOffBanned(ServerPlayer player) {
        int off = 0;
        for (EquipmentSlot slot : WORN) {
            ItemStack worn = player.getItemBySlot(slot);
            Ban ban = ban(player, worn);
            if (ban == null) continue;
            player.setItemSlot(slot, ItemStack.EMPTY);
            ItemStack moved = worn.copy();
            if (!player.getInventory().add(moved)) player.drop(moved, false);
            tellOff(player, ban, worn);
            off++;
        }
        return off;
    }

    private static void tellOff(ServerPlayer player, Ban ban, ItemStack worn) {
        player.displayClientMessage(Component.literal("⛔ ").append(Component.translatable("ban.hypercrown.taken_off", worn.getHoverName(),
                BanText.remaining(ban, Bans.now()))).withStyle(ChatFormatting.RED), false);
    }
}
