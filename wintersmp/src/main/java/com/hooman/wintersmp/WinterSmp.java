package com.hooman.wintersmp;

import com.hooman.wintersmp.network.WinterNetwork;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

/**
 * Winter SMP: the server's own mod, beside Hypercrown. Two teams filled by a live auction, a team chat and a shared
 * stash, a combat timer that locks Elytra and keeps a record of who leaves mid-fight, a cooldown on the spear's lunge,
 * and the season's schedule for the Nether and the End. Game-bus handlers register themselves.
 */
@Mod(WinterSmp.MODID)
public final class WinterSmp {
    public static final String MODID = "wintersmp";
    public static final Logger LOGGER = LogUtils.getLogger();

    public WinterSmp(IEventBus modBus, ModContainer container) {
        WinterRegistries.register(modBus);
        com.hooman.wintersmp.honored.AltarRuin.protect();
        com.hooman.hypercrown.event.CrownContest.excludeRole(com.hooman.wintersmp.honored.Honored::excluded);
        modBus.addListener(WinterNetwork::register);
        modBus.addListener(com.hooman.wintersmp.fairplay.FairPlay::onConfigurationTasks);
        container.registerConfig(ModConfig.Type.SERVER, WinterConfig.SPEC);
        com.hooman.hypercrown.event.Trackables.addSource(WinterTracker::cards);
        com.hooman.hypercrown.quest.AltarRites.register(new com.hooman.wintersmp.mace.FinalVerdictRite());
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
