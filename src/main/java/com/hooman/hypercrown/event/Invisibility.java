package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.EffectParticleModificationEvent;

/**
 * Being invisible hides you properly. Vanilla still sends an invisible creature's potion effects to everyone, and their
 * swirls still rise from it (about a quarter as often), which gives away where it stands: here none are sent while it is
 * invisible, so no one sees any, with or without the mod. When the invisibility ends the swirls come back, since its
 * end changes the effects and they are sent again. The nametag is hidden on the client ({@code client.InvisibleNames}).
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class Invisibility {
    private Invisibility() {}

    /** Vanilla sets the invisible flag from the effects just before it lists their particles, so this sees it current. */
    @SubscribeEvent
    public static void onEffectParticles(EffectParticleModificationEvent event) {
        if (event.getEntity().isInvisible()) event.setVisible(false);
    }

    /**
     * Whether a viewer sees an invisible player's nametag: only a spectator does. Teammates who see each other while
     * invisible (vanilla's default for teams) still see the player, faintly, but not the name over them.
     */
    public static boolean nameHidden(Entity entity, Player viewer) {
        return entity instanceof Player && entity != viewer && entity.isInvisible() && !viewer.isSpectator();
    }
}
