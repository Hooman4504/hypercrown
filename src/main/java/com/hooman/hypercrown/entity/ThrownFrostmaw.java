package com.hooman.hypercrown.entity;

import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.weapon.FrostPowers;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Frostmaw in flight. Behaves as a thrown trident does, Loyalty included, and a full-charge throw entombs what it hits. */
public final class ThrownFrostmaw extends AbstractArrow {
    private static final EntityDataAccessor<Byte> LOYALTY = SynchedEntityData.defineId(ThrownFrostmaw.class, EntityDataSerializers.BYTE);
    private boolean dealtDamage, fullCharge;
    private int returning;

    public ThrownFrostmaw(EntityType<? extends ThrownFrostmaw> type, Level level) {
        super(type, level);
    }

    public ThrownFrostmaw(Level level, LivingEntity owner, ItemStack stack, boolean fullCharge) {
        super(ModRegistries.THROWN_FROSTMAW.get(), owner, level, stack, null);
        this.fullCharge = fullCharge;
        this.entityData.set(LOYALTY, loyaltyOf(stack));
    }

    private byte loyaltyOf(ItemStack stack) {
        return level() instanceof ServerLevel server
                ? (byte) Mth.clamp(EnchantmentHelper.getTridentReturnToOwnerAcceleration(server, stack, this), 0, 127) : 0;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LOYALTY, (byte) 0);
    }

    @Override
    public void tick() {
        if (inGroundTime > 4) dealtDamage = true;
        Entity owner = getOwner();
        int loyalty = entityData.get(LOYALTY);
        if (loyalty > 0 && (dealtDamage || isNoPhysics()) && owner != null) {
            if (!owner.isAlive() || owner instanceof ServerPlayer && owner.isSpectator()) {
                if (!level().isClientSide && pickup == Pickup.ALLOWED) spawnAtLocation(getPickupItem(), 0.1f);
                discard();
            } else {
                setNoPhysics(true);
                Vec3 toOwner = owner.getEyePosition().subtract(position());
                setPosRaw(getX(), getY() + toOwner.y * 0.015 * loyalty, getZ());
                if (level().isClientSide) yOld = getY();
                setDeltaMovement(getDeltaMovement().scale(0.95).add(toOwner.normalize().scale(0.05 * loyalty)));
                if (returning == 0) playSound(SoundEvents.TRIDENT_RETURN, 10f, 1f);
                returning++;
            }
        }
        super.tick();
    }

    @Nullable
    @Override
    protected EntityHitResult findHitEntity(Vec3 start, Vec3 end) {
        return dealtDamage ? null : super.findHitEntity(start, end);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity entity = result.getEntity();
        Entity owner = getOwner();
        DamageSource source = com.hooman.hypercrown.weapon.WeaponDamage.of(level(), com.hooman.hypercrown.weapon.WeaponDamage.FROSTMAW_THROW, this, owner == null ? this : owner);
        float damage = WeaponTuning.FROST_THROW_DAMAGE + (fullCharge ? WeaponTuning.FROST_TOMB_BONUS : 0);
        if (level() instanceof ServerLevel server) damage = EnchantmentHelper.modifyDamage(server, getWeaponItem(), entity, source, damage);
        dealtDamage = true;
        if (entity.hurt(source, damage) && entity.getType() != EntityType.ENDERMAN) {
            if (level() instanceof ServerLevel server) {
                EnchantmentHelper.doPostAttackEffectsWithItemSource(server, entity, source, getWeaponItem());
                if (fullCharge && entity instanceof LivingEntity target)
                    FrostPowers.entomb(server, owner instanceof ServerPlayer player ? player : null, target);
            }
            if (entity instanceof LivingEntity living) {
                doKnockback(living, source);
                doPostHurtEffects(living);
            }
        }
        setDeltaMovement(getDeltaMovement().multiply(-0.01, -0.1, -0.01));
        playSound(SoundEvents.TRIDENT_HIT, 1f, 1f);
    }

    @Override
    protected void hitBlockEnchantmentEffects(ServerLevel level, BlockHitResult hit, ItemStack stack) {
        Vec3 at = hit.getBlockPos().clampLocationWithin(hit.getLocation());
        EnchantmentHelper.onHitBlock(level, stack, getOwner() instanceof LivingEntity living ? living : null, this, null, at,
                level.getBlockState(hit.getBlockPos()), item -> kill());
    }

    @Override public ItemStack getWeaponItem() { return getPickupItemStackOrigin(); }

    @Override
    protected boolean tryPickup(Player player) {
        return super.tryPickup(player) || isNoPhysics() && ownedBy(player) && player.getInventory().add(getPickupItem());
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return CrownWeaponKind.FROSTMAW.outputStack();
    }

    @Override protected SoundEvent getDefaultHitGroundSoundEvent() { return SoundEvents.TRIDENT_HIT_GROUND; }

    @Override
    public void playerTouch(Player player) {
        if (ownedBy(player) || getOwner() == null) super.playerTouch(player);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        dealtDamage = tag.getBoolean("DealtDamage");
        fullCharge = tag.getBoolean("FullCharge");
        entityData.set(LOYALTY, loyaltyOf(getPickupItemStackOrigin()));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("DealtDamage", dealtDamage);
        tag.putBoolean("FullCharge", fullCharge);
    }

    @Override public void tickDespawn() {
        if (pickup != Pickup.ALLOWED || entityData.get(LOYALTY) <= 0) super.tickDespawn();
    }

    @Override protected float getWaterInertia() { return 0.99f; }

    @Override
    public boolean shouldRender(double x, double y, double z) { return true; }
}
