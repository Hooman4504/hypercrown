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
 * Star Wheel's star: a spinning four-pointed star of energy, thrown out and coming back to the hand. Its flight is the
 * server's alone; clients are told where it is and how fast it goes, and fly it on between (as the Event Horizon's missile).
 * It is a real entity so everyone sees it. It is never saved: a star left behind by a restart is simply gone.
 *
 * <p>Out: it slows to a stop {@link CrownTuning#STAR_RANGE} blocks off, in a straight line (with
 * Guiding Light, it homes on the creature the light would guide a shot onto instead, at full speed). What it meets, a
 * creature or a block, it hits and bounces off, going on out the new way for the rest of its run. Back: straight to the
 * thrower's hand, speeding up; bouncing off what it meets on the way, it comes round to the hand again (after a while it
 * passes through blocks, so it always comes home). Each creature is hit once a throw. The thrower's key opens a short catch window ({@link #window()});
 * reaching the thrower inside it, it is struck straight back out where they look ({@link StarWheel#rethrow}).</p>
 */
public final class StarWheelEntity extends Projectile {
    public static final int OUT = 0, BACK = 1, HELD = 2, COMET = 3;
    private static final EntityDataAccessor<Integer> THROW = SynchedEntityData.defineId(StarWheelEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(StarWheelEntity.class, EntityDataSerializers.INT);
    /** Catch window ticks left; 0 when none is open. */
    private static final EntityDataAccessor<Integer> WINDOW = SynchedEntityData.defineId(StarWheelEntity.class, EntityDataSerializers.INT);
    /** The speed the first throw leaves the hand at: out {@link CrownTuning#STAR_RANGE} blocks in {@link CrownTuning#STAR_OUT_TICKS}. */
    public static final double BASE_SPEED = 2 * CrownTuning.STAR_RANGE / CrownTuning.STAR_OUT_TICKS;

    private Vec3 heading = new Vec3(0, 0, 1), carried = Vec3.ZERO, velocity = Vec3.ZERO;
    private double speed, backSpeed;
    private int outTicks = CrownTuning.STAR_OUT_TICKS, phaseTicks, flightTicks;
    /** Whether the thrower has spent this pass's catch window (open now, or closed without the star). */
    private boolean windowSpent;
    /** Whether it has bounced on its way home (it comes round to the hand then, rather than flying straight in). */
    private boolean bouncedHome;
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
        builder.define(WINDOW, 0);
    }

    /** Which throw of the run this is (1 to {@link CrownTuning#STAR_THROWS}). */
    public int throwNumber() { return entityData.get(THROW); }

    /** {@link #OUT}, {@link #BACK}, {@link #HELD} or {@link #COMET}. */
    public int state() { return entityData.get(STATE); }

    /** Catch window ticks left (0: none open). */
    public int window() { return entityData.get(WINDOW); }

    /** How much faster than the first throw this one is: half as fast again per throw. */
    public double speedFactor() { return 1 + CrownTuning.STAR_SPEED_STEP * (throwNumber() - 1); }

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

    /**
     * How fast a shooting star is flying: the steadier of where they were last tick and Shooting Star's own reading over
     * the last two (a player's moves reach the server unevenly, so either alone can read nothing at the moment of a press).
     */
    public static Vec3 flight(ServerPlayer p) {
        Vec3 now = velocity(p);
        Vec3 step = CrownHelper.data(p).starStep;
        return step != null && step.lengthSqr() > now.lengthSqr() ? step : now;
    }

    /**
     * Sends it out: throw {@code number} of the run, where its thrower looks. The first throw leaves the hand; a later one
     * is struck back out from where it meets them, never stopping (a parry, more than a catch).
     */
    public void launch(ServerPlayer owner, int number) {
        entityData.set(THROW, number);
        entityData.set(STATE, OUT);
        entityData.set(WINDOW, 0);
        windowSpent = false;
        bouncedHome = false;
        if (number == 1) {
            Vec3 hand = hand(owner);
            setPos(hand.x, hand.y, hand.z);
        }
        heading = owner.getLookAngle().normalize();
        double factor = speedFactor();
        speed = BASE_SPEED * factor;
        outTicks = Math.max(2, (int) Math.round(CrownTuning.STAR_OUT_TICKS / factor));
        // From a shooting star, it leaves with its thrower's own speed.
        carried = ShootingStar.active(owner) ? flight(owner) : Vec3.ZERO;
        homing = GuidingLight.active(owner) ? GuidingLight.shotTarget(owner) : null;
        phaseTicks = 0;
        flightTicks = 0;
        hit.clear();
        budget = new GemTargeting.BossBudget();
        velocity = heading.scale(speed).add(carried);
        setDeltaMovement(velocity);
        hasImpulse = true;
    }

    /** How fast its thrower was flying when it was fired as a comet (0 for a thrown star). */
    private double cometFlight;

    /**
     * Fires it as a comet, from a Shooting Star in flight: it takes the flight's speed, {@code flight} blocks a tick (its
     * thrower is stopped by the caller), and goes straight where they look, never to come back.
     */
    public void launchComet(ServerPlayer owner, double flight) {
        entityData.set(THROW, CrownTuning.STAR_THROWS); // as hot as a last throw
        entityData.set(STATE, COMET);
        entityData.set(WINDOW, 0);
        Vec3 hand = hand(owner);
        setPos(hand.x, hand.y, hand.z);
        cometFlight = flight;
        heading = owner.getLookAngle().normalize();
        speed = Math.max(CrownTuning.COMET_MIN_SPEED, flight + CrownTuning.COMET_SPEED_ADD);
        outTicks = (int) Math.ceil(CrownTuning.COMET_RANGE / speed);
        phaseTicks = 0;
        flightTicks = 0;
        velocity = heading.scale(speed);
        setDeltaMovement(velocity);
        hasImpulse = true;
    }

    /** How hard a comet's burst is, 0 to 1: by how fast its thrower was flying (up to a Shooting Star's top speed). */
    public double cometPower() {
        return Mth.clamp(cometFlight / ShootingStar.TOP, 0, 1);
    }

    /** How hard this throw hits (before the crown's strength). */
    public double damage() {
        return CrownTuning.STAR_DAMAGE * Math.pow(CrownTuning.STAR_DAMAGE_STEP, throwNumber() - 1);
    }

    /**
     * The key, pressed while it is out: opens this pass's catch window, if it hasn't been spent and there is a throw left.
     * True if it opened.
     */
    public boolean openWindow() {
        if (windowSpent || state() == HELD || throwNumber() >= CrownTuning.STAR_THROWS) return false;
        windowSpent = true;
        entityData.set(WINDOW, windowLength());
        return true;
    }

    /** How long this throw's catch window is: shorter each throw, as each comes back faster. */
    public int windowLength() {
        return Math.max(CrownTuning.STAR_WINDOW_MIN, CrownTuning.STAR_CATCH_WINDOW - CrownTuning.STAR_WINDOW_STEP * (throwNumber() - 1));
    }

    /** Whether this pass's window is still to be opened (the key would open it). */
    public boolean windowReady() {
        return !windowSpent && state() != HELD && throwNumber() < CrownTuning.STAR_THROWS;
    }

    /** About how many ticks till it is back at the hand, or -1 if it isn't yet headed there. */
    public int ticksHome(LivingEntity owner) {
        if (state() != BACK) return -1;
        Vec3 to = hand(owner).subtract(position());
        double distance = to.length();
        double moving = velocity.length();
        if (distance < 0.5) return 0;
        if (moving < 0.05 || velocity.dot(to) < 0.7 * moving * distance) return -1;
        return (int) Math.ceil(distance / Math.max(moving, backSpeed));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            flyAhead(getDeltaMovement());
            return;
        }
        ServerPlayer owner = thrower();
        if (owner == null || !owner.isAlive() || owner.level() != level() || owner.distanceToSqr(this) > 96 * 96
                || ++flightTicks > CrownTuning.STAR_LIFE) {
            discard();
            return;
        }
        phaseTicks++;
        int window = window();
        if (window > 0) entityData.set(WINDOW, window - 1);
        Vec3 from = position();
        Vec3 motion;
        if (state() == COMET) {
            comet(owner, from);
            return;
        }
        switch (state()) {
            case OUT -> motion = out(owner, from);
            case BACK -> motion = back(owner, from);
            default -> {
                // Waiting at the hand for a late press; then it fades.
                Vec3 hand = hand(owner);
                setPos(hand.x, hand.y, hand.z);
                setDeltaMovement(velocity(owner));
                hasImpulse = true;
                if (phaseTicks > CrownTuning.STAR_LINGER) discard();
                return;
            }
        }
        if (isRemoved() || state() == HELD || flightTicks == 0) return; // caught (or thrown again) at the hand this tick
        motion = bounce(owner, from, motion);
        setPos(from.x + motion.x, from.y + motion.y, from.z + motion.z);
        setDeltaMovement(motion);
        hasImpulse = true;
        if (tickCount % 3 == 0) level().playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5f,
                1.2f + 0.2f * throwNumber());
    }

    private Vec3 out(ServerPlayer owner, Vec3 from) {
        if (homing != null && homing.isAlive() && !homing.isRemoved() && homing.level() == level() && phaseTicks <= outTicks * 2) {
            Vec3 to = homing.getBoundingBox().getCenter().subtract(from);
            // It turns hard, and straight onto its target once near (at its speed a set turn would only circle it).
            double near = to.length();
            if (near > 1e-2) heading = near < Math.max(CrownTuning.GUIDE_LOCK, speed * 2) ? to.scale(1 / near)
                    : SingularityMissile.steer(heading, to.scale(1 / near), 0.5);
            velocity = heading.scale(speed);
            return velocity;
        }
        if (homing != null || phaseTicks >= outTicks) {
            turnBack(Vec3.ZERO);
            return back(owner, from);
        }
        // Straight out (or off what it last bounced off), slowing to a stop at the end of its run.
        double s = phaseTicks / (double) outTicks;
        velocity = heading.scale(speed * Math.max(0.05, 1 - s)).add(carried.scale(1 - s));
        return velocity;
    }

    /** It starts home, going {@code motion} (a bounce's, or nothing at the end of its run out). */
    private void turnBack(Vec3 motion) {
        entityData.set(STATE, BACK);
        phaseTicks = 0;
        homing = null;
        velocity = motion;
        backSpeed = Math.max(motion.length(), speed * 0.15);
    }

    private Vec3 back(ServerPlayer owner, Vec3 from) {
        Vec3 hand = hand(owner);
        Vec3 to = hand.subtract(from);
        double distance = to.length();
        // It speeds up to its throw's speed, or faster than its thrower if they fly off (a shooting star outruns it otherwise).
        double top = Math.max(speed, flight(owner).length() * 1.3 + 0.5);
        backSpeed = Math.min(top, backSpeed + speed / Math.max(2, outTicks / 2.0));
        if (distance <= Math.max(backSpeed, velocity.length()) || distance < 0.5) {
            arrive(owner);
            return Vec3.ZERO;
        }
        // Straight for the hand; after a bounce on the way home it turns toward it gently at first (the bounce carries it
        // off before it comes round), harder each tick, till it flies straight in.
        double pull = bouncedHome ? Math.min(1, 0.18 + 0.07 * phaseTicks) : 1;
        velocity = velocity.lerp(to.scale(backSpeed / distance), pull);
        return velocity;
    }

    /** Back at the hand: thrown again if a catch window is open; the last throw of a run is caught; a spent window drops it. */
    private void arrive(ServerPlayer owner) {
        Vec3 hand = hand(owner);
        if (window() > 0) {
            StarWheel.rethrow(owner, this); // struck back out from where it meets them
            flightTicks = 0;
            return;
        }
        setPos(hand.x, hand.y, hand.z);
        if (throwNumber() >= CrownTuning.STAR_THROWS) {
            level().playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 1.6f);
            StarWheel.finished(owner, this, true);
            discard();
            return;
        }
        if (windowSpent) {
            // Pressed too soon: the window closed before it got here, and it fizzles out in the hand.
            // (A little out ahead of the hand: at the hand itself it would fill its thrower's view.)
            Vec3 puff = hand.add(owner.getLookAngle().scale(1.2));
            if (level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.END_ROD, puff.x, puff.y, puff.z, 4, 0.1, 0.1, 0.1, 0.02);
            level().playSound(null, hand.x, hand.y, hand.z, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.7f, 0.8f);
            discard();
            return;
        }
        entityData.set(STATE, HELD);
        phaseTicks = 0;
    }

    /**
     * The move from {@code from} by {@code motion}, cut short where it meets a creature it hasn't hit this throw (it hits it)
     * or a block, and bounced off whichever it meets first.
     */
    private Vec3 bounce(ServerPlayer owner, Vec3 from, Vec3 motion) {
        if (motion.lengthSqr() < 1e-8) return motion;
        Vec3 to = from.add(motion);
        double best = 1;
        Vec3 normal = null;
        LivingEntity struck = null;
        // Blocks (after a while coming home it passes through them, so a star can never be trapped).
        boolean solid = state() == OUT || phaseTicks < 30;
        if (solid) {
            BlockHitResult wall = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (wall.getType() != HitResult.Type.MISS) {
                best = wall.getLocation().distanceTo(from) / motion.length();
                normal = Vec3.atLowerCornerOf(wall.getDirection().getNormal());
            }
        }
        // Creatures.
        if (level() instanceof ServerLevel level) {
            double r = CrownTuning.STAR_HIT_RADIUS;
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(r + 1),
                    e -> e != owner && e.isAlive() && !hit.contains(e.getId()) && GemTargeting.canAffect(owner, e, false))) {
                AABB box = target.getBoundingBox().inflate(r);
                double at;
                if (box.contains(from)) at = 0;
                else {
                    var clip = box.clip(from, to);
                    if (clip.isEmpty()) continue;
                    at = clip.get().distanceTo(from) / motion.length();
                }
                if (at > best) continue;
                best = at;
                struck = target;
                Vec3 away = from.add(motion.scale(at)).subtract(target.getBoundingBox().getCenter());
                away = new Vec3(away.x, away.y * 0.5, away.z); // off its side more than up into the sky
                normal = away.lengthSqr() < 1e-6 ? motion.normalize().scale(-1) : away.normalize();
            }
        }
        if (normal == null) return motion;
        if (struck != null) strike(owner, struck, motion);
        else level().playSound(null, from.x, from.y, from.z, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 1f, 1.4f);
        Vec3 reach = motion.scale(Math.max(0, best - 0.02));
        // Mirrored off what it met (heading into it, that is, else it just goes on, already leaving it). Going out, it
        // goes on out the new way for the rest of its run; coming home, it comes round again.
        double into = motion.dot(normal);
        Vec3 off = into < 0 ? motion.subtract(normal.scale(2 * into)) : motion;
        if (off.lengthSqr() < 1e-8) return reach;
        if (state() == OUT) {
            heading = off.normalize();
            carried = Vec3.ZERO;
            homing = null;
        } else {
            velocity = off.normalize().scale(Math.max(off.length(), speed * 0.4) * CrownTuning.STAR_BOUNCE);
            backSpeed = velocity.length();
            phaseTicks = 0;
            bouncedHome = true;
        }
        return reach;
    }

    /** A comet's tick: straight on, bursting on the first creature or block it meets, or at the end of its run. */
    private void comet(ServerPlayer owner, Vec3 from) {
        Vec3 motion = velocity;
        Vec3 to = from.add(motion);
        double best = 1;
        Vec3 normal = motion.normalize().scale(-1);
        boolean met = false;
        BlockHitResult wall = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (wall.getType() != HitResult.Type.MISS) {
            best = wall.getLocation().distanceTo(from) / motion.length();
            normal = Vec3.atLowerCornerOf(wall.getDirection().getNormal());
            met = true;
        }
        if (level() instanceof ServerLevel level) {
            double r = CrownTuning.STAR_HIT_RADIUS;
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(r + 1),
                    e -> e != owner && e.isAlive() && GemTargeting.canAffect(owner, e, false))) {
                AABB box = target.getBoundingBox().inflate(r);
                double at;
                if (box.contains(from)) at = 0;
                else {
                    var clip = box.clip(from, to);
                    if (clip.isEmpty()) continue;
                    at = clip.get().distanceTo(from) / motion.length();
                }
                if (at < best) {
                    best = at;
                    met = true;
                }
            }
        }
        Vec3 reach = from.add(motion.scale(best));
        if (met || phaseTicks >= outTicks) {
            setPos(reach.x, reach.y, reach.z);
            burst(owner, reach.add(normal.scale(0.3)));
            discard();
            return;
        }
        setPos(to.x, to.y, to.z);
        setDeltaMovement(motion);
        hasImpulse = true;
        if (tickCount % 2 == 0) level().playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 2f);
    }

    /** A comet bursts: a shockwave out from {@code at}, harder the faster its thrower flew. */
    private void burst(ServerPlayer owner, Vec3 at) {
        if (!(level() instanceof ServerLevel level)) return;
        double t = cometPower();
        double reach = Mth.lerp(t, CrownTuning.COMET_REACH_MIN, CrownTuning.COMET_REACH_MAX);
        com.hooman.hypercrown.weapon.StarShockwave.start(level, owner.getUUID(), owner, owner.damageSources().indirectMagic(this, owner), at, reach,
                Mth.lerp(t, CrownTuning.COMET_DAMAGE_MIN, CrownTuning.COMET_DAMAGE_MAX) * CrownHelper.power(owner),
                Mth.lerp(t, CrownTuning.COMET_SHOVE_MIN, CrownTuning.COMET_SHOVE_MAX), new HashSet<>(), new GemTargeting.BossBudget(), false, 0,
                com.hooman.hypercrown.gem.GemVisuals.FLAG_IMPACT);
        level.sendParticles(ParticleTypes.FLASH, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 30, 0.3, 0.3, 0.3, 0.35);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2f + 2f * (float) t, 1.3f);
        level.playSound(null, at.x, at.y, at.z, ModRegistries.STAR_IMPACT.get(), SoundSource.PLAYERS, 2f + 2f * (float) t, 1.5f);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 2f, 0.7f);
        for (ServerPlayer near : level.players())
            if (near.position().distanceToSqr(at) <= reach * reach * 6)
                com.hooman.hypercrown.gem.GemActivationHandler.requestShake(near, (int) (8 + 8 * t), 0.3f + 0.4f * (float) t);
    }

    /** Hits {@code target} (once this throw). */
    private void strike(ServerPlayer owner, LivingEntity target, Vec3 motion) {
        if (!(level() instanceof ServerLevel level)) return;
        Vec3 push = motion.lengthSqr() < 1e-6 ? heading : motion.normalize();
        hit.add(target.getId());
        target.invulnerableTime = 0; // a later throw of the run hits again, however soon
        GemTargeting.hurt(target, owner.damageSources().indirectMagic(this, owner), damage() * CrownHelper.power(owner), owner, budget);
        target.push(push.x * CrownTuning.STAR_KNOCKBACK, 0.1, push.z * CrownTuning.STAR_KNOCKBACK);
        target.hurtMarked = true;
        Vec3 at = target.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 6, 0.2, 0.2, 0.2, 0.08);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 1f, 1.5f);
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
