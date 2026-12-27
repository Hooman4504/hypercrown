package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.entity.StarWheelEntity;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Star Wheel (the Celestial Sapphire's first move), and the Energy Beam's move to the Thunder Diamond. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class StarWheelTests {
    private StarWheelTests() {}

    private static ServerPlayer thrower(GameTestHelper helper, int height, String name) {
        ServerLevel level = helper.getLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, height, 0);
        BlockPos base = BlockPos.containing(at);
        // It curves several blocks off its line, and a star in a chunk that isn't ticking stops there.
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 2; dz++) {
                ChunkPos chunk = new ChunkPos(base.offset(dx * 16, 0, dz * 16));
                level.setChunkForced(chunk.x, chunk.z, true);
            }
        // No floor: a test thrower doesn't fall, nor a husk without its AI. High above the other tests, which fly, hook and
        // shoot upward, and with nothing built that their rays could catch.
        ServerPlayer thrower = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
        thrower.moveTo(at.x, at.y, at.z, 0, 0); // facing south, along +Z
        thrower.setOnGround(true);
        thrower.setDeltaMovement(Vec3.ZERO);
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.CELESTIAL_SAPPHIRE, false);
        CrownMoves.unlockAll(crown);
        CrownGems.select(crown, CatastropheGem.CELESTIAL_SAPPHIRE);
        thrower.setItemSlot(EquipmentSlot.HEAD, crown);
        CrownPlayerData data = CrownHelper.data(thrower);
        for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
        data.lastPvpTick = -10_000;
        return thrower;
    }

    private static Husk husk(GameTestHelper helper, ServerPlayer thrower, double side, double ahead) {
        Husk husk = new Husk(EntityType.HUSK, helper.getLevel());
        husk.setNoAi(true);
        husk.setSilent(true);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        husk.setHealth(200);
        husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        husk.moveTo(thrower.getX() + side, thrower.getY(), thrower.getZ() + ahead, 180, 0);
        helper.getLevel().addFreshEntity(husk);
        return husk;
    }

    private static void cleanUp(ServerPlayer thrower, Husk... husks) {
        StarWheelEntity star = StarWheel.star(thrower);
        if (star != null) star.discard();
        for (Husk husk : husks) husk.discard();
        thrower.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
    }

    /** The Celestial Sapphire throws the star now; the beam is the Thunder Diamond's second move. */
    @GameTest(template = "test_floor", batch = "star_wheel_moves")
    public static void theBeamMovedToTheThunderDiamond(GameTestHelper helper) {
        helper.assertTrue(CrownGems.grant(CatastropheGem.CELESTIAL_SAPPHIRE).active() == Ability.STAR_WHEEL, "Star Wheel is not the sapphire's first move");
        helper.assertTrue(CrownMoves.move(CatastropheGem.THUNDER_DIAMOND, 1) == Ability.ENERGY_BEAM, "the beam is not the Thunder Diamond's second move");
        helper.assertTrue(CrownGems.source(Ability.ENERGY_BEAM) == CatastropheGem.THUNDER_DIAMOND, "the beam doesn't count as the Thunder Diamond's");
        helper.assertTrue(com.hooman.hypercrown.config.HypercrownConfig.BEAM_DAMAGE.getDefault() == 25.0, "the beam's full charge is not 25");
        helper.succeed();
    }

    /**
     * Thrown, it goes out about its range, comes back to the hand, hits what it passes once each way, waits a moment for
     * the catch and fades; only then does the cooldown start.
     */
    @GameTest(template = "test_floor", batch = "star_wheel_throw", timeoutTicks = 120)
    public static void theStarGoesOutHitsTwiceAndComesBack(GameTestHelper helper) {
        ServerPlayer thrower = thrower(helper, 120, "star_thrower");
        CrownPlayerData data = CrownHelper.data(thrower);
        Husk husk = husk(helper, thrower, 0, 8);
        Vec3 start = thrower.getEyePosition();
        ActiveAbilities.handle(thrower, Ability.STAR_WHEEL, false, false);
        StarWheelEntity star = StarWheel.star(thrower);
        helper.assertTrue(star != null, "Star Wheel threw no star");
        helper.assertTrue(data.remaining(Ability.STAR_WHEEL, CrownHelper.serverTime(thrower)) == 0, "the cooldown started on the throw");
        AtomicInteger farthest = new AtomicInteger();
        AtomicBoolean back = new AtomicBoolean();
        helper.onEachTick(() -> {
            if (star.isRemoved()) return;
            farthest.set(Math.max(farthest.get(), (int) star.position().distanceTo(start)));
            if (star.state() == StarWheelEntity.HELD) back.set(true);
        });
        helper.runAfterDelay(CrownTuning.STAR_OUT_TICKS * 2 + 25, () -> {
            try {
                helper.assertTrue(farthest.get() >= CrownTuning.STAR_RANGE * 0.75 && farthest.get() <= CrownTuning.STAR_RANGE + 3,
                        "the star went " + farthest.get() + " blocks, not about " + CrownTuning.STAR_RANGE);
                helper.assertTrue(back.get(), "the star never came back to the hand");
                helper.assertTrue(star.isRemoved() && StarWheel.star(thrower) == null, "an uncaught star didn't fade");
                float lost = 200 - husk.getHealth();
                double hit = CrownTuning.STAR_DAMAGE * CrownHelper.power(thrower);
                helper.assertTrue(lost > hit * 1.5, "the star didn't hit the husk on the way out and back: " + lost + " of " + hit + " a hit");
                helper.assertTrue(data.remaining(Ability.STAR_WHEEL, CrownHelper.serverTime(thrower)) > 0, "the run ended without a cooldown");
            } finally {
                cleanUp(thrower, husk);
            }
            helper.succeed();
        });
    }

    /** Caught as it comes back, it goes out again twice as fast, up to four throws; the cooldown waits for the run to end. */
    @GameTest(template = "test_floor", batch = "star_wheel_catch", timeoutTicks = 160)
    public static void catchingThrowsItAgainFaster(GameTestHelper helper) {
        ServerPlayer thrower = thrower(helper, 126, "star_catcher");
        CrownPlayerData data = CrownHelper.data(thrower);
        ActiveAbilities.handle(thrower, Ability.STAR_WHEEL, false, false);
        StarWheelEntity star = StarWheel.star(thrower);
        helper.assertTrue(star != null, "Star Wheel threw no star");
        AtomicInteger highest = new AtomicInteger(1);
        AtomicBoolean cooledEarly = new AtomicBoolean();
        helper.onEachTick(() -> {
            if (star.isRemoved()) return;
            if (data.remaining(Ability.STAR_WHEEL, CrownHelper.serverTime(thrower)) > 0) cooledEarly.set(true);
            // Pressed while it is still out: nothing happens.
            if (star.state() == StarWheelEntity.OUT) {
                ActiveAbilities.handle(thrower, Ability.STAR_WHEEL, false, false);
                return;
            }
            if (star.catchable(thrower)) {
                ActiveAbilities.handle(thrower, Ability.STAR_WHEEL, false, false);
                highest.set(Math.max(highest.get(), star.throwNumber()));
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(star.isRemoved(), "the run hasn't ended");
            try {
                helper.assertFalse(cooledEarly.get(), "the cooldown started before the run ended");
                helper.assertTrue(highest.get() == CrownTuning.STAR_THROWS, "the run reached throw " + highest.get() + ", not " + CrownTuning.STAR_THROWS);
                helper.assertTrue(data.remaining(Ability.STAR_WHEEL, CrownHelper.serverTime(thrower)) > 0, "the run ended without a cooldown");
            } finally {
                cleanUp(thrower);
            }
        });
    }

    /** With Guiding Light on, the star homes on the creature the light picks out, off to the side it doesn't curve to. */
    @GameTest(template = "test_floor", batch = "star_wheel_guided", timeoutTicks = 80)
    public static void guidingLightSteersTheStar(GameTestHelper helper) {
        ServerPlayer thrower = thrower(helper, 132, "star_guided");
        Husk husk = husk(helper, thrower, 4.5, 10);
        ActiveAbilities.handle(thrower, Ability.GUIDING_LIGHT, false, false);
        helper.assertTrue(GuidingLight.active(thrower), "Guiding Light didn't start");
        ActiveAbilities.handle(thrower, Ability.STAR_WHEEL, false, false);
        helper.succeedWhen(() -> {
            helper.assertTrue(husk.getHealth() < 200, "the guided star didn't find the husk off to the side");
            cleanUp(thrower, husk);
        });
    }

    /** An unguided star thrown the same way passes the husk by (the guided test's control). */
    @GameTest(template = "test_floor", batch = "star_wheel_unguided", timeoutTicks = 80)
    public static void anUnguidedStarPassesBy(GameTestHelper helper) {
        ServerPlayer thrower = thrower(helper, 138, "star_unguided");
        Husk husk = husk(helper, thrower, 4.5, 10);
        ActiveAbilities.handle(thrower, Ability.STAR_WHEEL, false, false);
        helper.runAfterDelay(CrownTuning.STAR_OUT_TICKS * 2 + 15, () -> {
            try {
                helper.assertTrue(husk.getHealth() == 200, "an unguided star curved onto a husk well off its line");
            } finally {
                cleanUp(thrower, husk);
            }
            helper.succeed();
        });
    }
}
