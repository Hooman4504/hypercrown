package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.item.weapon.HelioscopeItem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The Helioscope's flare, on the attack button: a four-pointed star flashes at the glass, then all the stored light goes
 * at once. Where it lands it bursts (a blast and a small crater), and the ray stays on after it, much stronger than the
 * held ray: it burns through everything along its line and tunnels two blocks wide, but pours out the light so fast
 * that a full reserve lasts a second.
 */
public final class HelioFlare implements WeaponTasks.Task {
    private static final Set<UUID> ACTIVE = new HashSet<>();

    private final ServerLevel level;
    private final ServerPlayer player;
    private final int rayTicks;
    private final GemTerrain.Session terrain;
    private final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
    private int age;

    private HelioFlare(ServerLevel level, ServerPlayer player, int rayTicks) {
        this.level = level;
        this.player = player;
        this.rayTicks = rayTicks;
        this.terrain = GemTerrain.begin(level, player);
    }

    /** How many ticks the flare's ray lasts on {@code sun} stored light: as long as the light does, up to FLARE_TICKS. */
    public static int rayTicks(int sun) {
        return Mth.clamp(Mth.positiveCeilDiv(Math.max(0, sun), WeaponTuning.FLARE_DRAIN), 0, WeaponTuning.FLARE_TICKS);
    }

