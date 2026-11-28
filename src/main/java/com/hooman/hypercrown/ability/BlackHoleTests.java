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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Black Hole: it opens small in front of its wearer, its pull reaching further the longer it is held, players dragged
 * harder than mobs, never its wearer, and no blocks eaten; a player falling into it collapses it, hurting what is about it
 * by how long it was held; it follows its wearer, and letting go of its key (or its time running out) closes it quietly.
 * Its wearer is a FakePlayer; the player it catches is a real one put into the world with a connection to nowhere.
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
        com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown); // every move unlocked: what is tested here is the move itself
        player.setItemSlot(EquipmentSlot.HEAD, crown);
        return player;
    }

    /** A real player in the world, who can be pulled and hurt, with a connection that goes nowhere. */
    private static ServerPlayer runner(ServerLevel level) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "runner");
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, net.minecraft.server.level.ClientInformation.createDefault());
        net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
        level.addNewPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, player, 0, "spawnInvulnerableTime");
        player.setNoGravity(true);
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

    /** How fast something is being drawn toward a point. */
    private static double toward(net.minecraft.world.entity.Entity entity, Vec3 center) {
        return entity.getDeltaMovement().dot(center.subtract(entity.position()).normalize());
    }

    private static void tickTo(CrownBlackHole hole, double growth) {
        while (!hole.closed() && hole.growth() < growth) hole.tick();
    }

    @GameTest(template = "test_floor", batch = "black_hole", timeoutTicks = 200)
    public static void blackHolePullsAndCollapsesOnAPlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        boolean pvp = level.getServer().isPvpAllowed();
        ServerPlayer wearer = wearer(helper, "hole_maker");
        CrownPlayerData data = CrownHelper.data(wearer);
        List<Husk> husks = new ArrayList<>();
        ServerPlayer runner = runner(level);
        BlockPos stone = null;
        try {
            level.getServer().setPvpAllowed(true);
            helper.assertTrue(CrownMoves.move(CatastropheGem.VOID_EMERALD, 1) == Ability.BLACK_HOLE
                    && CrownGems.source(Ability.BLACK_HOLE) == CatastropheGem.VOID_EMERALD, "Black Hole is not the Void Emerald's second move");
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
            ActiveAbilities.handle(wearer, Ability.BLACK_HOLE, false, false);
            CrownBlackHole hole = CrownBlackHole.openFor(wearer.getUUID());
            helper.assertTrue(hole != null, "no black hole opened");
            Vec3 center = hole.center();
            helper.assertTrue(center.distanceTo(wearer.getEyePosition().add(0, 0, CrownTuning.HOLE_DISTANCE)) < 0.01, "the hole didn't open in front: " + center);
            helper.assertTrue(data.remaining(Ability.BLACK_HOLE, CrownHelper.serverTime(wearer)) > 0, "opening a hole started no cooldown");
            helper.assertTrue(Math.abs(hole.horizon() - CrownTuning.HOLE_CORE_START) < 0.01, "it didn't open half a player's height across: " + hole.horizon());

            // Small at first: it pulls what is near, not what is far; players harder than mobs.
            stone = BlockPos.containing(center).offset(1, 0, 0);
            level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
            Husk near = husk(helper, center.add(-4, -1, 0), husks);
            Husk far = husk(helper, center.add(0, -1, 20), husks);
            runner.moveTo(center.x + 4, center.y - 1, center.z, 0, 0);
            runner.setDeltaMovement(Vec3.ZERO);
            hole.tick();
            helper.assertTrue(toward(near, center) > 0.01, "a new hole didn't pull a husk 4 blocks away");
            helper.assertTrue(far.getDeltaMovement().lengthSqr() < 1e-6, "a new hole pulled a husk 20 blocks away");
            double ratio = toward(runner, center) / toward(near, center);
            helper.assertTrue(Math.abs(ratio - CrownTuning.HOLE_PLAYER_PULL) < 0.05, "a player was pulled " + ratio + " times as hard as a mob, not " + CrownTuning.HOLE_PLAYER_PULL);
            helper.assertTrue(wearer.getDeltaMovement().lengthSqr() < 1e-6, "the hole pulled its own wearer");

            // Held longer: it reaches much further, and has grown, but eats no blocks.
            runner.moveTo(center.x + 30, center.y - 1, center.z, 0, 0);
            near.moveTo(center.x - 30, center.y - 1, center.z, 0, 0);
            tickTo(hole, 0.6);
            far.setDeltaMovement(Vec3.ZERO);
            hole.tick();
            helper.assertTrue(toward(far, center) > 0.01, "a hole held long didn't pull a husk 20 blocks away (reach " + hole.pullRadius() + ")");
            helper.assertTrue(hole.horizon() > CrownTuning.HOLE_CORE_START + 0.2, "the hole didn't grow: " + hole.horizon());
            helper.assertTrue(level.getBlockState(stone).is(Blocks.STONE), "the hole ate a block");
            helper.assertFalse(hole.closed(), "the hole closed without a player falling in");

            // A player falls in: it collapses, hurting them and what is about it by how long it was held.
            double damage = hole.collapseDamage();
            helper.assertTrue(damage > CrownTuning.HOLE_DAMAGE_PER_SECOND * 5 * CrownHelper.power(wearer), "the collapse would hurt only " + damage);
            Husk beside = husk(helper, hole.center().add(1.5, -1, 0), husks);
            float runnerBefore = runner.getHealth(), besideBefore = beside.getHealth();
            runner.moveTo(hole.center().x, hole.center().y - runner.getBbHeight() / 2, hole.center().z, 0, 0);
            hole.tick();
            helper.assertTrue(hole.closed() && CrownBlackHole.openFor(wearer.getUUID()) == null, "a player falling in didn't collapse the hole");
            helper.assertTrue(runner.getHealth() < runnerBefore, "the collapse didn't hurt the player who fell in");
            helper.assertTrue(beside.getHealth() < besideBefore, "the collapse didn't hurt a husk beside it");
        } finally {
            husks.forEach(Husk::discard);
            if (stone != null) level.setBlockAndUpdate(stone, Blocks.AIR.defaultBlockState());
            runner.discard();
            level.getServer().setPvpAllowed(pvp);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
        }
        helper.succeed();
    }

    /** It follows its wearer; letting go of its key closes it at once and quietly, and so does its time running out. */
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

            // Held: letting go of the key closes it, quietly.
            ActiveAbilities.handle(wearer, Ability.BLACK_HOLE, false, true);
            helper.assertTrue(hole.closed() && CrownBlackHole.openFor(wearer.getUUID()) == null, "letting go of the key didn't close the hole");
            helper.assertTrue(bystander.getHealth() == before, "closing the hole hurt a husk 8 blocks away");
            helper.assertTrue(data.remaining(Ability.BLACK_HOLE, CrownHelper.serverTime(wearer)) == cooldown, "closing the hole changed its cooldown");
            ActiveAbilities.handle(wearer, Ability.BLACK_HOLE, false, false);
            helper.assertTrue(CrownBlackHole.openFor(wearer.getUUID()) == null, "a new hole opened during the cooldown");

            // Held to the end, it closes by itself, quietly.
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
            ActiveAbilities.handle(wearer, Ability.BLACK_HOLE, false, false);
            CrownBlackHole second = CrownBlackHole.openFor(wearer.getUUID());
            helper.assertTrue(second != null, "no second hole opened");
            int guard = 0;
            while (!second.closed() && guard++ < CrownTuning.HOLE_GROW_TICKS + 5) second.tick();
            helper.assertTrue(second.closed() && guard >= CrownTuning.HOLE_GROW_TICKS - 1, "the hole didn't close when its time was up (after " + guard + " ticks)");
        } finally {
            husks.forEach(Husk::discard);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
        }
        helper.succeed();
    }
}
