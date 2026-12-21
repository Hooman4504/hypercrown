package com.hooman.hypercrown.entity;

import com.hooman.hypercrown.item.weapon.EventHorizonItem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.BlackHole;
import com.hooman.hypercrown.weapon.HorizonLock;
import com.hooman.hypercrown.weapon.MissileWarning;
import com.hooman.hypercrown.weapon.WeaponTrace;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The Event Horizon's missile. It leaves the tube and its motor drives it up to speed. With a lock it hunts the target, flying
 * high over a distant one to come down on it from above. Without one it steers for whatever its shooter is looking at,
 * for as long as the launcher stays in hand. It becomes a black hole at the first thing it meets, on reaching its target,
 * or when its fuel runs out. Guidance is the server's alone; clients are told where the missile is.
 */
public final class SingularityMissile extends Projectile {
    @Nullable private Entity lockedEntity;
    @Nullable private Vec3 lockedPosition;
    @Nullable private Vec3 lastTargetCenter;
    private Vec3 targetVelocity = Vec3.ZERO;
    private int lastBeep;

    public SingularityMissile(EntityType<? extends SingularityMissile> type, Level level) {
        super(type, level);
    }

    public SingularityMissile(Level level, LivingEntity owner) {
        super(ModRegistries.MISSILE.get(), level);
        setOwner(owner);
        // It is long: start it ahead of the shooter's face, unless that would put it through a wall.
        Vec3 eye = owner.getEyePosition().add(0, -0.2, 0), ahead = eye.add(owner.getLookAngle().scale(1.6));
        boolean clear = level.clip(new ClipContext(eye, ahead, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS;
        Vec3 start = clear ? ahead : eye;
        setPos(start.x, start.y, start.z);
    }

    public void lockOn(HorizonLock.Target target) {
        lockedEntity = target.entity();
        lockedPosition = target.position();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    /** {@code heading} turned toward {@code wanted} by at most {@code maxRadians}; both are unit vectors. */
    public static Vec3 steer(Vec3 heading, Vec3 wanted, double maxRadians) {
        double angle = Math.acos(Math.max(-1, Math.min(1, heading.dot(wanted))));
        if (angle <= maxRadians) return wanted;
        double sin = Math.sin(angle);
        if (sin < 1e-4) return heading;
        return heading.scale(Math.sin(angle - maxRadians) / sin).add(wanted.scale(Math.sin(maxRadians) / sin)).normalize();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) fly();
        if (isRemoved()) return;
        Vec3 motion = getDeltaMovement();
        if (!level().isClientSide) setPos(getX() + motion.x, getY() + motion.y, getZ() + motion.z);
        else flyAhead(motion);
        updateRotation();
        if (level().isClientSide && motion.lengthSqr() > 1e-4) {
            Vec3 tail = position().subtract(motion.normalize().scale(WeaponTuning.ROCKET_TAIL + 3));
            level().addParticle(ParticleTypes.LARGE_SMOKE, tail.x, tail.y, tail.z, -motion.x * 0.05, -motion.y * 0.05, -motion.z * 0.05);
            level().addParticle(ParticleTypes.REVERSE_PORTAL, tail.x, tail.y, tail.z, -motion.x * 0.1, -motion.y * 0.1, -motion.z * 0.1);
        } else if (!level().isClientSide && tickCount >= WeaponTuning.ROCKET_LIFE) {
            burst(position());
        }
    }

    // Where the server last said it was, carried forward as it flies, and the ticks left to ease onto it.
    private double serverX, serverY, serverZ;
    private int easing;

    /**
     * At two blocks a tick, waiting for each position from the server shows as jumps whenever two arrive at once or one is
     * late. The client flies it on by its own motion instead, and eases onto where the server says it is over a few ticks.
     */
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
        easing = 3;
    }

    private void fly() {
        Vec3 motion = getDeltaMovement();
        double speed = Math.min(WeaponTuning.ROCKET_CRUISE_SPEED, Math.max(motion.length(), WeaponTuning.ROCKET_LAUNCH_SPEED) + WeaponTuning.ROCKET_BOOST);
        Vec3 heading = motion.lengthSqr() < 1e-6 ? getOwnerLookOr(new Vec3(0, 1, 0)) : motion.normalize();
        boolean locked = lockedEntity != null || lockedPosition != null;
        Vec3 aim = locked ? lockedAim(speed) : lookedAt();
        if (locked && position().distanceTo(lockedPosition) <= Math.max(WeaponTuning.ROCKET_FUSE, speed)) {
            burst(position());
            return;
        }
        if (aim != null && aim.distanceToSqr(position()) > 1e-4) {
            double turn = Math.toRadians(locked ? WeaponTuning.ROCKET_LOCK_TURN : WeaponTuning.ROCKET_LOOK_TURN);
            // At a fixed turn rate it could circle a close target for ever, so it turns harder the nearer it gets.
            if (locked) turn *= 1 + WeaponTuning.ROCKET_TERMINAL_RANGE / Math.max(1, position().distanceTo(lockedPosition));
            heading = steer(heading, aim.subtract(position()).normalize(), turn);
        }
        setDeltaMovement(heading.scale(speed));
        warnTarget();
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS && !net.neoforged.neoforge.event.EventHooks.onProjectileImpact(this, hit)) hitTargetOrDeflectSelf(hit);
    }

