package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.gem.RubyBlast;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Apocalyptic Ruby's crown moves after the first: Backblast (Z, the first, its charge kept by {@link ActiveAbilities}),
 * Third Law (X) and Liftoff (C). Their blasts are {@link RubyBlast}'s look and sound; the damage, throws and crater are
 * here. A player thrown by Backblast or Third Law takes no fall damage from it: the next landing is forgiven
 * ({@link #protect}).
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class RubyMoves {
    private RubyMoves() {}

    // ------------------------------------------------------------------ tuning

    /** Backblast: a full charge takes this long; the launch speed (blocks a tick) from a tap to a full charge. */
    public static final int BACKBLAST_CHARGE_TICKS = 20;
    public static final double BACKBLAST_SPEED_MIN = 0.9, BACKBLAST_SPEED_MAX = 3.0;
    /** Backblast's jet behind you: its size, and the damage to those caught in it, from a tap to a full charge. */
    public static final double BACKBLAST_RADIUS_MIN = 3, BACKBLAST_RADIUS_MAX = 5, BACKBLAST_DAMAGE_MIN = 4, BACKBLAST_DAMAGE_MAX = 10;
    /** Third Law: speeds (blocks a tick) for its smallest and largest blast; the damage and size between them. */
    public static final double THIRD_LAW_SPEED_LOW = 0.28, THIRD_LAW_SPEED_HIGH = 3.0;
    public static final double THIRD_LAW_DAMAGE_MIN = 5, THIRD_LAW_DAMAGE_MAX = 36, THIRD_LAW_RADIUS_MIN = 2, THIRD_LAW_RADIUS_MAX = 8;
    /** Third Law throws you back this many times your speed, and at least this fast, even standing still. */
    public static final double THIRD_LAW_THROW = 1.2, THIRD_LAW_MIN_THROW = 0.72;
    /** Liftoff: reach, the marker's warning, the blast's size and damage (half at the edge), and how high it throws. */
    public static final double LIFTOFF_RANGE = 48, LIFTOFF_RADIUS = 5, LIFTOFF_DAMAGE = 14, LIFTOFF_EDGE_SHARE = 0.5, LIFTOFF_LIFT = 1.55;
    public static final int LIFTOFF_DELAY = 20, LIFTOFF_CRATER = 3, LIFTOFF_CRATER_DEPTH = 2;
    /** How long a launch's landing stays forgiven, at most. */
    private static final int SAFE_TICKS = 600;

    // ------------------------------------------------------------------ Backblast

    /** Fires Backblast at a charge from 0 (a tap) to 1 (held the full second). */
    public static void backblast(ServerPlayer p, float charge) {
        ServerLevel level = p.serverLevel();
        Vec3 look = p.getLookAngle();
        double speed = BACKBLAST_SPEED_MIN + (BACKBLAST_SPEED_MAX - BACKBLAST_SPEED_MIN) * charge;
        Vec3 launch = look.scale(speed);
        // Off the ground, or friction eats a flat launch at once.
        double up = p.onGround() ? Math.max(launch.y + 0.1, 0.42) : launch.y + 0.1;
        p.setDeltaMovement(launch.x, up, launch.z);
        p.hurtMarked = true;
        p.hasImpulse = true;
        protect(p);
        // The jet behind, from a broad base.
        Vec3 dir = look.scale(-1);
        Vec3 origin = middle(p).add(dir.scale(0.8));
        double radius = BACKBLAST_RADIUS_MIN + (BACKBLAST_RADIUS_MAX - BACKBLAST_RADIUS_MIN) * charge;
        RubyBlast.jet(level, origin, (float) radius, dir, 1);
        double damage = BACKBLAST_DAMAGE_MIN + (BACKBLAST_DAMAGE_MAX - BACKBLAST_DAMAGE_MIN) * charge;
        cone(p, origin, dir, radius, radius * 0.5, 0.45, damage, 0.8 + 0.8 * charge);
    }

    private record Charge(long start, int visual) {}

    private static final Map<UUID, Charge> CHARGING = new HashMap<>();
    /** The charge's rig behind the wearer lasts at most this long (it is ended at release); a longer hold stays full. */
    private static final int CHARGE_VISUAL_TICKS = 20 * 60;

    /**
     * Backblast's key went down: its charge starts, and the thruster rig behind the wearer shows for everyone near
     * ({@code extra}: 3, the wearer's id, the ticks to a full charge; drawn by RubyChargePainters).
     */
    public static void startCharge(ServerPlayer p, long now) {
        endChargeVisual(p);
        int visual = GemVisuals.send(p.serverLevel(), GemVisuals.Kind.BURST, CatastropheGem.APOCALYPTIC_RUBY, p.position(), null, 1, 0,
                CHARGE_VISUAL_TICKS, p.getRandom().nextLong(), GemVisuals.FLAG_BLAST, new float[]{3, p.getId(), BACKBLAST_CHARGE_TICKS});
        CHARGING.put(p.getUUID(), new Charge(now, visual));
    }

    /** Backblast's key came up: how far it was charged (0 to 1), or -1 if it wasn't being charged. */
    public static float takeCharge(ServerPlayer p, long now) {
        Charge charge = CHARGING.remove(p.getUUID());
        if (charge == null) return -1;
        GemVisuals.end(p.serverLevel(), charge.visual());
        return Math.max(0, Math.min(1, (now - charge.start()) / (float) BACKBLAST_CHARGE_TICKS));
    }

    private static void endChargeVisual(ServerPlayer p) {
        Charge charge = CHARGING.remove(p.getUUID());
        if (charge != null) GemVisuals.end(p.serverLevel(), charge.visual());
    }

    // ------------------------------------------------------------------ Third Law

    /** How big a Third Law is at a speed: 0 at a sprint or slower, 1 at a full Backblast or faster. */
    public static double thirdLawScale(double speed) {
        return Math.max(0, Math.min(1, (speed - THIRD_LAW_SPEED_LOW) / (THIRD_LAW_SPEED_HIGH - THIRD_LAW_SPEED_LOW)));
    }

    /** Third Law: a jet where you look, as big as you are fast, and you thrown the other way at your speed. */
    public static boolean thirdLaw(ServerPlayer p) {
        double speed = speed(p);
        double t = thirdLawScale(speed);
        Vec3 look = p.getLookAngle();
        Vec3 origin = p.getEyePosition().add(look.scale(1.2));
        double radius = THIRD_LAW_RADIUS_MIN + (THIRD_LAW_RADIUS_MAX - THIRD_LAW_RADIUS_MIN) * t;
        // The jet carries who fired it and how strong, for the user's power gauge.
        RubyBlast.jet(p.serverLevel(), origin, (float) radius, look, 0, p.getId(), (float) t);
        double damage = THIRD_LAW_DAMAGE_MIN + (THIRD_LAW_DAMAGE_MAX - THIRD_LAW_DAMAGE_MIN) * t;
        cone(p, origin, look, radius, radius * 0.15, 0.3, damage, 0.8 + 1.2 * t);
        Vec3 back = look.scale(-Math.max(speed * THIRD_LAW_THROW, THIRD_LAW_MIN_THROW));
        // On the ground, a jump's worth up too, or friction would stop the throw in a few blocks.
        p.setDeltaMovement(back.x, p.onGround() ? Math.max(back.y, 0) + 0.42 : back.y, back.z);
        p.hurtMarked = true;
        p.hasImpulse = true;
        protect(p);
        return true;
    }

    // ------------------------------------------------------------------ Liftoff

    private record Pending(ServerLevel level, UUID owner, @Nullable Entity target, Vec3 at, long fireAt, int visual) {}

    private static final List<Pending> PENDING = new ArrayList<>();

    /** Liftoff: marks what the wearer looks at within reach; it goes off a second later. False (no cooldown) if nothing is in reach. */
    public static boolean liftoff(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(LIFTOFF_RANGE));
        BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 stop = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(p, eye, stop, new AABB(eye, stop).inflate(1),
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e != p, eye.distanceToSqr(stop));
        Entity target = entity == null ? null : entity.getEntity();
        Vec3 at;
        if (target != null) at = target.position();
        else if (block.getType() == HitResult.Type.BLOCK) at = block.getLocation();
        else {
            p.displayClientMessage(Component.translatable("message.hypercrown.liftoff.nothing", (int) LIFTOFF_RANGE), true);
            return false;
        }
        // The marker; extra is 2, the delay, and the blast's reach (its ring is drawn on the ground).
        int visual = GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.APOCALYPTIC_RUBY, at, null, 1.6f, 0,
                LIFTOFF_DELAY + 25, level.getRandom().nextLong(), GemVisuals.FLAG_BLAST, new float[]{2, LIFTOFF_DELAY, (float) LIFTOFF_RADIUS});
        level.playSound(null, at.x, at.y, at.z, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 1.2f, 1.6f);
        PENDING.add(new Pending(level, p.getUUID(), target, at, level.getGameTime() + LIFTOFF_DELAY, visual));
        return true;
    }

    /** Whether a Liftoff is marked and waiting to go off, anywhere (for tests). */
    public static boolean liftoffPending() { return !PENDING.isEmpty(); }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) return;
        List<Pending> due = new ArrayList<>();
        for (int i = 0; i < PENDING.size(); i++) {
            Pending pending = PENDING.get(i);
            // The marker follows a creature until it goes off.
            if (pending.target() != null && pending.target().isAlive() && pending.target().level() == pending.level()) {
                Vec3 at = pending.target().position();
                PENDING.set(i, pending = new Pending(pending.level(), pending.owner(), pending.target(), at, pending.fireAt(), pending.visual()));
                GemVisuals.move(pending.visual(), at);
            }
            if (pending.level().getGameTime() >= pending.fireAt()) due.add(pending);
        }
        PENDING.removeAll(due);
        for (Pending pending : due) detonate(pending);
    }

    private static void detonate(Pending pending) {
        ServerLevel level = pending.level();
        GemVisuals.end(level, pending.visual());
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(pending.owner());
        Vec3 at = pending.at();
        RubyBlast.play(level, at.add(0, 0.2, 0), (float) LIFTOFF_RADIUS, null);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        Vec3 middle = at.add(0, 0.5, 0);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(middle, middle).inflate(LIFTOFF_RADIUS + 1),
                e -> e.isAlive() && GemTargeting.canAffect(level, pending.owner(), e, false))) {
            double distance = middle(target).distanceTo(middle);
            if (distance > LIFTOFF_RADIUS + target.getBbWidth() * 0.5) continue;
            double share = 1 - (1 - LIFTOFF_EDGE_SHARE) * Math.min(1, distance / LIFTOFF_RADIUS);
            var source = owner != null ? level.damageSources().explosion(owner, owner) : level.damageSources().explosion(null, null);
            GemTargeting.hurt(target, source, LIFTOFF_DAMAGE * share * (owner != null ? CrownHelper.power(owner) : 1), owner, budget);
            lift(target, at);
        }
        // A small crater where it went off, if there is ground under it (the terrain rules and protected places apply).
        BlockHitResult ground = level.clip(new ClipContext(at.add(0, 0.5, 0), at.add(0, -3, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                net.minecraft.world.phys.shapes.CollisionContext.empty()));
        if (ground.getType() == HitResult.Type.BLOCK)
            GemEffects.crater(level, GemTerrain.begin(level, owner), BlockPos.containing(at), LIFTOFF_CRATER, false, LIFTOFF_CRATER_DEPTH,
                    level.getRandom().nextLong());
    }

    /** Throws a creature about 15 blocks up (bosses barely; knockback resistance counts), a little out from the middle. */
    static void lift(LivingEntity target, Vec3 from) {
        double resist = target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        double scale = GemTargeting.isBoss(target) ? 0.15 : Math.max(0.2, 1 - resist);
        Vec3 out = target.position().subtract(from).multiply(1, 0, 1);
        out = out.lengthSqr() < 1e-4 ? Vec3.ZERO : out.normalize().scale(0.3);
        target.setDeltaMovement(out.x * scale, LIFTOFF_LIFT * scale, out.z * scale);
        target.hurtMarked = true;
        target.hasImpulse = true;
    }

    // ------------------------------------------------------------------ shared

    /**
     * Hurts and throws what a jet catches: everything whose middle is ahead of {@code origin} along {@code dir}, within the
     * jet's reach (2.4 times its size, or the first block in the way), and within the cone ({@code base} wide at the start,
     * widening by {@code widen} a block). Damage falls to 60% at the far end.
     */
    private static void cone(ServerPlayer p, Vec3 origin, Vec3 dir, double radius, double base, double widen, double damage, double push) {
        ServerLevel level = p.serverLevel();
        double reach = radius * 2.4;
        BlockHitResult hit = level.clip(new ClipContext(origin, origin.add(dir.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.BLOCK) reach = Math.max(1, hit.getLocation().distanceTo(origin) + 1);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(reach + 1),
                e -> e.isAlive() && GemTargeting.canAffect(p, e, false))) {
            Vec3 rel = middle(target).subtract(origin);
            double along = rel.dot(dir);
            if (along < -1 || along > reach) continue;
            double lateral = rel.subtract(dir.scale(along)).length();
            if (lateral > base + Math.max(0, along) * widen + target.getBbWidth() * 0.5) continue;
            double share = 1 - 0.4 * Math.max(0, along) / reach;
            GemTargeting.hurt(target, level.damageSources().explosion(p, p), damage * share * CrownHelper.power(p), p, budget);
            double resist = GemTargeting.isBoss(target) ? 0.85 : target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            Vec3 shove = dir.scale(push * share * Math.max(0, 1 - resist));
            target.setDeltaMovement(target.getDeltaMovement().add(shove.x, 0.3 + Math.max(0, shove.y), shove.z));
            target.hurtMarked = true;
        }
    }

    private static Vec3 middle(Entity entity) {
        return entity.position().add(0, entity.getBbHeight() * 0.55, 0);
    }

    // ------------------------------------------------------------------ speed and landings

    private static final Map<UUID, Vec3> LAST = new HashMap<>(), VELOCITY = new HashMap<>();

    /** How fast a player is moving, in blocks a tick, from where the server has seen them over the last few ticks. */
    public static double speed(ServerPlayer p) {
        Vec3 v = VELOCITY.get(p.getUUID());
        return v == null ? p.getDeltaMovement().length() : Math.max(v.length(), 0);
    }

    /** For tests: as if the player had been moving at this speed. */
    public static void setSpeed(ServerPlayer p, double speed) {
        VELOCITY.put(p.getUUID(), new Vec3(speed, 0, 0));
    }

    private record Safe(long since, long until) {}

    private static final Map<UUID, Safe> SAFE = new HashMap<>();

    /** Forgives the player's next landing (a launch's). */
    public static void protect(ServerPlayer p) {
        long now = p.level().getGameTime();
        SAFE.put(p.getUUID(), new Safe(now, now + SAFE_TICKS));
        p.resetFallDistance();
    }

    /** Whether the player's next landing is forgiven (for tests). */
    public static boolean protectedLanding(ServerPlayer p) { return SAFE.containsKey(p.getUUID()); }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        UUID id = p.getUUID();
        Vec3 now = p.position(), last = LAST.put(id, now);
        if (last != null) {
            Vec3 moved = now.subtract(last);
            if (moved.lengthSqr() > 16) moved = Vec3.ZERO; // a teleport, not a speed
            Vec3 before = VELOCITY.getOrDefault(id, Vec3.ZERO);
            VELOCITY.put(id, before.scale(0.4).add(moved.scale(0.6)));
        }
        Charge charge = CHARGING.get(id);
        if (charge != null) {
            // Dead, crown off, or held past the rig's life: the charge is dropped.
            if (!p.isAlive() || !CrownHelper.isCrownActive(p) || p.level().getGameTime() - charge.start() > CHARGE_VISUAL_TICKS - 5) endChargeVisual(p);
            else if (p.tickCount % 5 == 0) GemVisuals.move(charge.visual(), p.position()); // for late viewers and range
        }
        Safe safe = SAFE.get(id);
        if (safe != null) {
            long time = p.level().getGameTime();
            // Landed (after leaving the ground), swimming, flying, or simply too long ago: the forgiveness is over.
            boolean landed = time - safe.since() > 5 && (p.onGround() || p.isInWater() || p.getAbilities().flying);
            if (time > safe.until() || landed) {
                if (landed) p.resetFallDistance();
                SAFE.remove(id);
            }
        }
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && SAFE.remove(p.getUUID()) != null) {
            event.setDistance(0);
            event.setDamageMultiplier(0);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        if (event.getEntity() instanceof ServerPlayer p) endChargeVisual(p);
        LAST.remove(id);
        VELOCITY.remove(id);
        SAFE.remove(id);
    }
}
