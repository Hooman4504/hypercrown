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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Hyperwarp: the Void Emerald's fourth move and an ultimate; not beyond its limit out from the middle of the world; space
 * cracks first, holding its warper still, and the cooldown waits for the warp; it lands them on the ground, out of blocks
 * and off lava; the key again calls it off, and a fight breaks it off, neither spending anything; and an ultimate's
 * cooldown counts in real time, through saving. The warper is a real player put into the world (a fake player can't be
 * moved by a teleport) with a connection to nowhere.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class HyperwarpTests {
    private HyperwarpTests() {}

    public static ServerPlayer standIn(ServerLevel level, String name) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, net.minecraft.server.level.ClientInformation.createDefault());
        net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
        level.addNewPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, player, 0, "spawnInvulnerableTime");
        return player;
    }

    @GameTest(template = "test_floor", batch = "hyperwarp", timeoutTicks = 100)
    public static void hyperwarpCracksThenLandsSafely(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer warper = standIn(level, "warper");
        List<BlockPos> placed = new ArrayList<>();
        int limit = com.hooman.hypercrown.config.HypercrownConfig.HYPERWARP_LIMIT.get();
        try {
            helper.assertTrue(CrownMoves.move(CatastropheGem.VOID_EMERALD, 3) == Ability.HYPERWARP
                    && CrownMoves.move(CatastropheGem.CELESTIAL_SAPPHIRE, 3) == Ability.TRUE_ORBITAL, "the ultimates aren't the fourth moves");
            helper.assertTrue(Ability.HYPERWARP.ultimate() && Ability.TRUE_ORBITAL.ultimate() && !Ability.BLACK_HOLE.ultimate(), "the wrong moves are ultimates");
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            CrownGems.add(crown, CatastropheGem.VOID_EMERALD, false);
            com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown); // every move unlocked: what is tested here is the move itself
            CrownGems.select(crown, CatastropheGem.VOID_EMERALD);
            warper.setItemSlot(EquipmentSlot.HEAD, crown);
            Vec3 start = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
            warper.moveTo(start.x, start.y, start.z, 0, 0);
            CrownPlayerData data = CrownHelper.data(warper);
            data.clearCooldowns();
            data.lastPvpTick = -10_000;
            int floor = BlockPos.containing(start).getY() - 1;
            // Earlier tests here (batches reuse the same places) may have left things standing above the floor, even far up:
            // clear the air the warps land in, to the top of the world, as the landing looks for the highest ground.
            BlockPos clearFrom = BlockPos.containing(start);
            int up = level.getMaxBuildHeight() - 1 - clearFrom.getY();
            for (BlockPos pos : BlockPos.betweenClosed(clearFrom.offset(-3, 0, -3), clearFrom.offset(10, up, 10)))
                if (pos.getY() > clearFrom.getY() + 3 || Math.abs(pos.getX() - clearFrom.getX()) > 1 || Math.abs(pos.getZ() - clearFrom.getZ()) > 1)
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);

            // Not beyond its limit out from the middle of the world.
            helper.assertTrue(!Hyperwarp.start(warper, Hyperwarp.limit() + 1, 0, null) && !Hyperwarp.warping(warper), "it set off for beyond its limit");
            helper.assertTrue(Hyperwarp.inReach(level, -Hyperwarp.limit(), Hyperwarp.limit()) && !Hyperwarp.inReach(level, 0, -Hyperwarp.limit() - 1),
                    "its reach isn't a square about the middle");
            // Tests run millions of blocks out: for the rest of this one, the reach is everywhere in the world.
            com.hooman.hypercrown.config.HypercrownConfig.HYPERWARP_LIMIT.set(30_000_000);

            // A pillar of stone off the floor: warping there lands on top of it.
            BlockPos pillar = BlockPos.containing(start).offset(0, 0, 7);
            for (int dy = -1; dy < 3; dy++) set(level, pillar.above(dy), Blocks.STONE, placed);
            int px = pillar.getX(), pz = pillar.getZ(), top = pillar.getY() + 3;
            long now = CrownHelper.serverTime(warper);
            helper.assertTrue(Hyperwarp.start(warper, px, pz, null), "the warp didn't start");
            helper.assertTrue(Hyperwarp.warping(warper) && Hyperwarp.rooted(warper), "space cracking didn't hold its warper still");
            helper.assertTrue(data.remaining(Ability.HYPERWARP, now) == 0, "the cooldown started before the warp");
            Hyperwarp.finish(warper);
            helper.assertTrue(!Hyperwarp.warping(warper) && !Hyperwarp.rooted(warper), "the warp didn't finish, or left its warper held");
            helper.assertTrue(warper.blockPosition().equals(new BlockPos(px, top, pz)), "it didn't land on top of the pillar: " + warper.blockPosition());
            long left = data.remaining(Ability.HYPERWARP, CrownHelper.serverTime(warper));
            long expected = ActiveAbilities.cooldown(warper, Ability.HYPERWARP);
            helper.assertTrue(Math.abs(left - expected) <= 40, "warping didn't start its cooldown: " + left + " of " + expected);
            data.clearCooldowns();

            // A height typed inside the pillar lands at the nearest room; a pool of lava is landed beside, never in.
            BlockPos inside = Hyperwarp.landing(level, px, pz, pillar.getY() + 1);
            helper.assertTrue(inside != null && inside.getY() == top, "a height inside the stone didn't land on top of it: " + inside);
            BlockPos pool = BlockPos.containing(start).offset(6, 0, 0);
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    set(level, pool.offset(dx, -1, dz), Blocks.STONE, placed);
                    set(level, pool.offset(dx, 0, dz), Blocks.LAVA, placed);
                }
            BlockPos beside = Hyperwarp.landing(level, pool.getX(), pool.getZ(), null);
            helper.assertTrue(beside != null && Math.max(Math.abs(beside.getX() - pool.getX()), Math.abs(beside.getZ() - pool.getZ())) >= 2
                    && !level.getBlockState(beside.below()).is(Blocks.LAVA), "it would land in the lava: " + beside);

            // A height typed in open air lands right there, to float down from; one over the lava lands beside it.
            int high = top + 20;
            BlockPos aloft = Hyperwarp.landing(level, px, pz, high);
            helper.assertTrue(aloft != null && aloft.getY() == high && Hyperwarp.airBelow(level, px, high, pz) == high - top,
                    "a height typed in open air didn't land there: " + aloft);
            BlockPos overLava = Hyperwarp.landing(level, pool.getX(), pool.getZ(), pool.getY() + 12);
            helper.assertTrue(overLava != null && Math.max(Math.abs(overLava.getX() - pool.getX()), Math.abs(overLava.getZ() - pool.getZ())) >= 2,
                    "a height over the lava would come down in it: " + overLava);
            // Grand: long, and high in open air; not short, nor on the ground.
            helper.assertTrue(Hyperwarp.grand(level, aloft, 300) && !Hyperwarp.grand(level, aloft, 100)
                    && !Hyperwarp.grand(level, new BlockPos(px, top, pz), 300), "the wrong warps are grand");
            warper.moveTo(start.x, start.y, start.z, 0, 0);
            helper.assertTrue(Hyperwarp.start(warper, px, pz, high), "the warp into the open air didn't start");
            Hyperwarp.finish(warper);
            helper.assertTrue(warper.blockPosition().equals(aloft) && Hyperwarp.floating(warper)
                    && warper.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING), "arriving in open air, they don't float down: " + warper.blockPosition());
            data.clearCooldowns();

            // The key again calls it off; a fight breaks it off. Neither spends anything, nor moves them.
            warper.moveTo(start.x, start.y, start.z, 0, 0);
            helper.assertTrue(Hyperwarp.start(warper, px, pz, null), "a second warp didn't start");
            ActiveAbilities.handle(warper, Ability.HYPERWARP, false, false);
            helper.assertTrue(!Hyperwarp.warping(warper) && !Hyperwarp.rooted(warper), "the key didn't call the warp off");
            helper.assertTrue(data.remaining(Ability.HYPERWARP, CrownHelper.serverTime(warper)) == 0, "calling it off spent the cooldown");
            helper.assertTrue(Hyperwarp.start(warper, px, pz, null), "a third warp didn't start");
            data.lastPvpTick = CrownHelper.serverTime(warper);
            Hyperwarp.finish(warper);
            helper.assertTrue(!Hyperwarp.warping(warper) && warper.position().distanceTo(start) < 0.01, "a fight didn't break the warp off");
            helper.assertTrue(data.remaining(Ability.HYPERWARP, CrownHelper.serverTime(warper)) == 0, "a broken warp spent the cooldown");
            helper.assertTrue(!Hyperwarp.start(warper, px, pz, null), "it set off under the escape lock");
            data.lastPvpTick = -10_000;

            // An ultimate's cooldown counts in real time: what the game's clock says doesn't matter, and saving keeps it.
            data.startCooldown(Ability.HYPERWARP, 0, 20 * 600);
            CompoundTag saved = data.serializeNBT(level.registryAccess());
            CrownPlayerData loaded = new CrownPlayerData();
            loaded.deserializeNBT(level.registryAccess(), saved);
            long a = data.remaining(Ability.HYPERWARP, 0), b = loaded.remaining(Ability.HYPERWARP, 1_000_000_000L);
            helper.assertTrue(a > 20 * 590 && Math.abs(a - b) <= 2, "an ultimate's cooldown isn't kept in real time: " + a + " and " + b);
            data.clearCooldowns();
            helper.assertTrue(data.remaining(Ability.HYPERWARP, 0) == 0, "clearing cooldowns didn't clear an ultimate's");
            helper.succeed();
        } finally {
            com.hooman.hypercrown.config.HypercrownConfig.HYPERWARP_LIMIT.set(limit);
            Hyperwarp.cancel(warper);
            for (BlockPos pos : placed) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            level.removePlayerImmediately(warper, Entity.RemovalReason.DISCARDED);
        }
    }

    private static void set(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.Block block, List<BlockPos> placed) {
        level.setBlock(pos, block.defaultBlockState(), 2);
        placed.add(pos.immutable());
    }
}
