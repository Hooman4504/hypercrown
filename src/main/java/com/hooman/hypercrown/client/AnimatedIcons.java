package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Keeps Hypercrown's animated item icons moving under Sodium. With its "animate only visible textures" option (on by
 * default), Sodium only steps the animations of textures it has seen drawn, and it watches blocks, particles and GUI
 * sprites but not item models, so an animated item icon would sit on its first frame. Each tick, before the textures
 * are stepped, this tells Sodium (through its public API, found by name, so Sodium stays optional) that they are in use.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class AnimatedIcons {
    /** The item textures that are animated (each has a .png.mcmeta). */
    private static final List<ResourceLocation> ANIMATED = List.of(HypercrownMod.id("item/chaos_dice"));

    private static boolean looked;
    private static Object sodium;
    private static Method markActive;

    private AnimatedIcons() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Pre event) {
        if (!looked) {
            looked = true;
            if (ModList.get().isLoaded("sodium")) {
                try {
                    Class<?> api = Class.forName("net.caffeinemc.mods.sodium.api.texture.SpriteUtil");
                    sodium = api.getField("INSTANCE").get(null);
                    markActive = api.getMethod("markSpriteActive", TextureAtlasSprite.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    HypercrownMod.LOGGER.warn("Sodium is installed but its sprite API was not found; animated item icons may not move", e);
                }
            }
        }
        if (markActive == null) return;
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        try {
            for (ResourceLocation id : ANIMATED) markActive.invoke(sodium, atlas.apply(id));
        } catch (ReflectiveOperationException e) {
            HypercrownMod.LOGGER.warn("Could not mark animated item icons active for Sodium", e);
            markActive = null;
        }
    }
}
