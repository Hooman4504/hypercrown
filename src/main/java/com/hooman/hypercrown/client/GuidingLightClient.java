package com.hooman.hypercrown.client;

import com.hooman.hypercrown.ability.GuidingLight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/**
 * Guiding Light on its wearer's own client ({@link GuidingLight}): picks the creature a swing would miss but should hit,
 * and the one the ring of light marks, which are the same.
 */
@EventBusSubscriber(modid = com.hooman.hypercrown.HypercrownMod.MODID, value = Dist.CLIENT)
public final class GuidingLightClient {
    private GuidingLightClient() {}

    /** Leaving a world ends it here too (the server ends it on logout, but can't say so any more). */
    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        GuidingLight.localUntil = -1;
        forcedMark = null;
    }

    /** For the screenshots: the light marks this creature whatever is picked. */
    public static @Nullable LivingEntity forcedMark;

    /**
     * The attack key was pressed: if this player is guided and the crosshair is on no creature, attack the one the light
     * picks instead (as an ordinary attack, with the arm swung). Returns whether it did.
     */
    public static boolean guide(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.gameMode == null || mc.hitResult == null || mc.hitResult.getType() == HitResult.Type.ENTITY) return false;
        if (p.isSpectator() || p.isHandsBusy() || !GuidingLight.active(p)) return false;
        LivingEntity target = GuidingLight.target(p);
        if (target == null) return false;
        mc.gameMode.attack(p, target);
        p.swing(InteractionHand.MAIN_HAND);
        return true;
    }

    /** The creature this player's next swing would hit while they are guided (what the crosshair is on comes first), or null. */
    public static @Nullable LivingEntity mark() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || !GuidingLight.active(p)) return null;
        if (forcedMark != null) return forcedMark.isAlive() ? forcedMark : null;
        if (mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit && hit.getEntity() instanceof LivingEntity aimed) return aimed;
        return GuidingLight.target(p);
    }
}
