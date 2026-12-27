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
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;

/**
 * The Helioscope's flare, on the attack button. Held, a four-pointed star grows at the glass as the flare charges; once
 * it is full (FLARE_CHARGE ticks) the stored light goes at once, and let go sooner and nothing happens. Where it lands it
 * bursts (a blast and a small crater), and the ray stays on after it, much stronger than the held ray: it burns through
 * everything along its line and tunnels two blocks wide, pouring out the light so fast that a full reserve lasts
 * FLARE_TICKS. Let go while it burns and it stops, keeping what light is left. The held ray gives way while the flare
 * charges and fires.
 */
public final class HelioFlare implements WeaponTasks.Task {
    private static final Map<UUID, HelioFlare> ACTIVE = new HashMap<>();

    private final ServerLevel level;
    private final ServerPlayer player;
    private final GemTerrain.Session terrain;
    private final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
    private final int star;
    private int ray, charged, rayTicks, startSun, rayAge = -1;
    private boolean firing, done, letGo;

    private HelioFlare(ServerLevel level, ServerPlayer player, int star) {
        this.level = level;
        this.player = player;
        this.star = star;
        this.terrain = GemTerrain.begin(level, player);
    }

    /** How many ticks the flare's ray lasts on {@code sun} stored light: all of it, a full reserve lasting FLARE_TICKS. */
    public static int rayTicks(int sun) {
        return sun <= 0 ? 0 : Mth.clamp(Mth.positiveCeilDiv(sun * WeaponTuning.FLARE_TICKS, WeaponTuning.SUN_MAX), 1, WeaponTuning.FLARE_TICKS);
    }

    /** The attack button went down: the star starts to charge, if there is light to spend and the glass isn't cooling. */
    public static void charge(ServerLevel level, ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof HelioscopeItem) || ACTIVE.containsKey(player.getUUID()) || player.getCooldowns().isOnCooldown(stack.getItem())) return;
        if (!player.hasInfiniteMaterials() && HelioscopeItem.sun(stack) <= 0) return;
        int star = GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.SOLAR_OPAL, glass(player), player.getLookAngle(), 1,
                WeaponTuning.MODE_FLARE_STAR, WeaponTuning.FLARE_CHARGE + 4, level.getRandom().nextLong(), 0, new float[]{player.getId()});
        HelioFlare flare = new HelioFlare(level, player, star);
        ACTIVE.put(player.getUUID(), flare);
        WeaponTasks.add(flare);
    }

    /** The attack button came up: a charge goes out with nothing spent, and a burning ray stops, keeping the light left. */
    public static void release(ServerPlayer player) {
        HelioFlare flare = ACTIVE.get(player.getUUID());
        if (flare == null) return;
        if (!flare.firing) flare.stop();
        else flare.letGo = true;
    }

    /** The Helioscope was put away, or the button let go before the client saw the flare fire: as letting go. */
    public static void cancel(ServerPlayer player) {
        release(player);
    }

    /** About where the glass is in the hand, as others see it. */
    private static Vec3 glass(ServerPlayer player) {
        Vec3 look = player.getLookAngle(), right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        double side = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
        return player.getEyePosition().add(look.scale(0.5)).add(right.scale(0.1 * side));
    }

    private void fire() {
        ItemStack stack = player.getMainHandItem();
        startSun = player.hasInfiniteMaterials() ? WeaponTuning.SUN_MAX : HelioscopeItem.sun(stack);
        rayTicks = rayTicks(startSun);
        if (rayTicks <= 0) { stop(); return; }
        firing = true;
        GemVisuals.end(level, star);
        player.getCooldowns().addCooldown(stack.getItem(), rayTicks + WeaponTuning.FLARE_COOLDOWN);
        level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), ModRegistries.HELIO_IGNITE.get(), SoundSource.PLAYERS, 5f, 1f);
        level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.5f, 0.55f);
    }

    /** A charge let go too soon, or broken off: the star goes out and nothing is spent. */
    private void stop() {
        done = true;
        ACTIVE.remove(player.getUUID(), this);
        GemVisuals.end(level, star);
    }

    @Override public ServerLevel level() { return level; }

    @Override
    public boolean tick() {
        if (done) return true;
        if (!player.isAlive() || player.isRemoved() || player.level() != level || !(player.getMainHandItem().getItem() instanceof HelioscopeItem)) {
            if (firing) finish();
            else stop();
            return true;
        }
        if (!firing) {
            if (++charged >= WeaponTuning.FLARE_CHARGE) fire();
            return done;
        }
        rayAge++;
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(WeaponTuning.RAY_RANGE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        boolean sunlit = SolarRay.sunlit(level, player);
        if (rayAge == 0) {
            Vec3 at = hit.getType() == HitResult.Type.MISS ? hit.getLocation() : hit.getLocation().subtract(look.scale(0.3));
            impact(level, player, at, sunlit, terrain);
            ray = GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.SOLAR_OPAL, eye, look, (float) WeaponTuning.RAY_RANGE,
                    WeaponTuning.MODE_FLARE_RAY, rayTicks, level.getRandom().nextLong(), 0, new float[]{player.getId()});
        }
        if (hit.getType() != HitResult.Type.MISS) tunnel(hit, look);
        if (rayAge % WeaponTuning.FLARE_INTERVAL == 0) sweep(eye, hit.getLocation(), sunlit);
        if (rayAge % 6 == 0) level.playSound(null, BlockPos.containing(hit.getLocation()), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.5f, 0.6f);
        drain();
        if (rayAge + 1 >= rayTicks) finish();
        else if (letGo) {
            // Stopped early: the light left stays, and the glass cools from now.
            GemVisuals.end(level, ray);
            player.getCooldowns().addCooldown(player.getMainHandItem().getItem(), WeaponTuning.FLARE_COOLDOWN);
            finish();
        }
        return done;
    }

    /** The light pours out evenly over the ray, all of it gone at the end. */
    private void drain() {
        ItemStack stack = player.getMainHandItem();
        if (player.hasInfiniteMaterials()) return;
        int left = (int) ((long) startSun * (rayTicks - rayAge - 1) / rayTicks);
        stack.set(ModRegistries.SOLAR_CHARGE.get(), Math.max(0, Math.min(HelioscopeItem.sun(stack), left)));
    }

    private void finish() {
        done = true;
        ACTIVE.remove(player.getUUID(), this);
        level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.2f, 0.6f);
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
    public static boolean active(UUID player) { return ACTIVE.containsKey(player); }

    public static void forget(UUID player) {
        HelioFlare flare = ACTIVE.remove(player);
        if (flare != null) flare.done = true;
    }
}
