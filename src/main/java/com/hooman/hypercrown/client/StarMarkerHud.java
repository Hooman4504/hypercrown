package com.hooman.hypercrown.client;

import com.hooman.hypercrown.entity.StarWheelEntity;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Where your Star Wheel is, while you can't see it (coming back from behind you, say): a small pixel arrow on a ring round
 * the crosshair pointing the way to it, and how many blocks off it is. Brighter while a catch window is open.
 */
public final class StarMarkerHud {
    private StarMarkerHud() {}

    private static final float RADIUS = 30;

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null) return;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        StarWheelEntity star = null;
        for (Entity e : mc.level.entitiesForRendering())
            if (e instanceof StarWheelEntity s && s.getOwner() == mc.player && s.state() != StarWheelEntity.HELD && s.state() != StarWheelEntity.COMET) {
                star = s;
                break;
            }
        if (star == null) return;
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 to = star.getPosition(partial).subtract(camera.getPosition());
        double distance = to.length();
        if (distance < 1e-3) return;
        Vector3f look = camera.getLookVector(), up = camera.getUpVector(), left = camera.getLeftVector();
        double z = to.x * look.x() + to.y * look.y() + to.z * look.z();
        double x = -(to.x * left.x() + to.y * left.y() + to.z * left.z()); // to the right on screen
        double y = to.x * up.x() + to.y * up.y() + to.z * up.z();
        // On screen (with a little margin)? Then the star itself shows the way.
        double tanV = Math.tan(Math.toRadians(mc.options.fov().get() / 2.0)) * 0.9;
        double tanH = tanV * g.guiWidth() / (double) g.guiHeight();
        if (z > 0 && Math.abs(x / z) < tanH && Math.abs(y / z) < tanV) return;
        float angle = (float) Math.atan2(-y, x); // screen y runs down
        boolean window = star.window() > 0;
        int color = window ? 0xFFFFFFFF : 0xE09FE6FF;
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 0);
        pose.mulPose(Axis.ZP.rotation(angle));
        pose.translate(RADIUS, 0, 0);
        // The arrow, pointing out along +x: a pixel chevron with a stem.
        for (int i = 0; i < 6; i++) {
            g.fill(-i, -i - 1, -i + 2, -i, color);
            g.fill(-i, i, -i + 2, i + 1, color);
        }
        g.fill(-10, -1, -1, 1, color);
        pose.popPose();
        // Its distance, just past the arrow (kept upright).
        String text = (int) Math.round(distance) + "m";
        float tx = cx + Mth.cos(angle) * (RADIUS + 14), ty = cy + Mth.sin(angle) * (RADIUS + 14);
        g.drawString(mc.font, text, (int) (tx - mc.font.width(text) / 2f), (int) (ty - 4), color, true);
    }
}
