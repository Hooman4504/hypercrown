package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.network.GemVisualPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * An instant slug that tears a ragged tunnel along its line, with a blast where it first strikes solid ground and
 * another where it stops. The slug's own one-block path goes through any cuttable block; the wider damage follows the
 * terrain damage mode. Everything is planned at once and queued nearest first. A {@link Profile} sets how hard it
 * hits: the Thunder Diamond's shot is {@link #GEM}, and each of the Diamondback's charge stages has its own.
 */
public final class Railgun {
    /** Blocks nearer than this to the muzzle's origin stay put, so the shot never opens up under the caster. */
    private static final double MIN_CUT_DISTANCE = 1.0;
    /** The tunnel flares from this radius at the muzzle to its full size over {@link GemTuning#THUNDER_FLARE} blocks. */
    private static final double MUZZLE_RADIUS = 0.8;
    /** A blast this close to the caster shrinks to this fraction of its distance, so they keep their footing. */
    private static final double NEAR_BLAST_SCALE = 0.7;
    private static final double ROUGHNESS = 0.6;
    /** Thrown blocks shown per shot; each takes four of the payload's values, after the three impact values. */
    private static final int MAX_DEBRIS = (GemVisualPayload.MAX_EXTRA - 3) / 4;

    /** The Thunder Diamond's shot. */
    public static final Profile GEM = new Profile(GemTuning.THUNDER_RANGE, GemTuning.THUNDER_LINE_RADIUS, GemTuning.THUNDER_BORE_BLOCKS,
            GemTuning.THUNDER_BORE_RADIUS, GemTuning.THUNDER_FLARE, GemTuning.THUNDER_NODE_SWELL, GemTuning.THUNDER_ENTRY_BLAST,
            GemTuning.THUNDER_STOP_BLAST, GemTuning.THUNDER_PRIMARY, GemTuning.THUNDER_BLAST, GemTuning.THUNDER_CHAIN,
            GemTuning.THUNDER_CHAIN_JUMPS, GemTuning.THUNDER_SHOCK_RADIUS, GemTuning.THUNDER_SHOCK_PUSH, GemTuning.THUNDER_SHAKE_RADIUS,
            GemTuning.THUNDER_RECOIL, GemTuning.THUNDER_MAX_HARDNESS, GemTuning.THUNDER_MAX_BLOCKS, GemTuning.THUNDER_TRAIL_TICKS);

    private Railgun() {}

    /** How hard a shot hits. A bore radius or block count of zero leaves terrain alone, apart from any blasts. */
    public record Profile(double range, double lineRadius, int boreBlocks, double boreRadius, double flare, double nodeSwell,
                          double entryBlast, double stopBlast, double primary, double blast, double chain, int chainJumps,
                          double shockRadius, double shockPush, double shakeRadius, double recoil, float maxHardness,
                          int maxBlocks, int trailTicks) {
        /** The tunnel's radius at {@code s} blocks along the shot, swelling at each shock node. */
        public double boreRadius(double s) {
            if (boreRadius <= 0) return 0;
            double flared = Math.min(1, s / flare);
            double fromNode = (s - nearestNode(s)) / 2.5;
            double muzzle = Math.min(MUZZLE_RADIUS, boreRadius);
            return muzzle + (boreRadius - muzzle) * flared + nodeSwell * flared * Math.exp(-fromNode * fromNode);
        }

        /** 1 for the Thunder Diamond's shot; smaller shots draw and shake in proportion. */
        public float power() { return (float) (lineRadius / GemTuning.THUNDER_LINE_RADIUS); }
    }

    /** The Thunder Diamond's tunnel radius at {@code s} blocks along the shot. */
    public static double boreRadius(double s) { return GEM.boreRadius(s); }

    public static double nearestNode(double s) {
        return Math.round(s / GemTuning.THUNDER_NODE_SPACING) * GemTuning.THUNDER_NODE_SPACING;
    }

    static void fire(ServerLevel level, ServerPlayer user, Vec3 origin, Vec3 direction, double strength, int flags) {
        fire(level, user, origin, direction, strength, flags, GEM);
    }

    public static void fire(ServerLevel level, ServerPlayer user, Vec3 origin, Vec3 direction, double strength, int flags, Profile profile) {
        Vec3 axis = direction.normalize();
        long seed = level.getRandom().nextLong();
        GemTerrain.Session terrain = GemTerrain.begin(level, user);
        Plan plan = plan(level, terrain, origin, axis, profile.range(), seed, profile);
        float[] extra = visualData(level, plan, origin);
        for (Cell cell : plan.cells) {
            if (cell.core) terrain.removeAny(cell.pos, profile.maxHardness());
            else terrain.remove(cell.pos, profile.maxHardness(), false);
        }
        Vec3 end = origin.add(axis.scale(plan.length));
        GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.THUNDER_DIAMOND, origin, end.subtract(origin),
                (float) profile.lineRadius(), (float) plan.length, profile.trailTicks(), seed, flags, extra);
        strike(level, user, origin, axis, plan, strength, profile);

