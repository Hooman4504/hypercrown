package com.hooman.hypercrown.item;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * The Ender Bundle: dying with an empty one drops only it, everything inside in the slot it came from; Take all puts it
 * all back where it was (armour worn), and nothing can be put in. Test players are real ServerPlayers with a connection
 * to nowhere (a FakePlayer can't die), in survival.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class EnderBundleTests {
    private EnderBundleTests() {}

    private static ServerPlayer player(GameTestHelper helper, UUID id, String name) {
        ServerLevel level = helper.getLevel();
        GameProfile profile = new GameProfile(id, name);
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
        return player;
    }

    @GameTest(template = "test_floor", batch = "ender_bundle", timeoutTicks = 60)
    public static void enderBundleCatchesEverythingAndGivesItBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        UUID id = UUID.randomUUID();
        ServerPlayer player = player(helper, id, "bundle_test");
        Vec3 where = player.position();
        try {
            var inventory = player.getInventory();
            inventory.setItem(0, new ItemStack(Items.IRON_SWORD));
            inventory.setItem(5, new ItemStack(ModRegistries.ENDER_BUNDLE.get()));
            inventory.setItem(20, new ItemStack(Items.DIRT, 37));
            inventory.setItem(39, new ItemStack(Items.DIAMOND_HELMET)); // worn
            inventory.setItem(40, new ItemStack(Items.SHIELD));         // offhand
            player.kill();
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(where, where).inflate(6), ItemEntity::isAlive);
            helper.assertTrue(drops.size() == 1, "dying with an Ender Bundle dropped " + drops.size() + " things, not one");
            ItemStack bundle = drops.get(0).getItem();
            helper.assertTrue(bundle.is(ModRegistries.ENDER_BUNDLE.get()) && !EnderBundleItem.isEmpty(bundle), "what dropped isn't a filled bundle: " + bundle);
            var items = EnderBundleItem.contents(bundle);
            helper.assertTrue(items.get(0).is(Items.IRON_SWORD) && items.get(20).is(Items.DIRT) && items.get(20).getCount() == 37
                    && items.get(39).is(Items.DIAMOND_HELMET) && items.get(40).is(Items.SHIELD), "things weren't kept in the slots they came from: " + items);
            helper.assertTrue(bundle.get(ModRegistries.BUNDLE_OWNER.get()) != null
                    && bundle.get(ModRegistries.BUNDLE_OWNER.get()).id().equals(id), "the bundle doesn't know whose it is");
            helper.assertTrue(drops.get(0).isInvulnerable() || drops.get(0).getAge() == -32768 || drops.get(0).lifespan > 6000, "the dropped bundle isn't kept");
            drops.forEach(Entity::discard);

            // Back again (the same player, as if respawned), the bundle in hand on the last hotbar slot.
            ServerPlayer again = player(helper, id, "bundle_test");
            again.getInventory().selected = 8;
            again.getInventory().setItem(8, bundle);
            EnderBundleMenu menu = new EnderBundleMenu(1, again.getInventory(), InteractionHand.MAIN_HAND);
            helper.assertFalse(menu.slots.get(0).mayPlace(new ItemStack(Items.STONE)), "things can be put into the bundle");
            menu.clickMenuButton(again, EnderBundleMenu.TAKE_ALL);
            var back = again.getInventory();
            helper.assertTrue(back.getItem(0).is(Items.IRON_SWORD) && back.getItem(20).is(Items.DIRT) && back.getItem(39).is(Items.DIAMOND_HELMET)
                    && back.getItem(40).is(Items.SHIELD), "Take all didn't put things back where they were");
            helper.assertTrue(back.getItem(8).is(ModRegistries.ENDER_BUNDLE.get()) && EnderBundleItem.isEmpty(back.getItem(8)),
                    "the bundle isn't empty again after Take all");
            level.removePlayerImmediately(again, Entity.RemovalReason.DISCARDED);
        } finally {
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "ender_bundle_none", timeoutTicks = 60)
    public static void withoutABundleEverythingDrops(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = player(helper, UUID.randomUUID(), "no_bundle_test");
        Vec3 where = player.position();
        try {
            player.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
            player.getInventory().setItem(20, new ItemStack(Items.DIRT, 5));
            player.kill();
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(where, where).inflate(6), ItemEntity::isAlive);
            helper.assertTrue(drops.size() == 2, "without a bundle, " + drops.size() + " things dropped, not 2");
            drops.forEach(Entity::discard);
        } finally {
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
        helper.succeed();
    }
}
