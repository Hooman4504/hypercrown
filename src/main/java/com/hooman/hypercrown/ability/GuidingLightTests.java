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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Guiding Light: the Celestial Sapphire's second move; the key starts it (its cooldown with it) and lengthens the
 * wearer's reach to 4.5 while it lasts; it picks the creature nearest the crosshair, in front, in reach and in sight,
 * never a villager, nothing behind a wall or out of reach; it ends when its time is up. A shot fired while it lasts curves
 * onto the creature nearest the crosshair and hits it, where it would otherwise fly past; one fired without it doesn't.
 * The wearer is a FakePlayer standing high above the test floor, facing south.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class GuidingLightTests {
    private GuidingLightTests() {}

    private static ServerPlayer wearer(GameTestHelper helper, String name, double height) {
        ServerLevel level = helper.getLevel();
        ServerPlayer wearer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, height, 1.5));
        wearer.moveTo(at.x, at.y, at.z, 0, 0); // facing south, along +Z
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.CELESTIAL_SAPPHIRE, false);
        CrownMoves.unlockAll(crown);
        CrownGems.select(crown, CatastropheGem.CELESTIAL_SAPPHIRE);
        wearer.setItemSlot(EquipmentSlot.HEAD, crown);
        CrownPlayerData data = CrownHelper.data(wearer);
        data.startCooldown(Ability.GUIDING_LIGHT, 0, 0);
        data.guideUntil = -1;
        // Test positions are reused, so clear what an earlier test may have left in the way.
        BlockPos feet = wearer.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-6, -1, -4), feet.offset(3, 3, 14)))
            if (!level.getBlockState(pos).isAir()) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        return wearer;
    }

    private static <T extends Mob> T place(GameTestHelper helper, EntityType<T> type, ServerPlayer from, double right, double up, double ahead) {
        T mob = helper.spawnWithNoFreeWill(type, new BlockPos(1, 1, 1));
        // Facing south, the wearer's right is west (-X).
        mob.moveTo(from.getX() - right, from.getY() + up, from.getZ() + ahead, 0, 0);
        mob.setNoGravity(true);
        return mob;
    }

    /** The key starts it and its cooldown, reach grows while it lasts, the right creature is picked, and it ends on time. */
    @GameTest(template = "test_floor", batch = "guiding_light", timeoutTicks = 100)
    public static void guidingLightPicksItsMark(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer wearer = wearer(helper, "guided", 40);
        CrownPlayerData data = CrownHelper.data(wearer);
        List<Mob> mobs = new ArrayList<>();
        BlockPos wall = null;
        try {
            helper.assertTrue(CrownMoves.move(CatastropheGem.CELESTIAL_SAPPHIRE, 1) == Ability.GUIDING_LIGHT, "Guiding Light is not the Celestial Sapphire's second move");
            ActiveAbilities.handle(wearer, Ability.GUIDING_LIGHT, false, false);
            helper.assertTrue(GuidingLight.active(wearer), "the key did not start it");
            helper.assertTrue(data.remaining(Ability.GUIDING_LIGHT, CrownHelper.serverTime(wearer)) > 0, "starting it started no cooldown");
            helper.assertTrue(Math.abs(wearer.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE) - 4.5) < 1e-6,
                    "its wearer's reach is " + wearer.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE) + ", not 4.5");
            long until = data.guideUntil;
            ActiveAbilities.handle(wearer, Ability.GUIDING_LIGHT, false, false);
            helper.assertTrue(GuidingLight.active(wearer) && data.guideUntil == until, "pressing it again changed it");

            // Off the crosshair but in front and in reach: picked over one nearer but off to the side, and one behind.
            Husk mark = place(helper, EntityType.HUSK, wearer, 1.2, 0, 3.2);
            Husk side = place(helper, EntityType.HUSK, wearer, 2.8, 0, 0.4);
            Husk behind = place(helper, EntityType.HUSK, wearer, 0, 0, -2.5);
            mobs.add(mark);
            mobs.add(side);
            mobs.add(behind);
            helper.assertTrue(GuidingLight.target(wearer) == mark, "it picked " + GuidingLight.target(wearer) + ", not the husk in front");

            // Never a villager, even nearer the crosshair.
            Villager villager = place(helper, EntityType.VILLAGER, wearer, 0, 0, 2.2);
            mobs.add(villager);
            helper.assertTrue(GuidingLight.target(wearer) == mark, "it picked a villager");
            villager.discard();

            // Nothing behind a wall.
            wall = BlockPos.containing(wearer.getX(), wearer.getEyeY(), wearer.getZ() + 1.5);
            for (int dx = -3; dx <= 3; dx++) for (int dy = -2; dy <= 1; dy++) level.setBlockAndUpdate(wall.offset(dx, dy, 0), Blocks.STONE.defaultBlockState());
            helper.assertTrue(GuidingLight.target(wearer) == null || GuidingLight.target(wearer) == side,
                    "it picked a husk behind a wall: " + GuidingLight.target(wearer));
            for (int dx = -3; dx <= 3; dx++) for (int dy = -2; dy <= 1; dy++) level.setBlockAndUpdate(wall.offset(dx, dy, 0), Blocks.AIR.defaultBlockState());
            wall = null;

            // Out of reach: nothing.
            mobs.forEach(Mob::discard);
            mobs.clear();
            Husk far = place(helper, EntityType.HUSK, wearer, 0, 0, 6.5);
            mobs.add(far);
            helper.assertTrue(GuidingLight.target(wearer) == null, "it picked a husk out of reach");

            // It ends when its time is up, and the reach goes back.
            data.guideUntil = CrownHelper.serverTime(wearer);
            GuidingLight.tick(wearer);
            helper.assertFalse(GuidingLight.active(wearer), "it did not end when its time was up");
            helper.assertTrue(Math.abs(wearer.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE) - 3.0) < 1e-6, "the reach did not go back to normal");
        } finally {
            mobs.forEach(Mob::discard);
            if (wall != null)
                for (int dx = -3; dx <= 3; dx++) for (int dy = -2; dy <= 1; dy++) level.setBlockAndUpdate(wall.offset(dx, dy, 0), Blocks.AIR.defaultBlockState());
            GuidingLight.end(wearer);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            data.startCooldown(Ability.GUIDING_LIGHT, 0, 0);
        }
        helper.succeed();
    }

    /** A shot fired while it lasts curves onto the husk off to the side and hits it; one fired without it would fly past. */
    @GameTest(template = "test_floor", batch = "guiding_light", timeoutTicks = 140)
    public static void guidedShotsCurveOntoTheirMark(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer wearer = wearer(helper, "archer", 40);
        Husk husk = place(helper, EntityType.HUSK, wearer, 3, 0, 12);
        husk.setHealth(husk.getMaxHealth());
        float full = husk.getHealth();
        // A test keeps only its own chunks ticking, and the shot flies out of them: keep the chunks it crosses loaded and
        // ticking while it flies, or it would hang frozen at their edge.
        List<net.minecraft.world.level.ChunkPos> forced = new ArrayList<>();
        net.minecraft.world.level.ChunkPos from = new net.minecraft.world.level.ChunkPos(wearer.blockPosition()),
                to = new net.minecraft.world.level.ChunkPos(husk.blockPosition());
        for (int cx = Math.min(from.x, to.x) - 1; cx <= Math.max(from.x, to.x) + 1; cx++)
            for (int cz = Math.min(from.z, to.z) - 1; cz <= Math.max(from.z, to.z) + 1; cz++)
                if (level.setChunkForced(cx, cz, true)) forced.add(new net.minecraft.world.level.ChunkPos(cx, cz));
        Runnable cleanUp = () -> {
            GuidingLight.end(wearer);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            CrownHelper.data(wearer).startCooldown(Ability.GUIDING_LIGHT, 0, 0);
            husk.discard();
            for (net.minecraft.world.level.ChunkPos chunk : forced) level.setChunkForced(chunk.x, chunk.z, false);
        };

        // Unguided, a shot straight ahead isn't steered.
        Arrow plain = new Arrow(level, wearer, new ItemStack(Items.ARROW), null);
        plain.setDeltaMovement(0, 0, 2.5);
        level.addFreshEntity(plain);
        helper.assertTrue(GuidingLight.homingOn(plain) == null, "a shot fired without Guiding Light was steered");
        plain.discard();

        // Shot once the chunks are ticking.
        Arrow[] shot = new Arrow[1];
        helper.runAfterDelay(3, () -> {
            GuidingLight.start(wearer);
            Arrow arrow = new Arrow(level, wearer, new ItemStack(Items.ARROW), null);
            arrow.setPos(wearer.getX(), wearer.getEyeY() - 0.1, wearer.getZ());
            arrow.setDeltaMovement(0, 0, 2.5); // straight ahead: three blocks wide of the husk
            level.addFreshEntity(arrow);
            shot[0] = arrow;
            if (GuidingLight.homingOn(arrow) != husk) {
                cleanUp.run();
                helper.fail("the shot did not take the husk as its mark");
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(shot[0] != null && husk.getHealth() < full, "the guided shot has not hit the husk yet");
            cleanUp.run();
            if (!shot[0].isRemoved()) shot[0].discard();
        });
    }
}
