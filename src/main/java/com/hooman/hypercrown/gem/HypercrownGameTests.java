package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.ActiveAbilities;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import com.mojang.authlib.GameProfile;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.event.GemProtectionCheckEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Regression tests for Milestone 1 fixes. Run with {@code gradlew runGameTestServer}. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class HypercrownGameTests {
    private HypercrownGameTests() {}

    /** Chunk X the test claim listener reports as claimed, or null when no test is using it. */
    private static volatile Integer claimedChunkX;
    private static boolean claimListenerRegistered;

    /** Line effects stop at the first claimed chunk instead of passing through it. */
    @GameTest(template = "test_floor")
    public static void lineEffectStopsAtClaimedChunk(GameTestHelper helper) {
        if (!claimListenerRegistered) {
            NeoForge.EVENT_BUS.addListener((GemProtectionCheckEvent event) -> {
                Integer claimed = claimedChunkX;
                if (claimed != null && event.center().getX() >> 4 == claimed) event.setCanceled(true);
            });
            claimListenerRegistered = true;
        }
        BlockPos origin = helper.absolutePos(new BlockPos(1, 1, 1));
        int blocked = (origin.getX() >> 4) + 1;
        boolean previous = HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.get();
        claimedChunkX = blocked;
        HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(false);
        try {
            double length = new GemProtection(helper.getLevel(), null)
                    .allowedLength(Vec3.atCenterOf(origin), new Vec3(1, 0, 0), 40, 0);
            double boundary = (blocked << 4) - (origin.getX() + 0.5);
            helper.assertTrue(length < boundary, "line entered the claimed chunk (length " + length + ")");
            helper.assertTrue(length >= boundary - 1, "line stopped too early (length " + length + ")");
        } finally {
            claimedChunkX = null;
            HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(previous);
        }
        helper.succeed();
    }

    /** A mob saved while frozen by Time Quartz must come back with its AI and gravity once reloaded. */
    @GameTest(template = "test_floor")
    public static void timeQuartzFreezeRestoredAfterReload(GameTestHelper helper) {
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 1);
        GemEffects.markFrozen(zombie);
        zombie.setNoAi(true);
        zombie.setNoGravity(true);

        CompoundTag saved = new CompoundTag();
        zombie.saveWithoutId(saved);
        zombie.discard();
        Zombie reloaded = EntityType.ZOMBIE.create(helper.getLevel());
        helper.assertTrue(reloaded != null, "zombie could not be created");
        reloaded.load(saved);
        helper.assertTrue(reloaded.isNoAi(), "precondition: frozen state was saved");

        GemEffects.onEntityJoin(reloaded);
        helper.assertFalse(reloaded.isNoAi(), "NoAI was not restored");
        helper.assertFalse(reloaded.isNoGravity(), "NoGravity was not restored");
        helper.assertFalse(reloaded.getPersistentData().contains("hypercrown_time_frozen"), "freeze marker left behind");
        helper.succeed();
    }

    /** Both powers on a Hypercrown key slot share a cooldown, so neither can be chained after the other. */
    @GameTest(template = "test_floor")
    public static void slotPartnersShareCooldown(GameTestHelper helper) {
        CrownPlayerData data = new CrownPlayerData();
        ActiveAbilities.startSlotCooldown(data, Ability.BLINK, 100, 200);
        helper.assertTrue(data.remaining(Ability.PHASE_DASH, 100) == 200, "partner was not locked");

        data.startCooldown(Ability.TIME_SNARE, 100, 600);
        ActiveAbilities.startSlotCooldown(data, Ability.ANCHOR, 100, 50);
        helper.assertTrue(data.remaining(Ability.TIME_SNARE, 100) == 600, "longer partner cooldown was shortened");
        helper.assertTrue(data.remaining(Ability.HYPERSTEP, 100) == 0, "unrelated ability was locked");
        helper.succeed();
    }

    /** The shared target rule skips the caster (unless allowed), tamed pets and villagers, and accepts hostile mobs. */
    @GameTest(template = "test_floor")
    public static void gemTargetingSparesCasterPetsAndVillagers(GameTestHelper helper) {
        ServerPlayer caster = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "gem_caster"));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 1);
        net.minecraft.world.entity.animal.Wolf wolf = helper.spawn(EntityType.WOLF, 2, 1, 1);
        wolf.tame(caster);
        net.minecraft.world.entity.npc.Villager villager = helper.spawn(EntityType.VILLAGER, 3, 1, 1);
        helper.assertTrue(GemTargeting.canAffect(caster, zombie, false), "hostile mob was spared");
        helper.assertFalse(GemTargeting.canAffect(caster, caster, false), "caster was hit by a gem that spares them");
        helper.assertTrue(GemTargeting.canAffect(caster, caster, true), "nuke gem could not hurt its caster");
        helper.assertFalse(GemTargeting.canAffect(caster, wolf, false), "tamed pet was not spared");
        helper.assertFalse(GemTargeting.canAffect(caster, villager, false), "villager was not spared");
        helper.succeed();
    }

    /** A root grants Tempered, and a second root inside the immunity window is downgraded. */
    @GameTest(template = "test_floor")
    public static void temperedBlocksRepeatedRoots(GameTestHelper helper) {
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 1);
        helper.assertTrue(ControlRules.root(zombie, 20), "first root did not land");
        helper.assertTrue(ControlRules.tempered(zombie), "root did not grant Tempered");
        helper.assertFalse(ControlRules.root(zombie, 20), "second root ignored Tempered");
        ControlRules.slow(zombie, 8, 100);
        var slow = zombie.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN);
        helper.assertTrue(slow != null, "slow was not applied");
        helper.succeed();
    }

    /** Effective gem cooldowns never drop below half the base cooldown, whatever the modifiers. */
    @GameTest(template = "test_floor")
    public static void gemCooldownHasFloor(GameTestHelper helper) {
        double previous = HypercrownConfig.GEM_COOLDOWN_MULTIPLIER.get();
        HypercrownConfig.GEM_COOLDOWN_MULTIPLIER.set(0.5);
        try {
            CatastropheGem gem = CatastropheGem.CELESTIAL_SAPPHIRE;
            int floor = gem.cooldownSeconds() * 10;
            helper.assertTrue(gem.cooldownTicks(true) >= floor, "enhanced cooldown went below the floor");
            helper.assertTrue(gem.cooldownTicks(false) >= floor, "cooldown went below the floor");
        } finally {
            HypercrownConfig.GEM_COOLDOWN_MULTIPLIER.set(previous);
        }
        helper.succeed();
    }

    /** The crater profile is deterministic, stays inside its radius, and never removes more than the old profile. */
    @GameTest(template = "test_floor")
    public static void craterProfileIsBoundedAndDeterministic(GameTestHelper helper) {
        int[][] sizes = {{GemTuning.ORBITAL_CRATER, GemTuning.ORBITAL_CRATER_DEPTH}, {GemTuning.NUKE_CRATER, GemTuning.NUKE_CRATER_DEPTH}, {25, 6}, {3, 3}};
        for (int[] size : sizes) for (long seed : new long[]{1L, 42L, -7L, 123_456_789L}) {
            int radius = size[0], depth = size[1];
            CraterProfile a = new CraterProfile(radius, depth, seed), b = new CraterProfile(radius, depth, seed);
            for (int x = -radius - 3; x <= radius + 3; x++) for (int z = -radius - 3; z <= radius + 3; z++) {
                int d = a.depthAt(x, z);
                helper.assertTrue(d == b.depthAt(x, z), "crater profile is not deterministic");
                helper.assertTrue(d <= a.maxDepth(), "column deeper than the profile's maximum");
                if (x * x + z * z > radius * radius) helper.assertTrue(d == 0, "crater column outside its radius");
            }
            helper.assertTrue(a.volume() <= CraterProfile.legacyVolume(radius, depth), "crater removes more blocks than the old profile");
            helper.assertTrue(a.depthAt(0, 0) >= CraterProfile.legacyDepth(radius, depth, 0, 0), "central basin is not deeper");
            for (int deg = 0; deg < 360; deg += 5) {
                double rim = a.rimRadius(Math.toRadians(deg));
                helper.assertTrue(rim <= radius && rim > radius * 0.75, "rim radius out of bounds: " + rim);
            }
        }
        helper.succeed();
    }

    /** Craters go through GemTerrain: terrain mode OFF carves nothing, and the per-activation budget is respected. */
    @GameTest(template = "test_floor")
    public static void craterRespectsTerrainModeAndBudget(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(2, 3, 2));
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) for (int y = -6; y <= -1; y++)
            level.setBlock(center.offset(x, y, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
        var previousMode = HypercrownConfig.TERRAIN_DAMAGE_MODE.get();
        int previousBudget = HypercrownConfig.MAX_BLOCKS_PER_ACTIVATION.get();
        try {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(HypercrownConfig.TerrainDamageMode.OFF);
            GemTerrain.Session off = GemTerrain.begin(level, null);
            helper.assertTrue(GemEffects.crater(level, off, center, 4, false, 3, 7L) == 0, "crater carved with terrain damage OFF");
            helper.assertTrue(off.used() == 0, "terrain edits queued with terrain damage OFF");

            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(HypercrownConfig.TerrainDamageMode.NATURAL_ONLY);
            HypercrownConfig.MAX_BLOCKS_PER_ACTIVATION.set(25);
            GemTerrain.Session limited = GemTerrain.begin(level, null);
            int reached = GemEffects.crater(level, limited, center, 4, false, 3, 7L);
            helper.assertTrue(limited.used() <= 25, "crater exceeded the per-activation block budget: " + limited.used());
            helper.assertTrue(limited.used() > 0, "crater carved nothing in natural stone");
            helper.assertTrue(reached > 0 && reached <= 4, "reported crater radius out of range: " + reached);
        } finally {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(previousMode);
            HypercrownConfig.MAX_BLOCKS_PER_ACTIVATION.set(previousBudget);
            GemTerrain.clear();
        }
        helper.succeed();
    }

    /** The forge-level check rejects crowns that don't match the world record and accepts the one that does. */
    @GameTest(template = "test_floor")
    public static void canonicalCrownCheck(GameTestHelper helper) {
        // FakePlayer avoids the login event (and its client sync packet) that a mock connected player fires.
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "crown_test"));
        CrownWorldData world = CrownWorldData.get(helper.getLevel().getServer());
        world.reset();
        try {
            UUID crownId = UUID.randomUUID();
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            crown.set(ModRegistries.OWNER.get(), new CrownOwner(player.getUUID(), "test"));
            crown.set(ModRegistries.CROWN_ID.get(), crownId);
            player.setItemSlot(EquipmentSlot.HEAD, crown);

            world.recordUncountedForge(player.getUUID(), UUID.randomUUID());
            helper.assertFalse(CrownHelper.isCanonicalHypercrown(player), "mismatched crown ID was accepted");

            world.recordUncountedForge(player.getUUID(), crownId);
            helper.assertTrue(CrownHelper.isCanonicalHypercrown(player), "canonical crown was rejected");
            helper.assertTrue(world.crownsForged() == 0, "uncounted forge used up the world limit");
        } finally {
            world.reset();
        }
        helper.succeed();
    }
}
