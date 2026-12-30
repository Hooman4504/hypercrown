package com.hooman.wintersmp.client;

import com.hooman.wintersmp.combat.Combat;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Left of the hotbar (past the offhand slot): a crossed-out Elytra with the combat timer while it runs, and the spear
 * with its lunge cooldown. Each with a bar that empties as the time runs out.
 */
public final class CombatHud {
    private CombatHud() {}

    private static final int RED = 0xFFFF5555, GREY = 0xFFB0B0B0;

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
        int combat = WinterClient.combatLeft(), lunge = WinterClient.lungeLeft();
        var held=mc.player.getMainHandItem();
        long mace=com.hooman.wintersmp.mace.Maces.remaining(held);
        if (combat <= 0 && lunge <= 0 && mace==0) return;
        int width = g.guiWidth(), height = g.guiHeight();
        int right = width / 2 - 91 - 29 - 4;
        int y = height - 20;
        if(mace>0) right=draw(g,mc,right,y,held,(mace+999)/1000+"s",GREY,
                Math.min(1f,mace/(1000f*Math.max(1,com.hooman.wintersmp.mace.Maces.seconds(held)))),false);
        if (lunge > 0) {
            right = draw(g, mc, right, y, spear(mc), (lunge + 19) / 20 + "s", GREY, lunge / (float) WinterClient.lungeTotal, false);
        }
        if (combat > 0) {
            draw(g, mc, right, y, new ItemStack(Items.ELYTRA), Combat.clock(combat), RED, combat / (float) WinterClient.combatTotal, true);
        }
    }

    /** One icon and its time, ending at {@code right}. Returns where the next may end. */
    private static int draw(GuiGraphics g, Minecraft mc, int right, int y, ItemStack icon, String text, int color, float left, boolean crossed) {
        int textWidth = mc.font.width(text);
        int x = right - 18 - textWidth;
        g.fill(x - 2, y - 2, right + 2, y + 18, 0x90000000);
        g.renderItem(icon, x, y);
        if (crossed) {
            for (int i = 0; i < 14; i++) {
                g.fill(x + 1 + i, y + 1 + i, x + 3 + i, y + 2 + i, RED);
            }
        }
        g.drawString(mc.font, text, x + 18, y + 4, color, true);
        int barWidth = right - x;
        g.fill(x, y + 17, x + Math.round(barWidth * Math.min(1, left)), y + 18, color);
        return x - 6;
    }

    private static ItemStack spear(Minecraft mc) {
        ItemStack held = mc.player.getMainHandItem();
        if (BuiltInRegistries.ITEM.getKey(held.getItem()).getPath().endsWith("_spear")) return held.copyWithCount(1);
        Item iron = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace("iron_spear"));
        return new ItemStack(iron == Items.AIR ? Items.TRIDENT : iron);
    }
}
