package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.item.weapon.DiamondbackItem;
import com.hooman.hypercrown.item.weapon.EventHorizonItem;
import com.hooman.hypercrown.item.weapon.HelioscopeItem;
import com.hooman.hypercrown.network.GunShotPayload;
import com.hooman.hypercrown.network.HitMarkerPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * The server's half of how the guns handle: it says when one goes off (for recoil, the muzzle flash and the reload) and
 * when a shot lands (for the hit marker). Everything else about the feel is the client's ({@code client.gun.GunView}).
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class GunHandling {
    public static final int DIAMONDBACK = 0, EVENT_HORIZON = 1, HELIOSCOPE = 2;
    /** The reload plays over the end of the cooldown, at most this long, so a long cooldown isn't one slow, lowered gun. */
    public static final int RELOAD_TICKS_DIAMONDBACK = 22, RELOAD_TICKS_HORIZON = 32;

    private GunHandling() {}

    /** Which gun this is, or -1. */
    public static int gun(ItemStack stack) {
        if (stack.getItem() instanceof DiamondbackItem) return DIAMONDBACK;
        if (stack.getItem() instanceof EventHorizonItem) return EVENT_HORIZON;
        if (stack.getItem() instanceof HelioscopeItem) return HELIOSCOPE;
        return -1;
    }

    /**
     * How far through the reload a gun is, from 0 to 1, with {@code remaining} of a {@code total}-tick cooldown left; 0
     * while it waits for the reload to begin. The reload is the last {@code window} ticks (or all of a shorter cooldown).
     */
    public static float reloadPhase(float remaining, int total, int window) {
        if (total <= 0 || remaining <= 0) return 0;
        float length = Math.min(total, window);
        return remaining > length ? 0 : 1 - remaining / length;
    }

    /** Durability changes as a gun fires; only a new item (or slot) is drawn again, so the gun never dips after a shot. */
    public static boolean reequips(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }

    public static void shot(ServerPlayer player, int gun, int power, int cooldown) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new GunShotPayload(player.getId(), gun, power, cooldown));
    }

    /** The player a hit on {@code target} counts for, if they are holding a gun; null otherwise. */
    public static @Nullable Player shooter(DamageSource source, LivingEntity target) {
        if (!(source.getEntity() instanceof Player player) || player == target || player instanceof FakePlayer) return null;
        return gun(player.getMainHandItem()) >= 0 ? player : null;
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0) return;
        if (!(shooter(event.getSource(), event.getEntity()) instanceof ServerPlayer player) || !player.connection.hasChannel(HitMarkerPayload.TYPE)) return;
        PacketDistributor.sendToPlayer(player, new HitMarkerPayload(event.getEntity().isDeadOrDying()));
    }
}
