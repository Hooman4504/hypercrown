package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownClientConfig;
import com.hooman.hypercrown.item.CatastropheGemItem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Draws active gem effects as world-space shader geometry right after particles (so they sit in the particles
 * target and compose with Fabulous graphics), then feeds any screen accents to {@link GemFxPost}. A rendering error
 * disables gem visuals for the session with a single log line; it never touches gameplay and never falls back to
 * particles.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class GemFxRenderer {
    private static final double AURA_RANGE = 48;
    private static boolean disabledByError;

    private GemFxRenderer() {}

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            GemFxPost.render(event.getPartialTick().getGameTimeDeltaTicks());
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        GemFxPainters.Accents accents = new GemFxPainters.Accents();
        GemFxPost.accents(accents);
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || disabledByError || !GemFxShaders.ready()
                || !HypercrownClientConfig.get(HypercrownClientConfig.SHADER_EFFECTS, true)) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long now = level.getGameTime();
        Camera camera = event.getCamera();
        float detail = switch (HypercrownClientConfig.quality()) {
            case LOW -> 0.45f;
            case MEDIUM -> 0.7f;
            case HIGH -> 1.0f;
        };
        float brightness = (float) HypercrownClientConfig.get(HypercrownClientConfig.EFFECT_BRIGHTNESS, 1.0);
        float flash = (float) HypercrownClientConfig.get(HypercrownClientConfig.FLASH_INTENSITY, 1.0);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        FxDraw draw = new FxDraw(buffers, camera, detail, brightness, flash, now + partial);
        Vec3 eye = camera.getPosition();
        try {
            for (FxEffect effect : GemFxClient.effects()) {
                Vec3 pos = effect.position(now, partial);
                double reach = Math.max(effect.radius, effect.aux.length()) + 220;
                if (pos.distanceToSqr(eye) > reach * reach) continue;
                GemFxPainters.paint(draw, effect, now, partial, accents);
            }
            heldGemAuras(draw, level, camera, partial);
            // Smoke first so additive glow reads on top of it.
            buffers.endBatch(GemFxRenderTypes.SMOKE);
            buffers.endBatch(GemFxRenderTypes.DISC);
            buffers.endBatch(GemFxRenderTypes.BAND);
            buffers.endBatch(GemFxRenderTypes.ARC);
        } catch (RuntimeException e) {
            disabledByError = true;
            HypercrownMod.LOGGER.error("Hypercrown gem visuals failed and are disabled for this session; gameplay is unaffected.", e);
            try { buffers.endBatch(); } catch (RuntimeException ignored) { }
        }
        GemFxPost.accents(accents);
    }

    private static void heldGemAuras(FxDraw draw, ClientLevel level, Camera camera, float partial) {
        Vec3 eye = camera.getPosition();
        for (Player player : level.players()) {
            if (player.position().distanceToSqr(eye) > AURA_RANGE * AURA_RANGE) continue;
            if (player == camera.getEntity() && !camera.isDetached()) continue; // not in your own first-person view
            ItemStack main = player.getMainHandItem();
            ItemStack stack = main.getItem() instanceof CatastropheGemItem ? main : player.getOffhandItem();
            if (!(stack.getItem() instanceof CatastropheGemItem gem)) continue;
            float body = (float) Math.toRadians(player.yBodyRotO + (player.yBodyRot - player.yBodyRotO) * partial);
            Vec3 base = player.getPosition(partial).add(0, player.getBbHeight() * 0.45, 0);
            Vec3 hand = base.add(-Math.cos(body) * 0.4, 0, -Math.sin(body) * 0.4).add(-Math.sin(body) * 0.25, 0, Math.cos(body) * 0.25);
            GemFxPainters.heldAura(draw, hand, gem.gem(), gem.isEnhanced(), draw.time);
        }
    }
}