        // Recoil: the only thing the shot does to its caster.
        user.push(-axis.x * profile.recoil(), -axis.y * profile.recoil() * 0.5, -axis.z * profile.recoil());
        user.hurtMarked = true;
        float power = profile.power();
        GemActivationHandler.requestShake(user, Math.round(14 * power), 0.8f * power);
        BlockPos muzzle = BlockPos.containing(origin);
        level.playSound(null, muzzle, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 5f * power, 0.75f + 0.75f * (1 - power));
        level.playSound(null, muzzle, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 4f * power, 1.5f);
        if (plan.entryRadius > 0 || plan.stopRadius > 0)
            level.playSound(null, BlockPos.containing(end), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 6f * power, 0.6f);
    }

    /**
     * Where the shot stops and what it takes, nearest first. It stops at a block it cannot cut, at protected or unloaded
     * land, or after its profile's count of solid blocks on its line. With terrain damage off, the first solid block
     * stops it and nothing is taken.
     */
    static Plan plan(ServerLevel level, GemTerrain.Session terrain, Vec3 origin, Vec3 axis, double range, long seed) {
        return plan(level, terrain, origin, axis, range, seed, GEM);
    }

    static Plan plan(ServerLevel level, GemTerrain.Session terrain, Vec3 origin, Vec3 axis, double range, long seed, Profile profile) {
        double length = terrain.protection().allowedLength(origin, axis, range, 2);
        Set<BlockPos> line = new HashSet<>();
        double entry = -1;
        boolean embedded = false;
        int solid = 0;
        BlockPos last = null;
        for (double t = MIN_CUT_DISTANCE; t <= length; t += 0.25) {
            BlockPos pos = BlockPos.containing(origin.add(axis.scale(t)));
            if (pos.equals(last)) continue;
            last = pos;
            BlockState state = level.getBlockState(pos);
            embedded = !state.isAir() && state.blocksMotion();
            if (!embedded) continue;
            if (entry < 0) entry = t;
            if (++solid > profile.boreBlocks() || !terrain.enabled() || !terrain.cuttable(pos, profile.maxHardness())) {
                length = t;
                break;
            }
            line.add(pos.immutable());
        }
        double stopRadius = embedded ? Math.min(profile.stopBlast(), HypercrownConfig.MAX_CRATER_SIZE.get()) : 0;
        Vec3 entryCenter = entry < 0 ? null : origin.add(axis.scale(entry)), stopCenter = origin.add(axis.scale(length));
        double entryBlast = entry < 0 ? 0 : Math.min(profile.entryBlast(), entry * NEAR_BLAST_SCALE);
        double stopBlast = Math.min(stopRadius, length * NEAR_BLAST_SCALE);

        List<Cell> cells = new ArrayList<>();
        if (terrain.enabled()) {
            // Each slice along the axis scans only the box that could hold it, which keeps a 100-block shot cheap.
            double reach = profile.boreRadius() + profile.nodeSwell() + ROUGHNESS + 1;
            Set<BlockPos> seen = new HashSet<>();
            for (double t = 0; t <= length; t += 1) addNear(level, terrain, origin.add(axis.scale(t)), reach, seen, cells, line,
                    origin, axis, length, seed, entryCenter, entryBlast, stopCenter, stopBlast, profile);
            if (entryBlast > 0) addNear(level, terrain, entryCenter, entryBlast + ROUGHNESS + 1, seen, cells, line,
                    origin, axis, length, seed, entryCenter, entryBlast, stopCenter, stopBlast, profile);
            if (stopBlast > 0) addNear(level, terrain, stopCenter, stopBlast + ROUGHNESS + 1, seen, cells, line,
                    origin, axis, length, seed, entryCenter, entryBlast, stopCenter, stopBlast, profile);
            cells.sort(Comparator.comparingDouble(Cell::s));
            int limit = Math.min(profile.maxBlocks(), HypercrownConfig.MAX_BLOCKS_PER_ACTIVATION.get() - terrain.used());
            if (cells.size() > limit) cells = new ArrayList<>(cells.subList(0, Math.max(0, limit)));
        }
        return new Plan(length, entry, entryBlast, stopBlast, cells);
    }

    private static void addNear(ServerLevel level, GemTerrain.Session terrain, Vec3 center, double reach, Set<BlockPos> seen,
                                List<Cell> cells, Set<BlockPos> line, Vec3 origin, Vec3 axis, double length, long seed,
                                Vec3 entryCenter, double entryBlast, Vec3 stopCenter, double stopBlast, Profile profile) {
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(center.subtract(reach, reach, reach)),
                BlockPos.containing(center.add(reach, reach, reach)))) {
            Vec3 c = Vec3.atCenterOf(pos);
            double s = c.subtract(origin).dot(axis);
            if (s < MIN_CUT_DISTANCE || seen.contains(pos)) continue;
            boolean core = line.contains(pos);
            double rough = ROUGHNESS * (2 * CraterProfile.unit(seed, pos.getX() * 31 + pos.getZ(), pos.getY()) - 1);
            boolean inBore = s <= length && profile.boreRadius() > 0 && c.distanceTo(origin.add(axis.scale(s))) <= profile.boreRadius(s) + rough;
            boolean inBlast = entryBlast > 0 && c.distanceTo(entryCenter) <= entryBlast + rough
                    || stopBlast > 0 && c.distanceTo(stopCenter) <= stopBlast + rough;
            if (!core && !inBore && !inBlast) continue;
            seen.add(pos.immutable());
            if (!terrain.protection().allows(pos, 0)) continue;
            if (core ? terrain.cuttable(pos, profile.maxHardness()) : terrain.breakable(pos, profile.maxHardness()))
                cells.add(new Cell(pos.immutable(), s, core));
        }
    }

    /** The impact points, followed by an even sample of the blocks taken (offset and state id) for clients to throw. */
    private static float[] visualData(ServerLevel level, Plan plan, Vec3 origin) {
        int shown = Math.min(MAX_DEBRIS, plan.cells.size());
        float[] extra = new float[3 + shown * 4];
        extra[0] = (float) plan.entry;
        extra[1] = (float) plan.entryRadius;
        extra[2] = (float) plan.stopRadius;
        for (int i = 0; i < shown; i++) {
            BlockPos pos = plan.cells.get(i * plan.cells.size() / shown).pos;
            Vec3 offset = Vec3.atCenterOf(pos).subtract(origin);
            int at = 3 + i * 4;
            extra[at] = (float) offset.x; extra[at + 1] = (float) offset.y; extra[at + 2] = (float) offset.z;
            extra[at + 3] = Block.getId(level.getBlockState(pos));
        }
        return extra;
    }

    /** Hits the line, chains from the first target, wounds around the blasts, and shoves what the shock wave reaches. */
    private static void strike(ServerLevel level, ServerPlayer user, Vec3 origin, Vec3 axis, Plan plan, double strength, Profile profile) {
        Vec3 end = origin.add(axis.scale(plan.length));
        DamageSource source = profile == GEM ? GemTargeting.source(level, user) : com.hooman.hypercrown.weapon.WeaponDamage.source(level, user, com.hooman.hypercrown.weapon.WeaponDamage.DIAMONDBACK);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        List<LivingEntity> victims = new ArrayList<>(GemEffects.livingAlong(level, origin, end, profile.lineRadius()));
        victims.removeIf(entity -> !GemTargeting.canAffect(user, entity, false));
        victims.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(origin)));
        Set<UUID> hit = new HashSet<>();
        for (LivingEntity victim : victims) {
            GemTargeting.hurt(victim, source, profile.primary() * strength, user, budget);
            hit.add(victim.getUUID());
        }
        if (plan.entry >= 0) blastDamage(level, user, origin.add(axis.scale(plan.entry)), plan.entryRadius, hit, source, budget, profile.blast() * strength);
        blastDamage(level, user, end, plan.stopRadius, hit, source, budget, profile.blast() * strength);
        double shock = profile.shockRadius();
        for (LivingEntity entity : GemEffects.livingAlong(level, origin, end, shock)) {
            if (entity == user || !GemTargeting.canAffect(user, entity, false)) continue;
            Vec3 center = entity.position().add(0, entity.getBbHeight() / 2, 0);
            Vec3 away = center.subtract(origin.add(axis.scale(center.subtract(origin).dot(axis))));
            double distance = away.length();
            if (distance > 0.01) {
                Vec3 push = away.scale(profile.shockPush() * Math.max(0, 1 - distance / (shock + 1)) / distance);
                entity.push(push.x, push.y + 0.15, push.z);
                entity.hurtMarked = true;
            }
        }
        for (ServerPlayer player : level.players())
            if (player != user && player.position().distanceToSqr(origin.add(axis.scale(Math.max(0, Math.min(plan.length, player.position().subtract(origin).dot(axis))))))
                    <= profile.shakeRadius() * profile.shakeRadius())
                GemActivationHandler.requestShake(player, 12, 0.6f * profile.power());
        if (!victims.isEmpty() && profile.chainJumps() > 0) GemEffects.chainLightning(level, user, victims.get(0), hit, source, budget,
                profile.chain() * strength, profile.chainJumps(), GemTuning.THUNDER_CHAIN_RANGE, GemTuning.THUNDER_CHAIN_FALLOFF);
    }

    private static void blastDamage(ServerLevel level, ServerPlayer user, Vec3 center, double radius, Set<UUID> hit,
                                    DamageSource source, GemTargeting.BossBudget budget, double damage) {
        if (radius <= 0 || damage <= 0) return;
        double reach = radius + 2;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(reach), LivingEntity::isAlive)) {
            if (entity.position().distanceTo(center) > reach || hit.contains(entity.getUUID())
                    || !GemTargeting.canAffect(user, entity, false)) continue;
            hit.add(entity.getUUID());
            GemTargeting.hurt(entity, source, damage, user, budget);
        }
    }

    record Plan(double length, double entry, double entryRadius, double stopRadius, List<Cell> cells) {}

    /** A block the shot takes, its distance along the axis, and whether it is on the slug's own path. */
    record Cell(BlockPos pos, double s, boolean core) {}
}
