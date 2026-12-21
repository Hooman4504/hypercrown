package com.hooman.hypercrown.quest;

import com.hooman.hypercrown.block.ForgingAltarBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** The rites other mods add to the Forging Altar ({@link AltarRite}), and what the altar does with their parts. */
public final class AltarRites {
    private AltarRites() {}

    private static final List<AltarRite> RITES = new CopyOnWriteArrayList<>();

    public static void register(AltarRite rite) {
        if (byId(rite.id()) != null) throw new IllegalStateException("An altar rite named " + rite.id() + " is already registered");
        RITES.add(rite);
    }

    public static @Nullable AltarRite byId(String id) {
        for (AltarRite rite : RITES) if (rite.id().equals(id)) return rite;
        return null;
    }

    /**
     * Items one player dropped on the platform: any rite's parts are dealt with here (all there: the ritual begins; some
     * left for {@link ForgingQuests#WAIT_TICKS}: given back, with what's missing). Returns the items left for the
     * questlines.
     */
    static List<ItemEntity> dropped(ServerPlayer player, ForgingAltarBlockEntity altar, List<ItemEntity> items) {
        if (RITES.isEmpty()) return items;
        List<ItemEntity> rest = new ArrayList<>(items);
        for (AltarRite rite : RITES) {
            List<ItemEntity> parts = new ArrayList<>();
            for (ItemEntity item : rest) if (item.isAlive() && rite.part(item.getItem())) parts.add(item);
            if (parts.isEmpty()) continue;
            rest.removeAll(parts);
            if (altar.busy()) {
                for (ItemEntity part : parts) ForgingQuests.giveBack(player, part);
                ForgingQuests.tell(player, "message.hypercrown.altar.busy", ChatFormatting.RED, altar.forgerName());
                continue;
            }
            Component refused = rite.refuse(player);
            if (refused != null) {
                for (ItemEntity part : parts) ForgingQuests.giveBack(player, part);
                player.displayClientMessage(refused.copy().withStyle(ChatFormatting.RED), true);
                continue;
            }
            List<ItemEntity> used = rite.gather(parts);
            if (used != null) {
                List<ItemStack> offered = new ArrayList<>();
                for (ItemEntity part : used) {
                    offered.add(part.getItem().split(1));
                    if (part.getItem().isEmpty()) part.discard();
                }
                for (ItemEntity part : parts) if (part.isAlive() && !part.getItem().isEmpty()) ForgingQuests.giveBack(player, part);
                altar.beginRite(player, rite, offered);
                continue;
            }
            boolean stale = false;
            for (ItemEntity part : parts) stale |= part.getAge() >= ForgingQuests.WAIT_TICKS;
            if (!stale) continue; // the rest may still be on its way
            List<Component> missing = rite.missing(parts);
            for (ItemEntity part : parts) ForgingQuests.giveBack(player, part);
            ForgingQuests.tell(player, "message.hypercrown.altar.rite_missing", ChatFormatting.RED, rite.name(), ForgingQuests.list(missing));
        }
        return rest;
    }
}
