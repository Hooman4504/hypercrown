package com.hooman.hypercrown.compat;

import net.minecraft.world.entity.player.Player;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * The Winter SMP mod, when it is installed alongside: it locks elytras for players in combat (its {@code Combat.inCombat}
 * stops a glide from starting and closes one already open). Read by reflection, so neither mod needs the other.
 */
public final class WinterSmpCompat {
    private WinterSmpCompat() {}

    private static final MethodHandle IN_COMBAT = find();

    private static MethodHandle find() {
        try {
            Class<?> combat = Class.forName("com.hooman.wintersmp.combat.Combat");
            return MethodHandles.publicLookup().findStatic(combat, "inCombat", MethodType.methodType(boolean.class, Player.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            return null; // not installed (or changed): nothing is locked
        }
    }

    /** Whether Winter SMP won't let this player glide right now. */
    public static boolean glideLocked(Player player) {
        if (IN_COMBAT == null) return false;
        try {
            return (boolean) IN_COMBAT.invoke(player);
        } catch (Throwable e) {
            return false;
        }
    }
}
