package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.ControlRules;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Whiteout, the Frost Topaz's ultimate: a blizzard about the wearer, moving with them, for
 * {@link CrownTuning#WHITEOUT_TICKS} (gathering over the first {@link CrownTuning#WHITEOUT_BUILD_TICKS}).
 *
 * <p>It hurts no one. Inside it, everyone but the wearer and their team sees next to nothing but white: the world washed
 * out to white with only its edges left, fog closing in, snow driving across the view, the howl of the wind (all on their
 * own screens, {@code client.fx.WhiteoutClient}). The wearer sees through it. What it does to the land is real and stays:
 * the ground is buried in snow and water freezes over, and great icicles fall from the storm, mostly near foes, each
 * blasting a small crater or standing where it landed as a spire of ice, throwing what is near out and slowing it. As the
 * storm ends, everyone still in it freezes in place for a moment. The terrain follows the server's terrain rules (and
 * protected places), as the other moves' does.</p>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class Whiteout {
    private Whiteout() {}

    private record Icefall(Vec3 at, long lands, boolean spire) {}

    /** A spire of ice building up where an icicle stood, a layer a tick: its middle {@code height} tall, its sides half that. */
    private static final class Spire {
        final BlockPos base;
        final int height, sides;
        int built;

        Spire(BlockPos base, int height, int sides) {
            this.base = base;
            this.height = height;
            this.sides = sides;
        }
    }

    private static final class Storm {
        final ServerPlayer owner;
        final ServerLevel level;
        final GemTerrain.Session terrain;
        final int visual;
        final RandomSource random;
        long start;
        int snow;
        final List<Icefall> falling = new ArrayList<>();
        final List<Spire> spires = new ArrayList<>();

        Storm(ServerPlayer owner, ServerLevel level, long start, int visual) {
            this.owner = owner;
            this.level = level;
            this.start = start;
            this.visual = visual;
            this.terrain = GemTerrain.begin(level, owner);
            this.random = RandomSource.create(level.getRandom().nextLong());
        }
    }

    private static final Map<UUID, Storm> STORMS = new HashMap<>();
    /** For tests only: a smaller storm (tests run side by side; a full one would bury the others). 0: the real reach. */
    static double testRadius;

    private static double reach() {
        return testRadius > 0 ? testRadius : CrownTuning.WHITEOUT_RADIUS;
    }

    /** Whether this player's storm is raging. */
    public static boolean active(ServerPlayer p) {
        return STORMS.containsKey(p.getUUID());
    }

    /** The key: the storm gathers about them (false if theirs is already raging). */
    public static boolean use(ServerPlayer p) {
        if (STORMS.containsKey(p.getUUID())) return false;
        ServerLevel level = p.serverLevel();
        int visual = CrownVisuals.send(p, Ability.WHITEOUT, CrownVisuals.MODE_WHITEOUT, p.position(), null, (float) CrownTuning.WHITEOUT_RADIUS,
                CrownTuning.WHITEOUT_TICKS + 40, (float) p.getId());
        STORMS.put(p.getUUID(), new Storm(p, level, level.getGameTime(), visual));
        level.playSound(null, p.blockPosition(), ModRegistries.WHITEOUT_RISE.get(), SoundSource.PLAYERS, 6f, 1f);
        return true;
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (STORMS.isEmpty()) return;
        for (Storm s : new ArrayList<>(STORMS.values())) tick(s);
    }

    private static void tick(Storm s) {
        ServerPlayer p = s.owner;
        if (p.isRemoved() || !p.isAlive() || p.level() != s.level || !CrownHelper.has(p, Ability.WHITEOUT)) {
            end(s, false);
            return;
        }
        long now = s.level.getGameTime(), age = now - s.start;
        Vec3 center = p.position();
        if (age % 5 == 0) GemVisuals.move(s.visual, center);
        double radius = reach() * Math.min(1, (age + 10) / (double) (CrownTuning.WHITEOUT_BUILD_TICKS + 10));
        bury(s, center, radius, age);
        build(s);
        if (age >= CrownTuning.WHITEOUT_BUILD_TICKS && age < CrownTuning.WHITEOUT_TICKS - CrownTuning.ICEFALL_FORM_TICKS - CrownTuning.ICEFALL_FALL_TICKS
                && (age - CrownTuning.WHITEOUT_BUILD_TICKS) % CrownTuning.ICEFALL_INTERVAL == 0) {
            int count = CrownTuning.ICEFALL_COUNT + (s.random.nextFloat() < 0.5f ? 1 : 0);
            for (int i = 0; i < count; i++) drop(s, center, radius, now);
        }
        for (Icefall f : new ArrayList<>(s.falling)) {
            if (now < f.lands()) continue;
            s.falling.remove(f);
            land(s, f);
        }
        if (age >= CrownTuning.WHITEOUT_TICKS) {
            freeze(s, center);
            end(s, true);
        }
    }

    // ------------------------------------------------------------------ the land

    /**
     * The snow: each tick a number of columns about the wearer (fewer while it gathers): open ground gets a layer of snow (a
     * second and third near the middle), still water freezes. Up to two thirds of what the move may change; the rest is
     * kept for the icefall.
     */
    private static void bury(Storm s, Vec3 center, double radius, long age) {
        if (!s.terrain.enabled()) return;
        int limit = com.hooman.hypercrown.config.HypercrownConfig.MAX_BLOCKS_PER_ACTIVATION.get() * 2 / 3;
        int tries = (int) (CrownTuning.WHITEOUT_SNOW_PER_TICK * Math.min(1, age / (double) CrownTuning.WHITEOUT_BUILD_TICKS));
        for (int i = 0; i < tries && s.snow < limit; i++) {
            double a = s.random.nextDouble() * Math.PI * 2, r = Math.sqrt(s.random.nextDouble()) * radius;
            int x = Mth.floor(center.x + Math.cos(a) * r), z = Mth.floor(center.z + Math.sin(a) * r);
            if (!s.level.isLoaded(new BlockPos(x, s.level.getMinBuildHeight(), z))) continue;
            BlockPos top = new BlockPos(x, s.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
            BlockPos under = top.below();
            BlockState below = s.level.getBlockState(under), at = s.level.getBlockState(top);
            if (below.getFluidState().is(FluidTags.WATER) && below.getFluidState().isSource() && below.getBlock() == Blocks.WATER) {
                if (s.terrain.replaceSoft(under, Blocks.ICE.defaultBlockState())) s.snow++;
            } else if (at.is(Blocks.SNOW)) {
                int layers = at.getValue(SnowLayerBlock.LAYERS), most = r < radius * 0.35 ? 3 : r < radius * 0.7 ? 2 : 1;
                if (layers < most && s.terrain.replaceSoft(top, at.setValue(SnowLayerBlock.LAYERS, layers + 1))) s.snow++;
            } else if ((at.isAir() || at.canBeReplaced()) && at.getFluidState().isEmpty()
                    && Blocks.SNOW.defaultBlockState().canSurvive(s.level, top)) {
                if (s.terrain.replaceSoft(top, Blocks.SNOW.defaultBlockState())) s.snow++;
            }
        }
    }

    /** A great icicle starts to fall: near a foe most of the time, else anywhere in the storm. */
    private static void drop(Storm s, Vec3 center, double radius, long now) {
        List<LivingEntity> foes = foes(s, center, radius);
        double x, z;
        if (!foes.isEmpty() && s.random.nextFloat() < 0.65f) {
            LivingEntity foe = foes.get(s.random.nextInt(foes.size()));
            double a = s.random.nextDouble() * Math.PI * 2, r = 1 + s.random.nextDouble() * 3;
            x = foe.getX() + Math.cos(a) * r;
            z = foe.getZ() + Math.sin(a) * r;
        } else {
            double a = s.random.nextDouble() * Math.PI * 2, r = Math.sqrt(s.random.nextDouble()) * radius;
            x = center.x + Math.cos(a) * r;
            z = center.z + Math.sin(a) * r;
        }
        if (!s.level.isLoaded(BlockPos.containing(x, center.y, z))) return;
        double y = s.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
        Vec3 at = new Vec3(x, y, z);
        boolean spire = s.random.nextFloat() < 0.45f;
        s.falling.add(new Icefall(at, now + CrownTuning.ICEFALL_FORM_TICKS + CrownTuning.ICEFALL_FALL_TICKS, spire));
        CrownVisuals.send(s.owner, Ability.WHITEOUT, CrownVisuals.MODE_ICEFALL, at, null, spire ? 1f : 0f,
                CrownTuning.ICEFALL_FORM_TICKS + CrownTuning.ICEFALL_FALL_TICKS + 60);
    }

    /**
     * A great icicle lands: it blasts a crater (shattered blocks, by the terrain rules), or it stands where it struck as a
     * spire of packed ice; either way what is near is thrown out and slowed (no harm), and the ground shakes.
     */
    private static void land(Storm s, Icefall f) {
        ServerLevel level = s.level;
        BlockPos base = BlockPos.containing(f.at());
        if (f.spire()) {
            int height = 4 + s.random.nextInt(4);
            s.spires.add(new Spire(base, height, Math.max(1, height / 2 - s.random.nextInt(2))));
            level.playSound(null, base, ModRegistries.ICE_GROW.get(), SoundSource.PLAYERS, 2f, 0.7f);
        } else {
            double r = CrownTuning.ICEFALL_CRATER;
            int ri = (int) Math.ceil(r);
            for (BlockPos pos : BlockPos.betweenClosed(base.offset(-ri, -ri, -ri), base.offset(ri, 1, ri)))
                if (pos.distToCenterSqr(f.at().x, f.at().y + 0.5, f.at().z) <= r * r) s.terrain.remove(pos, 50f, false);
        }
        double reach = CrownTuning.ICEFALL_REACH;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(f.at(), f.at()).inflate(reach),
                e -> e != s.owner && GemTargeting.canAffect(s.owner, e, false))) {
            Vec3 out = e.position().subtract(f.at()).multiply(1, 0, 1);
            if (out.length() > reach) continue;
            out = out.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : out.normalize();
            e.setDeltaMovement(e.getDeltaMovement().add(out.x * CrownTuning.ICEFALL_SHOVE, 0.35, out.z * CrownTuning.ICEFALL_SHOVE));
            e.hurtMarked = true;
            ControlRules.slow(e, 1, CrownTuning.ICEFALL_SLOW_TICKS);
        }
        level.playSound(null, base, ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS, 3f, 0.5f);
        level.playSound(null, base, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.4f, 1.3f);
        level.sendParticles(ParticleTypes.SNOWFLAKE, f.at().x, f.at().y + 0.5, f.at().z, 30, 1.2, 0.6, 1.2, 0.1);
        for (ServerPlayer near : level.players())
            if (near.position().distanceToSqr(f.at()) <= 18 * 18) com.hooman.hypercrown.gem.GemActivationHandler.requestShake(near, 8, 0.45f);
    }

    /** The spires building up: a layer each a tick (the middle, and the sides while they last), from the ground. */
    private static void build(Storm s) {
        for (Spire spire : new ArrayList<>(s.spires)) {
            int i = spire.built++;
            place(s, spire.base.above(i));
            if (i < spire.sides)
                for (int[] side : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) place(s, spire.base.offset(side[0], i, side[1]));
            if (spire.built >= spire.height) s.spires.remove(spire);
        }
    }

    private static void place(Storm s, BlockPos pos) {
        BlockState at = s.level.getBlockState(pos);
        if ((at.isAir() || at.canBeReplaced()) && at.getFluidState().isEmpty()) s.terrain.replaceSoft(pos, Blocks.PACKED_ICE.defaultBlockState());
    }

    /** What the storm may touch: by the gem rules (not the wearer's team), within its reach. */
    private static List<LivingEntity> foes(Storm s, Vec3 center, double radius) {
        return s.level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
                e -> e != s.owner && e.position().distanceToSqr(center) <= radius * radius && GemTargeting.canAffect(s.owner, e, false));
    }

    /** As the storm ends: everyone still inside freezes in place for a moment (a root, by the control rules). */
    private static void freeze(Storm s, Vec3 center) {
        for (LivingEntity e : foes(s, center, reach())) {
            ControlRules.root(e, CrownTuning.WHITEOUT_FREEZE_TICKS);
            e.setTicksFrozen(Math.max(e.getTicksFrozen(), e.getTicksRequiredToFreeze() + 60));
        }
        s.level.playSound(null, s.owner.blockPosition(), ModRegistries.ICE_SHATTER.get(), SoundSource.PLAYERS, 4f, 0.4f);
        s.level.playSound(null, s.owner.blockPosition(), SoundEvents.PLAYER_HURT_FREEZE, SoundSource.PLAYERS, 3f, 0.5f);
    }

    private static void end(Storm s, boolean finished) {
        while (!s.spires.isEmpty()) build(s);
        STORMS.remove(s.owner.getUUID(), s);
        if (!finished) GemVisuals.end(s.level, s.visual);
    }

    /** For tests: the storm, {@code ticks} further on. */
    static void advance(ServerPlayer p, long ticks) {
        Storm s = STORMS.get(p.getUUID());
        if (s != null) s.start -= ticks;
    }

    /** For tests: an icefall lands at once where it is aimed, a crater or a spire. */
    static void icefall(ServerPlayer p, Vec3 at, boolean spire) {
        Storm s = STORMS.get(p.getUUID());
        if (s != null) land(s, new Icefall(at, 0, spire));
    }
}
