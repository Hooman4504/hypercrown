package com.hooman.hypercrown.entity;

import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.ability.GuidingLight;
import com.hooman.hypercrown.ability.ShootingStar;
import com.hooman.hypercrown.ability.StarWheel;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;

/**
 * Star Wheel's star: a spinning star of energy, thrown out, curving round and coming back to the hand. Its flight is the
 * server's alone; clients are told where it is and how fast it goes, and fly it on between (as the Event Horizon's missile).
 * It is a real entity so everyone sees it. It is never saved: a star left behind by a restart is simply gone.
 *
 * <p>Out: it slows to a stop {@link CrownTuning#STAR_RANGE} blocks off, curving off to the thrower's right as it goes
 * (with Guiding Light, it homes on the creature the light would guide a shot onto instead, at full speed, until it hits
 * it). A wall turns it back early. Back: it speeds up toward the thrower's hand, through anything in the way, and waits
 * there a moment ({@link #HELD}). Every pass hits each creature once.</p>
 */
public final class StarWheelEntity extends Projectile {
    public static final int OUT = 0, BACK = 1, HELD = 2;
    private static final EntityDataAccessor<Integer> THROW = SynchedEntityData.defineId(StarWheelEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(StarWheelEntity.class, EntityDataSerializers.INT);
    /** The speed the first throw leaves the hand at: out {@link CrownTuning#STAR_RANGE} blocks in {@link CrownTuning#STAR_OUT_TICKS}. */
    public static final double BASE_SPEED = 2 * CrownTuning.STAR_RANGE / CrownTuning.STAR_OUT_TICKS;

    private Vec3 heading = new Vec3(0, 0, 1), side = new Vec3(1, 0, 0), carried = Vec3.ZERO;
    private double speed, backSpeed;
    private int outTicks = CrownTuning.STAR_OUT_TICKS, phaseTicks;
    private @Nullable LivingEntity homing;
    private final Set<Integer> hit = new HashSet<>();
    private GemTargeting.BossBudget budget = new GemTargeting.BossBudget();

    public StarWheelEntity(EntityType<? extends StarWheelEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public StarWheelEntity(ServerPlayer owner) {
        this(ModRegistries.STAR_WHEEL.get(), owner.level());
        setOwner(owner);
        Vec3 hand = hand(owner);
        setPos(hand.x, hand.y, hand.z);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(THROW, 1);
        builder.define(STATE, OUT);
    }

    /** Which throw of the run this is (1 to {@link CrownTuning#STAR_THROWS}): each twice as fast as the last. */
    public int throwNumber() { return entityData.get(THROW); }

    /** {@link #OUT}, {@link #BACK} or {@link #HELD}. */
    public int state() { return entityData.get(STATE); }

    /** How much faster than the first throw this one is. */
    public double speedFactor() { return 1 << (throwNumber() - 1); }

    public @Nullable ServerPlayer thrower() {
        return getOwner() instanceof ServerPlayer p ? p : null;
    }

    /** Where the star leaves from and comes back to: a little below the eyes, to the right, ahead. */
    public static Vec3 hand(LivingEntity owner) {
        float yaw = owner.getYRot() * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        return owner.getEyePosition().add(0, -0.35, 0).add(right.scale(0.25)).add(owner.getLookAngle().scale(0.5));
    }

    /** How fast a player has just moved (from where they were last tick: a person's own game moves them). */
    public static Vec3 velocity(LivingEntity entity) {
        return new Vec3(entity.getX() - entity.xo, entity.getY() - entity.yo, entity.getZ() - entity.zo);
    }

    /** Sends it out: throw {@code number} of the run, where its thrower looks. */
    public void launch(ServerPlayer owner, int number) {
        entityData.set(THROW, number);
        entityData.set(STATE, OUT);
        Vec3 hand = hand(owner);
        setPos(hand.x, hand.y, hand.z);
        heading = owner.getLookAngle().normalize();
        Vec3 across = heading.cross(new Vec3(0, 1, 0));
        float yaw = owner.getYRot() * Mth.DEG_TO_RAD;
        side = across.lengthSqr() < 1e-4 ? new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw)) : across.normalize();
        double factor = speedFactor();
        speed = BASE_SPEED * factor;
        outTicks = Math.max(2, (int) Math.round(CrownTuning.STAR_OUT_TICKS / factor));
        // From a shooting star, it leaves with its thrower's own speed.
        carried = ShootingStar.active(owner) ? velocity(owner) : Vec3.ZERO;
        homing = GuidingLight.active(owner) ? GuidingLight.shotTarget(owner) : null;
        phaseTicks = 0;
        hit.clear();
        budget = new GemTargeting.BossBudget();
        setDeltaMovement(heading.scale(speed).add(carried));
        hasImpulse = true;
    }

