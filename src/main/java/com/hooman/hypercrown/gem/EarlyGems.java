package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

/**
 * {@code weakUntilNether}: early in a world, before anyone has gone into the Nether, gem ultimates hit with
 * {@code earlyUltimateScale} of their damage and nothing in this mod changes blocks. The first player to go in (not in
 * creative or spectator mode) wakes the gems for good, and the server is told.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class EarlyGems {
    private EarlyGems() {}

    /** Whether the gems are still held back. */
    public static boolean active(@Nullable MinecraftServer server) {
        return server != null && HypercrownConfig.WEAK_UNTIL_NETHER.get() && !CrownWorldData.get(server).netherOpened();
    }

    /** What a gem ultimate's damage is multiplied by right now. */
    public static double ultimateScale(@Nullable MinecraftServer server) {
        return active(server) ? HypercrownConfig.EARLY_ULTIMATE_SCALE.get() : 1.0;
    }

    /** The GameTest server starts with the gems awake, so tests see their full power unless they ask otherwise. */
    @SubscribeEvent
    public static void onServerStarted(net.neoforged.neoforge.event.server.ServerStartedEvent event) {
        if (net.neoforged.neoforge.gametest.GameTestHooks.isGametestServer()) CrownWorldData.get(event.getServer()).setNetherOpened(true);
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getTo() != Level.NETHER || !(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;
        open(player.server, player);
    }

    /** Wakes the gems, as the first trip into the Nether does. Public for tests. */
    public static void open(MinecraftServer server, @Nullable ServerPlayer by) {
        CrownWorldData data = CrownWorldData.get(server);
        if (data.netherOpened()) return;
        boolean wasHeld = active(server);
        data.setNetherOpened(true);
        if (wasHeld) server.getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.gems_wake",
                by == null ? Component.literal("Someone") : by.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE), false);
    }
}