    public static void start(ServerLevel level, ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof HelioscopeItem) || ACTIVE.contains(player.getUUID()) || player.getCooldowns().isOnCooldown(stack.getItem())) return;
        int sun = player.hasInfiniteMaterials() ? WeaponTuning.SUN_MAX : HelioscopeItem.sun(stack);
        int ticks = rayTicks(sun);
        if (ticks <= 0) return;
        ACTIVE.add(player.getUUID());
        player.getCooldowns().addCooldown(stack.getItem(), WeaponTuning.FLARE_WINDUP + ticks + WeaponTuning.FLARE_COOLDOWN);
        WeaponTasks.add(new HelioFlare(level, player, ticks));
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.SOLAR_OPAL, glass(player), player.getLookAngle(), 1,
                WeaponTuning.MODE_FLARE_STAR, WeaponTuning.FLARE_WINDUP + 2, level.getRandom().nextLong(), 0, new float[]{player.getId()});
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.6f, 1.8f);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.2f, 2f);
    }

    /** About where the glass is in the hand, as others see it. */
    private static Vec3 glass(ServerPlayer player) {
        Vec3 look = player.getLookAngle(), right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        return player.getEyePosition().add(look.scale(0.6)).add(right.scale(0.3)).add(0, -0.2, 0);
    }

    @Override public ServerLevel level() { return level; }

    @Override
    public boolean tick() {
        age++;
        if (!player.isAlive() || player.isRemoved() || player.level() != level || !(player.getMainHandItem().getItem() instanceof HelioscopeItem)) return finish();
        if (age < WeaponTuning.FLARE_WINDUP) return false;
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(WeaponTuning.RAY_RANGE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        boolean sunlit = SolarRay.sunlit(level, player);
        int rayAge = age - WeaponTuning.FLARE_WINDUP;
        if (rayAge == 0) {
            Vec3 at = hit.getType() == HitResult.Type.MISS ? hit.getLocation() : hit.getLocation().subtract(look.scale(0.3));
            impact(level, player, at, sunlit, terrain);
            GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.SOLAR_OPAL, eye, look, (float) WeaponTuning.RAY_RANGE,
                    WeaponTuning.MODE_FLARE_RAY, rayTicks, level.getRandom().nextLong(), 0, new float[]{player.getId()});
            level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2f, 0.6f);
        }
        if (hit.getType() != HitResult.Type.MISS) tunnel(hit, look);
        if (rayAge % WeaponTuning.FLARE_INTERVAL == 0) sweep(eye, hit.getLocation(), sunlit);
        if (rayAge % 4 == 0) level.playSound(null, BlockPos.containing(hit.getLocation()), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.2f, 0.7f);
        drain();
        return rayAge + 1 >= rayTicks ? finish() : false;
    }

    private void drain() {
        ItemStack stack = player.getMainHandItem();
        if (player.hasInfiniteMaterials()) return;
        stack.set(ModRegistries.SOLAR_CHARGE.get(), Math.max(0, HelioscopeItem.sun(stack) - WeaponTuning.FLARE_DRAIN));
    }

    private boolean finish() {
        ACTIVE.remove(player.getUUID());
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.2f, 1.2f);
        return true;
    }

    /**
     * Where the flare first lands: a blast that burns everything within FLARE_IMPACT_RADIUS, hardest at the middle,
     * throws it back and sets it alight, and a small crater burned out of the ground.
     */
    public static void impact(ServerLevel level, @Nullable ServerPlayer user, Vec3 center, boolean sunlit, @Nullable GemTerrain.Session terrain) {
        UUID owner = user == null ? new UUID(0, 0) : user.getUUID();
        DamageSource source = WeaponDamage.source(level, user, WeaponDamage.HELIOSCOPE);
        double damage = WeaponTuning.pick(WeaponTuning.FLARE_IMPACT_DAMAGE, WeaponTuning.FLARE_IMPACT_DAMAGE_LIGHT)
                * (sunlit ? WeaponTuning.RAY_SUNLIT_SCALE : 1) * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        double radius = WeaponTuning.FLARE_IMPACT_RADIUS;
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        for (LivingEntity entity : GemEffects.living(level, center, radius, 32)) {
            if (!GemTargeting.canAffect(level, owner, entity, false)) continue;
            Vec3 middle = entity.position().add(0, entity.getBbHeight() / 2, 0);
            double near = 1 - 0.5 * Math.min(1, middle.distanceTo(center) / radius);
            entity.invulnerableTime = 0;
            GemTargeting.hurt(entity, source, damage * near, user, budget);
            entity.igniteForSeconds(8);
            Vec3 away = middle.subtract(center);
            away = away.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : away.normalize();
            entity.push(away.x * 0.8, away.y * 0.3 + 0.35, away.z * 0.8);
            entity.hurtMarked = true;
        }
        if (terrain != null) crater(level, terrain, center);
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.SOLAR_OPAL, center, null, (float) radius,
                WeaponTuning.MODE_FLARE_BLAST, 24, level.getRandom().nextLong(), 0, null);
        level.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2f, 1.3f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 2f, 0.6f);
        level.sendParticles(ParticleTypes.FLAME, center.x, center.y, center.z, 40, 1.2, 0.8, 1.2, 0.12);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, center.x, center.y, center.z, 16, 1, 0.6, 1, 0.04);
    }

    /** The crater: the ground within FLARE_CRATER burned away, and fire left on what burns around it. */
    private static void crater(ServerLevel level, GemTerrain.Session terrain, Vec3 center) {
        double r = WeaponTuning.FLARE_CRATER;
        BlockPos middle = BlockPos.containing(center);
        int reach = Mth.ceil(r);
        boolean fireAllowed = !HypercrownConfig.RESPECT_FIRE_TICK.get() || level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK);
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -reach, -reach), middle.offset(reach, reach, reach))) {
            double d = Vec3.atCenterOf(pos).distanceTo(center);
            if (d <= r) terrain.remove(pos, WeaponTuning.RAY_MAX_HARDNESS, false);
            else if (fireAllowed && d <= r + 1.5 && level.getBlockState(pos).isAir() && BaseFireBlock.canBePlacedAt(level, pos, Direction.UP)
                    && level.getBlockState(pos.below()).isFlammable(level, pos.below(), Direction.UP))
                terrain.replaceSoft(pos.immutable(), BaseFireBlock.getState(level, pos));
        }
    }

    /**
     * The blocks the ray burns out where it lands this tick: two by two, square to the face it hits, set to the side of
     * the hit point it is nearest, so the tunnel follows the middle of the ray.
     */
    public static List<BlockPos> tunnelFace(BlockPos hit, Direction face, Vec3 at) {
        Direction.Axis axis = face.getAxis();
        Direction u = axis == Direction.Axis.X ? Direction.UP : Direction.EAST;
        Direction v = axis == Direction.Axis.Z ? Direction.UP : Direction.SOUTH;
        double fu = frac(at, u.getAxis()) - 0.5, fv = frac(at, v.getAxis()) - 0.5;
        BlockPos a = hit.relative(u, fu >= 0 ? 1 : -1), b = hit.relative(v, fv >= 0 ? 1 : -1);
        List<BlockPos> out = new ArrayList<>(4);
        out.add(hit);
        out.add(a);
        out.add(b);
        out.add(a.relative(v, fv >= 0 ? 1 : -1));
        return out;
    }

    private static double frac(Vec3 at, Direction.Axis axis) {
        double c = axis.choose(at.x, at.y, at.z);
        return c - Math.floor(c);
    }

    private void tunnel(BlockHitResult hit, Vec3 look) {
        for (BlockPos pos : tunnelFace(hit.getBlockPos(), hit.getDirection(), hit.getLocation()))
            if (terrain.remove(pos, WeaponTuning.RAY_MAX_HARDNESS, false) && level.getRandom().nextInt(3) == 0)
                level.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0);
        Vec3 at = hit.getLocation().subtract(look.scale(0.4));
        level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 8, 0.5, 0.5, 0.5, 0.08);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 3, 0.5, 0.5, 0.5, 0.03);
    }

    /** Burns every creature along the ray, from the glass to where it lands. */
    private void sweep(Vec3 from, Vec3 to, boolean sunlit) {
        double damage = WeaponTuning.pick(WeaponTuning.FLARE_DAMAGE, WeaponTuning.FLARE_DAMAGE_LIGHT)
                * (sunlit ? WeaponTuning.RAY_SUNLIT_SCALE : 1) * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        DamageSource source = WeaponDamage.source(level, player, WeaponDamage.HELIOSCOPE);
        AABB box = new AABB(from, to).inflate(WeaponTuning.FLARE_WIDTH + 1);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (entity == player || !GemTargeting.canAffect(player, entity, false)) continue;
            if (!along(from, to, entity.getBoundingBox().getCenter(), WeaponTuning.FLARE_WIDTH + entity.getBbWidth() / 2)) continue;
            entity.invulnerableTime = 0;
            GemTargeting.hurt(entity, source, damage, player, budget);
            entity.igniteForSeconds(8);
            WeaponAchievements.feat(player, com.hooman.hypercrown.forge.CrownWeaponKind.HELIOSCOPE);
        }
    }

    /** True if {@code point} is within {@code width} of the segment from {@code a} to {@code b}. */
    public static boolean along(Vec3 a, Vec3 b, Vec3 point, double width) {
        Vec3 line = b.subtract(a);
        double length = line.lengthSqr();
        double t = length < 1e-6 ? 0 : Mth.clamp(point.subtract(a).dot(line) / length, 0, 1);
        return a.add(line.scale(t)).distanceToSqr(point) <= width * width;
    }

    /** True while {@code player}'s flare is going: their held ray gives way to it (the glass stays at the eye). */
    public static boolean active(UUID player) { return ACTIVE.contains(player); }

    public static void forget(UUID player) { ACTIVE.remove(player); }
}
