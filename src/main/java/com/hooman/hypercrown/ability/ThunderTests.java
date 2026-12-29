package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.bot.BotKit;
import com.hooman.hypercrown.bot.BotSkill;
import com.hooman.hypercrown.bot.SparringBot;
import com.hooman.hypercrown.bot.SparringBots;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The Thunder Diamond's moves: Lightning Rush, Speedblitz and Overdrive with its shot. Sparring bots that do nothing are the players. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class ThunderTests {
    private ThunderTests() {}

    private static final int HEIGHT = 200;

    /** The middle of a floor of its own, high over the other tests. */
    private static Vec3 arena(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        BlockPos base = BlockPos.containing(at.x, HEIGHT, at.z);
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 3; z++) {
                ChunkPos chunk = new ChunkPos(base.offset(x * 16, 0, z * 16));
                level.setChunkForced(chunk.x, chunk.z, true);
            }
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-14, -2, -14), base.offset(14, 10, 48)))
            level.setBlock(pos, pos.getY() < base.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        return new Vec3(at.x, HEIGHT, at.z);
    }

    /** Takes the floor away again: tests below it need the sky (sun, snow). */
    static void sweep(GameTestHelper helper, int height) {
        ServerLevel level = helper.getLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        BlockPos base = BlockPos.containing(at.x, height, at.z);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-24, -24, -24), base.offset(24, 10, 48)))
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 3; z++) {
                ChunkPos chunk = new ChunkPos(base.offset(x * 16, 0, z * 16));
                level.setChunkForced(chunk.x, chunk.z, false);
            }
    }

    private static SparringBot bot(GameTestHelper helper, Vec3 at) {
        SparringBot bot = SparringBots.spawn(helper.getLevel(), at, 0, BotSkill.NORMAL, BotKit.SWORD, List.of(), null, null);
        bot.setPassive(true);
        return bot;
    }

    private static SparringBot wearer(GameTestHelper helper, Vec3 at) {
        SparringBot bot = bot(helper, at);
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.THUNDER_DIAMOND, false);
        CrownMoves.unlockAll(crown);
        CrownGems.select(crown, CatastropheGem.THUNDER_DIAMOND);
        bot.setItemSlot(EquipmentSlot.HEAD, crown);
        CrownHelper.data(bot).clearCooldowns();
        CrownHelper.data(bot).lastPvpTick = -10_000;
        return bot;
    }

    private static Husk husk(GameTestHelper helper, Vec3 at) {
        Husk husk = EntityType.HUSK.create(helper.getLevel());
        husk.moveTo(at.x, at.y, at.z, 180, 0);
        husk.goalSelector.removeAllGoals(goal -> true);
        husk.targetSelector.removeAllGoals(goal -> true);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        husk.setHealth(500);
        helper.getLevel().addFreshEntity(husk);
        return husk;
    }

    private static void key(SparringBot wearer, Ability move) { ActiveAbilities.handle(wearer, move, false, false); }

    private static long cooldown(SparringBot wearer, Ability move) { return CrownHelper.data(wearer).remaining(move, CrownHelper.serverTime(wearer)); }

    private static void hit(SparringBot wearer, LivingEntity target) {
        target.invulnerableTime = 0;
        wearer.attack(target);
    }

    private static void look(SparringBot bot, float yaw, float pitch) {
        bot.setYRot(yaw);
        bot.setYHeadRot(yaw);
        bot.setXRot(pitch);
    }

    private static void clear(Object... all) {
        for (Object one : all) {
            if (one instanceof SparringBot bot) SparringBots.remove(bot);
            else ((LivingEntity) one).discard();
        }
    }

    @GameTest(template = "test_floor", batch = "thunder_rush", timeoutTicks = 200)
    public static void lightningRushDashesThreeTimesAndLeaps(GameTestHelper helper) {
        Vec3 at = arena(helper);
        SparringBot wearer = wearer(helper, at);
        Husk passed = husk(helper, at.add(0, 0, 6)), near = husk(helper, at.add(5, 0, 6)), far = husk(helper, at.add(-13, 0, 6));
        key(wearer, Ability.LIGHTNING_RUSH);
        double gone = wearer.getZ() - at.z;
        helper.assertTrue(gone > 11 && gone < 12.5, "it dashed " + gone + " blocks");
        helper.assertTrue(passed.getHealth() < 500 && near.getHealth() < 500 && far.getHealth() == 500,
                "health: passed through " + passed.getHealth() + ", near them " + near.getHealth() + ", far off " + far.getHealth());
        helper.assertTrue(500 - passed.getHealth() > 500 - near.getHealth(), "the lightning that leapt did as much as the dash");
        helper.assertTrue(LightningRush.left(wearer) == 2 && cooldown(wearer, Ability.LIGHTNING_RUSH) == 0, "the run was over after one dash");
        look(wearer, 90, 0);
        key(wearer, Ability.LIGHTNING_RUSH);
        look(wearer, 180, 0);
        key(wearer, Ability.LIGHTNING_RUSH);
        helper.assertTrue(LightningRush.left(wearer) == 0 && cooldown(wearer, Ability.LIGHTNING_RUSH) > 0, "three dashes didn't end the run");
        Vec3 stopped = wearer.position();
        key(wearer, Ability.LIGHTNING_RUSH);
        helper.assertTrue(wearer.position().distanceTo(stopped) < 0.01, "a fourth dash");
        // A run not used up ends by itself.
        CrownHelper.data(wearer).clearCooldowns();
        key(wearer, Ability.LIGHTNING_RUSH);
        helper.assertTrue(LightningRush.left(wearer) == 2, "no second run");
        helper.runAfterDelay(CrownTuning.RUSH_WINDOW + 3, () -> {
            helper.assertTrue(LightningRush.left(wearer) == 0 && cooldown(wearer, Ability.LIGHTNING_RUSH) > 0, "the run never lapsed");
            clear(wearer, passed, near, far);
            sweep(helper, HEIGHT);
            helper.succeed();
        });
    }

    @GameTest(template = "test_floor", batch = "thunder_blitz", timeoutTicks = 260)
    public static void speedblitzCountsToSixAndFinishes(GameTestHelper helper) {
        Vec3 at = arena(helper);
        SparringBot wearer = wearer(helper, at);
        Husk target = husk(helper, at.add(0, 0, 2));
        key(wearer, Ability.SPEEDBLITZ);
        helper.assertTrue(Speedblitz.active(wearer) && cooldown(wearer, Ability.SPEEDBLITZ) > 0, "Speedblitz isn't on");
        float[] after = new float[1];
        double[] highest = {0};
        for (int i = 0; i < 6; i++) {
            int nth = i + 1;
            helper.runAfterDelay(2 + i * 22L, () -> {
                hit(wearer, target);
                after[0] = target.getHealth();
                if (nth < 6) helper.assertTrue(Speedblitz.count(wearer) == nth, "after hit " + nth + " the count is " + Speedblitz.count(wearer));
                else helper.assertTrue(Speedblitz.vanished(wearer) && !Speedblitz.active(wearer), "the sixth hit wasn't the speedblitz");
            });
            if (nth < 6) helper.runAfterDelay(2 + i * 22L + 20, () -> {
                float did = after[0] - target.getHealth(), one = (float) (CrownTuning.BLITZ_DAMAGE * CrownHelper.power(wearer));
                helper.assertTrue(did > one * nth * 0.9 && did < one * nth * 1.1, nth + " afterimages did " + did);
            });
        }
        int began = 2 + 5 * 22;
        helper.runAfterDelay(began + 10, () -> {
            float health = wearer.getHealth();
            wearer.invulnerableTime = 0;
            wearer.hurt(wearer.damageSources().mobAttack(target), 6);
            helper.assertTrue(wearer.getHealth() == health, "they were hurt while gone from sight");
        });
        for (int i = 0; i < 20; i++) helper.runAfterDelay(began + CrownTuning.BLITZ_FINISH_AT + i, () -> highest[0] = Math.max(highest[0], target.getY() - at.y));
        helper.runAfterDelay(began + CrownTuning.BLITZ_FINISH_AT + 22, () -> {
            float did = after[0] - target.getHealth(), whole = (float) ((CrownTuning.BLITZ_ZAPS * CrownTuning.BLITZ_DAMAGE + CrownTuning.BLITZ_LAST_DAMAGE) * CrownHelper.power(wearer));
            helper.assertTrue(did > whole * 0.9 && did < whole * 1.1, "the speedblitz did " + did);
            helper.assertTrue(highest[0] > 1, "the last blow launched it only " + highest[0]);
            helper.assertFalse(Speedblitz.vanished(wearer), "still gone from sight");
            helper.assertTrue(wearer.getZ() > target.getZ() - 4 && wearer.distanceTo(target) < 6, "they came out " + wearer.position().subtract(target.position()) + " from the target");
            helper.assertTrue(wearer.getAttributeValue(Attributes.GRAVITY) > 0.01, "they are still weightless");
            clear(wearer, target);
            sweep(helper, HEIGHT);
            helper.succeed();
        });
    }

    @GameTest(template = "test_floor", batch = "thunder_blitz_lost", timeoutTicks = 200)
    public static void speedblitzEndsWhenTheCountIsLost(GameTestHelper helper) {
        Vec3 at = arena(helper);
        SparringBot struck = wearer(helper, at), strayed = wearer(helper, at.add(8, 0, 0)), idle = wearer(helper, at.add(-8, 0, 0));
        Husk a = husk(helper, at.add(0, 0, 2)), b = husk(helper, at.add(8, 0, 2)), c = husk(helper, at.add(-8, 0, 2)), other = husk(helper, at.add(10.2, 0, 0));
        for (SparringBot bot : List.of(struck, strayed, idle)) key(bot, Ability.SPEEDBLITZ);
        hit(struck, a);
        hit(strayed, b);
        hit(idle, c);
        helper.runAfterDelay(5, () -> {
            // Hurt by someone else: it goes on. Hurt by the target: it ends.
            struck.invulnerableTime = 0;
            struck.hurt(struck.damageSources().mobAttack(other), 4);
            helper.assertTrue(Speedblitz.active(struck), "a hit from someone else ended it");
            struck.invulnerableTime = 0;
            struck.hurt(struck.damageSources().mobAttack(a), 4);
            helper.assertFalse(Speedblitz.active(struck), "the target hit back and it went on");
            hit(strayed, other);
            helper.assertFalse(Speedblitz.active(strayed), "they hit someone else and it went on");
            helper.assertTrue(Speedblitz.active(idle), "the third ended too soon");
        });
        helper.runAfterDelay(CrownTuning.BLITZ_LAPSE + 5, () -> {
            helper.assertFalse(Speedblitz.active(idle), "it went on without a hit");
            clear(struck, strayed, idle, a, b, c, other);
            sweep(helper, HEIGHT);
            helper.succeed();
        });
    }

    @GameTest(template = "test_floor", batch = "thunder_overdrive", timeoutTicks = 320)
    public static void overdriveSlowsOthersAndEndsWithNothing(GameTestHelper helper) {
        helper.assertTrue(CrownMoves.move(CatastropheGem.THUNDER_DIAMOND, 3) == Ability.OVERDRIVE && Ability.OVERDRIVE.ultimate(), "Overdrive is not the fourth move and an ultimate");
        ServerLevel level = helper.getLevel();
        Vec3 at = arena(helper);
        SparringBot wearer = wearer(helper, at), foe = bot(helper, at.add(6, 0, 6)), away = bot(helper, at.add(0, 0, 40));
        Husk target = husk(helper, at.add(0, 0, 10));
        double speed = foe.getAttributeValue(Attributes.MOVEMENT_SPEED), own = wearer.getAttributeValue(Attributes.MOVEMENT_SPEED);
        key(wearer, Ability.OVERDRIVE);
        helper.assertTrue(cooldown(wearer, Ability.OVERDRIVE) > 20L * 3600, "the ultimate's cooldown didn't start");
        int[] ticks = new int[1];
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(Math.abs(foe.getAttributeValue(Attributes.MOVEMENT_SPEED) / speed - 0.65) < 0.02, "a player in it isn't slowed");
            helper.assertFalse(Overdrive.slowed(away) || Overdrive.slowed(wearer), "it slowed someone it shouldn't");
            helper.assertTrue(Math.abs(wearer.getAttributeValue(Attributes.MOVEMENT_SPEED) / own - 1.35) < 0.02, "its wearer isn't faster");
            target.invulnerableTime = ticks[0] = 1000; // one less for each tick it really does
            Arrow theirs = new Arrow(level, foe, new ItemStack(Items.ARROW), null), mine = new Arrow(level, wearer, new ItemStack(Items.ARROW), null);
            for (Arrow arrow : List.of(theirs, mine)) {
                arrow.setPos(at.x + (arrow == mine ? -3 : 3), at.y + 6, at.z);
                arrow.setNoGravity(true);
                arrow.setDeltaMovement(0, 0, 0.8);
                level.addFreshEntity(arrow);
            }
            helper.runAfterDelay(3, () -> {
                double slow = theirs.getDeltaMovement().length(), fast = mine.getDeltaMovement().length();
                helper.assertTrue(slow < fast * 0.6 && slow > fast * 0.4, "someone else's arrow flies at " + slow + ", the wearer's at " + fast);
                theirs.discard();
                mine.discard();
            });
        });
        helper.runAfterDelay(120, () -> {
            int ran = ticks[0] - target.invulnerableTime;
            helper.assertTrue(ran >= 60 && ran <= 70, "a creature in it did " + ran + " of 100 ticks");
        });
        helper.runAfterDelay(CrownTuning.OVERDRIVE_TICKS + 4, () -> {
            helper.assertFalse(Overdrive.active(wearer) || Overdrive.fast(wearer) || Overdrive.slowed(foe), "it isn't over");
            helper.assertTrue(target.getHealth() == 500, "it ended with a shot nobody called for");
            clear(wearer, foe, away, target);
            sweep(helper, HEIGHT);
            helper.succeed();
        });
    }

    @GameTest(template = "test_floor", batch = "thunder_overcharge", timeoutTicks = 200)
    public static void overdriveFiresWhereItsCannonHasTurned(GameTestHelper helper) {
        Vec3 at = arena(helper);
        SparringBot wearer = wearer(helper, at.add(0, 4, 0));
        double turned = CrownTuning.OVERCHARGE_TURN * CrownTuning.OVERCHARGE_TICKS;
        // It starts at +Z; they look straight to the side (-X), and it only gets part of the way there.
        Vec3 line = Vec3.directionFromRotation(0, (float) turned);
        Husk ahead = husk(helper, at.add(0, 4, 12)), hit = husk(helper, at.add(line.x * 10, 4, line.z * 10)), side = husk(helper, at.add(-10, 4, 0));
        for (Husk husk : List.of(ahead, hit, side)) husk.setNoGravity(true);
        key(wearer, Ability.OVERDRIVE);
        wearer.setDeltaMovement(0, 0, 0);
        key(wearer, Ability.OVERDRIVE);
        helper.assertTrue(Overdrive.charging(wearer), "pressing it again did nothing");
        look(wearer, 90, 0);
        double[] height = new double[1];
        helper.runAfterDelay(CrownTuning.OVERCHARGE_STOP_TICKS + 2, () -> height[0] = wearer.getY());
        helper.runAfterDelay(30, () -> {
            double angle = Math.toDegrees(Math.acos(Overdrive.aim(wearer).dot(new Vec3(0, 0, 1))));
            helper.assertTrue(angle > 22 && angle < 32, "in 30 ticks the cannon turned " + angle + " degrees");
            key(wearer, Ability.LIGHTNING_RUSH);
            helper.assertTrue(wearer.position().distanceTo(at.add(0, 4, 0)) < 4, "another move worked while it charged");
        });
        helper.runAfterDelay(CrownTuning.OVERCHARGE_TICKS - 4, () -> {
            helper.assertTrue(Math.abs(wearer.getY() - height[0]) < 0.01 && height[0] > at.y + 1, "they aren't held in the air: " + height[0] + " to " + wearer.getY());
            helper.assertTrue(hit.getHealth() == 500, "it went off early");
        });
        helper.runAfterDelay(CrownTuning.OVERCHARGE_TICKS + 4, () -> {
            double whole = com.hooman.hypercrown.config.HypercrownConfig.OVERDRIVE_DAMAGE.get() * CrownHelper.power(wearer);
            helper.assertTrue(500 - hit.getHealth() > whole * 0.9, "the shot did " + (500 - hit.getHealth()));
            helper.assertTrue(ahead.getHealth() == 500 && side.getHealth() == 500, "it hit off its line");
            helper.assertFalse(Overdrive.active(wearer), "it isn't over");
            helper.assertTrue(wearer.getAttributeValue(Attributes.GRAVITY) > 0.01, "they are still weightless");
            clear(wearer, ahead, hit, side);
            sweep(helper, HEIGHT);
            helper.succeed();
        });
    }

    @GameTest(template = "test_floor", batch = "thunder_wall")
    public static void overdriveShotStopsAtAWall(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = arena(helper);
        SparringBot wearer = wearer(helper, at);
        Husk before = husk(helper, at.add(0, 0, 8)), behind = husk(helper, at.add(0, 0, 14));
        BlockPos wall = BlockPos.containing(at.add(0, 0, 11));
        for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-4, 0, 0), wall.offset(4, 6, 0))) level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
        Overdrive.fire(level, wearer, new Vec3(0, 0, 1), 1);
        helper.assertTrue(500 - before.getHealth() > 25, "in the open it did " + (500 - before.getHealth()));
        helper.assertTrue(behind.getHealth() == 500, "it went through a wall");
        helper.assertTrue(level.getBlockState(wall).is(Blocks.STONE), "it broke the wall");
        clear(wearer, before, behind);
        sweep(helper, HEIGHT);
        helper.succeed();
    }
}
