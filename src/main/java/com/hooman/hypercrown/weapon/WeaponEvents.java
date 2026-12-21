package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.event.WeaponProcRules;
import com.hooman.hypercrown.item.weapon.GaleDancerItem;
import com.hooman.hypercrown.item.weapon.LastHourItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Hooks the forged weapons need from the world around them. */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class WeaponEvents {
    private WeaponEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Diamondback.tick(player);
        FrostPowers.tick(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Diamondback.forget(event.getEntity().getUUID());
        FrostPowers.forget(event.getEntity().getUUID());
        SolarRay.forget(event.getEntity().getUUID());
        HelioFlare.forget(event.getEntity().getUUID());
    }

    /** The Last Hour's blows are owed a second time. */
    @SubscribeEvent
    public static void onHit(LivingDamageEvent.Post event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player && player.level() instanceof ServerLevel level
                && player.getMainHandItem().getItem() instanceof LastHourItem && WeaponProcRules.qualifies(event, player))
            DeferredStrikes.bank(level, player, event.getEntity(), event.getNewDamage());
    }

    /** A fan in hand takes most of the sting out of a landing. */
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof Player player && player.getMainHandItem().getItem() instanceof GaleDancerItem)
            event.setDamageMultiplier(event.getDamageMultiplier() * WeaponTuning.FAN_FALL_SCALE);
    }
}
