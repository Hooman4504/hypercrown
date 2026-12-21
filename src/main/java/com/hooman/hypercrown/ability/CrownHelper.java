package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.network.ClientCrownState;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.UUID;

/**
 * Central "does this player get crown powers?" check, safe to call on both sides.
 *
 * <p>A Hypercrown comes in two states. As crafted it is an ordinary item: anyone may wear it, it holds a few gems, and
 * each gem set in it gives its ability and passives ({@link CrownGems}). Awakened at the Dragon Egg it becomes the
 * world's one crown: it carries an owner and the world's crown ID, holds all ten gems, and is the crown the forge, the
 * ward and the contest are about. An awakened crown only works if it is the world's recorded crown on its recorded
 * owner, so stale, reset or copied ones are inert.</p>
 */
public final class CrownHelper {
    private CrownHelper() {}

    public static ItemStack wornCrown(Player p) {
        ItemStack s = p.getItemBySlot(EquipmentSlot.HEAD);
        return isCrown(s) ? s : ItemStack.EMPTY;
    }

    public static boolean isCrown(ItemStack stack) {
        return stack.is(ModRegistries.HYPERCROWN.get()) || stack.is(ModRegistries.TACTICAL_CROWN.get());
    }

    public static boolean isHypercrown(Player p) {
        return p.getItemBySlot(EquipmentSlot.HEAD).is(ModRegistries.HYPERCROWN.get());
    }

    public static boolean isTacticalCrown(Player p) {
        return p.getItemBySlot(EquipmentSlot.HEAD).is(ModRegistries.TACTICAL_CROWN.get());
    }

    public static boolean isCrownActive(Player p) {
        if (!HypercrownConfig.SPEC.isLoaded() || !HypercrownConfig.CROWN_ENABLED.get()) return false;
        ItemStack stack = wornCrown(p);
        if (stack.isEmpty()) return false;
        if (stack.is(ModRegistries.TACTICAL_CROWN.get())) return true;
        CrownOwner owner = stack.get(ModRegistries.OWNER.get());
        if (owner == null) return true; // a crafted crown is anyone's to wear
        return HypercrownConfig.ALLOW_TRANSFER.get() || owner.id().equals(p.getUUID());
    }

    /**
     * Server-side: is the worn Hypercrown the world's awakened crown, held by its recorded owner?
     * Use this (not {@link #isCrownActive}) for what only the awakened crown does: the forge, the ward, the contest.
     */
    public static boolean isCanonicalHypercrown(ServerPlayer p) {
        return isHypercrown(p) && isCrownActive(p) && isCanonical(p, wornCrown(p));
    }

    /** Client or server: whether the worn Hypercrown is awakened and (as far as this side knows) the world's own. */
    public static boolean isAwakened(Player p) {
        if (!isHypercrown(p) || !isCrownActive(p) || !CrownGems.awakened(wornCrown(p))) return false;
        return p instanceof ServerPlayer serverPlayer ? isCanonical(serverPlayer, wornCrown(p))
                : !p.level().isClientSide || ClientCrownState.hypercrownAllowed(p.getUUID());
    }

    private static boolean isCanonical(ServerPlayer serverPlayer, ItemStack crown) {
        if (com.hooman.hypercrown.event.CrownContest.excluded(serverPlayer)) return false;
        CrownWorldData worldData = CrownWorldData.get(serverPlayer.getServer());
        CrownOwner owner = crown.get(ModRegistries.OWNER.get());
        if (owner == null || !owner.id().equals(worldData.currentOwner())) return false;
        UUID itemId = crown.get(ModRegistries.CROWN_ID.get());
        if (itemId == null) { // a crown from before crowns carried an ID
            if (worldData.crownId() != null) return false;
            itemId = UUID.randomUUID();
            crown.set(ModRegistries.CROWN_ID.get(), itemId);
            worldData.claimLegacyCrownId(itemId);
        }
        return itemId.equals(worldData.crownId());
    }

    /** Whether this crown's gems work for this wearer: always for a crafted crown, and for an awakened one only if it is the world's. */
    private static boolean crownWorks(Player p, ItemStack crown) {
        if (!CrownGems.awakened(crown)) return true;
        if (p instanceof ServerPlayer serverPlayer) return isCanonical(serverPlayer, crown);
        // The client can't see the world record, so it uses the server's verdict (synced every 10 ticks);
        // otherwise a copied crown would still get client-predicted flight and instant mining.
        return !p.level().isClientSide || ClientCrownState.hypercrownAllowed(p.getUUID());
    }

    /**
     * Whether a worn Hypercrown holds this player's gems: while one is on and works, the catastrophe gems they carry do
     * nothing of their own (no ability, ultimate or passive), since their power lies in the crown. Setting gems in the
     * crown still works.
     */
    public static boolean sealsGems(Player p) {
        if (p instanceof ServerPlayer sp && com.hooman.hypercrown.event.CrownContest.excluded(sp)) return true;
        return isHypercrown(p) && isCrownActive(p);
    }

