package com.hooman.wintersmp.honored;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** The server and spectators share this timeline, in 20 Hz ticks. No client can trigger a transition. */
public final class Manifestation {
    private Manifestation() {}

    public static final int GATHER = 5 * 60 * 20;
    public static final int LIFT = GATHER + 560;
    public static final int WHITE = GATHER + 320;
    public static final int RED = LIFT;
    public static final int TRIGGER = GATHER + 940;
    public static final int END = GATHER + 1000;
    public static final int CLEAR = -1;

    public static Component awakening() {
        return Component.translatable("divine.wintersmp.awake").withColor(0x609eff).withStyle(ChatFormatting.BOLD);
    }

    // Offsets for the original dialogue. The last two sentences are the trigger.
    private static final int[] LINES = {0, 44, 76, 120, 164, 232, 265, 344, 392, 437, 470,
            498, 560, 610, 649, 689, 729, 786, 828, 870, TRIGGER - GATHER, 964};
    public static int line(int tick) {
        for (int i = LINES.length - 1; i >= 0; i--) if (tick >= GATHER + LINES[i]) return i;
        return -1;
    }
    public static int elapsed(int tick, int line) { return tick - GATHER - LINES[line]; }
    public static int duration(int line) {
        return (line + 1 < LINES.length ? LINES[line + 1] : END - GATHER) - LINES[line];
    }
    public static int form(int tick) {
        return tick >= END ? 3 : tick >= RED ? 2 : tick >= WHITE ? 1 : 0;
    }
    /** Only the gem pulses through the future forms, at a slow cadence. */
    public static int surface(int tick) {
        if (tick < GATHER || tick >= WHITE) return form(tick);
        return switch (((tick - GATHER) / 20) % 4) {
            case 1 -> 1;
            case 2 -> 3;
            case 3 -> 2;
            default -> 0;
        };
    }
}
