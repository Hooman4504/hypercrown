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
    static volatile ShaderInstance band, arc, disc, smoke, rift, ice, aura, auraGui, ghost, intro;
    private static volatile boolean failed;

    private GemFxShaders() {}

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        failed = false;
        band = load(event, "gem_band", s -> band = s, true);
        arc = load(event, "gem_arc", s -> arc = s, true);
        disc = load(event, "gem_disc", s -> disc = s, true);
        smoke = load(event, "gem_smoke", s -> smoke = s, true);
        rift = load(event, "gem_rift", s -> rift = s, true);
        aura = load(event, "gem_aura", s -> aura = s, false);
        ice = load(event, "gem_ice", s -> ice = s, false, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        ghost = load(event, "gem_ghost", s -> ghost = s, false);
        auraGui = load(event, "gem_aura_gui", s -> auraGui = s, false);
        intro = load(event, "gem_intro", s -> intro = s, false);
        GemFxPost.invalidate(); // resources reloaded: rebuild the post chain lazily
    }

    /** {@code essential}: whether every gem effect needs it (an aura's shader failing leaves only auras without light). */
    private static ShaderInstance load(RegisterShadersEvent event, String name,
                                       java.util.function.Consumer<ShaderInstance> onLoaded, boolean essential) {
        return load(event, name, onLoaded, essential, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    private static ShaderInstance load(RegisterShadersEvent event, String name, java.util.function.Consumer<ShaderInstance> onLoaded,
                                       boolean essential, com.mojang.blaze3d.vertex.VertexFormat format) {
        try {
            ShaderInstance shader = new ShaderInstance(event.getResourceProvider(), HypercrownMod.id(name), format);
            event.registerShader(shader, onLoaded);
            return shader;
        } catch (Exception e) {
            if (essential) failed = true;
            HypercrownMod.LOGGER.warn("Hypercrown gem shader '{}' failed to load; gem visuals of this family are disabled. {}",
                    name, e.toString());
            return null;
        }
    }

    /** True when every gem effect shader is loaded. */
    public static boolean ready() {
        return !failed && band != null && arc != null && disc != null && smoke != null && rift != null;
    }

    /** True when the ice shader is loaded (without it, ice is simply not drawn). */
    static boolean iceReady() {
        return ice != null;
    }

    /** True when the gem aura shader is loaded (auras then draw their light with it; their boxes need no shader). */
    static boolean auraReady() {
        return aura != null;
    }

    /** True when the aura shader for screens is loaded (the crown's blades, on a player drawn in a menu). */
    static boolean auraGuiReady() {
        return auraGui != null;
    }

    /** True when the shader of the crown's title sequence is loaded (without it, the sequence is drawn plainer). */
    public static boolean introReady() {
        return intro != null;
    }

    /** True when the afterimage shader is loaded. */
    static boolean ghostReady() {
        return ghost != null;
    }

    /** Settings screen in the Mods list, so players can lower flashes and camera shake. */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ModList.get().getModContainerById(HypercrownMod.MODID).ifPresent(container ->
                container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new)));
    }
}
