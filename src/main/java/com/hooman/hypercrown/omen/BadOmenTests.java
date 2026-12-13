package com.hooman.hypercrown.omen;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * The bad omens. Players that must be hurt are real ServerPlayers with a connection to nowhere (a FakePlayer can't be
 * hurt), in survival, without join protection; they aren't in the server's player list, so each omen's per-second work
 * is run on them directly. In a batch of their own, since an omen is world-wide.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class BadOmenTests {
    private BadOmenTests() {}

    private static ServerPlayer target(GameTestHelper helper, String name, Vec3 relative) {
        ServerLevel level = helper.getLevel();
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, net.minecraft.server.level.ClientInformation.createDefault());
        net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
        Vec3 at = onGround(helper, relative);
        player.moveTo(at.x, at.y, at.z, 0, 0);
        level.addNewPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, player, 0, "spawnInvulnerableTime");
        player.getInventory().clearContent();
        player.setHealth(player.getMaxHealth());
        return player;
    }

    /** Where to stand at a spot in the test (its x and z): on the first solid block from the top of the test down. */
    public static Vec3 onGround(GameTestHelper helper, Vec3 relative) {
        ServerLevel level = helper.getLevel();
        Vec3 at = helper.absoluteVec(new Vec3(relative.x, 4, relative.z));
        BlockPos pos = BlockPos.containing(at);
        while (pos.getY() > level.getMinBuildHeight() && !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP))
            pos = pos.below();
        return new Vec3(at.x, pos.getY(), at.z);
    }

    /** A spot on the floor, relative to the test, for spawning. */
    private static Vec3 relative(GameTestHelper helper, double x, double z) {
        return onGround(helper, new Vec3(x, 0, z)).subtract(helper.absoluteVec(Vec3.ZERO));
    }

    private static void remove(ServerPlayer player) {
        player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }

    /** Off by default: no bad omen can come unless the config turns them on. Once on, about 3 omens in 10 are bad. */
    @GameTest(template = "test_floor", batch = "bad_omens")
    public static void badOmensAreOffByDefault(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        helper.assertFalse(HypercrownConfig.BAD_OMENS.getDefault(), "bad omens are on by default");
        int good = 0, bad = 0;
        for (Omen omen : Omen.values()) {
            if (omen.bad()) {
                bad += omen.weight();
                if (!HypercrownConfig.BAD_OMENS.get()) helper.assertFalse(Omens.eligible(server, omen), omen.id() + " can come with bad omens off");
            } else good += omen.weight();
        }
        helper.assertTrue(Omens.eligible(server, Omen.GOLDEN_HOUR) || HypercrownConfig.DISABLED_OMENS.get().contains("golden_hour"), "a good omen can't come");
        double share = bad / (double) (good + bad);
        helper.assertTrue(share > 0.25 && share < 0.35, "with every bad omen on, " + share + " of omens would be bad, not about 3 in 10");
        helper.succeed();
    }

    /** The Glaring Sun: looking at the sun at noon hurts, through armour; looking away, or with a roof over you, doesn't. Glass is no roof. */
    @GameTest(template = "test_floor", batch = "bad_omens")
    public static void glaringSunBurnsThoseWhoStare(GameTestHelper helper) {
        // The world's time and weather are left alone (other tests are running): the sun's place is passed in.
        ServerLevel level = helper.getLevel();
        ServerPlayer player = target(helper, "sun_starer", new Vec3(1.5, 1, 1.5));
        BlockPos roof = BlockPos.containing(player.getEyePosition()).above(3);
        BlockState roofWas = level.getBlockState(roof);
        Vec3 noon = BadOmens.sunAt(0), midnight = BadOmens.sunAt(0.5f), sunrise = BadOmens.sunAt(0.75f);
        try {
            helper.assertTrue(noon.y > 0.99 && midnight.y < -0.99 && sunrise.x > 0.99, "the sun isn't overhead at noon, under at midnight and east at sunrise: "
                    + noon + ", " + midnight + ", " + sunrise);
            player.setXRot(-90);
            helper.assertTrue(BadOmens.staring(player, noon, false), "looking straight up at noon (through the test's barrier ceiling) isn't looking at the sun");
            helper.assertFalse(BadOmens.staring(player, noon, true), "the sun burned through rain clouds");
            helper.assertFalse(BadOmens.staring(player, midnight, false), "the sun burned at midnight");
            player.setXRot(60);
            helper.assertFalse(BadOmens.staring(player, noon, false), "looking down counted as looking at the sun");
            player.setXRot(-90);
            level.setBlockAndUpdate(roof, Blocks.STONE.defaultBlockState());
            helper.assertFalse(BadOmens.staring(player, noon, false), "the sun burned through a roof");
            level.setBlockAndUpdate(roof, Blocks.GLASS.defaultBlockState());
            helper.assertTrue(BadOmens.staring(player, noon, false), "glass kept the sun off");
            level.setBlockAndUpdate(roof, roofWas);

            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
            player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
            float before = player.getHealth();
            BadOmens.burn(player);
            helper.assertTrue(Math.abs(before - player.getHealth() - BadOmens.SUN_DAMAGE) < 0.01,
                    "the sun didn't burn through armour for " + BadOmens.SUN_DAMAGE + ": " + (before - player.getHealth()));
            helper.assertTrue(player.getDeltaMovement().y <= 0, "the sun's burn knocked the player up");
        } finally {
            level.setBlockAndUpdate(roof, roofWas);
            remove(player);
        }
        helper.succeed();
    }

    /** Powder Kegs: a lit animal swells, blows up (hurting what is near, breaking nothing); one killed by a player blows up too; pets and named ones are spared. */
    @GameTest(template = "test_floor", batch = "bad_omens_kegs", timeoutTicks = 120)
    public static void powderKegsBlowUp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        // On the test's 3 by 3 floor: the player in one corner, cows two blocks off.
        ServerPlayer player = target(helper, "keg_victim", new Vec3(0.5, 1, 0.5));
        Cow keg = helper.spawn(EntityType.COW, relative(helper, 2.5, 0.5));
        Cow killed = helper.spawn(EntityType.COW, relative(helper, 0.5, 2.5));
        Cow named = helper.spawn(EntityType.COW, relative(helper, 2.5, 2.5));
        Wolf pet = helper.spawn(EntityType.WOLF, relative(helper, 1.5, 2.5));
        for (Cow cow : java.util.List.of(keg, killed, named)) cow.setNoAi(true);
        pet.setNoAi(true);
        named.setCustomName(Component.literal("Bessie"));
        pet.tame(FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "pet_owner")));
        BlockPos floor = BlockPos.containing(keg.position()).below();
        BlockState floorWas = level.getBlockState(floor);
        Omens.start(server, Omen.POWDER_KEGS);
        try {
            helper.assertTrue(BadOmens.spared(named) && BadOmens.spared(pet) && !BadOmens.spared(keg), "pets and named animals aren't spared, or others are");
            helper.assertTrue(BadOmens.light(keg) && BadOmens.lit(keg), "a cow couldn't be lit");
            helper.assertFalse(BadOmens.light(keg), "a lit cow was lit twice");
        } catch (RuntimeException e) {
            Omens.end(server);
            remove(player);
            throw e;
        }
        helper.runAfterDelay(BadOmens.KEG_FUSE / 2, () -> helper.assertTrue(keg.getScale() > 1.05, "a lit cow didn't swell: " + keg.getScale()));
        helper.runAfterDelay(BadOmens.KEG_FUSE + 5, () -> {
            try {
                helper.assertTrue(keg.isRemoved(), "a lit cow didn't blow up");
                helper.assertTrue(player.getHealth() < player.getMaxHealth(), "the blast didn't hurt a player 2 blocks away");
                helper.assertTrue(level.getBlockState(floor).equals(floorWas), "the blast broke a block");
                player.setHealth(player.getMaxHealth());
                player.invulnerableTime = 0;
                killed.hurt(level.damageSources().playerAttack(FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "keg_killer"))), 1000);
            } catch (RuntimeException e) {
                Omens.end(server);
                remove(player);
                throw e;
            }
        });
        helper.runAfterDelay(BadOmens.KEG_FUSE + 10, () -> {
            try {
                helper.assertTrue(!killed.isAlive() && player.getHealth() < player.getMaxHealth(), "a cow killed by a player didn't blow up");
            } finally {
                Omens.end(server);
                remove(player);
            }
            helper.succeed();
        });
    }

    /** The Beasts Turn: a cow goes for the nearest player and hits them; when the omen ends, it stops. */
    @GameTest(template = "test_floor", batch = "bad_omens_beasts", timeoutTicks = 120)
    public static void beastsTurnOnPlayers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        ServerPlayer player = target(helper, "beast_prey", new Vec3(0.5, 1, 0.5));
        Cow cow = helper.spawn(EntityType.COW, relative(helper, 2.5, 2.5));
        BadOmens.Hunt hunt = null;
        for (WrappedGoal goal : cow.goalSelector.getAvailableGoals()) if (goal.getGoal() instanceof BadOmens.Hunt h) hunt = h;
        helper.assertTrue(hunt != null, "a new cow wasn't given the hunt");
        helper.assertFalse(hunt.canUse(), "a cow hunted with no omen under way");
        Omens.start(server, Omen.BEASTS_TURN);
        BadOmens.Hunt found = hunt;
        helper.runAfterDelay(60, () -> {
            try {
                helper.assertTrue(player.getHealth() < player.getMaxHealth(), "the cow never hit the player: cow at " + cow.position() + ", player at "
                        + player.position() + ", omen " + Omens.active(server, Omen.BEASTS_TURN) + ", hunting " + found.canContinueToUse()
                        + ", difficulty " + level.getDifficulty());
                Omens.end(server);
                helper.assertFalse(found.canUse() || found.canContinueToUse(), "the cow kept hunting after the omen ended");
            } finally {
                Omens.end(server);
                remove(player);
            }
            helper.succeed();
        });
    }

    /** Leaden Hour doubles fall damage; Butterfingers drops the held item in front of the player. */
    @GameTest(template = "test_floor", batch = "bad_omens_fall")
    public static void leadenHourAndButterfingers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "butterfingers"));
        Vec3 at = helper.absoluteVec(new Vec3(2.5, 1, 2.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        player.getInventory().clearContent();
        try {
            Omens.start(server, Omen.LEADEN_HOUR);
            LivingFallEvent fall = new LivingFallEvent(player, 10, 1);
            NeoForge.EVENT_BUS.post(fall);
            helper.assertTrue(Math.abs(fall.getDamageMultiplier() - 2) < 1e-6, "Leaden Hour didn't double fall damage: " + fall.getDamageMultiplier());
            Omens.end(server);
            LivingFallEvent plain = new LivingFallEvent(player, 10, 1);
            NeoForge.EVENT_BUS.post(plain);
            helper.assertTrue(plain.getDamageMultiplier() == 1, "fall damage stayed doubled after Leaden Hour");

            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
            helper.assertTrue(BadOmens.slip(player), "Butterfingers found nothing to drop");
            helper.assertTrue(player.getMainHandItem().isEmpty(), "the sword stayed in hand");
            helper.assertTrue(!level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4), e -> e.getItem().is(Items.DIAMOND_SWORD)).isEmpty(),
                    "the sword didn't land near the player");
            helper.assertFalse(BadOmens.slip(player), "Butterfingers dropped something from an empty hand");
        } finally {
            Omens.end(server);
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(8))) item.discard();
        }
        helper.succeed();
    }
}
