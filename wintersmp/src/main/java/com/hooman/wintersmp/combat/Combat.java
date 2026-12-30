package com.hooman.wintersmp.combat;

import com.hooman.wintersmp.WinterConfig;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.network.CombatStatePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The combat timer: a player who hits or is hit by another player (arrows, tamed pets and gem moves included, by whoever
 * they belong to) is in combat for three minutes, refreshed by every hit. While it runs an Elytra won't open, and one
 * already gliding closes ({@code mixin/PlayerMixin}); leaving the game is recorded ({@link CombatLog}). Two players can
 * call their fight off ({@link Truce}). Kept in memory: a restart ends every fight.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class Combat {
    private Combat() {}

    /** A fight: until when (server ticks), against whom. */
    public record Fight(long until, String opponent) {}

    /** Each player's fights, by opponent, the last one hit or hit by last. */
    private static final Map<UUID, LinkedHashMap<UUID, Fight>> FIGHTS = new HashMap<>();
    /** The client's own timer, ticks left, as the server last said (for the Elytra check on the client). */
    public static volatile int clientCombatTicks;
    private static long clientUntil;

    public static long now(ServerPlayer player) {
        return player.getServer().getTickCount();
    }

    /** The fight that keeps this player in combat: the one with the longest left, which is with the last player. */
    public static @Nullable Fight fight(ServerPlayer player) {
        Map<UUID, Fight> fights = FIGHTS.get(player.getUUID());
        if (fights == null) return null;
        Fight last = null;
        for (Fight fight : fights.values()) {
            if (fight.until() > now(player) && (last == null || fight.until() >= last.until())) last = fight;
        }
        return last;
    }

    /** Who this player last fought, while that fight's timer runs (they may have left). */
    public static @Nullable UUID lastOpponent(ServerPlayer player) {
        UUID last = null;
        long until = now(player);
        for (Map.Entry<UUID, Fight> e : FIGHTS.getOrDefault(player.getUUID(), new LinkedHashMap<>()).entrySet()) {
            if (e.getValue().until() > now(player) && e.getValue().until() >= until) {
                last = e.getKey();
                until = e.getValue().until();
            }
        }
        return last;
    }

    private static boolean has(UUID player, UUID opponent, long now) {
        Map<UUID, Fight> fights = FIGHTS.get(player);
        Fight fight = fights == null ? null : fights.get(opponent);
        return fight != null && fight.until() > now;
    }

    /** Everyone this player is in a fight with, theirs or the other's (who may have died and come back since). */
    static List<UUID> opponents(ServerPlayer player) {
        UUID id = player.getUUID();
        Set<UUID> all = new LinkedHashSet<>(FIGHTS.keySet());
        if (FIGHTS.containsKey(id)) all.addAll(FIGHTS.get(id).keySet());
        List<UUID> out = new ArrayList<>();
        for (UUID other : all) {
            if (has(id, other, now(player)) || has(other, id, now(player))) out.add(other);
        }
        return out;
    }

    /** Ends the fight between two players, leaving any they have with others. */
    static void endBetween(UUID a, UUID b) {
        drop(a, b);
        drop(b, a);
        Truce.withdraw(a, b);
        Truce.withdraw(b, a);
    }

    private static void drop(UUID player, UUID opponent) {
        Map<UUID, Fight> fights = FIGHTS.get(player);
        if (fights != null && fights.remove(opponent) != null && fights.isEmpty()) FIGHTS.remove(player);
    }

    public static boolean inCombat(Player player) {
        if (player.level().isClientSide) return clientInCombat();
        return player instanceof ServerPlayer server && fight(server) != null;
    }

    public static int ticksLeft(ServerPlayer player) {
        Fight fight = fight(player);
        return fight == null ? 0 : (int) (fight.until() - now(player));
    }

    /** Starts (or refreshes) the timer for both. */
    public static void tag(ServerPlayer a, ServerPlayer b) {
        if (a == b) return;
        // A new fight: a truce offered in an old one is no part of it.
        if (!has(a.getUUID(), b.getUUID(), now(a)) && !has(b.getUUID(), a.getUUID(), now(a))) endBetween(a.getUUID(), b.getUUID());
        start(a, b);
        start(b, a);
    }

    private static void start(ServerPlayer player, ServerPlayer opponent) {
        int ticks = WinterConfig.COMBAT_SECONDS.get() * 20;
        boolean fresh = fight(player) == null;
        LinkedHashMap<UUID, Fight> fights = FIGHTS.computeIfAbsent(player.getUUID(), k -> new LinkedHashMap<>());
        long now = now(player);
        fights.values().removeIf(fight -> fight.until() <= now);
        fights.remove(opponent.getUUID());
        fights.put(opponent.getUUID(), new Fight(now + ticks, opponent.getGameProfile().getName()));
        sync(player);
        if (fresh && player.isFallFlying()) closeElytra(player);
    }

    public static void end(ServerPlayer player) {
        if (FIGHTS.remove(player.getUUID()) != null) sync(player);
    }

    /** Tells the client how long its timers have left. */
    public static void sync(ServerPlayer player) {
        int combat = ticksLeft(player);
        PacketDistributor.sendToPlayer(player, new CombatStatePayload(combat, WinterConfig.COMBAT_SECONDS.get() * 20,
                Lunge.ticksLeft(player), WinterConfig.LUNGE_COOLDOWN_SECONDS.get() * 20));
    }

    /** The player behind a hit: the attacker, or a projectile's shooter, or a pet's owner. */
    public static @Nullable ServerPlayer attacker(DamageSource source) {
        Entity entity = source.getEntity();
        if (entity instanceof ServerPlayer player) return player;
        if (entity instanceof OwnableEntity pet && pet.getOwner() instanceof ServerPlayer owner) return owner;
        return null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim) || event.getAmount() <= 0) return;
        ServerPlayer attacker = attacker(event.getSource());
        if (attacker == null || attacker == victim || attacker.isCreative() || attacker.isSpectator()) return;
        tag(attacker, victim);
    }

    /** No gliding in combat. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.isFallFlying() && fight(player) != null) closeElytra(player);
    }

    private static void closeElytra(ServerPlayer player) {
        player.stopFallFlying();
        player.displayClientMessage(Component.translatable("message.wintersmp.elytra_locked", clock(ticksLeft(player)))
                .withStyle(ChatFormatting.RED), true);
    }

    /** Dying ends your fight; your killer's goes on. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) end(player);
    }

    /** "2:41". */
    public static String clock(int ticks) {
        int seconds = (ticks + 19) / 20;
        return seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }

    // ------------------------------------------------------------------ the client's copy

    public static void clientReceive(int ticks, long clientTime) {
        clientCombatTicks = ticks;
        clientUntil = clientTime + ticks;
    }

    private static boolean clientInCombat() {
        return clientUntil > ClientClock.now();
    }

    /** The client's tick count, kept by {@code client/WinterClient}. */
    public static final class ClientClock {
        public static volatile long ticks;

        public static long now() {
            return ticks;
        }
    }

    /** Forgets every fight (tests). */
    public static void clearAll() {
        FIGHTS.clear();
        Truce.clearAll();
    }

    static void forget(UUID player) {
        FIGHTS.remove(player);
    }
}
