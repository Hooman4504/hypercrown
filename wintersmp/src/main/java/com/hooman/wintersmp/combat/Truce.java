package com.hooman.wintersmp.combat;

import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.wintersmp.WinterSmp;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Calling a fight off: when two players fighting each other have both said "mb all" in chat, their fight is over. It is
 * between those two only, so a friend can't talk someone out of another player's fight; who is still in one with someone
 * else stays in combat with them. What was said stands while that fight lasts, unless the one who said it hits again.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class Truce {
    private Truce() {}

    private static final Pattern WORDS = Pattern.compile("\\bmb\\s+all\\b", Pattern.CASE_INSENSITIVE);
    /** Who has said it, and to whom: everyone they were fighting then. */
    private static final Map<UUID, Set<UUID>> OFFERS = new HashMap<>();

    public static boolean isOffer(String text) {
        return WORDS.matcher(text).find();
    }

    /** After team chat, which cancels what it takes: words the other side can't see don't count. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onChat(ServerChatEvent event) {
        if (isOffer(event.getRawText())) offer(event.getPlayer());
    }

    /** Offers a truce to everyone this player is fighting, ending the fight with each who has offered one too. */
    public static void offer(ServerPlayer player) {
        for (UUID id : Combat.opponents(player)) {
            ServerPlayer other = online(player, id);
            if (other == null) continue; // left: nobody to agree with
            if (OFFERS.getOrDefault(id, Set.of()).contains(player.getUUID())) {
                Combat.endBetween(player.getUUID(), id);
                over(player, other.getGameProfile().getName());
                over(other, player.getGameProfile().getName());
            } else {
                OFFERS.computeIfAbsent(player.getUUID(), k -> new HashSet<>()).add(id);
                other.displayClientMessage(Component.translatable("message.wintersmp.truce_offer",
                        player.getGameProfile().getName()).withStyle(ChatFormatting.YELLOW), true);
            }
        }
    }

    private static @Nullable ServerPlayer online(ServerPlayer player, UUID id) {
        for (ServerLevel level : player.getServer().getAllLevels()) {
            if (level.getPlayerByUUID(id) instanceof ServerPlayer other) return other;
        }
        return null;
    }

    private static void over(ServerPlayer player, String with) {
        Combat.sync(player);
        Combat.Fight left = Combat.fight(player);
        MutableComponent line = left == null ? Component.translatable("message.wintersmp.truce", with)
                : Component.translatable("message.wintersmp.truce_partly", with, left.opponent());
        player.displayClientMessage(line.withStyle(left == null ? ChatFormatting.GREEN : ChatFormatting.YELLOW), true);
        // Hypercrown's own memory of the fight: it locks escapes, and drops the crown of a holder who logs out.
        if (left == null) CrownHelper.data(player).lastPvpTick = -10_000;
    }

    /** Hitting someone takes back a truce offered to them (thorns don't: they are not the wearer's doing). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim) || event.getAmount() <= 0 || event.getSource().is(DamageTypes.THORNS)) return;
        ServerPlayer attacker = Combat.attacker(event.getSource());
        if (attacker != null) withdraw(attacker.getUUID(), victim.getUUID());
    }

    static void withdraw(UUID from, UUID to) {
        Set<UUID> offered = OFFERS.get(from);
        if (offered != null && offered.remove(to) && offered.isEmpty()) OFFERS.remove(from);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        OFFERS.remove(event.getEntity().getUUID());
    }

    static void clearAll() {
        OFFERS.clear();
    }
}
