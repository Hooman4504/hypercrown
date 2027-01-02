package com.hooman.wintersmp.client;

import com.hooman.wintersmp.WinterRegistries;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.honored.Manifestation;
import com.hooman.wintersmp.network.DivineStatus;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** A single row above the vanilla armor, hearts and air bars. */
@EventBusSubscriber(modid = WinterSmp.MODID, value = Dist.CLIENT)
public final class DivineHud {
    private DivineHud() {}

    private static final int READY = 0xff55ff55, WAIT = 0xffef4545;
    private static final int GOLD = 0xffffc63d, LIGHT = 0xfffff5c9, BRONZE = 0xff96631f;
    private static long firstUntil, secondUntil, wardUntil;
    private static boolean received, crimson;
    private static long lastUpdate;

    static boolean wardReady() {
        return !received || crimson || Util.getMillis() >= wardUntil;
    }

    public static void receive(DivineStatus status) {
        long now = Util.getMillis();
        crimson = status.crimson();
        lastUpdate = now;
        firstUntil = now + status.firstTicks() * 50L;
        secondUntil = now + status.secondTicks() * 50L;
        wardUntil = now + status.wardTicks() * 50L;
        received = true;
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        CrimsonVision.stop();
        received = false;
        firstUntil = secondUntil = wardUntil = 0;
    }

    @SuppressWarnings("removal")
    @EventBusSubscriber(modid = WinterSmp.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent public static void layers(RegisterGuiLayersEvent event) {
            event.registerBelow(VanillaGuiLayers.SELECTED_ITEM_NAME, WinterSmp.id("divine_status"), DivineHud::render);
        }
    }

    private static String label(long ms) {
        return ms <= 0 ? "Ready" : ((ms + 999) / 1000) + "s";
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        CrimsonVision.draw(g,mc);
        AuctionWisp.draw(g,mc);
        int tick = DivineScene.tick();
        if (!received || DivineScene.inRitual() || mc.player == null || mc.options.hideGui
                || !mc.player.isAlive() || mc.player.isSpectator() || mc.getCameraEntity() != mc.player
                || !mc.player.isHolding(crimson ? WinterRegistries.ARATIX.get() : WinterRegistries.DIVINITAS.get())
                || (crimson && Util.getMillis()-lastUpdate>1800)) return;

        long now = Util.getMillis();
        int charges = (firstUntil <= now ? 1 : 0) + (secondUntil <= now ? 1 : 0);
        String first = label(firstUntil - now), second = label(secondUntil - now), ward = label(wardUntil - now);
        var font = mc.font;
        int width = 25 + 5 + font.width(first) + font.width(" | ") + font.width(second) + 9 + 17 + 4 + font.width(ward);
        int x = (g.guiWidth() - width) / 2;
        int offset = Math.max(mc.gui.leftHeight, mc.gui.rightHeight) + 10;
        // Leave the final line of the awakening unobstructed while combat is already live.
        if (tick >= Manifestation.END && tick < Manifestation.END + 80) offset = Math.max(offset, 92);
        int y = g.guiHeight() - offset;
        // Reserve room above this row for vanilla item names and action-bar messages.
        mc.gui.leftHeight = offset + (mc.player.isCreative() ? 26 : 12);

        icon(g, x, y, crimson ? SAW : CHAIN);
        g.fill(x + 17, y + 3, x + 25, y + 17, border());
        g.fill(x + 17, y + 4, x + 24, y + 16, 0xff090704);
        g.drawString(font, Integer.toString(charges), x + 18, y + 6, 0xffffffff, true);
        x += 30;
        g.drawString(font, first, x, y + 6, firstUntil <= now ? READY : WAIT, true);
        x += font.width(first);
        g.drawString(font, " | ", x, y + 6, 0xffdddddd, true);
        x += font.width(" | ");
        g.drawString(font, second, x, y + 6, secondUntil <= now ? READY : WAIT, true);
        x += font.width(second) + 9;
        icon(g, x, y, crimson ? DIVE : WARD);
        g.drawString(font, ward, x + 21, y + 6, wardUntil <= now ? READY : WAIT, true);
    }

    private static int border() { return crimson ? 0xffac2042 : BRONZE; }

    private static final String[] SAW = {
            ".......gg......",
            "...g..wgg...g..",
            "...gwwgggg.gg..",
            "...wgggbbgggg..",
            ".gwggb..bbgg...",
            "gwggb.....bgg..",
            "..ggb..w..bggg.",
            "..gg..wgw..ggg.",
            ".gggb..w..bgg..",
            "..ggb.....bggwg",
            "...ggbb..bggwg.",
            "..ggggbbgggw...",
            "..gg.ggggwwg...",
            "..g...ggw..g...",
            "......gg......."
    };
    private static final String[] DIVE = {
            "...b...g...b...",
            "...g...w...g...",
            "...g..gwg..g...",
            "......gwg......",
            ".....ggwgg.....",
            "....ggwwggg....",
            "....gwwwggb....",
            "....ggwgggb....",
            ".g...ggggb...g.",
            "..wg..bbb..gw..",
            "g..gw.....wg..g",
            ".gg..gwwwg..gg.",
            "...ggggggggg...",
            ".ggb..bbb..bgg.",
            "b.............b"
    };

    private static final String[] CHAIN = {
            "..........www..",
            ".........wwggg.",
            "........wg...gb",
            ".......wg....gb",
            "......wg.....gb",
            "......g..w..gb.",
            "......b.wg.gb..",
            "...ww..wg..b...",
            "..wg..wg.bb....",
            ".wg..wg........",
            "wg.....gb......",
            "wg....gb.......",
            "wg...gb........",
            ".ggggb.........",
            "..bbb.........."
    };
    private static final String[] WARD = {
            ".............ww",
            "..g........ww..",
            "..g......ww....",
            "..wg...wg......",
            "..wg.ww........",
            ".gwww....gg....",
            ".gwgggggg......",
            ".wwwgg......www",
            ".gwgggggg......",
            ".gwww....gg....",
            "..wg.ww........",
            "..wg...wg......",
            "..g......ww....",
            "..g........ww..",
            ".............ww"
    };

    private static void icon(GuiGraphics g, int x, int y, String[] pixels) {
        g.fill(x, y, x + 17, y + 17, border());
        g.fill(x + 1, y + 1, x + 16, y + 16, 0xff090704);
        for (int row = 0; row < pixels.length; row++) {
            String line = pixels[row];
            for (int col = 0; col < line.length(); col++) {
                char c = line.charAt(col);
                if (c != '.') g.fill(x + col + 1, y + row + 1, x + col + 2, y + row + 2,
                        c == 'w' ? (crimson ? 0xffffd8e3 : LIGHT)
                                : c == 'g' ? (crimson ? 0xffff3559 : GOLD) : border());
            }
        }
    }
}
