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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Whiteout: the storm rages about the wearer, buries the ground in snow, its icefall throws and slows but never hurts, and it ends in a freeze. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class WhiteoutTests {
    private WhiteoutTests() {}

    @GameTest(template = "test_floor", batch = "whiteout", timeoutTicks = 160)
    public static void whiteoutBuriesThrowsAndFreezesButNeverHurts(GameTestHelper helper) {
        helper.assertTrue(CrownMoves.move(CatastropheGem.FROST_TOPAZ, 3) == Ability.WHITEOUT, "Whiteout is not the Frost Topaz's fourth move");
        helper.assertTrue(Ability.WHITEOUT.ultimate(), "Whiteout is not an ultimate");
        ServerLevel level = helper.getLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, 180, 0);
        BlockPos base = BlockPos.containing(at);
        ChunkPos chunk = new ChunkPos(base);
        level.setChunkForced(chunk.x, chunk.z, true);
        // A stone floor three blocks either side, open sky above it.
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-3, -2, -3), base.offset(3, 6, 3)))
            level.setBlock(pos, pos.getY() < base.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        ServerPlayer wearer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "whiteout"));
        wearer.moveTo(at.x, at.y, at.z, 0, 0);
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.FROST_TOPAZ, false);
        CrownMoves.unlockAll(crown);
        CrownGems.select(crown, CatastropheGem.FROST_TOPAZ);
        wearer.setItemSlot(EquipmentSlot.HEAD, crown);
        CrownPlayerData data = CrownHelper.data(wearer);
        data.startCooldown(Ability.WHITEOUT, 0, 0);
        data.lastPvpTick = -10_000;
        Husk husk = EntityType.HUSK.create(level);
        husk.moveTo(at.x + 2, at.y, at.z + 1, 0, 0);
        // Its own chunk kept loaded too (it can stand over a chunk border from the test's, where it would never move).
        ChunkPos huskChunk = new ChunkPos(husk.blockPosition());
        level.setChunkForced(huskChunk.x, huskChunk.z, true);
        husk.goalSelector.removeAllGoals(goal -> true);
        husk.targetSelector.removeAllGoals(goal -> true);
        level.addFreshEntity(husk);
        float health = husk.getHealth();
        Whiteout.testRadius = 3;
        double[] start = new double[1];
        helper.startSequence()
                .thenIdle(5) // the husk's chunk ticking first
                .thenExecute(() -> {
                    ActiveAbilities.handle(wearer, Ability.WHITEOUT, false, false);
                    helper.assertTrue(Whiteout.active(wearer), "the storm didn't rise");
                    helper.assertTrue(data.remaining(Ability.WHITEOUT, CrownHelper.serverTime(wearer)) > 20L * 3600, "the ultimate's cooldown didn't start");
                })
                .thenIdle(CrownTuning.WHITEOUT_BUILD_TICKS + 10)
                .thenExecute(() -> {
                    boolean snow = false;
                    for (BlockPos pos : BlockPos.betweenClosed(base.offset(-3, 0, -3), base.offset(3, 0, 3))) snow |= level.getBlockState(pos).is(Blocks.SNOW);
                    helper.assertTrue(snow, "the storm didn't bury the floor in snow");
                    // An icefall beside the husk: it is thrown out and slowed, not hurt; one at the far corner stands as a spire.
                    start[0] = husk.getX();
                    Whiteout.icefall(wearer, new Vec3(at.x + 0.5, at.y, at.z + 1), false);
                    Whiteout.icefall(wearer, new Vec3(at.x - 2.5, at.y, at.z - 2.5), true);
                })
                .thenIdle(6)
                .thenExecute(() -> {
                    helper.assertTrue(husk.getX() > start[0] + 0.3, "the icefall didn't throw the husk out: " + (husk.getX() - start[0]));
                    helper.assertTrue(husk.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the icefall didn't slow the husk");
                    helper.assertTrue(husk.getHealth() >= health, "the icefall hurt the husk: " + husk.getHealth());
                    helper.assertTrue(level.getBlockState(BlockPos.containing(at.x - 2.5, at.y, at.z - 2.5)).is(Blocks.PACKED_ICE), "no spire of ice stood");
                    helper.assertTrue(level.getBlockState(BlockPos.containing(at.x + 0.5, at.y - 1, at.z + 1)).isAir(), "the icefall blasted no crater");
                    husk.removeAllEffects();
                    // Back inside the (test's small) storm: the end freezes everything still inside in place, unhurt.
                    husk.resetFallDistance(); // thrown off the floor's edge, it was falling: that fall isn't the storm's
                    husk.teleportTo(at.x + 1, at.y, at.z);
                    Whiteout.advance(wearer, CrownTuning.WHITEOUT_TICKS);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertFalse(Whiteout.active(wearer), "the storm didn't end");
                    MobEffectInstance root = husk.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    helper.assertTrue(root != null && root.getAmplifier() >= 6, "the end didn't freeze the husk in place: " + root);
                    helper.assertTrue(husk.getHealth() >= health, "the storm hurt the husk: " + husk.getHealth());
                    Whiteout.testRadius = 0;
                })
                .thenSucceed();
    }
}
