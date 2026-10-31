package com.hooman.hypercrown.entity;

import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.BlackHole;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The Event Horizon's missile: flies straight, and becomes a black hole at the first thing it meets or when its fuel runs out. */
public final class SingularityMissile extends Projectile {
    public SingularityMissile(EntityType<? extends SingularityMissile> type, Level level) {
        super(type, level);
    }

    public SingularityMissile(Level level, net.minecraft.world.entity.LivingEntity owner) {
        super(ModRegistries.MISSILE.get(), level);
        setOwner(owner);
        Vec3 eye = owner.getEyePosition();
        setPos(eye.x, eye.y - 0.2, eye.z);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        super.tick();
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS && !net.neoforged.neoforge.event.EventHooks.onProjectileImpact(this, hit)) hitTargetOrDeflectSelf(hit);
        Vec3 motion = getDeltaMovement();
        setPos(getX() + motion.x, getY() + motion.y, getZ() + motion.z);
        updateRotation();
        if (level().isClientSide) {
            level().addParticle(ParticleTypes.REVERSE_PORTAL, getX(), getY(), getZ(), -motion.x * 0.1, -motion.y * 0.1, -motion.z * 0.1);
            level().addParticle(ParticleTypes.SMOKE, getX(), getY(), getZ(), 0, 0, 0);
        } else if (tickCount >= WeaponTuning.ROCKET_LIFE) {
            burst(position());
        }
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!level().isClientSide) {
            // Stop just short of what it hit, so the hole opens in the open and not inside a wall.
            burst(hit.getLocation().subtract(getDeltaMovement().normalize().scale(0.6)));
        }
    }

    private void burst(Vec3 at) {
        if (isRemoved()) return;
        BlackHole.open((ServerLevel) level(), getOwner(), at);
        discard();
    }

    @Override public boolean isOnFire() { return false; }
}
