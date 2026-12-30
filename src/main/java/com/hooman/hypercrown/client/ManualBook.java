package com.hooman.hypercrown.client;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.command.CommandGuide;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemPowers;
import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the Crown Field Manual says, organised into chapters of pages. Gem and weapon pages are built from the same
 * numbers and text the game uses, so they can't drift from it. Every item the mod adds opens a page: that map is what
 * the manual key uses ({@link #pageFor}). Built fresh each time the manual opens, so key bindings shown are current.
 */
public final class ManualBook {
    private ManualBook() {}

    /** A chapter: its pages, in order, under a title, colour and icon. */
    public record Chapter(String id, int color, ItemStack icon, List<Page> pages) {
        public Component title() { return Component.translatable("manual.chapter." + id); }
    }

    /** A page: its title and icon, what it shows, and which items open it. */
    public record Page(String id, Component title, ItemStack icon, List<Block> blocks, List<Item> items) {}

    /** One piece of a page, laid out top to bottom. */
    public sealed interface Block permits Heading, Text, Facts, Recipe, Flow, Commands {}
    /** A coloured sub-heading. */
    public record Heading(Component text, int color) implements Block {}
    /** A paragraph. */
    public record Text(Component text) implements Block {}
    /** Label and value lines. */
    public record Facts(List<Component[]> rows) implements Block {}
    /** A 3x3 crafting grid and its result. */
    public record Recipe(List<ItemStack> grid, ItemStack result, Component station) implements Block {}
    /** Items in a row joined by symbols: an action ("use on"), or a combination ("+", then "=" the result). */
    public record Flow(List<ItemStack> items, List<String> joins, Component caption) implements Block {}
    /** Commands, each with what it does. Clicking one puts {@code fill} in the chat box, ready to finish and send. */
    public record Commands(List<Command> rows) implements Block {}
    public record Command(String usage, String fill, Component what) {}

    public static final int GOLD = 0xFFE9B95E, CYAN = 0xFF78D9E8, VIOLET = 0xFFC9A5FF, GREEN = 0xFF9BE7C2, ORANGE = 0xFFF0A765, ROSE = 0xFFF58BA8, OP = 0xFFF27A6B, PRISM = 0xFFE58BFF;

    private static Component tr(String key, Object... args) { return Component.translatable(key, args); }
    private static Text text(String key, Object... args) { return new Text(tr(key, args)); }
    private static Heading heading(String key, int color, Object... args) { return new Heading(tr(key, args), color); }
    private static ItemStack stack(Item item) { return new ItemStack(item); }
    /** A page's blocks from the command guide: an optional opening paragraph, then the commands, broken by headings. */
    private static Block[] guide(@org.jetbrains.annotations.Nullable Block first, List<CommandGuide.Row> rows) {
        List<Block> blocks = new ArrayList<>();
        if (first != null) blocks.add(first);
        List<Command> run = new ArrayList<>();
        for (CommandGuide.Row row : rows) {
            if (row.heading()) {
                if (!run.isEmpty()) blocks.add(new Commands(List.copyOf(run)));
                run.clear();
                blocks.add(heading("manual.heading.commands_" + row.usage(), OP));
            } else {
                run.add(new Command(row.usage(), CommandGuide.fill(row.usage()), tr("manual.command." + row.id())));
            }
        }
        if (!run.isEmpty()) blocks.add(new Commands(List.copyOf(run)));
        return blocks.toArray(Block[]::new);
    }

    private static final Map<String, java.util.function.Supplier<ItemStack>> OP_ICONS = Map.of(
            "op_crown", () -> stack(ModRegistries.HYPERCROWN.get()), "op_forging", () -> stack(Items.ANVIL),
            "op_players", () -> stack(Items.PLAYER_HEAD), "op_cooldowns", () -> stack(Items.CLOCK),
            "op_omens", () -> stack(Items.OMINOUS_BOTTLE), "op_bans", () -> stack(Items.BARRIER),
            "op_dev", () -> stack(Items.STRUCTURE_BLOCK));

    /** Whether this player may use operator commands (permission level 2): only then is the operator chapter shown. */
    public static boolean operator() {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        return player != null && player.hasPermissions(2);
    }

    private static Page page(String id, ItemStack icon, List<Item> items, Block... blocks) {
        return new Page(id, tr("manual.page.title." + id), icon, List.of(blocks), items);
    }

    public static List<Chapter> chapters() {
        List<Chapter> chapters = new ArrayList<>();
        chapters.add(new Chapter("start", GOLD, stack(ModRegistries.CROWN_MANUAL.get()), List.of(
                page("welcome", stack(ModRegistries.CROWN_MANUAL.get()), List.of(ModRegistries.CROWN_MANUAL.get()),
                        text("manual.hypercrown.welcome"), heading("manual.heading.manual_key", GOLD), text("manual.hypercrown.manual_key", key(ClientSetup.MANUAL_PAGE))),
                page("keys", stack(Items.OAK_SIGN), List.of(), keys(), text("manual.hypercrown.keys_note")),
                page("starter", CatastropheGem.CELESTIAL_SAPPHIRE.stack(), List.of(), text("manual.hypercrown.starter")))));

        chapters.add(new Chapter("crown", GOLD, stack(ModRegistries.HYPERCROWN.get()), List.of(
                crownGemsPage(),
                page("forging", stack(ModRegistries.APEX_CORE.get()), List.of(ModRegistries.APEX_CORE.get(), ModRegistries.ABYSSAL_EYE.get(), ModRegistries.SCULK_HEART.get()),
                        text("manual.hypercrown.forging"), new Flow(List.of(stack(Items.NETHER_STAR), stack(ModRegistries.ABYSSAL_EYE.get()),
                                stack(ModRegistries.SCULK_HEART.get()), stack(ModRegistries.APEX_CORE.get())), List.of("+", "+", "="), tr("manual.crafting_table"))),
                page("assembly", stack(Items.NETHERITE_INGOT), List.of(),
                        text("manual.hypercrown.assembly"), new Recipe(crownGrid(), stack(ModRegistries.HYPERCROWN.get()), tr("manual.crafting_table"))),
                page("awakening", stack(Items.DRAGON_EGG), List.of(Items.DRAGON_EGG),
                        text("manual.hypercrown.awakening", config(HypercrownConfig.AWAKEN_GEMS, 3), config(HypercrownConfig.RITUAL_XP_LEVELS, 30),
                                config(HypercrownConfig.UNAWAKENED_SOCKETS, 3)),
                        new Flow(List.of(stack(ModRegistries.HYPERCROWN.get()), stack(Items.DRAGON_EGG), stack(ModRegistries.HYPERCROWN.get())),
                                List.of("›", "="), tr("manual.ritual.caption"))),
                page("controls", stack(Items.OAK_SIGN), List.of(), text("manual.hypercrown.controls", key(ClientSetup.MOVE_1), key(ClientSetup.MOVE_2),
                        key(ClientSetup.MOVE_3), key(ClientSetup.MOVE_4), key(ClientSetup.FORGE), key(ClientSetup.ATELIER), key(ClientSetup.GEM_SWITCH), key(ClientSetup.GEM_REORDER))),
                activePowersPage(),
                passivePowersPage(),
                page("atelier", stack(Items.BRUSH), List.of(), text("manual.hypercrown.atelier", key(ClientSetup.ATELIER))))));

        chapters.add(new Chapter("contest", ROSE, stack(ModRegistries.CROWN_PEDESTAL.get()), List.of(
                page("contest_rules", stack(Items.DRAGON_EGG), List.of(), text("manual.hypercrown.contest_rules")),
                page("contest_winning", stack(Items.CLOCK), List.of(), text("manual.hypercrown.contest_winning")),
                page("contest_pedestal", stack(ModRegistries.CROWN_PEDESTAL.get()), List.of(ModRegistries.CROWN_PEDESTAL.get()),
                        text("manual.hypercrown.contest_pedestal"), new Recipe(pedestalGrid(), stack(ModRegistries.CROWN_PEDESTAL.get()), tr("manual.crafting_table"))),
                page("contest_ward", stack(Items.SHIELD), List.of(), text("manual.hypercrown.contest_ward")),
                page("contest_seasons", stack(Items.GOLDEN_HELMET), List.of(), text("manual.hypercrown.contest_seasons")),
                page("tracker_tablet", stack(ModRegistries.TRACKER_TABLET.get()), List.of(ModRegistries.TRACKER_TABLET.get()),
                        text("manual.hypercrown.tracker_tablet"), new Recipe(tabletGrid(), stack(ModRegistries.TRACKER_TABLET.get()), tr("manual.crafting_table"))))));

        chapters.add(new Chapter("tactics", ORANGE, stack(ModRegistries.TACTICAL_CROWN.get()), List.of(
                page("tactics_powers", stack(ModRegistries.TACTICAL_CROWN.get()), List.of(ModRegistries.TACTICAL_CROWN.get()),
                        text("manual.hypercrown.tactics_overview"), text("manual.tactics.hyperstep"), text("manual.tactics.momentum"), text("manual.tactics.hyperbreak"),
                        text("manual.tactics.guard"), text("manual.tactics.awareness")),
                page("gems", stack(ModRegistries.STRIDER_GEM.get()), List.of(ModRegistries.STRIDER_GEM.get(), ModRegistries.BULWARK_GEM.get(),
                        ModRegistries.EDGE_GEM.get(), ModRegistries.GRAVITY_GEM.get()), text("manual.tactics.gems")))));

        List<Page> gems = new ArrayList<>(List.of(
                page("gem_layers", CatastropheGem.CELESTIAL_SAPPHIRE.stack(), List.of(), text("manual.hypercrown.gem_layers")),
                page("gem_ownership", stack(Items.DIAMOND_BLOCK), List.of(), text("manual.hypercrown.gem_ownership"), qualityTable()),
                page("catastrophe_gems", stack(Items.DEEPSLATE), List.of(), text("manual.hypercrown.catastrophe_gems")),
                page("catastrophe_gem_crafting", stack(ModRegistries.CELESTIAL_FOCUSING_TABLE.get()), List.of(ModRegistries.CELESTIAL_FOCUSING_TABLE.get()),
                        text("manual.hypercrown.catastrophe_gem_crafting"), new Recipe(focusingGrid(), stack(ModRegistries.CELESTIAL_FOCUSING_TABLE.get()), tr("manual.crafting_table"))),
                page("gem_reliquary", stack(ModRegistries.GEM_RELIQUARY.get()), List.of(ModRegistries.GEM_RELIQUARY.get()),
                        text("manual.hypercrown.gem_reliquary"), new Recipe(reliquaryGrid(), stack(ModRegistries.GEM_RELIQUARY.get()), tr("manual.crafting_table"))),
                page("gem_trading", stack(Items.EMERALD), List.of(), text("manual.hypercrown.gem_trading"))));
        for (CatastropheGem gem : CatastropheGem.values()) gems.add(gemPage(gem));
        chapters.add(new Chapter("gems", CYAN, CatastropheGem.FROST_TOPAZ.stack(), gems));

        chapters.add(new Chapter("relics", ROSE, stack(ModRegistries.SOUL_SHARD.get()), relicPages()));

        int dropMinutes = com.hooman.hypercrown.config.HypercrownConfig.SPEC.isLoaded() ? com.hooman.hypercrown.config.HypercrownConfig.DEATH_DROPS_MINUTES.get() : 15;
        chapters.add(new Chapter("server", GREEN, stack(Items.BARRIER), List.of(
                page("bans", stack(Items.BARRIER), List.of(), text("manual.hypercrown.bans", key(ClientSetup.BAN_BOARD))),
                page("ban_rules", stack(Items.WRITABLE_BOOK), List.of(), text("manual.hypercrown.ban_rules")),
                page("crafted_by", stack(Items.CRAFTING_TABLE), List.of(), text("manual.hypercrown.crafted_by")),
                page("death_drops", stack(Items.TOTEM_OF_UNDYING), List.of(), text("manual.hypercrown.death_drops", dropMinutes)),
                page("netherite", stack(Items.NETHERITE_CHESTPLATE), List.of(), text("manual.hypercrown.netherite")),
                page("gems_wake", stack(Items.NETHERRACK), List.of(), text("manual.hypercrown.gems_wake")),
                page("ender_bundle", stack(ModRegistries.ENDER_BUNDLE.get()), List.of(ModRegistries.ENDER_BUNDLE.get()),
                        text("manual.hypercrown.ender_bundle"), new Recipe(bundleGrid(), stack(ModRegistries.ENDER_BUNDLE.get()), tr("manual.crafting_table"))),
                page("commands", stack(Items.WRITABLE_BOOK), List.of(), guide(text("manual.hypercrown.commands"), CommandGuide.PLAYERS)))));

        List<Page> weapons = new ArrayList<>(List.of(com.hooman.hypercrown.quest.ForgingQuests.enabled()
                ? page("forging_altar", stack(ModRegistries.FORGING_ALTAR.get()), List.of(ModRegistries.FORGING_ALTAR.get()),
                        text("manual.hypercrown.forging_altar"), heading("manual.weapon.ritual", GOLD), text("manual.hypercrown.forging_ritual"))
                : page("crown_forge", stack(Items.ANVIL), List.of(), text("manual.hypercrown.forge_intro"))));
        for (CrownWeaponKind kind : CrownWeaponKind.values()) weapons.add(weaponPage(kind));
        chapters.add(new Chapter("weapons", VIOLET, CrownWeaponKind.APOCALYPSE_BLADE.outputStack(), weapons));

        chapters.add(new Chapter("style", PRISM, stack(ModRegistries.PRISMATIC_SHARD.get()), stylePages()));

        // Operators only: what every operator command does.
        if (operator()) {
            List<Page> pages = new ArrayList<>(List.of(page("op_about", stack(Items.COMMAND_BLOCK), List.of(), text("manual.hypercrown.op_about"))));
            for (var entry : CommandGuide.OPERATORS) pages.add(page(entry.getKey(), OP_ICONS.get(entry.getKey()).get(), List.of(), guide(null, entry.getValue())));
            chapters.add(new Chapter("operator", OP, stack(Items.COMMAND_BLOCK), pages));
        }
        return chapters;
    }

    // ------------------------------------------------------------------ built pages

    /** Neon trims, the Prismatic Shard and neon names: how to make each, at which block. */
    private static List<Page> stylePages() {
        ItemStack plainChest = stack(Items.IRON_CHESTPLATE), glowingChest = plainChest.copy(), shardChest = plainChest.copy();
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level != null) {
            var materials = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_MATERIAL);
            var patterns = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_PATTERN);
            var silence = patterns.get(net.minecraft.world.item.armortrim.TrimPatterns.SILENCE);
            var diamond = materials.get(net.minecraft.world.item.armortrim.TrimMaterials.DIAMOND);
            var prismatic = materials.get(com.hooman.hypercrown.trim.TrimGlow.PRISMATIC);
            if (silence.isPresent() && diamond.isPresent()) {
                plainChest.set(net.minecraft.core.component.DataComponents.TRIM, new net.minecraft.world.item.armortrim.ArmorTrim(diamond.get(), silence.get()));
                glowingChest = plainChest.copy();
                glowingChest.set(ModRegistries.TRIM_GLOW.get(), com.hooman.hypercrown.trim.TrimGlow.STEADY);
            }
            if (silence.isPresent() && prismatic.isPresent())
                shardChest.set(net.minecraft.core.component.DataComponents.TRIM, new net.minecraft.world.item.armortrim.ArmorTrim(prismatic.get(), silence.get()));
        }
        ItemStack sword = stack(Items.DIAMOND_SWORD), rainbowSword = sword.copy();
        rainbowSword.set(ModRegistries.NAME_STYLE.get(), com.hooman.hypercrown.name.NameStyle.RAINBOW);
        ItemStack shard = stack(ModRegistries.PRISMATIC_SHARD.get());

        List<Component[]> glows = new ArrayList<>();
        for (com.hooman.hypercrown.trim.TrimGlow glow : com.hooman.hypercrown.trim.TrimGlow.values())
            glows.add(new Component[]{glow.ingredient().getDescription(), tr("manual.style.glow." + glow.getSerializedName())});
        glows.add(new Component[]{Items.INK_SAC.getDescription(), tr("manual.style.glow.remove")});

        List<Component[]> names = new ArrayList<>();
        names.add(new Component[]{shard.getHoverName(), tr("manual.style.name.rainbow")});
        names.add(new Component[]{tr("manual.style.name.any_dye"), tr("manual.style.name.dye")});
        names.add(new Component[]{Items.INK_SAC.getDescription(), tr("manual.style.name.remove")});

        return List.of(
                page("neon_trims", stack(Items.GLOW_INK_SAC), List.of(Items.GLOW_INK_SAC),
                        text("manual.hypercrown.neon_trims"),
                        new Flow(List.of(stack(Items.GLOW_INK_SAC), plainChest, stack(Items.GLOWSTONE_DUST), glowingChest), List.of("+", "+", "="), tr("manual.smithing_table")),
                        heading("manual.style.patterns", PRISM), new Facts(glows),
                        text("manual.hypercrown.neon_trims_note")),
                page("prismatic", shard, List.of(ModRegistries.PRISMATIC_SHARD.get()),
                        text("manual.hypercrown.prismatic"),
                        new Recipe(List.of(stack(Items.AMETHYST_SHARD), stack(Items.PRISMARINE_CRYSTALS), ItemStack.EMPTY,
                                stack(Items.RED_DYE), stack(Items.YELLOW_DYE), ItemStack.EMPTY,
                                stack(Items.LIME_DYE), stack(Items.BLUE_DYE), ItemStack.EMPTY), shard, tr("manual.crafting_table_shapeless")),
                        new Flow(List.of(stack(Items.SILENCE_ARMOR_TRIM_SMITHING_TEMPLATE), stack(Items.IRON_CHESTPLATE), shard, shardChest), List.of("+", "+", "="), tr("manual.smithing_table")),
                        text("manual.hypercrown.prismatic_note")),
                page("neon_names", rainbowSword, List.of(),
                        text("manual.hypercrown.neon_names"),
                        new Flow(List.of(sword, shard, rainbowSword), List.of("+", "="), tr("manual.anvil")),
                        new Facts(names),
                        text("manual.hypercrown.neon_names_note")));
    }

    private static Component key(KeyMapping mapping) {
        return mapping.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.YELLOW);
    }

    private static Facts keys() {
        List<Component[]> rows = new ArrayList<>();
        for (KeyMapping mapping : List.of(ClientSetup.MOVE_1, ClientSetup.MOVE_2, ClientSetup.MOVE_3, ClientSetup.MOVE_4, ClientSetup.MANUAL_PAGE,
                ClientSetup.GEM_SWITCH, ClientSetup.GEM_REORDER, ClientSetup.BLADES, ClientSetup.FORGE, ClientSetup.ATELIER, ClientSetup.BAN_BOARD))
            rows.add(new Component[]{tr(mapping.getName()), key(mapping)});
        return new Facts(rows);
    }

    private static Facts qualityTable() {
        List<Component[]> rows = new ArrayList<>();
        for (int tier = GemQuality.PRISTINE.tier(); tier >= 0; tier--) {
            GemQuality quality = GemQuality.byTier(tier);
            rows.add(new Component[]{quality.label(), tr("tooltip.hypercrown.gem.quality." + quality.name().toLowerCase(java.util.Locale.ROOT))});
        }
        return new Facts(rows);
    }

    private static Page gemPage(CatastropheGem gem) {
        int color = com.hooman.hypercrown.client.fx.GemPalette.light(gem, 0.35, 255);
        List<Block> blocks = new ArrayList<>();
        blocks.add(heading("manual.gem.passive", GREEN, tr("passive.hypercrown.gem." + gem.id())));
        blocks.add(new Text(CatastropheGemItem.passiveDescription(gem)));
        blocks.add(heading("manual.gem.ability", ORANGE, tr("ability.hypercrown.gem." + gem.id()), key(ClientSetup.MOVE_KEYS.get(ClientSetup.GEM_ABILITY_SLOT))));
        blocks.add(new Text(CatastropheGemItem.abilityDescription(gem)));
        blocks.add(new Facts(List.<Component[]>of(new Component[]{tr("manual.gem.cooldown"), tr("manual.gem.seconds", GemPowers.abilitySeconds(gem))})));
        blocks.add(heading("manual.gem.ultimate", VIOLET, tr("ultimate.hypercrown.gem." + gem.id()), key(ClientSetup.MOVE_KEYS.get(ClientSetup.GEM_ULTIMATE_SLOT))));
        blocks.add(new Text(CatastropheGemItem.description(gem)));
        List<Component[]> facts = new ArrayList<>();
        facts.add(new Component[]{tr("manual.gem.cooldown"), tr("manual.gem.seconds", gem.cooldownSeconds())});
        if (gem.channelTicks() > 0) facts.add(new Component[]{tr("manual.gem.channel"), tr("manual.gem.seconds", trim(gem.channelTicks() / 20.0))});
        facts.add(new Component[]{tr("manual.gem.charges"), gem.consumed() ? tr("manual.gem.single_use") : Component.literal(Integer.toString(gem.charges()))});
        if (gem.requiresConfirmation()) facts.add(new Component[]{tr("manual.gem.confirm"), tr("manual.gem.yes")});
        blocks.add(new Facts(facts));
        CrownGems.Grant grant = CrownGems.grant(gem);
        blocks.add(heading("manual.gem.in_crown", GOLD));
        for (int slot = 0; slot < com.hooman.hypercrown.crown.CrownMoves.COUNT; slot++) {
            Ability move = com.hooman.hypercrown.crown.CrownMoves.move(gem, slot);
            if (move == null) continue;
            blocks.add(heading("manual.crown.ability_heading", ORANGE, tr(move.langKey()), tr("item.hypercrown." + gem.id()), cooldownSeconds(move)));
            blocks.add(text("manual.crown.active." + move.key(), abilityNumbers(move)));
        }
        for (Ability passive : grant.passives()) {
            blocks.add(heading("manual.crown.passive_heading", GREEN, tr(passive.langKey()), tr("item.hypercrown." + gem.id())));
            blocks.add(text("manual.crown.passive." + passive.key(), abilityNumbers(passive)));
        }
        blocks.add(heading("manual.gem.socket", CYAN));
        blocks.add(text("tooltip.hypercrown.gem.socket_power." + gem.id()));
        blocks.add(heading("manual.gem.enhanced_socket", CYAN));
        blocks.add(text("tooltip.hypercrown.gem.enhanced_socket_power." + gem.id()));
        blocks.add(text(gem.zoneGem() ? "tooltip.hypercrown.gem.enhanced_zone" : "tooltip.hypercrown.gem.enhanced"));
        if (com.hooman.hypercrown.client.stand.GemStands.has(gem)) {
            blocks.add(heading("manual.gem.stand", VIOLET, tr("stand.hypercrown." + gem.id())));
            blocks.add(text("manual.stand." + gem.id()));
        }
        blocks.add(heading("manual.gem.found", GOLD));
        blocks.add(text("jei.hypercrown.gem_guide.location." + gem.id()));
        return new Page("gem_" + gem.id(), tr("item.hypercrown." + gem.id()).copy().withColor(color & 0xFFFFFF), gem.stack(), blocks,
                List.of(ModRegistries.CATASTROPHE_GEMS.get(gem).get(), ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(gem).get()));
    }

    private static Page weaponPage(CrownWeaponKind kind) {
        List<Block> blocks = new ArrayList<>();
        blocks.add(new Text(tr(kind.descriptionKey(""))));
        blocks.add(heading("manual.weapon.controls", ORANGE));
        blocks.add(new Text(tr(kind.descriptionKey(".controls"))));
        if (kind.bonusAttackDamage() > 0) blocks.add(new Facts(List.<Component[]>of(
                new Component[]{tr("manual.weapon.damage"), Component.literal(trim(1 + 4 + kind.currentBonusAttackDamage()))},
                new Component[]{tr("manual.weapon.speed"), Component.literal(trim(4 + kind.currentAttackSpeed()))})));
        if (kind == CrownWeaponKind.EVENT_HORIZON) {
            blocks.add(heading("manual.weapon.ammo", ORANGE));
            blocks.add(new Text(tr("manual.weapon.event_horizon.ammo")));
            blocks.add(new Recipe(missileGrid(), stack(ModRegistries.SINGULARITY_MISSILE.get()), tr("manual.crafting_table")));
        }
        if (com.hooman.hypercrown.quest.ForgingQuests.enabled()) {
            blocks.add(heading("manual.weapon.questline", GOLD));
            for (Component line : com.hooman.hypercrown.quest.ForgingQuests.lines(kind, false, 0, 0)) blocks.add(new Text(line));
        }
        blocks.add(heading("manual.weapon.forging", VIOLET));
        blocks.add(new Flow(List.of(kind.gemStack(), stack(kind.baseWeapon()), stack(kind.catalyst()), kind.outputStack()),
                List.of("+", "+", "="), tr(com.hooman.hypercrown.quest.ForgingQuests.enabled() ? "manual.weapon.altar_caption" : "manual.weapon.forge_caption")));
        List<Item> items = new ArrayList<>(List.of(kind.outputStack().getItem()));
        if (kind == CrownWeaponKind.EVENT_HORIZON) items.add(ModRegistries.SINGULARITY_MISSILE.get());
        return new Page("weapon_" + kind.id(), tr("item.hypercrown." + kind.id()), kind.outputStack(), blocks, items);
    }

    private static String trim(double value) {
        return value == Math.rint(value) ? Integer.toString((int) value) : String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    /** A server setting as text, or its default before a world has loaded the config. */
    private static String config(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<? extends Number> value, double fallback) {
        try { return trim(value.get().doubleValue()); } catch (RuntimeException e) { return trim(fallback); }
    }

    /** A setting in seconds, as minutes. */
    private static String minutes(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<? extends Number> value) {
        try { return trim(value.get().doubleValue() / 60.0); } catch (RuntimeException e) { return trim(value.getDefault().doubleValue() / 60.0); }
    }

    private static String percent(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<? extends Number> value, double fallback) {
        try { return trim(value.get().doubleValue() * 100); } catch (RuntimeException e) { return trim(fallback * 100); }
    }

    private static int gemColor(CatastropheGem gem) {
        return com.hooman.hypercrown.client.fx.GemPalette.light(gem, 0.35, 255);
    }

    /** The crown's own page: what it is, and what each gem set in it gives. */
    private static Page crownGemsPage() {
        List<Block> blocks = new ArrayList<>();
        blocks.add(text("manual.hypercrown.crown_overview", config(HypercrownConfig.UNAWAKENED_SOCKETS, 3)));
        blocks.add(heading("manual.heading.crown_gems", GOLD));
        List<Component[]> rows = new ArrayList<>();
        for (CatastropheGem gem : CatastropheGem.values()) {
            CrownGems.Grant grant = CrownGems.grant(gem);
            net.minecraft.network.chat.MutableComponent gives = tr(grant.active().langKey()).copy().withStyle(ChatFormatting.WHITE);
            for (Ability passive : grant.passives()) gives.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(tr(passive.langKey()).copy().withStyle(ChatFormatting.GRAY));
            rows.add(new Component[]{tr("item.hypercrown." + gem.id()).copy().withColor(gemColor(gem) & 0xFFFFFF), gives});
        }
        blocks.add(new Facts(rows));
        blocks.add(heading("manual.heading.resonance", GOLD));
        blocks.add(text("manual.hypercrown.resonance"));
        List<Component[]> resonance = new ArrayList<>();
        for (int gems : new int[]{1, 3, 5, 10})
            resonance.add(new Component[]{tr("manual.crown.gems", gems), Component.literal(Math.round(CrownGems.resonance(gems) * 100) + "%")});
        blocks.add(new Facts(resonance));
        blocks.add(heading("manual.heading.setting_gems", GOLD));
        blocks.add(text("manual.hypercrown.setting_gems"));
        blocks.add(heading("manual.heading.crown_powers", GOLD));
        blocks.add(text("manual.hypercrown.crown_powers", config(HypercrownConfig.CROWN_PASSIVE_LIMIT, 4)));
        blocks.add(new Facts(List.<Component[]>of(
                new Component[]{tr("item.hypercrown.crown_upgrader_1"), tr("manual.crown.upgrader_unlocks", 2)},
                new Component[]{tr("item.hypercrown.crown_upgrader_2"), tr("manual.crown.upgrader_unlocks", 3)},
                new Component[]{tr("item.hypercrown.crown_upgrader_3"), tr("manual.crown.upgrader_unlocks", 4)})));
        blocks.add(heading("manual.heading.hyperswap", GOLD));
        blocks.add(text("manual.hypercrown.hyperswap"));
        blocks.add(new Facts(List.<Component[]>of(new Component[]{tr("item.hypercrown.hyperswap_module"), tr("manual.crown.hyperswap_recipe")})));
        return new Page("crown_gems", tr("manual.page.title.crown_gems"), stack(ModRegistries.HYPERCROWN.get()), blocks,
                List.of(ModRegistries.HYPERCROWN.get(), ModRegistries.upgrader(1), ModRegistries.upgrader(2), ModRegistries.upgrader(3),
                        ModRegistries.HYPERSWAP_MODULE.get()));
    }

    /** Soul shards, omens, fallen stars, artifacts and the Regalia. */
    private static List<Page> relicPages() {
        List<Page> pages = new ArrayList<>();
        pages.add(page("soul_shards", stack(ModRegistries.SOUL_SHARD.get()), List.of(ModRegistries.SOUL_SHARD.get()),
                text("manual.hypercrown.soul_shards", config(HypercrownConfig.SOUL_COOLDOWN_MINUTES, 30)),
                heading("manual.heading.soul_whisper", CYAN), text("manual.hypercrown.soul_whisper", config(HypercrownConfig.SOUL_WHISPERS, 3)),
                heading("manual.heading.soul_siphon", ROSE), text("manual.hypercrown.soul_siphon", config(HypercrownConfig.SOUL_SIPHON_MINUTES, 60),
                        config(HypercrownConfig.SOUL_SIPHON_MAX_HEARTS, 3)),
                heading("manual.heading.soul_mend", GREEN), text("manual.hypercrown.soul_mend", config(HypercrownConfig.SOUL_REPAIR_LEVELS, 3)),
                heading("manual.heading.soul_reclaim", GOLD), text("manual.hypercrown.soul_reclaim")));
        List<Block> omens = new ArrayList<>();
        omens.add(text("manual.hypercrown.omens", config(HypercrownConfig.OMEN_MIN_PLAYERS, 2), config(HypercrownConfig.OMEN_INTERVAL_MINUTES, 60)));
        boolean badShown = false;
        for (com.hooman.hypercrown.omen.Omen omen : com.hooman.hypercrown.omen.Omen.values()) {
            if (omen.bad() && !badShown) { // the bad ones come last, under a note of their own
                badShown = true;
                boolean on;
                try { on = HypercrownConfig.BAD_OMENS.get(); } catch (RuntimeException e) { on = false; }
                omens.add(heading("manual.heading.bad_omens", 0xFFAA0000));
                omens.add(text(on ? "manual.hypercrown.bad_omens.on" : "manual.hypercrown.bad_omens.off"));
            }
            Component title = omen.minutes() > 0 ? omen.title().copy().append(Component.literal(" \u00B7 " + omen.minutes() + " min").withStyle(ChatFormatting.GRAY))
                    : omen.title();
            omens.add(new Heading(title, 0xFF000000 | (omen.color().getColor() == null ? 0xFFFFFF : omen.color().getColor())));
            omens.add(new Text(omen.description()));
            if (omen == com.hooman.hypercrown.omen.Omen.THE_MARKED) omens.add(text("manual.hypercrown.omen_marked"));
            if (omen.bad()) omens.add(text("manual.hypercrown.omen." + omen.id()));
        }
        pages.add(new Page("omens", tr("manual.page.title.omens"), stack(Items.CLOCK), omens, List.of()));
        pages.add(page("fallen_stars", stack(Items.NETHER_STAR), List.of(), text("manual.hypercrown.fallen_stars")));
        List<Block> artifacts = new ArrayList<>();
        artifacts.add(text("manual.hypercrown.artifacts"));
        List<Item> artifactItems = new ArrayList<>();
        for (com.hooman.hypercrown.relic.Artifact artifact : com.hooman.hypercrown.relic.Artifact.values()) {
            artifactItems.add(ModRegistries.ARTIFACTS.get(artifact).get());
            artifacts.add(new Heading(tr("item.hypercrown." + artifact.id()), VIOLET));
            artifacts.add(new Text(tr("artifact.hypercrown." + artifact.id() + ".quote").copy().withStyle(ChatFormatting.ITALIC, ChatFormatting.DARK_PURPLE)));
            artifacts.add(new Text(tr("artifact.hypercrown." + artifact.id() + ".does")));
            if (!artifact.handedOut()) artifacts.add(new Text(tr("manual.hypercrown.artifact_retired").copy().withStyle(ChatFormatting.GRAY)));
        }
        pages.add(new Page("artifacts", tr("manual.page.title.artifacts"), stack(ModRegistries.ARTIFACTS.get(com.hooman.hypercrown.relic.Artifact.CHAOS_DICE).get()),
                artifacts, artifactItems));
        List<Component[]> enchants = new ArrayList<>();
        List<Item> regalia = new ArrayList<>();
        for (com.hooman.hypercrown.relic.RegaliaItem.Piece piece : com.hooman.hypercrown.relic.RegaliaItem.Piece.values()) {
            regalia.add(ModRegistries.REGALIA.get(piece).get());
            enchants.add(new Component[]{tr("item.hypercrown." + piece.id()), tr("manual.relic." + piece.name().toLowerCase(java.util.Locale.ROOT))});
        }
        pages.add(new Page("regalia", tr("manual.page.title.regalia"), stack(Items.NETHERITE_CHESTPLATE), List.of(
                text("manual.hypercrown.regalia", config(HypercrownConfig.REGALIA_REPAIR_NETHERITE, 4), config(HypercrownConfig.REGALIA_REPAIR_LEVELS, 20),
                        config(HypercrownConfig.BEQUEST_MIN_PLAYERS, 2)),
                new Facts(enchants)), regalia));
        return pages;
    }

    /** What an ability's text is filled in with: the same numbers the game uses. */
    public static Object[] abilityNumbers(Ability ability) {
        return switch (ability) {
            case BLINK -> new Object[]{config(HypercrownConfig.BLINK_RANGE, 32), trim(CrownTuning.BLINK_BURST_DAMAGE), trim(CrownTuning.BLINK_BURST_RADIUS)};
            case PHASE_DASH -> new Object[]{trim(CrownTuning.DASH_LENGTH), trim(CrownTuning.DASH_DAMAGE), trim(CrownTuning.DASH_BLIND_TICKS / 20.0)};
            case ANCHOR -> new Object[]{trim(CrownTuning.ANCHOR_QUAKE_DAMAGE), trim(CrownTuning.ANCHOR_QUAKE_RADIUS), minutes(HypercrownConfig.ESCAPE_LOCK_SECONDS)};
            case TIME_SNARE -> new Object[]{trim(CrownTuning.SNARE_RADIUS), trim(CrownTuning.SNARE_TICKS / 20.0)};
            case ENERGY_BEAM -> new Object[]{trim(CrownTuning.BEAM_CHARGE_TICKS / 20.0), config(HypercrownConfig.BEAM_DAMAGE, 25), config(HypercrownConfig.BEAM_RANGE, 64),
                    trim(CrownTuning.BEAM_BLAST_SHARE * 100), trim(CrownTuning.BEAM_BLAST_RADIUS)};
            case STAR_WHEEL -> new Object[]{trim(CrownTuning.STAR_RANGE), trim(CrownTuning.STAR_DAMAGE), trim((CrownTuning.STAR_DAMAGE_STEP - 1) * 100),
                    CrownTuning.STAR_THROWS};
            case LIGHTNING_RUSH -> new Object[]{trim(CrownTuning.RUSH_LENGTH), CrownTuning.RUSH_DASHES, trim(CrownTuning.RUSH_WINDOW / 20.0),
                    trim(CrownTuning.RUSH_DAMAGE), CrownTuning.RUSH_LEAPS, trim(CrownTuning.RUSH_LEAP), trim(CrownTuning.RUSH_LEAP_DAMAGE)};
            case SPEEDBLITZ -> new Object[]{trim(CrownTuning.BLITZ_TICKS / 20.0), trim(CrownTuning.BLITZ_DAMAGE), CrownTuning.BLITZ_HITS,
                    CrownTuning.BLITZ_ZAPS, trim(CrownTuning.BLITZ_LAST_DAMAGE), trim(CrownTuning.BLITZ_LAPSE / 20.0)};
            case OVERDRIVE -> new Object[]{trim(CrownTuning.OVERDRIVE_TICKS / 20.0), trim(CrownTuning.OVERDRIVE_RADIUS), trim(CrownTuning.OVERDRIVE_SLOW * 100),
                    trim(CrownTuning.OVERDRIVE_SPEED * 100), trim(CrownTuning.OVERDRIVE_ATTACK * 100), trim(CrownTuning.OVERCHARGE_TICKS / 20.0),
                    config(HypercrownConfig.OVERDRIVE_DAMAGE, 40), trim(CrownTuning.OVERCHARGE_RANGE)};
            case WEATHER_CONTROL -> new Object[]{CrownTuning.TEMPEST_STRIKES, trim(CrownTuning.TEMPEST_RADIUS), trim(CrownTuning.TEMPEST_DAMAGE)};
            case BACKBLAST -> new Object[]{trim(com.hooman.hypercrown.ability.RubyMoves.BACKBLAST_CHARGE_TICKS / 20.0),
                    trim(com.hooman.hypercrown.ability.RubyMoves.BACKBLAST_DAMAGE_MIN), trim(com.hooman.hypercrown.ability.RubyMoves.BACKBLAST_DAMAGE_MAX)};
            case THIRD_LAW -> new Object[]{trim(com.hooman.hypercrown.ability.RubyMoves.THIRD_LAW_DAMAGE_MIN), trim(com.hooman.hypercrown.ability.RubyMoves.THIRD_LAW_DAMAGE_MAX)};
            case LIFTOFF -> new Object[]{trim(com.hooman.hypercrown.ability.RubyMoves.LIFTOFF_RANGE), trim(com.hooman.hypercrown.ability.RubyMoves.LIFTOFF_DELAY / 20.0),
                    trim(com.hooman.hypercrown.ability.RubyMoves.LIFTOFF_DAMAGE), trim(com.hooman.hypercrown.ability.RubyMoves.LIFTOFF_RADIUS)};
            case PERMAFROST -> new Object[]{CrownTuning.BOW_ARROWS, trim(CrownTuning.BOW_TICKS / 20.0), trim(CrownTuning.BOW_DAMAGE[0]),
                    trim(CrownTuning.BOW_HEAVY_TICKS / 20.0), trim(CrownTuning.BOW_DAMAGE[1]), trim(CrownTuning.BOW_GREAT_TICKS / 20.0),
                    trim(CrownTuning.BOW_DAMAGE[2]), trim(CrownTuning.BOW_GROUND_TICKS / 20.0), trim(CrownTuning.BOW_QUENCH_RADIUS)};
            case CORONA -> new Object[]{trim(CrownTuning.CORONA_TICKS / 20.0), trim(CrownTuning.CORONA_DAMAGE * 20.0 / CrownTuning.CORONA_INTERVAL), trim(CrownTuning.CORONA_RADIUS)};
            case BLACK_HOLE -> new Object[]{trim(CrownTuning.HOLE_DISTANCE), trim(CrownTuning.HOLE_GROW_TICKS / 20.0), trim(CrownTuning.HOLE_REACH_START),
                    trim(CrownTuning.HOLE_REACH_FULL), trim(CrownTuning.HOLE_DAMAGE_PER_SECOND), trim(CrownTuning.HOLE_COLLAPSE_RADIUS),
                    trim(CrownTuning.HOLE_PLAYER_PULL)};
            case REAP -> new Object[]{config(HypercrownConfig.REAP_RANGE, 20), percent(HypercrownConfig.REAP_HEALTH_SHARE, 0.4), config(HypercrownConfig.REAP_TOTEMS, 1)};
            case POCKET_DIMENSION -> new Object[]{com.hooman.hypercrown.pocket.PocketDimension.SIZE, config(HypercrownConfig.POCKET_GATEWAY_SECONDS, 30)};
            case GUIDING_LIGHT -> new Object[]{config(HypercrownConfig.GUIDING_LIGHT_SECONDS, 15), config(HypercrownConfig.GUIDING_LIGHT_REACH, 4.5),
                    config(HypercrownConfig.GUIDING_LIGHT_SHOT_RANGE, 64)};
            case ZERO_HOOK -> new Object[]{config(HypercrownConfig.ZERO_HOOK_RANGE, 32), trim(CrownTuning.HOOK_DAMAGE), trim(CrownTuning.WAVE_RADIUS),
                    trim(CrownTuning.WAVE_DAMAGE), trim(CrownTuning.WAVE_BIG_RADIUS), trim(CrownTuning.WAVE_EDGE_DAMAGE)};
            case WHITEOUT -> new Object[]{trim(CrownTuning.WHITEOUT_RADIUS), trim(CrownTuning.WHITEOUT_TICKS / 20.0)};
            case GLACIATE -> new Object[]{trim(CrownTuning.HAMMER_DAMAGE), trim(CrownTuning.HAMMER_SMASH_MAX), trim(CrownTuning.SHOCK_RADIUS),
                    trim(CrownTuning.SHOCK_DAMAGE), trim(CrownTuning.SPEAR_REACH), trim(CrownTuning.SPEAR_DAMAGE), trim(CrownTuning.SPEAR_MAX),
                    trim(CrownTuning.ICE_MELT_TICKS / 20.0)};
            case SHOOTING_STAR -> new Object[]{config(HypercrownConfig.SHOOTING_STAR_SECONDS, 60),
                    trim(com.hooman.hypercrown.ability.ShootingStar.TOP / com.hooman.hypercrown.ability.ShootingStar.CRUISE)};
            case HYPERWARP -> new Object[]{String.format(java.util.Locale.ROOT, "%,d", Integer.parseInt(config(HypercrownConfig.HYPERWARP_LIMIT, 10000))),
                    trim(CrownTuning.WARP_WINDUP_TICKS / 20.0), CrownTuning.WARP_NUDGE, CrownTuning.WARP_HEARD};
            case TRUE_ORBITAL -> new Object[]{config(HypercrownConfig.TRUE_ORBITAL_DAMAGE, 72), trim(CrownTuning.ORBITAL_CRATER_RADIUS * 2),
                    trim(CrownTuning.ORBITAL_SHOCK_RADIUS), trim(CrownTuning.ORBITAL_SHOCK_DAMAGE)};
            case ATOMIC -> new Object[]{trim(CrownTuning.ATOMIC_CHARGE_TICKS / 20.0), (int) CrownTuning.ATOMIC_WARNED,
                    config(HypercrownConfig.ATOMIC_DAMAGE, 72), trim(CrownTuning.ATOMIC_CORE), trim(CrownTuning.ATOMIC_REACH),
                    trim(CrownTuning.ATOMIC_SPENT_TICKS / 20.0)};
            case SHADOW_SUMMON -> new Object[]{config(HypercrownConfig.SHADOW_SUMMON_MAX_SIZE, 30),
                    trim(Double.parseDouble(config(HypercrownConfig.SHADOW_SUMMON_REACH, 32)) / 2), config(HypercrownConfig.SHADOW_SUMMON_REACH, 32)};
            case SHADOWSTALK -> new Object[]{config(HypercrownConfig.SHADOWSTALK_SECONDS, 180), minutes(HypercrownConfig.COOLDOWN_SHADOWSTALK_FALLBACK),
                    minutes(HypercrownConfig.SHADOWSTALK_COOLDOWN_MAX), minutes(HypercrownConfig.ESCAPE_LOCK_SECONDS),
                    config(HypercrownConfig.SHADOWSTALK_WATCH_RADIUS, 8)};
            case SPEED -> new Object[]{percent(HypercrownConfig.SPEED_BONUS, 3.0)};
            case WEAPON_MASTERY -> new Object[]{percent(HypercrownConfig.DAMAGE_BONUS, 5.0)};
            case DAMAGE_REDUCTION -> new Object[]{percent(HypercrownConfig.DAMAGE_REDUCTION, 0.9)};
            case DAMAGE_REFLECTION -> new Object[]{percent(HypercrownConfig.REFLECT_FRACTION, 0.5)};
            case INSTANT_KILL -> new Object[]{percent(HypercrownConfig.INSTANT_KILL_CHANCE, 0.01)};
            case INVINCIBILITY_FRAMES -> new Object[]{trim(Double.parseDouble(config(HypercrownConfig.IFRAME_TICKS, 40)) / 20.0)};
            default -> new Object[0];
        };
    }

    private static String cooldownSeconds(Ability ability) {
        try {
            int shortest = HypercrownConfig.cooldownTicks(ability) / 20;
            // Shadowstalk's grows with how long its wearer stayed in the shadows.
            if (ability == Ability.SHADOWSTALK)
                return shortest + "–" + Math.max(shortest, HypercrownConfig.SHADOWSTALK_COOLDOWN_MAX.get());
            return Integer.toString(shortest);
        } catch (RuntimeException e) {
            return ability == Ability.SHADOWSTALK ? "600–1800" : "0";
        }
    }

    private static Page activePowersPage() {
        List<Block> blocks = new ArrayList<>();
        blocks.add(text("manual.hypercrown.active_intro"));
        for (CatastropheGem gem : CatastropheGem.values()) {
            for (int slot = 0; slot < com.hooman.hypercrown.crown.CrownMoves.COUNT; slot++) {
                Ability ability = com.hooman.hypercrown.crown.CrownMoves.move(gem, slot);
                if (ability == null) continue;
                blocks.add(heading("manual.crown.ability_heading", gemColor(gem), tr(ability.langKey()), tr("item.hypercrown." + gem.id()), cooldownSeconds(ability)));
                blocks.add(text("manual.crown.active." + ability.key(), abilityNumbers(ability)));
            }
        }
        return new Page("active_powers", tr("manual.page.title.active_powers"), stack(Items.ENDER_PEARL), blocks, List.of());
    }

    private static Page passivePowersPage() {
        List<Block> blocks = new ArrayList<>();
        blocks.add(text("manual.hypercrown.passive_intro"));
        for (CatastropheGem gem : CatastropheGem.values()) {
            for (Ability passive : CrownGems.grant(gem).passives()) {
                blocks.add(heading("manual.crown.passive_heading", gemColor(gem), tr(passive.langKey()), tr("item.hypercrown." + gem.id())));
                blocks.add(text("manual.crown.passive." + passive.key(), abilityNumbers(passive)));
            }
        }
        return new Page("passive_powers", tr("manual.page.title.passive_powers"), stack(Items.FEATHER), blocks, List.of());
    }

    private static List<ItemStack> crownGrid() {
        ItemStack n = stack(Items.NETHERITE_INGOT), g = stack(Items.GOLD_BLOCK), e = ItemStack.EMPTY;
        return List.of(n, stack(ModRegistries.APEX_CORE.get()), n, g, stack(ModRegistries.TACTICAL_CROWN.get()), g, e, e, e);
    }

    private static List<ItemStack> pedestalGrid() {
        ItemStack g = stack(Items.GOLD_BLOCK), b = stack(Items.POLISHED_BLACKSTONE);
        return List.of(g, stack(Items.END_ROD), g, b, stack(Items.CRYING_OBSIDIAN), b, b, b, b);
    }

    private static List<ItemStack> tabletGrid() {
        ItemStack c = stack(Items.COPPER_INGOT);
        return List.of(c, stack(Items.REDSTONE), c, c, stack(Items.COMPASS), c, c, c, c);
    }

    /** The Singularity Missile: iron round the pearl and its firework, a button for its nose. */
    private static List<ItemStack> missileGrid() {
        ItemStack i = stack(Items.IRON_INGOT), none = ItemStack.EMPTY;
        return List.of(i, i, none, stack(Items.FIREWORK_ROCKET), stack(Items.ENDER_PEARL), stack(Items.STONE_BUTTON), i, i, none);
    }

    private static List<ItemStack> bundleGrid() {
        ItemStack l = stack(Items.LEATHER);
        return List.of(l, l, l, l, stack(Items.ENDER_PEARL), l, l, l, l);
    }

    private static List<ItemStack> reliquaryGrid() {
        ItemStack g = stack(Items.GOLD_INGOT), a = stack(Items.AMETHYST_BLOCK), o = stack(Items.OBSIDIAN);
        return List.of(g, stack(Items.DIAMOND), g, a, stack(Items.ENDER_EYE), a, o, o, o);
    }

    private static List<ItemStack> focusingGrid() {
        ItemStack o = stack(Items.OBSIDIAN), g = stack(Items.GOLD_INGOT);
        return List.of(o, g, o, g, stack(Items.NETHER_STAR), g, o, g, o);
    }

    // ------------------------------------------------------------------ finding a page

    /** Where a page is: its chapter and its place in it. */
    public record Location(int chapter, int page) {}

    /** The page an item opens, or null if it has none. */
    public static Location pageFor(List<Chapter> chapters, ItemStack stack) {
        if (stack.isEmpty()) return null;
        Map<Item, Location> map = new HashMap<>();
        for (int c = 0; c < chapters.size(); c++)
            for (int p = 0; p < chapters.get(c).pages().size(); p++)
                for (Item item : chapters.get(c).pages().get(p).items()) map.putIfAbsent(item, new Location(c, p));
        return map.get(stack.getItem());
    }
}
