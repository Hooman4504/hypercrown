package com.hooman.hypercrown.forge;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.item.weapon.TectonicBreakerItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** The Tectonic Breaker's slam lifts its wielder once each time they leave the ground, so it can't keep them up for good. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class TectonicBreakerTests {
    private TectonicBreakerTests() {}

    @GameTest(template = "test_floor", batch = "tectonic_breaker")
    public static void aTectonicSlamLiftsOnceUntilYouLand(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos floor = helper.absolutePos(new BlockPos(1, 0, 1));
        level.setBlock(floor, Blocks.STONE.defaultBlockState(), 3);
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "Hammerer"));
        ItemStack hammer = CrownWeaponKind.TECTONIC_BREAKER.outputStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        player.moveTo(floor.getX() + 0.5, floor.getY() + 4, floor.getZ() + 0.5, 0, 90); // in the air, looking down at the floor
        player.setOnGround(false);
        var item = (TectonicBreakerItem) hammer.getItem();

        player.setDeltaMovement(Vec3.ZERO);
        item.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getDeltaMovement().y > 0.3, "the first slam in the air didn't lift (" + player.getDeltaMovement().y + ")");
        helper.assertTrue(TectonicBreakerItem.launched(player), "the air launch wasn't counted");

        player.setDeltaMovement(new Vec3(0, -0.5, 0));
        item.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getDeltaMovement().y <= -0.49, "a second slam before landing lifted again (" + player.getDeltaMovement().y + ")");

        // Landed: the next slam lifts again.
        player.setOnGround(true);
        hammer.inventoryTick(level, player, 0, true);
        helper.assertFalse(TectonicBreakerItem.launched(player), "landing didn't give the launch back");
        player.setOnGround(false);
        player.setDeltaMovement(Vec3.ZERO);
        item.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getDeltaMovement().y > 0.3, "a slam after landing didn't lift");
        helper.succeed();
    }
}
