package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemProtection;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.StarShockwave;
import com.hooman.hypercrown.weapon.WeaponTasks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * True Orbital, the Celestial Sapphire's fourth move and an ultimate (J while the crown is switched to it): a laser from
 * orbit on anywhere in the Overworld, picked on the crown's map, with no limit on how far. A second after it is picked
 * (a column of light rising from the wearer is the only warning, and it is at the wearer, not the target) a beam
 * {@link CrownTuning#ORBITAL_BEAM_RADIUS} blocks about its middle comes down from the sky and bores straight down to
 * deepslate, hitting everything in it at once, from the sky to the bottom, for {@code tuning.trueOrbital.damage} (72) at
 * full resonance: through armour like a blow, the least that kills a player at full health in full Protection IV
 * netherite. A totem still saves them, and the gem rules decide who it hurts.
 *
 * <p>At the top it leaves a crater {@link CrownTuning#ORBITAL_CRATER_RADIUS} blocks about its middle, some of its blocks
 * flung out to land around it and the rest gone; the shaft's walls and the crater's floor glow as magma, with lava at the
 * bottom. A shockwave runs out from it, throwing and burning what it reaches. Blocks follow the gem terrain rules
 * ({@link GemTerrain}: the mobGriefing rule, the terrain mode, protected land). The cooldown (6 hours, in real time) is
 * spent when it is picked, and given back if the far end never loads.</p>
 */
public final class TrueOrbital {
    private TrueOrbital() {}

    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, HypercrownMod.id("true_orbital"));
    /** Keeps the target loaded from when it is picked until it is struck. */
    public static final TicketType<ChunkPos> TICKET = TicketType.create("hypercrown_true_orbital", Comparator.comparingLong(ChunkPos::toLong), 100);

    /** Strikes on their way, by who called them. */
    private static final Map<UUID, Strike> PENDING = new HashMap<>();

    private static void tell(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.hypercrown.true_orbital." + key, args), true);
    }

    public static boolean pending(ServerPlayer p) {
        Strike strike = PENDING.get(p.getUUID());
        return strike != null && !strike.done;
    }

    /** Whether the map may open for it: only in the Overworld. */
    public static boolean canStart(ServerPlayer p) {
        if (p.level().dimension() != Level.OVERWORLD) {
            tell(p, "overworld");
            return false;
        }
        return true;
    }

    /** Calls it down on (x, z), from the map. Returns whether it is on its way (its cooldown is spent then). */
    public static boolean start(ServerPlayer p, int x, int z) {
        if (pending(p) || !canStart(p)) return false;
        ServerLevel level = p.serverLevel();
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, 0, z))) {
            tell(p, "border");
            return false;
        }
        Strike strike = new Strike(level, p, x, z, CrownHelper.power(p));
        PENDING.put(p.getUUID(), strike);
        WeaponTasks.add(strike);
        ActiveAbilities.spend(p, Ability.TRUE_ORBITAL);
        // The call: a column of light rising from the wearer into the sky.
        CrownVisuals.send(p, Ability.TRUE_ORBITAL, CrownVisuals.MODE_ORBITAL_CALL, p.position(), null, 1.2f,
                CrownTuning.ORBITAL_CHARGE_TICKS + 30, (float) p.getId());
        level.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2f, 0.6f);
        level.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 2f, 1.4f);
        tell(p, "locked", x, z);
        return true;
    }

    /** The damage the beam does: armour and enchantments count, as for a blow. */
    public static DamageSource source(ServerLevel level, @Nullable ServerPlayer wearer) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), wearer, wearer);
    }

    /** One strike, from being picked to the dust settling. */
    private static final class Strike implements WeaponTasks.Task {
        final ServerLevel level;
        final ServerPlayer wearer;
        final int x, z;
        final double power;
        final ChunkPos far;
        int age;
        boolean done;
        /** Blocks flung out of the crater, watched so none of them lands in land the wearer can't change. */
        final List<FallingBlockEntity> flung = new ArrayList<>();
        @Nullable GemProtection protection;

        Strike(ServerLevel level, ServerPlayer wearer, int x, int z, double power) {
            this.level = level;
            this.wearer = wearer;
            this.x = x;
            this.z = z;
            this.power = power;
            this.far = new ChunkPos(x >> 4, z >> 4);
            load();
        }

        void load() {
            level.getChunkSource().addRegionTicket(TICKET, far, 3, far);
        }

        boolean loaded() {
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) {
                    ChunkPos pos = new ChunkPos(far.x + dx, far.z + dz);
                    if (level.getChunkSource().getChunkNow(pos.x, pos.z) == null || !level.areEntitiesLoaded(pos.toLong())) return false;
                }
            return true;
        }

        @Override public ServerLevel level() { return level; }

        @Override
        public boolean tick() {
            age++;
            if (!done) {
                if (age % 20 == 0) load();
                if (age < CrownTuning.ORBITAL_CHARGE_TICKS) return false;
                if (!loaded()) {
                    if (age < CrownTuning.ORBITAL_CHARGE_TICKS + CrownTuning.ORBITAL_LOAD_TICKS) return false;
                    // It never loaded: nothing happens, and the cooldown is given back.
                    done = true;
                    PENDING.remove(wearer.getUUID(), this);
                    release();
                    CrownHelper.data(wearer).startCooldown(Ability.TRUE_ORBITAL, CrownHelper.serverTime(wearer), 0);
                    if (wearer.isAlive() && !wearer.hasDisconnected()) {
                        com.hooman.hypercrown.network.ModNetwork.syncTo(wearer);
                        tell(wearer, "unloaded");
                    }
                    return true;
                }
                done = true;
                PENDING.remove(wearer.getUUID(), this);
                protection = new GemProtection(level, wearer);
                Result result = strike(level, wearer, x, z, power, this);
                if (!wearer.hasDisconnected())
                    wearer.displayClientMessage(Component.translatable("message.hypercrown.true_orbital.struck", x, z, result.hit()), true);
                age = 0;
                return false;
            }
            // After the strike: watch what was flung until it lands, then let the target unload.
            watchFlung();
            if (age >= 120 || flung.isEmpty() && age > 2) {
                release();
                return true;
            }
            return false;
        }

        private void watchFlung() {
            for (var it = flung.iterator(); it.hasNext(); ) {
                FallingBlockEntity block = it.next();
                if (block.isRemoved()) {
                    it.remove();
                    continue;
                }
                Vec3 next = block.position().add(block.getDeltaMovement().scale(2));
                if (protection != null && !protection.allows(BlockPos.containing(next), 0)) {
                    block.discard();
                    it.remove();
                }
            }
        }

        @Override
        public void release() {
            level.getChunkSource().removeRegionTicket(TICKET, far, 3, far);
        }
    }

    /** What a strike did: how many it hit (in the beam or the shockwave), and how deep it went. */
    public record Result(int hit, int top, int bottom) {}

    /**
     * The strike itself, at (x, z): the beam from the sky to deepslate, the crater, the molten rock and the shockwave.
     * Public for tests; a {@code strike} task (null in tests) watches the blocks it flings.
     */
    public static Result strike(ServerLevel level, ServerPlayer wearer, int x, int z, double power, @Nullable Object task) {
        Vec3 axis = new Vec3(x + 0.5, 0, z + 0.5);
        // The top: the ground (or water) in the middle, under any leaves; the beam cuts through what is above it.
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        int bottom = bottom(level, x, top, z);
        Vec3 surface = new Vec3(axis.x, top, axis.z);
        double beam = CrownTuning.ORBITAL_BEAM_RADIUS;

        // The beam: everything in it, from the sky down to the bottom, at once.
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        Set<LivingEntity> struck = beam(level, wearer, x, z, bottom, power, budget);
        int hit = struck.size();

        // The blocks: the shaft, the crater and the molten rock.
        List<FallingBlockEntity> flung = carve(level, wearer, x, z, top, bottom);
        if (task instanceof Strike strike) strike.flung.addAll(flung);

        // The shockwave, from the top: thrown and burnt (the gem rules decide who; the beam's own are left alone).
        double shock = CrownTuning.ORBITAL_SHOCK_RADIUS;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(surface, surface).inflate(shock))) {
            if (struck.contains(entity) || entity.position().distanceTo(surface) > shock || !GemTargeting.canAffect(wearer, entity, false)) continue;
            entity.igniteForSeconds(CrownTuning.ORBITAL_BURN_SECONDS);
            hit++;
        }
        StarShockwave.start(level, wearer.getUUID(), wearer, GemTargeting.source(level, wearer), surface.add(0, 0.5, 0), shock,
                CrownTuning.ORBITAL_SHOCK_DAMAGE * power, CrownTuning.ORBITAL_SHOCK_SHOVE, new HashSet<>(struck), budget, false, 2, 0);

        // What everyone near sees and hears: the beam, an impact frame, the ground shaking.
        int visual = CrownTuning.ORBITAL_VISUAL_TICKS;
        CrownVisuals.sendImpact(wearer, Ability.TRUE_ORBITAL, CrownVisuals.MODE_ORBITAL_STRIKE, surface, new Vec3(0, 320, 0),
                (float) shock, visual, top - bottom, (float) CrownTuning.ORBITAL_CRATER_RADIUS, (float) beam);
        float heard = CrownTuning.ORBITAL_HEARD / 16f;
        BlockPos at = BlockPos.containing(surface);
        level.playSound(null, at, ModRegistries.STAR_IMPACT.get(), SoundSource.PLAYERS, heard, 0.55f);
        level.playSound(null, at, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, heard, 0.5f);
        level.playSound(null, at, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, heard * 0.5f, 0.6f);
        level.playSound(null, at, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, heard * 0.5f, 0.5f);
        level.playSound(null, at, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, heard * 0.25f, 0.5f);
        for (ServerPlayer near : level.players()) {
            double d = near.position().distanceTo(surface);
            if (d <= 96) GemActivationHandler.requestShake(near, (int) (40 - d / 4), (float) Mth.clamp(1.4 - d / 80, 0.3, 1.4));
        }
        return new Result(hit, top, bottom);
    }

    /**
     * The beam's blow on everything in it, from the sky down to {@code bottom}: through armour like a blow, players at
     * the full amount (not halved as gem damage to players is), all at once. Returns who it hit.
     */
    public static Set<LivingEntity> beam(ServerLevel level, ServerPlayer wearer, int x, int z, int bottom, double power, GemTargeting.BossBudget budget) {
        double cx = x + 0.5, cz = z + 0.5, beam = CrownTuning.ORBITAL_BEAM_RADIUS;
        DamageSource source = source(level, wearer);
        Set<LivingEntity> struck = new HashSet<>();
        float amount = (float) (HypercrownConfig.TRUE_ORBITAL_DAMAGE.get() * power);
        AABB column = new AABB(cx - beam - 2, bottom - 1, cz - beam - 2, cx + beam + 2, level.getMaxBuildHeight() + 256, cz + beam + 2);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, column)) {
            double across = Math.hypot(entity.getX() - cx, entity.getZ() - cz) - entity.getBbWidth() / 2;
            if (across > beam || !GemTargeting.canAffect(wearer, entity, false)) continue;
            entity.invulnerableTime = 0;
            if (entity instanceof Player) entity.hurt(source, amount);
            else GemTargeting.hurt(entity, source, amount, wearer, budget);
            entity.igniteForSeconds(CrownTuning.ORBITAL_BURN_SECONDS);
            struck.add(entity);
        }
        return struck;
    }

    /** Where the shaft stops: just above the first deepslate down the middle (or anything that can't be broken). */
    public static int bottom(ServerLevel level, int x, int top, int z) {
        int bottom = top;
        for (int y = top - 1; y > level.getMinBuildHeight(); y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (deepslate(state) || state.getDestroySpeed(level, pos) < 0) break;
            bottom = y;
        }
        return bottom;
    }

    private static boolean deepslate(BlockState state) {
        return !state.isAir() && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("deepslate");
    }

    /**
     * Cuts the shaft and the crater, turns their walls to magma with lava at the bottom, flings some of the crater's top
     * blocks out, and sets the rim alight. Returns what was flung.
     */
    private static List<FallingBlockEntity> carve(ServerLevel level, ServerPlayer wearer, int x, int z, int top, int bottom) {
        List<FallingBlockEntity> flung = new ArrayList<>();
        GemTerrain.Session terrain = GemTerrain.begin(level, wearer);
        if (!terrain.enabled()) return flung;
        RandomSource random = level.getRandom();
        double cx = x + 0.5, cz = z + 0.5;
        double beam = CrownTuning.ORBITAL_BEAM_RADIUS, crater = CrownTuning.ORBITAL_CRATER_RADIUS, depth = CrownTuning.ORBITAL_CRATER_DEPTH;
        int r = (int) Math.ceil(crater) + 1, br = (int) Math.ceil(beam) + 1;
        float hard = 100f;
        BlockState magma = Blocks.MAGMA_BLOCK.defaultBlockState(), lava = Blocks.LAVA.defaultBlockState();
        long seed = random.nextLong();

        // The crater's top blocks, flung out (the nearest the middle first, up to ORBITAL_FLUNG): they fly clear, so
        // they are taken out at once rather than queued.
        List<BlockPos> tops = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                double across = Math.hypot(dx, dz);
                if (across <= beam || across > crater * 0.9) continue;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz) - 1;
                tops.add(new BlockPos(x + dx, y, z + dz));
            }
        // Each gets its jitter once: a sort whose order changes between comparisons is refused (and stops the server).
        Map<BlockPos, Double> order = new HashMap<>();
        for (BlockPos pos : tops) order.put(pos, Math.hypot(pos.getX() - x, pos.getZ() - z) + random.nextDouble() * 3);
        tops.sort(Comparator.comparingDouble(order::get));
        for (BlockPos pos : tops) {
            if (flung.size() >= CrownTuning.ORBITAL_FLUNG) break;
            if (random.nextFloat() > 0.6f) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !state.getFluidState().isEmpty() || !terrain.breakable(pos, hard) || !terrain.protection().allows(pos, 0)) continue;
            FallingBlockEntity block = FallingBlockEntity.fall(level, pos, state);
            block.dropItem = false;
            Vec3 out = new Vec3(pos.getX() + 0.5 - cx, 0, pos.getZ() + 0.5 - cz).normalize();
            double speed = 0.5 + random.nextDouble() * 0.7;
            block.setDeltaMovement(out.x * speed, 0.7 + random.nextDouble() * 0.8, out.z * speed);
            block.hurtMarked = true;
            flung.add(block);
        }

        // The shaft: everything in the beam from well above the top (a tree's crown) down to the bottom; its bottom two
        // layers turn to lava.
        for (int y = top + 24; y >= bottom; y--)
            for (int dx = -br; dx <= br; dx++)
                for (int dz = -br; dz <= br; dz++) {
                    if (Math.hypot(dx, dz) > beam) continue;
                    BlockPos pos = new BlockPos(x + dx, y, z + dz);
                    if (y < bottom + 2) {
                        BlockState state = level.getBlockState(pos);
                        if (state.isAir() || terrain.breakable(pos, hard)) terrain.replaceSoft(pos, lava);
                    } else if (!level.getBlockState(pos).isAir()) terrain.remove(pos, hard, false);
                }

        // The crater: a bowl at the top, its rim ragged; everything above it (trees, grass) goes too.
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                double across = Math.hypot(dx, dz);
                if (across <= beam || across > crater + 1) continue;
                double ragged = crater * (0.86 + 0.28 * Mth.frac(((long) (dx * 31 + dz * 977) ^ seed) * 0x9E3779B97F4A7C15L / 1e9));
                if (across > ragged) continue;
                double floor = depth * Math.sqrt(Math.max(0, 1 - (across / ragged) * (across / ragged)));
                int deepest = (int) Math.floor(top - floor);
                for (int y = top + 8; y >= deepest; y--) {
                    BlockPos pos = new BlockPos(x + dx, y, z + dz);
                    if (!level.getBlockState(pos).isAir()) terrain.remove(pos, hard, false);
                }
                // Its floor glows.
                BlockPos below = new BlockPos(x + dx, deepest - 1, z + dz);
                if (random.nextFloat() < 0.55f && terrain.breakable(below, hard)) terrain.replaceSoft(below, magma);
            }

        // The shaft's walls glow all the way down.
        for (int y = top - (int) depth; y >= bottom; y--)
            for (int dx = -br - 1; dx <= br + 1; dx++)
                for (int dz = -br - 1; dz <= br + 1; dz++) {
                    double across = Math.hypot(dx, dz);
                    if (across <= beam || across > beam + 1.3 || random.nextFloat() > 0.7f) continue;
                    BlockPos pos = new BlockPos(x + dx, y, z + dz);
                    if (terrain.breakable(pos, hard)) terrain.replaceSoft(pos, magma);
                }

        // Fire about the rim.
        boolean fire = level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK) || !HypercrownConfig.RESPECT_FIRE_TICK.get();
        if (fire)
            for (int i = 0; i < 40; i++) {
                double angle = random.nextDouble() * Math.PI * 2, distance = crater + 0.5 + random.nextDouble() * 4;
                int fx = Mth.floor(cx + Math.cos(angle) * distance), fz = Mth.floor(cz + Math.sin(angle) * distance);
                BlockPos pos = new BlockPos(fx, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, fx, fz), fz);
                if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP))
                    terrain.replaceSoft(pos, Blocks.FIRE.defaultBlockState());
            }
        return flung;
    }

    /** The server is stopping: nothing carries over. */
    public static void clear() {
        PENDING.clear();
    }
}
