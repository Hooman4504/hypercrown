package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * Takes a player's weight away while a move holds them in the air. With none, the game doesn't take them for a flying
 * cheat either (a server throws out anyone who hangs in the air for four seconds, unless it allows flight).
 */
public final class Hover {
    private Hover() {}

    private static final ResourceLocation WEIGHTLESS = HypercrownMod.id("weightless");

    public static void hold(Player player) {
        AttributeInstance gravity = player.getAttribute(Attributes.GRAVITY);
        if (gravity != null) gravity.addOrUpdateTransientModifier(new AttributeModifier(WEIGHTLESS, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    public static void letGo(Player player) {
        AttributeInstance gravity = player.getAttribute(Attributes.GRAVITY);
        if (gravity != null) gravity.removeModifier(WEIGHTLESS);
    }
}
