package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.config.HypercrownConfig.TerrainDamageMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Catastrophic gem combat, terrain edits, and short-lived area effects. Targeting goes through {@link GemTargeting},
 * control through {@link ControlRules}, and every block change through {@link GemTerrain}. Nothing here draws:
 * visuals are described to nearby clients through {@link GemVisuals} and rendered there with shaders.
 */
public final class GemEffects {
    private static final List<Zone> ZONES = new ArrayList<>();
    private static final String FROZEN_TAG = "hypercrown_time_frozen";
    /** Entities that Time Stop slows instead of freezing (in addition to c:bosses). */
    public static final TagKey<EntityType<?>> TIME_STOP_IMMUNE =
            TagKey.create(Registries.ENTITY_TYPE, HypercrownMod.id("time_stop_immune"));
    /** How long the Void Emerald's tear lingers visually after the cut. */
    private static final int VOID_TRAIL_TICKS = 200;
    /** How long Tectonic fissures glow (the waves themselves last 41 ticks). */
    private static final int QUAKE_VISUAL_TICKS = 100;

    private GemEffects() {}

    // ------------------------------------------------------------------ channel start

    /**
     * Called when a channel begins: warnings (which include the ground ring) and gem-specific tells.
     * Returns the id of the channel visual so a cancelled channel can end it.
     */
    public static int beginChannel(ServerLevel level, ServerPlayer user, CatastropheGem gem, Vec3 target,
                                   Vec3 direction, boolean enhanced, int ticks) {
        int visual;
        switch (gem) {
            case VOID_EMERALD, THUNDER_DIAMOND -> {
                double length = gem == CatastropheGem.VOID_EMERALD ? GemTuning.VOID_LENGTH : GemTuning.THUNDER_RANGE;
                Vec3 eye = user.getEyePosition();
                Vec3 mid = eye.add(direction.normalize().scale(length / 2));
                GemWarnings.channelStarted(level, user, gem, mid, length / 2, ticks);
                visual = GemVisuals.channel(level, gem, eye, direction.normalize().scale(length), (float) length, ticks, enhanced);
            }
            default -> {
                GemWarnings.channelStarted(level, user, gem, target, effectRadius(gem, enhanced), ticks);
                visual = GemVisuals.channel(level, gem, target, Vec3.ZERO, (float) effectRadius(gem, enhanced), ticks, enhanced);
            }
        }
        if (gem == CatastropheGem.TIME_QUARTZ) {
            double radius = effectRadius(gem, enhanced);
            for (LivingEntity entity : living(level, target, radius, 128))
                if (GemTargeting.canAffect(user, entity, false))
                    ControlRules.slow(entity, 1, ticks + 5);
        }
        if (gem == CatastropheGem.TECTONIC_JADE) {
            double reach = GemTuning.QUAKE_RADIUS + HypercrownConfig.WARNING_RANGE_BONUS.get();
            for (ServerPlayer player : level.players())
                if (player.position().distanceToSqr(target) <= reach * reach) GemActivationHandler.requestShake(player, ticks, 0.35f);
            level.playSound(null, BlockPos.containing(target), SoundEvents.WARDEN_EMERGE, SoundSource.PLAYERS, 3.0f, 0.5f);
        }
        return visual;
    }

    /** Radius used for warnings and protection checks, including the enhanced zone bonus. */
    public static double effectRadius(CatastropheGem gem, boolean enhanced) {
        double radius = gem.radius();
        if (enhanced && gem == CatastropheGem.SHADOW_AMETHYST && HypercrownConfig.GEM_ENHANCEMENTS_ENABLED.get())
            radius *= GemTuning.ENHANCED_ZONE_SCALE;
        return radius;
    }

    // ------------------------------------------------------------------ activation

    public static void execute(ServerLevel level, ServerPlayer user, CatastropheGem gem, Vec3 target,
                               Vec3 direction, boolean enhanced) {
        boolean boosted = enhanced && HypercrownConfig.GEM_ENHANCEMENTS_ENABLED.get();
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get() * (boosted && !gem.zoneGem() ? GemTuning.ENHANCED_DAMAGE_SCALE : 1.0);
        double zoneScale = boosted && gem.zoneGem() ? GemTuning.ENHANCED_ZONE_SCALE : 1.0;
        int flags = boosted ? GemVisuals.FLAG_ENHANCED : 0;
        switch (gem) {
            case CELESTIAL_SAPPHIRE -> orbitalStrike(level, user, target, strength, flags);
            case APOCALYPTIC_RUBY -> nuclearBlast(level, user, target, strength, flags);
            case VOID_EMERALD -> riftCut(level, user, direction, strength, flags);
            case THUNDER_DIAMOND -> railgun(level, user, direction, strength, flags);
            case FROST_TOPAZ -> {
                freezeTerrain(level, user, target);
                int ticks = (int) Math.round(GemTuning.FROST_DURATION * zoneScale);
                Zone zone = new Zone(level, ZoneKind.FROST, user.getUUID(), target, GemTuning.FROST_RADIUS, ticks, strength);
                zone.visual = GemVisuals.zone(level, gem, target, (float) zone.radius, ticks, boosted, null);
                ZONES.add(zone);
                level.playSound(null, BlockPos.containing(target), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 2.0f, 0.55f);
            }
            case SOLAR_OPAL -> solarFlare(level, user, target, strength, flags);
            case SHADOW_AMETHYST -> {
                Zone zone = new Zone(level, ZoneKind.VOID_RIFT, user.getUUID(), target,
                        GemTuning.RIFT_RADIUS * zoneScale, GemTuning.RIFT_DURATION, strength);
                zone.visual = GemVisuals.zone(level, gem, target, (float) zone.radius, GemTuning.RIFT_DURATION, boosted, null);
                ZONES.add(zone);
                level.playSound(null, BlockPos.containing(target), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 2.0f, 0.65f);
            }
            case TECTONIC_JADE -> {
                float[] cracks = fissures(level, user, target);
                Zone zone = new Zone(level, ZoneKind.QUAKE, user.getUUID(), target, GemTuning.QUAKE_RADIUS,
                        GemTuning.QUAKE_WAVE_INTERVAL * (GemTuning.QUAKE_WAVES - 1) + 1, strength);
                zone.visual = GemVisuals.zone(level, gem, target, (float) zone.radius, QUAKE_VISUAL_TICKS, boosted, cracks);
                ZONES.add(zone);
                level.playSound(null, BlockPos.containing(target), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 6, 0.5f);
            }
            case WIND_SAPPHIRE -> {
                int ticks = (int) Math.round(GemTuning.TORNADO_DURATION * zoneScale);
                Zone zone = new Zone(level, ZoneKind.TORNADO, user.getUUID(), target, GemTuning.TORNADO_RADIUS, ticks, strength);
                zone.visual = GemVisuals.zone(level, gem, target, (float) zone.radius, ticks, boosted,
                        new float[]{GemTuning.TORNADO_HEIGHT, (float) GemTuning.TORNADO_EYE_RADIUS});
                ZONES.add(zone);
                level.playSound(null, BlockPos.containing(target), SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 2.0f, 0.55f);
            }
            case TIME_QUARTZ -> {
                int ticks = (int) Math.round(GemTuning.TIME_DURATION * zoneScale);
                Zone zone = new Zone(level, ZoneKind.TIME_STOP, user.getUUID(), target, GemTuning.TIME_RADIUS, ticks, strength);
                zone.visual = GemVisuals.zone(level, gem, target, (float) zone.radius, ticks, boosted, null);
                ZONES.add(zone);
                level.playSound(null, BlockPos.containing(target), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 2.0f, 0.5f);
            }
        }
    }

