package com.hooman.hypercrown.relic;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.network.HyperBookPayload;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.core.HolderLookup;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Hyper Enchanted Book, an artifact: used, it offers {@link #OFFERS} enchantments, each one level past its usual
 * maximum (Sharpness VI, Protection V, Unbreaking IV...), drawn from those with more than one level and no curses. Pick
 * one and it becomes an enchanted book of that; don't like them, draw three new ones for {@link #REROLL_LEVELS} levels.
 * The offers are kept on the book, so closing the screen and coming back shows the same three. At an anvil the book
 * puts its enchantment on anything it fits at its full level, past the cap vanilla anvils would hold it to, never "too
 * expensive" ({@link #onAnvil}).
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class HyperBook {
    private HyperBook() {}

    public static final int OFFERS = 3, REROLL_LEVELS = 5, ANVIL_LEVELS = 10;
    /** The highest an anvil charges for it, so it is never too expensive (vanilla refuses at 40). */
    private static final int ANVIL_MAX = 39;

    /** The enchantments it can offer: more than one level, not a curse. */
    public static List<Holder.Reference<Enchantment>> pool(HolderLookup.Provider registries) {
        List<Holder.Reference<Enchantment>> pool = new ArrayList<>();
        registries.lookupOrThrow(Registries.ENCHANTMENT).listElements().forEach(holder -> {
            if (holder.value().getMaxLevel() > 1 && !holder.is(EnchantmentTags.CURSE)) pool.add(holder);
        });
        pool.sort(java.util.Comparator.comparing(h -> h.key().location().toString()));
        return pool;
    }

    /** Three different enchantments from the pool, at random. */
    public static List<ResourceLocation> draw(HolderLookup.Provider registries, RandomSource random) {
        List<Holder.Reference<Enchantment>> pool = new ArrayList<>(pool(registries));
        List<ResourceLocation> out = new ArrayList<>();
        while (out.size() < OFFERS && !pool.isEmpty()) out.add(pool.remove(random.nextInt(pool.size())).key().location());
        return out;
    }

    /** The book's offers, drawn now if it has none yet. */
    public static List<ResourceLocation> offers(ServerPlayer player, ItemStack book) {
        List<ResourceLocation> offers = book.get(ModRegistries.HYPER_OFFERS.get());
        if (offers == null || offers.isEmpty()) {
            offers = draw(player.registryAccess(), player.getRandom());
            book.set(ModRegistries.HYPER_OFFERS.get(), offers);
        }
        return offers;
    }

    static @Nullable Holder<Enchantment> enchantment(ServerPlayer player, ResourceLocation id) {
        Registry<Enchantment> registry = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        return registry.getHolder(ResourceKey.create(Registries.ENCHANTMENT, id)).orElse(null);
    }

    /** Used: opens the choice for the player. */
    public static void open(ServerPlayer player, ItemStack book) {
        List<Component> names = new ArrayList<>(), usual = new ArrayList<>();
        for (ResourceLocation id : offers(player, book)) {
            Holder<Enchantment> holder = enchantment(player, id);
            if (holder == null) continue;
            int max = holder.value().getMaxLevel();
            names.add(Enchantment.getFullname(holder, max + 1));
            usual.add(Component.translatable("screen.hypercrown.hyper_book.usual", Component.translatable("enchantment.level." + max)));
        }
        boolean afford = player.getAbilities().instabuild || player.experienceLevel >= REROLL_LEVELS;
        PacketDistributor.sendToPlayer(player, new HyperBookPayload(names, usual, REROLL_LEVELS, afford));
    }

    /** The player's choice from the screen: an offer (0 to 2), or -1 to draw again. */
    public static void choose(ServerPlayer player, int choice) {
        InteractionHand hand = hand(player);
        if (hand == null) return;
        ItemStack book = player.getItemInHand(hand);
        if (choice < 0) {
            if (!player.getAbilities().instabuild) {
                if (player.experienceLevel < REROLL_LEVELS) return;
                player.giveExperienceLevels(-REROLL_LEVELS);
            }
            book.set(ModRegistries.HYPER_OFFERS.get(), draw(player.registryAccess(), player.getRandom()));
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8f, 1.2f);
            open(player, book);
            return;
        }
        List<ResourceLocation> offers = offers(player, book);
        if (choice >= offers.size()) return;
        Holder<Enchantment> holder = enchantment(player, offers.get(choice));
        if (holder == null) return;
        player.setItemInHand(hand, written(holder, holder.value().getMaxLevel() + 1));
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.4f);
        player.displayClientMessage(Component.translatable("message.hypercrown.hyper_book.chosen", Enchantment.getFullname(holder, holder.value().getMaxLevel() + 1))
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    /** The book in the player's hands, main hand first, or null. */
    static @Nullable InteractionHand hand(Player player) {
        for (InteractionHand hand : InteractionHand.values())
            if (player.getItemInHand(hand).getItem() instanceof ArtifactItem item && item.artifact() == Artifact.HYPER_ENCHANTED_BOOK) return hand;
        return null;
    }

    /** The chosen book: an enchanted book of one enchantment at that level, named and marked as a Hyper Enchanted Book. */
    public static ItemStack written(Holder<Enchantment> enchantment, int level) {
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        ItemEnchantments.Mutable stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        stored.set(enchantment, level);
        book.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
        book.set(DataComponents.ITEM_NAME, Component.translatable("item.hypercrown.hyper_enchanted_book"));
        book.set(DataComponents.RARITY, Rarity.EPIC);
        book.set(ModRegistries.HYPER_BOOK.get(), true);
        return book;
    }

    // ------------------------------------------------------------------ the anvil

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAnvil(AnvilUpdateEvent event) {
        ItemStack output = anvil(event.getLeft(), event.getRight(), event.getName());
        if (output == null) return;
        event.setOutput(output);
        int prior = event.getLeft().getOrDefault(DataComponents.REPAIR_COST, 0);
        event.setCost(Math.min(ANVIL_MAX, ANVIL_LEVELS + prior));
        event.setMaterialCost(1);
    }

    /**
     * What a Hyper Enchanted Book makes of an item at an anvil: the item with the book's enchantment at the book's level
     * (or its own, if higher), or null when the book doesn't fit it (wrong kind of item, or an enchantment it has that
     * this one can't go with), or isn't a Hyper Enchanted Book.
     */
    public static @Nullable ItemStack anvil(ItemStack left, ItemStack right, @Nullable String name) {
        if (left.isEmpty() || !Boolean.TRUE.equals(right.get(ModRegistries.HYPER_BOOK.get())) || left.is(Items.BOOK) || left.is(Items.ENCHANTED_BOOK)) return null;
        ItemEnchantments stored = right.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (stored.isEmpty()) return null;
        ItemStack output = left.copy();
        ItemEnchantments current = EnchantmentHelper.getEnchantmentsForCrafting(left);
        ItemEnchantments.Mutable next = new ItemEnchantments.Mutable(current);
        for (var entry : stored.entrySet()) {
            Holder<Enchantment> enchantment = entry.getKey();
            if (!enchantment.value().canEnchant(left)) return null;
            for (Holder<Enchantment> other : current.keySet())
                if (!other.equals(enchantment) && !Enchantment.areCompatible(other, enchantment)) return null;
            next.set(enchantment, Math.max(entry.getIntValue(), current.getLevel(enchantment)));
        }
        EnchantmentHelper.setEnchantments(output, next.toImmutable());
        int prior = Math.max(left.getOrDefault(DataComponents.REPAIR_COST, 0), right.getOrDefault(DataComponents.REPAIR_COST, 0));
        output.set(DataComponents.REPAIR_COST, AnvilMenu.calculateIncreasedRepairCost(prior));
        if (name != null && !name.isBlank() && !name.equals(left.getHoverName().getString()))
            output.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return output;
    }
}
