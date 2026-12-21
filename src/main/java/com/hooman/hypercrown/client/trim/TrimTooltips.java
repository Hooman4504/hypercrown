package com.hooman.hypercrown.client.trim;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.trim.TrimGlow;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;

/** A piece with a neon trim says how it glows, under the trim's own lines. */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class TrimTooltips {
    private TrimTooltips() {}

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        TrimGlow glow = event.getItemStack().get(ModRegistries.TRIM_GLOW.get());
        if (glow == null) return;
        List<Component> lines = event.getToolTip();
        Component line = CommonComponents.space().append(Component.translatable("trim_glow.hypercrown.line",
                Component.translatable("trim_glow.hypercrown." + glow.getSerializedName())).withStyle(ChatFormatting.AQUA));
        // After the trim's material line, where there is one.
        ArmorTrim trim = event.getItemStack().get(net.minecraft.core.component.DataComponents.TRIM);
        int at = -1;
        if (trim != null) {
            String material = trim.material().value().description().getString();
            for (int i = 0; i < lines.size(); i++) if (lines.get(i).getString().trim().equals(material)) at = i + 1;
        }
        lines.add(at > 0 ? at : Math.min(1, lines.size()), line);
    }
}
