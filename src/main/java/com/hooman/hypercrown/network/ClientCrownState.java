package com.hooman.hypercrown.network;

import com.hooman.hypercrown.ability.Ability;

import java.util.List;
import java.util.UUID;

/** Plain client-side cache. Has no client-only imports, so it is safe to load on a dedicated server. */
public final class ClientCrownState {
    private static final int[] REMAINING = new int[Ability.values().length];

    private static UUID localPlayer;
    private static boolean canonicalHypercrown;

    public static void update(List<Integer> list, boolean canonical, UUID player) {
        canonicalHypercrown = canonical;
        localPlayer = player;
        for (int i = 0; i < REMAINING.length && i < list.size(); i++) REMAINING[i] = list.get(i);
        for (int i = 0; i < HOOK_THROWS.length; i++) HOOK_THROWS[i] = REMAINING.length + i < list.size() ? list.get(REMAINING.length + i) : 0;
    }

    /** Zero Hook's two throws: each's own ticks left. */
    private static final int[] HOOK_THROWS = new int[2];

    /** How many of Zero Hook's throws are ready. */
    public static int hookThrows() {
        int ready = 0;
        for (int left : HOOK_THROWS) if (left <= 0) ready++;
        return ready;
    }

    /** Smooth local countdown between syncs. */
    public static void tick() {
        for (int i = 0; i < REMAINING.length; i++) if (REMAINING[i] > 0) REMAINING[i]--;
        for (int i = 0; i < HOOK_THROWS.length; i++) if (HOOK_THROWS[i] > 0) HOOK_THROWS[i]--;
    }

    /**
     * Client-side mirror of the server's canonical-crown check for the local player. Other players
     * return true: the client has no record for them and only uses their state cosmetically.
     */
    public static boolean hypercrownAllowed(UUID player) {
        return !player.equals(localPlayer) || canonicalHypercrown;
    }

    public static int remaining(Ability a) { return REMAINING[a.ordinal()]; }

    /** What Shadow Summon's shadows hold for this player, next out first (from {@link ShadowsPayload}). */
    private static List<net.minecraft.network.chat.Component> shadows = List.of();

    public static void shadows(List<net.minecraft.network.chat.Component> names) { shadows = List.copyOf(names); }

    public static List<net.minecraft.network.chat.Component> shadows() { return shadows; }

    public static boolean anyCoolingDown() {
        for (Ability a : Ability.ACTIVES) if (REMAINING[a.ordinal()] > 0) return true;
        return false;
    }
}
