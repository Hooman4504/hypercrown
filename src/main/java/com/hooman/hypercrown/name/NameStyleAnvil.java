package com.hooman.hypercrown.name;

import com.hooman.hypercrown.HypercrownMod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;

/** The anvil gives names their neon style: see {@link NameStyle#anvil}. One of the material is used. */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class NameStyleAnvil {
    private NameStyleAnvil() {}

    @SubscribeEvent
    public static void onAnvil(AnvilUpdateEvent event) {
        NameStyle.AnvilResult result = NameStyle.anvil(event.getLeft(), event.getRight(), event.getName());
        if (result == null) return;
        event.setOutput(result.output());
        event.setCost(result.cost());
        event.setMaterialCost(1);
    }
}
