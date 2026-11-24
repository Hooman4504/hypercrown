package com.hooman.hypercrown.relic;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;
import java.util.Locale;

/**
 * The Old King's Regalia: four pieces of unbreakable netherite with enchantments past what any table gives. They come
 * into the world broken (the King's Bequest hands them to different players), and a broken piece can't be worn until
 * it is mended at an anvil with {@code regaliaRepairNetherite} netherite ingots. Wearing all four, mended, adds the Old
 * King's Resolve: four more hearts and no burning. The crown takes the head, so the crown's holder can't have it.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class RegaliaItem extends ArmorItem {
    public enum Piece {
        VISOR(Type.HELMET), BREASTPLATE(Type.CHESTPLATE), GREAVES(Type.LEGGINGS), SABATONS(Type.BOOTS);

        public final Type type;

        Piece(Type type) { this.type = type; }

        public String id() { return "old_kings_" + name().toLowerCase(Locale.ROOT); }
    }

    private static final ResourceLocation RESOLVE = HypercrownMod.id("old_kings_resolve");
    private final Piece piece;

    public RegaliaItem(Holder<ArmorMaterial> material, Piece piece, Properties properties) {
        super(material, piece.type, properties);
        this.piece = piece;
    }

    public Piece piece() { return piece; }

    public static boolean broken(ItemStack stack) {
        return Boolean.TRUE.equals(stack.get(ModRegistries.RELIC_BROKEN.get()));
    }

    /** A piece as the Bequest hands it out: enchanted past vanilla's limits, unbreakable, and (usually) broken. */
    public static ItemStack create(Piece piece, HolderLookup.Provider registries, boolean broken) {
        ItemStack stack = new ItemStack(ModRegistries.REGALIA.get(piece).get());
        var enchantments = registries.lookupOrThrow(Registries.ENCHANTMENT);
        ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        add(mutable, enchantments, Enchantments.PROTECTION, 5);
        switch (piece) {
            case VISOR -> { add(mutable, enchantments, Enchantments.RESPIRATION, 4); add(mutable, enchantments, Enchantments.AQUA_AFFINITY, 1); }
            case BREASTPLATE -> add(mutable, enchantments, Enchantments.THORNS, 4);
            case GREAVES -> add(mutable, enchantments, Enchantments.SWIFT_SNEAK, 4);
            case SABATONS -> {
                add(mutable, enchantments, Enchantments.FEATHER_FALLING, 6);
                add(mutable, enchantments, Enchantments.DEPTH_STRIDER, 3);
                add(mutable, enchantments, Enchantments.SOUL_SPEED, 4);
            }
        }
        stack.set(DataComponents.ENCHANTMENTS, mutable.toImmutable());
        stack.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
        if (broken) stack.set(ModRegistries.RELIC_BROKEN.get(), true);
        return stack;
    }

    private static void add(ItemEnchantments.Mutable mutable, HolderLookup.RegistryLookup<Enchantment> lookup, ResourceKey<Enchantment> key, int level) {
        lookup.get(key).ifPresent(holder -> mutable.set(holder, level));
    }

    @Override public boolean isFoil(ItemStack stack) { return !broken(stack); }
    @Override public boolean isEnchantable(ItemStack stack) { return false; }

    @Override
    public boolean canEquip(ItemStack stack, EquipmentSlot slot, LivingEntity entity) {
        return !broken(stack) && super.canEquip(stack, slot, entity);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (broken(stack)) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.hypercrown.regalia.broken",
                    HypercrownConfig.REGALIA_REPAIR_NETHERITE.get()), true);
            return InteractionResultHolder.fail(stack);
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hypercrown.regalia." + piece.name().toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        if (broken(stack)) tooltip.add(Component.translatable("tooltip.hypercrown.regalia.broken",
                HypercrownConfig.SPEC.isLoaded() ? HypercrownConfig.REGALIA_REPAIR_NETHERITE.get() : 4).withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("tooltip.hypercrown.regalia.set").withStyle(ChatFormatting.GOLD));
    }

    @Override
    public Component getName(ItemStack stack) {
        Component name = super.getName(stack);
        return broken(stack) ? Component.translatable("item.hypercrown.regalia.broken", name) : name;
    }

    /** A broken piece put on some other way (a command, a dispenser) comes straight back off. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !broken(stack) || !(entity instanceof Player player)) return;
        if (player.getItemBySlot(piece.type.getSlot()) != stack) return;
        player.setItemSlot(piece.type.getSlot(), ItemStack.EMPTY);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    /** A dropped piece keeps until someone picks it up. */
    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide && entity.getAge() != -32768) entity.setUnlimitedLifetime();
        return false;
    }

    // ------------------------------------------------------------------ mending, and the set

    /** The anvil's mending of a broken piece, or null. */
    public static ItemStack mended(ItemStack left, ItemStack right) {
        if (!(left.getItem() instanceof RegaliaItem) || !broken(left) || !right.is(Items.NETHERITE_INGOT)
                || right.getCount() < HypercrownConfig.REGALIA_REPAIR_NETHERITE.get()) return null;
        ItemStack out = left.copy();
        out.remove(ModRegistries.RELIC_BROKEN.get());
        return out;
    }

    @SubscribeEvent
    public static void onAnvil(AnvilUpdateEvent event) {
        if (!(event.getLeft().getItem() instanceof RegaliaItem)) return;
        ItemStack out = mended(event.getLeft(), event.getRight());
        if (out != null) {
            event.setOutput(out);
            event.setCost(HypercrownConfig.REGALIA_REPAIR_LEVELS.get());
            event.setMaterialCost(HypercrownConfig.REGALIA_REPAIR_NETHERITE.get());
        } else if (!event.getRight().isEmpty()) {
            event.setCanceled(true); // nothing else can be added to it: no books, no combining
        }
    }

    /** Whether a player wears all four pieces, mended. */
    public static boolean fullSet(Player player) {
        for (Piece piece : Piece.values()) {
            ItemStack worn = player.getItemBySlot(piece.type.getSlot());
            if (!(worn.getItem() instanceof RegaliaItem item) || item.piece != piece || broken(worn)) return false;
        }
        return true;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0) return;
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        boolean set = fullSet(player);
        if (health != null) {
            if (set && !health.hasModifier(RESOLVE))
                health.addTransientModifier(new AttributeModifier(RESOLVE, 8, AttributeModifier.Operation.ADD_VALUE));
            else if (!set && health.hasModifier(RESOLVE)) {
                health.removeModifier(RESOLVE);
                if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
            }
        }
        if (set) {
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 0, true, false, true));
            com.hooman.hypercrown.ability.ActiveAbilities.award(player, "old_king");
        }
    }
}
