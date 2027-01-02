package com.hooman.wintersmp;

import com.hooman.wintersmp.team.TeamChestBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Winter SMP's blocks and items. */
public final class WinterRegistries {
    private WinterRegistries() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(WinterSmp.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(WinterSmp.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, WinterSmp.MODID);

    public static final DeferredBlock<TeamChestBlock> TEAM_CHEST = BLOCKS.register("team_chest", () -> new TeamChestBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(22.5f, 600f).requiresCorrectToolForDrops()
                    .sound(SoundType.STONE).lightLevel(state -> 5)));
    public static final DeferredItem<BlockItem> TEAM_CHEST_ITEM = ITEMS.registerSimpleBlockItem(TEAM_CHEST);

    public static final DeferredItem<com.hooman.wintersmp.honored.DivinityItem> DIVINITAS =
            ITEMS.register("divinitas", () -> new com.hooman.wintersmp.honored.DivinityItem(
                    props().stacksTo(1).fireResistant().rarity(net.minecraft.world.item.Rarity.EPIC)));

    public static final DeferredItem<com.hooman.wintersmp.honored.ReliquaryItem> RELIQUARY =
            ITEMS.register("divine_reliquary", () -> new com.hooman.wintersmp.honored.ReliquaryItem(
                    props().stacksTo(1).fireResistant().rarity(net.minecraft.world.item.Rarity.EPIC)));

    public static final DeferredItem<com.hooman.wintersmp.honored.CrimsonKey> CRIMSON_RELIQUARY =
            ITEMS.register("crimson_reliquary", () -> new com.hooman.wintersmp.honored.CrimsonKey(
                    props().stacksTo(1).fireResistant().rarity(net.minecraft.world.item.Rarity.EPIC)));

    public static final DeferredItem<Item> ARATIX = ITEMS.registerSimpleItem("aratix",
            props().stacksTo(1).fireResistant().rarity(net.minecraft.world.item.Rarity.EPIC));
    public static final DeferredItem<Item> FRAGMENT = ITEMS.registerSimpleItem("divine_fragment", props().fireResistant());
    public static final DeferredItem<net.minecraft.world.item.SwordItem> MANDATE = ITEMS.register("heavens_mandate",
            () -> new net.minecraft.world.item.SwordItem(net.minecraft.world.item.Tiers.NETHERITE,
                    props().rarity(net.minecraft.world.item.Rarity.EPIC).fireResistant().attributes(
                            net.minecraft.world.item.SwordItem.createAttributes(net.minecraft.world.item.Tiers.NETHERITE, 3, -2.4f))));

    private static final java.util.EnumMap<com.hooman.wintersmp.mace.MaceKind, DeferredItem<com.hooman.wintersmp.mace.NamedMaceItem>> MACES =
            new java.util.EnumMap<>(com.hooman.wintersmp.mace.MaceKind.class);
    static {
        for (com.hooman.wintersmp.mace.MaceKind kind : com.hooman.wintersmp.mace.MaceKind.values())
            MACES.put(kind, ITEMS.register(kind.id, () -> new com.hooman.wintersmp.mace.NamedMaceItem(kind, new Item.Properties()
                    .rarity(net.minecraft.world.item.Rarity.EPIC).durability(kind == com.hooman.wintersmp.mace.MaceKind.FINAL_VERDICT ? 2031 : 1000)
                    .fireResistant().component(net.minecraft.core.component.DataComponents.TOOL, net.minecraft.world.item.MaceItem.createToolProperties())
                    .attributes(net.minecraft.world.item.MaceItem.createAttributes()))));
    }

    public static DeferredItem<com.hooman.wintersmp.mace.NamedMaceItem> mace(com.hooman.wintersmp.mace.MaceKind kind) {
        return MACES.get(kind);
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("wintersmp", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.wintersmp"))
            .withTabsBefore(CreativeModeTabs.SPAWN_EGGS)
            .icon(() -> new ItemStack(TEAM_CHEST_ITEM.get()))
            .displayItems((params, output) -> {
                output.accept(TEAM_CHEST_ITEM.get());
                for (com.hooman.wintersmp.mace.MaceKind kind : com.hooman.wintersmp.mace.MaceKind.values())
                    output.accept(com.hooman.wintersmp.mace.Maces.stack(kind, params.holders()));
            })
            .build());

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        // Resolve pre-.3 saves to the same item without replacing the stack or its quest binding.
        for (String old : java.util.List.of("sealed_divinity","unawakened_divinity","divine_destruction"))
            ITEMS.addAlias(WinterSmp.id(old), WinterSmp.id("divinitas"));
        ITEMS.register(modBus);
        TABS.register(modBus);
    }

    static Item.Properties props() {
        return new Item.Properties();
    }
}
