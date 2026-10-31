package com.hooman.hypercrown.event;

import com.hooman.hypercrown.config.HypercrownConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Rules shared by forged-weapon procs and socketed-gem procs: they reward timing (full-charge melee hits only),
 * a single swing triggers at most {@code maxProcsPerSwing} of them, a proc's own damage never triggers another proc,
 * and per-target stacks and limits live on the target.
 */
public final class WeaponProcRules {
    private static final ThreadLocal<Boolean> IN_PROC = ThreadLocal.withInitial(() -> false);
    private static final Map<UUID, long[]> SWING_BUDGET = new HashMap<>(); // player -> {tick, procs used}
    private static final String STACKS_TAG = "hypercrown_proc_stacks";
    public static final float FULL_CHARGE = 0.9f;
    /** Proc damage against players is scaled by this (on top of armor), so procs stay riders, not burst. */
    public static final float PLAYER_PROC_MULTIPLIER = 0.75f;

    private WeaponProcRules() {}

    /**
     * A qualifying hit is a direct, damaging, full-charge melee attack by the player. Arrows, abilities, gem
     * activations, blocked hits (0 damage) and weak spam-clicks never proc.
     */
    public static boolean qualifies(LivingDamageEvent.Post event, ServerPlayer player) {
        if (IN_PROC.get()) return false;
        DamageSource source = event.getSource();
        return source.is(DamageTypes.PLAYER_ATTACK) && source.getDirectEntity() == player
                && event.getNewDamage() > 0 && player.getAttackStrengthScale(0.5f) >= FULL_CHARGE
                && event.getEntity() != player;
    }

    /** Spends one proc from this tick's per-swing budget; false if the swing already used its budget. */
    public static boolean spendProc(ServerPlayer player, long now) {
        long[] budget = SWING_BUDGET.computeIfAbsent(player.getUUID(), id -> new long[]{-1, 0});
        if (budget[0] != now) { budget[0] = now; budget[1] = 0; }
        if (budget[1] >= HypercrownConfig.MAX_PROCS_PER_SWING.get()) return false;
        budget[1]++;
        return true;
    }

    public static void forget(UUID player) { SWING_BUDGET.remove(player); }

    /** Runs proc effects with the recursion guard set, so their damage cannot proc again. */
    public static void run(Runnable effect) {
        boolean previous = IN_PROC.get();
        IN_PROC.set(true);
        try {
            effect.run();
        } finally {
            IN_PROC.set(previous);
        }
    }

    /** Extra damage on the target that was just hit: clears its hurt cooldown first so the damage is not swallowed. */
    public static void hurtExtra(LivingEntity target, DamageSource source, float amount) {
        if (amount <= 0 || !target.isAlive()) return;
        target.invulnerableTime = 0;
        target.hurt(source, scaled(target, amount));
    }

    public static float scaled(LivingEntity target, float amount) {
        return target instanceof ServerPlayer ? amount * PLAYER_PROC_MULTIPLIER : amount;
    }

    /** Adds a stack of {@code key} applied by {@code attacker}; stacks expire {@code decayTicks} after the last one. */
    public static int addStack(LivingEntity target, String key, UUID attacker, long now, int decayTicks) {
        CompoundTag stack = stack(target, key);
        int count = stack.getLong("expires") >= now && attacker.equals(stack.hasUUID("by") ? stack.getUUID("by") : null)
                ? stack.getInt("count") + 1 : 1;
        stack.putInt("count", count);
        stack.putLong("expires", now + decayTicks);
        stack.putUUID("by", attacker);
        return count;
    }

    public static boolean hasStack(LivingEntity target, String key, UUID attacker, long now) {
        CompoundTag stack = stack(target, key);
        return stack.getLong("expires") >= now && stack.hasUUID("by") && attacker.equals(stack.getUUID("by"))
                && stack.getInt("count") > 0;
    }

    public static void clearStack(LivingEntity target, String key) {
        CompoundTag all = target.getPersistentData().getCompound(STACKS_TAG);
        all.remove(key);
        if (all.isEmpty()) target.getPersistentData().remove(STACKS_TAG);
    }

    /** Per-target limit: true (and arms the limit) if {@code key} has not fired on this target in {@code ticks}. */
    public static boolean perTargetReady(LivingEntity target, String key, long now, int ticks) {
        CompoundTag stack = stack(target, key + "_limit");
        if (stack.getLong("expires") > now) return false;
        stack.putLong("expires", now + ticks);
        return true;
    }

    private static CompoundTag stack(LivingEntity target, String key) {
        CompoundTag data = target.getPersistentData();
        if (!data.contains(STACKS_TAG)) data.put(STACKS_TAG, new CompoundTag());
        CompoundTag all = data.getCompound(STACKS_TAG);
        if (!all.contains(key)) all.put(key, new CompoundTag());
        return all.getCompound(key);
    }
}
