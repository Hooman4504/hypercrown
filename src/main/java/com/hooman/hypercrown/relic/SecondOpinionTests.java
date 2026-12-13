package com.hooman.hypercrown.relic;

import com.hooman.hypercrown.HypercrownMod;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

import java.util.UUID;

/**
 * The Second Opinion against what its tooltip names: {@code /kill} (which is {@code kill()} on each target, as the
 * command runs it) and the void. Test players are real ServerPlayers with a connection to nowhere (a FakePlayer can't
 * be hurt), in survival, without join protection.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class SecondOpinionTests {
    private SecondOpinionTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerLevel level = helper.getLevel();
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, net.minecraft.server.level.ClientInformation.createDefault());
        net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
        Vec3 at = com.hooman.hypercrown.omen.BadOmenTests.onGround(helper, new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        level.addNewPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, player, 0, "spawnInvulnerableTime");
        player.getInventory().clearContent();
        player.setHealth(player.getMaxHealth());
        return player;
    }

    private static boolean alive(ServerPlayer player) {
        return player.isAlive() && !player.isDeadOrDying() && player.getHealth() > 0;
    }

    /** Right-clicking it does nothing: it passes, isn't used up, and says nothing. */
    @GameTest(template = "test_floor", batch = "second_opinion_use")
    public static void secondOpinionCantBeUsed(GameTestHelper helper) {
        ServerPlayer player = player(helper, "opinion_used");
        try {
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, Artifacts.stack(Artifact.THE_SECOND_OPINION));
            var result = player.getMainHandItem().use(helper.getLevel(), player, net.minecraft.world.InteractionHand.MAIN_HAND);
            helper.assertTrue(result.getResult() == net.minecraft.world.InteractionResult.PASS, "right-clicking it did something: " + result.getResult());
            helper.assertTrue(player.getMainHandItem().getCount() == 1, "right-clicking it used it up");
        } finally {
            helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
        helper.succeed();
    }

    /** /kill doesn't kill a player carrying it: once. The next /kill does. */
    @GameTest(template = "test_floor", batch = "second_opinion")
    public static void secondOpinionTurnsAwayKill(GameTestHelper helper) {
        ServerPlayer player = player(helper, "opinion_killed");
        try {
            player.getInventory().add(Artifacts.stack(Artifact.THE_SECOND_OPINION));
            player.kill();
            helper.assertTrue(alive(player), "/kill killed a player carrying the Second Opinion");
            helper.assertTrue(Math.abs(player.getHealth() - player.getMaxHealth() / 2) < 0.01, "the Second Opinion didn't leave half health: " + player.getHealth());
            helper.assertTrue(Artifacts.find(player, Artifact.THE_SECOND_OPINION).isEmpty(), "the Second Opinion wasn't used up");
            player.invulnerableTime = 0;
            player.kill();
            helper.assertFalse(alive(player), "a second /kill, with no Second Opinion left, didn't kill");
        } finally {
            helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
        helper.succeed();
    }

    /**
     * Falling into the void, it saves the player and puts them back on the last solid ground they stood on, so the void
     * can't just kill them again; with none known, at their respawn point.
     */
    @GameTest(template = "test_floor", batch = "second_opinion")
    public static void secondOpinionLiftsOutOfTheVoid(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = player(helper, "opinion_void"), stranger = player(helper, "opinion_void_stranger");
        try {
            // Standing on the floor: that is remembered.
            Vec3 ground = player.position();
            player.setOnGround(true);
            Artifacts.noteGround(player);
            helper.assertTrue(level.getBlockState(BlockPos.containing(ground).below()).isSolid(), "the test player isn't standing on the floor: " + level.getBlockState(BlockPos.containing(ground).below()) + " under " + ground);

            for (ServerPlayer p : java.util.List.of(player, stranger)) {
                p.getInventory().add(Artifacts.stack(Artifact.THE_SECOND_OPINION));
                p.setOnGround(false);
                p.moveTo(ground.x + 0.3, level.getMinBuildHeight() - 70, ground.z + 0.3, 0, 0);
                p.setHealth(2);
                p.invulnerableTime = 0;
                p.hurt(level.damageSources().fellOutOfWorld(), 4); // a tick in the void, as below the world
                helper.assertTrue(alive(p), p.getGameProfile().getName() + " died in the void carrying the Second Opinion");
                helper.assertTrue(Artifacts.find(p, Artifact.THE_SECOND_OPINION).isEmpty(), "the Second Opinion wasn't used up in the void");
                helper.assertTrue(p.getY() >= p.level().getMinBuildHeight(), p.getGameProfile().getName() + " was left in the void, at y " + p.getY());
                helper.assertTrue(p.getDeltaMovement().lengthSqr() < 1e-6 && p.fallDistance == 0, "the void save kept the fall's speed");
            }
            helper.assertTrue(player.position().distanceTo(Vec3.atBottomCenterOf(BlockPos.containing(ground))) < 0.01,
                    "the void save didn't put the player back where they last stood: " + player.position());
            helper.assertTrue(stranger.level() == level.getServer().getLevel(stranger.getRespawnDimension()),
                    "with no ground known, the void save didn't send the player to their respawn point");

            // A second fall, with nothing left to save them, is the end.
            player.moveTo(ground.x, level.getMinBuildHeight() - 70, ground.z, 0, 0);
            player.invulnerableTime = 0;
            player.hurt(level.damageSources().fellOutOfWorld(), 1000);
            helper.assertFalse(alive(player), "the void didn't kill a player with no Second Opinion left");
        } finally {
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            stranger.serverLevel().removePlayerImmediately(stranger, Entity.RemovalReason.DISCARDED);
        }
        helper.succeed();
    }
}
