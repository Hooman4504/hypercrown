package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownPlayerData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The Hypercrown's ward. The crown's defenses are close to unbreakable, so on their own only a single huge blow could
 * kill its wearer. The ward turns that into a fight a team wins: every hit drains it by the hit's raw damage, faster the
 * more players are attacking, and no one hit can drain more than a share of it. While it holds, no single hit can kill
 * the wearer. When it breaks, the wearer is exposed for a few seconds, with most of the crown's defenses gone (see
 * {@link #suppresses}), and then the ward comes back partly restored. It refills slowly under attack and quickly once the
 * attacks stop.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class CrownWard {
    private CrownWard() {}

    private static final int STATUS_TICKS = 10;
    /** Players within this range hear and see the ward break. */
    private static final double BREAK_NOTICE_RANGE = 64;

    public static boolean enabled() {
        return HypercrownConfig.SPEC.isLoaded() && HypercrownConfig.CROWN_WARD.get();
    }

    /** Whether the ward applies to this player: they wear an active Hypercrown, not the Crown of Tactics. */
    public static boolean applies(Player player) {
        return enabled() && CrownHelper.isHypercrown(player) && CrownHelper.isCrownActive(player) && !CrownSeasons.ascended(player);
    }

    private static double max() {
        return HypercrownConfig.WARD_POINTS.get();
    }

    /** The ward's points, starting full. */
    public static double points(Player player) {
        CrownPlayerData data = CrownHelper.data(player);
        if (data.wardPoints < 0) data.wardPoints = max();
        return data.wardPoints;
    }

    public static boolean exposed(Player player) {
        return enabled() && CrownHelper.serverTime(player) < CrownHelper.data(player).wardExposedUntil;
    }

    /** The crown's defenses that stop working while its wearer is exposed. */
    public static boolean suppresses(Ability ability) {
        return ability == Ability.INVINCIBILITY_FRAMES || ability == Ability.DAMAGE_REFLECTION || ability == Ability.KNOCKBACK_IMMUNITY;
    }

    /** How much of a raw hit drains the ward, given how many players have been attacking. */
    static double factor(int players) {
        int counted = Math.max(1, Math.min(players, HypercrownConfig.WARD_MAX_PLAYERS.get()));
        return HypercrownConfig.WARD_SOLO_FACTOR.get() + HypercrownConfig.WARD_FACTOR_PER_PLAYER.get() * (counted - 1);
    }

    /**
     * A hit of {@code raw} damage, from {@code attacker} if a player threw it. Drains the ward and breaks it if it runs
     * out. Called for every hit the crown doesn't make the wearer immune to, including ones its invulnerability frames
     * then cancel, so that a team's rapid hits always count. Returns the ward points drained.
     */
    public static double drain(ServerPlayer wearer, DamageSource source, double raw) {
        CrownPlayerData data = CrownHelper.data(wearer);
        long now = CrownHelper.serverTime(wearer);
        data.wardLastHit = now;
        if (exposed(wearer)) return 0;
        long window = HypercrownConfig.WARD_ATTACKER_WINDOW_SECONDS.get() * 20L;
        data.wardAttackers.values().removeIf(at -> now - at > window);
        if (source.getEntity() instanceof Player attacker && attacker != wearer) data.wardAttackers.put(attacker.getUUID(), now);
        double drained = Math.min(raw * factor(data.wardAttackers.size()), max() * HypercrownConfig.WARD_MAX_HIT_SHARE.get());
        data.wardPoints = Math.max(0, points(wearer) - drained);
        if (data.wardPoints <= 0) breakWard(wearer, now);
        if (source.getEntity() instanceof ServerPlayer attacker && attacker != wearer) showTo(attacker, wearer);
        return drained;
    }

    private static void breakWard(ServerPlayer wearer, long now) {
        CrownPlayerData data = CrownHelper.data(wearer);
        int exposedTicks = HypercrownConfig.WARD_EXPOSED_SECONDS.get() * 20;
        data.wardExposedUntil = now + exposedTicks;
        data.wardBrokeAt = now;
        wearer.addEffect(new MobEffectInstance(MobEffects.GLOWING, exposedTicks, 0, false, false, false));
        ServerLevel level = wearer.serverLevel();
        level.playSound(null, wearer.blockPosition(), SoundEvents.SHIELD_BREAK, SoundSource.PLAYERS, 2f, 0.6f);
        level.playSound(null, wearer.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 2f, 0.7f);
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, wearer.getX(), wearer.getY() + 1.2, wearer.getZ(), 60, 0.6, 0.8, 0.6, 0.4);
        level.sendParticles(ParticleTypes.FLASH, wearer.getX(), wearer.getY() + 1.2, wearer.getZ(), 1, 0, 0, 0, 0);
        Component notice = Component.translatable("message.hypercrown.ward.broken", wearer.getDisplayName(), HypercrownConfig.WARD_EXPOSED_SECONDS.get())
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        for (ServerPlayer player : level.players())
            if (player.distanceToSqr(wearer) <= BREAK_NOTICE_RANGE * BREAK_NOTICE_RANGE) player.displayClientMessage(notice, true);
    }

    /** No single hit kills a wearer whose ward holds, including the hit that breaks it. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer wearer) || !applies(wearer)) return;
        if (event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        event.setNewDamage(cap(wearer, event.getNewDamage()));
    }

    /** The damage this player can take from one hit, given the state of their ward. */
    public static float cap(ServerPlayer wearer, float damage) {
        CrownPlayerData data = CrownHelper.data(wearer);
        boolean holds = !exposed(wearer) || data.wardBrokeAt == CrownHelper.serverTime(wearer);
        float survivable = wearer.getHealth() + wearer.getAbsorptionAmount() - 1;
        return holds && damage > survivable ? Math.max(0, survivable) : damage;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer wearer) || !applies(wearer)) return;
        CrownPlayerData data = CrownHelper.data(wearer);
        long now = CrownHelper.serverTime(wearer);
        if (data.wardExposedUntil > 0 && now >= data.wardExposedUntil) {
            data.wardExposedUntil = 0;
            data.wardPoints = max() * HypercrownConfig.WARD_AFTER_EXPOSED.get();
            wearer.displayClientMessage(Component.translatable("message.hypercrown.ward.restored").withStyle(ChatFormatting.GOLD), true);
        }
        if (exposed(wearer)) {
            if (now % STATUS_TICKS == 0) wearer.displayClientMessage(Component.translatable("message.hypercrown.ward.exposed",
                    (data.wardExposedUntil - now + 19) / 20).withStyle(ChatFormatting.RED), true);
            return;
        }
        boolean resting = now - data.wardLastHit >= HypercrownConfig.WARD_REGEN_DELAY_SECONDS.get() * 20L;
        double regen = (resting ? HypercrownConfig.WARD_FAST_REGEN.get() : HypercrownConfig.WARD_REGEN.get()) / 20.0;
        double before = points(wearer);
        data.wardPoints = Math.min(max(), before + regen);
        if (before < max() && now % STATUS_TICKS == 0) wearer.displayClientMessage(status(wearer), true);
    }

    private static Component status(ServerPlayer wearer) {
        int percent = (int) Math.round(100 * points(wearer) / max());
        return Component.translatable("message.hypercrown.ward.status", percent).withStyle(percent > 50 ? ChatFormatting.GOLD : ChatFormatting.YELLOW);
    }

    private static void showTo(ServerPlayer attacker, ServerPlayer wearer) {
        attacker.displayClientMessage(exposed(wearer)
                ? Component.translatable("message.hypercrown.ward.broken_short").withStyle(ChatFormatting.RED)
                : Component.translatable("message.hypercrown.ward.attacker", wearer.getDisplayName(), (int) Math.round(100 * points(wearer) / max()))
                        .withStyle(ChatFormatting.GOLD), true);
    }

    /** For tests and admin use: a full ward, not exposed. */
    public static void reset(Player player) {
        CrownPlayerData data = CrownHelper.data(player);
        data.wardPoints = -1;
        data.wardExposedUntil = 0;
        data.wardBrokeAt = -1;
        data.wardAttackers.clear();
    }
}
