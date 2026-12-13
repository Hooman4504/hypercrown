package com.hooman.hypercrown.item;

import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownStyle;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * The Hypercrown. It has no powers of its own: its abilities come from the catastrophe gems set in it
 * ({@link CrownGems}) and live in the event handlers, which check CrownHelper.
 */
public class HypercrownItem extends ArmorItem {

    public HypercrownItem(Holder<ArmorMaterial> material, Properties props) {
        super(material, Type.HELMET, props);
    }

    /** Set by the client while it draws the crown's model on a head, where it is drawn without the enchantment glint. */
    public static boolean plain;

    /** It glints, unless it is dressed as a plain netherite helmet. */
    @Override public boolean isFoil(ItemStack stack) { return !plain && CrownStyle.of(stack).skinKind() != CrownStyle.Skin.NETHERITE_HELMET; }
    @Override public boolean isEnchantable(ItemStack stack) { return false; }

    /** Dressed as a netherite helmet, it is drawn as one. */
    @Override
    public net.minecraft.resources.ResourceLocation getArmorTexture(ItemStack stack, Entity entity, net.minecraft.world.entity.EquipmentSlot slot,
                                                                    ArmorMaterial.Layer layer, boolean innerModel) {
        return CrownStyle.of(stack).skinKind() == CrownStyle.Skin.NETHERITE_HELMET
                ? net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/models/armor/netherite_layer_1.png") : null;
    }

    /** Short, like every tooltip here: its state, its gems at a glance, and what to do next. The manual has the rest. */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        boolean awakened = CrownGems.awakened(stack);
        CrownOwner owner = stack.get(ModRegistries.OWNER.get());
        tooltip.add(awakened
                ? Component.translatable("tooltip.hypercrown.awakened", owner == null ? "?" : owner.name()).withStyle(ChatFormatting.LIGHT_PURPLE)
                : Component.translatable("tooltip.hypercrown.unawakened").withStyle(ChatFormatting.GRAY));
        List<CrownGems.Socketed> gems = CrownGems.of(stack);
        int capacity = CrownGems.capacity(stack);
        MutableComponent row = Component.empty();
        for (int i = 0; i < capacity; i++) {
            if (i < gems.size()) row.append(Component.literal("◆").withStyle(Style.EMPTY.withColor(CrownGems.tint(gems.get(i).gem()))));
            else row.append(Component.literal("◇").withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(row.append(Component.literal("  ")).append(Component.translatable("tooltip.hypercrown.resonance",
                Math.round(CrownGems.resonance(gems.size()) * 100)).withStyle(ChatFormatting.GOLD)));
        CrownGems.Socketed active = CrownGems.active(stack);
        List<com.hooman.hypercrown.ability.Ability> passivesOn = CrownGems.passivesOn(stack);
        boolean progression = com.hooman.hypercrown.crown.CrownMoves.progression();
        for (CrownGems.Socketed socketed : gems) {
            CrownGems.Grant grant = CrownGems.grant(socketed.gem());
            // The gem the crown is switched to is marked; how many of its moves are unlocked follows its first.
            MutableComponent line = Component.literal(active != null && socketed.gem() == active.gem() && !com.hooman.hypercrown.crown.Hyperswap.on(stack) ? "▸ " : "  ")
                    .withStyle(ChatFormatting.GOLD)
                    .append(Component.translatable(grant.active().langKey()).withStyle(Style.EMPTY.withColor(CrownGems.tint(socketed.gem()))));
            if (progression) line.append(Component.literal(" " + com.hooman.hypercrown.crown.CrownMoves.unlocked(stack, socketed.gem()) + "/"
                    + com.hooman.hypercrown.crown.CrownMoves.COUNT).withStyle(ChatFormatting.DARK_AQUA));
            // Passives that are off are struck through.
            for (var passive : grant.passives()) line.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(passivesOn.contains(passive) ? Component.translatable(passive.langKey()).withStyle(ChatFormatting.GRAY)
                            : Component.translatable(passive.langKey()).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.STRIKETHROUGH));
            tooltip.add(line);
        }
        if (com.hooman.hypercrown.crown.Hyperswap.installed(stack)) {
            // The Hyperswap slot, and the moves on its keys.
            MutableComponent line = Component.literal(com.hooman.hypercrown.crown.Hyperswap.on(stack) ? "▸ " : "  ").withStyle(ChatFormatting.GOLD)
                    .append(Component.translatable("hud.hypercrown.hyperswap").withStyle(ChatFormatting.LIGHT_PURPLE));
            boolean first = true;
            for (var move : com.hooman.hypercrown.crown.Hyperswap.keys(stack)) {
                line.append(Component.literal(first ? ": " : " · ").withStyle(ChatFormatting.DARK_GRAY));
                first = false;
                line.append(move == null ? Component.literal("—").withStyle(ChatFormatting.DARK_GRAY)
                        : Component.translatable(move.langKey()).withStyle(Style.EMPTY.withColor(CrownGems.tint(CrownGems.source(move)))));
            }
            tooltip.add(line);
        }
        if (!gems.isEmpty()) tooltip.add(Component.translatable("tooltip.hypercrown.passives_on", passivesOn.size(), CrownGems.passiveLimit())
                .withStyle(ChatFormatting.DARK_GRAY));
        if (gems.size() < capacity) tooltip.add(Component.translatable("tooltip.hypercrown.socket_hint").withStyle(ChatFormatting.AQUA));
        else if (!awakened) tooltip.add(Component.translatable("tooltip.hypercrown.awaken_hint").withStyle(ChatFormatting.AQUA));
    }

    /** A dropped crown never despawns, cannot be destroyed, refuses the void and hoppers, and hangs still during a logout grace. */
    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (entity.level().isClientSide) return false;
        return com.hooman.hypercrown.event.CrownContest.guardDropped(entity);
    }

    /** The world's crown is only ever worn: carried anywhere else in the inventory, it goes onto the head. */
    @Override
    public void inventoryTick(ItemStack stack, net.minecraft.world.level.Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof net.minecraft.server.level.ServerPlayer player)) return;
        if (com.hooman.hypercrown.event.CrownSeasons.retired(player.getServer(), stack)) com.hooman.hypercrown.event.CrownSeasons.shatterHeld(player);
        else com.hooman.hypercrown.event.CrownContest.enforceWorn(player, stack);
    }
}
