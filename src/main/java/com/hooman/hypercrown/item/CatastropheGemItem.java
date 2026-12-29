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
        this.enhanced = enhanced && !net.neoforged.fml.ModList.get().isLoaded("wintersmp");
    }

    private static Properties itemProperties(Properties properties, CatastropheGem gem) {
        properties.stacksTo(1).fireResistant();
        if (!gem.consumed()) properties.durability(gem.charges());
        return properties;
    }

    public CatastropheGem gem() { return gem; }
    public boolean isEnhanced() { return enhanced; }

    /**
     * Right-click: socket (sneaking, with a socketable tool in the other hand), or, from the main hand, the ultimate.
     * From the offhand, where a gem lives for its passive, right-click does nothing else: an ultimate there is on its own
     * key, so that using whatever is in the main hand can never set one off by accident.
     */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        InteractionHand targetHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        // Sneaking sockets: into the tool or crown in the other hand, or, from the main hand, into the Hypercrown being worn.
        ItemStack worn = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
        boolean mount = player.isCrouching() && (canSocketInto(player, player.getItemInHand(targetHand))
                || (hand == InteractionHand.MAIN_HAND && worn.is(ModRegistries.HYPERCROWN.get())
                && com.hooman.hypercrown.crown.CrownGems.refusal(worn, gem) == null));
        if (hand == InteractionHand.OFF_HAND && !mount) return InteractionResultHolder.pass(stack);
        if (level.isClientSide) {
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

    /**
     * A copy of a bound gem that isn't the genuine one is taken away (see GemDuplicates); in anyone's inventory but its
     * owner's, a bound gem goes back to its owner (see GemBinding).
     */
    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof net.minecraft.server.level.ServerPlayer player)) return;
        if (com.hooman.hypercrown.gem.GemDuplicates.check(player, stack)) return;
        com.hooman.hypercrown.gem.GemBinding.checkHolder(player, stack);
    }

    /** The passive's tooltip, with its live numbers. */
    public static Component passiveDescription(CatastropheGem gem) {
        return Component.translatable("tooltip.hypercrown.gem.passive." + gem.id(), (Object[]) layerNumbers(gem, true));
    }

    /** The ability's tooltip, with its live numbers. */
    public static Component abilityDescription(CatastropheGem gem) {
        return Component.translatable("tooltip.hypercrown.gem.ability." + gem.id(), (Object[]) layerNumbers(gem, false));
    }

    private static String[] layerNumbers(CatastropheGem gem, boolean passive) {
        return switch (gem) {
            case CELESTIAL_SAPPHIRE -> passive ? new String[]{n(GemTuning.STARMARK_TICKS / 20.0)}
                    : new String[]{n(GemTuning.GUIDE_RANGE), n(GemTuning.GUIDE_GLOW_TICKS / 20.0), n(GemTuning.GUIDE_ALLY_RADIUS), n(GemTuning.GUIDE_SPEED_TICKS / 20.0)};
            case APOCALYPTIC_RUBY -> passive ? new String[]{n(Math.round((1 - GemTuning.EMBER_FIRE_SCALE) * 100))}
                    : new String[]{n(GemTuning.OVERHEAT_TICKS / 20.0), n(GemTuning.OVERHEAT_IGNITE_SECONDS), n(GemTuning.OVERHEAT_AFTER_TICKS / 20.0)};
            case VOID_EMERALD -> passive ? new String[]{n(GemTuning.DRIFT_RADIUS)} : new String[]{n(GemTuning.FOLD_RANGE)};
            case THUNDER_DIAMOND -> passive ? new String[]{n(GemTuning.STATIC_PER_SECOND), n(GemTuning.STATIC_PER_HIT), n(GemTuning.STATIC_MAX), n(GemTuning.STATIC_SPEED_AT)}
                    : new String[]{n(GemTuning.ARC_MIN_STATIC), n(GemTuning.ARC_BASE_DISTANCE), n(GemTuning.ARC_BASE_DISTANCE + GemTuning.ARC_EXTRA_DISTANCE),
                    n(GemTuning.ARC_BASE_DAMAGE), n(GemTuning.ARC_BASE_DAMAGE + GemTuning.ARC_EXTRA_DAMAGE)};
            case FROST_TOPAZ -> passive ? new String[]{n(GemTuning.RIME_CHILL_TICKS / 20.0), n(GemTuning.RIME_CHILL_INTERVAL / 20.0)}
                    : new String[]{n(GemTuning.ICE_WALL_WIDTH), n(GemTuning.ICE_WALL_HEIGHT), n(GemTuning.ICE_WALL_DISTANCE), n(GemTuning.ICE_WALL_TICKS / 20.0)};
            case SOLAR_OPAL -> passive ? new String[]{n(GemTuning.SUN_PER_SECOND), n(GemTuning.SUN_STORE_MAX), n(GemTuning.SUN_HEAL / 2), n(GemTuning.SUN_HEAL_INTERVAL / 20.0)}
                    : new String[]{n(GemTuning.FLASH_MIN_SUN), n(GemTuning.FLASH_RADIUS), n(GemTuning.FLASH_BLIND_TICKS / 20.0), n(GemTuning.FLASH_IGNITE_SECONDS),
                    n(GemTuning.SUN_STORE_MAX * GemTuning.FLASH_HEAL_PER_SUN / 2)};
            case SHADOW_AMETHYST -> passive ? new String[]{n(GemTuning.UMBRAL_LIGHT), n(GemTuning.UMBRAL_LOCKOUT_TICKS / 20.0)}
                    : new String[]{n(GemTuning.SHADOWSTEP_RANGE), n(GemTuning.SHADOWSTEP_BONUS), n(GemTuning.SHADOWSTEP_STRIKE_TICKS / 20.0)};
            case TECTONIC_JADE -> passive ? new String[]{n(Math.round(GemTuning.STONEBLOOD_RESISTANCE * 100))} : new String[]{n(GemTuning.BULWARK_TICKS / 20.0)};
            case WIND_SAPPHIRE -> passive ? new String[]{n(GemTuning.FEATHERFALL_BLOCKS), n(Math.round((1 - GemTuning.FEATHERFALL_SCALE) * 100))}
                    : new String[]{n(GemTuning.UPDRAFT_SLOW_FALL_TICKS / 20.0), n(GemTuning.UPDRAFT_PUSH_RADIUS)};
            case TIME_QUARTZ -> passive ? new String[]{n(Math.round((1 - GemTuning.BORROWED_TIME_SCALE) * 100))}
                    : new String[]{n(GemTuning.ANCHOR_TICKS / 20.0), n(GemTuning.ANCHOR_RANGE)};
        };
    }

    /**
     * A short tooltip: quality and owner, then one line for each layer with its key and cooldown. What each layer does,
     * in full, is on the gem's manual page (the manual key over the gem opens it).
     */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        com.hooman.hypercrown.gem.GemQuality quality = com.hooman.hypercrown.gem.GemQuality.of(stack);
        CrownOwner owner = stack.get(ModRegistries.OWNER.get());
        tooltip.add(Component.translatable("tooltip.hypercrown.gem.quality_short", quality.label()).withStyle(ChatFormatting.GRAY));
        tooltip.add(owner != null ? Component.translatable("tooltip.hypercrown.gem.bound_short", owner.name()).withStyle(ChatFormatting.YELLOW)
                : Component.translatable("tooltip.hypercrown.gem.unbound_short").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.hypercrown.gem.passive_short", Component.translatable("passive.hypercrown.gem." + gem.id()))
                .withStyle(quality.passive() ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
        int abilityCooldown = enhanced ? Math.round(com.hooman.hypercrown.gem.GemPowers.abilitySeconds(gem) * 0.8f) : com.hooman.hypercrown.gem.GemPowers.abilitySeconds(gem);
        tooltip.add(Component.translatable("tooltip.hypercrown.gem.ability_short", Component.keybind("key.hypercrown.move_1"),
                Component.translatable("ability.hypercrown.gem." + gem.id()), abilityCooldown).withStyle(quality.ability() ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY));
        // Base cooldown (the server's cooldownMultiplier may lengthen it; it is not readable before joining a world).
        int cooldown = enhanced ? Math.round(gem.cooldownSeconds() * 0.8f) : gem.cooldownSeconds();
        Component uses = com.hooman.hypercrown.gem.GemActivationHandler.spent(stack) ? Component.translatable("tooltip.hypercrown.gem.uses_spent")
                : gem.consumed() ? Component.translatable("tooltip.hypercrown.gem.uses_single")
                : Component.translatable("tooltip.hypercrown.gem.uses", stack.getMaxDamage() - stack.getDamageValue(), gem.charges());
        tooltip.add(Component.translatable("tooltip.hypercrown.gem.ultimate_short", Component.keybind("key.hypercrown.move_4"),
                Component.translatable("ultimate.hypercrown.gem." + gem.id()), cooldown, uses)
                .withStyle(quality.ultimate() && !com.hooman.hypercrown.gem.GemActivationHandler.spent(stack) ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.DARK_GRAY));
        if (enhanced) tooltip.add(Component.translatable(gem.zoneGem() ? "tooltip.hypercrown.gem.enhanced_zone"
                : "tooltip.hypercrown.gem.enhanced").withStyle(ChatFormatting.LIGHT_PURPLE));
        if (com.hooman.hypercrown.gem.GemQuality.broken(stack)) {
            tooltip.add(Component.literal("Broken • Sneak-use at the Forging Altar with a beacon in your offhand.").withStyle(ChatFormatting.RED));
        } else if (quality != com.hooman.hypercrown.gem.GemQuality.PRISTINE) {
            Component material = net.minecraft.core.registries.BuiltInRegistries.ITEM.getTag(com.hooman.hypercrown.gem.GemQuality.REPAIR_MATERIALS)
                    .flatMap(set -> set.stream().findFirst()).map(item -> (Component) item.value().getDescription())
                    .orElse(Component.translatable("tooltip.hypercrown.gem.repair_material_none"));
            int levels = com.hooman.hypercrown.config.HypercrownConfig.SPEC.isLoaded() ? com.hooman.hypercrown.config.HypercrownConfig.GEM_REPAIR_LEVELS.get() : 8;
            tooltip.add(Component.translatable("tooltip.hypercrown.gem.repair_short", material, levels).withStyle(ChatFormatting.AQUA));
        }
    }
}
