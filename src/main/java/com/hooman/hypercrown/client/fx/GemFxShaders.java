package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.HypercrownMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Loads the gem effect core shaders (client only). A shader that fails to compile or load is logged once and left
 * null; {@link GemFxRenderer} then simply draws nothing for that family. Gameplay never depends on this class, and
 * there is deliberately no particle fallback.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GemFxShaders {
    static volatile ShaderInstance band, arc, disc, smoke, rift;
    private static volatile boolean failed;

    private GemFxShaders() {}

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        failed = false;
        band = load(event, "gem_band", s -> band = s);
        arc = load(event, "gem_arc", s -> arc = s);
        disc = load(event, "gem_disc", s -> disc = s);
        smoke = load(event, "gem_smoke", s -> smoke = s);
        rift = load(event, "gem_rift", s -> rift = s);
        GemFxPost.invalidate(); // resources reloaded: rebuild the post chain lazily
    }

    private static ShaderInstance load(RegisterShadersEvent event, String name,
                                       java.util.function.Consumer<ShaderInstance> onLoaded) {
        try {
            ShaderInstance shader = new ShaderInstance(event.getResourceProvider(), HypercrownMod.id(name),
                    DefaultVertexFormat.POSITION_TEX_COLOR);
            event.registerShader(shader, onLoaded);
            return shader;
        } catch (Exception e) {
            failed = true;
            HypercrownMod.LOGGER.warn("Hypercrown gem shader '{}' failed to load; gem visuals of this family are disabled. {}",
                    name, e.toString());
            return null;
        }
    }

    /** True when every gem effect shader is loaded. */
    public static boolean ready() {
        return !failed && band != null && arc != null && disc != null && smoke != null && rift != null;
    }

    /** Settings screen in the Mods list, so players can lower flashes and camera shake. */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ModList.get().getModContainerById(HypercrownMod.MODID).ifPresent(container ->
                container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new)));
    }
}