    /**
     * Whether this Hypercrown ability is on the worn crown's keys right now: one of the moves of the gem it is switched to,
     * or on the Hyperswap slot, one of the moves put on its keys. Abilities that are not the Hypercrown's are always "on".
     */
    public static boolean onActiveGem(Player p, Ability a) {
        CatastropheGem gem = CrownGems.source(a);
        if (gem == null || !isHypercrown(p)) return true;
        if (com.hooman.hypercrown.crown.Hyperswap.on(wornCrown(p))) return com.hooman.hypercrown.crown.Hyperswap.keyOf(wornCrown(p), a) >= 0;
        CrownGems.Socketed active = CrownGems.active(wornCrown(p));
        return active != null && active.gem() == gem;
    }

    public static boolean has(Player p, Ability a) {
        if (!isCrownActive(p) || !HypercrownConfig.enabled(a)) return false;
        ItemStack crown = wornCrown(p);
        // A banned crown does nothing (and comes off at once); nor does a banned gem's part of a Hypercrown.
        if (com.hooman.hypercrown.ban.BanEnforcer.ban(p, crown) != null) return false;
        if (crown.is(ModRegistries.TACTICAL_CROWN.get())) return hasTactical(crown, a);
        // The Hypercrown: the ability's gem must be set in it.
        CatastropheGem gem = CrownGems.source(a);
        if (gem == null || !CrownGems.has(crown, gem) || !crownWorks(p, crown)) return false;
        if (com.hooman.hypercrown.ban.BanEnforcer.gem(p, gem) != null) return false;
        // Only the passives chosen (up to the limit) work, and only the moves unlocked.
        if (a.active ? !com.hooman.hypercrown.crown.CrownMoves.unlocked(crown, a) : !CrownGems.passiveOn(crown, a)) return false;
        // With its ward broken, the crown's wearer loses the defenses that would otherwise make them unkillable.
        return !(com.hooman.hypercrown.event.CrownWard.suppresses(a) && com.hooman.hypercrown.event.CrownWard.exposed(p));
    }

    /**
     * Whether this is one of the worn Hypercrown's moves still to be unlocked: its gem is set in the crown, but not enough
     * Crown Upgraders have been used on it yet ({@link com.hooman.hypercrown.crown.CrownMoves#unlocked}).
     */
    public static boolean locked(Player p, Ability a) {
        if (!a.active || !isHypercrown(p)) return false;
        ItemStack crown = wornCrown(p);
        CatastropheGem gem = CrownGems.source(a);
        return gem != null && CrownGems.has(crown, gem) && !com.hooman.hypercrown.crown.CrownMoves.unlocked(crown, a);
    }

    private static boolean hasTactical(ItemStack crown, Ability a) {
        if (a.tactical()) return true;
        if (a != Ability.SPEED && a != Ability.DAMAGE_REDUCTION && a != Ability.WEAPON_MASTERY
                && a != Ability.KNOCKBACK_IMMUNITY) return false;
        int sockets = crown.getOrDefault(ModRegistries.SOCKETED_GEMS.get(), 0);
        return (sockets & (1 << a.ordinal())) != 0;
    }

    /**
     * How strong the worn Hypercrown's scaled powers are: {@code powerScale} times the crown's resonance, which grows
     * with every gem set in it. 0 without a Hypercrown.
     */
    public static double power(Player p) {
        if (!isHypercrown(p)) return 0;
        return HypercrownConfig.POWER_SCALE.get() * CrownGems.resonance(wornCrown(p));
    }

    /** A tuning value at the worn Hypercrown's strength. */
    public static double scaled(Player p, ModConfigSpec.DoubleValue value) {
        return value.get() * power(p);
    }

    public static CrownPlayerData data(Player p) {
        return p.getData(ModRegistries.PLAYER_DATA);
    }

    /**
     * Ticks left before this player may use a move that takes them out of a fight (Shadowstalk, Anchor's return): the
     * escape lock runs {@code escapeLockSeconds} from their last hit on, or by, another player. 0 if it isn't on.
     */
    public static long escapeLockLeft(ServerPlayer p) {
        if (data(p).noCooldowns) return 0;
        long until = data(p).lastPvpTick + HypercrownConfig.ESCAPE_LOCK_SECONDS.get() * 20L;
        return Math.max(0, until - serverTime(p));
    }

    /** Tells the player a move is held by the escape lock, and returns true, if it is on. */
    public static boolean escapeLocked(ServerPlayer p, com.hooman.hypercrown.ability.Ability move) {
        long left = escapeLockLeft(p);
        if (left <= 0) return false;
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.hypercrown.escape_locked",
                net.minecraft.network.chat.Component.translatable(move.langKey()), Shadowstalk.clock(left))
                .withStyle(net.minecraft.ChatFormatting.RED), true);
        return true;
    }

    /**
     * Sends one of the mod's payloads to a player, if their game can take it: not to a fake player, nor to a client
     * without the mod (or a test's stand-in, whose connection goes nowhere).
     */
    public static void send(ServerPlayer p, net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
        if (p instanceof net.neoforged.neoforge.common.util.FakePlayer || !p.connection.hasChannel(payload.type())) return;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, payload);
    }

    /** How long a cooldown has left, for a message: "12s", "4:05", or "5:59:59". */
    public static String timeLeft(long ticks) {
        long seconds = (ticks + 19) / 20;
        if (seconds < 60) return seconds + "s";
        if (seconds < 3600) return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
        return String.format(java.util.Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    public static long serverTime(Player p) {
        return p instanceof ServerPlayer serverPlayer
                ? serverPlayer.getServer().overworld().getGameTime()
                : p.level().getGameTime();
    }
}
