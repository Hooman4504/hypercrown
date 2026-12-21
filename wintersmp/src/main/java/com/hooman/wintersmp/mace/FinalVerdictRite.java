package com.hooman.wintersmp.mace;

import com.hooman.hypercrown.event.Trackables;
import com.hooman.hypercrown.quest.AltarRite;
import com.hooman.wintersmp.WinterRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Final Verdict's ritual at Hypercrown's Forging Altar: the three named maces and the Dragon Egg, dropped on its
 * platform by one player. The maces are forged into The Final Verdict; the egg is only needed, and comes back with it
 * (only the Hypercrown's awakening uses the egg up). Once a world.
 */
public final class FinalVerdictRite implements AltarRite {
    public static final String ID = "wintersmp:final_verdict";

    private static List<Item> parts() {
        return List.of(WinterRegistries.mace(MaceKind.WIND_BURST).get(), WinterRegistries.mace(MaceKind.DENSITY).get(),
                WinterRegistries.mace(MaceKind.BREACH).get(), Items.DRAGON_EGG);
    }

    @Override public String id() { return ID; }

    @Override public Component name() { return Component.translatable("rite.wintersmp.final_verdict"); }

    @Override public ItemStack preview() { return new ItemStack(WinterRegistries.mace(MaceKind.FINAL_VERDICT).get()); }

    @Override
    public boolean part(ItemStack stack) {
        for (Item item : parts()) if (stack.is(item)) return true;
        return false;
    }

    @Override
    public @Nullable List<ItemEntity> gather(List<ItemEntity> dropped) {
        List<ItemEntity> used = new ArrayList<>();
        for (Item item : parts()) {
            ItemEntity found = null;
            for (ItemEntity entity : dropped) if (entity.isAlive() && entity.getItem().is(item)) { found = entity; break; }
            if (found == null) return null;
            used.add(found);
        }
        return used;
    }

    @Override
    public List<Component> missing(List<ItemEntity> dropped) {
        List<Component> missing = new ArrayList<>();
        for (Item item : parts()) {
            boolean there = false;
            for (ItemEntity entity : dropped) there |= entity.isAlive() && entity.getItem().is(item);
            if (!there) missing.add(new ItemStack(item).getHoverName());
        }
        return missing;
    }

    @Override
    public @Nullable Component refuse(ServerPlayer player) {
        return Maces.made(player.server, MaceKind.FINAL_VERDICT) ? Component.translatable("message.wintersmp.verdict_made") : null;
    }

    @Override
    public ItemStack finish(ServerPlayer player, List<ItemStack> offered, List<ItemStack> back) {
        for (ItemStack stack : offered) {
            if (stack.is(Items.DRAGON_EGG)) back.add(stack);
            else if (stack.getItem() instanceof NamedMaceItem mace) Trackables.Seen.get(player.server).forget(Maces.key(mace.kind()));
        }
        ItemStack verdict = Maces.make(player.server, MaceKind.FINAL_VERDICT);
        return verdict.isEmpty() ? Maces.stack(MaceKind.FINAL_VERDICT, player.server.registryAccess()) : verdict;
    }
}
