package com.hooman.hypercrown.client;

import com.hooman.hypercrown.network.TrackerPayload;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

/**
 * What the client last heard from the Tracker Tablet: the cards, for the tablet's screen and for the radar drawn on a
 * tablet held in the offhand (updated each second while it is there).
 */
public final class TrackerClient {
    private TrackerClient() {}

    private static @Nullable TrackerPayload latest;

    public static void receive(TrackerPayload payload) {
        latest = payload;
        if (payload.open()) TrackerTabletScreen.open(payload);
        else if (Minecraft.getInstance().screen instanceof TrackerTabletScreen screen) screen.update(payload);
    }

    public static @Nullable TrackerPayload latest() { return latest; }
}
