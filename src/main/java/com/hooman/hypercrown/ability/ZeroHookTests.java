package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Zero Hook: it is the Frost Topaz's second move; thrown at a husk, the hook hurts it and hauls it in, and the hook's
 * cooldown starts; thrown at a wall it takes hold of the wearer to pull them in, and held as it catches terrain above them
 * it swings them instead, until the key is let go; under the escape lock terrain doesn't hold them and only the short
 * cooldown is spent, as for a miss into the sky; bosses and Wardens are too heavy to haul; and sneaking with a look
 * straight down sets off the wave, which hurts, throws up and slows a husk, on a cooldown of its own. The wearer is a
 * FakePlayer, so its own game (which would move it on the chain) isn't there: what holds it is checked on the server.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class ZeroHookTests {
    private ZeroHookTests() {}

    private static ServerPlayer wearer(GameTestHelper helper, Vec3 at, float pitch) {
        ServerLevel level = helper.getLevel();
        ServerPlayer wearer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "hook"));
        wearer.moveTo(at.x, at.y, at.z, 0, pitch); // facing south
        wearer.setOnGround(true);
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.FROST_TOPAZ, false);
        CrownMoves.unlockAll(crown);
        CrownGems.select(crown, CatastropheGem.FROST_TOPAZ);
        wearer.setItemSlot(EquipmentSlot.HEAD, crown);
        CrownPlayerData data = CrownHelper.data(wearer);
        data.startCooldown(Ability.ZERO_HOOK, 0, 0);
        data.hookWaveReady = 0;
        data.lastPvpTick = -10_000;
        return wearer;
    }

    /**
     * Clears the room a test builds in: 3 blocks either side of {@code ground} across, {@code below} to {@code above} up,
     * {@code z0} to {@code z1} along. Tests run side by side 8 blocks apart across (and batches at once), so each keeps
     * within 3 blocks across and to a height band of its own (the wave reaches only 3 blocks up or down), and its stone,
     * outside the test structure, stays there for a later test given the same spot.
     */
    private static void clear(GameTestHelper helper, Vec3 ground, int below, int above, int z0, int z1) {
        ServerLevel level = helper.getLevel();
        BlockPos base = BlockPos.containing(ground);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-3, below, z0), base.offset(3, above, z1)))
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    }

    private static Husk husk(GameTestHelper helper, Vec3 at) {
        Husk husk = EntityType.HUSK.create(helper.getLevel());
        husk.moveTo(at.x, at.y, at.z, 0, 0);
        // With its AI on (a husk without one doesn't move at all, so couldn't be hauled or thrown), but nothing to do.
        husk.goalSelector.removeAllGoals(goal -> true);
        husk.targetSelector.removeAllGoals(goal -> true);
        // Only the test structure's own chunk is sure to tick its creatures: one standing over a chunk border from it (where
        // that falls depends on where the run puts the test) would be loaded but never move. Its chunk is kept loaded.
        net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos(BlockPos.containing(at));
        helper.getLevel().setChunkForced(chunk.x, chunk.z, true);
        helper.getLevel().addFreshEntity(husk);
        return husk;
    }

    @GameTest(template = "test_floor", batch = "zero_hook", timeoutTicks = 100)
    public static void zeroHookHaulsACreatureIn(GameTestHelper helper) {
        // On a stone walk above the test's own little floor, with room in front.
        Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, 12, 0);
        clear(helper, ground, -1, 3, -2, 14);
        for (int z = -1; z <= 13; z++)
            for (int x = -1; x <= 1; x++)
                helper.getLevel().setBlockAndUpdate(BlockPos.containing(ground).offset(x, -1, z), Blocks.STONE.defaultBlockState());
        helper.assertTrue(CrownMoves.move(CatastropheGem.FROST_TOPAZ, 1) == Ability.ZERO_HOOK, "Zero Hook is not the Frost Topaz's second move");
        ServerPlayer wearer = wearer(helper, ground, 0);
        Husk husk = husk(helper, ground.add(0, 0, 10));
        float before = husk.getHealth();
        CrownPlayerData data = CrownHelper.data(wearer);
        helper.startSequence()
                .thenIdle(5) // the husk's chunk ticking first, or it is never hauled
                .thenExecute(() -> {
                    long thrown = CrownHelper.serverTime(wearer);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                    helper.assertTrue(ZeroHook.out(wearer), "the hook wasn't thrown");
                    helper.assertTrue(data.remaining(Ability.ZERO_HOOK, thrown) > 20, "throwing the hook didn't start its cooldown");
                })
                .thenIdle(CrownTuning.HOOK_PULL_TICKS + 8)
                .thenExecute(() -> {
                    helper.assertTrue(husk.getHealth() < before, "the hook didn't hurt the husk");
                    helper.assertTrue(husk.position().distanceTo(wearer.position()) < 5, "the husk wasn't hauled in: " + husk.position().distanceTo(wearer.position()));
                    helper.assertFalse(ZeroHook.out(wearer), "the hook didn't come back");
                    husk.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "zero_hook", timeoutTicks = 120)
    public static void zeroHookPullsSwingsAndMisses(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, 20, 0);
        clear(helper, ground, -4, 8, -2, 10);
        ServerPlayer wearer = wearer(helper, ground, 0);
        CrownPlayerData data = CrownHelper.data(wearer);
        BlockPos wall = BlockPos.containing(ground).offset(0, 0, 9);
        for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-3, -3, 0), wall.offset(3, 6, 0)))
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        // A tap at the wall: the chain pulls the wearer in.
        ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
        ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, true);
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.holding(wearer) == ZeroHook.PULL, "a tap at a wall didn't pull the wearer in");
                    helper.assertTrue(ZeroHook.anchor(wearer).z > wall.getZ() - 0.1, "the hook held somewhere else: " + ZeroHook.anchor(wearer));
                })
                .thenIdle(25) // stood still (nothing moves a fake player), it gives up
                .thenExecute(() -> {
                    helper.assertFalse(ZeroHook.out(wearer), "the pull never let go");
                    // Held as it catches terrain above them: a swing, until the key is let go.
                    data.startCooldown(Ability.ZERO_HOOK, 0, 0);
                    wearer.moveTo(ground.x, ground.y, ground.z, 0, -25);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                })
                .thenIdle(CrownTuning.HOOK_HOLD_TICKS + 2)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.holding(wearer) == ZeroHook.SWING, "holding the key as it caught terrain above didn't swing");
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, true);
                    helper.assertFalse(ZeroHook.out(wearer), "letting go of the key didn't end the swing");
                    // Under the escape lock, terrain doesn't hold them: only the short cooldown.
                    data.startCooldown(Ability.ZERO_HOOK, 0, 0);
                    wearer.moveTo(ground.x, ground.y, ground.z, 0, 0);
                    data.lastPvpTick = CrownHelper.serverTime(wearer);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                })
                .thenIdle(CrownTuning.HOOK_HOLD_TICKS + 2)
                .thenExecute(() -> {
                    long now = CrownHelper.serverTime(wearer);
                    helper.assertTrue(ZeroHook.holding(wearer) == ZeroHook.LET_GO, "the escape lock let the hook pull the wearer");
                    long left = data.remaining(Ability.ZERO_HOOK, now);
                    helper.assertTrue(left > 0 && left <= 20, "under the escape lock the cooldown was " + left);
                    data.lastPvpTick = -10_000;
                    // A miss (into the sky): back it comes, and only the short cooldown.
                    data.startCooldown(Ability.ZERO_HOOK, 0, 0);
                    wearer.moveTo(ground.x, ground.y, ground.z, 0, -90);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    long left = data.remaining(Ability.ZERO_HOOK, CrownHelper.serverTime(wearer));
                    helper.assertFalse(ZeroHook.out(wearer), "a miss didn't come back");
                    helper.assertTrue(left <= 20, "a miss spent " + left + " ticks of cooldown");
                    // Too heavy to haul: bosses, and Wardens.
                    helper.assertTrue(ZeroHook.heavy(EntityType.WARDEN.create(level)), "a Warden could be hauled");
                    helper.assertTrue(ZeroHook.heavy(EntityType.WITHER.create(level)), "a Wither could be hauled");
                    helper.assertFalse(ZeroHook.heavy(EntityType.HUSK.create(level)), "a husk was too heavy");
                })
                .thenSucceed();
    }

    /** A floor of stone {@code height} blocks up, 7 by 11, for the dives; the ground's top is at the returned height. */
    private static Vec3 floor(GameTestHelper helper, int height) {
        Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, height, 0);
        clear(helper, ground, -1, 10, -6, 6);
        for (int z = -5; z <= 5; z++)
            for (int x = -3; x <= 3; x++)
                helper.getLevel().setBlockAndUpdate(BlockPos.containing(ground).offset(x, -1, z), Blocks.STONE.defaultBlockState());
        return ground;
    }

    /** The wearer, up in the air above the floor, looking straight down. */
    private static ServerPlayer above(GameTestHelper helper, Vec3 ground, double height) {
        ServerPlayer wearer = wearer(helper, ground.add(0, height, 0), 90);
        wearer.setOnGround(false);
        return wearer;
    }

    /** Where the wearer's own game would have taken them by now: down on the ground. */
    private static void landed(ServerPlayer wearer, Vec3 ground) {
        wearer.moveTo(ground.x, ground.y, ground.z, 0, 90);
        wearer.setOnGround(true);
    }

    @GameTest(template = "test_floor", batch = "zero_hook_slam", timeoutTicks = 100)
    public static void zeroHookSlamsFromAbove(GameTestHelper helper) {
        Vec3 ground = floor(helper, 40);
        ServerPlayer wearer = above(helper, ground, 8);
        CrownPlayerData data = CrownHelper.data(wearer);
        Husk husk = husk(helper, ground.add(2, 0, 3));
        float before = husk.getHealth();
        double[] highest = {husk.getY()};
        long[] thrown = new long[1];
        // Further from higher up; hurting most at the middle.
        helper.assertTrue(ZeroHook.waveRadius(CrownTuning.SLAM_MIN_DROP) == CrownTuning.WAVE_RADIUS
                && ZeroHook.waveRadius(CrownTuning.WAVE_BIG_DROP + 20) == CrownTuning.WAVE_BIG_RADIUS
                && ZeroHook.waveRadius(12) > ZeroHook.waveRadius(4), "the wave's reach doesn't grow with the drop");
        helper.assertTrue(ZeroHook.waveDamage(0, 10) == CrownTuning.WAVE_DAMAGE && ZeroHook.waveDamage(10, 10) == CrownTuning.WAVE_EDGE_DAMAGE
                && ZeroHook.waveDamage(3, 10) > ZeroHook.waveDamage(7, 10), "the wave doesn't hurt most at the middle");
        helper.onEachTick(() -> highest[0] = Math.max(highest[0], husk.getY()));
        helper.startSequence()
                .thenIdle(5) // the husk's chunk ticking first, or the wave can't move it
                .thenExecute(() -> {
                    wearer.moveTo(ground.x, ground.y + 8, ground.z, 0, 90);
                    wearer.setOnGround(false);
                    thrown[0] = CrownHelper.serverTime(wearer);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, true, false);
                    helper.assertTrue(ZeroHook.out(wearer), "sneaking and looking down from up high didn't throw the hook");
                    helper.assertTrue(data.hookWaveReady <= thrown[0], "the wave went off before they landed");
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.holding(wearer) == ZeroHook.DIVE, "hooking the ground far below didn't dive them: " + ZeroHook.holding(wearer));
                    helper.assertTrue(husk.getHealth() == before, "the wave went off before they landed");
                    landed(wearer, ground);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    long now = CrownHelper.serverTime(wearer);
                    helper.assertFalse(ZeroHook.out(wearer), "landing didn't end the dive");
                    helper.assertTrue(data.hookWaveReady > now, "landing from a sneaking dive didn't set off the wave (on its own cooldown)");
                    helper.assertTrue(data.remaining(Ability.ZERO_HOOK, now) == 0, "the slam spent the hook's cooldown too");
                })
                .thenIdle(CrownTuning.WAVE_TICKS + 4)
                .thenExecute(() -> {
                    helper.assertTrue(husk.getHealth() < before, "the wave didn't hurt the husk");
                    MobEffectInstance slow = husk.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    helper.assertTrue(slow != null && slow.getAmplifier() == CrownTuning.WAVE_SLOW_AMPLIFIER, "the wave didn't slow the husk: " + slow);
                    helper.assertTrue(highest[0] > ground.y + 1, "the wave didn't throw the husk up (it rose to " + (highest[0] - ground.y) + ")");
                    husk.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "zero_hook_dive", timeoutTicks = 140)
    public static void zeroHookSlamNeedsHeightAndASneak(GameTestHelper helper) {
        Vec3 ground = floor(helper, 60);
        ServerPlayer wearer = above(helper, ground, 8);
        CrownPlayerData data = CrownHelper.data(wearer);
        // Not sneaking: a dive down to the ground, and no wave.
        ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
        helper.startSequence()
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.holding(wearer) == ZeroHook.DIVE, "hooking the ground far below didn't dive them");
                    landed(wearer, ground);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    long now = CrownHelper.serverTime(wearer);
                    helper.assertFalse(ZeroHook.out(wearer), "landing didn't end the dive");
                    helper.assertTrue(data.hookWaveReady <= now, "a dive without sneaking set off the wave");
                    helper.assertTrue(data.remaining(Ability.ZERO_HOOK, now) > 20, "a plain dive didn't spend the hook's cooldown");
                    // Sneaking only after it was thrown: it still slams.
                    data.startCooldown(Ability.ZERO_HOOK, 0, 0);
                    wearer.moveTo(ground.x, ground.y + 8, ground.z, 0, 90);
                    wearer.setOnGround(false);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.holding(wearer) == ZeroHook.DIVE, "the second dive didn't dive them");
                    wearer.setShiftKeyDown(true);
                })
                .thenIdle(1)
                .thenExecute(() -> landed(wearer, ground))
                .thenIdle(2)
                .thenExecute(() -> {
                    long now = CrownHelper.serverTime(wearer);
                    helper.assertTrue(data.hookWaveReady > now, "sneaking during the dive didn't slam when they landed");
                    // On the ground already, sneaking and looking down: no wave, only the short cooldown.
                    data.hookWaveReady = 0;
                    data.startCooldown(Ability.ZERO_HOOK, 0, 0);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, true, false);
                })
                .thenIdle(6)
                .thenExecute(() -> {
                    long now = CrownHelper.serverTime(wearer);
                    helper.assertFalse(ZeroHook.out(wearer), "the hook at their feet didn't come back");
                    helper.assertTrue(data.hookWaveReady == 0, "sneaking on the ground set off the wave");
                    long left = data.remaining(Ability.ZERO_HOOK, now);
                    helper.assertTrue(left > 0 && left <= 20, "a hook at their feet spent " + left + " ticks of cooldown");
                    wearer.setShiftKeyDown(false);
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "zero_hook_throws", timeoutTicks = 100)
    public static void zeroHookHasTwoThrows(GameTestHelper helper) {
        Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, 150, 0);
        ServerPlayer wearer = wearer(helper, ground, -90); // straight up, into the sky: a miss
        CrownPlayerData data = CrownHelper.data(wearer);
        data.hookSpareReady = 0;
        ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
        long now = CrownHelper.serverTime(wearer);
        helper.assertTrue(ZeroHook.out(wearer), "the first throw wasn't thrown");
        helper.assertTrue(data.remaining(Ability.ZERO_HOOK, now) > 0 && ZeroHook.spareLeft(data, now) == 0, "the first throw didn't spend the first's cooldown alone");
        helper.startSequence()
                .thenIdle(12)
                .thenExecute(() -> {
                    long t = CrownHelper.serverTime(wearer);
                    helper.assertFalse(ZeroHook.out(wearer), "the miss didn't come back");
                    helper.assertTrue(data.remaining(Ability.ZERO_HOOK, t) > 0, "the first throw was ready again too soon");
                    // The first still cooling: the second is thrown.
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                    helper.assertTrue(ZeroHook.out(wearer), "the second throw wasn't thrown while the first was cooling down");
                    helper.assertTrue(ZeroHook.spareLeft(data, t) > 0, "the second throw didn't spend its own cooldown");
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    long t = CrownHelper.serverTime(wearer);
                    helper.assertFalse(ZeroHook.out(wearer), "the second miss didn't come back");
                    // Both cooling: no third.
                    data.startCooldown(Ability.ZERO_HOOK, t, 100);
                    data.hookSpareReady = t + 100;
                    helper.assertTrue(ZeroHook.nextThrow(data, t) > 0, "a throw counted as ready with both cooling down");
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                    helper.assertFalse(ZeroHook.out(wearer), "a third throw was thrown with both cooling down");
                    data.hookSpareReady = 0;
                    helper.assertTrue(ZeroHook.nextThrow(data, t) == 0, "a throw back didn't count as ready");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "zero_hook_snap", timeoutTicks = 100)
    public static void zeroHookSnapsWhenStuck(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, 170, 0);
        clear(helper, ground, -2, 6, -2, 9);
        BlockPos wall = BlockPos.containing(ground).offset(0, 0, 9);
        for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-3, -2, 0), wall.offset(3, 6, 0)))
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        // Hanging in the air (nothing under them), held where they are: pulled at the wall, they never come nearer.
        ServerPlayer wearer = wearer(helper, ground, 0);
        wearer.setOnGround(false);
        ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
        ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, true);
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> helper.assertTrue(ZeroHook.holding(wearer) == ZeroHook.PULL, "the hook didn't pull the wearer at the wall"))
                .thenIdle(CrownTuning.HOOK_STRAIN_AFTER + CrownTuning.HOOK_SNAP_STRAIN + 2)
                .thenExecute(() -> {
                    helper.assertFalse(ZeroHook.out(wearer), "pulled against what wouldn't give, the chain held on");
                    helper.assertTrue(ZeroHook.snapped(wearer), "the hook let go, but it didn't snap");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "zero_hook_tap", timeoutTicks = 100)
    public static void zeroHookTapPullsEvenAtACloseWall(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, 125, 0);
        clear(helper, ground, -2, 8, -2, 6);
        BlockPos wall = BlockPos.containing(ground).offset(0, 0, 4);
        for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-3, -2, 0), wall.offset(3, 7, 0)))
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        // The wall above them, close: the hook gets there in a tick, before a tap's key is up. It waits for the hold.
        ServerPlayer wearer = wearer(helper, ground, -30);
        ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.out(wearer) && ZeroHook.holding(wearer) == ZeroHook.LET_GO,
                            "the hook decided before the hold could count: " + ZeroHook.holding(wearer));
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, true); // the tap's key up
                })
                .thenIdle(2)
                .thenExecute(() -> helper.assertTrue(ZeroHook.holding(wearer) == ZeroHook.PULL,
                        "a tap at a close wall above didn't pull: " + ZeroHook.holding(wearer)))
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "zero_hook_low", timeoutTicks = 100)
    public static void zeroHookSlamNeedsMoreThanFiveBlocks(GameTestHelper helper) {
        Vec3 ground = floor(helper, 85);
        ServerPlayer wearer = above(helper, ground, CrownTuning.SLAM_MIN_DROP - 1);
        CrownPlayerData data = CrownHelper.data(wearer);
        ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, true, false);
        helper.startSequence()
                .thenIdle(CrownTuning.HOOK_HOLD_TICKS + 2)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.holding(wearer) == ZeroHook.DIVE, "a short dive didn't dive them: " + ZeroHook.holding(wearer));
                    landed(wearer, ground);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    long now = CrownHelper.serverTime(wearer);
                    helper.assertFalse(ZeroHook.out(wearer), "landing didn't end the short dive");
                    helper.assertTrue(data.hookWaveReady <= now, "a slam went off from " + (CrownTuning.SLAM_MIN_DROP - 1) + " blocks up");
                    helper.assertTrue(data.remaining(Ability.ZERO_HOOK, now) > 20, "a dive too low to slam didn't spend the hook's cooldown");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "zero_hook_cone", timeoutTicks = 120)
    public static void zeroHookSlamsFromTheSideInACone(GameTestHelper helper) {
        // A long floor: they hook the ground well ahead and below, land, and the wave runs on ahead of them.
        Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, 105, 0);
        clear(helper, ground, -1, 13, -13, 13);
        for (int z = -12; z <= 12; z++)
            for (int x = -3; x <= 3; x++)
                helper.getLevel().setBlockAndUpdate(BlockPos.containing(ground).offset(x, -1, z), Blocks.STONE.defaultBlockState());
        ServerPlayer wearer = wearer(helper, ground.add(0, 10, -10), 50);
        wearer.setOnGround(false);
        CrownPlayerData data = CrownHelper.data(wearer);
        Husk ahead = husk(helper, ground.add(0, 0, 5)), behind = husk(helper, ground.add(0, 0, -4));
        float aheadBefore = ahead.getHealth(), behindBefore = behind.getHealth();
        helper.assertTrue(ZeroHook.inCone(new Vec3(0, 0, 5), new Vec3(0, 0, 1)) && !ZeroHook.inCone(new Vec3(0, 0, -4), new Vec3(0, 0, 1))
                && !ZeroHook.inCone(new Vec3(5, 0, 2), new Vec3(0, 0, 1)), "the cone isn't " + CrownTuning.CONE_DEGREES + " degrees wide ahead");
        helper.assertTrue(ZeroHook.coneRadius(10) > ZeroHook.waveRadius(10), "the cone doesn't reach further than the ring");
        Vec3 way = ZeroHook.coneWay(new Vec3(0, 10, -10), new Vec3(0, 0, 0), new Vec3(1, 0, 0));
        helper.assertTrue(way.z > 0.99, "the cone doesn't run on the way they came down: " + way);
        double[] landAt = new double[3];
        ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, true, false);
        helper.startSequence()
                .thenIdle(CrownTuning.HOOK_HOLD_TICKS + 3)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.holding(wearer) == ZeroHook.DIVE, "hooking the ground far below and ahead didn't take them down to it: "
                            + ZeroHook.holding(wearer));
                    Vec3 anchor = ZeroHook.anchor(wearer);
                    landAt[0] = anchor.x;
                    landAt[1] = anchor.y;
                    landAt[2] = anchor.z;
                    wearer.moveTo(anchor.x, anchor.y, anchor.z, 0, 50);
                    wearer.setOnGround(true);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    long now = CrownHelper.serverTime(wearer);
                    helper.assertFalse(ZeroHook.out(wearer), "landing didn't end the dive");
                    helper.assertTrue(data.hookWaveReady > now, "a sneaking dive from the side didn't slam");
                })
                .thenIdle(Math.round(CrownTuning.WAVE_TICKS * 14.4f / 8) + 4)
                .thenExecute(() -> {
                    helper.assertTrue(ahead.getHealth() < aheadBefore, "the cone didn't hurt the husk ahead (landed at z " + (landAt[2] - ground.z) + ")");
                    helper.assertTrue(behind.getHealth() == behindBefore, "the cone hurt the husk behind them");
                    ahead.discard();
                    behind.discard();
                })
                .thenSucceed();
    }

    /** A husk up in the air ahead (held there, as if knocked up), 6 up and 8 out, and the wearer on a floor looking at it. */
    private static Husk airborneHusk(GameTestHelper helper, Vec3 ground, boolean floor) {
        if (floor) {
            clear(helper, ground, -1, 10, -2, 14);
            for (int z = -1; z <= 13; z++)
                for (int x = -3; x <= 3; x++)
                    helper.getLevel().setBlockAndUpdate(BlockPos.containing(ground).offset(x, -1, z), Blocks.STONE.defaultBlockState());
        }
        // Swung about, it goes into the chunks around: kept loaded and ticking too.
        net.minecraft.world.level.ChunkPos middle = new net.minecraft.world.level.ChunkPos(BlockPos.containing(ground));
        for (int cx = -2; cx <= 2; cx++)
            for (int cz = -2; cz <= 2; cz++)
                helper.getLevel().setChunkForced(middle.x + cx, middle.z + cz, true);
        Husk husk = husk(helper, ground.add(0, 6, 8));
        husk.setNoGravity(true);
        return husk;
    }

    private static float pitchAt(Husk husk, Vec3 ground) {
        double dy = husk.getY() + husk.getBbHeight() * 0.5 - (ground.y + 1.62);
        return (float) -Math.toDegrees(Math.atan2(dy, 8));
    }

    /** Clears creatures left at this spot by an earlier batch (one in the way would catch the hook). */
    private static void clearOthers(GameTestHelper helper, Vec3 ground, Husk keep) {
        for (net.minecraft.world.entity.LivingEntity other : helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                new net.minecraft.world.phys.AABB(ground, ground).inflate(4, 0, 4).expandTowards(0, 12, 12)))
            if (other != keep && !(other instanceof net.minecraft.world.entity.player.Player)) other.discard();
    }

    @GameTest(template = "test_floor", batch = "zero_hook_catch", timeoutTicks = 120)
    public static void zeroHookCatchInTheAirWaitsThenHauls(GameTestHelper helper) {
        Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, 145, 0);
        Husk husk = airborneHusk(helper, ground, true);
        ServerPlayer wearer = wearer(helper, ground, pitchAt(husk, ground));
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    clearOthers(helper, ground, husk);
                    helper.assertTrue(ZeroHook.airborne(husk), "a husk 6 blocks up didn't count as in the air");
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, true); // a tap
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.catching(wearer), "a husk caught in the air didn't wait on the key: " + ZeroHook.holding(wearer));
                    helper.assertTrue(husk.position().distanceTo(wearer.position()) > 7, "the husk was hauled in before the window was out");
                    husk.setNoGravity(false); // let go of where the test held it, as anything knocked up falls
                })
                .thenIdle(CrownTuning.CATCH_TICKS + CrownTuning.HOOK_PULL_TICKS + 4)
                .thenExecute(() -> {
                    helper.assertFalse(ZeroHook.catching(wearer) || ZeroHook.reeling(wearer), "the catch never ended");
                    helper.assertTrue(husk.position().distanceTo(wearer.position()) < 5, "not taken up, the husk wasn't hauled in: "
                            + husk.position().distanceTo(wearer.position()));
                    helper.assertTrue(CrownHelper.data(wearer).hookWaveReady == 0, "a haul spent the slam's cooldown");
                    husk.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "zero_hook_reel", timeoutTicks = 140)
    public static void zeroHookReelAndALookDownSlams(GameTestHelper helper) {
        Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, 225, 0);
        Husk husk = airborneHusk(helper, ground, true);
        float pitch = pitchAt(husk, ground);
        ServerPlayer wearer = wearer(helper, ground, pitch);
        CrownPlayerData data = CrownHelper.data(wearer);
        double[] caught = new double[1], lowest = {husk.getY()};
        helper.onEachTick(() -> lowest[0] = Math.min(lowest[0], husk.getY()));
        helper.assertTrue(ZeroHook.flingDamage(CrownTuning.FLING_NEAR) == CrownTuning.FLING_DAMAGE && ZeroHook.flingDamage(100) == CrownTuning.FLING_MAX
                && ZeroHook.flingDamage(12) > ZeroHook.flingDamage(6), "a slam further out doesn't hurt more");
        helper.assertTrue(ZeroHook.reelOut(3, 10) > ZeroHook.reelOut(1, 10) && ZeroHook.reelOut(CrownTuning.REEL_TOP_SPEED, 10) > CrownTuning.REEL_MAX,
                "a fast swing doesn't throw it out faster than the reel draws it in");
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    clearOthers(helper, ground, husk);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, true);
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.catching(wearer), "the husk in the air wasn't caught");
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false); // pressed again, and held
                    helper.assertTrue(ZeroHook.reeling(wearer), "pressing again in the window didn't take up the reel");
                    caught[0] = ZeroHook.reelLength(wearer);
                    husk.setNoGravity(false);
                })
                .thenIdle(CrownTuning.REEL_FREEZE_TICKS - 2)
                .thenExecute(() -> helper.assertTrue(Math.abs(ZeroHook.reelLength(wearer) - caught[0]) < 0.6,
                        "the hook didn't freeze first: " + caught[0] + " to " + ZeroHook.reelLength(wearer)))
                .thenIdle(8)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.reeling(wearer), "the reel ended by itself (" + ZeroHook.reelLength(wearer) + ")");
                    helper.assertTrue(ZeroHook.reelLength(wearer) < caught[0], "the reel didn't draw it in");
                    helper.assertTrue(data.hookWaveReady == 0, "it slammed before they looked down");
                    wearer.setXRot(85); // a look down
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    long now = CrownHelper.serverTime(wearer);
                    helper.assertFalse(ZeroHook.out(wearer), "the slam never ended the reel");
                    helper.assertTrue(data.hookWaveReady > now, "looking down didn't slam the husk (it got down to " + (lowest[0] - ground.y) + ")");
                    helper.assertTrue(lowest[0] < ground.y + 0.5, "the husk wasn't brought down to the ground: " + (lowest[0] - ground.y));
                    husk.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "zero_hook_spin", timeoutTicks = 140)
    public static void zeroHookSwungOutTooFarSnaps(GameTestHelper helper) {
        Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, 245, 0);
        Husk husk = airborneHusk(helper, ground, false);
        ServerPlayer wearer = wearer(helper, ground, pitchAt(husk, ground));
        boolean[] spinning = {false};
        double[] longest = {0};
        helper.onEachTick(() -> {
            if (!spinning[0]) return;
            wearer.setYRot(wearer.getYRot() + 30); // spun round as fast as they can turn
            wearer.setXRot(-10);
            longest[0] = Math.max(longest[0], ZeroHook.reelLength(wearer));
        });
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    clearOthers(helper, ground, husk);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, true);
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.catching(wearer), "the husk in the air wasn't caught");
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                    husk.setNoGravity(false);
                    spinning[0] = true;
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    spinning[0] = false;
                    helper.assertFalse(ZeroHook.out(wearer), "spun round and round, the chain never snapped (longest " + longest[0] + ")");
                    helper.assertTrue(ZeroHook.snapped(wearer), "the reel ended, but the chain didn't snap (longest " + longest[0] + ")");
                    helper.assertTrue(CrownHelper.data(wearer).hookWaveReady == 0, "a snapped chain spent the slam's cooldown");
                    husk.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "zero_hook_whip", timeoutTicks = 120)
    public static void zeroHookReelFollowsLaterFurtherOut(GameTestHelper helper) {
        Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, 60, 0);
        Husk husk = airborneHusk(helper, ground, false);
        ServerPlayer wearer = wearer(helper, ground, pitchAt(husk, ground));
        Vec3[] before = new Vec3[1];
        helper.assertTrue(ZeroHook.lag(16) > ZeroHook.lag(8) && ZeroHook.lag(8) >= 2, "the reel's lag doesn't grow with the chain");
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    clearOthers(helper, ground, husk);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, true);
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(ZeroHook.catching(wearer), "the husk in the air wasn't caught");
                    ActiveAbilities.handle(wearer, Ability.ZERO_HOOK, false, false);
                })
                .thenIdle(CrownTuning.REEL_FREEZE_TICKS + 4)
                .thenExecute(() -> {
                    before[0] = husk.position();
                    wearer.setYRot(wearer.getYRot() + 60); // a quick turn
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    Vec3 moved = husk.position().subtract(before[0]);
                    helper.assertTrue(moved.horizontalDistance() < 0.6, "8 blocks out, the husk followed the turn at once: "
                            + moved.horizontalDistance());
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    Vec3 off = husk.position().subtract(wearer.position());
                    Vec3 look = wearer.getLookAngle();
                    double angle = Math.toDegrees(Math.acos(Mth.clamp(off.multiply(1, 0, 1).normalize().dot(look.multiply(1, 0, 1).normalize()), -1, 1)));
                    helper.assertTrue(angle < 30, "the husk never came round after the turn: " + angle + "°");
                    husk.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "zero_hook_lock", timeoutTicks = 40)
    public static void zeroHookUnderTheLockOnlyGoesTowardAFight(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, 195, 0);
        ServerPlayer wearer = wearer(helper, at, 0);
        ServerPlayer foe = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "foe"));
        foe.moveTo(at.x, at.y, at.z + 6, 0, 0);
        foe.setHealth(foe.getMaxHealth());
        java.util.List<ServerPlayer> players = java.util.List.of(wearer, foe);
        helper.assertTrue(ZeroHook.towardFight(wearer, at.add(0, 1, 9), players), "a hook by the player they fight was refused");
        helper.assertFalse(ZeroHook.towardFight(wearer, at.add(0, 1, -20), players), "a hook away from the fight was let through");
        helper.assertFalse(ZeroHook.towardFight(wearer, at.add(0, 1, 9), java.util.List.of(wearer)), "a hook with nobody near counted as toward a fight");
        foe.moveTo(at.x, at.y, at.z + 30, 0, 0);
        helper.assertFalse(ZeroHook.towardFight(wearer, at.add(0, 1, 28), players), "a player 30 blocks off counted as a fight nearby");
        // Along flat ground, a long pull slides; a short one, one from the air or up a cliff doesn't.
        helper.assertTrue(ZeroHook.slides(true, new Vec3(0, 0, 12)), "a long pull along flat ground didn't slide");
        helper.assertFalse(ZeroHook.slides(true, new Vec3(0, 0, 5)), "a short pull slid");
        helper.assertFalse(ZeroHook.slides(false, new Vec3(0, 0, 12)), "a pull from the air slid");
        helper.assertFalse(ZeroHook.slides(true, new Vec3(0, 6, 12)), "a pull up a cliff slid");
        helper.succeed();
    }
}
