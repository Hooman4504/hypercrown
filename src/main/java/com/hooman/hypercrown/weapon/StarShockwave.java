package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;

/**
 * The front that runs out from where a star lands, for the Starcaster and the Celestial Sapphire alike. Whatever it reaches
 * is hurt and thrown, once. Those the star itself caught have been hurt already, and are only thrown.
 */
public final class StarShockwave implements WeaponTasks.Task {
    private final ServerLevel level;
    private final UUID owner;
    private final @Nullable ServerPlayer user;
    private final DamageSource source;
    private final Vec3 center;
    private final double reach, damage, shove;
    private final Set<LivingEntity> struck;
    private final GemTargeting.BossBudget budget;
    private final boolean allowCaster;
    private double front;

    private StarShockwave(ServerLevel level, UUID owner, @Nullable ServerPlayer user, DamageSource source, Vec3 center, double reach, double damage, double shove,
                          Set<LivingEntity> struck, GemTargeting.BossBudget budget, boolean allowCaster) {
        this.level = level;
        this.owner = owner;
        this.user = user;
        this.source = source;
        this.center = center;
        this.reach = reach;
        this.damage = damage;
        this.shove = shove;
        this.struck = struck;
        this.budget = budget;
        this.allowCaster = allowCaster;
    }

    /** Starts the front and its visual, whose color follows {@code tier}. Its damage is final: the multipliers are the caller's. */
    public static void start(ServerLevel level, UUID owner, @Nullable ServerPlayer user, DamageSource source, Vec3 center, double reach, double damage, double shove,
                             Set<LivingEntity> struck, GemTargeting.BossBudget budget, boolean allowCaster, int tier, int flags) {
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.CELESTIAL_SAPPHIRE, center, null, (float) reach, WeaponTuning.MODE_STAR_SHOCK + tier,
                (int) Math.ceil(reach / WeaponTuning.SHOCK_SPEED) + 12, level.getRandom().nextLong(), flags, null);
        WeaponTasks.add(new StarShockwave(level, owner, user, source, center, reach, damage, shove, struck, budget, allowCaster));
    }

    @Override public ServerLevel level() { return level; }

    @Override
    public boolean tick() {
        double from = front;
        front = Math.min(reach, front + WeaponTuning.SHOCK_SPEED);
        for (LivingEntity entity : GemEffects.living(level, center, front, 256)) {
            double distance = entity.position().distanceTo(center);
            if (distance > front || distance < from || !GemTargeting.canAffect(level, owner, entity, allowCaster)) continue;
            double falloff = 1 - 0.6 * distance / reach;
            if (!struck.contains(entity)) {
                entity.invulnerableTime = 0;
                GemTargeting.hurt(entity, source, damage * falloff, user, budget);
            }
            Vec3 away = entity.position().subtract(center);
            away = away.horizontalDistanceSqr() < 0.01 ? Vec3.ZERO : new Vec3(away.x, 0, away.z).normalize();
            double thrown = shove * falloff * (1 - entity.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            entity.push(away.x * thrown, WeaponTuning.SHOCK_LIFT * thrown, away.z * thrown);
            entity.hurtMarked = true;
        }
        return front >= reach;
    }
}
