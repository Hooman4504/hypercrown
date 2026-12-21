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

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The combat timer: a player who hits or is hit by another player (arrows, tamed pets and gem moves included, by whoever
 * they belong to) is in combat for three minutes, refreshed by every hit. While it runs an Elytra won't open, and one
 * already gliding closes ({@code mixin/PlayerMixin}); leaving the game is recorded ({@link CombatLog}). Kept in memory:
 * a restart ends every fight.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class Combat {
    private Combat() {}

    /** A fight: until when (server ticks), against whom (the last other player). */
    public record Fight(long until, String opponent) {}

    private static final Map<UUID, Fight> FIGHTS = new HashMap<>();
    /** The client's own timer, ticks left, as the server last said (for the Elytra check on the client). */
    public static volatile int clientCombatTicks;
    private static long clientUntil;

    public static long now(ServerPlayer player) {
        return player.getServer().getTickCount();
    }

    public static @Nullable Fight fight(ServerPlayer player) {
        Fight fight = FIGHTS.get(player.getUUID());
        return fight != null && fight.until() > now(player) ? fight : null;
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
        start(a, b.getGameProfile().getName());
        start(b, a.getGameProfile().getName());
    }

    private static void start(ServerPlayer player, String opponent) {
        int ticks = WinterConfig.COMBAT_SECONDS.get() * 20;
        boolean fresh = fight(player) == null;
        FIGHTS.put(player.getUUID(), new Fight(now(player) + ticks, opponent));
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
    }

    static void forget(UUID player) {
        FIGHTS.remove(player);
    }
}
