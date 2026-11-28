package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * Shadow Summon: an item, a creature and a build go in with Sneak + G and come out with G, last in first out; the
 * forbidden items (a gem, and a shulker box holding one), bosses and other players' pets are refused; a build takes
 * its chest's contents along, leaves air and spills nothing, won't come out into a filled space, and can't take
 * bedrock or be bigger than its limit; and all of it survives the player's data being saved and loaded (as on death).
 * The wearer is a FakePlayer high above the test floor, aimed by looking at points.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class ShadowSummonTests {
    private ShadowSummonTests() {}

    @GameTest(template = "test_floor", batch = "shadow_summon", timeoutTicks = 200)
    public static void shadowSummonStoresAndSummons(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer wearer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "summoner"));
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.SHADOW_AMETHYST, false);
        com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown); // every move unlocked: what is tested here is the move itself
        wearer.setItemSlot(EquipmentSlot.HEAD, crown);
        CrownPlayerData d = CrownHelper.data(wearer);
        // The box to take: 3 × 3 × 3 of stone, a chest of diamonds at its heart. The wearer stands above and in front.
        BlockPos min = helper.absolutePos(new BlockPos(2, 40, 8)), max = min.offset(2, 2, 2);
        Vec3 eye = Vec3.atLowerCornerOf(min).add(1.5, 6, -3);
        wearer.moveTo(eye.x, eye.y - wearer.getEyeHeight(), eye.z, 0, 0);
        AABB area = new AABB(Vec3.atLowerCornerOf(min).add(-8, -4, -6), Vec3.atLowerCornerOf(min).add(10, 10, 16));
        try {
            helper.assertTrue(CrownMoves.move(CatastropheGem.SHADOW_AMETHYST, 2) == Ability.SHADOW_SUMMON, "Shadow Summon is not the Shadow Amethyst's third move");

            // Items: a gem is refused, and so is a shulker box with one in it; a sword goes in.
            look(wearer, eye.add(0, 8, 0)); // at the sky: no creature, no block
            wearer.setItemInHand(InteractionHand.MAIN_HAND, CatastropheGem.VOID_EMERALD.stack());
            helper.assertFalse((ShadowSummon.use(wearer, true, 0) != ShadowSummon.Result.NONE), "the shadows took a catastrophe gem");
            ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
            shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(CatastropheGem.VOID_EMERALD.stack())));
            wearer.setItemInHand(InteractionHand.MAIN_HAND, shulker);
            helper.assertFalse((ShadowSummon.use(wearer, true, 0) != ShadowSummon.Result.NONE), "the shadows took a shulker box holding a gem");
            wearer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
            helper.assertTrue((ShadowSummon.use(wearer, true, 0) != ShadowSummon.Result.NONE), "the shadows didn't take a sword");
            helper.assertTrue(wearer.getMainHandItem().isEmpty() && d.shadowItem.is(Items.DIAMOND_SWORD), "the sword didn't go into the shadows");
            wearer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            helper.assertFalse((ShadowSummon.use(wearer, true, 0) != ShadowSummon.Result.NONE), "the shadows took a second item");
            wearer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

            // Creatures: a boss and someone else's pet are refused; a sheep goes in.
            Vec3 front = eye.add(0, -1.2, 5);
            WitherBoss wither = helper.spawnWithNoFreeWill(EntityType.WITHER, new BlockPos(1, 2, 1));
            wither.moveTo(front.x, front.y - 1.5, front.z, 0, 0);
            look(wearer, wither.getBoundingBox().getCenter());
            helper.assertTrue(ShadowSummon.aimedCreature(wearer) == wither, "Shadow Summon didn't find the wither in its sights");
            helper.assertFalse((ShadowSummon.use(wearer, true, 0) != ShadowSummon.Result.NONE), "the shadows took a boss");
            wither.discard();
            Wolf wolf = helper.spawnWithNoFreeWill(EntityType.WOLF, new BlockPos(1, 2, 1));
            wolf.setOwnerUUID(UUID.randomUUID());
            wolf.setTame(true, false);
            wolf.moveTo(front.x, front.y, front.z, 0, 0);
            look(wearer, wolf.getBoundingBox().getCenter());
            helper.assertFalse((ShadowSummon.use(wearer, true, 0) != ShadowSummon.Result.NONE), "the shadows took someone else's wolf");
            wolf.discard();
            Sheep sheep = helper.spawnWithNoFreeWill(EntityType.SHEEP, new BlockPos(1, 2, 1));
            sheep.moveTo(front.x, front.y, front.z, 0, 0);
            UUID sheepId = sheep.getUUID();
            look(wearer, sheep.getBoundingBox().getCenter());
            helper.assertTrue((ShadowSummon.use(wearer, true, 0) != ShadowSummon.Result.NONE), "the shadows didn't take a sheep");
            helper.assertTrue(sheep.isRemoved() && d.shadowCreature != null, "the sheep didn't go into the shadows");

            // Builds: a 3 × 3 × 3 box, one corner marked at the front bottom, the other on top at the back.
            for (BlockPos pos : BlockPos.betweenClosed(min, max)) level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
            BlockPos heart = min.offset(1, 1, 1);
            level.setBlock(heart, Blocks.CHEST.defaultBlockState(), 2);
            ((ChestBlockEntity) level.getBlockEntity(heart)).setItem(0, new ItemStack(Items.DIAMOND, 5));
            look(wearer, Vec3.atLowerCornerOf(min).add(0.5, 0.5, 0));
            helper.assertFalse((ShadowSummon.use(wearer, true, 0) != ShadowSummon.Result.NONE), "marking a corner spent the move");
            helper.assertTrue(min.equals(d.shadowCorner), "the first corner wasn't marked at " + min + " but at " + d.shadowCorner);
            look(wearer, Vec3.atLowerCornerOf(max).add(0.5, 1, 0.5));
            helper.assertTrue((ShadowSummon.use(wearer, true, 0) != ShadowSummon.Result.NONE), "the shadows didn't take the build");
            for (BlockPos pos : BlockPos.betweenClosed(min, max))
                helper.assertTrue(level.getBlockState(pos).isAir(), "the build left " + level.getBlockState(pos) + " at " + pos);
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(), "taking the build spilled items");
            helper.assertTrue(ShadowSummon.queue(wearer).equals(List.of(ShadowSummon.Kind.BUILD, ShadowSummon.Kind.CREATURE, ShadowSummon.Kind.ITEM)),
                    "the shadows would give back " + ShadowSummon.queue(wearer) + ", not the last first");

            // Kept as the player's data is saved and loaded, as on death.
            CrownPlayerData copy = new CrownPlayerData();
            copy.deserializeNBT(level.registryAccess(), d.serializeNBT(level.registryAccess()));
            helper.assertTrue(copy.shadowItem.is(Items.DIAMOND_SWORD) && copy.shadowCreature != null && copy.shadowBuild != null
                    && copy.shadowOrder.equals(d.shadowOrder), "what the shadows keep didn't survive saving");

            // The build comes out first, standing on the pad looked at, but not into a filled space.
            BlockPos pad = min.offset(1, -1, 8);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setBlock(pad.offset(x, 0, z), Blocks.STONE.defaultBlockState(), 2);
            BlockPos landing = pad.offset(-1, 1, -1), block = landing.offset(0, 2, 2);
            level.setBlock(block, Blocks.STONE.defaultBlockState(), 2);
            look(wearer, Vec3.atLowerCornerOf(pad).add(0.5, 1, 0.5));
            helper.assertFalse((ShadowSummon.use(wearer, false, 0) != ShadowSummon.Result.NONE), "the build came out into a filled space");
            helper.assertTrue(d.shadowBuild != null, "a build that couldn't come out was lost");
            level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
            // Summoning waits for the cooldown; storing never does. What is held is named, next out first.
            helper.assertTrue(ShadowSummon.use(wearer, false, 400) == ShadowSummon.Result.NONE, "something came out during the cooldown");
            List<String> held = ShadowSummon.names(wearer).stream().map(net.minecraft.network.chat.Component::getString).toList();
            helper.assertTrue(held.size() == 3 && held.get(0).contains("3") && held.get(1).contains("Sheep") && held.get(2).contains("Sword"),
                    "the shadows' contents read " + held);
            helper.assertTrue((ShadowSummon.use(wearer, false, 0) != ShadowSummon.Result.NONE), "the build didn't come out");
            helper.assertTrue(level.getBlockState(landing).is(Blocks.STONE) && level.getBlockState(landing.offset(2, 2, 2)).is(Blocks.STONE),
                    "the build didn't stand on the pad (" + level.getBlockState(landing) + ")");
            helper.assertTrue(level.getBlockEntity(landing.offset(1, 1, 1)) instanceof ChestBlockEntity chest
                    && chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 5, "the build's chest lost its diamonds");

            // Then the sheep, the same one, on top of the build.
            look(wearer, Vec3.atLowerCornerOf(landing).add(1.5, 3, 1.5));
            helper.assertTrue((ShadowSummon.use(wearer, false, 0) != ShadowSummon.Result.NONE), "the sheep didn't come out");
            Entity back = level.getEntity(sheepId);
            helper.assertTrue(back instanceof Sheep && Math.abs(back.getY() - (landing.getY() + 3)) < 0.01, "the sheep didn't come back on top of the build");
            back.discard();

            // Then the sword, into the empty hand.
            helper.assertTrue((ShadowSummon.use(wearer, false, 0) != ShadowSummon.Result.NONE) && wearer.getMainHandItem().is(Items.DIAMOND_SWORD), "the sword didn't come back to the hand");
            helper.assertFalse((ShadowSummon.use(wearer, false, 0) != ShadowSummon.Result.NONE), "the empty shadows gave something");

            // Bedrock can't be taken; nor a box past the limit.
            wearer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            BlockPos bedrock = min.offset(0, 0, 0);
            level.setBlock(bedrock, Blocks.BEDROCK.defaultBlockState(), 2);
            look(wearer, Vec3.atLowerCornerOf(bedrock).add(0.5, 0.5, 0));
            ShadowSummon.use(wearer, true, 0);
            helper.assertFalse((ShadowSummon.use(wearer, true, 0) != ShadowSummon.Result.NONE), "the shadows took bedrock");
            helper.assertTrue(level.getBlockState(bedrock).is(Blocks.BEDROCK) && d.shadowBuild == null, "bedrock went into the shadows");
            d.shadowCorner = bedrock.offset(-40, 0, 0);
            level.setBlock(bedrock, Blocks.STONE.defaultBlockState(), 2);
            helper.assertFalse((ShadowSummon.use(wearer, true, 0) != ShadowSummon.Result.NONE), "the shadows took a build past its size limit");
            helper.assertTrue(level.getBlockState(bedrock).is(Blocks.STONE), "a build past the limit was taken");
        } finally {
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(area.minX, area.minY, area.minZ), BlockPos.containing(area.maxX, area.maxY, area.maxZ)))
                if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            for (Entity entity : level.getEntities((Entity) null, area, entity -> !(entity instanceof net.minecraft.world.entity.player.Player))) entity.discard();
            d.shadowItem = ItemStack.EMPTY;
            d.shadowCreature = null;
            d.shadowBuild = null;
            d.shadowOrder.clear();
            d.shadowCorner = null;
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            wearer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    private static void look(ServerPlayer player, Vec3 at) {
        player.lookAt(EntityAnchorArgument.Anchor.EYES, at);
    }
}
