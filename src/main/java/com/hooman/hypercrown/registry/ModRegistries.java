package com.hooman.hypercrown.registry;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.item.HypercrownItem;
import com.hooman.hypercrown.item.CrownManualItem;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.StructureGemLootModifier;
import com.hooman.hypercrown.block.CelestialFocusingTableBlock;
import com.hooman.hypercrown.forge.CrownForgeMenu;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.*;

import java.util.List;
import java.util.Map;
import java.util.EnumMap;

import static com.hooman.hypercrown.HypercrownMod.MODID;

/**
 * All registries in one place.
 */
public final class ModRegistries {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, MODID);
    public static final DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);
    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, MODID);
    public static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MODID);
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, MODID);
    public static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    public static final DeferredRegister<net.minecraft.sounds.SoundEvent> SOUND_EVENTS = DeferredRegister.create(Registries.SOUND_EVENT, MODID);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> MISSILE_FLIGHT = SOUND_EVENTS.register("missile.flight",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> MISSILE_LAUNCH = SOUND_EVENTS.register("missile.launch",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> MISSILE_BEEP = SOUND_EVENTS.register("missile.beep",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> MISSILE_IMPACT = SOUND_EVENTS.register("missile.impact",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> STAR_CHARGE = SOUND_EVENTS.register("star.charge",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> STAR_IMPACT = SOUND_EVENTS.register("star.impact",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> REAPER_SWING = SOUND_EVENTS.register("reaper.swing",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> REAPER_RIFT = SOUND_EVENTS.register("reaper.rift",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> REAPER_BLINK = SOUND_EVENTS.register("reaper.blink",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredRegister<net.minecraft.world.effect.MobEffect> MOB_EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, MODID);
    /** Immunity to further roots and freezes after a gem or forged weapon controlled this entity. */
    public static final DeferredHolder<net.minecraft.world.effect.MobEffect, net.minecraft.world.effect.MobEffect> TEMPERED =
            MOB_EFFECTS.register("tempered", () -> new SimpleEffect(net.minecraft.world.effect.MobEffectCategory.BENEFICIAL, 0xB8C9D9));
    /** Halves healing received (an Enhanced Solar Opal's socket power). */
    public static final DeferredHolder<net.minecraft.world.effect.MobEffect, net.minecraft.world.effect.MobEffect> BRANDED =
            MOB_EFFECTS.register("branded", () -> new SimpleEffect(net.minecraft.world.effect.MobEffectCategory.HARMFUL, 0xF2A33A));

    /** MobEffect's constructor is protected; this exposes it for effects that only act through events. */
    private static final class SimpleEffect extends net.minecraft.world.effect.MobEffect {
        private SimpleEffect(net.minecraft.world.effect.MobEffectCategory category, int color) { super(category, color); }
    }

    /** Netherite stats with the forged weapons' 4,096 uses (TieredItem would otherwise overwrite durability with 2,031). */
    public static final Tier CROWN_FORGED_TIER = new Tier() {
        @Override public int getUses() { return 4096; }
        @Override public float getSpeed() { return Tiers.NETHERITE.getSpeed(); }
        @Override public float getAttackDamageBonus() { return Tiers.NETHERITE.getAttackDamageBonus(); }
        @Override public net.minecraft.tags.TagKey<Block> getIncorrectBlocksForDrops() { return Tiers.NETHERITE.getIncorrectBlocksForDrops(); }
        @Override public int getEnchantmentValue() { return Tiers.NETHERITE.getEnchantmentValue(); }
        @Override public Ingredient getRepairIngredient() { return Tiers.NETHERITE.getRepairIngredient(); }
    };

    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<StructureGemLootModifier>> STRUCTURE_GEM_LOOT_MODIFIER =
            LOOT_MODIFIERS.register("structure_gem", () -> StructureGemLootModifier.CODEC);
    public static final DeferredHolder<MenuType<?>, MenuType<CrownForgeMenu>> CROWN_FORGE_MENU = MENUS.register(
            "crown_forge", () -> IMenuTypeExtension.create(CrownForgeMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<CelestialFocusingTableBlock.FocusingCraftingMenu>> CELESTIAL_FOCUSING_MENU = MENUS.register(
            "celestial_focusing", () -> IMenuTypeExtension.create(CelestialFocusingTableBlock.FocusingCraftingMenu::new));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SOCKETED_GEMS = COMPONENTS.register("socketed_gems",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> SOCKETED_CATASTROPHE_GEM = COMPONENTS.register("socketed_catastrophe_gem",
            () -> DataComponentType.<String>builder().persistent(com.mojang.serialization.Codec.STRING)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8).build());
    /** Present (true) when the socketed gem was an enhanced gem: 1.25x proc strength, 0.8x proc cooldown. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> SOCKETED_GEM_ENHANCED = COMPONENTS.register("socketed_gem_enhanced",
            () -> DataComponentType.<Boolean>builder().persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL).build());

    public static final Map<CatastropheGem, DeferredItem<CatastropheGemItem>> CATASTROPHE_GEMS = new EnumMap<>(CatastropheGem.class);
    public static final Map<CatastropheGem, DeferredItem<CatastropheGemItem>> ENHANCED_CATASTROPHE_GEMS = new EnumMap<>(CatastropheGem.class);
    public static final Map<CrownWeaponKind, DeferredItem<Item>> CROWN_FORGED_WEAPONS = new EnumMap<>(CrownWeaponKind.class);
    /** The ice of Frostmaw's tombs and shard waves; melts by itself. */
    public static final DeferredHolder<Block, com.hooman.hypercrown.block.FlashIceBlock> FLASH_ICE = BLOCKS.register("flash_ice",
            com.hooman.hypercrown.block.FlashIceBlock::new);
    /** The Helioscope's stored sunlight, in ticks of ray. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SOLAR_CHARGE = COMPONENTS.register("solar_charge",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    /** The game tick a Void Reaper stays sharpened until. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> SHARPENED_UNTIL = COMPONENTS.register("sharpened_until",
            () -> DataComponentType.<Long>builder().persistent(com.mojang.serialization.Codec.LONG)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> SWING_RISES = COMPONENTS.register("swing_rises",
            () -> DataComponentType.<Boolean>builder().persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL).build());
    /** Game time until which a crown left by a player who logged out hangs in the air for them to come back to. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> HANG_UNTIL = COMPONENTS.register("hang_until",
            () -> DataComponentType.<Long>builder().persistent(com.mojang.serialization.Codec.LONG)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG).build());
    /** Drawn as an Event Horizon missile in flight; not obtainable. */
    public static final DeferredItem<Item> SINGULARITY_MISSILE = ITEMS.register("singularity_missile", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.hooman.hypercrown.entity.ThrownFrostmaw>> THROWN_FROSTMAW =
            ENTITY_TYPES.register("thrown_frostmaw", () -> net.minecraft.world.entity.EntityType.Builder
                    .<com.hooman.hypercrown.entity.ThrownFrostmaw>of(com.hooman.hypercrown.entity.ThrownFrostmaw::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(4).updateInterval(20).build("thrown_frostmaw"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.hooman.hypercrown.entity.SingularityMissile>> MISSILE =
            ENTITY_TYPES.register("singularity_missile", () -> net.minecraft.world.entity.EntityType.Builder
                    .<com.hooman.hypercrown.entity.SingularityMissile>of(com.hooman.hypercrown.entity.SingularityMissile::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(16).updateInterval(1).build("singularity_missile"));
    public static final DeferredHolder<Block, CelestialFocusingTableBlock> CELESTIAL_FOCUSING_TABLE_BLOCK = BLOCKS.register(
            "celestial_focusing_table", () -> new CelestialFocusingTableBlock(
                    BlockBehaviour.Properties.of().strength(3.5F).requiresCorrectToolForDrops()));
    public static final DeferredItem<BlockItem> CELESTIAL_FOCUSING_TABLE = ITEMS.register("celestial_focusing_table",
            () -> new BlockItem(CELESTIAL_FOCUSING_TABLE_BLOCK.get(), new Item.Properties()));
    /** As hard to break as obsidian, and it can't be pushed or blown up. */
    public static final DeferredHolder<Block, com.hooman.hypercrown.block.CrownPedestalBlock> CROWN_PEDESTAL_BLOCK = BLOCKS.register(
            "crown_pedestal", () -> new com.hooman.hypercrown.block.CrownPedestalBlock(BlockBehaviour.Properties.of()
                    .strength(50F, 1200F).requiresCorrectToolForDrops().lightLevel(state -> 7)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)
                    .sound(net.minecraft.world.level.block.SoundType.POLISHED_DEEPSLATE)));
    public static final DeferredItem<BlockItem> CROWN_PEDESTAL = ITEMS.register("crown_pedestal",
            () -> new BlockItem(CROWN_PEDESTAL_BLOCK.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)) {
                @Override
                public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
                    tooltip.add(Component.translatable("tooltip.hypercrown.crown_pedestal").withStyle(ChatFormatting.GRAY));
                }
            });
    public static final DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>, net.minecraft.world.level.block.entity.BlockEntityType<com.hooman.hypercrown.block.CrownPedestalBlockEntity>> CROWN_PEDESTAL_ENTITY =
            BLOCK_ENTITY_TYPES.register("crown_pedestal", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(com.hooman.hypercrown.block.CrownPedestalBlockEntity::new, CROWN_PEDESTAL_BLOCK.get()).build(null));

    static {
        for (CatastropheGem gem : CatastropheGem.values()) {
            CATASTROPHE_GEMS.put(gem, ITEMS.register(gem.id(), () -> new CatastropheGemItem(
                    new Item.Properties().rarity(Rarity.EPIC), gem)));
            ENHANCED_CATASTROPHE_GEMS.put(gem, ITEMS.register("enhanced_" + gem.id(), () -> new CatastropheGemItem(
                    new Item.Properties().rarity(Rarity.EPIC), gem, true)));
        }
        for (CrownWeaponKind weapon : CrownWeaponKind.values()) {
            CROWN_FORGED_WEAPONS.put(weapon, ITEMS.register(weapon.id(), weapon::createItem));
        }
        // Weapons renamed when they stopped being swords: copies in existing worlds become the new weapons.
        ITEMS.addAlias(HypercrownMod.id("celestial_edge"), HypercrownMod.id("starcaster"));
        ITEMS.addAlias(HypercrownMod.id("thunder_fang"), HypercrownMod.id("diamondback"));
        ITEMS.addAlias(HypercrownMod.id("solar_brand"), HypercrownMod.id("helioscope"));
        ITEMS.addAlias(HypercrownMod.id("shadow_scythe"), HypercrownMod.id("event_horizon"));
        ITEMS.addAlias(HypercrownMod.id("chrono_blade"), HypercrownMod.id("last_hour"));
    }

    /**
     * Original Hypercrown material; enchantability 0, no repair ingredient.
     */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> CROWN_MATERIAL = ARMOR_MATERIALS.register("hypercrown",
            () -> new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 10), 0, SoundEvents.ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.EMPTY, List.of(new ArmorMaterial.Layer(HypercrownMod.id("hypercrown"))), 5.0F, 1.0F));
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> TACTICAL_MATERIAL = ARMOR_MATERIALS.register("tactical",
            () -> new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 2), 12, SoundEvents.ARMOR_EQUIP_GOLD,
                    () -> Ingredient.of(Items.GOLD_INGOT), List.of(new ArmorMaterial.Layer(HypercrownMod.id("hypercrown"))), 0.0F, 0.0F));

    /**
     * Who forged the crown. Crowns without this (creative / commands) are "unforged".
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CrownOwner>> OWNER = COMPONENTS.register("owner",
            () -> DataComponentType.<CrownOwner>builder().persistent(CrownOwner.CODEC).networkSynchronized(CrownOwner.STREAM_CODEC).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<java.util.UUID>> CROWN_ID = COMPONENTS.register("crown_id",
            () -> DataComponentType.<java.util.UUID>builder().persistent(net.minecraft.core.UUIDUtil.CODEC)
                    .networkSynchronized(net.minecraft.core.UUIDUtil.STREAM_CODEC).build());

    public static final DeferredItem<Item> CROWN_FRAGMENT = ITEMS.register("crown_fragment",
            () -> loreItem(new Item.Properties().rarity(Rarity.RARE).fireResistant(), "tooltip.hypercrown.fragment"));
    public static final DeferredItem<Item> UNAWAKENED_CROWN = ITEMS.register("unawakened_crown",
            () -> loreItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant(), "tooltip.hypercrown.unawakened"));
    public static final DeferredItem<CrownManualItem> CROWN_MANUAL = ITEMS.register("crown_manual",
            () -> new CrownManualItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    // No .durability(...) => max damage 0 => cannot break and cannot be enchanted at a table.
    public static final DeferredItem<HypercrownItem> HYPERCROWN = ITEMS.register("hypercrown",
            () -> new HypercrownItem(CROWN_MATERIAL, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
    public static final DeferredItem<com.hooman.hypercrown.item.TacticalCrownItem> TACTICAL_CROWN = ITEMS.register("tactical_crown",
            () -> new com.hooman.hypercrown.item.TacticalCrownItem(TACTICAL_MATERIAL,
                    new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<Item> STRIDER_GEM = ITEMS.register("strider_gem", () -> new com.hooman.hypercrown.item.CrownGemItem(
            new Item.Properties().stacksTo(16).rarity(Rarity.RARE), com.hooman.hypercrown.ability.Ability.SPEED));
    public static final DeferredItem<Item> BULWARK_GEM = ITEMS.register("bulwark_gem", () -> new com.hooman.hypercrown.item.CrownGemItem(
            new Item.Properties().stacksTo(16).rarity(Rarity.RARE), com.hooman.hypercrown.ability.Ability.DAMAGE_REDUCTION));
    public static final DeferredItem<Item> EDGE_GEM = ITEMS.register("edge_gem", () -> new com.hooman.hypercrown.item.CrownGemItem(
            new Item.Properties().stacksTo(16).rarity(Rarity.RARE), com.hooman.hypercrown.ability.Ability.WEAPON_MASTERY));
    public static final DeferredItem<Item> GRAVITY_GEM = ITEMS.register("gravity_gem", () -> new com.hooman.hypercrown.item.CrownGemItem(
            new Item.Properties().stacksTo(16).rarity(Rarity.RARE), com.hooman.hypercrown.ability.Ability.KNOCKBACK_IMMUNITY));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> LEGENDARY_TAB = TABS.register("legendary_items",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.hypercrown.legendary_items"))
                    .icon(() -> new ItemStack(HYPERCROWN.get()))
                    .displayItems((params, out) -> {
                        out.accept(CROWN_FRAGMENT.get());
                        out.accept(UNAWAKENED_CROWN.get());
                        out.accept(CROWN_MANUAL.get());
                        out.accept(HYPERCROWN.get());
                        out.accept(TACTICAL_CROWN.get());
                        out.accept(STRIDER_GEM.get());
                        out.accept(BULWARK_GEM.get());
                        out.accept(EDGE_GEM.get());
                        out.accept(GRAVITY_GEM.get());
                        out.accept(CELESTIAL_FOCUSING_TABLE.get());
                        out.accept(CROWN_PEDESTAL.get());
                        CATASTROPHE_GEMS.values().forEach(gem -> out.accept(gem.get()));
                        ENHANCED_CATASTROPHE_GEMS.values().forEach(gem -> out.accept(gem.get()));
                        CROWN_FORGED_WEAPONS.values().forEach(weapon -> out.accept(weapon.get()));
                    }).build());

    /**
     * Per-player cooldowns, anchor, boss kills, etc. Survives death.
     */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<CrownPlayerData>> PLAYER_DATA = ATTACHMENTS.register("player_data",
            () -> AttachmentType.serializable(() -> new CrownPlayerData()).copyOnDeath().build());

    private static Item loreItem(Item.Properties props, String loreKey) {
        return new Item(props) {
            @Override
            public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
                tooltip.add(Component.translatable(loreKey).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
            }
        };
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        BLOCKS.register(bus);
        BLOCK_ENTITY_TYPES.register(bus);
        MENUS.register(bus);
        LOOT_MODIFIERS.register(bus);
        ARMOR_MATERIALS.register(bus);
        COMPONENTS.register(bus);
        TABS.register(bus);
        ATTACHMENTS.register(bus);
        MOB_EFFECTS.register(bus);
        ENTITY_TYPES.register(bus);
        SOUND_EVENTS.register(bus);
    }

    /** Positions of deepslate-family blocks placed by players in this chunk (they cannot drop gems). */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.hooman.hypercrown.data.PlacedBlocks>> PLACED_BLOCKS =
            ATTACHMENTS.register("placed_deepslate", () -> AttachmentType.serializable(() -> new com.hooman.hypercrown.data.PlacedBlocks()).build());
}
