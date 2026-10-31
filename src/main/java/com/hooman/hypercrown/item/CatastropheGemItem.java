package com.hooman.hypercrown.item;

import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemTuning;
import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.network.GemActivationPayload;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/** A single, high-impact gem. All world effects are executed and validated by the server. */
public final class CatastropheGemItem extends Item {
    private final CatastropheGem gem;
    private final boolean enhanced;

    public CatastropheGemItem(Properties properties, CatastropheGem gem) {
        this(properties, gem, false);
    }

    public CatastropheGemItem(Properties properties, CatastropheGem gem, boolean enhanced) {
        super(itemProperties(properties, gem));
        this.gem = gem;
        this.enhanced = enhanced;
    }

    private static Properties itemProperties(Properties properties, CatastropheGem gem) {
        properties.stacksTo(1).fireResistant();
        if (!gem.consumed()) properties.durability(gem.charges());
        return properties;
    }

    public CatastropheGem gem() { return gem; }
    public boolean isEnhanced() { return enhanced; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            InteractionHand targetHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            boolean mount = player.isCrouching() && canSocketInto(player, player.getItemInHand(targetHand));
            if (mount) {
                PacketDistributor.sendToServer(new GemActivationPayload(gem.ordinal(), hand == InteractionHand.OFF_HAND, enhanced, true));
            } else if (gem.requiresConfirmation()) {
                com.hooman.hypercrown.client.GemConfirmationScreen.open(gem, hand == InteractionHand.OFF_HAND, enhanced);
            } else {
                PacketDistributor.sendToServer(new GemActivationPayload(gem.ordinal(), hand == InteractionHand.OFF_HAND, enhanced, false));
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static boolean canSocketInto(Player player, ItemStack tool) {
        if (tool.is(ModRegistries.HYPERCROWN.get())) return true;
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT,
                HypercrownMod.id("gem_socket"));
        var enchantment = player.level().registryAccess()
                .lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).get(key).orElse(null);
        return !tool.isEmpty() && enchantment != null
                && net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(enchantment, tool) > 0;
    }

    /** The gem's activation description with its live numbers (also used by the JEI gem guide). */
    public static Component description(CatastropheGem gem) {
        return Component.translatable("tooltip.hypercrown.catastrophe_gem." + gem.id(), (Object[]) describe(gem));
    }

    /** Tooltip arguments, read from the same constants the effects use. */
    private static String[] describe(CatastropheGem gem) {
        return switch (gem) {
            case CELESTIAL_SAPPHIRE -> new String[]{n(GemTuning.ORBITAL_CORE_RADIUS), n(GemTuning.ORBITAL_CORE_DAMAGE),
                    n(GemTuning.ORBITAL_MID_RADIUS), n(GemTuning.ORBITAL_MID_DAMAGE), n(GemTuning.ORBITAL_EDGE_RADIUS),
                    n(GemTuning.ORBITAL_EDGE_DAMAGE), n(GemTuning.ORBITAL_CRATER)};
            case APOCALYPTIC_RUBY -> new String[]{n(GemTuning.NUKE_CORE_RADIUS), n(GemTuning.NUKE_CORE_DAMAGE),
                    n(GemTuning.NUKE_MID_RADIUS), n(GemTuning.NUKE_MID_DAMAGE), n(GemTuning.NUKE_EDGE_RADIUS),
                    n(GemTuning.NUKE_EDGE_DAMAGE), n(GemTuning.NUKE_WITHER_TICKS / 20.0), n(GemTuning.NUKE_CRATER)};
            case VOID_EMERALD -> new String[]{n(GemTuning.VOID_LENGTH), n(GemTuning.VOID_DAMAGE), n(GemTuning.VOID_MAX_HARDNESS)};
            case THUNDER_DIAMOND -> new String[]{n(GemTuning.THUNDER_RANGE), n(GemTuning.THUNDER_PRIMARY),
                    n(GemTuning.THUNDER_CHAIN), n(GemTuning.THUNDER_CHAIN_JUMPS), n(GemTuning.THUNDER_BORE_BLOCKS)};
            case FROST_TOPAZ -> new String[]{n(GemTuning.FROST_RADIUS), n(GemTuning.FROST_DURATION / 20.0)};
            case SOLAR_OPAL -> new String[]{n(GemTuning.SOLAR_RADIUS), n(GemTuning.SOLAR_DAMAGE)};
            case SHADOW_AMETHYST -> new String[]{n(GemTuning.RIFT_RADIUS), n(GemTuning.RIFT_DURATION / 20.0),
                    n(GemTuning.RIFT_DAMAGE_PER_SECOND)};
            case TECTONIC_JADE -> new String[]{n(GemTuning.QUAKE_RADIUS), n(GemTuning.QUAKE_WAVES), n(GemTuning.QUAKE_WAVE_DAMAGE)};
            case WIND_SAPPHIRE -> new String[]{n(GemTuning.TORNADO_DURATION / 20.0), n(GemTuning.TORNADO_HEIGHT)};
            case TIME_QUARTZ -> new String[]{n(GemTuning.TIME_RADIUS), n(GemTuning.TIME_DURATION / 20.0)};
        };
    }

    private static String n(double value) { return format(value); }

    private static String format(double value) {
        return value == Math.rint(value) ? Integer.toString((int) value) : String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(description(gem).copy().withStyle(ChatFormatting.GRAY));
        if (gem.channelTicks() > 0) tooltip.add(Component.translatable("tooltip.hypercrown.gem.channel",
                format(gem.channelTicks() / 20.0)).withStyle(ChatFormatting.DARK_GRAY));
        if (enhanced) tooltip.add(Component.translatable(gem.zoneGem() ? "tooltip.hypercrown.gem.enhanced_zone"
                : "tooltip.hypercrown.gem.enhanced").withStyle(ChatFormatting.LIGHT_PURPLE));
        // Base cooldown (the server's cooldownMultiplier may lengthen it; it is not readable before joining a world).
        int cooldown = enhanced ? Math.round(gem.cooldownSeconds() * 0.8f) : gem.cooldownSeconds();
        tooltip.add(Component.translatable("tooltip.hypercrown.gem.cooldown", cooldown).withStyle(ChatFormatting.DARK_AQUA));
        tooltip.add(Component.translatable("tooltip.hypercrown.gem.socket_hint").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable((enhanced ? "tooltip.hypercrown.gem.enhanced_socket_power." : "tooltip.hypercrown.gem.socket_power.") + gem.id()).withStyle(ChatFormatting.DARK_PURPLE));
        if (gem.requiresConfirmation()) tooltip.add(Component.translatable("tooltip.hypercrown.gem.confirm").withStyle(ChatFormatting.GOLD));
        if (gem.consumed()) tooltip.add(Component.translatable("tooltip.hypercrown.gem.single_use").withStyle(ChatFormatting.RED));
        else tooltip.add(Component.translatable("tooltip.hypercrown.gem.repair", gem.charges()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.hypercrown.gem.bound").withStyle(ChatFormatting.DARK_GRAY));
    }
}
