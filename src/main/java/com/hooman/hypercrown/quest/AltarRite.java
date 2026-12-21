package com.hooman.hypercrown.quest;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A ritual another mod adds to the Forging Altar (Winter SMP: The Final Verdict). Its parts are dropped on the platform
 * like a weapon's; once one player has dropped all of them, the ritual runs as a forging does (a minute, the forger
 * within reach, failing gives everything back), and at its end the rite says what is made and what is handed back.
 * Registered on both sides with {@link AltarRites#register}, so the client can show what is being made.
 */
public interface AltarRite {
    /** Saved with a ritual under way; unique. */
    String id();

    /** What is being made, for the messages and the bar. */
    Component name();

    /** What the altar shows over itself after the strike. */
    ItemStack preview();

    /** Whether this item is one of the rite's parts. */
    boolean part(ItemStack stack);

    /** From what one player dropped (its parts only), one item entity per part, or null while any part is missing. */
    @Nullable List<ItemEntity> gather(List<ItemEntity> dropped);

    /** The parts not among what was dropped, by name. */
    List<Component> missing(List<ItemEntity> dropped);

    /** Why this player can't perform it now (it's been made, say), or null if they can. */
    @Nullable Component refuse(ServerPlayer player);

    /**
     * The minute is up: what the ritual makes, from the parts it took ({@code offered}). Anything put in {@code back}
     * is handed to the forger with it (a part the ritual only needs, not uses up).
     */
    ItemStack finish(ServerPlayer player, List<ItemStack> offered, List<ItemStack> back);
}
