package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.minecraft.world.entity.Entity;

/**
 * Server rules shared by all gems: Time Stop stasis (frozen entities are invulnerable and cannot act), channel
 * interruption by damage, and the Branded healing reduction.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class GemRuleEvents {
    private GemRuleEvents() {}

    /** Frozen targets are out of time: no damage reaches them (except /kill and the void). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (GemEffects.isFrozen(event.getEntity()) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
            com.hooman.hypercrown.weapon.DeferredStrikes.onFrozenHit(event); // the Last Hour's blows land when time resumes
        }
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getNewDamage() > 0)
            GemActivationHandler.onDamaged(player, event.getNewDamage());
    }

    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (event.getEntity().hasEffect(ModRegistries.BRANDED)) event.setAmount(event.getAmount() * 0.5f);
    }

    // A frozen player keeps their camera but cannot attack, use, place, break or teleport until the freeze ends.

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(AttackEntityEvent event) { blockIfFrozen(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) { blockIfFrozen(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) { blockIfFrozen(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHitBlock(PlayerInteractEvent.LeftClickBlock event) { blockIfFrozen(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteractEntity(PlayerInteractEvent.EntityInteract event) { blockIfFrozen(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteractEntitySpecific(PlayerInteractEvent.EntityInteractSpecific event) { blockIfFrozen(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onStartUsing(LivingEntityUseItemEvent.Start event) { blockIfFrozen(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreak(BlockEvent.BreakEvent event) { blockIfFrozen(event.getPlayer(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() != null) blockIfFrozen(event.getEntity(), event);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPearl(EntityTeleportEvent.EnderPearl event) { blockIfFrozen(event.getPlayer(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChorus(EntityTeleportEvent.ChorusFruit event) { blockIfFrozen(event.getEntityLiving(), event); }

    private static void blockIfFrozen(Entity entity, ICancellableEvent event) {
        if (entity != null && !entity.level().isClientSide() && GemEffects.isFrozen(entity)) event.setCanceled(true);
    }
}
