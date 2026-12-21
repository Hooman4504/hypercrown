package com.hooman.hypercrown.client.name;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.name.NameStyle;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.datafixers.util.Either;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.util.TriState;

import java.util.List;

/** Where neon names are drawn moving: the tooltip's first line, and over dropped items and item frames. */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class NameGlowEvents {
    /** How near a dropped item with a neon name shows it, in blocks. */
    private static final double DROPPED_RANGE = 16;

    private NameGlowEvents() {}

    /** A tooltip's name line, drawn in neon. */
    public record NameLine(FormattedText text, NameStyle style) implements TooltipComponent {}

    record ClientNameLine(NameLine line) implements ClientTooltipComponent {
        @Override public int getHeight() { return 10; }
        @Override public int getWidth(Font font) { return font.width(line.text()); }
        @Override public void renderImage(Font font, int x, int y, GuiGraphics g) {
            NameGlow.drawGui(g, font, line.text(), line.style(), x, y, 1f);
        }
    }

    @EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void onFactories(RegisterClientTooltipComponentFactoriesEvent event) {
            event.register(NameLine.class, ClientNameLine::new);
        }
    }

    @SubscribeEvent
    public static void onTooltip(RenderTooltipEvent.GatherComponents event) {
        NameStyle style = event.getItemStack().get(ModRegistries.NAME_STYLE.get());
        if (style == null) return;
        List<Either<FormattedText, TooltipComponent>> elements = event.getTooltipElements();
        if (elements.isEmpty()) return;
        elements.get(0).ifLeft(text -> elements.set(0, Either.right(new NameLine(text, style))));
    }

    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        ItemStack stack;
        boolean show;
        Minecraft mc = Minecraft.getInstance();
        var dispatcher = mc.getEntityRenderDispatcher();
        if (event.getEntity() instanceof ItemEntity item) {
            stack = item.getItem();
            show = dispatcher.distanceToSqr(item) < DROPPED_RANGE * DROPPED_RANGE;
        } else if (event.getEntity() instanceof ItemFrame frame) {
            // As the game shows a framed item's name: while looking at it.
            stack = frame.getItem();
            show = dispatcher.crosshairPickEntity == frame && dispatcher.distanceToSqr(frame) < (frame.isDiscrete() ? 32 * 32 : 64 * 64);
        } else {
            return;
        }
        NameStyle style = stack.get(ModRegistries.NAME_STYLE.get());
        if (style == null) return;
        event.setCanRender(TriState.FALSE);
        if (show && Minecraft.renderNames())
            NameGlow.drawWorld(event.getEntity(), stack.getHoverName(), style, event.getPoseStack(), event.getMultiBufferSource(), event.getPartialTick());
    }
}
