package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * REAP: exact aim (the target's own outline, in reach, nothing in the way); held fast from the binding to the snap; at
 * the snap one totem gone (the one in hand) and 40% of the health it has taken, through armour, and never a kill; one chain and the same
 * share for a mob; held off by the Time Quartz's invincibility, with the totems given back. The target is a real player
 * put straight into the world with a connection to nowhere (a FakePlayer can't be aimed at or hurt, and logging a mock
 * player in runs every join handler, whose mod packets it can't take), in survival, with PvP on and no join protection.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class ReapTests {
    private ReapTests() {}

    /** A player in the world, reachable by aim and damage, with a connection that goes nowhere. */
    private static ServerPlayer target(ServerLevel level) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "reap_target");
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, net.minecraft.server.level.ClientInformation.createDefault());
        net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
        level.addNewPlayer(player);
        return player;
    }

    /** Ticks a binding through to its snap. */
    private static void runOut(Reap.Binding binding) {
        int guard = 0;
        while (!binding.tick() && guard++ < 200) { }
    }

    @GameTest(template = "test_floor", batch = "reap")
    public static void reapTakesAimTotemsAndHealth(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        boolean pvp = server.isPvpAllowed();
        ServerPlayer reaper = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "reaper"));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 60, 1.5));
        reaper.moveTo(at.x, at.y, at.z, 0, 0); // facing south, along +Z
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.SHADOW_AMETHYST, false);
        com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown); // every move unlocked: what is tested here is the move itself
        reaper.setItemSlot(EquipmentSlot.HEAD, crown);
        ServerPlayer victim = target(level);
        BlockPos wall = BlockPos.containing(reaper.getEyePosition()).offset(0, 0, 4);
        try {
            helper.assertTrue(CrownMoves.move(CatastropheGem.SHADOW_AMETHYST, 3) == Ability.REAP && CrownMoves.move(CatastropheGem.SHADOW_AMETHYST, 2) == Ability.SHADOW_SUMMON,
                    "REAP is not the Shadow Amethyst's fourth move");
            server.setPvpAllowed(true);
            victim.setGameMode(GameType.SURVIVAL);
            ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, victim, 0, "spawnInvulnerableTime");
            Vec3 ahead = at.add(0, 0, 8);

            // Exact aim: on them, yes; a block aside, past reach, or behind a block, no.
            victim.moveTo(ahead.x, ahead.y, ahead.z, 180, 0);
            helper.assertTrue(Reap.aimedAt(reaper) == victim, "REAP didn't find a player straight ahead");
            victim.moveTo(ahead.x + 1, ahead.y, ahead.z, 180, 0);
            helper.assertTrue(Reap.aimedAt(reaper) == null, "REAP found a player a block to the side of its aim");
            Vec3 far = at.add(0, 0, HypercrownConfig.REAP_RANGE.get() + 3);
            victim.moveTo(far.x, far.y, far.z, 180, 0);
            helper.assertTrue(Reap.aimedAt(reaper) == null, "REAP reached past its range");
            victim.moveTo(ahead.x, ahead.y, ahead.z, 180, 0);
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            helper.assertTrue(Reap.aimedAt(reaper) == null, "REAP went through a block");
            level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());

            // A miss spends the shorter cooldown; a target the chains may not take (PvP off) spends nothing.
            CrownGems.select(crown, CatastropheGem.SHADOW_AMETHYST);
            CrownHelper.data(reaper).startCooldown(Ability.REAP, 0, 0);
            long now = CrownHelper.serverTime(reaper);
            victim.moveTo(ahead.x + 3, ahead.y, ahead.z, 180, 0);
            ActiveAbilities.handle(reaper, Ability.REAP, false, false);
            long missLeft = CrownHelper.data(reaper).remaining(Ability.REAP, now);
            helper.assertTrue(missLeft > 0 && missLeft <= HypercrownConfig.REAP_MISS_COOLDOWN.get() * 20L,
                    "a miss spent " + missLeft + " ticks of cooldown, not the miss's " + HypercrownConfig.REAP_MISS_COOLDOWN.get() * 20);
            CrownHelper.data(reaper).startCooldown(Ability.REAP, 0, 0);
            victim.moveTo(ahead.x, ahead.y, ahead.z, 180, 0);
            server.setPvpAllowed(false);
            ActiveAbilities.handle(reaper, Ability.REAP, false, false);
            helper.assertTrue(CrownHelper.data(reaper).remaining(Ability.REAP, now) == 0 && !Reap.rooted(victim), "a refused cast spent the cooldown or bound them");
            server.setPvpAllowed(true);
            CrownHelper.data(reaper).startCooldown(Ability.REAP, 0, 0);

            // The portals about a player open on the ground below them, where there is ground.
            helper.assertTrue(Reap.groundBelow(level, Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 1))), helper.absoluteVec(new Vec3(0, 1, 0)).y + 1) != null,
                    "no ground found under a spot on the test floor");
            helper.assertTrue(Reap.groundBelow(level, at, at.y) == null, "ground found under a spot high in the air");

            // Bound: held fast at once; three seconds on the chains snap, one totem goes (the one in hand, not the one
            // in the pack), and 40% of the health they have, armour or not.
            victim.setHealth(victim.getMaxHealth());
            victim.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
            victim.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            victim.getInventory().setItem(5, new ItemStack(Items.TOTEM_OF_UNDYING));
            Reap.Binding binding = Reap.bind(reaper, victim);
            helper.assertTrue(Reap.rooted(victim), "a bound player can still move");
            helper.assertTrue(Reap.totems(victim) == 2 && victim.getHealth() == victim.getMaxHealth(), "REAP struck before its chains snapped");
            runOut(binding);
            helper.assertTrue(Boolean.TRUE.equals(binding.landed()), "REAP's snap didn't land");
            helper.assertFalse(Reap.rooted(victim), "a player was still held fast after the snap");
            helper.assertTrue(Reap.totems(victim) == 1 && !victim.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
                    && victim.getInventory().getItem(5).is(Items.TOTEM_OF_UNDYING), "REAP should take only the held totem, left " + Reap.totems(victim));
            float share = (float) (double) HypercrownConfig.REAP_HEALTH_SHARE.get();
            float expected = victim.getMaxHealth() * (1 - share);
            helper.assertTrue(Math.abs(victim.getHealth() - expected) < 0.01, "REAP left " + victim.getHealth() + " health, not " + expected);

            // It never kills: a player nearly dead is left with a share of what they had.
            victim.setHealth(2);
            runOut(Reap.bind(reaper, victim));
            helper.assertTrue(victim.isAlive() && victim.getHealth() > 0 && victim.getHealth() < 2, "REAP on a nearly dead player left " + victim.getHealth());

            // Anything else: one chain, the same share.
            Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(1, 1, 1));
            husk.moveTo(ahead.x, ahead.y, ahead.z + 2, 180, 0);
            float huskBefore = husk.getHealth();
            Reap.Binding onHusk = Reap.bind(reaper, husk);
            helper.assertTrue(Reap.rooted(husk), "a bound husk can still move");
            runOut(onHusk);
            helper.assertTrue(husk.isAlive() && Math.abs(husk.getHealth() - huskBefore * (1 - share)) < 0.01, "REAP left a husk " + husk.getHealth());
            husk.discard();

            // Held off by the Time Quartz's invincibility (the moment after a hit): the chains snap, nothing is taken.
            victim.setHealth(victim.getMaxHealth());
            victim.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            ItemStack quartz = new ItemStack(ModRegistries.HYPERCROWN.get());
            CrownGems.add(quartz, CatastropheGem.TIME_QUARTZ, false);
            victim.setItemSlot(EquipmentSlot.HEAD, quartz);
            CrownHelper.data(victim).lastHurtTick = CrownHelper.serverTime(victim);
            helper.assertTrue(CrownHelper.has(victim, Ability.INVINCIBILITY_FRAMES), "the test's crown gives no Time Quartz invincibility");
            Reap.Binding heldOff = Reap.bind(reaper, victim);
            runOut(heldOff);
            helper.assertTrue(Boolean.FALSE.equals(heldOff.landed()), "REAP went through the Time Quartz's invincibility");
            helper.assertTrue(victim.getHealth() == victim.getMaxHealth(), "REAP hurt a player in their invincibility");
            helper.assertTrue(victim.getOffhandItem().is(Items.TOTEM_OF_UNDYING), "a held-off REAP didn't give the totem back");
            helper.assertFalse(Reap.rooted(victim), "a held-off REAP still held its target");
        } finally {
            level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
            server.setPvpAllowed(pvp);
            level.removePlayerImmediately(victim, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            reaper.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        }
        helper.succeed();
    }
}
