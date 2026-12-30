package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Whiteout on the eyes of those caught in it (this client's view, worked out each frame from the storms it has been told
 * of): how deep in a storm the camera is, and whether it is the wearer's (or their team's), who see through it.
 *
 * <ul>
 * <li>The world washed out nearly to white, its edges left, snow driving across the view ({@code gem_accent}'s whiteout,
 * {@link GemFxPost}).</li>
 * <li>White fog closing in to {@value #FOG_NEAR} blocks or so, the sky white ({@link #onFog}, {@link #onFogColor}).</li>
 * <li>Names over heads hidden past a few blocks ({@link #onNameTag}).</li>
 * <li>The howl of the wind, louder the deeper in ({@link Wind}).</li>
 * </ul>
 *
 * The wearer and their team get only a light haze and fog far off. None of it can be turned off in the settings: it is
 * the move, not decoration.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class WhiteoutClient {
    private WhiteoutClient() {}

    /** How far the fog lets those caught in it see, and the wearer, at full strength (blocks). */
    private static final double FOG_NEAR = 16, FOG_WEARER = 64;
    private static final float[] WHITE = {0.9f, 0.93f, 0.97f};

    private static float whiteness, inside;
    private static boolean seesThrough;
    private static Wind wind;

    /** How white this client's view is just now (0..1): the screen effect's strength. */
    static float whiteness() {
        return whiteness;
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        whiteness = 0;
        inside = 0;
        seesThrough = false;
        if (mc.level == null || mc.getCameraEntity() == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long now = mc.level.getGameTime();
        Entity viewer = mc.getCameraEntity();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (FxEffect e : GemFxClient.effects()) {
            if (e.kind != GemVisuals.Kind.CROWN || Math.round(e.extra(0, -1)) != CrownVisuals.MODE_WHITEOUT) continue;
            int casterId = Math.round(e.extra(CrownVisuals.HEADER, -1));
            Entity caster = mc.level.getEntity(casterId);
            Vec3 center = caster != null ? caster.getPosition(partial) : e.position(now, partial);
            float age = e.age(now, partial);
            float strength = storm(age);
            double reach = CrownTuning.WHITEOUT_RADIUS * Math.min(1, (age + 10) / (CrownTuning.WHITEOUT_BUILD_TICKS + 10.0));
            float in = (float) Mth.clamp((reach - center.distanceTo(eye)) / 6, 0, 1) * strength;
            if (in <= inside) continue;
            inside = in;
            seesThrough = viewer.getId() == casterId || caster != null && (viewer.isAlliedTo(caster) || caster.isAlliedTo(viewer));
            whiteness = seesThrough ? in * 0.16f : in;
        }
        if (inside > 0.01f && (wind == null || wind.isStopped())) {
            wind = new Wind();
            mc.getSoundManager().play(wind);
        }
    }

    /**
     * Players stay in colour in the white: once the picture has been washed out ({@link GemFxPost}), every other player in
     * sight is drawn again over it, as they were (the world's depth is still there, so a wall still hides them; the fog
     * still takes them far off). Their effects, ice and shadows are not drawn again.
     *
     * <p>Under a shader pack the game's own entity shaders are the pack's to replace, and what they drew went nowhere to
     * be seen; there each player is drawn with their own textures through a plain textured shader that no pack touches
     * ({@link GemFxRenderTypes#repaint}), unlit, fading as the storm's fog would take them.
     */
    static void repaintPlayers(net.neoforged.neoforge.client.event.RenderLevelStageEvent event, boolean overPack) {
        if (whiteness < 0.05f) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        net.minecraft.client.Camera camera = event.getCamera();
        Vec3 eye = camera.getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var dispatcher = mc.getEntityRenderDispatcher();
        var buffers = mc.renderBuffers().bufferSource();
        mc.getMainRenderTarget().bindWrite(true); // the wash's post pass leaves its own target bound
        org.joml.Matrix4fStack view = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.mul(event.getModelViewMatrix());
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        com.mojang.blaze3d.systems.RenderSystem.backupProjectionMatrix();
        com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(event.getProjectionMatrix(), com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        boolean shadows = mc.options.entityShadows().get(); // what the level set it to this frame
        dispatcher.setRenderShadow(false);
        // Without a pack they are drawn through the game's own shaders, fogged as the storm's fog is set: from behind the
        // eye, which would wash even someone a few blocks off half white. Theirs starts at half its reach, as under a pack.
        float fogStart = com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart(), fogEnd = com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd();
        if (!overPack) {
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(Math.max(fogNear, fogFar * 0.5f));
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(fogFar * 1.1f);
        }
        IceWeapons.repainting = true;
        // Drawn again over themselves, they meet their own first drawing's depth almost exactly; an animation a hair apart
        // (EMF's run on the clock) or rounding would let the white show through in patches that flicker from frame to frame.
        // Pulled a touch toward the eye, the second drawing always wins over the first, and a wall in front still hides them.
        com.mojang.blaze3d.systems.RenderSystem.enablePolygonOffset();
        com.mojang.blaze3d.systems.RenderSystem.polygonOffset(-2f, -40f);
        try {
            com.mojang.blaze3d.vertex.PoseStack pose = new com.mojang.blaze3d.vertex.PoseStack();
            for (var player : mc.level.players()) {
                if (player == camera.getEntity() && !camera.isDetached()) continue;
                if (player.isInvisible() || player.distanceToSqr(eye) > 64 * 64) continue;
                double x = net.minecraft.util.Mth.lerp(partial, player.xOld, player.getX()) - eye.x;
                double y = net.minecraft.util.Mth.lerp(partial, player.yOld, player.getY()) - eye.y;
                double z = net.minecraft.util.Mth.lerp(partial, player.zOld, player.getZ()) - eye.z;
                net.minecraft.client.renderer.MultiBufferSource into = buffers;
                if (overPack) {
                    // Whole out to half the fog's reach, gone just past it (the storm's fog starts at the eye, which would leave
                    // even someone next to you see-through).
                    float seen = 1 - smoothstep(Math.max(fogNear, fogFar * 0.5f), fogFar * 1.1f, (float) Math.sqrt(x * x + y * y + z * z));
                    if (seen < 0.02f) continue;
                    into = plain(buffers, seen);
                    if (into == null) break; // the textures can't be read here: as it was before, players washed out
                }
                dispatcher.render(player, x, y, z, net.minecraft.util.Mth.lerp(partial, player.yRotO, player.getYRot()), partial, pose, into,
                        dispatcher.getPackedLightCoords(player, partial));
            }
            buffers.endBatch();
        } finally {
            IceWeapons.repainting = false;
            com.mojang.blaze3d.systems.RenderSystem.polygonOffset(0f, 0f);
            com.mojang.blaze3d.systems.RenderSystem.disablePolygonOffset();
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(fogStart);
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(fogEnd);
            dispatcher.setRenderShadow(shadows);
            com.mojang.blaze3d.systems.RenderSystem.restoreProjectionMatrix();
            view.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        }
    }

    /** Where the storm's fog starts and where it is whole, as last set ({@link #onFog}). */
    private static float fogNear = 0, fogFar = 64;

    private static float smoothstep(float from, float to, float x) {
        if (to <= from) return x < from ? 0 : 1;
        float t = Mth.clamp((x - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /**
     * {@code buffers} with every textured type a renderer asks for swapped for the plain one with the same texture, its
     * vertices' alpha scaled by {@code alpha}; untextured types and glints draw nothing. Null if render types can't be read.
     */
    private static net.minecraft.client.renderer.MultiBufferSource plain(net.minecraft.client.renderer.MultiBufferSource buffers, float alpha) {
        if (!reachTextures()) return null;
        return type -> {
            net.minecraft.resources.ResourceLocation texture = texture(type);
            if (texture == null || type.toString().contains("glint")) return NOTHING;
            return new Faded(buffers.getBuffer(GemFxRenderTypes.repaint(texture)), alpha);
        };
    }

    private static java.lang.reflect.Method compositeState, cutoutTexture;
    private static java.lang.reflect.Field textureState;
    private static Class<?> compositeType;
    private static boolean texturesTried;

    /** Render types keep their texture to themselves; it is read by name once (the game runs with these names). */
    private static boolean reachTextures() {
        if (texturesTried) return compositeState != null;
        texturesTried = true;
        try {
            compositeType = Class.forName("net.minecraft.client.renderer.RenderType$CompositeRenderType");
            java.lang.reflect.Method state = compositeType.getDeclaredMethod("state");
            state.setAccessible(true);
            java.lang.reflect.Field field = Class.forName("net.minecraft.client.renderer.RenderType$CompositeState").getDeclaredField("textureState");
            field.setAccessible(true);
            java.lang.reflect.Method cutout = Class.forName("net.minecraft.client.renderer.RenderStateShard$EmptyTextureStateShard").getDeclaredMethod("cutoutTexture");
            cutout.setAccessible(true);
            compositeState = state;
            textureState = field;
            cutoutTexture = cutout;
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            HypercrownMod.LOGGER.warn("Whiteout can't keep players in colour under a shader pack: {}", e.toString());
            return false;
        }
    }

    private static net.minecraft.resources.ResourceLocation texture(net.minecraft.client.renderer.RenderType type) {
        if (!compositeType.isInstance(type)) return null;
        try {
            Object shard = textureState.get(compositeState.invoke(type));
            return ((java.util.Optional<?>) cutoutTexture.invoke(shard)).map(t -> (net.minecraft.resources.ResourceLocation) t).orElse(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Takes vertices and keeps none. */
    private static final com.mojang.blaze3d.vertex.VertexConsumer NOTHING = new com.mojang.blaze3d.vertex.VertexConsumer() {
        @Override public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) { return this; }
    };

    /** Passes vertices on with their alpha scaled. */
    private record Faded(com.mojang.blaze3d.vertex.VertexConsumer inner, float alpha) implements com.mojang.blaze3d.vertex.VertexConsumer {
        @Override public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) { inner.addVertex(x, y, z); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) { inner.setColor(r, g, b, Math.round(a * alpha)); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) { inner.setUv(u, v); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) { inner.setUv1(u, v); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) { inner.setUv2(u, v); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) { inner.setNormal(x, y, z); return this; }
    }

    /** A storm's strength {@code age} ticks in: gathering over its first ticks, full, then clearing after its end. */
    static float storm(float age) {
        float rise = Mth.clamp(age / CrownTuning.WHITEOUT_BUILD_TICKS, 0, 1);
        float clear = 1 - Mth.clamp((age - CrownTuning.WHITEOUT_TICKS) / 30f, 0, 1);
        return rise * rise * (3 - 2 * rise) * clear;
    }

    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog event) {
        if (inside <= 0.001f) return;
        double far = seesThrough ? FOG_WEARER : FOG_NEAR;
        event.setFarPlaneDistance((float) Mth.lerp(inside, event.getFarPlaneDistance(), far));
        event.setNearPlaneDistance((float) Mth.lerp(inside, event.getNearPlaneDistance(), seesThrough ? far * 0.3 : -4));
        if (event.getMode() == net.minecraft.client.renderer.FogRenderer.FogMode.FOG_TERRAIN) {
            fogNear = event.getNearPlaneDistance();
            fogFar = event.getFarPlaneDistance();
        }
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (inside <= 0.001f) return;
        event.setRed(Mth.lerp(inside, event.getRed(), WHITE[0]));
        event.setGreen(Mth.lerp(inside, event.getGreen(), WHITE[1]));
        event.setBlue(Mth.lerp(inside, event.getBlue(), WHITE[2]));
    }

    /** In the white, names over heads show only close by. */
    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (whiteness < 0.4f) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getCameraEntity() != null && event.getEntity().distanceToSqr(mc.getCameraEntity()) > 6 * 6) event.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE);
    }

    /** The blizzard's howl, all about the listener, as loud as they are deep in it; it stops once they are out. */
    private static final class Wind extends AbstractTickableSoundInstance {
        Wind() {
            super(ModRegistries.WHITEOUT_WIND.get(), SoundSource.WEATHER, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            relative = true;
            attenuation = Attenuation.NONE;
            volume = 0.01f;
        }

        @Override
        public void tick() {
            if (inside <= 0.003f) {
                volume = Math.max(0, volume - 0.05f);
                if (volume <= 0.01f) stop();
                return;
            }
            float want = (seesThrough ? 0.45f : 0.9f) * inside;
            volume += (want - volume) * 0.15f;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }
}
