package com.hooman.hypercrown.ban;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

/**
 * What a ban (or a vote) is about:
 * <ul>
 *   <li>one item, by its id ({@code item:minecraft:mace});</li>
 *   <li>every item in an item tag, for a family of similar things ({@code tag:minecraft:swords});</li>
 *   <li>a set of chosen items, banned and lifted together ({@code set:minecraft:mace,minecraft:trident}, ids sorted);</li>
 *   <li>a whole mod, by its mod id: every item and block it adds ({@code mod:examplemod}).</li>
 * </ul>
 * Tags are read as the server has them, so a datapack can make its own tag for whatever group it wants banned.
 */
public record BanTarget(Kind kind, String id) {
    public enum Kind {
        ITEM, MOD, TAG, SET;

        /** The short label shown over a group's icon (null for a single item). */
        public @Nullable String badge() {
            return this == ITEM ? null : name();
        }
    }

    /** The most items a set can hold. */
    public static final int MAX_SET = 36;

    public static BanTarget item(Item item) {
        return new BanTarget(Kind.ITEM, BuiltInRegistries.ITEM.getKey(item).toString());
    }

    public static BanTarget mod(String modId) {
        return new BanTarget(Kind.MOD, modId);
    }

    public static BanTarget tag(ResourceLocation tag) {
        return new BanTarget(Kind.TAG, tag.toString());
    }

    public static BanTarget tag(TagKey<Item> tag) {
        return tag(tag.location());
    }

    /** A set of these items (air and repeats left out); a single item is just that item. Null if there are none. */
    public static @Nullable BanTarget set(Collection<Item> items) {
        TreeSet<String> ids = new TreeSet<>();
        for (Item item : items) if (item != Items.AIR) ids.add(BuiltInRegistries.ITEM.getKey(item).toString());
        if (ids.isEmpty()) return null;
        if (ids.size() == 1) return new BanTarget(Kind.ITEM, ids.first());
        List<String> list = new ArrayList<>(ids);
        return new BanTarget(Kind.SET, String.join(",", list.subList(0, Math.min(MAX_SET, list.size()))));
    }

    public String encode() {
        return kind.name().toLowerCase(java.util.Locale.ROOT) + ":" + id;
    }

    public static @Nullable BanTarget decode(String text) {
        int colon = text.indexOf(':');
        if (colon <= 0) return null;
        String rest = text.substring(colon + 1);
        switch (text.substring(0, colon)) {
            case "item" -> {
                ResourceLocation key = ResourceLocation.tryParse(rest);
                return key == null ? null : new BanTarget(Kind.ITEM, key.toString());
            }
            case "tag" -> {
                ResourceLocation key = ResourceLocation.tryParse(rest.startsWith("#") ? rest.substring(1) : rest);
                return key == null ? null : new BanTarget(Kind.TAG, key.toString());
            }
            case "mod" -> {
                return rest.isEmpty() ? null : new BanTarget(Kind.MOD, rest);
            }
            case "set" -> {
                TreeSet<String> ids = new TreeSet<>();
                for (String part : rest.split(",")) {
                    ResourceLocation key = ResourceLocation.tryParse(part.trim());
                    if (key != null) ids.add(key.toString());
                }
                if (ids.isEmpty()) return null;
                if (ids.size() == 1) return new BanTarget(Kind.ITEM, ids.first());
                List<String> list = new ArrayList<>(ids);
                return new BanTarget(Kind.SET, String.join(",", list.subList(0, Math.min(MAX_SET, list.size()))));
            }
            default -> {
                return null;
            }
        }
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(encode(), 4096);
    }

    public static BanTarget read(FriendlyByteBuf buf) {
        BanTarget target = decode(buf.readUtf(4096));
        return target == null ? new BanTarget(Kind.MOD, "?") : target;
    }

    /** The item this ban is about, or air for anything but a single item (or an item this game doesn't have). */
    public Item itemOrAir() {
        if (kind != Kind.ITEM) return Items.AIR;
        return item(id);
    }

    private static Item item(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null || !BuiltInRegistries.ITEM.containsKey(key) ? Items.AIR : BuiltInRegistries.ITEM.get(key);
    }

