package com.hooman.hypercrown.crown;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.network.CrownNoticePayload;
import com.hooman.hypercrown.network.CrownPowersPayload;
import com.hooman.hypercrown.network.ModNetwork;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * What the Crown Powers screen asks of the server, checked here: choosing which of the worn crown's passives are on, up to
 * {@link CrownGems#passiveLimit} (not while the escape lock is on, so they can't be swapped mid-fight), and unlocking a
 * gem's next move with a Crown Upgrader of its tier from the inventory (a gem's moves unlock in order; moves still to be
 * made can't be); setting a Hyperswap Module into it, and choosing the moves on its slot's keys ({@link Hyperswap}), not
 * while the escape lock is on either. All of it is saved on the crown, so it goes wherever it goes.
 */
public final class CrownPowers {
    private CrownPowers() {}

    /** How a request turned out. */
    public enum Result { DONE, NO_CROWN, NOT_ITS_OWN, TOO_MANY, IN_FIGHT, OFF, NO_GEM, ALL_UNLOCKED, NOT_NEXT, NOT_MADE, NO_UPGRADER, NO_MODULE, INSTALLED, NOT_INSTALLED, NOT_ASSIGNABLE }

    public static void handle(ServerPlayer p, CrownPowersPayload payload) {
        if (payload.action() == CrownPowersPayload.PASSIVES) choosePassives(p, payload.passives());
        else if (payload.action() == CrownPowersPayload.UNLOCK && payload.gem() >= 0 && payload.gem() < CatastropheGem.values().length)
            unlock(p, CatastropheGem.values()[payload.gem()], payload.slot());
        else if (payload.action() == CrownPowersPayload.INSTALL) install(p);
        else if (payload.action() == CrownPowersPayload.ASSIGN)
            assign(p, payload.slot(), payload.passives().isEmpty() ? null : byKey(payload.passives().get(0)), !payload.passives().isEmpty());
    }

    private static boolean wearing(ServerPlayer p) {
        return CrownHelper.isHypercrown(p) && CrownHelper.isCrownActive(p);
    }

    // ------------------------------------------------------------------ passives

    /** Turns on exactly these passives of the worn crown (by ability key), and the rest off. */
    public static Result choosePassives(ServerPlayer p, List<String> keys) {
        if (!wearing(p)) return Result.NO_CROWN;
        ItemStack crown = CrownHelper.wornCrown(p);
        List<Ability> own = CrownGems.passives(crown);
        List<Ability> chosen = new ArrayList<>();
        for (String key : keys) {
            Ability passive = byKey(key);
            if (passive == null || !own.contains(passive)) return Result.NOT_ITS_OWN;
            if (!chosen.contains(passive)) chosen.add(passive);
        }
        if (chosen.size() > CrownGems.passiveLimit()) {
            notice(p, Component.translatable("message.hypercrown.powers.too_many", CrownGems.passiveLimit()).withStyle(ChatFormatting.RED));
            return Result.TOO_MANY;
        }
        long lock = CrownHelper.escapeLockLeft(p);
        if (lock > 0) {
            notice(p, Component.translatable("message.hypercrown.powers.in_fight", CrownHelper.timeLeft(lock)).withStyle(ChatFormatting.RED));
            return Result.IN_FIGHT;
        }
        chosen.sort(Comparator.comparingInt(own::indexOf));
        CrownGems.choosePassives(crown, chosen);
        syncCrown(p);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6f, 1.3f);
        return Result.DONE;
    }

    private static Ability byKey(String key) {
        for (Ability ability : Ability.values()) if (ability.key().equals(key)) return ability;
        return null;
    }

    // ------------------------------------------------------------------ unlocking moves

    /** Spends a Crown Upgrader on the worn crown's gem's move {@code slot} (it must be that gem's next locked move). */
    public static Result unlock(ServerPlayer p, CatastropheGem gem, int slot) {
        if (!CrownMoves.progression()) {
            notice(p, Component.translatable("message.hypercrown.powers.progression_off"));
            return Result.OFF;
        }
        if (!wearing(p)) return Result.NO_CROWN;
        ItemStack crown = CrownHelper.wornCrown(p);
        if (!CrownGems.has(crown, gem)) return Result.NO_GEM;
        int unlocked = CrownMoves.unlocked(crown, gem);
        if (unlocked >= CrownMoves.COUNT) return Result.ALL_UNLOCKED;
        Component gemName = Component.translatable("item.hypercrown." + gem.id());
        if (slot != unlocked) {
            notice(p, Component.translatable("message.hypercrown.powers.not_next", Component.translatable(CrownMoves.langKey(gem, unlocked))).withStyle(ChatFormatting.RED));
            return Result.NOT_NEXT;
        }
        Ability move = CrownMoves.move(gem, slot);
        if (move == null) {
            notice(p, Component.translatable("message.hypercrown.powers.not_made", gemName).withStyle(ChatFormatting.RED));
            return Result.NOT_MADE;
        }
        Item upgrader = ModRegistries.upgrader(CrownMoves.tier(slot));
        if (!p.getAbilities().instabuild) {
            int at = find(p.getInventory(), upgrader);
            if (at < 0) {
                notice(p, Component.translatable("message.hypercrown.powers.no_upgrader", upgrader.getDescription()).withStyle(ChatFormatting.RED));
                return Result.NO_UPGRADER;
            }
            p.getInventory().getItem(at).shrink(1);
        }
        CrownMoves.setUnlocked(crown, gem, slot);
        syncCrown(p);
        var level = p.serverLevel();
        level.playSound(null, p.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 1f, 1.1f);
        level.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8f, 1.5f);
        level.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getEyeY() + 0.4, p.getZ(), 24, 0.3, 0.2, 0.3, 0.06);
        CrownVisuals.send(level, p, gem, CrownVisuals.MODE_SOCKET, p.getEyePosition().add(0, 0.35, 0), null, 1.6f, 30);
        notice(p, Component.translatable("message.hypercrown.powers.unlocked", Component.translatable(move.langKey()), gemName)
                .withStyle(s -> s.withColor(CrownGems.tint(gem))));
        ModNetwork.syncTo(p);
        return Result.DONE;
    }

    // ------------------------------------------------------------------ the Hyperswap Module

    /** Sets a Hyperswap Module from the inventory into the worn crown (one to a crown; it stays in it). */
    public static Result install(ServerPlayer p) {
        if (!wearing(p)) return Result.NO_CROWN;
        ItemStack crown = CrownHelper.wornCrown(p);
        if (Hyperswap.installed(crown)) return Result.INSTALLED;
        if (!p.getAbilities().instabuild) {
            int at = find(p.getInventory(), ModRegistries.HYPERSWAP_MODULE.get());
            if (at < 0) {
                notice(p, Component.translatable("message.hypercrown.powers.no_module").withStyle(ChatFormatting.RED));
                return Result.NO_MODULE;
            }
            p.getInventory().getItem(at).shrink(1);
        }
        Hyperswap.install(crown);
        syncCrown(p);
        var level = p.serverLevel();
        level.playSound(null, p.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 1f, 1.3f);
        level.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8f, 1.8f);
        level.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getEyeY() + 0.4, p.getZ(), 24, 0.3, 0.2, 0.3, 0.06);
        notice(p, Component.translatable("message.hypercrown.powers.module_installed").withStyle(ChatFormatting.LIGHT_PURPLE));
        return Result.DONE;
    }

    /**
     * Puts a move on one of the Hyperswap slot's keys (or clears it, for null): a move of a gem set in the crown, unlocked
     * there; taken off any other key it was on. Not while the escape lock is on.
     */
    public static Result assign(ServerPlayer p, int slot, Ability move) {
        return assign(p, slot, move, move != null);
    }

    private static Result assign(ServerPlayer p, int slot, Ability move, boolean asked) {
        if (!wearing(p)) return Result.NO_CROWN;
        ItemStack crown = CrownHelper.wornCrown(p);
        if (!Hyperswap.installed(crown)) return Result.NOT_INSTALLED;
        if (slot < 0 || slot >= CrownMoves.COUNT || asked && !Hyperswap.assignable(crown, move)) return Result.NOT_ASSIGNABLE;
        long lock = CrownHelper.escapeLockLeft(p);
        if (lock > 0) {
            notice(p, Component.translatable("message.hypercrown.powers.in_fight_keys", CrownHelper.timeLeft(lock)).withStyle(ChatFormatting.RED));
            return Result.IN_FIGHT;
        }
        Hyperswap.assign(crown, slot, move);
        syncCrown(p);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6f, move == null ? 0.9f : 1.5f);
        return Result.DONE;
    }

    /**
     * Sends the worn crown to its wearer's game now, as it is after a change made to it in place, so Crown Powers shows the
     * change at once (the head slot is marked as unknown on their side, so the next sync can't think it unchanged).
     */
    public static void syncCrown(ServerPlayer p) {
        p.inventoryMenu.setRemoteSlot(net.minecraft.world.inventory.InventoryMenu.ARMOR_SLOT_START, ItemStack.EMPTY);
        p.inventoryMenu.broadcastChanges();
    }

    /** The inventory slot holding an item, or -1. */
    private static int find(Inventory inventory, Item item) {
        for (int i = 0; i < inventory.getContainerSize(); i++) if (inventory.getItem(i).is(item)) return i;
        return -1;
    }

    /** Tells the player how a request went: in the Crown Powers screen if it is open, on the action bar if not. */
    private static void notice(ServerPlayer p, Component message) {
        if (p instanceof net.neoforged.neoforge.common.util.FakePlayer || !p.connection.hasChannel(CrownNoticePayload.TYPE)) {
            p.displayClientMessage(message, true);
            return;
        }
        CrownHelper.send(p, new CrownNoticePayload(message));
    }
}
