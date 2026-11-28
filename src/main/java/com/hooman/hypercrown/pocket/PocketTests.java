package com.hooman.hypercrown.pocket;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.ActiveAbilities;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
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
 * Pocket Dimension: the move opens a gateway in front of its wearer (not twice at once, not straight after a fight);
 * creatures and dropped items go through into the wearer's own pocket, bosses and the crown don't; the way out takes
 * each back to where it went in, or to spawn if that place is blocked; the floor is there and the walls hold; strays are
 * brought back; pockets are kept per player through a save. The wearer is a FakePlayer high above the test floor; the
 * gateway's tick is run by hand, so nothing waits on the server's own.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class PocketTests {
    private PocketTests() {}

    private static <T extends Entity> T at(ServerLevel level, EntityType<T> type, Vec3 feet) {
        T entity = type.create(level);
        entity.moveTo(feet.x, feet.y, feet.z, 0, 0);
        level.addFreshEntity(entity);
        return entity;
    }

    private static Vec3 feetIn(PocketGateways.Gate gate) {
        // A little on the wearer's side of it, as if walked into from there.
        return gate.middle.subtract(0, PocketDimension.GATE_HALF_HEIGHT - 0.3, 0).subtract(gate.facing.scale(0.2));
    }

    /** A place a few blocks past a pocket's east wall. */
    private static Vec3 strayAt(int cell) {
        return new Vec3(PocketDimension.middleX(cell) + PocketDimension.HALF + 5, PocketDimension.FLOOR, 0.5);
    }

    /** Runs a step; if it fails, the real pocket dimension is put back before the failure goes on. */
    private static Runnable step(Runnable body) {
        return () -> {
            try {
                body.run();
            } catch (RuntimeException | Error e) {
                PocketDimension.standIn(null);
                throw e;
            }
        };
    }

    /** However the test ended, the real pocket dimension is back afterwards. */
    @net.minecraft.gametest.framework.AfterBatch(batch = "pocket")
    public static void putBackThePocket(ServerLevel level) {
        PocketDimension.standIn(null);
    }

    @GameTest(template = "test_floor", batch = "pocket", timeoutTicks = 600)
    public static void pocketGatewayTakesThingsInAndOut(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        boolean real = level.getServer().getLevel(PocketDimension.LEVEL) != null;
        if (!real) PocketDimension.standIn(net.minecraft.world.level.Level.END); // below the End's islands, the air is as empty
        ServerLevel pocket = level.getServer().getLevel(PocketDimension.key());
        ServerPlayer wearer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "pocketeer"));
        Vec3 stand = helper.absoluteVec(new Vec3(1.5, 60, 1.5));
        wearer.moveTo(stand.x, stand.y, stand.z, 0, 0); // facing south
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.VOID_EMERALD, false);
        com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown); // every move unlocked: what is tested here is the move itself
        CrownGems.select(crown, CatastropheGem.VOID_EMERALD);
        wearer.setItemSlot(EquipmentSlot.HEAD, crown);
        CrownPlayerData data = CrownHelper.data(wearer);
        data.startCooldown(Ability.POCKET_DIMENSION, 0, 0);
        data.lastPvpTick = -10_000;
        UUID sheepId = UUID.randomUUID(), secondId = UUID.randomUUID();
        UUID[] diamondId = new UUID[1];
        PocketGateways.Gate[] gate = new PocketGateways.Gate[1];
        Entity[] held = new Entity[2]; // the crown and the boss that didn't go through
        BlockPos[] wayBack = new BlockPos[1];
        List<BlockPos> standIns = new ArrayList<>();

        helper.startSequence().thenExecute(step(() -> {
            helper.assertTrue(CrownMoves.move(CatastropheGem.VOID_EMERALD, 2) == Ability.POCKET_DIMENSION, "Pocket Dimension is not the Void Emerald's third move");

            // Not straight after a fight.
            data.lastPvpTick = CrownHelper.serverTime(wearer);
            ActiveAbilities.handle(wearer, Ability.POCKET_DIMENSION, false, false);
            helper.assertTrue(PocketGateways.openFor(wearer.getUUID()) == null, "a gateway opened straight after a fight");
            data.lastPvpTick = -10_000;

            // It opens in front, once; a second press at once (a double press) doesn't close it.
            ActiveAbilities.handle(wearer, Ability.POCKET_DIMENSION, false, false);
            PocketGateways.Gate open = PocketGateways.openFor(wearer.getUUID());
            helper.assertTrue(open != null, "no gateway opened");
            gate[0] = open;
            helper.assertTrue(open.middle.z > stand.z + 1.5 && Math.abs(open.middle.x - stand.x) < 0.01, "the gateway isn't in front: " + open.middle);
            helper.assertTrue(data.remaining(Ability.POCKET_DIMENSION, CrownHelper.serverTime(wearer)) > 0, "opening didn't start the cooldown");
            ActiveAbilities.handle(wearer, Ability.POCKET_DIMENSION, false, false);
            helper.assertTrue(PocketGateways.openFor(wearer.getUUID()) == open, "a double press closed the gateway");
            int cell = open.cell;
            helper.assertTrue(cell == PocketData.get(level.getServer()).cellOf(wearer.getUUID()), "the gateway doesn't lead to the wearer's pocket");

            // Where a stray will be put, past the wall (the next chunk along), is kept loaded and running.
            BlockPos stray = BlockPos.containing(strayAt(cell));
            pocket.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.PORTAL, new net.minecraft.world.level.ChunkPos(stray), 3, stray);

            // The End has no floor where the pocket's would be: a little one stands in for it there.
            if (!real) {
                Vec3 arrive = PocketDimension.arrival(cell);
                for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(arrive.x - 4, 0, -5), BlockPos.containing(arrive.x + 4, 0, 4))) {
                    pocket.setBlockAndUpdate(pos, Blocks.BARRIER.defaultBlockState());
                    standIns.add(pos.immutable());
                }
            }

            // A sheep and a dropped diamond go through; a boss and a crown don't.
            Sheep sheep = at(level, EntityType.SHEEP, feetIn(open));
            sheep.setNoGravity(true);
            sheep.setUUID(sheepId);
            ItemEntity diamond = new ItemEntity(level, open.middle.x, open.middle.y, open.middle.z, new ItemStack(Items.DIAMOND, 3));
            diamond.setNoGravity(true);
            diamond.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(diamond);
            diamondId[0] = diamond.getUUID();
            ItemEntity dropped = new ItemEntity(level, open.middle.x, open.middle.y, open.middle.z, crown.copy());
            dropped.setNoGravity(true);
            dropped.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(dropped);
            WitherBoss wither = at(level, EntityType.WITHER, feetIn(open));
            wither.setNoAi(true);
            held[0] = dropped;
            held[1] = wither;
        })).thenWaitUntil(() -> {
            // They go through once the far side is ready.
            helper.assertTrue(pocket.getEntity(sheepId) instanceof Sheep, "the sheep isn't in the pocket dimension");
            helper.assertTrue(pocket.getEntity(diamondId[0]) instanceof ItemEntity, "the dropped diamond isn't in the pocket dimension");
            helper.assertTrue(pocket.isPositionEntityTicking(BlockPos.containing(strayAt(gate[0].cell))), "past the wall isn't loaded yet");
        }).thenExecute(step(() -> {
            helper.assertTrue(pocket.getEntity(held[0].getUUID()) == null, "a crown went into a pocket");
            helper.assertTrue(pocket.getEntity(held[1].getUUID()) == null, "a boss went into a pocket");
            held[0].discard();
            held[1].discard();
            int cell = gate[0].cell;
            Entity inside = pocket.getEntity(sheepId);
            inside.setNoGravity(false);
            Vec3 arrived = PocketDimension.arrival(cell);
            helper.assertTrue(PocketDimension.within(inside.getBoundingBox(), cell) && Math.hypot(inside.getX() - arrived.x, inside.getZ() - arrived.z) < 3,
                    "the sheep arrived somewhere else: " + inside.position());
            Entity diamond = pocket.getEntity(diamondId[0]);
            if (diamond != null) diamond.discard();

            // The floor is there, solid, and nothing stands on it but what came in (only in the real dimension).
            BlockPos floor = BlockPos.containing(arrived).below();
            if (real) {
                helper.assertTrue(pocket.getBlockState(floor).is(ModRegistries.POCKET_FLOOR.get()), "the pocket has no floor: " + pocket.getBlockState(floor));
                helper.assertTrue(pocket.getBlockState(floor.above()).isAir(), "something stands on the pocket's floor");
            }

            // The walls hold: walking at one stops at it.
            Vec3 edge = new Vec3(PocketDimension.middleX(cell) + PocketDimension.HALF - 1, PocketDimension.FLOOR, 0.5);
            pocket.getChunk(BlockPos.containing(edge));
            inside.moveTo(edge.x, edge.y, edge.z, 0, 0);
            inside.move(MoverType.SELF, new Vec3(4, 0, 0));
            helper.assertTrue(inside.getBoundingBox().maxX <= PocketDimension.middleX(cell) + PocketDimension.HALF + 1e-4,
                    "the sheep walked through the wall to x " + inside.getX());

            // Strays are brought back to the middle.
            Vec3 stray = strayAt(cell);
            inside.moveTo(stray.x, stray.y, stray.z, 0, 0);
            PocketGateways.bringBack(pocket);
            helper.assertTrue(inside.position().distanceTo(arrived) < 1, "a stray wasn't brought back: " + inside.position());

            // Then out through the way out.
            inside.setPortalCooldown(0);
            Vec3 exit = PocketDimension.exit(cell);
            inside.moveTo(exit.x, PocketDimension.FLOOR, exit.z, 0, 0);
        })).thenWaitUntil(() -> helper.assertTrue(level.getEntity(sheepId) instanceof Sheep, "the sheep didn't come back out"))
        .thenExecute(step(() -> {
            // Back just in front of the gateway, on the side it went in.
            Entity back = level.getEntity(sheepId);
            Vec3 middle = gate[0].middle;
            double fromGate = Math.hypot(back.getX() - middle.x, back.getZ() - middle.z);
            helper.assertTrue(fromGate > 1.2 && fromGate < 2.5 && back.getZ() < middle.z, "the sheep came out somewhere else: " + back.position());
            helper.assertFalse(back.getPersistentData().contains(HypercrownMod.MODID + ".pocketReturn"), "the way back wasn't forgotten");
            back.discard();

            // A second one goes in...
            Sheep second = at(level, EntityType.SHEEP, feetIn(gate[0]));
            second.setNoGravity(true);
            second.setUUID(secondId);
        })).thenWaitUntil(() -> helper.assertTrue(pocket.getEntity(secondId) != null, "the second sheep isn't in the pocket dimension"))
        .thenExecute(step(() -> {
            // ...and where it went in is walled up behind it, so it comes out at spawn instead.
            Entity inside = pocket.getEntity(secondId);
            CompoundTag way = inside.getPersistentData().getCompound(HypercrownMod.MODID + ".pocketReturn");
            wayBack[0] = BlockPos.containing(way.getDouble("x"), way.getDouble("y"), way.getDouble("z"));
            level.setBlockAndUpdate(wayBack[0], Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(wayBack[0].above(), Blocks.STONE.defaultBlockState());
            inside.setPortalCooldown(0);
            Vec3 exit = PocketDimension.exit(gate[0].cell);
            inside.moveTo(exit.x, PocketDimension.FLOOR, exit.z, 0, 0);
        })).thenWaitUntil(() -> helper.assertTrue(level.getServer().overworld().getEntity(secondId) != null, "the second sheep didn't come back out"))
        .thenExecute(step(() -> {
            Entity back = level.getServer().overworld().getEntity(secondId);
            helper.assertTrue(back.position().distanceTo(Vec3.atCenterOf(wayBack[0])) > 8, "the second sheep wasn't sent to spawn: " + back.position());
            back.discard();
            level.setBlockAndUpdate(wayBack[0], Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(wayBack[0].above(), Blocks.AIR.defaultBlockState());
            for (BlockPos pos : standIns) pocket.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());

            // Pockets are each player's own, and kept through a save.
            PocketData pockets = PocketData.get(level.getServer());
            UUID other = UUID.randomUUID();
            int otherCell = pockets.cellFor(other);
            helper.assertTrue(otherCell != gate[0].cell && pockets.cellFor(wearer.getUUID()) == gate[0].cell, "pockets aren't each player's own");
            CompoundTag saved = pockets.save(new CompoundTag(), level.registryAccess());
            helper.assertTrue(saved.getList("pockets", 10).size() >= 2 && saved.getInt("next") > otherCell, "pockets weren't saved: " + saved);

            // A press once the double press's grace is over closes the gateway.
            ActiveAbilities.handle(wearer, Ability.POCKET_DIMENSION, false, false);
            helper.assertTrue(PocketGateways.openFor(wearer.getUUID()) == null, "pressing again didn't close the gateway");
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            data.startCooldown(Ability.POCKET_DIMENSION, 0, 0);
            PocketDimension.standIn(null);
        })).thenSucceed();
    }
}
