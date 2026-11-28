package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.network.ShootingStarPayload;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.StarShockwave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * Shooting Star, the Celestial Sapphire's third move (G while the crown is switched to it). For
 * {@code tuning.shootingStar.flightSeconds} (a minute) its wearer flies as with an elytra, wearing one or not, but faster
 * and on their own power: G launches them into the air and into flight, and until it runs out they can land and take
 * off again by jumping in the air. Holding the sprint key is the throttle: it drives them up to {@link #TOP}, 3.5 times a
 * rocket-boosted elytra's top speed, in about three seconds; let go and they coast back down to an elytra's. As long as
 * they keep moving they aren't pulled down: they go where they look (diving gathers speed, climbing without the
 * throttle spends it). Only when they have slowed almost to a stop do they glide down as an elytra would.
 *
 * <p>Fast enough, they break the sound barrier ({@link #BARRIER}): a boom heard far around, with an impact frame. Flying
 * into a wall or diving into the ground hard (what counts is the speed lost into it) makes a small crater where they hit,
 * and a shockwave runs out from it, with an impact frame, that hurts and throws what is near
 * (the gem rules decide who); the wearer is hurt only as much as an elytra crash at an elytra's top speed. G again ends
 * it early. Not while the escape lock is on (it is a very good way out of a fight); once flying, a new fight doesn't end
 * it. When it ends in the air, they float down (Slow Falling until they land). The cooldown counts from when it starts.</p>
 *
 * <p>A mace (or the Tectonic Breaker) smashes on a dive: what they have dropped since they last climbed or flew level
 * counts as a fall, with no cap, and the smash stops the drop as it stops a fall ({@code mixin.MaceItemMixin}).</p>
 *
 * <p>The flight itself runs where the game moves the wearer, on their own client and on the server alike
 * ({@code mixin.LivingEntityMixin}: in place of an elytra's physics); the server is told when the throttle is held
 * ({@code StarThrustPayload}). Crashes and the sound barrier are judged by the server from where the client puts them.</p>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class ShootingStar {
    private ShootingStar() {}

    /** An elytra's top speed with rockets, in blocks a tick, and this flight's: 3.5 times it. */
    public static final double CRUISE = 1.7, TOP = CRUISE * 3.5;
    /** The "sound barrier": the speed at which it booms (100 m/s, near the top). */
    public static final double BARRIER = 5.0;
    /** Below this, without the throttle, it glides as an elytra does. */
    public static final double LIFT_MIN = 0.45;
    /** How hard (blocks a tick, straight into the surface) a hit has to be to make a crater. */
    public static final double CRASH_SPEED = 2.0;
    /** Dropping less than this a tick (blocks) is flying level: it ends a dive. */
    private static final double DIVE_MIN = 0.02;
    /** The throttle's pull toward the top speed each tick, and the coast back down toward an elytra's without it. */
    private static final double ACCEL = 0.05, COAST = 0.015;

    // ------------------------------------------------------------------ the local player (client only)

    /** This game's own player's flight: until what game time it lasts (from {@link ShootingStarPayload}), and the throttle. */
    public static volatile long localUntil = -1;
    public static volatile boolean localThrust;

    public static void receive(Player local, ShootingStarPayload payload) {
        localUntil = payload.ticksLeft() > 0 && local != null ? local.level().getGameTime() + payload.ticksLeft() : -1;
        if (localUntil < 0) localThrust = false;
    }

    // ------------------------------------------------------------------ state

    /** Whether a player is a shooting star: on the server for anyone, on a client only for its own player. */
    public static boolean active(Player player) {
        if (player.level().isClientSide) return player.isLocalPlayer() && localUntil > player.level().getGameTime();
        return CrownHelper.data(player).starUntil > CrownHelper.serverTime(player);
    }

    public static boolean active(LivingEntity entity) {
        return entity instanceof Player player && active(player);
    }

    // ------------------------------------------------------------------ the mace

    /**
     * Whether a mace swung by this entity smashes because of a dive: a mace only smashes while its wielder falls, and not
     * while gliding (vanilla), so a shooting star (who glides, and whose fall is kept at nothing) would never smash. Their
     * dive counts as the fall instead ({@code mixin.MaceItemMixin}): a 1.5-block drop, as for a fall. Server only.
     */
    public static boolean diveSmash(LivingEntity entity) {
        return entity instanceof ServerPlayer p && p.isFallFlying() && active(p) && CrownHelper.data(p).starDive > 1.5;
    }

    /** The fall a mace counts for this entity: its dive while it is a shooting star, else its own fall. */
    public static float maceFall(LivingEntity entity, float fall) {
        return entity instanceof ServerPlayer p && p.isFallFlying() && active(p) ? (float) CrownHelper.data(p).starDive : fall;
    }

    /** After a smash the dive starts over (the mace has already stopped the drop, as it stops a fall). */
    public static void smashed(LivingEntity entity) {
        if (entity instanceof ServerPlayer p && active(p)) CrownHelper.data(p).starDive = 0;
    }

    public static int ticks() {
        return HypercrownConfig.SHOOTING_STAR_SECONDS.get() * 20;
    }

    private static void tell(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.hypercrown.shooting_star." + key, args), true);
    }

    // ------------------------------------------------------------------ the move key

    /** The move key: starts the flight, or ends it early. Returns true only when it started (the cooldown starts then). */
    public static boolean use(ServerPlayer p, long cooldownLeft) {
        if (active(p)) {
            end(p, true);
            return false;
        }
        if (cooldownLeft > 0) {
            p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                    Component.translatable(Ability.SHOOTING_STAR.langKey()), CrownHelper.timeLeft(cooldownLeft)), true);
            return false;
        }
        if (CrownHelper.escapeLocked(p, Ability.SHOOTING_STAR)) return false;
        if (p.isPassenger()) {
            tell(p, "riding");
            return false;
        }
        start(p);
        return true;
    }

    public static void start(ServerPlayer p) {
        CrownPlayerData d = CrownHelper.data(p);
        int ticks = ticks();
        d.starUntil = CrownHelper.serverTime(p) + ticks;
        d.starLast = d.starLast2 = p.position();
        d.starStep = null;
        d.starSpeed = d.starSpeedAvg = d.starDive = 0;
        d.starBoomed = d.starThrust = d.starWarned = false;
        if (d.starFloat) {
            p.removeEffect(MobEffects.SLOW_FALLING);
            d.starFloat = false;
        }
        if (p.getAbilities().flying) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
        Vec3 look = p.getLookAngle();
        if (p.onGround()) {
            // Up into the air; it turns into flight as soon as they are off the ground.
            Vec3 flat = new Vec3(look.x, 0, look.z);
            flat = flat.lengthSqr() < 1e-4 ? Vec3.ZERO : flat.normalize();
            p.setDeltaMovement(flat.x * 0.45, 1.15, flat.z * 0.45);
            d.starLaunch = 21;
        } else {
            // Already in the air: straight into flight, off at an elytra's speed where they look.
            if (!p.isFallFlying()) p.startFallFlying();
            p.setDeltaMovement(look.scale(Math.max(p.getDeltaMovement().length(), CRUISE)));
        }
        p.hurtMarked = true;
        visual(p, ticks);
        PacketDistributor.sendToPlayer(p, new ShootingStarPayload(ticks));
        ServerLevel level = p.serverLevel();
        level.playSound(null, p.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.4f, 0.8f);
        level.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1f, 1.6f);
        level.sendParticles(ParticleTypes.FIREWORK, p.getX(), p.getY() + 0.2, p.getZ(), 30, 0.4, 0.1, 0.4, 0.15);
        level.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 0.2, p.getZ(), 16, 0.3, 0.1, 0.3, 0.08);
        tell(p, "started", ticks / 20, Component.keybind("key.sprint"));
    }

    /** The glow everyone sees around the wearer while it lasts, in this world (sent again if they change worlds). */
    private static void visual(ServerPlayer p, int ticks) {
        CrownPlayerData d = CrownHelper.data(p);
        if (d.starVisual > 0) GemVisuals.end(p.serverLevel(), d.starVisual);
        d.starVisual = CrownVisuals.send(p, Ability.SHOOTING_STAR, CrownVisuals.MODE_STAR, p.position(), null, 2f, ticks + 20, (float) p.getId());
        visualDim.put(p.getUUID(), p.level().dimension());
    }

    private static final java.util.Map<java.util.UUID, ResourceKey<Level>> visualDim = new java.util.HashMap<>();

    /** Ends the flight (chosen: the wearer pressed the key). In the air, they float down. */
    public static void end(ServerPlayer p, boolean chosen) {
        CrownPlayerData d = CrownHelper.data(p);
        if (d.starUntil < 0) return;
        d.starUntil = -1;
        d.starThrust = false;
        d.starLaunch = 0;
        d.starDive = 0;
        if (d.starVisual > 0) {
            ResourceKey<Level> dim = visualDim.remove(p.getUUID());
            ServerLevel level = dim == null ? null : p.getServer().getLevel(dim);
            GemVisuals.end(level == null ? p.serverLevel() : level, d.starVisual);
            d.starVisual = 0;
        }
        PacketDistributor.sendToPlayer(p, new ShootingStarPayload(0));
        if (p.isAlive() && !p.onGround() && !p.isInWater()) {
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 1200, 0, false, false, true));
            d.starFloat = true;
        }
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8f, 1.5f);
        if (p.isAlive()) tell(p, chosen ? "ended" : "over");
    }

    // ------------------------------------------------------------------ the flight

    /**
     * One tick of flight for a shooting star that is gliding, in place of an elytra's: called where the game moves the
     * entity (its own client, and the server). Returns false to leave it to the elytra's physics (not a shooting star,
     * in water, or too slow to hold itself up).
     */
    public static boolean fly(LivingEntity entity) {
        if (!(entity instanceof Player player) || !player.isFallFlying() || !active(player) || player.isInWater() || player.isInLava()) return false;
        boolean thrust = player.level().isClientSide ? localThrust : CrownHelper.data(player).starThrust;
        Vec3 look = player.getLookAngle();
        Vec3 motion = player.getDeltaMovement();
        double speed = motion.length();
        Vec3 heading = speed < 1e-3 ? look : motion.scale(1 / speed);
        // It turns toward where its wearer looks, a little more slowly the faster it goes.
        double turn = Mth.clamp(0.5 - speed * 0.05, 0.2, 0.5);
        Vec3 dir = heading.add(look.subtract(heading).scale(turn));
        dir = dir.lengthSqr() < 1e-6 ? look : dir.normalize();
        if (thrust) speed += (TOP - speed) * ACCEL + 0.02;
        else if (speed > CRUISE) speed -= (speed - CRUISE) * COAST;
        speed += Math.max(0, -dir.y) * 0.06;            // diving gathers speed
        if (!thrust) speed -= Math.max(0, dir.y) * 0.04; // climbing without the throttle spends it
        speed = Mth.clamp(speed, 0, TOP);
        if (!thrust && speed < LIFT_MIN) return false;
        Vec3 next = dir.scale(speed);
        player.setDeltaMovement(next);
        player.move(MoverType.SELF, next);
        player.resetFallDistance();
        player.calculateEntityAnimation(false);
        return true;
    }

    // ------------------------------------------------------------------ each tick, on the server

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) tick(player);
    }

    public static void tick(ServerPlayer p) {
        CrownPlayerData d = CrownHelper.data(p);
        if (d.starFloat && (p.onGround() || p.isInWater() || p.isFallFlying())) {
            if (!p.isFallFlying()) p.removeEffect(MobEffects.SLOW_FALLING);
            d.starFloat = false;
        }
        if (d.starUntil < 0) return;
        long now = CrownHelper.serverTime(p);
        if (now >= d.starUntil || !p.isAlive() || !CrownHelper.isHypercrown(p)) {
            end(p, false);
            return;
        }
        if (!d.starWarned && d.starUntil - now <= 200) {
            d.starWarned = true;
            tell(p, "ending", (d.starUntil - now + 19) / 20);
        }
        if (d.starVisual <= 0 || visualDim.get(p.getUUID()) != p.level().dimension()) visual(p, (int) (d.starUntil - now));
        // The glow is drawn on the flier wherever they are, but it is sent to (and kept for) those near where it is said to be.
        else if (now % 5 == 0) GemVisuals.move(d.starVisual, p.position());
        if (d.starLaunch > 0) {
            d.starLaunch--;
            // Near the top of the launch (or as soon as they are in the air, if it was cut short): into flight, off at an
            // elytra's speed where they look, not left hanging at the top.
            if (!p.onGround() && !p.isFallFlying() && !p.isInWater() && (d.starLaunch <= 12 || p.getDeltaMovement().y < 0.2)) {
                p.startFallFlying();
                Vec3 look = p.getLookAngle();
                p.setDeltaMovement(look.scale(CRUISE).add(0, Math.max(0, p.getDeltaMovement().y) * 0.5, 0));
                p.hurtMarked = true;
                d.starLaunch = 0;
            }
        }
        // How fast the wearer is going, from where their client put them over the last two ticks (moves arrive unevenly:
        // two in one tick, none in the next), and a teleport isn't flying.
        Vec3 pos = p.position();
        if (d.starLast == null || d.starLast.distanceToSqr(pos) > 400) d.starLast = d.starLast2 = pos;
        if (d.starLast2 == null) d.starLast2 = d.starLast;
        Vec3 step = pos.subtract(d.starLast2).scale(0.5);
        d.starLast2 = d.starLast;
        d.starLast = pos;
        double speed = step.length();
        // A crash is speed lost against something: into a wall head on, or into the ground on a dive (where they still
        // slide on along it, so the speed lost is what went into the ground, not their speed overall).
        if (d.starStep != null && now >= d.starCrashReady && d.starStep.subtract(step).length() >= CRASH_SPEED * 0.8)
            checkCrash(p, d, d.starStep, now);
        // The sound barrier, judged on a steadier reading still: once going past it, again only after falling well below it.
        d.starSpeedAvg += (speed - d.starSpeedAvg) * 0.3;
        if (d.starSpeedAvg >= BARRIER && !d.starBoomed && p.isFallFlying()) {
            d.starBoomed = true;
            boom(p, step);
        } else if (d.starSpeedAvg < BARRIER * 0.8) {
            d.starBoomed = false;
        }
        d.starSpeed = speed;
        d.starStep = step;
        // The dive a mace counts as a fall: what they have dropped since they last climbed or flew level.
        d.starDive = p.isFallFlying() && step.y < -DIVE_MIN ? d.starDive - step.y : 0;
        if (p.isFallFlying()) p.resetFallDistance();
    }

    /** It slowed hard: if it flew into something, straight enough and fast enough, that is a crash. */
    private static void checkCrash(ServerPlayer p, CrownPlayerData d, Vec3 lastStep, long now) {
        double lastSpeed = lastStep.length();
        if (lastSpeed < 1e-3) return;
        Vec3 dir = lastStep.scale(1 / lastSpeed);
        Vec3 from = p.position().add(0, p.getBbHeight() / 2, 0);
        double reach = p.getBbWidth() / 2 + p.getBbHeight() / 2 + 1.2 + lastSpeed * 0.5;
        BlockHitResult hit = p.level().clip(new ClipContext(from, from.add(dir.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() != HitResult.Type.BLOCK) return;
        Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        double impact = -lastStep.dot(normal);
        if (impact < CRASH_SPEED) return;
        d.starCrashReady = now + 10;
        crash(p, hit.getLocation(), normal, impact);
    }

    /**
     * A crash: a small crater bitten out of the surface where the wearer hit (as deep as it is hard), and a shockwave
     * running out from it. The harder the hit, the bigger both are.
     */
    public static void crash(ServerPlayer p, Vec3 at, Vec3 normal, double impact) {
        ServerLevel level = p.serverLevel();
        double t = Mth.clamp((impact - CRASH_SPEED) / (TOP - CRASH_SPEED), 0, 1);
        double radius = Mth.lerp(t, 1.4, 3.4);
        double power = Math.max(0.25, CrownHelper.power(p));
        // The crater: a shallow bowl into the surface, its rim a little ragged.
        GemTerrain.Session terrain = GemTerrain.begin(level, p);
        Vec3 middle = at.subtract(normal.scale(radius * 0.3));
        List<Float> debris = new ArrayList<>();
        int r = (int) Math.ceil(radius) + 1;
        BlockPos base = BlockPos.containing(middle);
        long seed = level.getRandom().nextLong();
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-r, -r, -r), base.offset(r, r, r))) {
            Vec3 off = Vec3.atCenterOf(pos).subtract(middle);
            double along = off.dot(normal);
            double across = off.subtract(normal.scale(along)).length();
            double reachHere = radius * (0.85 + 0.3 * Mth.frac((pos.asLong() ^ seed) * 0x9E3779B97F4A7C15L / 1e9));
            if (Math.sqrt(across * across + along * along * 2.6) > reachHere) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !terrain.enabled()) continue;
            if (!terrain.remove(pos.immutable(), 50f, false)) continue;
            if (debris.size() < 22 * 4) {
                Vec3 rel = Vec3.atCenterOf(pos).subtract(at);
                debris.add((float) rel.x); debris.add((float) rel.y); debris.add((float) rel.z); debris.add((float) Block.getId(state));
            }
        }
        float[] tail = new float[debris.size()];
        for (int i = 0; i < tail.length; i++) tail[i] = debris.get(i);
        double shock = Mth.lerp(t, 4.0, 8.0);
        CrownVisuals.send(p, Ability.SHOOTING_STAR, CrownVisuals.MODE_STAR_CRASH, at, normal, (float) shock, 32, tail);
        // The shockwave: the Starcaster's front, hurting and throwing what it reaches (never the wearer).
        StarShockwave.start(level, p.getUUID(), p, p.damageSources().indirectMagic(p, p), at.add(normal.scale(0.3)), shock,
                Mth.lerp(t, 6.0, 18.0) * power, Mth.lerp(t, 0.8, 1.8), new HashSet<>(), new GemTargeting.BossBudget(), false, 0, GemVisuals.FLAG_IMPACT);
        for (ServerPlayer near : level.players())
            if (near.position().distanceToSqr(at) <= shock * shock * 6) GemActivationHandler.requestShake(near, (int) (10 + 12 * t), 0.4f + 0.5f * (float) t);
        level.playSound(null, BlockPos.containing(at), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2f + 2f * (float) t, 1.2f);
        level.playSound(null, BlockPos.containing(at), ModRegistries.STAR_IMPACT.get(), SoundSource.PLAYERS, 2f + 3f * (float) t, 1.3f);
        // The wearer is hurt as by an elytra crash, but never worse than one at an elytra's top speed.
        float hurt = (float) (Math.min(impact, CRUISE) * 10 - 3);
        if (hurt > 0) p.hurt(p.damageSources().flyIntoWall(), hurt);
    }

    /** The sound barrier, broken: a boom and a cone of vapour about the wearer. */
    private static void boom(ServerPlayer p, Vec3 step) {
        ServerLevel level = p.serverLevel();
        Vec3 at = p.position().add(0, p.getBbHeight() / 2, 0);
        CrownVisuals.sendImpact(p, Ability.SHOOTING_STAR, CrownVisuals.MODE_STAR_BOOM, at, step.normalize(), 6f, 24, (float) p.getId());
        level.playSound(null, BlockPos.containing(at), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 5f, 1.5f);
        level.playSound(null, BlockPos.containing(at), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 4f, 1.7f);
    }

    // ------------------------------------------------------------------ logging in

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CrownPlayerData d = CrownHelper.data(p);
        if (d.starUntil < 0) return;
        long left = d.starUntil - CrownHelper.serverTime(p);
        if (left <= 0) {
            d.starUntil = -1;
            return;
        }
        d.starVisual = 0;
        d.starLast = d.starLast2 = null;
        PacketDistributor.sendToPlayer(p, new ShootingStarPayload((int) left));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CrownPlayerData d = CrownHelper.data(p);
        if (d.starVisual > 0) {
            GemVisuals.end(p.serverLevel(), d.starVisual);
            d.starVisual = 0;
        }
        visualDim.remove(p.getUUID());
    }
}