    /** The items named outright: the one item, or a set's items (those this game has). Empty for a tag or a mod. */
    public List<Item> items() {
        if (kind == Kind.ITEM) {
            Item item = itemOrAir();
            return item == Items.AIR ? List.of() : List.of(item);
        }
        if (kind != Kind.SET) return List.of();
        List<Item> items = new ArrayList<>();
        for (String part : id.split(",")) {
            Item item = item(part);
            if (item != Items.AIR) items.add(item);
        }
        return items;
    }

    /** A tag ban's tag (null for the other kinds). */
    public @Nullable TagKey<Item> tagKey() {
        if (kind != Kind.TAG) return null;
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null ? null : TagKey.create(Registries.ITEM, key);
    }

    /** The items a tag holds right now (empty for the other kinds, or a tag that doesn't exist). */
    public List<Item> tagItems() {
        TagKey<Item> tag = tagKey();
        if (tag == null) return List.of();
        List<Item> items = new ArrayList<>();
        BuiltInRegistries.ITEM.getTag(tag).ifPresent(set -> set.forEach(holder -> items.add(holder.value())));
        return items;
    }

    /** Whether this covers an item. */
    public boolean matches(Item item) {
        if (item == Items.AIR) return false;
        return switch (kind) {
            case ITEM -> item == itemOrAir();
            case SET -> items().contains(item);
            case TAG -> {
                TagKey<Item> tag = tagKey();
                yield tag != null && item.builtInRegistryHolder().is(tag);
            }
            case MOD -> BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(id);
        };
    }

    /** Whether it names something in this game: a registered item, a loaded mod, a tag with items, a set of at least two items. */
    public boolean exists() {
        return switch (kind) {
            case MOD -> ModList.get().isLoaded(id);
            case ITEM -> itemOrAir() != Items.AIR;
            case TAG -> !tagItems().isEmpty();
            case SET -> items().size() >= 2 && items().size() == id.split(",").length;
        };
    }

    /** Its plain name: the item's name, the mod's name, the tag as #namespace:path, or the set's items. */
    public Component name() {
        return switch (kind) {
            case MOD -> Component.literal(modName(id));
            case ITEM -> {
                Item item = itemOrAir();
                yield item == Items.AIR ? Component.literal(id) : item.getDescription();
            }
            case TAG -> Component.literal("#" + id);
            case SET -> {
                List<Item> items = items();
                MutableComponent list = Component.empty();
                int shown = Math.min(3, items.size());
                for (int i = 0; i < shown; i++) {
                    if (i > 0) list.append(i == items.size() - 1 ? " & " : ", ");
                    list.append(items.get(i).getDescription());
                }
                yield items.size() > shown ? Component.translatable("ban.hypercrown.set_more", list, items.size() - shown) : list;
            }
        };
    }

    /** What players read in messages, lists and tooltips: "Mace", "all of Some Mod", "all items tagged #minecraft:swords", "the set …". */
    public Component label() {
        return switch (kind) {
            case ITEM -> name();
            case MOD -> Component.translatable("ban.hypercrown.mod_name", name());
            case TAG -> Component.translatable("ban.hypercrown.tag_name", name());
            case SET -> Component.translatable("ban.hypercrown.set_name", name());
        };
    }

    /** An icon for it: the item, the first item of a set or tag, or the first item the mod adds (a barrier if none). */
    public ItemStack icon() {
        List<Item> first = switch (kind) {
            case ITEM, SET -> items();
            case TAG -> tagItems();
            case MOD -> List.of();
        };
        if (!first.isEmpty()) return new ItemStack(first.get(0));
        if (kind == Kind.MOD)
            for (var entry : BuiltInRegistries.ITEM.entrySet())
                if (entry.getKey().location().getNamespace().equals(id)) return new ItemStack(entry.getValue());
        return new ItemStack(Items.BARRIER);
    }

    /** A mod's display name, or its id if it isn't loaded. */
    public static String modName(String modId) {
        return ModList.get().getModContainerById(modId).map(c -> c.getModInfo().getDisplayName()).orElse(modId);
    }
}
