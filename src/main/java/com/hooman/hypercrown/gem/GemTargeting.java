package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.config.HypercrownConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The one targeting rule shared by every gem activation, socket proc and forged-weapon proc: who can be affected,
 * how much player damage is scaled, and the per-activation boss damage cap.
 */
public final class GemTargeting {
    private GemTargeting() {}

    /**
     * True if a gem effect started by {@code user} may affect {@code entity}.
     *
     * @param allowCaster whether the caster themselves can be affected (only the Celestial Sapphire and Apocalyptic
     *                    Ruby blasts pass true)
     */
    public static boolean canAffect(@Nullable Entity user, Entity entity, boolean allowCaster) {
        if (!entity.isAlive() || entity.isSpectator()) return false;
        if (user != null && entity.getUUID().equals(user.getUUID())) return allowCaster;
        if (entity instanceof Player player && player.isCreative()) return false;
        if (GemProtection.shields(user, entity)) return false;
        if (HypercrownConfig.SPARE_TEAM_AND_PETS.get()) {
            if (user != null && (entity.isAlliedTo(user) || user.isAlliedTo(entity))) return false;
            if (entity instanceof OwnableEntity pet && pet.getOwnerUUID() != null) return false;
        }
        if (HypercrownConfig.SPARE_VILLAGERS_AND_GOLEMS.get()
                && (entity instanceof AbstractVillager || entity instanceof IronGolem || entity instanceof SnowGolem
                || entity instanceof ArmorStand)) return false;
        return true;
    }

    /** Same rule, for effects that use a stored owner id (zones keep running while the owner is offline). */
    public static boolean canAffect(ServerLevel level, @Nullable UUID owner, Entity entity, boolean allowCaster) {
        Entity user = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        if (user == null && owner != null && entity.getUUID().equals(owner)) return allowCaster;
        return canAffect(user, entity, allowCaster);
    }

    public static boolean isBoss(Entity entity) {
        return entity.getType().is(Tags.EntityTypes.BOSSES);
    }

    /** Applies the player multiplier (and the caster multiplier when the target is the caster). */
    public static float scaled(LivingEntity target, @Nullable Entity user, double raw) {
        double amount = raw;
        if (target instanceof ServerPlayer) {
            amount *= HypercrownConfig.PLAYER_DAMAGE_FROM_GEMS.get();
            if (user != null && target.getUUID().equals(user.getUUID())) amount *= HypercrownConfig.CASTER_DAMAGE_MULTIPLIER.get();
        }
        return (float) Math.min(100_000, Math.max(0, amount));
    }

    public static DamageSource source(ServerLevel level, @Nullable Entity user) {
        return user == null ? level.damageSources().magic() : level.damageSources().indirectMagic(user, user);
    }

    /**
     * Tracks how much one activation has taken from each boss, so a long zone or several chain hits cannot exceed
     * {@code bossDamageCapPercent} of the boss's max health.
     */
    public static final class BossBudget {
        private final Map<UUID, Float> dealt = new HashMap<>();

        public float limit(LivingEntity target, float amount) {
            double percent = HypercrownConfig.BOSS_DAMAGE_CAP_PERCENT.get();
            if (percent <= 0 || !isBoss(target)) return amount;
            float cap = (float) (target.getMaxHealth() * percent / 100.0);
            float used = dealt.getOrDefault(target.getUUID(), 0f);
            float allowed = Math.max(0, Math.min(amount, cap - used));
            dealt.put(target.getUUID(), used + allowed);
            return allowed;
        }
    }

    /** Scales, caps and applies gem damage. Returns true if the target was hurt. */
    public static boolean hurt(LivingEntity target, DamageSource source, double raw, @Nullable Entity user, BossBudget budget) {
        float amount = budget.limit(target, scaled(target, user, raw));
        return amount > 0 && target.hurt(source, amount);
    }
}
