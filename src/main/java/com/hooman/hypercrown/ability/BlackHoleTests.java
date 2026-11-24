package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Black Hole: opens ahead of its wearer, pulls from a reach that widens as it grows, leaves blocks alone until it is grown
 * enough and then eats soft ones but not obsidian, never pulls its wearer, collapses in a blast and gives back what it
 * took; closed early, it goes quietly. The hole is ticked here by hand, a tick at a time.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class BlackHoleTests {
    private BlackHoleTests() {}

    private static ServerPlayer wearer(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 60, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0); // facing south, along +Z
        player.getInventory().clearContent();
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.VOID_EMERALD, false);
        player.setItemSlot(EquipmentSlot.HEAD, crown);
        return player;
    }

    private static Husk husk(GameTestHelper helper, Vec3 at, List<Husk> husks) {
        Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(1, 1, 1));
        husk.moveTo(at.x, at.y, at.z, 0, 0);
        husk.setNoGravity(true);
        husk.setDeltaMovement(Vec3.ZERO);
        husks.add(husk);
        return husk;
    }

    /** How fast a creature is being drawn toward a point. */
    private static double toward(Husk husk, Vec3 center) {
        return husk.getDeltaMovement().dot(center.subtract(husk.position()).normalize());
    }

    private static void tickTo(CrownBlackHole hole, double growth) {
        while (!hole.closed() && hole.growth() < growth) hole.tick();
    }

    /** It grows, pulls from further and further, eats soft blocks once grown enough (not obsidian), collapses, and gives back what it took. */
    @GameTest(template = "test_floor", batch = "black_hole", timeoutTicks = 200)
    public static void blackHoleGrowsPullsAndCollapses(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer wearer = wearer(helper, "hole_maker");
        CrownPlayerData data = CrownHelper.data(wearer);
        List<Husk> husks = new ArrayList<>();
        List<BlockPos> placed = new ArrayList<>();
        Vec3 center = null;
        try {
            helper.assertTrue(CrownMoves.move(CatastropheGem.VOID_EMERALD, 1) == Ability.BLACK_HOLE
                    && CrownGems.source(Ability.BLACK_HOLE) == CatastropheGem.VOID_EMERALD, "Black Hole is not the Void Emerald's second move");
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
            ActiveAbilities.handle(wearer, Ability.BLACK_HOLE, false, false);
            CrownBlackHole hole = CrownBlackHole.openFor(wearer.getUUID());
            helper.assertTrue(hole != null, "no black hole opened");
            center = hole.center();
            Vec3 expected = wearer.getEyePosition().add(0, 0, CrownTuning.HOLE_DISTANCE);
            helper.assertTrue(center.distanceTo(expected) < 0.01, "the hole didn't open " + CrownTuning.HOLE_DISTANCE + " blocks ahead: " + center);
            helper.assertTrue(data.remaining(Ability.BLACK_HOLE, CrownHelper.serverTime(wearer)) > 0, "opening a hole started no cooldown");

            BlockPos middle = BlockPos.containing(center);
            BlockPos soft = middle.offset(2, 0, 0), hard = middle.offset(-2, 0, 0);
            level.setBlockAndUpdate(soft, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(hard, Blocks.OBSIDIAN.defaultBlockState());
            placed.add(soft);
            placed.add(hard);
            Husk near = husk(helper, center.add(0, -1, 3.5), husks);
            Husk far = husk(helper, center.add(0, -1, 12), husks);

            // Small: it pulls the near one, not the far one, and leaves blocks alone.
            hole.tick();
            helper.assertTrue(toward(near, center) > 0.01, "a new hole didn't pull a husk 3.5 blocks away");
            helper.assertTrue(far.getDeltaMovement().lengthSqr() < 1e-6, "a new hole pulled a husk 12 blocks away");
            tickTo(hole, 0.3);
            for (int i = 0; i < 4; i++) GemTerrain.tick(level);
            helper.assertTrue(level.getBlockState(soft).is(Blocks.STONE), "the hole ate blocks before it was grown enough");

            // Grown: it pulls from further, and eats the stone but not the obsidian. Never its wearer.
            far.setDeltaMovement(Vec3.ZERO);
            tickTo(hole, 0.62);
            for (int i = 0; i < 6; i++) GemTerrain.tick(level);
            helper.assertTrue(toward(far, center) > 0.01, "a grown hole didn't pull a husk 12 blocks away (reach " + hole.pullRadius() + ")");
            helper.assertTrue(level.getBlockState(soft).isAir(), "a grown hole didn't eat stone 2 blocks from it (taken " + hole.taken() + ")");
            helper.assertTrue(level.getBlockState(hard).is(Blocks.OBSIDIAN), "the hole ate obsidian");
            helper.assertTrue(wearer.getDeltaMovement().lengthSqr() < 1e-6, "the hole pulled its own wearer");

            // Full grown, it collapses: the blast hurts, and what it took comes back out.
            float before = near.getHealth();
            tickTo(hole, 1.0);
            int guard = 0;
            while (!hole.closed() && guard++ < 200) hole.tick();
            helper.assertTrue(hole.closed(), "the hole never collapsed");
            helper.assertTrue(near.getHealth() < before, "the collapse didn't hurt a husk beside it");
            guard = 0;
            while (!hole.tick() && guard++ < 100) GemTerrain.tick(level);
            helper.assertTrue(CrownBlackHole.openFor(wearer.getUUID()) == null, "a collapsed hole is still open");
            helper.assertFalse(level.getEntitiesOfClass(ItemEntity.class, new AABB(center, center).inflate(3)).isEmpty(),
                    "the hole didn't give back what it swallowed");
        } finally {
            husks.forEach(Husk::discard);
            for (BlockPos pos : placed) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            if (center != null) level.getEntitiesOfClass(ItemEntity.class, new AABB(center, center).inflate(6)).forEach(ItemEntity::discard);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
        }
        helper.succeed();
    }

    /** It follows its wearer; letting go of its key closes it at once and quietly: no blast, the cooldown kept, and no new hole until it is over. */
    @GameTest(template = "test_floor", batch = "black_hole")
    public static void blackHoleClosesQuietly(GameTestHelper helper) {
        ServerPlayer wearer = wearer(helper, "hole_closer");
        CrownPlayerData data = CrownHelper.data(wearer);
        List<Husk> husks = new ArrayList<>();
        try {
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
            ActiveAbilities.handle(wearer, Ability.BLACK_HOLE, false, false);
            CrownBlackHole hole = CrownBlackHole.openFor(wearer.getUUID());
            helper.assertTrue(hole != null, "no black hole opened");
            Husk bystander = husk(helper, hole.center().add(0, -1, 8), husks);
            float before = bystander.getHealth();
            for (int i = 0; i < 20; i++) hole.tick();
            helper.assertTrue(hole.center().distanceTo(CrownBlackHole.inFrontOf(wearer)) < 0.01, "the hole drifted away from in front of a still wearer");

            // It stays in front of its wearer: moved and turned, it follows to the new place ahead of them.
            wearer.moveTo(wearer.getX() + 8, wearer.getY(), wearer.getZ() - 3, -90, 0); // facing east, along +X
            Vec3 ahead = CrownBlackHole.inFrontOf(wearer);
            helper.assertTrue(ahead.distanceTo(wearer.getEyePosition().add(CrownTuning.HOLE_DISTANCE, 0, 0)) < 0.01, "in front of the wearer is not ahead of their eyes");
            hole.tick();
            double firstStep = hole.center().distanceTo(ahead);
            for (int i = 0; i < 20; i++) hole.tick();
            helper.assertTrue(firstStep > 1 && hole.center().distanceTo(ahead) < 0.05,
                    "the hole didn't follow its wearer (after a tick " + firstStep + " away, then " + hole.center().distanceTo(ahead) + ")");
            long cooldown = data.remaining(Ability.BLACK_HOLE, CrownHelper.serverTime(wearer));

            // A press while it is open (a held key's own repeat) leaves it be.
            ActiveAbilities.handle(wearer, Ability.BLACK_HOLE, false, false);
            helper.assertFalse(hole.closed(), "a repeated press of the held key closed the hole");

            // Held: letting go of the key closes it.
            ActiveAbilities.handle(wearer, Ability.BLACK_HOLE, false, true);
            helper.assertTrue(hole.closed() && CrownBlackHole.openFor(wearer.getUUID()) == null, "letting go of the key didn't close the hole");
            helper.assertTrue(bystander.getHealth() == before, "closing the hole early blasted a husk 8 blocks away");
            helper.assertTrue(data.remaining(Ability.BLACK_HOLE, CrownHelper.serverTime(wearer)) == cooldown, "closing the hole changed its cooldown");
            int guard = 0;
            while (!hole.tick() && guard++ < 100) { }
            helper.assertTrue(guard < 100, "a closed hole never finished");

            ActiveAbilities.handle(wearer, Ability.BLACK_HOLE, false, false);
            helper.assertTrue(CrownBlackHole.openFor(wearer.getUUID()) == null, "a new hole opened during the cooldown");
        } finally {
            husks.forEach(Husk::discard);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
        }
        helper.succeed();
    }
}
