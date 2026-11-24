package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Shadowstalk;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;

/**
 * How being in the shadows (Shadowstalk) looks to the player in them: the screen's edges darkened and tinted violet,
 * the time left under the crosshair, and no "inside a block" overlay while they pass through walls. No one else sees
 * anything of them (see {@link Shadowstalk}).
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class ShadowstalkClient {
    private ShadowstalkClient() {}

    private static final ResourceLocation VIGNETTE = ResourceLocation.withDefaultNamespace("textures/misc/vignette.png");

    /** The HUD layer (registered above the camera overlays in ClientSetup). */
    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !Shadowstalk.localPhased || mc.options.hideGui) return;
        int w = g.guiWidth(), h = g.guiHeight();
        long left = Math.max(0, Shadowstalk.localEndsAt - player.level().getGameTime());
        // Darker toward the end, and breathing in the last ten seconds.
        float k = 0.75f + 0.25f * (1 - Mth.clamp(left / (float) Shadowstalk.localTotal, 0, 1));
        if (left < 200) k *= 0.85f + 0.15f * Mth.sin(player.tickCount * 0.5f);
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        // As vanilla's vignette: what is drawn darkens the screen by its colour, here more in green, so the edges go violet.
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShaderColor(0.62f * k, 0.9f * k, 0.5f * k, 1f);
        g.blit(VIGNETTE, 0, 0, -90, 0, 0, w, h, w, h);
        g.blit(VIGNETTE, 0, 0, -90, 0, 0, w, h, w, h);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        String time = Shadowstalk.clock(left);
        int color = left < 200 ? 0xE0FF9AD8 : 0xC8C9A7FF;
        g.drawString(mc.font, time, (w - mc.font.width(time)) / 2, h / 2 + 12, color, true);
    }

    /** Leaving a server forgets any stay in the shadows there (the message ending it may not have arrived). */
    @SubscribeEvent
    public static void onLoggingOut(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        Shadowstalk.localPhased = false;
        Shadowstalk.localEndsAt = -1;
    }

    /** Passing through a wall shows the world, not the inside of the block (as for a spectator). */
    @SubscribeEvent
    public static void onBlockOverlay(RenderBlockScreenEffectEvent event) {
        if (Shadowstalk.localPhased && event.getOverlayType() != RenderBlockScreenEffectEvent.OverlayType.WATER) event.setCanceled(true);
    }
}
