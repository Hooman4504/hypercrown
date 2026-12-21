package com.hooman.hypercrown.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Titles that fit: the game draws a title four times the size of chat text (its subtitle twice) and never shrinks it, so a
 * long one ("SOMEVERYLONGNAME HAS ARRIVED", Hyperwarp's) ran off both sides of the screen. A title or subtitle too wide is
 * drawn smaller, just enough to fit with a margin; any that fit already are drawn as before. And an item with a neon name
 * shows it in neon above the hotbar.
 */
@Mixin(Gui.class)
public abstract class GuiMixin {
    /** Room kept clear at each side of the screen, in GUI pixels: enough to clear the crown's gem bar on the left. */
    private static final float HYPERCROWN$MARGIN = 28;

    @Shadow @Nullable protected Component title;
    @Shadow @Nullable protected Component subtitle;
    @Shadow @org.spongepowered.asm.mixin.Final private Minecraft minecraft;
    @Shadow private int toolHighlightTimer;
    @Shadow private net.minecraft.world.item.ItemStack lastToolHighlight;
    @Shadow public abstract net.minecraft.client.gui.Font getFont();

    /** An item with a neon name shows it moving and glowing above the hotbar when switched to. */
    @Inject(method = "renderSelectedItemName(Lnet/minecraft/client/gui/GuiGraphics;I)V", at = @At("HEAD"), cancellable = true)
    private void hypercrown$neonItemName(net.minecraft.client.gui.GuiGraphics g, int yShift, CallbackInfo ci) {
        if (com.hooman.hypercrown.client.name.NameGlow.selectedItemName(g, minecraft, getFont(), lastToolHighlight, toolHighlightTimer, yShift))
            ci.cancel();
    }

    @WrapOperation(method = "renderTitle", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V", ordinal = 0))
    private void hypercrown$fitTitle(PoseStack pose, float x, float y, float z, Operation<Void> original) {
        float s = hypercrown$fit(title, x);
        original.call(pose, s, s, s);
    }

    @WrapOperation(method = "renderTitle", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V", ordinal = 1))
    private void hypercrown$fitSubtitle(PoseStack pose, float x, float y, float z, Operation<Void> original) {
        float s = hypercrown$fit(subtitle, x);
        original.call(pose, s, s, s);
    }

    /** The scale to draw a line at: as asked, or less if that would run past the screen's edges. */
    private static float hypercrown$fit(@Nullable Component line, float scale) {
        if (line == null) return scale;
        Minecraft mc = Minecraft.getInstance();
        int width = mc.font.width(line);
        float room = mc.getWindow().getGuiScaledWidth() - 2 * HYPERCROWN$MARGIN;
        return width <= 0 || width * scale <= room ? scale : Math.max(0.5f, room / width);
    }
}
