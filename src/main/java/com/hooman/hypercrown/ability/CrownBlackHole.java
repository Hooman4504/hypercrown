package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.weapon.WeaponTasks;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Black Hole, the Void Emerald's second move (H while the crown is switched to it), for keeping someone from getting
 * away: a black hole opens a few blocks in front of the wearer and stays in front of them, following where they go and
 * look, and drags things in, players half again as hard as anything else. It opens at once at about half a player's
 * height across ({@link CrownTuning#HOLE_CORE_START}) and grows, while it is held, to a player's height; its pull reaches
 * a little way at first ({@link CrownTuning#HOLE_REACH_START}) and further and further the longer it is held, out to
 * {@link CrownTuning#HOLE_REACH_FULL}. It eats no blocks.
 *
 * <p>When a player falls into its singularity, it collapses: everything about it is hurt by
 * {@link CrownTuning#HOLE_DAMAGE_PER_SECOND} for each second it was held (at full resonance), never the wearer. Anything
 * else that reaches the singularity is torn at instead, and it holds on. It is held: letting go of its key closes it
 * quietly, and so does running out of time ({@link CrownTuning#HOLE_GROW_TICKS}). The wearer is never pulled; the gem
 * rules decide who else is (teams, pets, villagers, protected places). If its wearer leaves (logs out, dies, changes
 * dimension) it stops where it is and runs on.</p>
 */
public final class CrownBlackHole implements WeaponTasks.Task {
    /** Each wearer's open hole (at most one: its cooldown outlasts it). */
    private static final Map<UUID, CrownBlackHole> OPEN = new HashMap<>();
    /** How much of the way to its place in front of the wearer the hole goes each tick: quick, with a little weight. */
    private static final double FOLLOW = 0.3;
    /** How far its look reaches, for the matter falling in and the bending of the screen (its pull reaches much further). */
    private static final float VISUAL_REACH = 7f;

    private final ServerLevel level;
    private final UUID owner;
    /** The wearer, followed while they are still here (the player object, so a test's fake wearer is followed too). */
    private final ServerPlayer holder;
    private Vec3 center;
    /** The wearer's crown strength when it opened (it keeps it if they leave). */
    private final double power;
    private final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
    private final int visual;
    private int age;
    private boolean closed;

    private CrownBlackHole(ServerPlayer wearer, Vec3 center) {
        this.level = wearer.serverLevel();
        this.owner = wearer.getUUID();
        this.holder = wearer;
        this.center = center;
        this.power = CrownHelper.power(wearer);
        this.visual = GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.VOID_EMERALD, center,
                new Vec3(CrownTuning.HOLE_CORE_START, CrownTuning.HOLE_CORE_FULL, CrownTuning.HOLE_GROW_TICKS),
                VISUAL_REACH, WeaponTuning.MODE_CROWN_HOLE, CrownTuning.HOLE_GROW_TICKS + 10, level.getRandom().nextLong(), 0, null);
        level.playSound(null, BlockPos.containing(center), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 2f, 0.5f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 1f, 0.6f);
    }

    // ------------------------------------------------------------------ the move key

    /** The wearer's hole while it is open, or null. */
    public static @Nullable CrownBlackHole openFor(UUID wearer) {
        CrownBlackHole hole = OPEN.get(wearer);
        return hole == null || hole.closed ? null : hole;
    }

    /** Where a hole belongs for this wearer: a few blocks ahead of their eyes (nearer, short of anything in the way). */
    public static Vec3 inFrontOf(ServerPlayer wearer) {
        Vec3 eye = wearer.getEyePosition(), look = wearer.getLookAngle().normalize();
        Vec3 far = eye.add(look.scale(CrownTuning.HOLE_DISTANCE));
        BlockHitResult hit = wearer.serverLevel().clip(new ClipContext(eye, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, wearer));
        Vec3 center = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().subtract(look.scale(1.5)) : far;
        return center.distanceToSqr(eye) < 4 ? eye.add(look.scale(2)) : center;
    }

    /** Opens a hole a few blocks in front of the wearer. Returns true if it opened. */
    public static boolean cast(ServerPlayer wearer) {
        if (openFor(wearer.getUUID()) != null) return false;
        CrownBlackHole hole = new CrownBlackHole(wearer, inFrontOf(wearer));
        OPEN.put(wearer.getUUID(), hole);
        WeaponTasks.add(hole);
        return true;
    }

    /** Closes the wearer's open hole quietly. Returns true if there was one. */
    public static boolean cancel(ServerPlayer wearer) {
        CrownBlackHole hole = openFor(wearer.getUUID());
        if (hole == null) return false;
        hole.close();
        wearer.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.hypercrown.black_hole.closed"), true);
        return true;
    }

    // ------------------------------------------------------------------ how big it is

    /** How long it has been held, 0 to 1 of the longest it can be. */
    public double growth() {
        return Mth.clamp(age / (double) CrownTuning.HOLE_GROW_TICKS, 0, 1);
    }

    private double eased() {
        double g = growth();
        return g * g * (3 - 2 * g);
    }

    /** How far it pulls from: a little way at first, then further and further. */
    public double pullRadius() {
        return Mth.lerp(eased(), CrownTuning.HOLE_REACH_START, CrownTuning.HOLE_REACH_FULL);
    }

    /** Its singularity's radius: what reaches it falls in. */
    public double horizon() {
        return Mth.lerp(eased(), CrownTuning.HOLE_CORE_START, CrownTuning.HOLE_CORE_FULL);
    }

    /** How much its collapse would hurt now: so much for each second it has been held. */
    public double collapseDamage() {
        return CrownTuning.HOLE_DAMAGE_PER_SECOND * age / 20.0 * power;
    }

    public Vec3 center() { return center; }

    // ------------------------------------------------------------------ each tick

    @Override public ServerLevel level() { return level; }

    @Override
    public boolean tick() {
        if (closed) return true;
        age++;
        follow();
        LivingEntity fell = pull();
        if (fell != null) {
            collapse(fell);
            return true;
        }
        if (age % 30 == 0) level.playSound(null, BlockPos.containing(center), SoundEvents.PORTAL_AMBIENT, SoundSource.PLAYERS,
                1.5f + 2f * (float) growth(), 0.7f - 0.25f * (float) growth());
        if (age >= CrownTuning.HOLE_GROW_TICKS) {
            close();
            return true;
        }
        return false;
    }

    private @Nullable ServerPlayer wearer() {
        return level.getServer().getPlayerList().getPlayer(owner);
    }

    /** Whether the wearer is still here to be followed: alive, in the game, in this world. */
    private boolean following() {
        return holder.isAlive() && !holder.isRemoved() && holder.level() == level && !Shadowstalk.phased(holder);
    }

    /** Moves toward its place in front of the wearer, and tells the clients where it went. */
    private void follow() {
        if (!following()) return;
        Vec3 target = inFrontOf(holder), to = center.add(target.subtract(center).scale(FOLLOW));
        if (to.distanceToSqr(center) < 1e-4) return;
        center = to;
        GemVisuals.move(visual, center);
    }

    private DamageSource source() {
        ServerPlayer wearer = wearer();
        return wearer != null ? wearer.damageSources().indirectMagic(wearer, wearer) : level.damageSources().magic();
    }

    /** Drags things in; tears at what reaches the singularity. Returns a player who fell into it, if one did. */
    private @Nullable LivingEntity pull() {
        double radius = pullRadius(), horizon = horizon();
        // Small, it tugs; held long, it drags hard.
        double strength = 0.55 + 0.45 * eased();
        AABB box = new AABB(center, center).inflate(radius);
        DamageSource source = null;
        for (Entity entity : level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator())) {
            if (entity instanceof FireworkRocketEntity rocket && rocket.getOwner() instanceof LivingEntity flier && rocket.distanceToSqr(flier) < 4) {
                level.sendParticles(ParticleTypes.POOF, rocket.getX(), rocket.getY(), rocket.getZ(), 6, 0.2, 0.2, 0.2, 0.02);
                rocket.discard(); // nothing flies out of a black hole
                continue;
            }
            if (entity instanceof Player player && Shadowstalk.phased(player)) continue;
            boolean living = entity instanceof LivingEntity;
            if (living ? !GemTargeting.canAffect(level, owner, entity, false)
                    : !(entity instanceof ItemEntity || entity instanceof ExperienceOrb || entity instanceof Projectile)) continue;
            Vec3 to = center.subtract(entity.position().add(0, entity.getBbHeight() / 2, 0));
            double distance = to.length();
            if (distance > radius) continue;
            if (entity instanceof LivingEntity target && distance <= horizon + target.getBbWidth() / 2) {
                // Into the singularity: a player makes it collapse; anything else is torn at, and it holds on.
                if (target instanceof Player) return target;
                if (age % CrownTuning.HOLE_DAMAGE_INTERVAL == 0) {
                    if (source == null) source = source();
                    GemTargeting.hurt(target, source, CrownTuning.HOLE_DAMAGE * power, wearer(), budget);
                }
            }
            if (distance > 0.3) {
                double pull = (CrownTuning.HOLE_PULL_EDGE + (CrownTuning.HOLE_PULL_CENTER - CrownTuning.HOLE_PULL_EDGE) * (1 - distance / radius)) * strength;
                if (entity instanceof Player) pull *= CrownTuning.HOLE_PLAYER_PULL;
                Vec3 motion = to.normalize().scale(pull);
                entity.push(motion.x, motion.y, motion.z);
                if (entity instanceof LivingEntity target) holdBack(target, to, distance, radius);
                entity.hurtMarked = true;
                entity.resetFallDistance();
            }
        }
        return null;
    }

    /** Whatever carries a creature away from the hole is taken from it (gliding ends): only the pull is left to move it. */
    private static void holdBack(LivingEntity target, Vec3 inward, double distance, double radius) {
        if (target.isFallFlying() && target instanceof Player glider) glider.stopFallFlying();
        Vec3 away = inward.normalize().scale(-1), motion = target.getDeltaMovement();
        double speed = motion.dot(away);
        if (speed <= 0) return;
        target.setDeltaMovement(motion.subtract(away.scale(speed * (1 - 0.5 * distance / radius))));
    }

    // ------------------------------------------------------------------ the end

    /** Closes quietly: it shrinks to nothing. */
    private void close() {
        if (closed) return;
        closed = true;
        OPEN.remove(owner, this);
        GemVisuals.end(level, visual);
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.VOID_EMERALD, center, new Vec3(VISUAL_REACH * (0.3 + 0.7 * eased()), 0, 0),
                (float) horizon(), WeaponTuning.MODE_CROWN_HOLE_CLOSE, 14, level.getRandom().nextLong(), 0, null);
        level.playSound(null, BlockPos.containing(center), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.5f, 0.6f);
    }

    /** A player fell in: it collapses, hurting everything about it for as long as it was held. */
    private void collapse(LivingEntity fell) {
        closed = true;
        OPEN.remove(owner, this);
        GemVisuals.end(level, visual);
        ServerPlayer wearer = wearer();
        DamageSource source = source();
        double damage = collapseDamage();
        for (LivingEntity entity : GemEffects.living(level, center, CrownTuning.HOLE_COLLAPSE_RADIUS, 64)) {
            if (!GemTargeting.canAffect(level, owner, entity, false) || entity instanceof Player player && Shadowstalk.phased(player)) continue;
            entity.invulnerableTime = 0;
            GemTargeting.hurt(entity, source, damage, wearer, budget);
            Vec3 away = entity.position().subtract(center);
            away = away.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : away.normalize();
            entity.push(away.x * 0.9, away.y * 0.5 + 0.4, away.z * 0.9);
            entity.hurtMarked = true;
        }
        for (ServerPlayer player : level.players())
            if (player.position().distanceToSqr(center) <= 400) GemActivationHandler.requestShake(player, 14, 0.6f);
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.VOID_EMERALD, center, null, (float) CrownTuning.HOLE_COLLAPSE_RADIUS,
                WeaponTuning.MODE_CROWN_HOLE_BLAST, 30, level.getRandom().nextLong(), GemVisuals.FLAG_IMPACT, null);
        level.playSound(null, BlockPos.containing(center), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 4f, 0.6f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 3f, 0.8f);
        if (wearer != null)
            wearer.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.hypercrown.black_hole.collapsed",
                    fell.getDisplayName(), Math.round(damage)), true);
    }

    /** Whether this hole has closed (collapsed or been closed). */
    public boolean closed() {
        return closed;
    }
}
