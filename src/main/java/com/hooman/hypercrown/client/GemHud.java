package com.hooman.hypercrown.client;

import com.hooman.hypercrown.client.fx.GemPalette;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.hypercrown.network.GemStatePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.HumanoidArm;

/**
 * The offhand gem at a glance, beside the offhand slot and no taller than the hotbar: its quality and its static,
 * sunlight or anchor time on top, its ability and ultimate keys with their cooldowns (or why not) below. If the space
 * beside the hotbar is too narrow for it (a large GUI scale on a small window), it shrinks to fit rather than run off
 * the screen. Shows only what the server last said.
 */
public final class GemHud {
    private GemHud() {}

    private static GemStatePayload state = GemStatePayload.NONE;
    private static long receivedAt;

    public static void receive(GemStatePayload payload) {
        state = payload;
        receivedAt = Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime();
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || state.gem() < 0) return;
        if (!(mc.player.getOffhandItem().getItem() instanceof com.hooman.hypercrown.item.CatastropheGemItem)) return;
        long since = Math.max(0, mc.level.getGameTime() - receivedAt);
        CatastropheGem gem = CatastropheGem.values()[state.gem()];
        GemQuality quality = GemQuality.byTier(state.quality());
        Font font = mc.font;

        net.minecraft.network.chat.MutableComponent top = quality.label().copy();
        if (state.resourceMax() > 0) {
            int value = gem == CatastropheGem.TIME_QUARTZ ? (int) Math.max(0, (state.resource() - since + 19) / 20) : state.resource();
            top = top.append(Component.literal("  ")).append(Component.translatable(gem == CatastropheGem.THUNDER_DIAMOND ? "hud.hypercrown.gem.static_short"
                    : gem == CatastropheGem.SOLAR_OPAL ? "hud.hypercrown.gem.sunlight_short" : "hud.hypercrown.gem.anchor_short", value).withStyle(ChatFormatting.AQUA));
        }
        Component ability = state.ownership() == GemStatePayload.OTHERS ? Component.translatable("hud.hypercrown.gem.not_yours").withStyle(ChatFormatting.RED)
                : quality.dormant() ? Component.translatable("hud.hypercrown.gem.dormant").withStyle(ChatFormatting.DARK_GRAY)
                : time(state.abilityTicks() - since);
        Component ultimate = switch (state.ultimate()) {
            case GemStatePayload.ULTIMATE_DORMANT -> Component.translatable("hud.hypercrown.gem.dormant").withStyle(ChatFormatting.DARK_GRAY);
            case GemStatePayload.ULTIMATE_CRACKED -> Component.translatable("hud.hypercrown.gem.cracked").withStyle(ChatFormatting.RED);
            case GemStatePayload.ULTIMATE_SPENT -> Component.translatable("hud.hypercrown.gem.spent").withStyle(ChatFormatting.RED);
            default -> time(state.ultimateTicks() - since);
        };
        Component bottom = key("key.hypercrown.gem_ability").append(" ").append(ability).append("  ").append(key("key.hypercrown.gem_ultimate")).append(" ").append(ultimate);

        int width = Math.max(font.width(top), font.width(bottom)) + 6, height = 21;
        boolean left = mc.player.getMainArm() == HumanoidArm.RIGHT; // the offhand slot is left of the hotbar
        int slotEdge = left ? g.guiWidth() / 2 - 91 - 29 : g.guiWidth() / 2 + 91 + 29;
        int room = left ? slotEdge - 4 : g.guiWidth() - slotEdge - 4;
        float scale = Math.min(1f, Math.max(0.5f, room / (float) width));
        // Centred on the hotbar, wherever it is drawn.
        float centerY = hotbarBottom(g) - 11;
        g.pose().pushPose();
        g.pose().translate(left ? slotEdge - 3 - width * scale : slotEdge + 3, centerY - height * scale / 2f, 0);
        g.pose().scale(scale, scale, 1);
        g.fill(0, 0, width, height, 0x99000000);
        int edge = GemPalette.argb(gem, 220);
        if (left) g.fill(width - 1, 0, width, height, edge);
        else g.fill(0, 0, 1, height, edge);
        g.drawString(font, top, 3, 2, 0xFFFFFFFF);
        g.drawString(font, bottom, 3, 12, 0xFFFFFFFF);
        g.pose().popPose();
    }

    private static java.lang.reflect.Method bedrockHotbar;
    private static boolean lookedForBedrockHotbar;

    /**
     * The bottom of the hotbar: the screen's bottom edge, or higher if Bedrock Hotbar has raised it (that mod moves the
     * hotbar by its own offset; it is asked through reflection, so it is never needed).
     */
    private static int hotbarBottom(GuiGraphics g) {
        if (!lookedForBedrockHotbar) {
            lookedForBedrockHotbar = true;
            if (net.neoforged.fml.ModList.get().isLoaded("bedrock_hotbar")) {
                try {
                    bedrockHotbar = Class.forName("io.github.bizcub.bedrockHotbar.Main").getMethod("operation", int.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    bedrockHotbar = null;
                }
            }
        }
        if (bedrockHotbar != null) {
            try {
                return (int) bedrockHotbar.invoke(null, g.guiHeight());
            } catch (ReflectiveOperationException | RuntimeException e) {
                bedrockHotbar = null;
            }
        }
        return g.guiHeight();
    }

    private static net.minecraft.network.chat.MutableComponent key(String mapping) {
        return Component.literal("[").append(Component.keybind(mapping)).append("]").withStyle(ChatFormatting.GRAY);
    }

    private static Component time(long ticks) {
        if (ticks <= 0) return Component.translatable("hud.hypercrown.gem.ready").withStyle(ChatFormatting.GREEN);
        long seconds = (ticks + 19) / 20;
        String text = seconds >= 60 ? String.format("%d:%02d", seconds / 60, seconds % 60) : seconds + "s";
        return Component.literal(text).withStyle(ChatFormatting.YELLOW);
    }
}
