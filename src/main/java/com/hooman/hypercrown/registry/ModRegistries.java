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
    public static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, MODID);
    /** A message appearing above the hotbar ({@code client/Dialogue}). */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> DIALOGUE_CLICK = SOUND_EVENTS.register("dialogue.click",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> HELIO_CHARGE = SOUND_EVENTS.register("helio.charge",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> HELIO_IGNITE = SOUND_EVENTS.register("helio.ignite",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> HELIO_ROAR = SOUND_EVENTS.register("helio.roar",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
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
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> STAR_FLIGHT = SOUND_EVENTS.register("star.flight",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    /** Ice forcing its way up, and ice breaking (the Frost Topaz's ice, client.fx.IceFx). */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> ICE_GROW = SOUND_EVENTS.register("ice.grow",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    /** The Forging Altar's charge: a rising magical hum, played over and over through a ritual. */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> ALTAR_CHARGE = SOUND_EVENTS.register("altar.charge",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> ICE_SHATTER = SOUND_EVENTS.register("ice.shatter",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    /** Whiteout: the storm gathering, and its howl (heard inside it, client.fx.WhiteoutClient). */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> WHITEOUT_RISE = SOUND_EVENTS.register("whiteout.rise",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> WHITEOUT_WIND = SOUND_EVENTS.register("whiteout.wind",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    /** ATOMIC: the charge winding up, and the blast with its long rumble. */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> ATOMIC_CHARGE = SOUND_EVENTS.register("atomic.charge",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> ATOMIC_BLAST = SOUND_EVENTS.register("atomic.blast",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    /** The Thunder Diamond's moves: a dash as lightning, an afterimage's strike, Overdrive starting, and its shot charging and firing. */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> THUNDER_DASH = SOUND_EVENTS.register("thunder.dash",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> THUNDER_ZAP = SOUND_EVENTS.register("thunder.zap",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> OVERDRIVE_ON = SOUND_EVENTS.register("overdrive.on",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> OVERDRIVE_CHARGE = SOUND_EVENTS.register("overdrive.charge",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> OVERDRIVE_FIRE = SOUND_EVENTS.register("overdrive.fire",
            net.minecraft.sounds.SoundEvent::createVariableRangeEvent);
    /** Zero Hook's chain of ice, rattling out and back. */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> HOOK_CHAIN = SOUND_EVENTS.register("hook.chain",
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
    public static final DeferredHolder<MenuType<?>, MenuType<com.hooman.hypercrown.item.EnderBundleMenu>> ENDER_BUNDLE_MENU = MENUS.register(
            "ender_bundle", () -> IMenuTypeExtension.create(com.hooman.hypercrown.item.EnderBundleMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<com.hooman.hypercrown.block.GemReliquaryBlock.Menu>> GEM_RELIQUARY_MENU = MENUS.register(
            "gem_reliquary", () -> IMenuTypeExtension.create(com.hooman.hypercrown.block.GemReliquaryBlock.Menu::new));
    /** Ender-chest hard, so a vault of gems isn't easily dug up; it drops itself, and the gems stay with their player. */
    public static final DeferredHolder<Block, com.hooman.hypercrown.block.GemReliquaryBlock> GEM_RELIQUARY_BLOCK = BLOCKS.register("gem_reliquary",
            () -> new com.hooman.hypercrown.block.GemReliquaryBlock(BlockBehaviour.Properties.of().strength(22.5F, 600F).requiresCorrectToolForDrops()
                    .lightLevel(state -> 6).sound(net.minecraft.world.level.block.SoundType.AMETHYST)));
    public static final DeferredItem<BlockItem> GEM_RELIQUARY = ITEMS.register("gem_reliquary",
            () -> new BlockItem(GEM_RELIQUARY_BLOCK.get(), new Item.Properties().rarity(Rarity.RARE)) {
                @Override
                public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
                    tooltip.add(Component.translatable("tooltip.hypercrown.gem_reliquary").withStyle(ChatFormatting.GRAY));
                }
            });
    public static final DeferredHolder<MenuType<?>, MenuType<CelestialFocusingTableBlock.FocusingCraftingMenu>> CELESTIAL_FOCUSING_MENU = MENUS.register(
            "celestial_focusing", () -> IMenuTypeExtension.create(CelestialFocusingTableBlock.FocusingCraftingMenu::new));
    /** Which making of Glaciate's ice this is: only the one its maker has out is real; any other melts away. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> GLACIATE_ID = COMPONENTS.register("glaciate_id",
            () -> DataComponentType.<Long>builder().persistent(com.mojang.serialization.Codec.LONG)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG).build());
    /** Arrows left in a Permafrost Bow (see ability.PermafrostBow), shown as its bar. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> BOW_ARROWS = COMPONENTS.register("bow_arrows",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SOCKETED_GEMS = COMPONENTS.register("socketed_gems",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> SOCKETED_CATASTROPHE_GEM = COMPONENTS.register("socketed_catastrophe_gem",
            () -> DataComponentType.<String>builder().persistent(com.mojang.serialization.Codec.STRING)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8).build());
    /** The catastrophe gems set in a Hypercrown, in order (see CrownGems): a gem's id, with a trailing + if it was enhanced. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<String>>> CROWN_GEMS = COMPONENTS.register("crown_gems",
            () -> DataComponentType.<List<String>>builder().persistent(com.mojang.serialization.Codec.STRING.listOf(0, 16))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8.apply(net.minecraft.network.codec.ByteBufCodecs.list(16))).build());
    /** How many of each gem's later moves are unlocked in a Hypercrown (see CrownMoves.unlocked), by gem id: 0 to 3. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Map<String, Integer>>> CROWN_UNLOCKS = COMPONENTS.register("crown_unlocks",
            () -> DataComponentType.<Map<String, Integer>>builder()
                    .persistent(com.mojang.serialization.Codec.unboundedMap(com.mojang.serialization.Codec.STRING, com.mojang.serialization.Codec.intRange(0, 3)))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.map(java.util.HashMap::new,
                            net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8, net.minecraft.network.codec.ByteBufCodecs.VAR_INT, 16)).build());
    /** The passives its wearer chose to have on in a Hypercrown (see CrownGems.passivesOn), by ability key. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<String>>> CROWN_PASSIVES = COMPONENTS.register("crown_passives",
            () -> DataComponentType.<List<String>>builder().persistent(com.mojang.serialization.Codec.STRING.listOf(0, 32))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8.apply(net.minecraft.network.codec.ByteBufCodecs.list(32))).build());
    /** The gem a Hypercrown is switched to (its id): its moves are on the crown's keys, and its aura about the wearer. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> CROWN_ACTIVE_GEM = COMPONENTS.register("crown_active_gem",
            () -> DataComponentType.<String>builder().persistent(com.mojang.serialization.Codec.STRING)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8).build());
    /**
     * A Hypercrown's Hyperswap Module (see crown.Hyperswap): present once one is set in it, the moves on its slot's four
     * keys by ability key ("" for an empty key).
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<String>>> CROWN_HYPERSWAP = COMPONENTS.register("crown_hyperswap",
            () -> DataComponentType.<List<String>>builder().persistent(com.mojang.serialization.Codec.STRING.listOf(0, 4))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8.apply(net.minecraft.network.codec.ByteBufCodecs.list(4))).build());
    /** The gem whose move was used last from a Hypercrown's Hyperswap slot (its id): its aura is the one worn there. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> CROWN_HYPERSWAP_AURA = COMPONENTS.register("crown_hyperswap_aura",
            () -> DataComponentType.<String>builder().persistent(com.mojang.serialization.Codec.STRING)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.hooman.hypercrown.crown.CrownStyle>> CROWN_STYLE = COMPONENTS.register("crown_style",
            () -> DataComponentType.<com.hooman.hypercrown.crown.CrownStyle>builder().persistent(com.hooman.hypercrown.crown.CrownStyle.CODEC)
                    .networkSynchronized(com.hooman.hypercrown.crown.CrownStyle.STREAM_CODEC).build());
    /** Who first crafted this piece of gear, and when (see CraftedBy). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.hooman.hypercrown.item.CraftedBy>> CRAFTED_BY = COMPONENTS.register("crafted_by",
            () -> DataComponentType.<com.hooman.hypercrown.item.CraftedBy>builder().persistent(com.hooman.hypercrown.item.CraftedBy.CODEC)
                    .networkSynchronized(com.hooman.hypercrown.item.CraftedBy.STREAM_CODEC).build());
    /** Whose soul shard this is (see SoulShards). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.hooman.hypercrown.item.CrownOwner>> SOUL_OWNER = COMPONENTS.register("soul_owner",
            () -> DataComponentType.<com.hooman.hypercrown.item.CrownOwner>builder().persistent(com.hooman.hypercrown.item.CrownOwner.CODEC)
                    .networkSynchronized(com.hooman.hypercrown.item.CrownOwner.STREAM_CODEC).build());
    /** How many more times a soul shard can be used to track its owner. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SOUL_WHISPERS = COMPONENTS.register("soul_whispers",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.intRange(0, 1000))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    /** Marks an item lying in the world as a fallen star (see Omens), by the star's id. Taken off when it is picked up. */
    /** A Hyper Enchanted Book's three offers (enchantment ids), kept until one is picked or they are drawn again. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<net.minecraft.resources.ResourceLocation>>> HYPER_OFFERS = COMPONENTS.register("hyper_offers",
            () -> DataComponentType.<List<net.minecraft.resources.ResourceLocation>>builder().persistent(net.minecraft.resources.ResourceLocation.CODEC.listOf()).build());
    /** Marks a piece of netherite armour as the world's one of its kind (uniqueNetheriteArmor), so losing it frees the slot. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> WORLD_NETHERITE = COMPONENTS.register("world_netherite",
            () -> DataComponentType.<Boolean>builder().persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL).build());
    /** Marks an enchanted book as a Hyper Enchanted Book's, so an anvil keeps its level past the cap. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> HYPER_BOOK = COMPONENTS.register("hyper_book",
            () -> DataComponentType.<Boolean>builder().persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<java.util.UUID>> STARFALL_CACHE = COMPONENTS.register("starfall_cache",
            () -> DataComponentType.<java.util.UUID>builder().persistent(net.minecraft.core.UUIDUtil.CODEC)
                    .networkSynchronized(net.minecraft.core.UUIDUtil.STREAM_CODEC).build());
    /** A piece of the Old King's Regalia that still has to be mended before it can be worn. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> RELIC_BROKEN = COMPONENTS.register("relic_broken",
            () -> DataComponentType.<Boolean>builder().persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL).build());
    /** A catastrophe gem's quality tier (see GemQuality): 3 Pristine down to 0 Dormant. Absent means Pristine. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GEM_QUALITY = COMPONENTS.register("gem_quality",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.intRange(0, 3))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    /** Which bound gem this is, and which copy of it is genuine (see GemIdentity and GemLedger). Synced, so creative edits keep it. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.hooman.hypercrown.gem.GemIdentity>> GEM_IDENTITY =
            COMPONENTS.register("gem_identity", () -> DataComponentType.<com.hooman.hypercrown.gem.GemIdentity>builder()
                    .persistent(com.hooman.hypercrown.gem.GemIdentity.CODEC).networkSynchronized(com.hooman.hypercrown.gem.GemIdentity.STREAM_CODEC).build());
    /** A bound single-use gem (Time Quartz) whose ultimate has been spent; it stays its owner's, without its ultimate. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> GEM_SPENT = COMPONENTS.register("gem_spent",
            () -> DataComponentType.<Boolean>builder().persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL).build());
    /** Who the gem socketed into this tool belonged to: only they get its procs. Absent on sockets made before ownership. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.hooman.hypercrown.item.CrownOwner>> SOCKETED_GEM_OWNER =
            COMPONENTS.register("socketed_gem_owner", () -> DataComponentType.<com.hooman.hypercrown.item.CrownOwner>builder()
                    .persistent(com.hooman.hypercrown.item.CrownOwner.CODEC).networkSynchronized(com.hooman.hypercrown.item.CrownOwner.STREAM_CODEC).build());
    /** Present (true) when the socketed gem was an enhanced gem: 1.25x proc strength, 0.8x proc cooldown. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> SOCKETED_GEM_ENHANCED = COMPONENTS.register("socketed_gem_enhanced",
            () -> DataComponentType.<Boolean>builder().persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL).build());

    public static final Map<CatastropheGem, DeferredItem<CatastropheGemItem>> CATASTROPHE_GEMS = new EnumMap<>(CatastropheGem.class);
    public static final Map<CatastropheGem, DeferredItem<CatastropheGemItem>> ENHANCED_CATASTROPHE_GEMS = new EnumMap<>(CatastropheGem.class);
    public static final Map<CrownWeaponKind, DeferredItem<Item>> CROWN_FORGED_WEAPONS = new EnumMap<>(CrownWeaponKind.class);
    public static final Map<com.hooman.hypercrown.relic.Artifact, DeferredItem<com.hooman.hypercrown.relic.ArtifactItem>> ARTIFACTS =
            new EnumMap<>(com.hooman.hypercrown.relic.Artifact.class);
    public static final Map<com.hooman.hypercrown.relic.RegaliaItem.Piece, DeferredItem<com.hooman.hypercrown.relic.RegaliaItem>> REGALIA =
            new EnumMap<>(com.hooman.hypercrown.relic.RegaliaItem.Piece.class);
    /** The Old King's Regalia: netherite's protection, drawn as netherite. */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> REGALIA_MATERIAL = ARMOR_MATERIALS.register("old_kings_regalia",
            () -> new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 3, ArmorItem.Type.CHESTPLATE, 8, ArmorItem.Type.LEGGINGS, 6, ArmorItem.Type.BOOTS, 3), 0,
                    SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.EMPTY,
                    List.of(new ArmorMaterial.Layer(net.minecraft.resources.ResourceLocation.withDefaultNamespace("netherite"))), 3.0F, 0.1F));
    public static final DeferredItem<com.hooman.hypercrown.soul.SoulShardItem> SOUL_SHARD = ITEMS.register("soul_shard",
            () -> new com.hooman.hypercrown.soul.SoulShardItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE).fireResistant()));
    /** The pocket dimension's floor (its only terrain): solid, unbreakable and drawn as nothing; no item. */
    public static final DeferredHolder<Block, com.hooman.hypercrown.pocket.PocketFloorBlock> POCKET_FLOOR = BLOCKS.register("pocket_floor",
            com.hooman.hypercrown.pocket.PocketFloorBlock::new);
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
    /** Glaciate's ice weapons and shield (made by the move, never found or crafted; see ability.Glaciate). */
    public static final DeferredItem<com.hooman.hypercrown.item.GlaciateItem> ICE_HAMMER = ITEMS.register("ice_hammer",
            () -> com.hooman.hypercrown.item.GlaciateItem.create(com.hooman.hypercrown.ability.Glaciate.Form.HAMMER));
    public static final DeferredItem<com.hooman.hypercrown.item.GlaciateItem> ICE_SPEAR = ITEMS.register("ice_spear",
            () -> com.hooman.hypercrown.item.GlaciateItem.create(com.hooman.hypercrown.ability.Glaciate.Form.SPEAR));
    public static final DeferredItem<com.hooman.hypercrown.item.GlaciateItem> ICE_SHIELD = ITEMS.register("ice_shield",
            () -> com.hooman.hypercrown.item.GlaciateItem.create(com.hooman.hypercrown.ability.Glaciate.Form.SHIELD));
    /** The Permafrost Bow (made by the move, never found or crafted; see ability.PermafrostBow). */
    public static final DeferredItem<com.hooman.hypercrown.item.PermafrostBowItem> PERMAFROST_BOW = ITEMS.register("permafrost_bow",
            com.hooman.hypercrown.item.PermafrostBowItem::new);
    public static final DeferredItem<Item> SINGULARITY_MISSILE = ITEMS.register("singularity_missile", () -> new Item(new Item.Properties().stacksTo(16)));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.hooman.hypercrown.entity.ThrownFrostmaw>> THROWN_FROSTMAW =
            ENTITY_TYPES.register("thrown_frostmaw", () -> net.minecraft.world.entity.EntityType.Builder
                    .<com.hooman.hypercrown.entity.ThrownFrostmaw>of(com.hooman.hypercrown.entity.ThrownFrostmaw::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(4).updateInterval(20).build("thrown_frostmaw"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.hooman.hypercrown.entity.FrostArrow>> FROST_ARROW =
            ENTITY_TYPES.register("frost_arrow", () -> net.minecraft.world.entity.EntityType.Builder
                    .<com.hooman.hypercrown.entity.FrostArrow>of(com.hooman.hypercrown.entity.FrostArrow::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(8).updateInterval(1).build("frost_arrow"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.hooman.hypercrown.entity.SingularityMissile>> MISSILE =
            ENTITY_TYPES.register("singularity_missile", () -> net.minecraft.world.entity.EntityType.Builder
                    .<com.hooman.hypercrown.entity.SingularityMissile>of(com.hooman.hypercrown.entity.SingularityMissile::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(16).updateInterval(1).build("singularity_missile"));
    /** Star Wheel's spinning star (see entity.StarWheelEntity): its flight is the server's, sent every tick. */
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.hooman.hypercrown.entity.StarWheelEntity>> STAR_WHEEL =
            ENTITY_TYPES.register("star_wheel", () -> net.minecraft.world.entity.EntityType.Builder
                    .<com.hooman.hypercrown.entity.StarWheelEntity>of(com.hooman.hypercrown.entity.StarWheelEntity::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(1.0f, 1.0f).clientTrackingRange(8).updateInterval(1).noSave().build("star_wheel"));
    /** An Ender Pearl fired from the Event Horizon (see entity.HorizonPearl). */
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.hooman.hypercrown.entity.HorizonPearl>> HORIZON_PEARL =
            ENTITY_TYPES.register("horizon_pearl", () -> net.minecraft.world.entity.EntityType.Builder
                    .<com.hooman.hypercrown.entity.HorizonPearl>of(com.hooman.hypercrown.entity.HorizonPearl::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.25f, 0.25f).clientTrackingRange(8).updateInterval(1).build("horizon_pearl"));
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
        for (com.hooman.hypercrown.relic.Artifact artifact : com.hooman.hypercrown.relic.Artifact.values())
            ARTIFACTS.put(artifact, ITEMS.register(artifact.id(), () -> new com.hooman.hypercrown.relic.ArtifactItem(
                    new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant(), artifact)));
        for (com.hooman.hypercrown.relic.RegaliaItem.Piece piece : com.hooman.hypercrown.relic.RegaliaItem.Piece.values())
            REGALIA.put(piece, ITEMS.register(piece.id(), () -> new com.hooman.hypercrown.relic.RegaliaItem(REGALIA_MATERIAL, piece,
                    new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant())));
        // Weapons renamed when they stopped being swords: copies in existing worlds become the new weapons.
        ITEMS.addAlias(HypercrownMod.id("celestial_edge"), HypercrownMod.id("starcaster"));
        ITEMS.addAlias(HypercrownMod.id("thunder_fang"), HypercrownMod.id("diamondback"));
        ITEMS.addAlias(HypercrownMod.id("solar_brand"), HypercrownMod.id("helioscope"));
        ITEMS.addAlias(HypercrownMod.id("shadow_scythe"), HypercrownMod.id("event_horizon"));
        ITEMS.addAlias(HypercrownMod.id("chrono_blade"), HypercrownMod.id("last_hour"));
        // The crown is crafted directly now: an old Unawakened Crown is a crafted Hypercrown, an old fragment an Apex Core.
        ITEMS.addAlias(HypercrownMod.id("unawakened_crown"), HypercrownMod.id("hypercrown"));
        ITEMS.addAlias(HypercrownMod.id("crown_fragment"), HypercrownMod.id("apex_core"));
    }

    /**
     * The Hypercrown's material: a netherite helmet's protection, no more. What else the crown gives comes from its gems.
     * Enchantability 0, no repair ingredient.
     */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> CROWN_MATERIAL = ARMOR_MATERIALS.register("hypercrown",
            () -> new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 3), 0, SoundEvents.ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.EMPTY, List.of(new ArmorMaterial.Layer(HypercrownMod.id("hypercrown"))), 3.0F, 0.1F));
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> TACTICAL_MATERIAL = ARMOR_MATERIALS.register("tactical",
            () -> new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 2), 12, SoundEvents.ARMOR_EQUIP_GOLD,
                    () -> Ingredient.of(Items.GOLD_INGOT), List.of(new ArmorMaterial.Layer(HypercrownMod.id("hypercrown"))), 0.0F, 0.0F));

    /**
     * Who forged the crown. Crowns without this (creative / commands) are "unforged".
     */
    /** Whose things a filled Ender Bundle holds (only they get them back where they were). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CrownOwner>> BUNDLE_OWNER = COMPONENTS.register("bundle_owner",
            () -> DataComponentType.<CrownOwner>builder().persistent(CrownOwner.CODEC).networkSynchronized(CrownOwner.STREAM_CODEC).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CrownOwner>> OWNER = COMPONENTS.register("owner",
            () -> DataComponentType.<CrownOwner>builder().persistent(CrownOwner.CODEC).networkSynchronized(CrownOwner.STREAM_CODEC).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<java.util.UUID>> CROWN_ID = COMPONENTS.register("crown_id",
            () -> DataComponentType.<java.util.UUID>builder().persistent(net.minecraft.core.UUIDUtil.CODEC)
                    .networkSynchronized(net.minecraft.core.UUIDUtil.STREAM_CODEC).build());

    /** What the Elder Guardian leaves behind: one of the three boss drops an Apex Core is fused from. */
    public static final DeferredItem<Item> ABYSSAL_EYE = ITEMS.register("abyssal_eye",
            () -> loreItem(new Item.Properties().rarity(Rarity.RARE).fireResistant(), "tooltip.hypercrown.abyssal_eye"));
    /** What the Warden leaves behind. */
    public static final DeferredItem<Item> SCULK_HEART = ITEMS.register("sculk_heart",
            () -> loreItem(new Item.Properties().rarity(Rarity.RARE).fireResistant(), "tooltip.hypercrown.sculk_heart"));
    /** A Nether Star, an Abyssal Eye and a Sculk Heart fused: the heart of endgame crafting, the Hypercrown first of all. */
    public static final DeferredItem<Item> APEX_CORE = ITEMS.register("apex_core",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()) {
                @Override public boolean isFoil(ItemStack stack) { return true; }
                @Override
                public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
                    tooltip.add(Component.translatable("tooltip.hypercrown.apex_core").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
                }
            });
    /** Crown Upgraders I, II and III: each unlocks a crown gem's next move (its second, third and fourth). */
    public static final List<DeferredItem<com.hooman.hypercrown.item.CrownUpgraderItem>> CROWN_UPGRADERS = List.of(
            ITEMS.register("crown_upgrader_1", () -> new com.hooman.hypercrown.item.CrownUpgraderItem(1,
                    new Item.Properties().stacksTo(16).rarity(Rarity.RARE))),
            ITEMS.register("crown_upgrader_2", () -> new com.hooman.hypercrown.item.CrownUpgraderItem(2,
                    new Item.Properties().stacksTo(16).rarity(Rarity.EPIC).fireResistant())),
            ITEMS.register("crown_upgrader_3", () -> new com.hooman.hypercrown.item.CrownUpgraderItem(3,
                    new Item.Properties().stacksTo(16).rarity(Rarity.EPIC).fireResistant())));

    /** The Hyperswap Module: set into a Hypercrown, it adds a slot to the gem bar whose keys hold moves of any of its gems. */
    public static final DeferredItem<com.hooman.hypercrown.item.HyperswapModuleItem> HYPERSWAP_MODULE = ITEMS.register("hyperswap_module",
            () -> new com.hooman.hypercrown.item.HyperswapModuleItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    /** The cards a Tracker Tablet shows on its radar (by card id); without it, the crown and the egg. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<String>>> TRACKER_PINS = COMPONENTS.register("tracker_pins",
            () -> DataComponentType.<List<String>>builder().persistent(com.mojang.serialization.Codec.STRING.listOf())
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8.apply(net.minecraft.network.codec.ByteBufCodecs.list())).build());

    /** The Tracker Tablet: held, it shows the crown's and the Dragon Egg's bars; used, a screen with where they are. */
    public static final DeferredItem<com.hooman.hypercrown.item.TrackerTabletItem> TRACKER_TABLET = ITEMS.register("tracker_tablet",
            () -> new com.hooman.hypercrown.item.TrackerTabletItem(new Item.Properties().stacksTo(1)));

    /** The Forging Altar: the centre of the world's spawn platform, where forged weapons are made. It can't be broken or moved. */
    public static final DeferredHolder<Block, com.hooman.hypercrown.block.ForgingAltarBlock> FORGING_ALTAR_BLOCK = BLOCKS.register(
            "forging_altar", () -> new com.hooman.hypercrown.block.ForgingAltarBlock(BlockBehaviour.Properties.of()
                    .strength(-1F, 3600000F).noLootTable().lightLevel(state -> 10)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)
                    .sound(net.minecraft.world.level.block.SoundType.ANVIL)));
    public static final DeferredItem<BlockItem> FORGING_ALTAR = ITEMS.register("forging_altar",
            () -> new BlockItem(FORGING_ALTAR_BLOCK.get(), new Item.Properties().rarity(Rarity.EPIC)));
    public static final DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>, net.minecraft.world.level.block.entity.BlockEntityType<com.hooman.hypercrown.block.ForgingAltarBlockEntity>> FORGING_ALTAR_ENTITY =
            BLOCK_ENTITY_TYPES.register("forging_altar", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(com.hooman.hypercrown.block.ForgingAltarBlockEntity::new, FORGING_ALTAR_BLOCK.get()).build(null));

    /** The Ender Bundle: carried empty, it catches everything you carry when you die. */
    public static final DeferredItem<com.hooman.hypercrown.item.EnderBundleItem> ENDER_BUNDLE = ITEMS.register("ender_bundle",
            () -> new com.hooman.hypercrown.item.EnderBundleItem(new Item.Properties().stacksTo(1).fireResistant()));

    /** A neon glow on an armor piece's trim, and its pattern (see {@link com.hooman.hypercrown.trim.TrimGlow}). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.hooman.hypercrown.trim.TrimGlow>> TRIM_GLOW = COMPONENTS.register("trim_glow",
            () -> DataComponentType.<com.hooman.hypercrown.trim.TrimGlow>builder().persistent(com.hooman.hypercrown.trim.TrimGlow.CODEC)
                    .networkSynchronized(com.hooman.hypercrown.trim.TrimGlow.STREAM_CODEC).build());
    /** A name in neon, rainbow or one colour: see {@link com.hooman.hypercrown.name.NameStyle}. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.hooman.hypercrown.name.NameStyle>> NAME_STYLE = COMPONENTS.register("name_style",
            () -> DataComponentType.<com.hooman.hypercrown.name.NameStyle>builder().persistent(com.hooman.hypercrown.name.NameStyle.CODEC)
                    .networkSynchronized(com.hooman.hypercrown.name.NameStyle.STREAM_CODEC).build());
    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>, com.hooman.hypercrown.trim.TrimGlowRecipe.Serializer> TRIM_GLOW_RECIPE =
            RECIPE_SERIALIZERS.register("trim_glow", com.hooman.hypercrown.trim.TrimGlowRecipe.Serializer::new);
    /** The ingredient of the Prismatic trim material, whose colour runs through the rainbow. */
    public static final DeferredItem<Item> PRISMATIC_SHARD = ITEMS.register("prismatic_shard", () -> new Item(new Item.Properties().rarity(Rarity.UNCOMMON)));

    /** The Crown Upgrader of a tier (1 to 3). */
    public static Item upgrader(int tier) {
        return CROWN_UPGRADERS.get(Math.max(1, Math.min(3, tier)) - 1).get();
    }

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
                        out.accept(ABYSSAL_EYE.get());
                        out.accept(SCULK_HEART.get());
                        out.accept(APEX_CORE.get());
                        out.accept(CROWN_MANUAL.get());
                        out.accept(HYPERCROWN.get());
                        CROWN_UPGRADERS.forEach(upgrader -> out.accept(upgrader.get()));
                        out.accept(HYPERSWAP_MODULE.get());
                        out.accept(TRACKER_TABLET.get());
                        out.accept(ENDER_BUNDLE.get());
                        out.accept(PRISMATIC_SHARD.get());
                        out.accept(FORGING_ALTAR.get());
                        out.accept(TACTICAL_CROWN.get());
                        out.accept(STRIDER_GEM.get());
                        out.accept(BULWARK_GEM.get());
                        out.accept(EDGE_GEM.get());
                        out.accept(GRAVITY_GEM.get());
                        out.accept(CELESTIAL_FOCUSING_TABLE.get());
                        out.accept(CROWN_PEDESTAL.get());
                        out.accept(GEM_RELIQUARY.get());
                        CATASTROPHE_GEMS.values().forEach(gem -> out.accept(gem.get()));
                        ENHANCED_CATASTROPHE_GEMS.values().forEach(gem -> out.accept(gem.get()));
                        CROWN_FORGED_WEAPONS.values().forEach(weapon -> out.accept(weapon.get()));
                        out.accept(SINGULARITY_MISSILE.get());
                        out.accept(SOUL_SHARD.get());
                        ARTIFACTS.values().forEach(artifact -> out.accept(artifact.get()));
                        for (var piece : com.hooman.hypercrown.relic.RegaliaItem.Piece.values())
                            out.accept(com.hooman.hypercrown.relic.RegaliaItem.create(piece, params.holders(), true));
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
        RECIPE_SERIALIZERS.register(bus);
    }

    /** Positions of deepslate-family blocks placed by players in this chunk (they cannot drop gems). */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.hooman.hypercrown.data.PlacedBlocks>> PLACED_BLOCKS =
            ATTACHMENTS.register("placed_deepslate", () -> AttachmentType.serializable(() -> new com.hooman.hypercrown.data.PlacedBlocks()).build());
}