    // ------------------------------------------------------------------ Celestial Sapphire

    private static void orbitalStrike(ServerLevel level, ServerPlayer user, Vec3 center, double strength, int flags) {
        level.playSound(null, BlockPos.containing(center), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 6.0f, 0.65f);
        DamageSource source = GemTargeting.source(level, user);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        for (LivingEntity entity : living(level, center, GemTuning.ORBITAL_EDGE_RADIUS, 256)) {
            if (!GemTargeting.canAffect(user, entity, true)) continue;
            double distance = entity.position().distanceTo(center);
            double raw = distance <= GemTuning.ORBITAL_CORE_RADIUS ? GemTuning.ORBITAL_CORE_DAMAGE
                    : distance <= GemTuning.ORBITAL_MID_RADIUS ? GemTuning.ORBITAL_MID_DAMAGE : GemTuning.ORBITAL_EDGE_DAMAGE;
            GemTargeting.hurt(entity, source, raw * strength, user, budget);
            if (distance > GemTuning.ORBITAL_MID_RADIUS)
                entity.knockback(1.0, center.x - entity.getX(), center.z - entity.getZ());
            if (entity instanceof ServerPlayer player) GemActivationHandler.requestShake(player, 20, 0.65f);
        }
        GemTerrain.Session terrain = GemTerrain.begin(level, user);
        long seed = level.getRandom().nextLong();
        int craterRadius = Math.min(GemTuning.ORBITAL_CRATER, HypercrownConfig.MAX_CRATER_SIZE.get());
        int reached = crater(level, terrain, BlockPos.containing(center), craterRadius, false, GemTuning.ORBITAL_CRATER_DEPTH, seed);
        igniteArea(level, terrain, center, GemTuning.ORBITAL_FIRE_RADIUS);
        GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.CELESTIAL_SAPPHIRE, center, null,
                (float) GemTuning.ORBITAL_EDGE_RADIUS, reached, 100, seed, flags,
                new float[]{craterRadius, GemTuning.ORBITAL_CRATER_DEPTH});
    }

    // ------------------------------------------------------------------ Apocalyptic Ruby

    private static void nuclearBlast(ServerLevel level, ServerPlayer user, Vec3 center, double strength, int flags) {
        level.playSound(null, BlockPos.containing(center), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 8.0f, 0.45f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 8.0f, 0.55f);
        DamageSource source = GemTargeting.source(level, user);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        for (LivingEntity entity : living(level, center, GemTuning.NUKE_EDGE_RADIUS, 512)) {
            if (!GemTargeting.canAffect(user, entity, true)) continue;
            double distance = entity.position().distanceTo(center);
            double raw = distance <= GemTuning.NUKE_CORE_RADIUS ? GemTuning.NUKE_CORE_DAMAGE
                    : distance <= GemTuning.NUKE_MID_RADIUS ? GemTuning.NUKE_MID_DAMAGE : GemTuning.NUKE_EDGE_DAMAGE;
            GemTargeting.hurt(entity, source, raw * strength, user, budget);
            entity.addEffect(new MobEffectInstance(MobEffects.WITHER, GemTuning.NUKE_WITHER_TICKS, 0, false, true));
            ControlRules.slow(entity, 1, GemTuning.NUKE_SLOW_TICKS);
            if (entity instanceof ServerPlayer player) GemActivationHandler.requestShake(player, 30, 0.9f);
        }
        GemTerrain.Session terrain = GemTerrain.begin(level, user);
        long seed = level.getRandom().nextLong();
        int craterRadius = Math.min(GemTuning.NUKE_CRATER, HypercrownConfig.MAX_CRATER_SIZE.get());
        int reached = crater(level, terrain, BlockPos.containing(center), craterRadius, true, GemTuning.NUKE_CRATER_DEPTH, seed);
        GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.APOCALYPTIC_RUBY, center, null,
                (float) GemTuning.NUKE_EDGE_RADIUS, reached, 1200, seed, flags | GemVisuals.FLAG_GLASS,
                new float[]{craterRadius, GemTuning.NUKE_CRATER_DEPTH});
    }

    // ------------------------------------------------------------------ Void Emerald

    private static void riftCut(ServerLevel level, ServerPlayer user, Vec3 direction, double strength, int flags) {
        Vec3 start = user.getEyePosition();
        Vec3 axis = direction.normalize();
        GemTerrain.Session terrain = GemTerrain.begin(level, user);
        double length = terrain.protection().allowedLength(start, axis, GemTuning.VOID_LENGTH, 3);
        // The cut stops at the first solid block it cannot cut (bedrock, obsidian, a protected block...), so thick
        // cover is real counterplay.
        for (double t = 0; t <= length; t += 0.5) {
            BlockPos pos = BlockPos.containing(start.add(axis.scale(t)));
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && state.blocksMotion()
                    && !(terrain.enabled() && terrain.breakable(pos, GemTuning.VOID_MAX_HARDNESS))) {
                length = t;
                break;
            }
        }
        Vec3 end = start.add(axis.scale(length));
        Vec3 reference = Math.abs(axis.y) > 0.94 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = axis.cross(reference).normalize();
        Vec3 up = right.cross(axis).normalize();
        int carved = 0;
        for (double t = 0; t <= length && carved < GemTuning.VOID_MAX_BLOCKS; t += 0.8) {
            Vec3 point = start.add(axis.scale(t));
            for (int w = -2; w <= 2; w++) for (int h = -2; h <= 2; h++) {
                if (terrain.remove(BlockPos.containing(point.add(right.scale(w)).add(up.scale(h))), GemTuning.VOID_MAX_HARDNESS, false))
                    carved++;
            }
        }
        DamageSource source = GemTargeting.source(level, user);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        for (LivingEntity entity : livingAlong(level, start, end, GemTuning.VOID_HIT_RADIUS)) {
            if (GemTargeting.canAffect(user, entity, false))
                GemTargeting.hurt(entity, source, GemTuning.VOID_DAMAGE * strength, user, budget);
        }
        level.playSound(null, BlockPos.containing(start), SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 3, 0.7f);
        GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.VOID_EMERALD, start, end.subtract(start),
                (float) GemTuning.VOID_HIT_RADIUS, (float) length, VOID_TRAIL_TICKS, level.getRandom().nextLong(), flags, null);
    }

    // ------------------------------------------------------------------ Thunder Diamond

    private static void railgun(ServerLevel level, ServerPlayer user, Vec3 direction, double strength, int flags) {
        Vec3 start = user.getEyePosition();
        Vec3 axis = direction.normalize();
        GemTerrain.Session terrain = GemTerrain.begin(level, user);
        double length = terrain.protection().allowedLength(start, axis, GemTuning.THUNDER_RANGE, 2);
        // A 1x1 bore through at most THUNDER_BORE_BLOCKS solid blocks; anything it cannot bore stops the shot.
        int bored = 0;
        BlockPos last = null;
        for (double t = 0; t < length; t += 0.25) {
            BlockPos pos = BlockPos.containing(start.add(axis.scale(t)));
            if (pos.equals(last)) continue;
            last = pos;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !state.blocksMotion()) continue;
            if (bored >= GemTuning.THUNDER_BORE_BLOCKS || !terrain.remove(pos, 50f, false)) {
                length = t;
                break;
            }
            bored++;
        }
        Vec3 end = start.add(axis.scale(length));
        DamageSource source = GemTargeting.source(level, user);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        List<LivingEntity> victims = new ArrayList<>(livingAlong(level, start, end, GemTuning.THUNDER_LINE_RADIUS));
        victims.removeIf(entity -> !GemTargeting.canAffect(user, entity, false));
        victims.sort(java.util.Comparator.comparingDouble(entity -> entity.distanceToSqr(start)));
        Set<UUID> hit = new HashSet<>();
        for (LivingEntity victim : victims) {
            GemTargeting.hurt(victim, source, GemTuning.THUNDER_PRIMARY * strength, user, budget);
            hit.add(victim.getUUID());
        }
        GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.THUNDER_DIAMOND, start, end.subtract(start),
                (float) GemTuning.THUNDER_LINE_RADIUS, (float) length, 16, level.getRandom().nextLong(), flags, null);
        if (!victims.isEmpty()) chainLightning(level, user, victims.get(0), hit, source, budget,
                GemTuning.THUNDER_CHAIN * strength, GemTuning.THUNDER_CHAIN_JUMPS, GemTuning.THUNDER_CHAIN_RANGE, GemTuning.THUNDER_CHAIN_FALLOFF);
        level.playSound(null, user.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 3, 1.2f);
    }

    /**
     * Chain lightning shared by the railgun, Thunder Fang and the Thunder Diamond socket: each jump needs line of sight,
     * loses damage, skips spared targets, and is absorbed by a lightning rod within 2 blocks of the next target.
     * The arc path (including an absorbing rod) is sent to clients as one lightning visual.
     */
    public static void chainLightning(ServerLevel level, Entity user, LivingEntity first, Set<UUID> struck, DamageSource source,
                                      GemTargeting.BossBudget budget, double damage, int jumps, double range, double falloff) {
        LivingEntity from = first;
        struck.add(first.getUUID());
        double current = damage;
        List<Vec3> path = new ArrayList<>();
        path.add(first.position().add(0, first.getBbHeight() * 0.6, 0));
        boolean absorbed = false;
        for (int jump = 0; jump < jumps; jump++) {
            final LivingEntity origin = from;
            LivingEntity next = level.getEntitiesOfClass(LivingEntity.class, origin.getBoundingBox().inflate(range), entity ->
                            !struck.contains(entity.getUUID()) && entity.distanceToSqr(origin) <= range * range
                                    && GemTargeting.canAffect(user, entity, false) && lineOfSight(level, origin, entity))
                    .stream().min(java.util.Comparator.comparingDouble(origin::distanceToSqr)).orElse(null);
            if (next == null) break;
            BlockPos rod = lightningRodNear(level, next.blockPosition());
            if (rod != null) {
                path.add(Vec3.atCenterOf(rod).add(0, 0.5, 0));
                absorbed = true;
                level.playSound(null, rod, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, 1.0f, 1.4f);
                break;
            }
            GemTargeting.hurt(next, source, current, user, budget);
            path.add(next.position().add(0, next.getBbHeight() * 0.6, 0));
            struck.add(next.getUUID());
            from = next;
            current *= falloff;
        }
        GemVisuals.arc(level, CatastropheGem.THUNDER_DIAMOND, path, absorbed);
    }

    private static boolean lineOfSight(ServerLevel level, Entity from, Entity to) {
        return level.clip(new ClipContext(from.getEyePosition(), to.getEyePosition(), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, from)).getType() == HitResult.Type.MISS;
    }

    private static @Nullable BlockPos lightningRodNear(ServerLevel level, BlockPos center) {
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-2, -1, -2), center.offset(2, 3, 2)))
            if (level.getBlockState(pos).is(Blocks.LIGHTNING_ROD)) return pos.immutable();
        return null;
    }

    // ------------------------------------------------------------------ Frost Topaz

    /** Surface water within the zone becomes Frosted Ice (it melts back); lava becomes obsidian only in FULL mode. */
    private static void freezeTerrain(ServerLevel level, ServerPlayer user, Vec3 center) {
        GemTerrain.Session terrain = GemTerrain.begin(level, user);
        if (!terrain.enabled()) return;
        int radius = (int) GemTuning.FROST_RADIUS;
        BlockPos origin = BlockPos.containing(center);
        boolean full = HypercrownConfig.TERRAIN_DAMAGE_MODE.get() == TerrainDamageMode.FULL;
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            if (x * x + z * z > radius * radius) continue;
            if (!level.hasChunkAt(origin.offset(x, 0, z))) continue;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, origin.getX() + x, origin.getZ() + z) - 1;
            if (Math.abs(top - origin.getY()) > 16) continue;
            BlockPos pos = new BlockPos(origin.getX() + x, top, origin.getZ() + z);
            BlockState state = level.getBlockState(pos);
            if (!level.getBlockState(pos.above()).isAir()) continue;
            if (state.is(Blocks.WATER) && state.getFluidState().isSource())
                terrain.replaceSoft(pos, Blocks.FROSTED_ICE.defaultBlockState());
            else if (full && state.is(Blocks.LAVA) && state.getFluidState().isSource())
                terrain.replaceSoft(pos, Blocks.OBSIDIAN.defaultBlockState());
        }
    }

    private static void tickFrost(ServerLevel level, Zone zone) {
        if (zone.age % 5 != 0) return;
        Set<UUID> seen = new HashSet<>();
        for (LivingEntity entity : living(level, zone.center, zone.radius, 128)) {
            if (!GemTargeting.canAffect(level, zone.owner, entity, false)) continue;
            seen.add(entity.getUUID());
            int exposure = zone.exposure.merge(entity.getUUID(), 5, Integer::sum);
            ControlRules.slow(entity, Math.min(ControlRules.MAX_SLOW_AMPLIFIER, exposure / GemTuning.FROST_TICKS_PER_LEVEL), 30);
            // Vanilla freezing: +15 per 5 ticks against vanilla's -2 per tick thaw, so fully frozen after about 7 s.
            // Leather armor (freeze_immune_wearables) and freeze-immune mobs are immune, exactly as with powder snow.
            if (entity.canFreeze())
                entity.setTicksFrozen(Math.min(entity.getTicksRequiredToFreeze() + 20, entity.getTicksFrozen() + 15));
        }
        zone.exposure.keySet().retainAll(seen); // leaving the zone resets exposure
    }

    // ------------------------------------------------------------------ Solar Opal

    private static void solarFlare(ServerLevel level, ServerPlayer user, Vec3 center, double strength, int flags) {
        level.playSound(null, BlockPos.containing(center), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 4, 1.6f);
        DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(DamageTypes.IN_FIRE), user);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        for (LivingEntity entity : living(level, center, GemTuning.SOLAR_RADIUS, 256)) {
            if (!GemTargeting.canAffect(user, entity, false)) continue;
            // Only targets under open sky are struck: roofs, caves and tree cover block the flare.
            if (!level.canSeeSky(BlockPos.containing(entity.getEyePosition()))) continue;
            double raw = GemTuning.SOLAR_DAMAGE * strength * (entity.getType().is(EntityTypeTags.UNDEAD) ? GemTuning.SOLAR_UNDEAD_MULTIPLIER : 1.0);
            GemTargeting.hurt(entity, source, raw, user, budget);
            entity.igniteForSeconds(GemTuning.SOLAR_IGNITE_SECONDS);
            if (entity instanceof ServerPlayer player)
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, GemTuning.SOLAR_BLIND_TICKS, 0, false, true));
        }
        meltIceAndSnow(level, user, center, (int) GemTuning.SOLAR_RADIUS);
        GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.SOLAR_OPAL, center, null,
                (float) GemTuning.SOLAR_RADIUS, 0, 50, level.getRandom().nextLong(), flags, null);
    }

    private static void meltIceAndSnow(ServerLevel level, ServerPlayer user, Vec3 center, int radius) {
        GemTerrain.Session terrain = GemTerrain.begin(level, user);
        if (!terrain.enabled()) return;
        boolean glass = HypercrownConfig.SOLAR_MELTS_GLASS.get();
        BlockPos origin = BlockPos.containing(center);
        int yRadius = Math.min(radius, 20);
        for (int x = -radius; x <= radius && terrain.enabled(); x++)
            for (int z = -radius; z <= radius && terrain.enabled(); z++) {
                if (x * x + z * z > radius * radius) continue;
                if (!level.hasChunkAt(origin.offset(x, 0, z))) continue;
                for (int y = -yRadius; y <= yRadius; y++) {
                    BlockPos pos = origin.offset(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    boolean melts = state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE)
                            || state.is(Blocks.FROSTED_ICE) || state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK)
                            || glass && (state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE) || isColoredGlass(state));
                    if (melts) terrain.replaceSoft(pos, Blocks.AIR.defaultBlockState());
                }
            }
    }

    private static boolean isColoredGlass(BlockState state) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return path.endsWith("_stained_glass") || path.endsWith("_stained_glass_pane") || path.equals("tinted_glass");
    }

    // ------------------------------------------------------------------ Shadow Amethyst

    private static void tickVoid(ServerLevel level, Zone zone) {
        if (zone.age % 10 == 0) {
            if (zone.terrain == null) zone.terrain = GemTerrain.begin(level, ownerPlayer(level, zone));
            for (int i = 0; i < GemTuning.RIFT_ERODE_PER_PULSE && zone.terrain.enabled(); i++) {
                double angle = level.getRandom().nextDouble() * Math.PI * 2;
                double distance = Math.sqrt(level.getRandom().nextDouble()) * GemTuning.RIFT_ERODE_RADIUS;
                int x = Mth.floor(zone.center.x + Math.cos(angle) * distance);
                int z = Mth.floor(zone.center.z + Math.sin(angle) * distance);
                BlockPos pos = new BlockPos(x, (int) zone.center.y + level.getRandom().nextInt(-2, 8), z);
                zone.terrain.remove(pos, GemTuning.RIFT_ERODE_HARDNESS, true);
            }
        }
        if (zone.age % 5 == 0 || zone.cached == null) zone.cached = livingTargets(level, zone, 64);
        Entity owner = ownerPlayer(level, zone);
        DamageSource source = GemTargeting.source(level, owner);
        for (LivingEntity entity : zone.cached) {
            if (!entity.isAlive()) continue;
            double distance = entity.position().distanceTo(zone.center);
            if (distance > zone.radius) continue;
            double pull = GemTuning.RIFT_PULL_EDGE + (GemTuning.RIFT_PULL_CENTER - GemTuning.RIFT_PULL_EDGE) * (1 - distance / zone.radius);
            Vec3 direction = zone.center.subtract(entity.position()).normalize();
            entity.push(direction.x * pull, direction.y * pull * 0.5, direction.z * pull);
            entity.hurtMarked = true;
            if (zone.age % 20 == 0) GemTargeting.hurt(entity, source, GemTuning.RIFT_DAMAGE_PER_SECOND * zone.strength, owner, zone.budget);
        }
    }

    // ------------------------------------------------------------------ Tectonic Jade

    /** Cuts fissures in natural terrain and returns their segments (x1, z1, x2, z2 relative to center) for the visual. */
    private static float[] fissures(ServerLevel level, ServerPlayer user, Vec3 center) {
        GemTerrain.Session terrain = GemTerrain.begin(level, user);
        List<Float> segments = new ArrayList<>();
        if (!terrain.enabled()) return new float[0];
        BlockPos base = BlockPos.containing(center);
        int changed = 0;
        for (int fissure = 0; fissure < GemTuning.QUAKE_FISSURES && changed < GemTuning.QUAKE_MAX_BLOCKS; fissure++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2;
            double distance = Math.sqrt(level.getRandom().nextDouble()) * GemTuning.QUAKE_RADIUS;
            int x = base.getX() + (int) Math.round(Math.cos(angle) * distance);
            int z = base.getZ() + (int) Math.round(Math.sin(angle) * distance);
            if (!level.hasChunkAt(new BlockPos(x, base.getY(), z))) continue;
            BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, base.getY(), z)).below();
            int length = 4 + level.getRandom().nextInt(6);
            int cut = 0;
            for (int i = 0; i < length && changed < GemTuning.QUAKE_MAX_BLOCKS; i++) {
                int sx = surface.getX() + (int) Math.round(Math.cos(angle) * i);
                int sz = surface.getZ() + (int) Math.round(Math.sin(angle) * i);
                int depth = 2 + level.getRandom().nextInt(2);
                for (int d = 0; d < depth; d++) {
                    if (terrain.remove(new BlockPos(sx, surface.getY() - d, sz), 50f, false)) {
                        changed++;
                        cut = i + 1;
                    }
                }
            }
            if (cut > 0 && segments.size() + 4 <= 80) {
                segments.add((float) (x - center.x)); segments.add((float) (z - center.z));
                segments.add((float) (x - center.x + Math.cos(angle) * cut)); segments.add((float) (z - center.z + Math.sin(angle) * cut));
            }
        }
        float[] out = new float[segments.size()];
        for (int i = 0; i < out.length; i++) out[i] = segments.get(i);
        return out;
    }

    private static void tickQuake(ServerLevel level, Zone zone) {
        if (zone.age % GemTuning.QUAKE_WAVE_INTERVAL != 0) return;
        Entity owner = ownerPlayer(level, zone);
        DamageSource source = GemTargeting.source(level, owner);
        for (LivingEntity entity : living(level, zone.center, zone.radius, 64)) {
            if (!GemTargeting.canAffect(level, zone.owner, entity, false)) continue;
            // Only grounded targets: jumping, flying, riding or swimming through a wave avoids it.
            if (!entity.onGround() || entity.isInWater() || entity.isPassenger() || entity.isFallFlying()) continue;
            GemTargeting.hurt(entity, source, GemTuning.QUAKE_WAVE_DAMAGE * zone.strength, owner, zone.budget);
            entity.knockback(GemTuning.QUAKE_KNOCKBACK, zone.center.x - entity.getX(), zone.center.z - entity.getZ());
            entity.hurtMarked = true;
        }
        double reach = zone.radius + HypercrownConfig.WARNING_RANGE_BONUS.get();
        for (ServerPlayer player : level.players())
            if (player.position().distanceToSqr(zone.center) <= reach * reach) GemActivationHandler.requestShake(player, 14, 0.8f);
        level.playSound(null, BlockPos.containing(zone.center), SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 6, 0.6f);
    }

    // ------------------------------------------------------------------ Wind Sapphire

    private static void tickTornado(ServerLevel level, Zone zone) {
        if (zone.owner != null && level.getServer().getPlayerList().getPlayer(zone.owner) == null) {
            zone.ticksLeft = Math.min(zone.ticksLeft, 1); // the owner left: the storm ends
            return;
        }
        if (zone.age % 5 == 0) {
            zone.direction = zone.direction.add((level.getRandom().nextDouble() - 0.5) * 0.08, 0,
                    (level.getRandom().nextDouble() - 0.5) * 0.08).normalize();
            zone.center = zone.center.add(zone.direction.scale(0.12));
            if (zone.terrain == null) zone.terrain = GemTerrain.begin(level, ownerPlayer(level, zone));
            // The tornado wanders, so re-check where it is; it dissipates at protected or unloaded land.
            if (!zone.terrain.protection().allows(BlockPos.containing(zone.center), 10)) {
                zone.ticksLeft = Math.min(zone.ticksLeft, 1);
                return;
            }
            zone.cached = null;
            GemVisuals.move(zone.visual, zone.center);
        }
        if (zone.age % GemTuning.TORNADO_BLOCK_INTERVAL == 0 && zone.pickedUp < GemTuning.TORNADO_MAX_BLOCKS && zone.terrain != null) {
            BlockPos pos = BlockPos.containing(zone.center.x + level.getRandom().nextInt(-6, 7),
                    zone.center.y + level.getRandom().nextInt(0, GemTuning.TORNADO_HEIGHT), zone.center.z + level.getRandom().nextInt(-6, 7));
            if (zone.terrain.remove(pos, GemTuning.TORNADO_MAX_HARDNESS, true)) zone.pickedUp++;
        }
        double ceiling = zone.groundY + GemTuning.TORNADO_HEIGHT;
        AABB box = new AABB(zone.center.x - zone.radius, zone.groundY - 1, zone.center.z - zone.radius,
                zone.center.x + zone.radius, ceiling + 2, zone.center.z + zone.radius);
        if (zone.cached == null) zone.cached = level.getEntitiesOfClass(LivingEntity.class, box, Entity::isAlive)
                .stream().limit(48).toList();
        for (LivingEntity entity : zone.cached) {
            if (!entity.isAlive()) continue;
            if (!GemTargeting.canAffect(level, zone.owner, entity, false)) continue;
            double dx = zone.center.x - entity.getX();
            double dz = zone.center.z - entity.getZ();
            double distance = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
            if (distance > zone.radius || distance < GemTuning.TORNADO_EYE_RADIUS) continue; // calm eye
            double lift = entity.getY() < ceiling ? GemTuning.TORNADO_LIFT : 0;
            entity.push(dx / distance * 0.08 - dz / distance * 0.12, lift, dz / distance * 0.08 + dx / distance * 0.12);
            Vec3 motion = entity.getDeltaMovement();
            if (entity.getY() >= ceiling && motion.y > 0) entity.setDeltaMovement(motion.x, 0, motion.z);
            entity.hurtMarked = true;
            zone.lifted.add(entity.getUUID());
        }
        ServerPlayer owner = ownerPlayer(level, zone);
        if (zone.age % 20 == 0 && owner != null) {
            // The caster and their teammates ride the storm's tailwind.
            for (LivingEntity ally : living(level, zone.center, GemTuning.TORNADO_ALLY_RADIUS, 32))
                if (ally == owner || ally.isAlliedTo(owner))
                    ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 0, false, true));
        }
    }

    private static void endTornado(ServerLevel level, Zone zone) {
        for (UUID id : zone.lifted) {
            Entity entity = level.getEntity(id);
            if (entity instanceof LivingEntity living && living.isAlive())
                living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, GemTuning.TORNADO_SLOW_FALL_TICKS, 0, false, true));
        }
        level.playSound(null, BlockPos.containing(zone.center), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 2.5f, 0.7f);
    }

    // ------------------------------------------------------------------ Time Quartz

    private static void tickTimeStop(ServerLevel level, Zone zone) {
        if (zone.age % 5 == 1 || zone.age == 0) {
            AABB box = new AABB(zone.center, zone.center).inflate(zone.radius);
            int added = 0;
            for (Entity entity : level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive()
                    && e.position().distanceToSqr(zone.center) <= zone.radius * zone.radius)) {
                if (added >= 128) break;
                UUID id = entity.getUUID();
                if (zone.frozen.containsKey(id) || zone.touched.contains(id)) continue;
                if (entity instanceof ItemEntity || entity instanceof ExperienceOrb) continue;
                if (entity instanceof LivingEntity living) {
                    if (!GemTargeting.canAffect(level, zone.owner, living, false)) { zone.touched.add(id); continue; }
                    if (GemTargeting.isBoss(living) || living.getType().is(TIME_STOP_IMMUNE)) {
                        ControlRules.slow(living, 1, GemTuning.TIME_BOSS_SLOW_TICKS);
                        zone.touched.add(id);
                        continue;
                    }
                    if (ControlRules.tempered(living)) {
                        ControlRules.slow(living, 1, 40);
                        zone.touched.add(id);
                        continue;
                    }
                } else if (zone.owner != null && entity instanceof net.minecraft.world.entity.projectile.Projectile projectile
                        && projectile.getOwner() != null && projectile.getOwner().getUUID().equals(zone.owner)) {
                    zone.touched.add(id); // the caster's own projectiles keep flying
                    continue;
                }
                zone.frozen.put(id, markFrozen(entity));
                added++;
            }
        }
        for (Map.Entry<UUID, Frozen> entry : zone.frozen.entrySet()) {
            Entity entity = level.getEntity(entry.getKey());
            if (entity == null) continue;
            entity.setDeltaMovement(Vec3.ZERO);
            entity.setNoGravity(true);
            if (entity instanceof Mob mob) mob.setNoAi(true);
            if (entity instanceof ServerPlayer) {
                Vec3 p = entry.getValue().position;
                entity.setPos(p.x, p.y, p.z);
            }
            entity.hurtMarked = true;
        }
    }

    private static void releaseFrozen(ServerLevel level, Zone zone) {
        for (Map.Entry<UUID, Frozen> entry : zone.frozen.entrySet()) {
            Entity entity = level.getEntity(entry.getKey());
            if (entity == null) continue;
            entity.setDeltaMovement(entry.getValue().velocity);
            restoreFrozen(entity);
            if (entity instanceof LivingEntity living) {
                ControlRules.slow(living, 1, GemTuning.TIME_AFTER_SLOW_TICKS);
                ControlRules.temper(living, 0);
            }
        }
    }

    /** True while an entity is held by Time Stop: it is invulnerable and cannot act (see GemRuleEvents). */
    public static boolean isFrozen(Entity entity) {
        return entity.getPersistentData().contains(FROZEN_TAG);
    }

    /**
     * Records the pre-freeze flags on the entity itself so they survive unloads, logouts and restarts:
     * zones are in-memory only, and NoAI/NoGravity are saved with the entity.
     */
    static Frozen markFrozen(Entity entity) {
        boolean noAi = entity instanceof Mob mob && mob.isNoAi();
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("noGravity", entity.isNoGravity());
        tag.putBoolean("noAi", noAi);
        entity.getPersistentData().put(FROZEN_TAG, tag);
        return new Frozen(entity.getDeltaMovement(), entity.isNoGravity(), noAi, entity.position());
    }

    private static void restoreFrozen(Entity entity) {
        if (!entity.getPersistentData().contains(FROZEN_TAG)) return;
        CompoundTag tag = entity.getPersistentData().getCompound(FROZEN_TAG);
        entity.setNoGravity(tag.getBoolean("noGravity"));
        if (entity instanceof Mob mob) mob.setNoAi(tag.getBoolean("noAi"));
        entity.getPersistentData().remove(FROZEN_TAG);
        entity.hurtMarked = true;
    }

    /** Restores an entity that was frozen when its zone ended without it loaded (or the server stopped). */
    public static void onEntityJoin(Entity entity) {
        if (!entity.getPersistentData().contains(FROZEN_TAG)) return;
        for (Zone zone : ZONES)
            if (zone.kind == ZoneKind.TIME_STOP && zone.frozen.containsKey(entity.getUUID())) return;
        restoreFrozen(entity);
    }

    // ------------------------------------------------------------------ craters

    /**
     * Carves a crater following {@link CraterProfile}: a sharp central basin, an uneven bowl, a jagged rim and radial
     * fractures, all within {@code radius}. Columns are processed from the center outward so the per-activation
     * block budget trims the edge first, and every change goes through {@code terrain} (mobGriefing, terrain mode,
     * hardness, block entities, per-chunk protection, budgets). The surface search never scans more than
     * {@link CraterProfile#SURFACE_SCAN} blocks down and never touches unloaded chunks.
     *
     * @return the radius actually carved (0 if terrain changes were not allowed), so the visual rim matches the terrain
     */
    static int crater(ServerLevel level, GemTerrain.Session terrain, BlockPos center, int radius, boolean glassFloor,
                      int depth, long seed) {
        if (!terrain.enabled() || radius <= 0) return 0;
        CraterProfile profile = new CraterProfile(radius, depth, seed);
        int reached = 0;
        int minY = Math.max(level.getMinBuildHeight() + 1, center.getY() - CraterProfile.SURFACE_SCAN);
        for (int[] column : profile.columnsCenterOut()) {
            if (!terrain.enabled()) break; // budget spent: the crater stops growing outward here
            int x = column[0], z = column[1];
            BlockPos top = center.offset(x, 0, z);
            if (!level.hasChunkAt(top)) continue;
            int columnDepth = profile.depthAt(x, z);
            int surfaceY = center.getY();
            while (surfaceY > minY && level.getBlockState(new BlockPos(top.getX(), surfaceY, top.getZ())).isAir()) surfaceY--;
            if (surfaceY <= minY) continue; // nothing solid close below the impact
            boolean changed = false;
            int above = profile.clearAbove(x, z);
            for (int y = 0; y < above; y++) changed |= terrain.remove(center.offset(x, y, z), 50f, false);
            boolean bowl = profile.inBowl(x, z) && !profile.onSpoke(x, z);
            for (int y = 0; y < columnDepth; y++) {
                BlockPos pos = new BlockPos(top.getX(), surfaceY - y, top.getZ());
                if (glassFloor && bowl && y == columnDepth - 1) {
                    if (terrain.breakable(pos, 50f)) changed |= terrain.replaceSoft(pos, Blocks.BLACK_STAINED_GLASS.defaultBlockState());
                } else {
                    changed |= terrain.remove(pos, 50f, false);
                }
            }
            if (changed) reached = Math.max(reached, (int) Math.ceil(Math.sqrt(x * x + z * z)));
        }
        return Math.min(radius, reached);
    }

    private static void igniteArea(ServerLevel level, GemTerrain.Session terrain, Vec3 center, int radius) {
        if (!terrain.enabled()) return;
        if (HypercrownConfig.RESPECT_FIRE_TICK.get() && !level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)) return;
        BlockPos origin = BlockPos.containing(center);
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            if (x * x + z * z > radius * radius || level.getRandom().nextInt(3) != 0) continue;
            if (!level.hasChunkAt(origin.offset(x, 0, z))) continue;
            int y = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, origin.offset(x, 0, z)).getY();
            BlockPos fire = new BlockPos(origin.getX() + x, y, origin.getZ() + z);
            if (level.getBlockState(fire).isAir() && level.getBlockState(fire.below()).isSolidRender(level, fire.below()))
                terrain.replaceSoft(fire, Blocks.FIRE.defaultBlockState());
        }
    }

    // ------------------------------------------------------------------ entity queries

    /** Living entities within a sphere, nearest first, at most {@code limit}. */
    private static List<LivingEntity> living(ServerLevel level, Vec3 center, double radius, int limit) {
        AABB box = new AABB(center, center).inflate(radius);
        List<LivingEntity> list = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && e.position().distanceToSqr(center) <= radius * radius));
        if (list.size() > limit) {
            list.sort(java.util.Comparator.comparingDouble(e -> e.position().distanceToSqr(center)));
            return list.subList(0, limit);
        }
        return list;
    }

    private static List<LivingEntity> livingTargets(ServerLevel level, Zone zone, int limit) {
        List<LivingEntity> list = new ArrayList<>();
        for (LivingEntity entity : living(level, zone.center, zone.radius, limit))
            if (GemTargeting.canAffect(level, zone.owner, entity, false)) list.add(entity);
        return list;
    }

    /** Entities whose bounding box comes within {@code radius} of the segment. */
    private static List<LivingEntity> livingAlong(ServerLevel level, Vec3 start, Vec3 end, double radius) {
        AABB box = new AABB(start, end).inflate(radius + 1);
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> {
            if (!e.isAlive()) return false;
            AABB hitbox = e.getBoundingBox().inflate(radius);
            return hitbox.contains(start) || hitbox.clip(start, end).isPresent();
        });
    }

    private static @Nullable ServerPlayer ownerPlayer(ServerLevel level, Zone zone) {
        return zone.owner == null ? null : level.getServer().getPlayerList().getPlayer(zone.owner);
    }

    // ------------------------------------------------------------------ ticking

    public static void tick(ServerLevel level) {
        GemTerrain.tick(level);
        GemVisuals.tick(level);
        Iterator<Zone> zones = ZONES.iterator();
        while (zones.hasNext()) {
            Zone zone = zones.next();
            if (zone.level != level) continue;
            switch (zone.kind) {
                case FROST -> tickFrost(level, zone);
                case VOID_RIFT -> tickVoid(level, zone);
                case TORNADO -> tickTornado(level, zone);
                case TIME_STOP -> tickTimeStop(level, zone);
                case QUAKE -> tickQuake(level, zone);
            }
            zone.age++;
            zone.ticksLeft--;
            if (zone.ticksLeft <= 0) {
                if (zone.kind == ZoneKind.TIME_STOP) releaseFrozen(level, zone);
                if (zone.kind == ZoneKind.TORNADO) endTornado(level, zone);
                // The Tectonic fissure glow outlives the waves; every other zone's visual ends with the zone.
                if (zone.kind != ZoneKind.QUAKE) GemVisuals.end(level, zone.visual);
                zones.remove();
            }
        }
    }

    /** Ends every zone cleanly; called when the server stops so no frozen state is saved. */
    public static void releaseAll() {
        for (Zone zone : ZONES) if (zone.kind == ZoneKind.TIME_STOP) releaseFrozen(zone.level, zone);
        ZONES.clear();
        GemTerrain.clear();
        GemVisuals.clear();
    }

    private enum ZoneKind { FROST, VOID_RIFT, TORNADO, TIME_STOP, QUAKE }

    private static final class Zone {
        private final ZoneKind kind;
        private final UUID owner;
        private Vec3 center;
        private final double groundY;
        private final double radius;
        private final double strength;
        private int ticksLeft;
        private int age;
        private int visual;
        private Vec3 direction = new Vec3(1, 0, 0);
        private final Map<UUID, Frozen> frozen = new HashMap<>();
        private final Set<UUID> touched = new HashSet<>();
        private final Set<UUID> lifted = new HashSet<>();
        private final Map<UUID, Integer> exposure = new HashMap<>();
        private final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        private List<LivingEntity> cached;
        private GemTerrain.Session terrain;
        private int pickedUp;
        private final ServerLevel level;

        private Zone(ServerLevel level, ZoneKind kind, UUID owner, Vec3 center, double radius, int ticksLeft, double strength) {
            this.kind = kind;
            this.owner = owner;
            this.center = center;
            this.groundY = center.y;
            this.radius = radius;
            this.ticksLeft = ticksLeft;
            this.strength = strength;
            this.level = level;
        }
    }

    private record Frozen(Vec3 velocity, boolean noGravity, boolean noAi, Vec3 position) {}
}