    /** How hard this throw hits (before the crown's strength). */
    public double damage() {
        return CrownTuning.STAR_DAMAGE * Math.pow(CrownTuning.STAR_DAMAGE_STEP, throwNumber() - 1);
    }

    /** Whether its thrower can catch it now: waiting at the hand, or near enough on its way back. */
    public boolean catchable(LivingEntity owner) {
        int state = state();
        if (state == HELD) return true;
        if (state != BACK) return false;
        double distance = position().distanceTo(hand(owner));
        return distance <= CrownTuning.STAR_CATCH_REACH || distance <= Math.max(backSpeed, 0.1) * CrownTuning.STAR_CATCH_TICKS;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            flyAhead(getDeltaMovement());
            return;
        }
        ServerPlayer owner = thrower();
        if (owner == null || !owner.isAlive() || owner.level() != level() || owner.distanceToSqr(this) > 96 * 96) {
            discard();
            return;
        }
        phaseTicks++;
        Vec3 from = position();
        Vec3 motion;
        switch (state()) {
            case OUT -> motion = out(owner, from);
            case BACK -> motion = back(owner, from);
            default -> {
                // Waiting at the hand for the catch; then it fades.
                Vec3 hand = hand(owner);
                setPos(hand.x, hand.y, hand.z);
                setDeltaMovement(velocity(owner));
                hasImpulse = true;
                if (phaseTicks > CrownTuning.STAR_LINGER) discard();
                return;
            }
        }
        if (state() == HELD) return;
        strike(owner, from, from.add(motion));
        setPos(from.x + motion.x, from.y + motion.y, from.z + motion.z);
        setDeltaMovement(motion);
        hasImpulse = true;
        if (tickCount % 3 == 0) level().playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5f,
                1.2f + 0.2f * throwNumber());
    }

    private Vec3 out(ServerPlayer owner, Vec3 from) {
        Vec3 motion;
        if (homing != null && homing.isAlive() && !homing.isRemoved() && homing.level() == level() && phaseTicks <= outTicks * 2) {
            Vec3 to = homing.getBoundingBox().getCenter().subtract(from);
            // It turns hard, and straight onto its target once near (at its speed a set turn would only circle it).
            double near = to.length();
            if (near > 1e-2) heading = near < Math.max(CrownTuning.GUIDE_LOCK, speed * 2) ? to.scale(1 / near)
                    : SingularityMissile.steer(heading, to.scale(1 / near), 0.5);
            motion = heading.scale(speed);
        } else {
            if (homing != null || phaseTicks >= outTicks) {
                turnBack();
                return back(owner, from);
            }
            // Straight at first (what it is thrown at, it hits), then curving off more and more, a block or so in all (so what is in line takes it both ways).
            double s = phaseTicks / (double) outTicks;
            motion = heading.scale(speed * Math.max(0.05, 1 - s)).add(side.scale(speed * CrownTuning.STAR_CURVE * 2 * s * Math.sin(Math.PI * s)))
                    .add(carried.scale(1 - s));
        }
        // A wall turns it back where it meets it.
        BlockHitResult wall = level().clip(new ClipContext(from, from.add(motion), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (wall.getType() != HitResult.Type.MISS) {
            motion = wall.getLocation().subtract(from).scale(0.9);
            level().playSound(null, wall.getLocation().x, wall.getLocation().y, wall.getLocation().z, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 1f, 1.4f);
            turnBack();
        }
        return motion;
    }

    private void turnBack() {
        entityData.set(STATE, BACK);
        phaseTicks = 0;
        homing = null;
        hit.clear();
        backSpeed = speed * 0.15;
    }

    private Vec3 back(ServerPlayer owner, Vec3 from) {
        Vec3 hand = hand(owner);
        Vec3 to = hand.subtract(from);
        double distance = to.length();
        // It speeds up to its throw's speed, or faster than its thrower if they fly off (a shooting star outruns it otherwise).
        double top = Math.max(speed, velocity(owner).length() * 1.3 + 0.5);
        backSpeed = Math.min(top, backSpeed + speed / Math.max(2, outTicks / 2.0));
        if (distance <= backSpeed || distance < 0.3) {
            arrive(owner);
            return hand.subtract(from);
        }
        // Straight for the hand (back along much the line it went out on, so what it hit going out it hits again); it
        // curves after its thrower only as they move.
        return to.scale(backSpeed / distance);
    }

    /** Back at the hand: the last throw of a run is caught there and then; any other waits a moment for the catch. */
    private void arrive(ServerPlayer owner) {
        if (throwNumber() >= CrownTuning.STAR_THROWS) {
            level().playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 1.6f);
            StarWheel.finished(owner, this, true);
            discard();
            return;
        }
        entityData.set(STATE, HELD);
        phaseTicks = 0;
    }

    /** Everything it passes between {@code a} and {@code b} that it hasn't hit on this pass. */
    private void strike(ServerPlayer owner, Vec3 a, Vec3 b) {
        if (!(level() instanceof ServerLevel level)) return;
        double r = CrownTuning.STAR_HIT_RADIUS;
        Vec3 motion = b.subtract(a);
        Vec3 push = motion.lengthSqr() < 1e-6 ? heading : motion.normalize();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(r + 1),
                e -> e != owner && e.isAlive() && !hit.contains(e.getId()) && GemTargeting.canAffect(owner, e, false))) {
            AABB box = target.getBoundingBox().inflate(r);
            if (!box.contains(a) && box.clip(a, b).isEmpty()) continue;
            hit.add(target.getId());
            target.invulnerableTime = 0; // its way out and its way back are two hits, however close together
            GemTargeting.hurt(target, owner.damageSources().indirectMagic(this, owner), damage() * CrownHelper.power(owner), owner, budget);
            target.push(push.x * CrownTuning.STAR_KNOCKBACK, 0.1, push.z * CrownTuning.STAR_KNOCKBACK);
            target.hurtMarked = true;
            Vec3 at = target.getBoundingBox().getCenter();
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 6, 0.2, 0.2, 0.2, 0.08);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 1f, 1.5f);
            if (target == homing) {
                homing = null; // hit what it was guided onto: back it comes
            }
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && thrower() != null) StarWheel.finished(thrower(), this, false);
        super.remove(reason);
    }

    // Where the server last said it was, carried forward as it flies, and the ticks left to ease onto it.
    private double serverX, serverY, serverZ;
    private int easing;

    /** At several blocks a tick, waiting on each position from the server shows as jumps: the client flies it on by its motion. */
    private void flyAhead(Vec3 motion) {
        if (easing > 0) {
            serverX += motion.x;
            serverY += motion.y;
            serverZ += motion.z;
            double ahead = 1.0 / easing--;
            setPos(getX() + motion.x + (serverX - getX() - motion.x) * ahead, getY() + motion.y + (serverY - getY() - motion.y) * ahead,
                    getZ() + motion.z + (serverZ - getZ() - motion.z) * ahead);
        } else {
            setPos(getX() + motion.x, getY() + motion.y, getZ() + motion.z);
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        serverX = x;
        serverY = y;
        serverZ = z;
        easing = 2;
    }

    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isOnFire() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 128 * 128; }
}
