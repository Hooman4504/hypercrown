package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.ShootingStar;
import com.hooman.hypercrown.network.StarThrustPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Shooting Star's throttle: while this game's player is a shooting star, the sprint key held drives them faster. It is
 * read here each tick for the client's own flight, and the server is told whenever it changes, for its own.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class StarClient {
    private StarClient() {}

    private static boolean sent;

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        boolean held = mc.player != null && mc.screen == null && ShootingStar.active(mc.player) && mc.options.keySprint.isDown();
        ShootingStar.localThrust = held;
        if (held != sent && mc.getConnection() != null) {
            sent = held;
            PacketDistributor.sendToServer(new StarThrustPayload(held));
        }
        if (mc.player == null) sent = false;
    }
}
