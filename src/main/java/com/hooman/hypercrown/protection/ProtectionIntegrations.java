package com.hooman.hypercrown.protection;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.event.GemProtectionCheckEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Hypercrown's optional claim-mod integrations. Each is an answer to {@link GemProtectionCheckEvent} that is only
 * loaded when its mod is installed; none is a dependency, and with neither installed this class does nothing.
 *
 * <p>An integration that throws (a claim mod whose API has changed) is switched off with one logged error instead of
 * breaking every gem. From then on that mod's claims are not respected, and the error says so.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class ProtectionIntegrations {
    private ProtectionIntegrations() {}

    /** One claim mod's answer: whether a chunk is protected from a user (null: nobody online to answer for the effect). */
    public interface Claims {
        boolean protects(@Nullable ServerPlayer user, ServerLevel level, ChunkPos chunk, GemProtectionCheckEvent.Action action);
    }

    private static final class Integration {
        private final String name;
        private final BooleanSupplier enabled;
        private final Claims claims;
        private boolean failed;

        private Integration(String name, BooleanSupplier enabled, Claims claims) {
            this.name = name;
            this.enabled = enabled;
            this.claims = claims;
        }
    }

    private static final List<Integration> LOADED = new ArrayList<>();

    /** Called once when the mod is constructed: loads the integration of each supported claim mod that is installed. */
    public static void init() {
        load("FTB Chunks", "ftbchunks", "com.hooman.hypercrown.protection.FtbChunksClaims", () -> HypercrownConfig.FTB_CHUNKS_INTEGRATION.get());
        load("Open Parties and Claims", "openpartiesandclaims", "com.hooman.hypercrown.protection.OpenPartiesAndClaims", () -> HypercrownConfig.OPAC_INTEGRATION.get());
    }

    private static void load(String name, String modId, String className, BooleanSupplier enabled) {
        if (!ModList.get().isLoaded(modId)) return;
        try {
            LOADED.add(new Integration(name, enabled, (Claims) Class.forName(className).getDeclaredConstructor().newInstance()));
            HypercrownMod.LOGGER.info("Hypercrown: {} found; its claims can protect land from gems, forged weapons and crown abilities.", name);
        } catch (ReflectiveOperationException | LinkageError e) {
            HypercrownMod.LOGGER.error("Hypercrown: {} is installed but its integration could not be loaded; its claims will NOT be respected.", name, e);
        }
    }

    /** The names of the integrations that are loaded, switched on in the config and working. */
    public static List<String> active() {
        return LOADED.stream().filter(i -> !i.failed && i.enabled.getAsBoolean()).map(i -> i.name).toList();
    }

    @SubscribeEvent
    public static void onCheck(GemProtectionCheckEvent event) {
        if (event.isCanceled()) return;
        for (Integration integration : LOADED) {
            if (integration.failed || !integration.enabled.getAsBoolean()) continue;
            try {
                for (ChunkPos chunk : event.chunks()) {
                    if (!integration.claims.protects(event.user(), event.level(), chunk, event.action())) continue;
                    event.setCanceled(true);
                    return;
                }
            } catch (RuntimeException | LinkageError e) {
                integration.failed = true;
                HypercrownMod.LOGGER.error("Hypercrown: the {} integration failed and has been switched off; its claims are no longer respected.", integration.name, e);
            }
        }
    }
}