    /** A player being hunted hears it coming: the beeps come faster and higher as it closes. */
    private void warnTarget() {
        if (!(lockedEntity instanceof ServerPlayer target) || !target.isAlive()) return;
        if (MissileWarning.incoming(target, this, position().distanceTo(target.getBoundingBox().getCenter()), tickCount - lastBeep)) lastBeep = tickCount;
    }

    /** Where a locked missile steers now. A creature that dies or leaves leaves its last position as the target. */
    private Vec3 lockedAim(double speed) {
        Vec3 lead = Vec3.ZERO;
        if (lockedEntity != null) {
            if (lockedEntity.isAlive() && lockedEntity.level() == level()) {
                lockedPosition = lockedEntity.getBoundingBox().getCenter();
                // Players' motion is not tracked on the server, so the target's velocity is read from where it has been.
                if (lastTargetCenter != null) targetVelocity = targetVelocity.scale(0.5).add(lockedPosition.subtract(lastTargetCenter).scale(0.5));
                lastTargetCenter = lockedPosition;
                // Aim at where it will be when the missile arrives, not where it is: a flier is never where it was.
                double flight = Math.min(WeaponTuning.ROCKET_LEAD_MAX, position().distanceTo(lockedPosition) / Math.max(1, speed));
                lead = targetVelocity.scale(flight);
            } else {
                lockedEntity = null;
            }
        }
        Vec3 to = lockedPosition.subtract(position());
        double flat = to.horizontalDistance();
        // The Javelin's top attack: climb over anything between here and a distant target, then dive, if there is sky to do it in.
        if (flat > WeaponTuning.ROCKET_LOFT_MIN && level().canSeeSky(blockPosition()))
            return lockedPosition.add(lead).add(0, Math.min(WeaponTuning.ROCKET_LOFT_MAX, flat * WeaponTuning.ROCKET_LOFT), 0);
        return lockedPosition.add(lead);
    }

    /** What the shooter is looking at, if they are still there with the launcher in hand. */
    @Nullable
    private Vec3 lookedAt() {
        if (!(getOwner() instanceof LivingEntity owner) || !owner.isAlive() || owner.level() != level()) return null;
        if (!(owner.getMainHandItem().getItem() instanceof EventHorizonItem) && !(owner.getOffhandItem().getItem() instanceof EventHorizonItem)) return null;
        Vec3 eye = owner.getEyePosition(), look = owner.getLookAngle();
        HitResult aim = WeaponTrace.look(owner, eye, look, WeaponTuning.HORIZON_LOCK_RANGE, 0);
        return aim.getType() == HitResult.Type.MISS ? eye.add(look.scale(WeaponTuning.HORIZON_LOCK_RANGE)) : aim.getLocation();
    }

    private Vec3 getOwnerLookOr(Vec3 fallback) {
        return getOwner() != null ? getOwner().getLookAngle() : fallback;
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

    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 256 * 256; }
    @Override public boolean isOnFire() { return false; }
}
