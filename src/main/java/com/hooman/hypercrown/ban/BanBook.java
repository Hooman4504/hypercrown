package com.hooman.hypercrown.ban;

import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What is banned right now, for quick checks on either side: the server keeps its own from the saved bans, and each
 * client gets the server's list ({@link BanState}). Every check of a stack, block or gem goes through here.
 *
 * <p>An item is banned if it is (alone or in a set), a tag it is in is, or its mod is. A catastrophe gem's two forms count as one: banning the gem or its
 * enhanced form bans both, wherever the gem's power would come from (carried, set in a crown or in a weapon).
 */
public final class BanBook {
    public static final BanBook EMPTY = new BanBook(List.of());

    private static volatile BanBook server = EMPTY, client = EMPTY;

    private final List<Ban> bans;
    private final Map<Item, Ban> items = new HashMap<>();
    private final Map<String, Ban> mods = new HashMap<>();
    private final List<Map.Entry<TagKey<Item>, Ban>> tags = new java.util.ArrayList<>();

    public BanBook(List<Ban> bans) {
        this.bans = List.copyOf(bans);
        for (Ban ban : this.bans) {
            BanTarget target = ban.target();
            switch (target.kind()) {
                case MOD -> mods.put(target.id(), ban);
                case TAG -> {
                    TagKey<Item> tag = target.tagKey();
                    if (tag != null) tags.add(Map.entry(tag, ban));
                }
                case ITEM, SET -> {
                    for (Item item : target.items()) items.putIfAbsent(item, ban);
                }
            }
        }
    }

    public static BanBook of(Level level) {
        return level.isClientSide ? client : server;
    }

    public static BanBook server() { return server; }

    public static BanBook client() { return client; }

    static void setServer(BanBook book) { server = book; }

    public static void setClient(BanBook book) { client = book; }

    public List<Ban> bans() { return bans; }

    public boolean isEmpty() { return bans.isEmpty(); }

    public @Nullable Ban find(ItemStack stack) {
        return stack.isEmpty() ? null : find(stack.getItem());
    }

    /** The ban on an item: on it alone or in a set, on a tag it is in, on its mod; a gem's other form counts too. */
    public @Nullable Ban find(Item item) {
        if (bans.isEmpty() || item == Items.AIR) return null;
        Ban ban = direct(item);
        if (ban == null && item instanceof CatastropheGemItem gemItem) ban = gem(gemItem.gem());
        return ban;
    }

    private @Nullable Ban direct(Item item) {
        Ban ban = items.get(item);
        if (ban != null) return ban;
        for (Map.Entry<TagKey<Item>, Ban> tag : tags) if (item.builtInRegistryHolder().is(tag.getKey())) return tag.getValue();
        return mods.isEmpty() ? null : mods.get(BuiltInRegistries.ITEM.getKey(item).getNamespace());
    }

    /** Whether a catastrophe gem's power is banned: either of its forms, alone, in a set or a tag, or the mod. */
    public @Nullable Ban gem(@Nullable CatastropheGem gem) {
        if (gem == null || bans.isEmpty()) return null;
        Ban ban = direct(ModRegistries.CATASTROPHE_GEMS.get(gem).get());
        return ban != null ? ban : direct(ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(gem).get());
    }

    /** A placed block is banned if its item is, or the mod that adds the block is. */
    public @Nullable Ban find(BlockState state) {
        if (bans.isEmpty() || state.isAir()) return null;
        Block block = state.getBlock();
        Ban ban = find(block.asItem());
        if (ban != null || mods.isEmpty()) return ban;
        return mods.get(BuiltInRegistries.BLOCK.getKey(block).getNamespace());
    }

    public @Nullable Ban find(BanTarget target) {
        for (Ban ban : bans) if (ban.target().equals(target)) return ban;
        return null;
    }
}
