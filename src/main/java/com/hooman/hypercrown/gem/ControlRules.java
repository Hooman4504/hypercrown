package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/**
 * Caps and diminishing returns for control effects from gems, sockets and forged weapons:
 * sustained Slowness at most III, Weakness at most I, roots at most 1 second, then the visible Tempered status
 * blocks further roots and freezes for {@code controlImmunitySeconds}.
 */
public final class ControlRules {
    public static final int MAX_SLOW_AMPLIFIER = 2;   // Slowness III
    public static final int ROOT_AMPLIFIER = 6;       // Slowness VII: no meaningful movement
    public static final int MAX_ROOT_TICKS = 20;

    private ControlRules() {}

    public static boolean tempered(LivingEntity entity) {
        return entity.hasEffect(ModRegistries.TEMPERED);
    }

    /** Sustained slow, capped at Slowness III. Never shortens a stronger slow already present. */
    public static void slow(LivingEntity entity, int amplifier, int ticks) {
        int amp = Math.max(0, Math.min(MAX_SLOW_AMPLIFIER, amplifier));
        MobEffectInstance current = entity.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        if (current != null && current.getAmplifier() > amp && current.getDuration() > ticks) return;
        entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, amp, false, true));
    }

    /** Weakness I only (-4 attack damage). */
    public static void weaken(LivingEntity entity, int ticks) {
        entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 0, false, true));
    }

    /**
     * A short root. If the target is Tempered it gets Slowness II instead. Returns true if the root landed.
     */
    public static boolean root(LivingEntity entity, int ticks) {
        if (tempered(entity)) {
            slow(entity, 1, 40);
            return false;
        }
        int duration = Math.min(MAX_ROOT_TICKS, ticks);
        entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, ROOT_AMPLIFIER, false, true));
        temper(entity, duration);
        return true;
    }

    /**
     * The one control allowed past the root cap: a full freeze from Frostmaw's ice tomb. A Tempered target or a boss only
     * gets Slowness II, and the freeze leaves the target Tempered like any root. Returns true if the freeze landed.
     */
    public static boolean tomb(LivingEntity entity, int ticks) {
        if (tempered(entity) || GemTargeting.isBoss(entity)) {
            slow(entity, 1, 40);
            return false;
        }
        entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, ROOT_AMPLIFIER, false, true));
        temper(entity, ticks);
        return true;
    }

    /** Grants Tempered for the control's own length plus the configured immunity window. */
    public static void temper(LivingEntity entity, int controlTicks) {
        int ticks = controlTicks + HypercrownConfig.CONTROL_IMMUNITY_SECONDS.get() * 20;
        if (ticks > 0) entity.addEffect(new MobEffectInstance(ModRegistries.TEMPERED, ticks, 0, false, true, true));
    }
}
