package com.hooman.hypercrown.entity;

import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.PearlBurst;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** An Ender Pearl fired from the Event Horizon: it flies nearly flat and bursts where it lands (see {@link PearlBurst}). It never teleports anyone. */
public final class HorizonPearl extends ThrowableItemProjectile {
    public HorizonPearl(EntityType<? extends HorizonPearl> type, Level level) {
        super(type, level);
    }

    public HorizonPearl(Level level, LivingEntity shooter) {
        super(ModRegistries.HORIZON_PEARL.get(), shooter, level);
    }

    @Override protected Item getDefaultItem() { return Items.ENDER_PEARL; }
    @Override protected double getDefaultGravity() { return 0.01; }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            level().addParticle(ParticleTypes.REVERSE_PORTAL, getX(), getY(), getZ(), 0, 0, 0);
        } else if (tickCount > WeaponTuning.PEARL_LIFE) {
            burst(position());
        }
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!level().isClientSide) {
            Vec3 back = getDeltaMovement().lengthSqr() < 1e-6 ? Vec3.ZERO : getDeltaMovement().normalize().scale(0.3);
            burst(hit.getLocation().subtract(back));
        }
    }

    private void burst(Vec3 at) {
        if (isRemoved()) return;
        PearlBurst.open((ServerLevel) level(), getOwner(), at);
        discard();
    }
}
