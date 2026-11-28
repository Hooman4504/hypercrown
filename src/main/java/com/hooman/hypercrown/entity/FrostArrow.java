package com.hooman.hypercrown.entity;

import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.PermafrostBow;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * An arrow of ice from the Permafrost Bow ({@link PermafrostBow}): very fast, with little drop, and gone where it lands,
 * which it leaves with its fires out. Never picked up. Bigger for a heavy or a great shot (its shot is sent to clients, for
 * its look); a faint trail of snow behind it.
 */
public final class FrostArrow extends AbstractArrow {
    private static final EntityDataAccessor<Byte> SHOT = SynchedEntityData.defineId(FrostArrow.class, EntityDataSerializers.BYTE);
    private float power = 1;

    public FrostArrow(EntityType<? extends FrostArrow> type, Level level) {
        super(type, level);
        pickup = Pickup.DISALLOWED;
    }

    public FrostArrow(Level level, LivingEntity owner, PermafrostBow.Shot shot, float power) {
        super(ModRegistries.FROST_ARROW.get(), owner, level, new ItemStack(net.minecraft.world.item.Items.ARROW), null);
        pickup = Pickup.DISALLOWED;
        this.power = power;
        entityData.set(SHOT, (byte) shot.ordinal());
    }

    public PermafrostBow.Shot shot() {
        int i = entityData.get(SHOT);
        return PermafrostBow.Shot.values()[Math.max(0, Math.min(PermafrostBow.Shot.values().length - 1, i))];
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SHOT, (byte) 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (isRemoved()) return;
        if (level().isClientSide) {
            // A faint trail of snow along the way it came, more for a bigger shot.
            Vec3 v = getDeltaMovement();
            int count = 1 + shot().ordinal();
            for (int i = 0; i < count; i++) {
                double t = random.nextDouble();
                level().addParticle(ParticleTypes.SNOWFLAKE, getX() - v.x * t, getY() - v.y * t, getZ() - v.z * t, 0, 0, 0);
            }
        } else if (tickCount > CrownTuning.BOW_FLIGHT_TICKS) {
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (level() instanceof ServerLevel level) {
            if (getOwner() instanceof ServerPlayer owner && result.getEntity() instanceof LivingEntity target && target != owner)
                PermafrostBow.hit(this, owner, target, shot(), power);
            landed(level, result.getLocation(), result.getEntity());
        }
        discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (level() instanceof ServerLevel level) landed(level, result.getLocation(), null);
        discard();
    }

    /** Where it lands: its fires out, and it breaks; a great shot's in a frost blast. */
    private void landed(ServerLevel level, Vec3 at, @org.jetbrains.annotations.Nullable net.minecraft.world.entity.Entity struck) {
        PermafrostBow.quench(level, at);
        if (shot() == PermafrostBow.Shot.GREAT && getOwner() instanceof ServerPlayer owner) {
            Vec3 flight = getDeltaMovement().lengthSqr() > 1e-6 ? getDeltaMovement().normalize() : new Vec3(0, -1, 0);
            PermafrostBow.blast(level, owner, at, flight, struck);
        }
        float size = 0.35f + 0.2f * shot().ordinal() * shot().ordinal();
        if (getOwner() instanceof ServerPlayer owner)
            CrownVisuals.send(owner, Ability.PERMAFROST, CrownVisuals.MODE_ICE_BREAK, at, null, size, 40);
        level.playSound(null, net.minecraft.core.BlockPos.containing(at), ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS,
                0.6f + 0.3f * shot().ordinal(), 1.5f - 0.25f * shot().ordinal());
        level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 6 + 8 * shot().ordinal(), 0.3, 0.3, 0.3, 0.05);
    }

    /** Never picked up (and never saved), but an arrow needs an item to stand for it. */
    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(net.minecraft.world.item.Items.ARROW);
    }

    /** It lives a few seconds: not kept when the world is saved. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected boolean tryPickup(Player player) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("Shot", entityData.get(SHOT));
        tag.putFloat("Power", power);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(SHOT, tag.getByte("Shot"));
        power = tag.contains("Power") ? tag.getFloat("Power") : 1;
    }
}
