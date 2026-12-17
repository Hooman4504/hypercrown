package com.hooman.hypercrown.forge;

import com.hooman.hypercrown.ability.CrownHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;

/**
 * Validates the equipped crown on the server before opening the forge menu. With weapon questlines on (the default) the
 * forge makes nothing: forged weapons are made at the Forging Altar, and the key says where it is.
 */
public final class CrownForgeHandler {
    private CrownForgeHandler() {}

    public static void open(ServerPlayer player) {
        if (com.hooman.hypercrown.quest.ForgingQuests.enabled()) {
            String altar = com.hooman.hypercrown.quest.ForgingQuests.altarSpot(player.server);
            player.displayClientMessage(altar == null ? Component.translatable("message.hypercrown.forge.retired_no_altar")
                    : Component.translatable("message.hypercrown.forge.retired", altar), true);
            return;
        }
        if (!CrownHelper.isCanonicalHypercrown(player)) return;
        player.openMenu(new SimpleMenuProvider((containerId, inventory, user) ->
                new CrownForgeMenu(containerId, inventory),
                Component.translatable("container.hypercrown.crown_forge")));
    }
}
