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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Shooting Star: not straight after a fight; started from the ground it launches its wearer and starts its cooldown;
 * its wearer may start gliding with no elytra (and not once it is over); the throttle drives them up to the top speed
 * and level flight doesn't sink, while without it they coast back down to an elytra's speed; a hard stop against a wall
 * is a crash (a crater in the wall, and a shockwave that hurts a husk nearby), a glancing one isn't; the sound barrier
 * booms once; it ends when pressed again (floating down from the air), when its time is up, and when the crown comes
 * off; it is kept through saving. A mace smashes on its dives. The wearer is a FakePlayer; its flight is stepped by hand.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class ShootingStarTests {
    private ShootingStarTests() {}

    @GameTest(template = "test_floor", batch = "shooting_star", timeoutTicks = 200)
    public static void shootingStarFliesCrashesAndEnds(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer wearer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "star"));
        Vec3 ground = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        wearer.moveTo(ground.x, ground.y, ground.z, 0, 0); // facing south
        wearer.setOnGround(true);
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.CELESTIAL_SAPPHIRE, false);
        com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown); // every move unlocked: what is tested here is the move itself
        CrownGems.select(crown, CatastropheGem.CELESTIAL_SAPPHIRE);
        wearer.setItemSlot(EquipmentSlot.HEAD, crown);
        CrownPlayerData data = CrownHelper.data(wearer);
        data.startCooldown(Ability.SHOOTING_STAR, 0, 0);
        data.lastPvpTick = -10_000;
        BlockPos wallBase = BlockPos.containing(ground).offset(0, 30, 6);
        Husk husk = null;
        try {
            helper.assertTrue(CrownMoves.move(CatastropheGem.CELESTIAL_SAPPHIRE, 2) == Ability.SHOOTING_STAR, "Shooting Star is not the Celestial Sapphire's third move");
            long now = CrownHelper.serverTime(wearer);

            // Not straight after a fight.
            data.lastPvpTick = now;
            ActiveAbilities.handle(wearer, Ability.SHOOTING_STAR, false, false);
            helper.assertFalse(ShootingStar.active(wearer), "Shooting Star started straight after a fight");
            data.lastPvpTick = -10_000;

            // From the ground: up into the air, the cooldown started, and gliding with no elytra once off the ground.
            Vec3 air = ground.add(0, 20, 0);
            wearer.moveTo(air.x, air.y, air.z, 0, 0);
            wearer.setOnGround(false);
            helper.assertFalse(wearer.tryToStartFallFlying(), "a player without an elytra started gliding");
            wearer.moveTo(ground.x, ground.y, ground.z, 0, 0);
            wearer.setOnGround(true);
            ActiveAbilities.handle(wearer, Ability.SHOOTING_STAR, false, false);
            helper.assertTrue(ShootingStar.active(wearer), "Shooting Star didn't start");
            helper.assertTrue(wearer.getDeltaMovement().y > 1, "the wearer wasn't launched: " + wearer.getDeltaMovement());
            helper.assertTrue(data.remaining(Ability.SHOOTING_STAR, now) > 0, "starting didn't start the cooldown");
            wearer.moveTo(air.x, air.y, air.z, 0, 0);
            wearer.setOnGround(false);
            helper.assertTrue(wearer.tryToStartFallFlying() && wearer.isFallFlying(), "a shooting star couldn't start gliding without an elytra");

            // The throttle: up to the top speed in a few seconds, flying level without sinking.
            data.starThrust = true;
            wearer.setDeltaMovement(new Vec3(0, 0, ShootingStar.CRUISE));
            double sank = 0;
            for (int i = 0; i < 80; i++) {
                wearer.moveTo(air.x, air.y, air.z, 0, 0);
                helper.assertTrue(ShootingStar.fly(wearer), "the flight didn't take over from an elytra's");
                sank = Math.max(sank, air.y - wearer.getY());
            }
            double top = wearer.getDeltaMovement().length();
            helper.assertTrue(top > ShootingStar.TOP * 0.95 && top <= ShootingStar.TOP + 1e-6, "the throttle reached " + top + ", not about " + ShootingStar.TOP);
            helper.assertTrue(sank < 1e-6 && Math.abs(wearer.getDeltaMovement().y) < 1e-6, "level flight sank by " + sank);
            // Let go: it coasts back down toward an elytra's speed.
            data.starThrust = false;
            for (int i = 0; i < 200; i++) {
                wearer.moveTo(air.x, air.y, air.z, 0, 0);
                ShootingStar.fly(wearer);
            }
            double coast = wearer.getDeltaMovement().length();
            helper.assertTrue(coast < top * 0.6 && coast >= ShootingStar.CRUISE - 1e-6, "without the throttle it went " + coast);

            // A crash: flying hard into a stone wall stops them; a crater is bitten out of it, and the shockwave hurts a husk.
            for (BlockPos pos : BlockPos.betweenClosed(wallBase.offset(-4, -4, 0), wallBase.offset(4, 4, 2)))
                level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            Vec3 before = Vec3.atBottomCenterOf(wallBase).add(0, -0.9, -0.7);
            wearer.moveTo(before.x, before.y, before.z, 0, 0);
            husk = EntityType.HUSK.create(level);
            husk.moveTo(before.x + 2.5, before.y, before.z - 1.5, 0, 0);
            husk.setNoAi(true);
            level.addFreshEntity(husk);
            float huskBefore = husk.getHealth();
            data.starLast = data.starLast2 = wearer.position();
            data.starStep = new Vec3(0, 0, 4.5);
            data.starSpeed = 4.5;
            data.starCrashReady = 0;
            ShootingStar.tick(wearer);
            helper.assertTrue(data.starCrashReady > 0, "flying hard into a wall wasn't a crash");
            // A glancing blow along the wall's face isn't a crash.
            Vec3 along = Vec3.atBottomCenterOf(wallBase.offset(3, 0, 0)).add(0, -0.9, -0.7);
            wearer.moveTo(along.x, along.y, along.z, 90, 0);
            data.starLast = data.starLast2 = wearer.position();
            data.starStep = new Vec3(-4.5, 0, 0.4);
            data.starSpeed = data.starStep.length();
            data.starCrashReady = 0;
            ShootingStar.tick(wearer);
            helper.assertTrue(data.starCrashReady == 0, "a glancing blow along the wall was a crash");

            // A hard dive into the ground (sliding on along it) is a crash too: what counts is the speed lost into it.
            Vec3 floor = Vec3.atBottomCenterOf(BlockPos.containing(ground).offset(-1, 0, -1));
            wearer.moveTo(floor.x, floor.y, floor.z, 90, 50);
            data.starLast = wearer.position().subtract(2.5, 0, 0);
            data.starLast2 = wearer.position().subtract(5, 0, 0);
            data.starStep = new Vec3(2.5, -3, 0);
            data.starSpeed = data.starStep.length();
            data.starCrashReady = 0;
            ShootingStar.tick(wearer);
            helper.assertTrue(data.starCrashReady > 0, "diving hard into the ground wasn't a crash");

            // The sound barrier booms once going past it, and again only after slowing well below it.
            data.starLast = wearer.position().subtract(0, 0, 5.4);
            data.starLast2 = wearer.position().subtract(0, 0, 10.8);
            data.starStep = null;
            data.starSpeedAvg = ShootingStar.BARRIER;
            data.starBoomed = false;
            ShootingStar.tick(wearer);
            helper.assertTrue(data.starBoomed, "breaking the sound barrier didn't boom");

            // Kept through saving.
            CrownPlayerData reloaded = new CrownPlayerData();
            reloaded.deserializeNBT(level.registryAccess(), data.serializeNBT(level.registryAccess()));
            helper.assertTrue(reloaded.starUntil == data.starUntil, "the flight was forgotten on reload");

            // Pressed again in the air: it ends, and they float down.
            wearer.moveTo(air.x, air.y, air.z, 0, 0);
            wearer.setOnGround(false);
            ActiveAbilities.handle(wearer, Ability.SHOOTING_STAR, false, false);
            helper.assertFalse(ShootingStar.active(wearer), "pressing again didn't end it");
            helper.assertTrue(wearer.hasEffect(MobEffects.SLOW_FALLING), "ending in the air didn't float them down");
            helper.assertFalse(wearer.tryToStartFallFlying(), "a player could still glide without an elytra after it ended");

            // It ends when its time is up, and when the crown comes off.
            data.startCooldown(Ability.SHOOTING_STAR, 0, 0);
            ActiveAbilities.handle(wearer, Ability.SHOOTING_STAR, false, false);
            helper.assertTrue(ShootingStar.active(wearer), "it didn't start a second time");
            data.starUntil = CrownHelper.serverTime(wearer) - 1;
            ShootingStar.tick(wearer);
            helper.assertTrue(data.starUntil < 0, "it outlasted its time");
            data.startCooldown(Ability.SHOOTING_STAR, 0, 0);
            ActiveAbilities.handle(wearer, Ability.SHOOTING_STAR, false, false);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            ShootingStar.tick(wearer);
            helper.assertTrue(data.starUntil < 0, "it went on with the crown off");
        } finally {
            ShootingStar.end(wearer, true);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            wearer.removeEffect(MobEffects.SLOW_FALLING);
            data.startCooldown(Ability.SHOOTING_STAR, 0, 0);
        }
        Husk struck = husk;
        float full = struck.getMaxHealth();
        // The crater is dug, and the shockwave runs out, over a few ticks.
        helper.runAfterDelay(15, () -> {
            int gone = 0;
            for (BlockPos pos : BlockPos.betweenClosed(wallBase.offset(-4, -4, 0), wallBase.offset(4, 4, 2)))
                if (level.getBlockState(pos).isAir()) gone++;
            helper.assertTrue(gone >= 6, "the crash left only " + gone + " blocks gone from the wall");
            helper.assertTrue(level.getBlockState(wallBase.offset(4, 4, 2)).is(Blocks.STONE), "the crater reached the wall's far corner");
            helper.assertTrue(struck.getHealth() < full, "the crash's shockwave didn't hurt the husk beside it");
            struck.discard();
            for (BlockPos pos : BlockPos.betweenClosed(wallBase.offset(-4, -4, 0), wallBase.offset(4, 4, 2)))
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            helper.succeed();
        });
    }

    /**
     * A mace during Shooting Star: flying level it doesn't smash; a dive counts as a fall (as far as it has dropped, with
     * no cap), so it smashes and hits as hard as that fall would; the smash stops the drop and the dive starts over; and
     * climbing ends a dive. Gliding without Shooting Star doesn't smash, as in vanilla.
     */
    @GameTest(template = "test_floor", batch = "shooting_star", timeoutTicks = 100)
    public static void maceSmashesOnAShootingStarsDive(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer wearer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "starmace"));
        Vec3 air = helper.absoluteVec(new Vec3(1.5, 40, 1.5));
        wearer.moveTo(air.x, air.y, air.z, 0, 30);
        wearer.setOnGround(false);
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.CELESTIAL_SAPPHIRE, false);
        CrownMoves.unlockAll(crown);
        CrownGems.select(crown, CatastropheGem.CELESTIAL_SAPPHIRE);
        wearer.setItemSlot(EquipmentSlot.HEAD, crown);
        CrownPlayerData data = CrownHelper.data(wearer);
        ItemStack mace = new ItemStack(net.minecraft.world.item.Items.MACE);
        wearer.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, mace);
        var item = (net.minecraft.world.item.MaceItem) mace.getItem();
        Husk husk = EntityType.HUSK.create(level);
        husk.moveTo(air.x, air.y - 1, air.z + 1, 0, 0);
        level.addFreshEntity(husk);
        try {
            ShootingStar.start(wearer);
            wearer.startFallFlying();
            helper.assertTrue(wearer.isFallFlying() && ShootingStar.active(wearer), "the wearer isn't flying");
            var hit = wearer.damageSources().playerAttack(wearer);

            // Flying level: no smash.
            Vec3 at = wearer.position();
            for (int i = 0; i < 4; i++) {
                at = at.add(0, 0, 1.5);
                wearer.setPos(at);
                ShootingStar.tick(wearer);
            }
            helper.assertTrue(data.starDive == 0, "flying level counted as a dive: " + data.starDive);
            helper.assertFalse(net.minecraft.world.item.MaceItem.canSmashAttack(wearer), "a mace smashed in level flight");

            // A dive, dropping a block a tick for twelve ticks: it counts as a fall of about that much.
            for (int i = 0; i < 12; i++) {
                at = at.add(0, -1, 1);
                wearer.setPos(at);
                ShootingStar.tick(wearer);
            }
            helper.assertTrue(data.starDive > 9 && data.starDive < 13, "a twelve-block dive counted as " + data.starDive);
            helper.assertTrue(net.minecraft.world.item.MaceItem.canSmashAttack(wearer), "a mace didn't smash on a dive");
            data.starDive = 60; // no cap: a 60-block dive hits as a 60-block fall (22 + 52)
            float bonus = item.getAttackDamageBonus(husk, 6, hit);
            helper.assertTrue(Math.abs(bonus - 74) < 0.01, "a 60-block dive's smash added " + bonus + ", not 74");

            // The smash stops the drop, as it stops a fall, and the dive starts over.
            wearer.setDeltaMovement(0, -2, 1);
            item.hurtEnemy(mace, husk, wearer);
            item.postHurtEnemy(mace, husk, wearer);
            helper.assertTrue(Math.abs(wearer.getDeltaMovement().y - 0.01) < 1e-6, "the smash didn't stop the drop: " + wearer.getDeltaMovement());
            helper.assertTrue(data.starDive == 0, "the dive didn't start over after the smash");

            // Climbing ends a dive.
            data.starDive = 8;
            at = at.add(0, 1, 1);
            wearer.setPos(at);
            ShootingStar.tick(wearer);
            ShootingStar.tick(wearer);
            helper.assertTrue(data.starDive == 0, "climbing didn't end the dive");

            // Gliding without Shooting Star doesn't smash, however far the dive was.
            data.starDive = 20;
            ShootingStar.end(wearer, true);
            wearer.startFallFlying();
            helper.assertFalse(net.minecraft.world.item.MaceItem.canSmashAttack(wearer), "a mace smashed while gliding without Shooting Star");
        } finally {
            ShootingStar.end(wearer, true);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            wearer.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            wearer.removeEffect(MobEffects.SLOW_FALLING);
            data.startCooldown(Ability.SHOOTING_STAR, 0, 0);
            husk.discard();
        }
        helper.succeed();
    }
}
