package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** The Apocalyptic Ruby's crown moves: Third Law's equal and opposite throw, and Liftoff's mark, blast and lift. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class RubyMovesTests {
    private RubyMovesTests() {}

    private static ServerPlayer wearer(GameTestHelper helper, int height, String name) {
        ServerLevel level = helper.getLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, height, 0);
        BlockPos base = BlockPos.containing(at);
        ChunkPos chunk = new ChunkPos(base);
        level.setChunkForced(chunk.x, chunk.z, true);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-3, -1, -2), base.offset(3, 3, 8)))
            level.setBlock(pos, pos.getY() == base.getY() - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        ServerPlayer wearer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
        wearer.moveTo(at.x, at.y, at.z, 0, 0); // facing south, along +Z
        wearer.setOnGround(true);
        wearer.setDeltaMovement(Vec3.ZERO);
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.APOCALYPTIC_RUBY, false);
        CrownMoves.unlockAll(crown);
        CrownGems.select(crown, CatastropheGem.APOCALYPTIC_RUBY);
        wearer.setItemSlot(EquipmentSlot.HEAD, crown);
        CrownPlayerData data = CrownHelper.data(wearer);
        for (Ability ability : new Ability[]{Ability.BACKBLAST, Ability.THIRD_LAW, Ability.LIFTOFF}) data.startCooldown(ability, 0, 0);
        data.lastPvpTick = -10_000;
        return wearer;
    }

    private static Husk husk(GameTestHelper helper, ServerPlayer wearer, double ahead) {
        Husk husk = EntityType.HUSK.create(helper.getLevel());
        husk.moveTo(wearer.getX(), wearer.getY(), wearer.getZ() + ahead, 180, 0);
        husk.goalSelector.removeAllGoals(goal -> true);
        husk.targetSelector.removeAllGoals(goal -> true);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        husk.setHealth(200);
        // Its chunk kept ticking: one over a chunk border from the test's own would never move.
        ChunkPos chunk = new ChunkPos(husk.blockPosition());
        helper.getLevel().setChunkForced(chunk.x, chunk.z, true);
        helper.getLevel().addFreshEntity(husk);
        return husk;
    }

    @GameTest(template = "test_floor", batch = "ruby_moves", timeoutTicks = 60)
    public static void thirdLawThrowsYouBackAndGrowsWithSpeed(GameTestHelper helper) {
        helper.assertTrue(CrownMoves.move(CatastropheGem.APOCALYPTIC_RUBY, 0) == Ability.BACKBLAST, "Backblast is not the ruby's first move");
        helper.assertTrue(CrownMoves.move(CatastropheGem.APOCALYPTIC_RUBY, 1) == Ability.THIRD_LAW, "Third Law is not the ruby's second move");
        helper.assertTrue(CrownMoves.move(CatastropheGem.APOCALYPTIC_RUBY, 2) == Ability.LIFTOFF, "Liftoff is not the ruby's third move");
        helper.assertTrue(Ability.byKey("crown_nova") == Ability.BACKBLAST, "a crown saved with Crown Nova doesn't find Backblast");
        ServerPlayer wearer = wearer(helper, 14, "third_law");
        CrownPlayerData data = CrownHelper.data(wearer);
        Husk slow = husk(helper, wearer, 3);
        // At a sprint: the smallest blast, and a throw back at least the minimum.
        RubyMoves.setSpeed(wearer, RubyMoves.THIRD_LAW_SPEED_LOW);
        ActiveAbilities.handle(wearer, Ability.THIRD_LAW, false, false);
        float small = 200 - slow.getHealth();
        helper.assertTrue(small > 0, "Third Law at a sprint didn't hurt what was ahead");
        helper.assertTrue(wearer.getDeltaMovement().z < -RubyMoves.THIRD_LAW_MIN_THROW + 0.01, "Third Law didn't throw the wearer back: " + wearer.getDeltaMovement());
        helper.assertTrue(RubyMoves.protectedLanding(wearer), "Third Law's throw didn't forgive the landing");
        helper.assertTrue(data.remaining(Ability.THIRD_LAW, CrownHelper.serverTime(wearer)) > 0, "Third Law started no cooldown");
        slow.discard();
        // At a full Backblast's speed: a far bigger blast, and a throw back just as fast.
        data.startCooldown(Ability.THIRD_LAW, 0, 0);
        wearer.setDeltaMovement(Vec3.ZERO);
        Husk fast = husk(helper, wearer, 3);
        fast.invulnerableTime = 0;
        RubyMoves.setSpeed(wearer, RubyMoves.THIRD_LAW_SPEED_HIGH);
        ActiveAbilities.handle(wearer, Ability.THIRD_LAW, false, false);
        float big = 200 - fast.getHealth();
        helper.assertTrue(big > small * 4, "a fast Third Law (" + big + ") wasn't far bigger than a slow one (" + small + ")");
        helper.assertTrue(wearer.getDeltaMovement().z < -RubyMoves.THIRD_LAW_SPEED_HIGH * RubyMoves.THIRD_LAW_THROW + 0.01, "a fast Third Law didn't throw the wearer back as fast: " + wearer.getDeltaMovement());
        fast.discard();
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "ruby_moves", timeoutTicks = 80)
    public static void liftoffMarksThenBlastsAndLifts(GameTestHelper helper) {
        ServerPlayer wearer = wearer(helper, 24, "liftoff");
        CrownPlayerData data = CrownHelper.data(wearer);
        // Nothing in reach (straight up into the sky): no mark, no cooldown.
        wearer.setXRot(-90);
        ActiveAbilities.handle(wearer, Ability.LIFTOFF, false, false);
        helper.assertTrue(data.remaining(Ability.LIFTOFF, CrownHelper.serverTime(wearer)) == 0, "a Liftoff with nothing to mark started the cooldown");
        wearer.setXRot(0);
        Husk husk = husk(helper, wearer, 5);
        double startY = husk.getY();
        ActiveAbilities.handle(wearer, Ability.LIFTOFF, false, false);
        helper.assertTrue(data.remaining(Ability.LIFTOFF, CrownHelper.serverTime(wearer)) > 0, "Liftoff started no cooldown");
        helper.assertTrue(RubyMoves.liftoffPending(), "Liftoff marked nothing");
        helper.assertTrue(husk.getHealth() == 200, "Liftoff went off at once, not after its warning");
        helper.runAfterDelay(RubyMoves.LIFTOFF_DELAY + 6, () -> {
            helper.assertTrue(husk.getHealth() < 200, "Liftoff's blast didn't hurt the marked husk");
            helper.assertTrue(husk.getY() > startY + 2, "Liftoff didn't throw the husk up (it rose " + (husk.getY() - startY) + ")");
            husk.discard();
            helper.succeed();
        });
    }
}
