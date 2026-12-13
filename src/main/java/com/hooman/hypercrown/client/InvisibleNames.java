package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.event.Invisibility;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;

/**
 * An invisible player's nametag never shows, not even to teammates (vanilla shows it to a team that sees its invisible
 * members); spectators still see it. Mobs and armor stands keep vanilla's rules, so floating text made from invisible
 * named armor stands still shows. See {@link Invisibility}.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class InvisibleNames {
    private InvisibleNames() {}

    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        var viewer = Minecraft.getInstance().player;
        if (viewer != null && Invisibility.nameHidden(event.getEntity(), viewer)) event.setCanRender(TriState.FALSE);
    }
}
