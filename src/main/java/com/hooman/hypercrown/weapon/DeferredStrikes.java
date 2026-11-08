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

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * The Last Hour's echoes. Every full-charge hit is owed again a moment later, and a clock over the target runs out the
 * wait. A target held by Time Stop cannot be hurt, but it can still be struck: those blows are owed double, and land
 * together when time resumes.
 */
public final class DeferredStrikes {
    private static final List<Debt> DEBTS = new ArrayList<>();

    private DeferredStrikes() {}

    private static final class Debt {
        private final ServerLevel level;
        private final UUID target, owner;
        private final long due;
        private double amount;

        private Debt(ServerLevel level, UUID target, UUID owner, long due, double amount) {
            this.level = level;
            this.target = target;
            this.owner = owner;
            this.due = due;
            this.amount = amount;
        }
    }

    public static void bank(ServerLevel level, ServerPlayer user, LivingEntity target, double amount) {
        if (!GemTargeting.canAffect(user, target, false)) return;
        Debt running = GemEffects.isFrozen(target) ? debtOn(level, target) : null;
        if (running != null) running.amount = Math.min(WeaponTuning.ECHO_MAX_BANK, running.amount + amount);
        else DEBTS.add(new Debt(level, target.getUUID(), user.getUUID(), level.getGameTime() + WeaponTuning.ECHO_DELAY, Math.min(WeaponTuning.ECHO_MAX_BANK, amount)));
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.TIME_QUARTZ, middleOf(target), null, 1.6f, WeaponTuning.MODE_ECHO, WeaponTuning.ECHO_DELAY, level.getRandom().nextLong(), 0, null);
        level.playSound(null, target.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 1.2f, 1.4f);
    }

    /** Blows on a held target all land at once, so they share one debt. */
    private static Debt debtOn(ServerLevel level, LivingEntity target) {
        for (Debt debt : DEBTS) if (debt.level == level && debt.target.equals(target.getUUID())) return debt;
        return null;
    }

    /** A hit on a target held by Time Stop was just cancelled; if the Last Hour swung it, the blow is kept for later. */
    public static void onFrozenHit(LivingIncomingDamageEvent event) {
        if (event.getSource().getDirectEntity() instanceof ServerPlayer user && user.getMainHandItem().getItem() instanceof LastHourItem)
            bank(user.serverLevel(), user, event.getEntity(), event.getAmount() * WeaponTuning.FROZEN_HIT_SCALE);
    }

    static void tick(ServerLevel level) {
        long now = level.getGameTime();
        List<Debt> paying = new ArrayList<>();
        Iterator<Debt> debts = DEBTS.iterator();
        while (debts.hasNext()) {
            Debt debt = debts.next();
            if (debt.level != level || now < debt.due) continue;
            if (level.getEntity(debt.target) instanceof LivingEntity target && GemEffects.isFrozen(target)) continue; // waits for time to resume
            debts.remove();
            paying.add(debt);
        }
        for (Debt debt : paying)
            if (level.getEntity(debt.target) instanceof LivingEntity target && target.isAlive()) pay(level, target, debt);
    }

    private static void pay(ServerLevel level, LivingEntity target, Debt debt) {
        ServerPlayer user = level.getServer().getPlayerList().getPlayer(debt.owner);
        target.invulnerableTime = 0;
        GemTargeting.hurt(target, WeaponDamage.source(level, user, WeaponDamage.LAST_HOUR), debt.amount * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get(), user, new GemTargeting.BossBudget());
        Vec3 at = middleOf(target);
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.TIME_QUARTZ, at, null, 2.5f, WeaponTuning.MODE_ECHO_STRIKE, 18, level.getRandom().nextLong(), 0, null);
        level.playSound(null, BlockPos.containing(at), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.5f, 1.2f);
    }

    private static Vec3 middleOf(LivingEntity target) {
        return target.position().add(0, target.getBbHeight() / 2, 0);
    }

    static void clear() { DEBTS.clear(); }
}
