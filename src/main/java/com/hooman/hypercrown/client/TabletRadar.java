package com.hooman.hypercrown.client;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.event.Trackables;
import com.hooman.hypercrown.network.TrackerPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The Tracker Tablet's radar: the pinned cards' places around the player, turned so that straight ahead is up, out to
 * {@link #RANGE} blocks; anything further sits on the rim, pointing the way. Places given roughly show the cell they're
 * in as a faint ring. Drawn in the tablet's screen, and on the tablet itself when it is held in the offhand, as a map
 * is ({@link #renderInHand}).
 */
public final class TabletRadar {
    private TabletRadar() {}

    public static final double RANGE = 256;
    private static final RenderType BACKGROUND = RenderType.text(ResourceLocation.fromNamespaceAndPath(HypercrownMod.MODID, "textures/gui/tablet_radar.png"));

    /** A blip: where on the radar (-1 to 1 across its radius, y down), on its rim or not, how big its cell is there, and what it is. */
    public record Blip(float x, float y, boolean rim, float cell, int color, TrackerPayload.Spot spot, double distance) {}

    /** A pinned card for the legend: its title and colour, and its nearest place here (null: none in this dimension). */
    public record Pinned(Component title, int color, @Nullable Blip nearest, boolean elsewhere) {}

    /** The tablet's pinned cards that the payload has. */
    public static List<TrackerPayload.Card> pinnedCards(@Nullable TrackerPayload info, ItemStack tablet) {
        List<TrackerPayload.Card> out = new ArrayList<>();
        if (info == null) return out;
        List<String> pins = Trackables.pins(tablet);
        for (TrackerPayload.Card card : info.cards()) if (!card.spots().isEmpty() && pins.contains(card.id())) out.add(card);
        return out;
    }

    public static List<Blip> blips(List<TrackerPayload.Card> cards, Player player) {
        List<Blip> blips = new ArrayList<>();
        String here = player.level().dimension().location().toString();
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw), rx = -Mth.cos(yaw), rz = -Mth.sin(yaw);
        for (TrackerPayload.Card card : cards) {
            for (TrackerPayload.Spot spot : card.spots()) {
                if (!spot.dim().equals(here)) continue;
                double dx = spot.x() + (spot.grid() <= 1 ? 0.5 : 0) - player.getX(), dz = spot.z() + (spot.grid() <= 1 ? 0.5 : 0) - player.getZ();
                double sx = (dx * rx + dz * rz) / RANGE, sy = -(dx * fx + dz * fz) / RANGE;
                double len = Math.sqrt(sx * sx + sy * sy);
                boolean rim = len > 1;
                if (rim) { sx /= len; sy /= len; }
                blips.add(new Blip((float) sx, (float) sy, rim, (float) (spot.grid() / 2.0 / RANGE), card.color(), spot, Math.sqrt(dx * dx + dz * dz)));
            }
        }
        return blips;
    }

    public static List<Pinned> legend(List<TrackerPayload.Card> cards, List<Blip> blips) {
        List<Pinned> out = new ArrayList<>();
        for (TrackerPayload.Card card : cards) {
            Blip nearest = null;
            for (Blip b : blips) if (card.spots().contains(b.spot()) && (nearest == null || b.distance() < nearest.distance())) nearest = b;
            out.add(new Pinned(card.title(), card.color(), nearest, nearest == null));
        }
        return out;
    }

    /** "240 m", "1.6 km", or where it is instead. */
    public static Component distance(Pinned pinned) {
        if (pinned.nearest() == null) return Component.translatable("screen.hypercrown.tracker.elsewhere");
        double d = pinned.nearest().distance();
        String text = d < 1000 ? Math.round(d) + " m" : String.format("%.1f km", d / 1000);
        return Component.literal((pinned.nearest().spot().grid() > 1 ? "~" : "") + text);
    }

    // ------------------------------------------------------------------ on the tablet in hand

    /**
     * Draws the radar on a tablet held in the offhand, in the space a held map is drawn in (0 to 128 across, the
     * background reaching 7 past each edge): the slate, the sweep, the pinned places and a legend.
     */
    public static void renderInHand(PoseStack pose, MultiBufferSource buffers, int light, ItemStack tablet) {
        Minecraft mc = Minecraft.getInstance();
        Matrix4f m = pose.last().pose();
        VertexConsumer bg = buffers.getBuffer(BACKGROUND);
        bg.addVertex(m, -7, 135, 0).setColor(-1).setUv(0, 1).setLight(light);
        bg.addVertex(m, 135, 135, 0).setColor(-1).setUv(1, 1).setLight(light);
        bg.addVertex(m, 135, -7, 0).setColor(-1).setUv(1, 0).setLight(light);
        bg.addVertex(m, -7, -7, 0).setColor(-1).setUv(0, 0).setLight(light);
        if (mc.player == null) return;
        VertexConsumer vc = buffers.getBuffer(RenderType.textBackground());
        float cx = 64, cy = 52, r = 44;
        float t = (mc.player.tickCount + mc.getTimer().getGameTimeDeltaPartialTick(false)) / 20f;
        float sweep = t * 2.2f;
        for (int i = 0; i < 14; i++) {
            float a = sweep - i * 0.06f;
            int alpha = (int) (170 * (1 - i / 14f));
            line(vc, m, cx, cy, cx + Mth.cos(a) * r, cy + Mth.sin(a) * r, 0.8f, (alpha << 24) | 0x3FB8A4, light, -0.01f);
        }
        List<TrackerPayload.Card> cards = pinnedCards(TrackerClient.latest(), tablet);
        List<Blip> blips = blips(cards, mc.player);
        int k = 0;
        for (Blip b : blips) {
            float x = cx + b.x() * r, y = cy + b.y() * r, z = -0.02f - 0.001f * k++;
            float cell = b.cell() * r;
            if (!b.rim() && cell >= 3) ring(vc, m, x, y, Math.min(cell, r), 0x50000000 | (b.color() & 0xFFFFFF), light, z);
            float pulse = (t * 1.3f + k * 0.3f) % 1f;
            if (!b.rim()) ring(vc, m, x, y, 2 + pulse * 5, ((int) (180 * (1 - pulse)) << 24) | (b.color() & 0xFFFFFF), light, z);
            float s = b.rim() ? 1.6f : 2.2f;
            quad(vc, m, x - s, y - s, x + s, y + s, 0xFF000000 | b.color(), light, z - 0.001f);
            if (b.rim()) line(vc, m, x, y, cx + b.x() * (r + 5), cy + b.y() * (r + 5), 1.2f, 0xFF000000 | b.color(), light, z - 0.001f);
        }
        // You, in the middle, facing up.
        quad(vc, m, cx - 1.2f, cy - 2.5f, cx + 1.2f, cy + 1.5f, 0xFFDCF2EC, light, -0.03f);
        // The legend: up to three pinned cards with how far.
        Font font = mc.font;
        List<Pinned> legend = legend(cards, blips);
        float ly = 104;
        // Every shape before any text: drawing text switches buffers, which ends this one's batch.
        for (int i = 0; i < legend.size(); i++)
            quad(vc, m, 4, ly + 7.5f * i + 1, 8, ly + 7.5f * i + 5, 0xFF000000 | legend.get(i).color(), light, -0.02f);
        if (legend.isEmpty()) text(pose, buffers, font, Component.translatable("screen.hypercrown.tracker.pin_hint"), 4, ly, 0xFF7FA79E, light, 0.62f);
        for (Pinned p : legend) {
            text(pose, buffers, font, p.title(), 11, ly, 0xFFDCF2EC, light, 0.62f);
            Component d = distance(p);
            text(pose, buffers, font, d, 124 - font.width(d) * 0.62f, ly, p.nearest() == null ? 0xFF7FA79E : 0xFF000000 | p.color(), light, 0.62f);
            ly += 7.5f;
        }
    }

    private static void text(PoseStack pose, MultiBufferSource buffers, Font font, Component text, float x, float y, int color, int light, float scale) {
        pose.pushPose();
        pose.translate(x, y, -0.04f);
        pose.scale(scale, scale, 1);
        font.drawInBatch(text, 0, 0, color, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
        pose.popPose();
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, int color, int light, float z) {
        vc.addVertex(m, x0, y1, z).setColor(color).setLight(light);
        vc.addVertex(m, x1, y1, z).setColor(color).setLight(light);
        vc.addVertex(m, x1, y0, z).setColor(color).setLight(light);
        vc.addVertex(m, x0, y0, z).setColor(color).setLight(light);
    }

    private static void line(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, float width, int color, int light, float z) {
        float dx = x1 - x0, dy = y1 - y0, len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 1e-3f) return;
        float nx = -dy / len * width / 2, ny = dx / len * width / 2;
        vc.addVertex(m, x0 + nx, y0 + ny, z).setColor(color).setLight(light);
        vc.addVertex(m, x1 + nx, y1 + ny, z).setColor(color).setLight(light);
        vc.addVertex(m, x1 - nx, y1 - ny, z).setColor(color).setLight(light);
        vc.addVertex(m, x0 - nx, y0 - ny, z).setColor(color).setLight(light);
    }

    private static void ring(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, int color, int light, float z) {
        int steps = Math.max(12, (int) (r * 2));
        for (int i = 0; i < steps; i++) {
            float a0 = Mth.TWO_PI * i / steps, a1 = Mth.TWO_PI * (i + 1) / steps;
            line(vc, m, cx + Mth.cos(a0) * r, cy + Mth.sin(a0) * r, cx + Mth.cos(a1) * r, cy + Mth.sin(a1) * r, 0.7f, color, light, z);
        }
    }
}
