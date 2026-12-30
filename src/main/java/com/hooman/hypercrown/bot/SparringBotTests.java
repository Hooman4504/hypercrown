package com.hooman.hypercrown.bot;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Sparring bots: a player's body that isn't online, and the plays it makes. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class SparringBotTests {
    private SparringBotTests() {}

    /** A flat stone floor about {@code centre} (a test's own corner), {@code size} blocks either way, with air above. */
    private static Vec3 arena(GameTestHelper helper, int size) {
        ServerLevel level = helper.getLevel();
        Vec3 centre = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        BlockPos base = BlockPos.containing(centre);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-size, -1, -size), base.offset(size, 4, size))) {
            ChunkPos chunk = new ChunkPos(pos);
            level.setChunkForced(chunk.x, chunk.z, true);
            level.setBlock(pos, pos.getY() == base.getY() - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        return centre;
    }

    private static Husk husk(GameTestHelper helper, Vec3 at) {
        Husk husk = EntityType.HUSK.create(helper.getLevel());
        husk.moveTo(at.x, at.y, at.z, 180, 0);
        husk.goalSelector.removeAllGoals(goal -> true);
        husk.targetSelector.removeAllGoals(goal -> true);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400);
        husk.setHealth(400);
        husk.setPersistenceRequired();
        helper.getLevel().addFreshEntity(husk);
        return husk;
    }

    private static SparringBot bot(GameTestHelper helper, Vec3 at, BotSkill skill, BotKit kit, List<CatastropheGem> gems,
                                   net.minecraft.world.entity.Entity target) {
        return SparringBots.spawn(helper.getLevel(), at, 0, skill, kit, gems, null, target);
    }

    /** It is a player in its level, with its kit and crown, but not online; taken away, it is gone. */
    @GameTest(template = "test_floor", batch = "sparring_bots")
    public static void aBotIsAPlayerButNotOnline(GameTestHelper helper) {
        Vec3 at = arena(helper, 4);
        SparringBot bot = bot(helper, at, BotSkill.NORMAL, BotKit.ALL_ROUND, List.of(CatastropheGem.APOCALYPTIC_RUBY), null);
        try {
            helper.assertTrue(helper.getLevel().players().contains(bot), "the bot isn't in its level");
            helper.assertFalse(helper.getLevel().getServer().getPlayerList().getPlayers().contains(bot), "the bot counts as online");
            helper.assertTrue(CrownHelper.isHypercrown(bot) && CrownHelper.isCrownActive(bot), "the bot has no working crown");
            helper.assertTrue(CrownGems.active(CrownHelper.wornCrown(bot)).gem() == CatastropheGem.APOCALYPTIC_RUBY, "the bot's crown isn't on its gem");
            helper.assertTrue(bot.getInventory().getItem(0).is(Items.NETHERITE_SWORD) && bot.getInventory().getItem(4).is(Items.WATER_BUCKET)
                    && bot.getOffhandItem().is(Items.SHIELD) && bot.getItemBySlot(EquipmentSlot.CHEST).is(Items.NETHERITE_CHESTPLATE),
                    "the all-round kit is missing something");
            helper.assertTrue(bot.getItemBySlot(EquipmentSlot.CHEST).isEnchanted(), "the bot's armour isn't enchanted");
            helper.assertFalse(GemTerrain.begin(helper.getLevel(), bot).enabled(), "the bot's crown moves could change blocks");
        } finally {
            SparringBots.remove(bot);
        }
        helper.assertFalse(helper.getLevel().players().contains(bot), "a removed bot is still in its level");
        helper.assertFalse(SparringBots.all().contains(bot), "a removed bot is still counted");
        helper.succeed();
    }

    /** It walks up to what it fights and hits it. */
    @GameTest(template = "test_floor", batch = "sparring_bots", timeoutTicks = 300)
    public static void aBotWalksUpAndHits(GameTestHelper helper) {
        Vec3 at = arena(helper, 10);
        Husk husk = husk(helper, at.add(0, 0, 8));
        SparringBot bot = bot(helper, at, BotSkill.HARD, BotKit.SWORD, List.of(), husk);
        helper.onEachTick(() -> {
            if (husk.getHealth() < 400) {
                SparringBots.remove(bot);
                husk.discard();
                helper.succeed();
            }
        });
        helper.runAtTickTime(290, () -> SparringBots.remove(bot));
    }

    /** Falling a long way with a water bucket, it clutches: no fall damage, and the water goes back in the bucket. */
    @GameTest(template = "test_floor", batch = "sparring_bots_fall", timeoutTicks = 200)
    public static void aBotClutchesALongFall(GameTestHelper helper) {
        Vec3 at = arena(helper, 3);
        SparringBot bot = bot(helper, at.add(0, 28, 0), BotSkill.PRO, BotKit.SWORD, List.of(), null);
        int[] landed = {0};
        helper.onEachTick(() -> {
            if (bot.onGround() && bot.getY() < at.y + 0.5) landed[0]++;
            if (landed[0] < 15) return;
            boolean healthy = bot.getHealth() >= bot.getMaxHealth();
            boolean bucket = bot.getInventory().contains(new ItemStack(Items.WATER_BUCKET));
            SparringBots.remove(bot);
            helper.assertTrue(healthy, "the bot was hurt by its fall (" + bot.getHealth() + ")");
            helper.assertTrue(bucket, "the bot didn't pick its water back up");
            helper.succeed();
        });
    }

    /** Without one, it takes fall damage as a player does (and so it crits and smashes, measuring falls as a player does). */
    @GameTest(template = "test_floor", batch = "sparring_bots_fall", timeoutTicks = 100)
    public static void aBotTakesFallDamage(GameTestHelper helper) {
        Vec3 at = arena(helper, 3);
        SparringBot bot = bot(helper, at.add(0, 10, 0), BotSkill.PRO, BotKit.SWORD, List.of(), null);
        bot.getInventory().clearContent();
        helper.onEachTick(() -> {
            if (!bot.onGround() || bot.getY() > at.y + 0.5) return;
            float health = bot.getHealth();
            SparringBots.remove(bot);
            helper.assertTrue(health < bot.getMaxHealth() - 3, "a ten-block fall didn't hurt the bot (" + health + ")");
            helper.succeed();
        });
    }

    /** Against a raised shield, it takes out its axe and disables it. */
    @GameTest(template = "test_floor", batch = "sparring_bots", timeoutTicks = 300)
    public static void aBotsAxeDisablesAShield(GameTestHelper helper) {
        Vec3 at = arena(helper, 8);
        var server = helper.getLevel().getServer();
        boolean pvp = server.isPvpAllowed();
        server.setPvpAllowed(true); // the test server has PvP off
        SparringBot blocker = bot(helper, at.add(0, 0, 4), BotSkill.EASY, BotKit.SWORD, List.of(), null);
        blocker.passive = true;
        blocker.setYRot(180);
        blocker.setYHeadRot(180);
        SparringBot bot = bot(helper, at, BotSkill.PRO, BotKit.SWORD, List.of(), blocker);
        helper.onEachTick(() -> {
            blocker.setYRot(180);
            blocker.setYHeadRot(180);
            blocker.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            blocker.setHealth(1000);
            if (!blocker.isUsingItem() && !blocker.getCooldowns().isOnCooldown(Items.SHIELD))
                blocker.gameMode.useItem(blocker, blocker.level(), blocker.getOffhandItem(), InteractionHand.OFF_HAND);
            if (blocker.getCooldowns().isOnCooldown(Items.SHIELD)) {
                SparringBots.remove(bot);
                SparringBots.remove(blocker);
                server.setPvpAllowed(pvp);
                helper.succeed();
            }
        });
        helper.runAtTickTime(290, () -> {
            SparringBots.remove(bot);
            SparringBots.remove(blocker);
            server.setPvpAllowed(pvp);
        });
    }

    /** With the Apocalyptic Ruby, it uses the crown's moves on what it fights. */
    @GameTest(template = "test_floor", batch = "sparring_bots_crown", timeoutTicks = 300)
    public static void aRubyBotUsesItsMoves(GameTestHelper helper) {
        Vec3 at = arena(helper, 16);
        Husk husk = husk(helper, at.add(0, 0, 14));
        SparringBot bot = bot(helper, at, BotSkill.PRO, BotKit.SWORD, List.of(CatastropheGem.APOCALYPTIC_RUBY), husk);
        helper.onEachTick(() -> {
            var data = CrownHelper.data(bot);
            long now = CrownHelper.serverTime(bot);
            for (Ability move : new Ability[]{Ability.BACKBLAST, Ability.THIRD_LAW, Ability.LIFTOFF}) {
                if (data.remaining(move, now) <= 0) continue;
                SparringBots.remove(bot);
                husk.discard();
                helper.succeed();
                return;
            }
        });
        helper.runAtTickTime(290, () -> SparringBots.remove(bot));
    }

    /** With the Celestial Sapphire, it throws its Star Wheel at what it fights and catches it to throw it again. */
    @GameTest(template = "test_floor", batch = "sparring_bots_star", timeoutTicks = 500)
    public static void aSapphireBotThrowsAndCatchesItsStar(GameTestHelper helper) {
        Vec3 at = arena(helper, 16);
        Husk husk = husk(helper, at.add(0, 0, 12));
        SparringBot bot = bot(helper, at, BotSkill.PRO, BotKit.SWORD, List.of(CatastropheGem.CELESTIAL_SAPPHIRE), husk);
        helper.onEachTick(() -> {
            var star = com.hooman.hypercrown.ability.StarWheel.star(bot);
            if (star == null || star.throwNumber() < 2) return;
            SparringBots.remove(bot);
            husk.discard();
            helper.succeed();
        });
        helper.runAtTickTime(490, () -> {
            SparringBots.remove(bot);
            husk.discard();
            helper.fail("the bot never caught its Star Wheel to throw it again");
        });
    }

    /** With a mace and wind charges, it launches itself and comes down on what it fights. */
    @GameTest(template = "test_floor", batch = "sparring_bots", timeoutTicks = 400)
    public static void aMaceBotLaunchesItself(GameTestHelper helper) {
        Vec3 at = arena(helper, 10);
        Husk husk = husk(helper, at.add(0, 0, 5));
        SparringBot bot = bot(helper, at, BotSkill.PRO, BotKit.MACE, List.of(), husk);
        double[] top = {0};
        helper.onEachTick(() -> {
            top[0] = Math.max(top[0], bot.getY() - at.y);
            ItemStack charges = bot.getInventory().getItem(3);
            if (top[0] > 3 && charges.getCount() < 64 && husk.getHealth() < 400) {
                SparringBots.remove(bot);
                husk.discard();
                helper.succeed();
            }
        });
        helper.runAtTickTime(390, () -> SparringBots.remove(bot));
    }

    /** Killed, it drops nothing and is gone. */
    @GameTest(template = "test_floor", batch = "sparring_bots", timeoutTicks = 100)
    public static void aDeadBotDropsNothing(GameTestHelper helper) {
        Vec3 at = arena(helper, 4);
        SparringBot bot = bot(helper, at, BotSkill.NORMAL, BotKit.ALL_ROUND, List.of(CatastropheGem.FROST_TOPAZ), null);
        bot.getInventory().removeItem(bot.getInventory().findSlotMatchingItem(new ItemStack(Items.TOTEM_OF_UNDYING)), 1);
        bot.kill();
        helper.runAtTickTime(40, () -> {
            boolean gone = !helper.getLevel().players().contains(bot) && !SparringBots.all().contains(bot);
            List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(BlockPos.containing(at)).inflate(6));
            SparringBots.remove(bot);
            helper.assertTrue(gone, "a dead bot is still about");
            helper.assertTrue(drops.isEmpty(), "a dead bot dropped " + drops.size() + " items");
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------ round 2: fixes, kits and the fight report

    /** Caught in a cobweb, it cuts its way out with its sword rather than staying stuck. */
    @GameTest(template = "test_floor", batch = "sparring_bots_web", timeoutTicks = 200)
    public static void aBotCutsItsWayOutOfACobweb(GameTestHelper helper) {
        Vec3 at = arena(helper, 8);
        BlockPos web = BlockPos.containing(at);
        helper.getLevel().setBlock(web, Blocks.COBWEB.defaultBlockState(), 3);
        helper.getLevel().setBlock(web.above(), Blocks.COBWEB.defaultBlockState(), 3);
        Husk husk = husk(helper, at.add(0, 0, 6));
        SparringBot bot = bot(helper, at, BotSkill.NORMAL, BotKit.SWORD, List.of(), husk);
        helper.onEachTick(() -> {
            if (helper.getLevel().getBlockState(web).is(Blocks.COBWEB) || helper.getLevel().getBlockState(web.above()).is(Blocks.COBWEB)) return;
            SparringBots.remove(bot);
            husk.discard();
            helper.succeed();
        });
        helper.runAtTickTime(195, () -> { SparringBots.remove(bot); husk.discard(); });
    }

    /** A web between it and its target: it steps round it, and leaves it standing. */
    @GameTest(template = "test_floor", batch = "sparring_bots_web_round", timeoutTicks = 300)
    public static void aBotStepsRoundACobweb(GameTestHelper helper) {
        Vec3 at = arena(helper, 8);
        BlockPos web = BlockPos.containing(at.add(0, 0, 3));
        helper.getLevel().setBlock(web, Blocks.COBWEB.defaultBlockState(), 3);
        helper.getLevel().setBlock(web.above(), Blocks.COBWEB.defaultBlockState(), 3);
        Husk husk = husk(helper, at.add(0, 0, 6));
        SparringBot bot = bot(helper, at, BotSkill.NORMAL, BotKit.SWORD_NOSHIELD, List.of(), husk);
        helper.onEachTick(() -> {
            boolean standing = helper.getLevel().getBlockState(web).is(Blocks.COBWEB) && helper.getLevel().getBlockState(web.above()).is(Blocks.COBWEB);
            if (!standing) {
                SparringBots.remove(bot);
                husk.discard();
                helper.fail("it cut a web it could walk round");
            }
            if (husk.getHealth() < 400) {
                SparringBots.remove(bot);
                husk.discard();
                helper.succeed();
            }
        });
        helper.runAtTickTime(295, () -> { SparringBots.remove(bot); husk.discard(); });
    }

    /** Knocked out of reach of its clutch water as it lands, it walks back and picks it up. */
    @GameTest(template = "test_floor", batch = "sparring_bots_fall_water", timeoutTicks = 300)
    public static void aBotWalksBackForItsWater(GameTestHelper helper) {
        Vec3 at = arena(helper, 8);
        SparringBot bot = bot(helper, at.add(0, 28, 0), BotSkill.PRO, BotKit.SWORD, List.of(), null);
        boolean[] knocked = {false};
        helper.onEachTick(() -> {
            if (!knocked[0]) {
                if (bot.isInWater() || bot.onGround() && bot.getY() < at.y + 0.5) {
                    knocked[0] = true;
                    bot.teleportTo(bot.getX() + 5.5, at.y, bot.getZ());
                    bot.setDeltaMovement(Vec3.ZERO);
                }
                return;
            }
            if (!bot.getInventory().contains(new ItemStack(Items.WATER_BUCKET))) return;
            boolean water = false;
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(at).offset(-7, 0, -7), BlockPos.containing(at).offset(7, 1, 7)))
                if (helper.getLevel().getFluidState(pos).isSource()) water = true;
            SparringBots.remove(bot);
            helper.assertFalse(water, "it has its bucket back but left water behind");
            helper.succeed();
        });
        helper.runAtTickTime(295, () -> SparringBots.remove(bot));
    }

    /** With Slow Falling there is no smash to be had, so it doesn't mace-jump; it fights with its sword. */
    @GameTest(template = "test_floor", batch = "sparring_bots_slow", timeoutTicks = 200)
    public static void aSlowFallingBotDoesntMaceJump(GameTestHelper helper) {
        Vec3 at = arena(helper, 8);
        Husk husk = husk(helper, at.add(0, 0, 4));
        SparringBot bot = bot(helper, at, BotSkill.PRO, BotKit.MACE, List.of(), husk);
        bot.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 400));
        int[] charges = {-1};
        helper.runAfterDelay(2, () -> charges[0] = bot.getInventory().countItem(Items.WIND_CHARGE));
        helper.onEachTick(() -> {
            if (charges[0] >= 0 && bot.getInventory().countItem(Items.WIND_CHARGE) < charges[0]) {
                SparringBots.remove(bot);
                husk.discard();
                helper.fail("it used a wind charge to mace-jump under Slow Falling");
            }
        });
        helper.runAtTickTime(180, () -> {
            boolean hurt = husk.getHealth() < 400;
            boolean sword = bot.getMainHandItem().getItem() instanceof net.minecraft.world.item.SwordItem;
            SparringBots.remove(bot);
            husk.discard();
            helper.assertTrue(hurt, "it never fought");
            helper.assertTrue(sword, "it isn't fighting with its sword");
            helper.succeed();
        });
    }

    /** Against no shield, it fights with its sword, never its axe. */
    @GameTest(template = "test_floor", batch = "sparring_bots_sword", timeoutTicks = 200)
    public static void aSwordBotFightsWithItsSword(GameTestHelper helper) {
        Vec3 at = arena(helper, 8);
        Husk husk = husk(helper, at.add(0, 0, 4));
        SparringBot bot = bot(helper, at, BotSkill.PRO, BotKit.SWORD, List.of(), husk);
        boolean[] axe = {false};
        helper.onEachTick(() -> {
            if (bot.getMainHandItem().getItem() instanceof net.minecraft.world.item.AxeItem) axe[0] = true;
        });
        helper.runAtTickTime(160, () -> {
            boolean hurt = husk.getHealth() < 400;
            SparringBots.remove(bot);
            husk.discard();
            helper.assertTrue(hurt, "it never hit");
            helper.assertFalse(axe[0], "it took out its axe against no shield");
            helper.succeed();
        });
    }

    /** With Breach on every hit, an attribute swapper hits with its mace (swapped to on the tick it hits). */
    @GameTest(template = "test_floor", batch = "sparring_bots_swap", timeoutTicks = 200)
    public static void aSwapBotHitsWithItsMace(GameTestHelper helper) {
        Vec3 at = arena(helper, 8);
        Husk husk = husk(helper, at.add(0, 0, 4));
        SparringBot bot = bot(helper, at, BotSkill.PRO, BotKit.SWAP, List.of(), husk);
        var always = com.hooman.hypercrown.config.HypercrownConfig.BREACH_ONLY_ON_SMASH;
        boolean before = always.get();
        always.set(false);
        float[] last = {400};
        helper.onEachTick(() -> {
            if (husk.getHealth() >= last[0]) return;
            last[0] = husk.getHealth();
            // Hurt this tick: the hit was the mace's.
            boolean mace = bot.getMainHandItem().getItem() instanceof net.minecraft.world.item.MaceItem;
            SparringBots.remove(bot);
            husk.discard();
            always.set(before);
            helper.assertTrue(mace, "its hit wasn't swapped to the mace");
            helper.succeed();
        });
        helper.runAtTickTime(195, () -> { SparringBots.remove(bot); husk.discard(); always.set(before); });
    }

    /** A TNT carter lays a rail at its target's feet, sets a cart on it and lights it: it hurts, but breaks nothing. */
    @GameTest(template = "test_floor", batch = "sparring_bots_cart", timeoutTicks = 400)
    public static void aCartBotBlowsUpACart(GameTestHelper helper) {
        Vec3 at = arena(helper, 14);
        Husk husk = husk(helper, at.add(0, 0, 4));
        SparringBot bot = bot(helper, at, BotSkill.PRO, BotKit.CART, List.of(), husk);
        bot.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        bot.setHealth(200);
        BlockPos floor = BlockPos.containing(at).below();
        helper.onEachTick(() -> {
            if (husk.getHealth() >= 400 - 4 || husk.getLastDamageSource() == null
                    || !husk.getLastDamageSource().is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) return;
            boolean intact = true;
            for (BlockPos pos : BlockPos.betweenClosed(floor.offset(-6, 0, -2), floor.offset(6, 0, 10)))
                if (!helper.getLevel().getBlockState(pos).is(Blocks.STONE)) intact = false;
            SparringBots.remove(bot);
            husk.discard();
            helper.assertTrue(intact, "its cart broke the floor");
            helper.succeed();
        });
        helper.runAtTickTime(395, () -> { SparringBots.remove(bot); husk.discard(); });
    }

    /** An elytra macer takes off, climbs high above its target and comes down on it with its mace. */
    @GameTest(template = "test_floor", batch = "sparring_bots_elytra", timeoutTicks = 600)
    public static void anElytraBotDivesOnItsTarget(GameTestHelper helper) {
        Vec3 at = arena(helper, 16);
        // It climbs well above the arena: clear the sky over it of anything earlier tests left up there.
        BlockPos base = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-16, 5, -16), base.offset(16, 40, 16)))
            if (!helper.getLevel().getBlockState(pos).isAir()) helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        Husk husk = husk(helper, at.add(0, 0, 12));
        SparringBot bot = bot(helper, at, BotSkill.PRO, BotKit.ELYTRA, List.of(), husk);
        boolean[] flew = {false};
        double[] top = {at.y};
        float[] before = {400};
        helper.onEachTick(() -> {
            if (bot.isFallFlying() && !flew[0]) {
                flew[0] = true;
                before[0] = husk.getHealth();
            }
            top[0] = Math.max(top[0], bot.getY());
            if (!flew[0] || top[0] < husk.getY() + 12 || husk.getHealth() >= before[0]) return;
            SparringBots.remove(bot);
            husk.discard();
            helper.succeed();
        });
        helper.runAtTickTime(595, () -> {
            SparringBots.remove(bot);
            husk.discard();
            helper.fail("alive " + bot.isAlive() + " removed " + bot.isRemoved() + " flew: " + flew[0] + ", highest " + Math.round(top[0] - husk.getY()) + " above, hurt after: " + (husk.getHealth() < before[0]));
        });
    }

    /** A round with a bot is written up: its hits and damage counted, health sampled, tips given, and it survives the trip. */
    @GameTest(template = "test_floor", batch = "sparring_bots_report", timeoutTicks = 300)
    public static void aFightReportCountsTheRound(GameTestHelper helper) {
        Vec3 at = arena(helper, 8);
        var server = helper.getLevel().getServer();
        boolean pvp = server.isPvpAllowed();
        server.setPvpAllowed(true);
        SparringBot dummy = bot(helper, at.add(0, 0, 4), BotSkill.EASY, BotKit.SWORD_NOSHIELD, List.of(), null);
        dummy.passive = true;
        dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        dummy.setHealth(1000);
        SparringBot bot = bot(helper, at, BotSkill.PRO, BotKit.SWORD, List.of(), dummy);
        helper.onEachTick(() -> {
            if (dummy.getHealth() > 998) return; // through netherite and Protection IV a hit is under a heart
            FightReport made = FightTracker.end(bot, FightReport.LOST, net.minecraft.network.chat.Component.literal("test"));
            SparringBots.remove(bot);
            SparringBots.remove(dummy);
            server.setPvpAllowed(pvp);
            helper.assertTrue(made != null, "no report");
            helper.assertTrue(made.them.hits >= 1 && made.them.damage > 0, "the bot's hits weren't counted: " + made.them.hits);
            helper.assertTrue(made.you.hits == 0 && made.you.damage == 0, "the passive side was credited with hits");
            helper.assertTrue(made.them.swings >= made.them.hits, "swings fewer than hits");
            helper.assertTrue(!made.health.isEmpty() && made.ticks > 0, "no health over time");
            helper.assertTrue(!made.tips().isEmpty(), "no tips");
            FightReport back = FightReport.load(made.save());
            helper.assertTrue(back.them.hits == made.them.hits && back.health.size() == made.health.size() && back.marks.size() == made.marks.size()
                    && back.them.name.equals(made.them.name), "the report changed on the way to the client");
            helper.succeed();
        });
        helper.runAtTickTime(290, () -> {
            dummy.setHealth(1000);
            SparringBots.remove(bot);
            SparringBots.remove(dummy);
            server.setPvpAllowed(pvp);
        });
    }
}
