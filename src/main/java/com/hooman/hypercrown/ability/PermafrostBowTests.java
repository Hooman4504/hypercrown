package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.entity.FrostArrow;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.item.PermafrostBowItem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** The Permafrost Bow: making it, its shots by how long it is held, its arrows' hurt, fires put out, gliders downed, the hand it shares with Glaciate. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class PermafrostBowTests {
    private PermafrostBowTests() {}

    /** A spot {@code height} above the test (each test its own height: tests run side by side), its chunk kept ticking. */
    private static Vec3 spot(GameTestHelper helper, int height) {
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, height, 0);
        ChunkPos chunk = new ChunkPos(BlockPos.containing(at));
        helper.getLevel().setChunkForced(chunk.x, chunk.z, true);
        return at;
    }

    /** A stone floor 3 across either side, from {@code z0} to {@code z1} along, and the air above it cleared. */
    private static void floor(GameTestHelper helper, Vec3 at, int z0, int z1) {
        ServerLevel level = helper.getLevel();
        BlockPos base = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-3, -1, z0), base.offset(3, 4, z1)))
            level.setBlock(pos, pos.getY() == base.getY() - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
    }

    /** A crowned wearer, the Frost Topaz's moves theirs, holding a stick, looking {@code pitch} down (south). */
    private static ServerPlayer wearer(GameTestHelper helper, Vec3 at, float pitch) {
        ServerPlayer wearer = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "bow"));
        wearer.moveTo(at.x, at.y, at.z, 0, pitch);
        wearer.setOnGround(true);
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.FROST_TOPAZ, false);
        CrownMoves.unlockAll(crown);
        CrownGems.select(crown, CatastropheGem.FROST_TOPAZ);
        wearer.setItemSlot(EquipmentSlot.HEAD, crown);
        wearer.getInventory().selected = 0;
        wearer.getInventory().setItem(0, new ItemStack(Items.STICK));
        wearer.getInventory().setItem(Glaciate.OFFHAND, new ItemStack(Items.APPLE));
        CrownPlayerData data = CrownHelper.data(wearer);
        data.startCooldown(Ability.PERMAFROST, 0, 0);
        data.startCooldown(Ability.GLACIATE, 0, 0);
        data.bowStash = ItemStack.EMPTY;
        data.bowSlot = -1;
        data.glaciateForm = 0;
        data.lastPvpTick = -10_000;
        return wearer;
    }

    private static void press(ServerPlayer wearer, Ability ability) {
        ActiveAbilities.handle(wearer, ability, false, false);
    }

    @GameTest(template = "test_floor", batch = "permafrost_bow_shots", timeoutTicks = 100)
    public static void permafrostBowShootsByHowLongItIsHeld(GameTestHelper helper) {
        helper.assertTrue(CrownMoves.move(CatastropheGem.FROST_TOPAZ, 0) == Ability.PERMAFROST, "the Permafrost Bow isn't the Frost Topaz's first move");
        Vec3 at = spot(helper, 110);
        floor(helper, at, -2, 4);
        ServerPlayer wearer = wearer(helper, at, 90); // looking straight down: the arrows go into the floor at their feet
        CrownPlayerData data = CrownHelper.data(wearer);
        var inv = wearer.getInventory();
        press(wearer, Ability.PERMAFROST);
        ItemStack bow = inv.getItem(0);
        helper.assertTrue(bow.getItem() instanceof PermafrostBowItem, "the bow wasn't made in the hand: " + bow);
        helper.assertTrue(PermafrostBowItem.arrows(bow) == CrownTuning.BOW_ARROWS, "the bow didn't have its four arrows: " + PermafrostBowItem.arrows(bow));
        helper.assertTrue(data.bowStash.is(Items.STICK), "what was in the hand wasn't set aside: " + data.bowStash);
        long now = CrownHelper.serverTime(wearer);
        helper.assertTrue(data.remaining(Ability.PERMAFROST, now) == 0, "making the bow started the cooldown");
        // Which shot a draw makes, by how long it was held and what is left in it.
        helper.assertTrue(PermafrostBow.shotFor(5, 4) == PermafrostBow.Shot.SHOT && PermafrostBow.shotFor(CrownTuning.BOW_HEAVY_TICKS, 4) == PermafrostBow.Shot.HEAVY
                && PermafrostBow.shotFor(CrownTuning.BOW_GREAT_TICKS, 4) == PermafrostBow.Shot.GREAT, "the shots don't follow how long it is held");
        helper.assertTrue(PermafrostBow.shotFor(CrownTuning.BOW_GREAT_TICKS, 3) == PermafrostBow.Shot.HEAVY
                && PermafrostBow.shotFor(CrownTuning.BOW_GREAT_TICKS, 1) == PermafrostBow.Shot.SHOT, "a shot was made without the arrows for it");
        // Too short a draw: nothing.
        helper.assertTrue(PermafrostBow.shoot(wearer, 1) == null && PermafrostBow.arrows(wearer) == 4, "a twitch of the string shot an arrow");
        FrostArrow shot = PermafrostBow.shoot(wearer, CrownTuning.BOW_DRAW_TICKS);
        helper.assertTrue(shot != null && shot.shot() == PermafrostBow.Shot.SHOT, "a full draw didn't shoot an arrow");
        helper.assertTrue(shot.getDeltaMovement().length() > 5, "the arrow wasn't fast: " + shot.getDeltaMovement().length());
        helper.assertTrue(PermafrostBow.arrows(wearer) == 3 && PermafrostBowItem.arrows(inv.getItem(0)) == 3, "a shot didn't spend one arrow");
        FrostArrow heavy = PermafrostBow.shoot(wearer, CrownTuning.BOW_HEAVY_TICKS);
        helper.assertTrue(heavy != null && heavy.shot() == PermafrostBow.Shot.HEAVY, "held 1.5 seconds, it wasn't a heavy shot");
        helper.assertTrue(heavy.getDeltaMovement().length() > shot.getDeltaMovement().length(), "the heavy shot wasn't faster");
        helper.assertTrue(PermafrostBow.arrows(wearer) == 1, "the heavy shot didn't spend two arrows: " + PermafrostBow.arrows(wearer));
        // One left: held long, it is only a shot, and the bow is gone after it.
        FrostArrow last = PermafrostBow.shoot(wearer, CrownTuning.BOW_GREAT_TICKS);
        helper.assertTrue(last != null && last.shot() == PermafrostBow.Shot.SHOT, "the last arrow was more than a shot");
        helper.assertFalse(PermafrostBow.out(wearer), "the bow was still out with no arrows");
        helper.assertTrue(inv.getItem(0).is(Items.STICK), "the stick didn't come back: " + inv.getItem(0));
        helper.assertTrue(data.remaining(Ability.PERMAFROST, CrownHelper.serverTime(wearer)) > 20, "the bow's going didn't start the cooldown");
        // On its cooldown: nothing. Then a fresh bow, held four seconds: all four in one great shot.
        press(wearer, Ability.PERMAFROST);
        helper.assertFalse(PermafrostBow.out(wearer), "the bow was made on its cooldown");
        data.startCooldown(Ability.PERMAFROST, 0, 0);
        press(wearer, Ability.PERMAFROST);
        FrostArrow great = PermafrostBow.shoot(wearer, CrownTuning.BOW_GREAT_TICKS);
        helper.assertTrue(great != null && great.shot() == PermafrostBow.Shot.GREAT, "held four seconds with all four, it wasn't a great shot");
        helper.assertTrue(great.getDeltaMovement().length() > heavy.getDeltaMovement().length(), "the great shot wasn't the fastest");
        helper.assertFalse(PermafrostBow.out(wearer), "the great shot didn't spend all four");
        // A last bow, left alone: it melts back into the stick.
        data.startCooldown(Ability.PERMAFROST, 0, 0);
        press(wearer, Ability.PERMAFROST);
        PermafrostBow.meltSoon(wearer);
        helper.startSequence()
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertFalse(PermafrostBow.out(wearer), "left alone, the bow didn't melt");
                    helper.assertTrue(inv.getItem(0).is(Items.STICK), "it didn't melt back into the stick: " + inv.getItem(0));
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "permafrost_bow_hit", timeoutTicks = 100)
    public static void permafrostBowArrowsHurtAndSlow(GameTestHelper helper) {
        Vec3 at = spot(helper, 118);
        floor(helper, at, -2, 9);
        ServerLevel level = helper.getLevel();
        // A wall behind the husk, so a miss goes nowhere else.
        BlockPos wall = BlockPos.containing(at).offset(0, 0, 9);
        for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-3, 0, 0), wall.offset(3, 4, 0))) level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
        ServerPlayer wearer = wearer(helper, at, 0);
        Husk husk = EntityType.HUSK.create(level);
        husk.moveTo(at.x, at.y, at.z + 4, 180, 0);
        husk.goalSelector.removeAllGoals(goal -> true);
        husk.targetSelector.removeAllGoals(goal -> true);
        ChunkPos chunk = new ChunkPos(husk.blockPosition());
        level.setChunkForced(chunk.x, chunk.z, true);
        level.addFreshEntity(husk);
        float before = husk.getHealth();
        press(wearer, Ability.PERMAFROST);
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> PermafrostBow.shoot(wearer, CrownTuning.BOW_DRAW_TICKS))
                .thenIdle(3)
                .thenExecute(() -> {
                    // 9 at the crown's strength (one gem: a little over half), less the husk's armour.
                    helper.assertTrue(husk.getHealth() <= before - 3, "the arrow didn't hurt the husk: " + husk.getHealth() + " of " + before);
                    helper.assertTrue(husk.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the arrow didn't slow the husk");
                    helper.assertTrue(level.getEntitiesOfClass(FrostArrow.class, husk.getBoundingBox().inflate(12)).isEmpty(), "the arrow didn't break where it hit");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "permafrost_bow_fire", timeoutTicks = 100)
    public static void permafrostBowPutsOutFires(GameTestHelper helper) {
        Vec3 at = spot(helper, 126);
        floor(helper, at, -2, 11);
        ServerLevel level = helper.getLevel();
        BlockPos base = BlockPos.containing(at);
        BlockPos near = base.offset(2, 0, 3), alsoNear = base.offset(-2, 0, -1), far = base.offset(0, 0, 10);
        for (BlockPos fire : new BlockPos[]{near, alsoNear, far}) level.setBlock(fire, Blocks.FIRE.defaultBlockState(), 2);
        ServerPlayer wearer = wearer(helper, at, 90); // straight down, at their feet
        // Something burning beside where it lands (a husk: a test's stand-in player isn't in the world to be found).
        Husk burning = EntityType.HUSK.create(level);
        burning.moveTo(at.x + 2, at.y, at.z + 1, 0, 0);
        burning.goalSelector.removeAllGoals(goal -> true);
        level.addFreshEntity(burning);
        burning.igniteForSeconds(10);
        press(wearer, Ability.PERMAFROST);
        PermafrostBow.shoot(wearer, CrownTuning.BOW_DRAW_TICKS);
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(level.getBlockState(near).isAir() && level.getBlockState(alsoNear).isAir(), "fire near where the arrow landed burned on");
                    helper.assertTrue(level.getBlockState(far).is(Blocks.FIRE), "fire ten blocks off was put out");
                    helper.assertFalse(burning.isOnFire(), "the husk burning beside where it landed wasn't put out");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "permafrost_bow_glide", timeoutTicks = 100)
    public static void permafrostBowDownsGliders(GameTestHelper helper) {
        Vec3 at = spot(helper, 134);
        floor(helper, at, -2, 4);
        ServerLevel level = helper.getLevel();
        ServerPlayer wearer = wearer(helper, at, 0);
        ServerPlayer glider = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "glider"));
        glider.moveTo(at.x, at.y + 2, at.z + 3, 180, 0);
        glider.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
        CrownHelper.data(glider).lastPvpTick = -10_000;
        glider.startFallFlying();
        helper.assertTrue(glider.isFallFlying(), "the glider wasn't gliding to begin with");
        FrostArrow arrow = new FrostArrow(level, wearer, PermafrostBow.Shot.SHOT, 1);
        PermafrostBow.hit(arrow, wearer, glider, PermafrostBow.Shot.SHOT, 1);
        helper.assertFalse(glider.isFallFlying(), "the hit didn't knock the glider out of the glide");
        helper.assertTrue(PermafrostBow.grounded(glider), "the glider wasn't kept from gliding");
        glider.startFallFlying();
        PermafrostBow.keepGrounded(glider);
        helper.assertFalse(glider.isFallFlying(), "the glider glided again at once");
        helper.assertTrue(glider.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the glider wasn't slowed");
        helper.startSequence()
                .thenIdle(CrownTuning.BOW_GROUND_TICKS + 2)
                .thenExecute(() -> helper.assertFalse(PermafrostBow.grounded(glider), "the glider was kept from gliding for good"))
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "permafrost_bow_hand", timeoutTicks = 100)
    public static void permafrostBowSharesTheHandWithGlaciate(GameTestHelper helper) {
        Vec3 at = spot(helper, 142);
        floor(helper, at, -2, 4);
        ServerPlayer wearer = wearer(helper, at, 0);
        CrownPlayerData data = CrownHelper.data(wearer);
        var inv = wearer.getInventory();
        // A Glaciate hammer in the hand, then the bow: the hammer goes, its cooldown starts, the stick is set aside for the bow.
        press(wearer, Ability.GLACIATE);
        helper.assertTrue(Glaciate.out(wearer) == Glaciate.Form.HAMMER, "no hammer to begin with");
        press(wearer, Ability.PERMAFROST);
        long now = CrownHelper.serverTime(wearer);
        helper.assertTrue(Glaciate.out(wearer) == null, "the hammer stayed with the bow in the same hand");
        helper.assertTrue(data.remaining(Ability.GLACIATE, now) > 0, "the hammer's going didn't start Glaciate's cooldown");
        helper.assertTrue(inv.getItem(0).getItem() instanceof PermafrostBowItem && data.bowStash.is(Items.STICK), "the bow didn't take the hand, the stick set aside");
        // The shield goes in the off hand: the bow stays.
        data.startCooldown(Ability.GLACIATE, 0, 0);
        data.glaciateForm = Glaciate.Form.SHIELD.ordinal();
        press(wearer, Ability.GLACIATE);
        helper.assertTrue(Glaciate.out(wearer) == Glaciate.Form.SHIELD && PermafrostBow.out(wearer), "the shield and the bow weren't both out");
        // Changed to a hammer, it wants the hand: the bow goes, and its cooldown starts.
        press(wearer, Ability.GLACIATE);
        helper.assertTrue(Glaciate.out(wearer) == Glaciate.Form.HAMMER, "the shield didn't become a hammer");
        helper.assertFalse(PermafrostBow.out(wearer), "the bow stayed with the hammer in the same hand");
        helper.assertTrue(data.remaining(Ability.PERMAFROST, CrownHelper.serverTime(wearer)) > 0, "the bow's going didn't start its cooldown");
        helper.assertTrue(inv.getItem(Glaciate.OFFHAND).is(Items.APPLE), "the apple didn't come back to the off hand");
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "permafrost_bow_blast", timeoutTicks = 100)
    public static void permafrostBowGreatShotBlasts(GameTestHelper helper) {
        Vec3 at = spot(helper, 158);
        floor(helper, at, -2, 6);
        ServerLevel level = helper.getLevel();
        ServerPlayer wearer = wearer(helper, at, 90); // straight down, at their feet
        Husk husk = EntityType.HUSK.create(level);
        husk.moveTo(at.x, at.y, at.z + 3, 0, 0);
        husk.goalSelector.removeAllGoals(goal -> true);
        husk.targetSelector.removeAllGoals(goal -> true);
        // Its chunk kept ticking: one over a chunk border from the test's own would never move.
        ChunkPos chunk = new ChunkPos(husk.blockPosition());
        level.setChunkForced(chunk.x, chunk.z, true);
        level.addFreshEntity(husk);
        float before = husk.getHealth();
        double startZ = husk.getZ();
        press(wearer, Ability.PERMAFROST);
        helper.startSequence()
                .thenIdle(5) // the husk's chunk ticking first
                .thenExecute(() -> {
                    FrostArrow great = PermafrostBow.shoot(wearer, CrownTuning.BOW_GREAT_TICKS);
                    helper.assertTrue(great != null && great.shot() == PermafrostBow.Shot.GREAT, "no great shot");
                    helper.assertTrue(wearer.getDeltaMovement().y > 0.1, "the great shot didn't throw the archer back: " + wearer.getDeltaMovement());
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(husk.getZ() > startZ + 0.3, "the blast didn't throw the husk out: " + (husk.getZ() - startZ));
                    helper.assertTrue(husk.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the blast didn't slow the husk");
                    helper.assertTrue(husk.getHealth() < before, "the blast didn't hurt the husk");
                })
                .thenSucceed();
    }
}
