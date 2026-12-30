package com.hooman.wintersmp.client;

import com.hooman.hypercrown.client.CineCamera;
import com.hooman.wintersmp.WinterConfig;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.fairplay.FairPlay;
import com.hooman.wintersmp.network.CameraLeftPayload;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * No freecam: when the camera isn't where the player's own view would put it (at their eyes, or behind them in third
 * person and not through a wall), the world is blacked out until it is back, and the server told once. It looks at where
 * the camera is, not at which mod moved it. Only on a server with {@code cameraLock} on (its config reaches the client),
 * and not for those who may roam ({@link FairPlay#locked}).
 */
@EventBusSubscriber(modid = WinterSmp.MODID, value = Dist.CLIENT)
public final class CameraLock {
    private CameraLock() {}

    /** Room for lying in bed, and mods that sway the view a little. */
    private static final double SLACK = 1;
    /** Vanilla's third person stands this far back, times the player's scale. */
    private static final double THIRD_PERSON = 4;
    /** How far past a wall the camera may seem to be (it is kept off walls by several rays, this checks with one). */
    private static final double THROUGH = 1;
    /** Out for this many ticks before the server hears of it. */
    private static final int REPORT_AFTER = 10;

    /** For the screenshots, which run in singleplayer as an operator: locked all the same. */
    public static boolean always;
    private static boolean out;
    /** Whether the world was drawn since the last tick: behind a loading screen it isn't, and nothing is known. */
    private static boolean drawn;
    private static double by;
    private static int outTicks;

    static boolean applies(Minecraft mc) {
        if (mc.player == null || mc.level == null) return false;
        if (always) return true;
        return WinterConfig.SPEC.isLoaded() && FairPlay.locked(mc.player, mc.hasSingleplayerServer());
    }

    /** After the world is drawn, before the HUD ({@code mixin/client/GameRendererMixin}). */
    public static void afterWorld() {
        Minecraft mc = Minecraft.getInstance();
        drawn = true;
        out = applies(mc) && left(mc, mc.gameRenderer.getMainCamera());
        if (!out) return;
        mc.getMainRenderTarget().bindWrite(true);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.clearColor(0, 0, 0, 1);
        RenderSystem.clear(16640, Minecraft.ON_OSX); // color and depth
    }

    private static boolean left(Minecraft mc, Camera camera) {
        LocalPlayer player = mc.player;
        Vec3 eye = player.getEyePosition(camera.getPartialTickTime()), at = camera.getPosition();
        // From anywhere between their feet and eyes: the camera's height eases between poses, up from the feet on joining.
        Vec3 feet = player.getPosition(camera.getPartialTickTime());
        double top = Math.max(player.getEyeHeight(), player.getEyeHeight(Pose.STANDING));
        by = at.distanceTo(new Vec3(feet.x, Mth.clamp(at.y, feet.y, feet.y + top), feet.z));
        if (mc.getCameraEntity() != player) return true;
        double scale = Math.max(1, player.getScale());
        double reach = SLACK * scale + (mc.options.getCameraType().isFirstPerson() ? 0 : THIRD_PERSON * player.getScale());
        if (by > reach) return true;
        if (mc.options.getCameraType().isFirstPerson()) return false;
        HitResult wall = mc.level.clip(new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        return wall.getType() != HitResult.Type.MISS && eye.distanceTo(at) - wall.getLocation().distanceTo(eye) > THROUGH * scale;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        // Hypercrown's /cam is a free camera too: its shot is ended, which is no offence.
        if (CineCamera.active() && applies(mc)) {
            CineCamera.stop();
            mc.player.displayClientMessage(Component.translatable("message.wintersmp.cam_locked").withStyle(ChatFormatting.RED), false);
            out = false;
        }
        if (!out || mc.player == null) {
            outTicks = 0;
            return;
        }
        if (!drawn) return;
        drawn = false;
        if (++outTicks == REPORT_AFTER && mc.getConnection() != null && mc.getConnection().hasChannel(CameraLeftPayload.TYPE))
            PacketDistributor.sendToServer(new CameraLeftPayload((float) by, with(mc)));
    }

    /** What the game looks from, if not the player: the mod it is from and its class, "freecam: FreeCamera". */
    private static String with(Minecraft mc) {
        Entity from = mc.getCameraEntity();
        if (from == null || from == mc.player) return "";
        String name = from.getClass().getModule().getName() + ": " + from.getClass().getSimpleName();
        return name.length() > 256 ? name.substring(0, 256) : name;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        if (!out) return;
        Minecraft mc = Minecraft.getInstance();
        int y = g.guiHeight() / 2 - 24;
        g.drawCenteredString(mc.font, Component.translatable("message.wintersmp.camera_left").withStyle(ChatFormatting.RED), g.guiWidth() / 2, y, 0xFFFFFF);
        y += 14;
        for (FormattedCharSequence line : mc.font.split(Component.translatable("message.wintersmp.camera_left.how"), Mth.clamp(g.guiWidth() - 40, 40, 260))) {
            g.drawCenteredString(mc.font, line, g.guiWidth() / 2, y, 0xC0C0C0);
            y += 10;
        }
    }
}
