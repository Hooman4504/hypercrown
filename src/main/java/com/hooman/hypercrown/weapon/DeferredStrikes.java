package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.item.weapon.LastHourItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * The Last Hour's echoes. Every full-charge hit is owed again, a moment later and all at once. A target held by Time Stop
 * cannot be hurt, but it can still be struck: those blows are owed double, and land together when time resumes.
 */
public final class DeferredStrikes {
    private static final Map<UUID, Debt> DEBTS = new HashMap<>();

    private DeferredStrikes() {}

    private static final class Debt {
        private final ServerLevel level;
        private final UUID owner;
        private double amount;
        private long lastHit;

        private Debt(ServerLevel level, UUID owner) {
            this.level = level;
            this.owner = owner;
        }
    }

    public static void bank(ServerLevel level, ServerPlayer user, LivingEntity target, double amount) {
        if (!GemTargeting.canAffect(user, target, false)) return;
        Debt debt = DEBTS.computeIfAbsent(target.getUUID(), id -> new Debt(level, user.getUUID()));
        debt.amount = Math.min(WeaponTuning.ECHO_MAX_BANK, debt.amount + amount);
        debt.lastHit = level.getGameTime();
        level.playSound(null, target.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 1.2f, 1.4f);
    }

    /** A hit on a target held by Time Stop was just cancelled; if the Last Hour swung it, the blow is kept for later. */
    public static void onFrozenHit(LivingIncomingDamageEvent event) {
        if (event.getSource().getDirectEntity() instanceof ServerPlayer user && user.getMainHandItem().getItem() instanceof LastHourItem)
            bank(user.serverLevel(), user, event.getEntity(), event.getAmount() * WeaponTuning.FROZEN_HIT_SCALE);
    }

    static void tick(ServerLevel level) {
        long now = level.getGameTime();
        Iterator<Map.Entry<UUID, Debt>> debts = DEBTS.entrySet().iterator();
        while (debts.hasNext()) {
            Map.Entry<UUID, Debt> entry = debts.next();
            Debt debt = entry.getValue();
            if (debt.level != level || now - debt.lastHit < WeaponTuning.ECHO_DELAY) continue;
            Entity entity = level.getEntity(entry.getKey());
            if (entity instanceof LivingEntity target && GemEffects.isFrozen(target)) continue; // waits for time to resume
            debts.remove();
            if (entity instanceof LivingEntity target && target.isAlive()) pay(level, target, debt);
        }
    }

    private static void pay(ServerLevel level, LivingEntity target, Debt debt) {
        ServerPlayer user = level.getServer().getPlayerList().getPlayer(debt.owner);
        target.invulnerableTime = 0;
        GemTargeting.hurt(target, GemTargeting.source(level, user), debt.amount * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get(), user, new GemTargeting.BossBudget());
        Vec3 at = target.position().add(0, target.getBbHeight() / 2, 0);
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.TIME_QUARTZ, at, null, 2.5f, WeaponTuning.MODE_ECHO, 18, level.getRandom().nextLong(), 0, null);
        level.playSound(null, BlockPos.containing(at), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.5f, 1.2f);
    }

    static void clear() { DEBTS.clear(); }
}
