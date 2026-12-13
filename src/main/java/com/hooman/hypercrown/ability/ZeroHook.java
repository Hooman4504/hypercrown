package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.ControlRules;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.network.ZeroHookPayload;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Zero Hook, the Frost Topaz's second move (move key 2 while the crown is switched to it): a hook of ice on a chain of
 * ice, thrown where the wearer looks, {@code tuning.zeroHook.range} (32) blocks at most, {@link CrownTuning#HOOK_SPEED}
 * blocks a tick.
 *
 * <ul>
 * <li><b>A creature</b> it catches takes {@link CrownTuning#HOOK_DAMAGE} (times the crown's power) and is hauled in to
 * {@link CrownTuning#HOOK_STOP} blocks in front of the wearer. A boss, or anything as heavy (a Warden, an Elder Guardian),
 * isn't moved: the wearer is pulled to it instead. The gem rules decide what it can catch; anything else stops it, a miss.</li>
 * <li><b>Terrain</b>: a tap pulls the wearer in, fast, letting go just short of it with the speed they had, so they can
 * fling themselves up over a wall. Holding the key as it catches terrain above them hangs them from the chain instead: they
 * swing on it (moving forward pumps the swing; standing on the ground under a long chain, it reels in until it lifts
 * them) until they let go of the key, with the speed they had, or
 * {@link CrownTuning#HOOK_SWING_TICKS} pass. Under the escape lock, only toward a fight ({@link #towardFight}); no fall
 * damage while the chain holds them. Along flat ground they are pulled flat and slide on as on ice ({@link #slides}).
 * A hold counts only once the key has been down {@link CrownTuning#HOOK_HOLD_TICKS}: a hook that gets there sooner waits.
 * A creature caught in the air waits on the key a moment: pressed again and held, the hook reels it in and it is swung
 * where the wearer looks, thrown out by the swing (too far, and the chain snaps) and slammed by a look down ({@link #reel}).</li>
 * <li><b>The dive and the wave</b>: thrown almost straight down ({@link CrownTuning#WAVE_DOWN_DEGREES}°) at the top of the
 * ground {@link CrownTuning#WAVE_MIN_DROP} or more blocks below them (or off to the side, more than {@link CrownTuning#SLAM_MIN_DROP}
 * below: a slam there runs on ahead, a cone), it dives them all the way down to it, keeping the
 * speed they were already falling with. Sneaking as they throw it, or at any time before they land, they slam: the hook is
 * driven into the ground where they land, and ice spikes burst out of it in rings, {@link CrownTuning#WAVE_RADIUS} blocks
 * ({@link CrownTuning#WAVE_BIG_RADIUS} after a long fall) in {@link CrownTuning#WAVE_TICKS} ticks (longer for a bigger one):
 * {@link CrownTuning#WAVE_DAMAGE} at the middle down to {@link CrownTuning#WAVE_EDGE_DAMAGE} at the edge (times the
 * crown's power), thrown up, and Slowness II. The wave has a cooldown of its own ({@code cooldowns.zero_hook_wave}); a dive that ends in it gives the
 * hook's back. Only from up high: on the ground, a hook at their feet is a miss.</li>
 * </ul>
 *
 * The hook's cooldown ({@code cooldowns.zero_hook}) is spent when it is thrown; a miss (it caught nothing) spends a short
 * one ({@code cooldowns.zero_hook_miss}) instead. One hook at a time. The wearer's own game moves them on the chain
 * ({@link #pull}, {@link #swing}, from {@code mixin.LivingEntityMixin}), told what holds them by {@link ZeroHookPayload};
 * the server keeps the same state and lets go when they get there, let go of the key, or time is up.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class ZeroHook {
    private ZeroHook() {}

    /** What a press of the key did: nothing, or threw the hook (which starts its cooldown). */
    public enum Result { NONE, HOOK }

    private enum Caught { NOTHING, CREATURE, TERRAIN }

    private enum Phase { FLYING, HAULING, CAUGHT_AIR, REELING, PULLED, SWINGING }

    /** Player-side modes, as sent in {@link ZeroHookPayload}: let go, pulled in, swinging, or dived to the ground. */
    public static final int LET_GO = 0, PULL = 1, SWING = 2, DIVE = 3;
    /** Not a hold, for the wearer's ring: a creature caught in the air (press again now; length: the window's ticks), and
     *  the reel's strain (length: 0 to 1, how near the chain is to snapping; -1: the catch or reel is over). */
    public static final int CATCH = 4, STRAIN = 5;

    private static final class Hook {
        final ServerPlayer owner;
        final ServerLevel level;
        final Caught caught;
        final Vec3 point;
        final int target, flight, visual;
        final long thrown;
        /** Where the wearer's feet were when they threw it: how far a dive fell, for the size of the wave's ice. */
        final double fromY;
        /** Where they threw it from: the way a slam from the side came, for its cone. */
        final Vec3 from;
        /** Thrown steeply down at the top of a block: a dive, if it is far enough below. */
        final boolean down;
        /** Caught the top of a block (the ground). */
        final boolean top;
        /** A dive: pulled all the way down to the ground; and whether they have sneaked, for the wave when they land. */
        boolean dive, sneaked;
        /** A dive at the ground from the side (not steeply down): its slam runs out ahead of them, a cone. */
        boolean cone;
        /** A creature caught in the air and reeled: the chain's length now, where it snaps, where it was last tick, and the
         *  speed it was given. */
        double reelLength, reelSnapAt;
        Vec3 reelLast, reelVelocity = Vec3.ZERO;
        /** Where the wearer looked the last few ticks of the reel, newest first: the creature follows an older one the
         *  longer the chain. */
        final java.util.ArrayDeque<Vec3> reelLooks = new java.util.ArrayDeque<>();
        /** Which of the two throws this is (0 or 1): a miss or a slam sets that one's cooldown. */
        int charge;
        /** The chain's strain while it pulls the wearer (see {@link #strain}), and how far from the hook they were last tick. */
        int strain;
        double lastDistance = -1;
        boolean held = true;
        Phase phase = Phase.FLYING;
        long phaseStart;
        Vec3 anchor;
        double length;
        Vec3 last;
        int stuck;

        Hook(ServerPlayer owner, ServerLevel level, Caught caught, Vec3 point, int target, int flight, int visual, long thrown,
             boolean down, boolean top, boolean sneaked) {
            this.fromY = owner.getY();
            this.from = owner.position();
            this.down = down;
            this.top = top;
            this.sneaked = sneaked;
            this.owner = owner;
            this.level = level;
            this.caught = caught;
            this.point = point;
            this.target = target;
            this.flight = flight;
            this.visual = visual;
            this.thrown = thrown;
        }
    }

    private static final class Wave {
        final ServerLevel level;
        final ServerPlayer owner;
        final Vec3 center;
        final long start;
        final double power, radius, centerDamage, edgeDamage;
        final int hookVisual, ticks, slowTicks;
        /** A cone's way (flat, of length 1), or null for rings all round. */
        final Vec3 dir;
        final Set<UUID> hit = new HashSet<>();
        final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();

        Wave(ServerLevel level, ServerPlayer owner, Vec3 center, long start, double power, int hookVisual, double radius,
             double centerDamage, double edgeDamage, int slowTicks, Vec3 dir) {
            this.dir = dir;
            this.radius = radius;
            this.centerDamage = centerDamage;
            this.edgeDamage = edgeDamage;
            this.slowTicks = slowTicks;
            this.ticks = waveTicks(radius);
            this.level = level;
            this.owner = owner;
            this.center = center;
            this.start = start;
            this.power = power;
            this.hookVisual = hookVisual;
        }
    }

    private static final Map<UUID, Hook> HOOKS = new HashMap<>();
    private static final List<Wave> WAVES = new ArrayList<>();

    /** Whether a hook of this player's is out (thrown, or holding something). */
    public static boolean out(Player p) {
        return HOOKS.containsKey(p.getUUID());
    }

    /** What holds this player, on the server: {@link #PULL}, {@link #DIVE}, {@link #SWING} or {@link #LET_GO}. */
    public static int holding(Player p) {
        Hook h = HOOKS.get(p.getUUID());
        if (h == null) return LET_GO;
        return h.phase == Phase.PULLED ? (h.dive ? DIVE : PULL) : h.phase == Phase.SWINGING ? SWING : LET_GO;
    }

    /** Where the chain holding this player is fixed, on the server, or null. */
    public static Vec3 anchor(Player p) {
        Hook h = HOOKS.get(p.getUUID());
        return h == null ? null : h.anchor;
    }

    private static void tell(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.hypercrown.zero_hook." + key, args), true);
    }

    // ------------------------------------------------------------------ the key

    /**
     * The move key: pressed, throws the hook (sneaking, a dive becomes a slam); let go ({@code released}), ends a swing, or makes the
     * hook pull rather than swing if it hasn't caught yet. Cooldowns are checked here; the caller starts them.
     */
    public static Result use(ServerPlayer p, boolean sneaking, boolean released, CrownPlayerData d, long now) {
        Hook out = HOOKS.get(p.getUUID());
        if (released) {
            if (out != null) {
                out.held = false;
                if (out.phase == Phase.SWINGING) finish(p, out);
            }
            return Result.NONE;
        }
        if (out != null) {
            // Pressed again while a creature caught in the air waits on it: the reel.
            if (out.phase == Phase.CAUGHT_AIR) startReel(p, out, now);
            return Result.NONE;
        }
        if (p.isPassenger()) {
            tell(p, "riding");
            return Result.NONE;
        }
        // Two throws, each with its own cooldown: the first one ready is thrown.
        long first = d.remaining(Ability.ZERO_HOOK, now), second = spareLeft(d, now);
        if (first > 0 && second > 0) {
            p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                    Component.translatable(Ability.ZERO_HOOK.langKey()), CrownHelper.timeLeft(Math.min(first, second))), true);
            return Result.NONE;
        }
        int charge = first <= 0 ? 0 : 1;
        SNAPPED.remove(p.getUUID());
        toss(p, sneaking, now);
        Hook h = HOOKS.get(p.getUUID());
        if (h != null) h.charge = charge;
        spend(p, d, charge, now, ActiveAbilities.cooldown(p, Ability.ZERO_HOOK));
        return Result.HOOK;
    }

    /** Ticks until the second throw is ready (the first's is the move's own cooldown). */
    public static long spareLeft(CrownPlayerData d, long now) {
        return d.noCooldowns ? 0 : Math.max(0, d.hookSpareReady - now);
    }

    /** Ticks until a throw is ready: 0 while either is. */
    public static long nextThrow(CrownPlayerData d, long now) {
        return Math.min(d.remaining(Ability.ZERO_HOOK, now), spareLeft(d, now));
    }

    /** A throw's cooldown set to {@code ticks} from now (0: it is back at once): the first is the move's own, the second its own. */
    private static void spend(ServerPlayer p, CrownPlayerData d, int charge, long now, int ticks) {
        if (charge == 0) d.startCooldown(Ability.ZERO_HOOK, now, ticks);
        else d.hookSpareReady = d.noCooldowns ? now : now + ticks;
    }

    /** Too heavy to haul in: the hook pulls the wearer to it instead. */
    static boolean heavy(Entity entity) {
        return GemTargeting.isBoss(entity) || entity.getType() == EntityType.WARDEN || entity.getType() == EntityType.ELDER_GUARDIAN;
    }

    /** Throws the hook: where it will strike is found at once, and it strikes there when its flight is over. */
    private static void toss(ServerPlayer p, boolean sneaking, long now) {
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(HypercrownConfig.ZERO_HOOK_RANGE.get()));
        BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 stop = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(level, p, eye, stop, new AABB(eye, stop).inflate(1),
                e -> e instanceof LivingEntity && e != p && e.isAlive() && !e.isSpectator() && e.isPickable(), 0.3f);
        Caught caught;
        Vec3 point;
        int target = -1;
        if (entity != null) {
            point = entity.getLocation();
            target = entity.getEntity().getId();
            caught = GemTargeting.canAffect(p, entity.getEntity(), false) ? Caught.CREATURE : Caught.NOTHING;
        } else if (block.getType() == HitResult.Type.BLOCK) {
            point = stop;
            caught = Caught.TERRAIN;
        } else {
            point = end;
            caught = Caught.NOTHING;
        }
        int flight = Math.max(1, Mth.ceil(eye.distanceTo(point) / CrownTuning.HOOK_SPEED));
        int visual = CrownVisuals.send(p, Ability.ZERO_HOOK, CrownVisuals.MODE_HOOK, point, null, 1f,
                caught == Caught.NOTHING ? flight * 2 + 2 : 20 * 30, (float) p.getId(), flight, target, caught.ordinal());
        boolean top = caught == Caught.TERRAIN && block.getDirection() == Direction.UP;
        boolean down = top && p.getXRot() >= CrownTuning.WAVE_DOWN_DEGREES;
        HOOKS.put(p.getUUID(), new Hook(p, level, caught, point, target, flight, visual, now, down, top, sneaking));
        level.playSound(null, p.blockPosition(), ModRegistries.HOOK_CHAIN.get(), SoundSource.PLAYERS, 1f, 1.15f);
    }

    // ------------------------------------------------------------------ each tick

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (!HOOKS.isEmpty()) {
            for (Map.Entry<UUID, Hook> entry : new ArrayList<>(HOOKS.entrySet())) {
                Hook h = entry.getValue();
                // The player the hook was thrown by (a relog makes a new one, and this one is removed).
                ServerPlayer p = h.owner;
                if (p.isRemoved() || !p.isAlive() || p.level() != h.level || !CrownHelper.has(p, Ability.ZERO_HOOK)
                        || !CrownHelper.onActiveGem(p, Ability.ZERO_HOOK)) {
                    drop(entry.getKey(), h, p);
                    continue;
                }
                tick(p, h, CrownHelper.serverTime(p));
            }
        }
        if (!WAVES.isEmpty()) WAVES.removeIf(ZeroHook::tickWave);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        HOOKS.clear();
        WAVES.clear();
    }

    private static void tick(ServerPlayer p, Hook h, long now) {
        switch (h.phase) {
            case FLYING -> {
                // Still held where a hold would change what it does (terrain above them), it waits until the
                // hold counts (a tap's key is up by then) before it decides.
                boolean matters = h.caught == Caught.TERRAIN && h.point.y > p.getY() + 1.0;
                boolean waits = h.held && matters && now - h.thrown < CrownTuning.HOOK_HOLD_TICKS;
                if (now - h.thrown >= h.flight && !waits) strike(p, h, now);
            }
            case HAULING -> haul(p, h, now);
            case CAUGHT_AIR -> caughtInAir(p, h, now);
            case REELING -> reel(p, h, now);
            case PULLED, SWINGING -> held(p, h, now);
        }
    }

    /** The hook gets there. */
    private static void strike(ServerPlayer p, Hook h, long now) {
        CrownPlayerData d = CrownHelper.data(p);
        switch (h.caught) {
            case NOTHING -> {
                // Back it comes, empty (the visual brings it back by itself): only the short cooldown.
                spend(p, d, h.charge, now, ActiveAbilities.cooldown(p, Ability.ZERO_HOOK, HypercrownConfig.ZERO_HOOK_MISS_COOLDOWN.get() * 20));
                HOOKS.remove(p.getUUID());
                com.hooman.hypercrown.network.ModNetwork.syncTo(p);
            }
            case CREATURE -> {
                Entity e = h.level.getEntity(h.target);
                if (!(e instanceof LivingEntity target) || !target.isAlive() || target.distanceTo(p) > HypercrownConfig.ZERO_HOOK_RANGE.get() + 6) {
                    finish(p, h);
                    return;
                }
                GemTargeting.hurt(target, p.damageSources().indirectMagic(p, p), CrownTuning.HOOK_DAMAGE * CrownHelper.power(p), p,
                        new GemTargeting.BossBudget());
                h.level.playSound(null, target.blockPosition(), ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS, 0.5f, 1.7f);
                if (heavy(target)) {
                    hold(p, h, Phase.PULLED, middle(target), CrownTuning.HOOK_STOP + target.getBbWidth() / 2, now);
                } else if (airborne(target) && waveReady(p, d, now)) {
                    startCatch(p, h, target, now);
                } else {
                    h.phase = Phase.HAULING;
                    h.phaseStart = now;
                    target.setDeltaMovement(target.getDeltaMovement().add(0, 0.25, 0));
                    target.hurtMarked = true;
                }
            }
            case TERRAIN -> {
                // Under the escape lock, terrain only holds them toward a fight, never away from one.
                long lock = CrownHelper.escapeLockLeft(p);
                if (lock > 0 && !towardFight(p, h.point, h.level.players())) {
                    p.displayClientMessage(Component.translatable("message.hypercrown.zero_hook.locked_away", Shadowstalk.clock(lock))
                            .withStyle(net.minecraft.ChatFormatting.RED), true);
                    spend(p, d, h.charge, now, ActiveAbilities.cooldown(p, Ability.ZERO_HOOK, HypercrownConfig.ZERO_HOOK_MISS_COOLDOWN.get() * 20));
                    com.hooman.hypercrown.network.ModNetwork.syncTo(p);
                    finish(p, h);
                    return;
                }
                h.level.playSound(null, BlockPos.containing(h.point), ModRegistries.ICE_GROW.get(), SoundSource.PLAYERS, 0.45f, 1.8f);
                Vec3 grip = grip(p);
                double drop = p.getY() - h.point.y;
                if (h.held && h.point.y > p.getY() + 1.0) {
                    hold(p, h, Phase.SWINGING, h.point, Math.max(2.5, grip.distanceTo(h.point)), now);
                } else if (h.down && drop >= CrownTuning.WAVE_MIN_DROP) {
                    // Thrown steeply down at the ground well below: dived all the way down to it.
                    h.dive = true;
                    hold(p, h, Phase.PULLED, h.point, 0, now);
                } else if (h.top && drop > CrownTuning.SLAM_MIN_DROP) {
                    // The ground far below, off to the side: pulled all the way down to it too, a slam there running on ahead.
                    h.dive = true;
                    h.cone = true;
                    hold(p, h, Phase.PULLED, h.point, 0, now);
                } else if (grip.distanceTo(h.point) <= CrownTuning.HOOK_STOP + 1.0) {
                    // Already there (the ground at their feet): nowhere to pull them, so only the short cooldown.
                    spend(p, d, h.charge, now, ActiveAbilities.cooldown(p, Ability.ZERO_HOOK, HypercrownConfig.ZERO_HOOK_MISS_COOLDOWN.get() * 20));
                    com.hooman.hypercrown.network.ModNetwork.syncTo(p);
                    finish(p, h);
                } else {
                    hold(p, h, Phase.PULLED, h.point, CrownTuning.HOOK_STOP, now);
                }
            }
        }
    }

    /** The chain takes hold of the wearer: pulled in toward the anchor, or swinging from it. */
    private static void hold(ServerPlayer p, Hook h, Phase phase, Vec3 anchor, double length, long now) {
        h.phase = phase;
        h.phaseStart = now;
        h.anchor = anchor;
        h.length = length;
        h.last = p.position();
        CrownHelper.send(p, new ZeroHookPayload(phase == Phase.SWINGING ? SWING : h.dive ? DIVE : PULL, anchor.x, anchor.y, anchor.z, (float) length));
    }

    /** A caught creature, hauled in to just in front of the wearer. */
    private static void haul(ServerPlayer p, Hook h, long now) {
        Entity e = h.level.getEntity(h.target);
        long elapsed = now - h.phaseStart;
        if (!(e instanceof LivingEntity target) || !target.isAlive()) {
            finish(p, h);
            return;
        }
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() < 1e-4 ? Vec3.ZERO : flat.normalize();
        Vec3 dest = p.position().add(flat.scale(CrownTuning.HOOK_STOP + target.getBbWidth() / 2)).add(0, 0.1, 0);
        Vec3 to = dest.subtract(target.position());
        double dist = to.length();
        if (dist < 0.8 || elapsed >= CrownTuning.HOOK_PULL_TICKS) {
            target.setDeltaMovement(target.getDeltaMovement().scale(0.2));
            target.hurtMarked = true;
            finish(p, h);
            return;
        }
        double speed = Mth.clamp(dist / Math.max(1, CrownTuning.HOOK_PULL_TICKS - elapsed) * 1.4, 0.5, 2.5);
        target.setDeltaMovement(to.scale(speed / dist).add(0, 0.08, 0));
        target.hurtMarked = true;
        target.resetFallDistance();
        if (target instanceof Mob mob) mob.getNavigation().stop();
    }

    /** The wearer, held by the chain: let go when they get there, let go of the key, or time is up. */
    private static void held(ServerPlayer p, Hook h, long now) {
        p.resetFallDistance();
        long elapsed = now - h.phaseStart;
        if (h.phase == Phase.PULLED && (!h.dive || !p.onGround()) && strain(h, grip(p).distanceTo(h.anchor), elapsed)) {
            snap(p, h);
            return;
        }
        if (h.phase == Phase.PULLED && h.dive) {
            if (p.isShiftKeyDown()) h.sneaked = true;
            boolean landed = p.onGround() && p.getY() <= h.anchor.y + 0.6;
            h.stuck = p.position().distanceToSqr(h.last) < 0.0025 && elapsed > 3 ? h.stuck + 1 : 0;
            h.last = p.position();
            if (p.isInWater() || elapsed >= CrownTuning.HOOK_SELF_TICKS) finish(p, h);
            else if (landed || (p.onGround() && h.stuck > 2)) land(p, h, now);
        } else if (h.phase == Phase.PULLED) {
            boolean there = grip(p).distanceTo(h.anchor) <= h.length + 1.0;
            h.stuck = p.position().distanceToSqr(h.last) < 0.0025 && elapsed > 6 ? h.stuck + 1 : 0;
            h.last = p.position();
            if (there || h.stuck > 10 || elapsed >= CrownTuning.HOOK_SELF_TICKS || p.isInWater()) finish(p, h);
        } else if (!h.held || elapsed >= CrownTuning.HOOK_SWING_TICKS || p.isInWater()) {
            finish(p, h);
        }
    }

    /**
     * A dive reaches the ground. Sneaking (as they threw it, or since), they slam: the wave bursts out where they land, on
     * its own cooldown, and the hook's is given back; otherwise, or with the wave cooling down, the hook simply comes away.
     */
    private static void land(ServerPlayer p, Hook h, long now) {
        p.resetFallDistance();
        CrownPlayerData d = CrownHelper.data(p);
        long left = d.noCooldowns ? 0 : d.hookWaveReady - now;
        double drop = h.fromY - p.getY();
        if (h.sneaked && drop <= CrownTuning.SLAM_MIN_DROP) {
            // Too low a fall to slam: the hook simply comes away.
            tell(p, "too_low", (int) CrownTuning.SLAM_MIN_DROP);
            finish(p, h);
            return;
        }
        if (!h.sneaked || left > 0) {
            if (h.sneaked) p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                    Component.translatable("ability.hypercrown.zero_hook_wave"), CrownHelper.timeLeft(left)), true);
            finish(p, h);
            return;
        }
        HOOKS.remove(p.getUUID());
        CrownHelper.send(p, new ZeroHookPayload(LET_GO, 0, 0, 0, 0));
        d.hookWaveReady = d.noCooldowns ? now : now + ActiveAbilities.cooldown(p, Ability.ZERO_HOOK, HypercrownConfig.ZERO_HOOK_WAVE_COOLDOWN.get() * 20);
        spend(p, d, h.charge, now, 0);
        com.hooman.hypercrown.network.ModNetwork.syncTo(p);
        if (h.cone) cone(p, p.position(), h.visual, drop, coneWay(h.from, p.position(), p.getLookAngle()));
        else wave(p, p.position(), h.visual, drop);
        h.level.playSound(null, p.blockPosition(), ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS, 1.4f, 0.6f);
    }

    /** The way a slam from the side runs on: from where they threw the hook to where they landed, flat (else the way they look). */
    static Vec3 coneWay(Vec3 from, Vec3 landed, Vec3 look) {
        Vec3 way = new Vec3(landed.x - from.x, 0, landed.z - from.z);
        if (way.lengthSqr() < 0.25) way = new Vec3(look.x, 0, look.z);
        return way.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : way.normalize();
    }

    /** Whether the slam's cooldown is over (and if not, says so). */
    private static boolean waveReady(ServerPlayer p, CrownPlayerData d, long now) {
        long left = d.noCooldowns ? 0 : d.hookWaveReady - now;
        if (left <= 0) return true;
        p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                Component.translatable("ability.hypercrown.zero_hook_wave"), CrownHelper.timeLeft(left)), true);
        return false;
    }

    /**
     * Under the escape lock, whether a hook at {@code point} takes the wearer toward a fight: a player they could hurt within
     * {@link CrownTuning#LOCK_PLAYER_RANGE} of them, with the spot within {@link CrownTuning#LOCK_HOOK_RANGE} of that player.
     */
    static boolean towardFight(ServerPlayer p, Vec3 point, List<? extends Player> players) {
        for (Player other : players) {
            if (other == p || other.getUUID().equals(p.getUUID()) || other.level() != p.level()) continue;
            if (other.distanceTo(p) > CrownTuning.LOCK_PLAYER_RANGE || !GemTargeting.canAffect(p, other, false)) continue;
            if (middle(other).distanceTo(point) <= CrownTuning.LOCK_HOOK_RANGE) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ swinging a creature down

    /** Up in the air: off the ground, and {@link CrownTuning#FLING_AIR} or more above what is under it. */
    static boolean airborne(LivingEntity e) {
        if (e.onGround() || e.isInWater() || e.isPassenger()) return false;
        Vec3 from = e.position();
        BlockHitResult under = e.level().clip(new ClipContext(from, from.add(0, -64, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, e));
        return under.getType() == HitResult.Type.MISS || from.y - under.getLocation().y >= CrownTuning.FLING_AIR;
    }

    /**
     * A creature caught in the air: the chain holds it taut (it can't get further away, but moves as it was) for
     * {@link CrownTuning#CATCH_TICKS}, while the wearer's ring blinks. Pressed again in that time, the reel begins; not, or
     * once it is on the ground, it is hauled in as any catch is.
     */
    private static void startCatch(ServerPlayer p, Hook h, LivingEntity target, long now) {
        h.phase = Phase.CAUGHT_AIR;
        h.phaseStart = now;
        h.reelLength = Math.max(2.5, middle(target).distanceTo(grip(p)));
        CrownHelper.send(p, new ZeroHookPayload(CATCH, 0, 0, 0, CrownTuning.CATCH_TICKS));
        h.level.playSound(null, target.blockPosition(), ModRegistries.HOOK_CHAIN.get(), SoundSource.PLAYERS, 1f, 1.4f);
    }

    /** One tick of the catch's window. */
    private static void caughtInAir(ServerPlayer p, Hook h, long now) {
        Entity e = h.level.getEntity(h.target);
        if (!(e instanceof LivingEntity target) || !target.isAlive()) {
            finish(p, h);
            return;
        }
        if (now - h.phaseStart >= CrownTuning.CATCH_TICKS || target.onGround() || target.isInWater()) {
            // Not taken up in time (or down already): hauled in.
            endCatch(p);
            h.phase = Phase.HAULING;
            h.phaseStart = now;
            return;
        }
        // Taut: whatever would take it further than the chain is long is taken off.
        Vec3 off = middle(target).subtract(grip(p));
        double dist = off.length();
        if (dist > h.reelLength && dist > 1e-3) {
            Vec3 n = off.scale(1 / dist), v = target.getDeltaMovement();
            double outward = v.dot(n);
            if (outward > 0) v = v.subtract(n.scale(outward));
            target.setDeltaMovement(v.subtract(n.scale(Math.min(0.5, dist - h.reelLength))));
            target.hurtMarked = true;
        }
    }

    /** The key pressed again in the catch's window: the hook freezes, then reels in, the creature swung where they look. */
    private static void startReel(ServerPlayer p, Hook h, long now) {
        Entity e = h.level.getEntity(h.target);
        if (!(e instanceof LivingEntity target)) return;
        h.phase = Phase.REELING;
        h.phaseStart = now;
        h.held = true;
        h.reelLength = Math.max(2.5, middle(target).distanceTo(grip(p)));
        h.reelSnapAt = Math.min(h.reelLength + CrownTuning.REEL_SNAP_EXTRA, HypercrownConfig.ZERO_HOOK_RANGE.get());
        h.reelLast = middle(target);
        h.reelVelocity = Vec3.ZERO;
        h.reelLooks.clear();
        h.reelLooks.addFirst(p.getLookAngle());
        CrownHelper.send(p, new ZeroHookPayload(STRAIN, 0, 0, 0, 0));
        h.level.playSound(null, target.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1f, 0.7f);
    }

    /**
     * One tick of the reel. The chain's far end is wanted where the wearer looks, as far out as the chain is long; the
     * creature is drawn toward it and lags behind as they look around (its own speed kept, a pull toward that point added),
     * the more the further out: the point follows where they looked {@link #lag} ticks ago, as a whip's end follows the hand.
     * Its speed across the chain throws it outward ({@link CrownTuning#REEL_OUT}: the chain lengthens with that speed squared
     * over its length), while the reel draws it in: nothing for {@link CrownTuning#REEL_FREEZE_TICKS}, then from
     * {@link CrownTuning#REEL_START} up to {@link CrownTuning#REEL_MAX} a tick over {@link CrownTuning#REEL_RAMP_TICKS}.
     * Thrown out past {@code reelSnapAt}, the chain snaps; driven into the ground fast enough, it slams; reeled all the way
     * in, or after {@link CrownTuning#REEL_TICKS}, or let go of, it lets go, the creature keeping the speed it had.
     */
    private static void reel(ServerPlayer p, Hook h, long now) {
        Entity e = h.level.getEntity(h.target);
        long elapsed = now - h.phaseStart;
        if (!(e instanceof LivingEntity target) || !target.isAlive() || target.isInWater() || !h.held || elapsed >= CrownTuning.REEL_TICKS) {
            finish(p, h);
            return;
        }
        Vec3 pivot = grip(p), at = middle(target);
        Vec3 moved = at.subtract(h.reelLast);
        h.reelLast = at;
        // Into the ground fast enough (from last tick's speed down, or this one's): the slam.
        boolean down = target.onGround() || target.verticalCollisionBelow;
        if (elapsed > 1 && down && Math.max(-moved.y, -h.reelVelocity.y) >= CrownTuning.REEL_SLAM_SPEED) {
            slamDown(p, h, target, at.distanceTo(pivot), now);
            return;
        }
        Vec3 off = at.subtract(pivot);
        double dist = Math.max(1e-3, off.length());
        Vec3 n = off.scale(1 / dist);
        Vec3 across = moved.subtract(n.scale(moved.dot(n)));
        double reel = elapsed < CrownTuning.REEL_FREEZE_TICKS ? 0
                : Mth.lerp(Mth.clamp((elapsed - CrownTuning.REEL_FREEZE_TICKS) / (double) CrownTuning.REEL_RAMP_TICKS, 0, 1),
                CrownTuning.REEL_START, CrownTuning.REEL_MAX);
        h.reelLength += reelOut(across.length(), dist) - reel;
        CrownHelper.send(p, new ZeroHookPayload(STRAIN, 0, 0, 0, (float) strain(h)));
        if (h.reelLength > h.reelSnapAt) {
            // Swung out too far: the chain snaps, and it flies on with the speed it had.
            target.setDeltaMovement(moved);
            target.hurtMarked = true;
            snap(p, h);
            return;
        }
        if (h.reelLength <= CrownTuning.HOOK_STOP + target.getBbWidth() / 2) {
            // Reeled all the way in: it stops in front of them, as a haul does.
            target.setDeltaMovement(moved.scale(0.2));
            target.hurtMarked = true;
            finish(p, h);
            return;
        }
        Vec3 want = pivot.add(lookBack(h, p.getLookAngle()).scale(h.reelLength));
        Vec3 v = moved.scale(CrownTuning.REEL_KEEP).add(want.subtract(at).scale(CrownTuning.REEL_PULL)).add(0, -0.03, 0);
        if (v.length() > CrownTuning.REEL_TOP_SPEED) v = v.normalize().scale(CrownTuning.REEL_TOP_SPEED);
        // The chain: never further out than it is long.
        Vec3 next = at.add(v).subtract(pivot);
        if (next.length() > h.reelLength) v = pivot.add(next.normalize().scale(h.reelLength)).subtract(at);
        h.reelVelocity = v;
        target.setDeltaMovement(v);
        target.hurtMarked = true;
        target.resetFallDistance(); // its fall is the slam's
        if (target instanceof Mob mob) mob.getNavigation().stop();
    }

    /**
     * Where the wearer looked as far back as the chain's swing takes to reach the creature ({@link CrownTuning#REEL_LAG_PER_BLOCK}
     * ticks a block of chain): this tick's look kept, and an older one given back, between two ticks as it falls.
     */
    private static Vec3 lookBack(Hook h, Vec3 look) {
        h.reelLooks.addFirst(look);
        while (h.reelLooks.size() > CrownTuning.REEL_LOOKS) h.reelLooks.removeLast();
        double back = Math.min(lag(h.reelLength), h.reelLooks.size() - 1);
        int i = (int) Math.floor(back);
        Vec3 newer = null, older = null;
        int k = 0;
        for (Vec3 v : h.reelLooks) {
            if (k == i) newer = v;
            if (k == i + 1) { older = v; break; }
            k++;
        }
        if (newer == null) return look;
        return older == null ? newer : newer.lerp(older, back - i).normalize();
    }

    /** How many ticks behind the wearer's look a creature {@code length} blocks out on the reel's chain is. */
    public static double lag(double length) {
        return length * CrownTuning.REEL_LAG_PER_BLOCK;
    }

    /** How much the chain lengthens in a tick for a creature going {@code across} blocks a tick across it, {@code length} out. */
    public static double reelOut(double across, double length) {
        return CrownTuning.REEL_OUT * across * across / Math.max(2, length);
    }

    /** How near the reel's chain is to snapping, 0 (as long as it was caught at, or less) to 1. */
    private static double strain(Hook h) {
        return Mth.clamp((h.reelLength - (h.reelSnapAt - CrownTuning.REEL_SNAP_EXTRA)) / CrownTuning.REEL_SNAP_EXTRA, 0, 1);
    }

    /** The catch's window or the reel is over, on the wearer's game: the ring fades. */
    private static void endCatch(ServerPlayer p) {
        CrownHelper.send(p, new ZeroHookPayload(STRAIN, 0, 0, 0, -1));
    }

    /**
     * A reeled creature driven into the ground: a burst of ice there, the harder the further out it was
     * ({@link #flingDamage}), on the slam's cooldown.
     */
    private static void slamDown(ServerPlayer p, Hook h, LivingEntity target, double out, long now) {
        CrownPlayerData d = CrownHelper.data(p);
        HOOKS.remove(p.getUUID());
        endCatch(p);
        target.resetFallDistance();
        d.hookWaveReady = d.noCooldowns ? now : now + ActiveAbilities.cooldown(p, Ability.ZERO_HOOK, HypercrownConfig.ZERO_HOOK_WAVE_COOLDOWN.get() * 20);
        com.hooman.hypercrown.network.ModNetwork.syncTo(p);
        burst(p, Ability.ZERO_HOOK, target.position(), h.visual, CrownTuning.FLING_RADIUS, flingDamage(out), CrownTuning.FLING_EDGE_DAMAGE,
                CrownTuning.WAVE_SLOW_TICKS, 0.15f, null);
        h.level.playSound(null, target.blockPosition(), ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS, 1.3f, 0.7f);
        h.level.playSound(null, target.blockPosition(), SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 1f, 0.9f);
    }

    /** A reeled creature's burst at its middle (before the crown's power), slammed down {@code out} blocks from the wearer. */
    public static double flingDamage(double out) {
        return Math.min(CrownTuning.FLING_MAX, CrownTuning.FLING_DAMAGE + CrownTuning.FLING_PER_BLOCK * Math.max(0, out - CrownTuning.FLING_NEAR));
    }

    /** Whether a creature the wearer caught in the air is waiting on the key (on the server). */
    public static boolean catching(Player p) {
        Hook h = HOOKS.get(p.getUUID());
        return h != null && h.phase == Phase.CAUGHT_AIR;
    }

    /** Whether the wearer is reeling a creature in (on the server), and how long its chain is. */
    public static boolean reeling(Player p) {
        Hook h = HOOKS.get(p.getUUID());
        return h != null && h.phase == Phase.REELING;
    }

    public static double reelLength(Player p) {
        Hook h = HOOKS.get(p.getUUID());
        return h == null ? 0 : h.reelLength;
    }

    /**
     * One tick of the chain's strain as it pulls the wearer: a tick in which they come less than
     * {@link CrownTuning#HOOK_STRAIN_PROGRESS} blocks nearer the hook (caught on a block, held by an edge) adds one, a
     * better tick takes two off; true once it reaches {@link CrownTuning#HOOK_SNAP_STRAIN}, when the chain snaps. Not in the
     * first few ticks, while the pull gets going.
     */
    private static boolean strain(Hook h, double distance, long elapsed) {
        double progress = h.lastDistance < 0 ? CrownTuning.HOOK_STRAIN_PROGRESS : h.lastDistance - distance;
        h.lastDistance = distance;
        if (elapsed <= CrownTuning.HOOK_STRAIN_AFTER) return false;
        h.strain = progress < CrownTuning.HOOK_STRAIN_PROGRESS ? h.strain + 1 : Math.max(0, h.strain - 2);
        return h.strain >= CrownTuning.HOOK_SNAP_STRAIN;
    }

    /** Players whose last hook snapped (for tests). */
    private static final java.util.Set<UUID> SNAPPED = new java.util.HashSet<>();

    static boolean snapped(ServerPlayer p) {
        return SNAPPED.contains(p.getUUID());
    }

    /** Pulled against something that won't give: the chain snaps, its links breaking apart, and lets them go. */
    private static void snap(ServerPlayer p, Hook h) {
        SNAPPED.add(p.getUUID());
        finish(p, h);
        h.level.playSound(null, p.blockPosition(), ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS, 1.0f, 1.6f);
        h.level.playSound(null, p.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.8f, 1.2f);
    }

    /** The hook comes away: its chain goes back to the wearer's hand, breaking up as it goes. */
    private static void finish(ServerPlayer p, Hook h) {
        HOOKS.remove(p.getUUID());
        if (h.phase == Phase.CAUGHT_AIR || h.phase == Phase.REELING) endCatch(p);
        Vec3 head = h.anchor != null ? h.anchor : h.point;
        if (h.target >= 0 && h.level.getEntity(h.target) instanceof LivingEntity target) head = middle(target);
        GemVisuals.end(h.level, h.visual);
        CrownVisuals.send(p, Ability.ZERO_HOOK, CrownVisuals.MODE_HOOK_BACK, head, null, 1f, 8, (float) p.getId());
        if (h.phase == Phase.PULLED || h.phase == Phase.SWINGING) CrownHelper.send(p, new ZeroHookPayload(LET_GO, 0, 0, 0, 0));
        h.level.playSound(null, p.blockPosition(), ModRegistries.HOOK_CHAIN.get(), SoundSource.PLAYERS, 0.7f, 1.5f);
    }

    /** The wearer has gone (logged out, died, changed worlds, lost the move): the hook is simply gone. */
    private static void drop(UUID owner, Hook h, ServerPlayer p) {
        HOOKS.remove(owner, h);
        GemVisuals.end(h.level, h.visual);
        if (!p.isRemoved() && (h.phase == Phase.CAUGHT_AIR || h.phase == Phase.REELING)) endCatch(p);
        if (!p.isRemoved() && (h.phase == Phase.PULLED || h.phase == Phase.SWINGING)) CrownHelper.send(p, new ZeroHookPayload(LET_GO, 0, 0, 0, 0));
    }

    // ------------------------------------------------------------------ the wave

    /**
     * The wave bursts out from where the hook is driven into the ground (its visual, held there until the wave has begun).
     * The further the dive fell, the bigger its ice grows toward the edge ({@link CrownTuning#WAVE_BIG_DROP}: the biggest).
     */
    private static void wave(ServerPlayer p, Vec3 center, int hook, double drop) {
        ServerLevel level = p.serverLevel();
        burst(p, Ability.ZERO_HOOK, center, hook, waveRadius(drop), CrownTuning.WAVE_DAMAGE, CrownTuning.WAVE_EDGE_DAMAGE,
                CrownTuning.WAVE_SLOW_TICKS, waveBig(drop), null);
        level.playSound(null, p.blockPosition(), ModRegistries.HOOK_CHAIN.get(), SoundSource.PLAYERS, 1f, 0.9f);
    }

    /**
     * A slam from the side: the wave runs on ahead of them, the way they came down, a cone {@link CrownTuning#CONE_DEGREES}
     * wide reaching {@link CrownTuning#CONE_REACH} times as far as the ring's would.
     */
    private static void cone(ServerPlayer p, Vec3 center, int hook, double drop, Vec3 way) {
        burst(p, Ability.ZERO_HOOK, center, hook, coneRadius(drop), CrownTuning.WAVE_DAMAGE, CrownTuning.WAVE_EDGE_DAMAGE,
                CrownTuning.WAVE_SLOW_TICKS, waveBig(drop), way);
        p.serverLevel().playSound(null, p.blockPosition(), ModRegistries.HOOK_CHAIN.get(), SoundSource.PLAYERS, 1f, 0.8f);
    }

    /** How far a slam from the side's cone reaches after a fall of {@code drop} blocks. */
    public static double coneRadius(double drop) {
        return waveRadius(drop) * CrownTuning.CONE_REACH;
    }

    /** How big a slam's ice grows toward the edge after a fall of {@code drop} blocks, 0 to 1. */
    private static float waveBig(double drop) {
        return (float) Mth.clamp((drop - CrownTuning.SLAM_MIN_DROP) / (CrownTuning.WAVE_BIG_DROP - CrownTuning.SLAM_MIN_DROP), 0, 1);
    }

    /** Whether something {@code off} from a cone's middle is inside it (anything right at the middle is). */
    public static boolean inCone(Vec3 off, Vec3 way) {
        double flat = Math.sqrt(off.x * off.x + off.z * off.z);
        if (flat < 0.9) return true;
        return (off.x * way.x + off.z * way.z) / flat >= Math.cos(Math.toRadians(CrownTuning.CONE_DEGREES / 2));
    }

    /**
     * A wave of ice spikes bursting out of the ground from {@code center}, out to {@code radius} at the wave's pace: what
     * the front reaches takes {@code centerDamage} at the middle down to {@code edgeDamage} at the edge (times the crown's
     * power), is thrown up and slowed for {@code slowTicks}. Zero Hook's slam, and Glaciate's hammer. {@code hook}: a hook
     * visual held in the ground at the middle, ended as the wave begins (or -1); {@code big}: how big its ice grows.
     */
    public static void burst(ServerPlayer p, Ability ability, Vec3 center, int hook, double radius, double centerDamage,
                             double edgeDamage, int slowTicks, float big) {
        burst(p, ability, center, hook, radius, centerDamage, edgeDamage, slowTicks, big, null);
    }

    /** {@link #burst}, all round ({@code way} null) or a cone running out that way (flat, of length 1). */
    public static void burst(ServerPlayer p, Ability ability, Vec3 center, int hook, double radius, double centerDamage,
                             double edgeDamage, int slowTicks, float big, Vec3 way) {
        ServerLevel level = p.serverLevel();
        CrownVisuals.send(p, ability, CrownVisuals.MODE_HOOK_WAVE, center, way, (float) radius, 90, big);
        WAVES.add(new Wave(level, p, center, level.getGameTime(), CrownHelper.power(p), hook, radius, centerDamage, edgeDamage, slowTicks, way));
        level.playSound(null, BlockPos.containing(center), ModRegistries.ICE_GROW.get(), SoundSource.PLAYERS, (float) (1 + radius / 8), 0.9f);
    }

    /** How far the wave reaches after a dive of {@code drop} blocks. */
    public static double waveRadius(double drop) {
        return Mth.lerp(waveBig(drop), CrownTuning.WAVE_RADIUS, CrownTuning.WAVE_BIG_RADIUS);
    }

    /** How long a wave of this reach takes to run out: always as fast as the smallest. */
    public static int waveTicks(double radius) {
        return (int) Math.round(CrownTuning.WAVE_TICKS * radius / CrownTuning.WAVE_RADIUS);
    }

    /** The wave's damage (before the crown's power) to something {@code distance} blocks out of {@code radius}. */
    public static double waveDamage(double distance, double radius) {
        return Mth.lerp(Mth.clamp(distance / radius, 0, 1), CrownTuning.WAVE_DAMAGE, CrownTuning.WAVE_EDGE_DAMAGE);
    }

    /** One tick of a wave; true once it is over. */
    private static boolean tickWave(Wave w) {
        long elapsed = w.level.getGameTime() - w.start;
        if (elapsed == 8 && w.hookVisual >= 0) {
            GemVisuals.end(w.level, w.hookVisual);
            ServerPlayer owner = w.owner;
            if (!owner.isRemoved() && owner.level() == w.level)
                CrownVisuals.send(owner, Ability.ZERO_HOOK, CrownVisuals.MODE_HOOK_BACK, w.center, null, 1f, 8, (float) owner.getId());
        }
        if (elapsed == w.ticks + 14)
            w.level.playSound(null, BlockPos.containing(w.center), ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS, 1.6f, 0.9f);
        if (elapsed >= w.ticks + 15) return true;
        if (elapsed >= w.ticks) return false;
        double r = w.radius * Math.min(1, (elapsed + 1.0) / w.ticks);
        ServerPlayer owner = w.owner;
        var source = owner.damageSources().indirectMagic(owner, owner);
        for (LivingEntity e : w.level.getEntitiesOfClass(LivingEntity.class, new AABB(w.center, w.center).inflate(r, 3, r))) {
            Vec3 off = e.position().subtract(w.center);
            if (off.x * off.x + off.z * off.z > r * r || Math.abs(off.y) > 3 || w.hit.contains(e.getUUID())) continue;
            if (w.dir != null && !inCone(off, w.dir)) continue;
            if (!GemTargeting.canAffect(owner, e, false)) continue;
            w.hit.add(e.getUUID());
            double outward = Mth.clamp(Math.sqrt(off.x * off.x + off.z * off.z) / w.radius, 0, 1);
            GemTargeting.hurt(e, source, Mth.lerp(outward, w.centerDamage, w.edgeDamage) * w.power, owner, w.budget);
            if (!heavy(e) && w.dir != null) {
                // A cone's ice throws what it hits on along its way, not up.
                Vec3 v = e.getDeltaMovement();
                e.setDeltaMovement(v.x * 0.3 + w.dir.x * CrownTuning.CONE_PUSH, CrownTuning.CONE_LIFT, v.z * 0.3 + w.dir.z * CrownTuning.CONE_PUSH);
                e.hurtMarked = true;
            } else if (!heavy(e)) {
                Vec3 out = new Vec3(off.x, 0, off.z);
                out = out.lengthSqr() < 1e-4 ? Vec3.ZERO : out.normalize().scale(0.3);
                e.setDeltaMovement(e.getDeltaMovement().x * 0.3 + out.x, CrownTuning.WAVE_LIFT, e.getDeltaMovement().z * 0.3 + out.z);
                e.hurtMarked = true;
            }
            ControlRules.slow(e, CrownTuning.WAVE_SLOW_AMPLIFIER, w.slowTicks);
        }
        return false;
    }

    // ------------------------------------------------------------------ moving the wearer (where the game moves them)

    /** Where the chain holds the wearer: about their chest. */
    public static Vec3 grip(Entity e) {
        return e.position().add(0, e.getBbHeight() * 0.6, 0);
    }

    private static Vec3 middle(Entity e) {
        return e.position().add(0, e.getBbHeight() * 0.55, 0);
    }

    /** This game's own player's hold, from {@link ZeroHookPayload} (client only). */
    public static volatile int localMode = LET_GO;
    public static volatile Vec3 localAnchor;
    public static volatile double localLength;
    private static double localSpeed, localDistance = -1;
    private static int localStuck, localStrain, localTicks;
    /** This pull along flat ground (-1: not yet looked at), and the ice slide after it: ticks left, and the speed it had. */
    private static int localSlide = -1, localSlideTicks;
    private static Vec3 localSlideSpeed;

    public static void receive(ZeroHookPayload payload, long time) {
        if (payload.mode() == CATCH) {
            // A creature caught in the air: the ring blinks while the key can take it up.
            localCatchAt = time;
            localCatchTicks = Math.round(payload.length());
            localReelAt = -1;
            localReelEndedAt = -1;
            localPressedAt = -1;
            return;
        }
        if (payload.mode() == STRAIN) {
            if (payload.length() < 0) {
                if (localReelAt >= 0 && localReelEndedAt < 0) localReelEndedAt = time;
                localCatchAt = -1;
            } else {
                if (localReelAt < 0) localReelAt = time;
                localReelStrain = payload.length();
            }
            return;
        }
        localAnchor = new Vec3(payload.x(), payload.y(), payload.z());
        localLength = payload.length();
        localSpeed = 0;
        localStuck = 0;
        localStrain = 0;
        localTicks = 0;
        localDistance = -1;
        // Let go by the server mid-pull along flat ground (it counts them there a little sooner): they slide on all the same.
        if (payload.mode() == LET_GO && localMode == PULL && localSlide == 1) localSlideTicks = CrownTuning.SLIDE_TICKS;
        localSlide = -1;
        if (payload.mode() != LET_GO) localSlideTicks = 0;
        localMode = payload.mode();
    }

    /**
     * Whether a pull from {@code feetToHook} (from their feet to the hook) is along flat ground: standing on the ground, the
     * hook at most {@link CrownTuning#SLIDE_LEVEL} up or down and {@link CrownTuning#SLIDE_MIN_DISTANCE} or more away.
     */
    public static boolean slides(boolean onGround, Vec3 feetToHook) {
        double flat = Math.sqrt(feetToHook.x * feetToHook.x + feetToHook.z * feetToHook.z);
        return onGround && Math.abs(feetToHook.y) <= CrownTuning.SLIDE_LEVEL && flat >= CrownTuning.SLIDE_MIN_DISTANCE;
    }

    /** Whether this game's own player is sliding on after a pull along flat ground (client only). */
    public static boolean sliding() {
        return localSlideTicks > 0;
    }

    /** When this game's player pressed the hook's key (its game time; -1 while it is up), for the hold's mark (client only). */
    public static volatile long localPressedAt = -1, localReleasedAt = -1;

    /** A creature caught in the air (its window opened at, for how long), and the reel taken up (when, when it ended, and how
     *  near its chain is to snapping, 0 to 1), for the ring (client only). */
    public static volatile long localCatchAt = -1, localReelAt = -1, localReelEndedAt = -1;
    public static volatile int localCatchTicks;
    public static volatile float localReelStrain;

    /** Whether the key, pressed now, would take up a creature caught in the air (a tick or two over, for the way back). */
    public static boolean catchOpen(long time) {
        return localCatchAt >= 0 && localReelAt < 0 && time - localCatchAt <= localCatchTicks + 2;
    }

    /** The key pressed in the catch's window: the ring fills over the hook's freeze. */
    public static void reelPressedLocally(long time) {
        localReelAt = time;
        localReelEndedAt = -1;
        localReelStrain = 0;
        localCatchAt = -1;
        localPressedAt = -1;
    }

    /** The hook's key pressed on this side (with a throw ready): its hold's mark starts filling. */
    public static void pressedLocally(long time) {
        localPressedAt = time;
        localReleasedAt = -1;
    }

    /** The key was let go on this side: a swing ends at once, without waiting to hear back. */
    public static void letGoLocally(long time) {
        if (localMode == SWING) localMode = LET_GO;
        if (localPressedAt >= 0 && localReleasedAt < 0) localReleasedAt = time;
        if (localReelAt >= 0 && localReelEndedAt < 0) localReelEndedAt = time;
    }

    private static boolean local(LivingEntity e) {
        return e instanceof Player p && p.level().isClientSide && p.isLocalPlayer() && localAnchor != null;
    }

    /**
     * One tick of being pulled in, in place of the normal movement (true), on the wearer's own game. It starts from the speed
     * they already had toward the anchor (falling, say), never slower, and what they had across it fades out rather than
     * stopping at once. Lets go just short of the anchor, with the speed they had and a little lift to clear an edge; a dive
     * goes all the way down, letting go as they land.
     */
    public static boolean pull(LivingEntity e) {
        if (localSlideTicks > 0 && local(e)) localSlideSpeed = e.getDeltaMovement();
        if (localMode == SWING && local(e) && !e.onGround() && !e.isInWater()) return swingInAir(e);
        if ((localMode != PULL && localMode != DIVE) || !local(e)) return false;
        boolean dive = localMode == DIVE;
        if (!dive && localSlide < 0) localSlide = slides(e.onGround(), localAnchor.subtract(e.position())) ? 1 : 0;
        boolean slide = !dive && localSlide == 1;
        // Along flat ground, pulled flat (from their feet, never down into the ground), and only how far across counts.
        Vec3 to = slide ? localAnchor.subtract(e.position()) : localAnchor.subtract(grip(e));
        if (slide) to = new Vec3(to.x, Math.max(0, to.y), to.z);
        double dist = slide ? Math.sqrt(to.x * to.x + to.z * to.z) : to.length();
        if (!dive && dist <= localLength + 0.6) {
            Vec3 v = e.getDeltaMovement();
            if (slide) {
                // Let go on the flat: they slide on, as on ice.
                localSlideTicks = CrownTuning.SLIDE_TICKS;
                localSlideSpeed = new Vec3(v.x, Math.min(0, v.y), v.z);
                e.setDeltaMovement(localSlideSpeed);
            } else {
                e.setDeltaMovement(v.x, Math.max(v.y, 0.42), v.z);
            }
            localMode = LET_GO;
            return false;
        }
        if (slide) to = to.scale(1 / Math.max(1e-3, to.length()) * dist); // the way, at the distance across
        Vec3 dir = dist < 1e-3 ? new Vec3(0, -1, 0) : to.scale(1 / dist);
        Vec3 had = e.getDeltaMovement();
        double toward = had.dot(dir);
        Vec3 across = had.subtract(dir.scale(toward));
        localSpeed = Math.max(Math.min(CrownTuning.HOOK_SELF_SPEED, localSpeed + 0.3), Math.min(toward, 3.9));
        // Slowing toward the end (a slide only to a run's pace, which it then slides on with).
        double speed = dive ? localSpeed : Math.min(localSpeed, Math.max(slide ? 1.0 : 0.35, dist - localLength));
        Vec3 v = dir.scale(speed).add(across.scale(0.5));
        Vec3 before = e.position();
        e.setDeltaMovement(v);
        e.move(MoverType.SELF, v);
        e.resetFallDistance();
        e.calculateEntityAnimation(false);
        localStuck = e.position().distanceToSqr(before) < 0.0025 ? localStuck + 1 : 0;
        // The chain's strain (as the server counts it): pulled hard against something that won't give, it snaps.
        double now = localAnchor.distanceTo(grip(e));
        double progress = localDistance < 0 ? CrownTuning.HOOK_STRAIN_PROGRESS : localDistance - now;
        localDistance = now;
        if (++localTicks > CrownTuning.HOOK_STRAIN_AFTER && (!dive || !e.onGround())) {
            localStrain = progress < CrownTuning.HOOK_STRAIN_PROGRESS ? localStrain + 1 : Math.max(0, localStrain - 2);
            if (localStrain >= CrownTuning.HOOK_SNAP_STRAIN) {
                localMode = LET_GO;
                return true;
            }
        }
        if (dive && e.onGround() && (e.getY() <= localAnchor.y + 0.6 || localStuck > 1)) {
            // Landed: the hook stays in the ground (the server decides on the wave).
            e.setDeltaMovement(v.x * 0.2, 0, v.z * 0.2);
            localMode = LET_GO;
        }
        if (localStuck > 6) localMode = LET_GO;
        return true;
    }

    /**
     * One tick of swinging in the air, in place of the normal movement: a pendulum. Gravity, and only a little drag (the
     * air's own would stop a swing within one arc); moving forward pumps it; then the chain keeps them within its length.
     */
    private static boolean swingInAir(LivingEntity e) {
        Vec3 v = e.getDeltaMovement().add(0, -0.08, 0).scale(0.995);
        Vec3 n = grip(e).subtract(localAnchor);
        n = n.lengthSqr() < 1e-6 ? new Vec3(0, -1, 0) : n.normalize();
        Vec3 along = v.subtract(n.scale(v.dot(n)));
        if (e.zza > 0 && along.lengthSqr() > 0.0025) v = v.add(along.normalize().scale(0.03));
        if (v.length() > 2.5) v = v.normalize().scale(2.5);
        e.setDeltaMovement(v);
        e.move(MoverType.SELF, v);
        e.calculateEntityAnimation(false);
        swing(e);
        return true;
    }

    /**
     * After the normal movement of a tick, on the wearer's own game: sliding on after a pull along flat ground, the ground
     * holds them back only as much as ice would (what they had at the start of the tick, slowed as ice slows it, and a
     * little of their own steering). It ends when they slow to a walk, sneak, jump, or {@link CrownTuning#SLIDE_TICKS} pass.
     */
    private static void slide(LivingEntity e) {
        if (localSlideTicks <= 0 || !local(e) || localMode != LET_GO) return;
        Vec3 had = localSlideSpeed;
        localSlideSpeed = null;
        Vec3 v = e.getDeltaMovement();
        double flat = Math.sqrt(v.x * v.x + v.z * v.z);
        if (had == null || e.isShiftKeyDown() || v.y > 0.2 || e.isInWater() || (e.onGround() && flat < CrownTuning.SLIDE_STOP)) {
            localSlideTicks = 0;
            return;
        }
        localSlideTicks--;
        if (!e.onGround()) return; // in the air (off an edge, say), the air slows them as it would
        BlockPos below = e.getBlockPosBelowThatAffectsMyMovement();
        float friction = e.level().getBlockState(below).getFriction(e.level(), below, e);
        if (friction >= CrownTuning.SLIDE_FRICTION) return; // on ice already
        double kept = friction * 0.91f, ice = CrownTuning.SLIDE_FRICTION * 0.91f;
        // What their own steering added this tick, as the ground would have left it, a little of it kept.
        double steerX = v.x - had.x * kept, steerZ = v.z - had.z * kept;
        e.setDeltaMovement(had.x * ice + steerX * 0.15, v.y, had.z * ice + steerZ * 0.15);
    }

    /**
     * After the normal movement of a tick, on the wearer's own game: a swinging wearer is kept within the chain's length of
     * its anchor, losing the speed that would take them further, and moving forward pumps the swing a little.
     */
    public static void swing(LivingEntity e) {
        slide(e);
        if (localMode != SWING || !local(e)) return;
        e.resetFallDistance();
        // Standing under a chain longer than the anchor is high, they would only stand there: it reels in until it lifts
        // them off the ground, and the swing takes over.
        double above = localAnchor.y - grip(e).y;
        if (e.onGround() && localLength > above - 0.3) localLength = Math.max(2.5, localLength - 0.5);
        Vec3 d = grip(e).subtract(localAnchor);
        double dist = d.length();
        if (dist <= localLength || dist < 1e-3) return;
        Vec3 n = d.scale(1 / dist);
        e.move(MoverType.SELF, n.scale(-(dist - localLength)));
        Vec3 v = e.getDeltaMovement();
        double outward = v.dot(n);
        if (outward > 0) v = v.subtract(n.scale(outward));
        e.setDeltaMovement(v);
    }
}
