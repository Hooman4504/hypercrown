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
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.hooman.hypercrown.event.GemSocketEvents;
import com.hooman.hypercrown.forge.CrownForgeRecipes;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.item.ForgedWeapon;
import com.hooman.hypercrown.weapon.DeferredStrikes;
import com.hooman.hypercrown.weapon.Diamondback;
import com.hooman.hypercrown.weapon.FrostPowers;
import com.hooman.hypercrown.weapon.WeaponTuning;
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

    /** A stand-in for a claim mod: while {@link #claimedChunkX} is set, every chunk with that X is protected from everyone. */
    private static void registerClaimListener() {
        if (claimListenerRegistered) return;
        NeoForge.EVENT_BUS.addListener((GemProtectionCheckEvent event) -> {
            Integer claimed = claimedChunkX;
            if (claimed != null && event.chunks().stream().anyMatch(chunk -> chunk.x == claimed)) event.setCanceled(true);
        });
        claimListenerRegistered = true;
    }

    /** Line effects stop at the first claimed chunk instead of passing through it. */
    @GameTest(template = "test_floor")
    public static void lineEffectStopsAtClaimedChunk(GameTestHelper helper) {
        registerClaimListener();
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

    /** Each crown ability has its own cooldown: using one leaves the others ready. */
    @GameTest(template = "test_floor")
    public static void abilityCooldownsAreSeparate(GameTestHelper helper) {
        CrownPlayerData data = new CrownPlayerData();
        data.startCooldown(Ability.BLINK, 100, 200);
        helper.assertTrue(data.remaining(Ability.BLINK, 100) == 200, "the cooldown did not start");
        helper.assertTrue(data.remaining(Ability.PHASE_DASH, 100) == 0 && data.remaining(Ability.HYPERSTEP, 100) == 0, "another ability was locked");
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
            // Its edits are applied now rather than cleared: the queue is the level's, and tests running beside this one
            // (a black hole eating a cube) have edits waiting in it too.
            GemTerrain.tick(level);
        }
        helper.succeed();
    }

    /** At any angle the rift plans every block inside its shape exactly once, and the drops of what it takes are kept. */
    @GameTest(template = "test_floor")
    public static void voidRiftLeavesNoGapsAndKeepsDrops(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        // Well above the test floor so the stone never touches a neighbouring test.
        BlockPos base = helper.absolutePos(new BlockPos(2, 60, 2));
        Vec3 origin = Vec3.atCenterOf(base);
        double length = 9;
        int span = 12;
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-span, -span, -span), base.offset(span, span, span))) level.setBlock(pos, stone, 2);
        var previousMode = HypercrownConfig.TERRAIN_DAMAGE_MODE.get();
        try {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(HypercrownConfig.TerrainDamageMode.NATURAL_ONLY);
            for (Vec3 direction : new Vec3[]{new Vec3(1, 0, 0), new Vec3(1, 0, 1), new Vec3(1, 0.37, 0.61), new Vec3(-0.3, -0.8, 0.5)}) {
                RiftShape shape = new RiftShape(origin, direction);
                GemTerrain.Session terrain = GemTerrain.begin(level, null);
                VoidRift.Plan plan = VoidRift.plan(level, terrain, shape, length);
                java.util.Set<BlockPos> planned = new java.util.HashSet<>();
                for (VoidRift.Cell cell : plan.cells())
                    helper.assertTrue(planned.add(cell.pos()), "rift planned a block twice: " + cell.pos());
                helper.assertTrue(plan.length() == length, "rift stopped early in stone: " + plan.length());
                for (BlockPos pos : BlockPos.betweenClosed(base.offset(-span, -span, -span), base.offset(span, span, span))) {
                    Vec3 center = Vec3.atCenterOf(pos);
                    double s = shape.along(center);
                    boolean inside = s >= 1 && s <= length && shape.inLens(center, 0, 0);
                    helper.assertTrue(inside == planned.contains(pos), "plan does not match the rift's shape at " + pos + " for " + direction);
                }
                GemTerrain.Swallowed swallowed = new GemTerrain.Swallowed();
                for (VoidRift.Cell cell : plan.cells())
                    helper.assertTrue(terrain.swallow(cell.pos(), GemTuning.VOID_MAX_HARDNESS, swallowed), "planned block was refused");
                GemTerrain.tick(level);
                helper.assertTrue(swallowed.settled(), "queued blocks were not applied");
                for (VoidRift.Cell cell : plan.cells())
                    helper.assertTrue(level.getBlockState(cell.pos()).isAir(), "a block in the rift's path survived: " + cell.pos());
                var stacks = swallowed.take();
                helper.assertTrue(stacks.size() == 1 && stacks.get(0).is(net.minecraft.world.item.Items.COBBLESTONE), "stone did not merge into one cobblestone stack");
                helper.assertTrue(stacks.get(0).getCount() == plan.cells().size(), "drops were lost: " + stacks.get(0).getCount() + " of " + plan.cells().size());
                for (VoidRift.Cell cell : plan.cells()) level.setBlock(cell.pos(), stone, 2);
            }
        } finally {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(previousMode);
            for (BlockPos pos : BlockPos.betweenClosed(base.offset(-span, -span, -span), base.offset(span, span, span))) level.setBlock(pos, air, 2);
        }
        helper.succeed();
    }

    /** The rift cuts built blocks in NATURAL_ONLY mode (other gems still may not), and terrain mode OFF still stops it. */
    @GameTest(template = "test_floor")
    public static void voidRiftCutsAnyBlockUnlessTerrainIsOff(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(2, 90, 2));
        BlockPos planks = base.east(3);
        level.setBlock(planks, net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), 2);
        RiftShape shape = new RiftShape(Vec3.atCenterOf(base), new Vec3(1, 0, 0));
        var previousMode = HypercrownConfig.TERRAIN_DAMAGE_MODE.get();
        try {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(HypercrownConfig.TerrainDamageMode.NATURAL_ONLY);
            GemTerrain.Session natural = GemTerrain.begin(level, null);
            helper.assertFalse(natural.breakable(planks, GemTuning.VOID_MAX_HARDNESS), "other gems could break built blocks");
            VoidRift.Plan plan = VoidRift.plan(level, natural, shape, 6);
            helper.assertTrue(plan.length() == 6, "planks stopped the rift");
            helper.assertTrue(plan.cells().stream().anyMatch(cell -> cell.pos().equals(planks)), "rift did not cut the planks");

            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(HypercrownConfig.TerrainDamageMode.OFF);
            VoidRift.Plan off = VoidRift.plan(level, GemTerrain.begin(level, null), shape, 6);
            helper.assertTrue(off.cells().isEmpty(), "rift cut blocks with terrain damage OFF");
            helper.assertTrue(off.length() < 6, "rift passed through a block with terrain damage OFF");
        } finally {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(previousMode);
            level.setBlock(planks, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeed();
    }

    /** The shot carves a wide tunnel and a blast where it stops, plans nothing twice, and leaves the caster's footing alone. */
    @GameTest(template = "test_floor")
    public static void railgunCarvesWideTunnelAndSparesFooting(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(2, 120, 2));
        Vec3 origin = Vec3.atCenterOf(base);
        int span = 16;
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-span, -span, -span), base.offset(span, span, span))) level.setBlock(pos, stone, 2);
        var previousMode = HypercrownConfig.TERRAIN_DAMAGE_MODE.get();
        try {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(HypercrownConfig.TerrainDamageMode.NATURAL_ONLY);
            Railgun.Plan plan = Railgun.plan(level, GemTerrain.begin(level, null), origin, new Vec3(1, 0, 0), 12, 5L);
            java.util.Set<BlockPos> planned = new java.util.HashSet<>();
            for (Railgun.Cell cell : plan.cells()) helper.assertTrue(planned.add(cell.pos()), "shot planned a block twice: " + cell.pos());
            helper.assertTrue(plan.length() == 12, "shot stopped early in stone: " + plan.length());
            helper.assertTrue(plan.stopRadius() > 0, "no blast where the shot stopped");
            helper.assertTrue(plan.cells().size() > 200, "tunnel is too small: " + plan.cells().size());
            helper.assertTrue(planned.contains(base.offset(9, 2, 0)) && planned.contains(base.offset(9, 0, -2)), "tunnel is not wide");
            // The block under the caster's feet (eye height is about 1.6) and the floor right in front of them survive.
            for (int x = -1; x <= 2; x++) helper.assertFalse(planned.contains(base.offset(x, -2, 0)), "shot took the caster's footing at " + x);
            helper.assertTrue(Railgun.boreRadius(GemTuning.THUNDER_NODE_SPACING) > Railgun.boreRadius(GemTuning.THUNDER_NODE_SPACING * 1.5), "no swell at a shock node");
        } finally {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(previousMode);
            for (BlockPos pos : BlockPos.betweenClosed(base.offset(-span, -span, -span), base.offset(span, span, span))) level.setBlock(pos, air, 2);
        }
        helper.succeed();
    }

    /** The slug goes through built blocks on its own line only, stops at what it cannot cut, and terrain OFF carves nothing. */
    @GameTest(template = "test_floor")
    public static void railgunRespectsTerrainRules(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(2, 160, 2));
        Vec3 origin = Vec3.atCenterOf(base);
        Vec3 east = new Vec3(1, 0, 0);
        BlockPos onLine = base.east(5), offLine = base.offset(5, 2, 0), bedrock = base.east(9);
        level.setBlock(onLine, net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), 2);
        level.setBlock(offLine, net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), 2);
        level.setBlock(bedrock, net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState(), 2);
        var previousMode = HypercrownConfig.TERRAIN_DAMAGE_MODE.get();
        try {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(HypercrownConfig.TerrainDamageMode.NATURAL_ONLY);
            GemTerrain.Session natural = GemTerrain.begin(level, null);
            Railgun.Plan plan = Railgun.plan(level, natural, origin, east, 20, 5L);
            helper.assertTrue(plan.cells().stream().anyMatch(cell -> cell.pos().equals(onLine) && cell.core()), "slug did not pass through planks on its line");
            helper.assertFalse(plan.cells().stream().anyMatch(cell -> cell.pos().equals(offLine)), "bore took built blocks in NATURAL_ONLY");
            helper.assertTrue(plan.length() < 10, "shot passed through bedrock: " + plan.length());
            helper.assertFalse(plan.cells().stream().anyMatch(cell -> cell.pos().equals(bedrock)), "shot planned to remove bedrock");

            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(HypercrownConfig.TerrainDamageMode.OFF);
            Railgun.Plan off = Railgun.plan(level, GemTerrain.begin(level, null), origin, east, 20, 5L);
            helper.assertTrue(off.cells().isEmpty(), "shot carved blocks with terrain damage OFF");
            helper.assertTrue(off.length() < 6, "shot passed through a block with terrain damage OFF: " + off.length());
        } finally {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(previousMode);
            for (BlockPos pos : new BlockPos[]{onLine, offLine, bedrock}) level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeed();
    }

    /** Every weapon can be forged from its own gem, base item and catalyst, and only those. */
    @GameTest(template = "test_floor")
    public static void everyForgedWeaponHasItsOwnRecipe(GameTestHelper helper) {
        for (CrownWeaponKind kind : CrownWeaponKind.values()) {
            helper.assertTrue(kind.outputStack().getItem() instanceof ForgedWeapon, kind + " is not a forged weapon");
            SimpleContainer inputs = new SimpleContainer(kind.gemStack(), new ItemStack(kind.baseWeapon()), new ItemStack(kind.catalyst()));
            helper.assertTrue(CrownForgeRecipes.find(inputs) == kind, kind + " does not come from its own recipe");
        }
        helper.succeed();
    }

    /** Forged weapons' full power (forgedWeaponsFullPower) for the tests of the moves it gives back. */
    private static boolean fullPowerBefore;

    @net.minecraft.gametest.framework.BeforeBatch(batch = "full_power")
    public static void fullPowerOn(net.minecraft.server.level.ServerLevel level) {
        fullPowerBefore = com.hooman.hypercrown.config.HypercrownConfig.FORGED_WEAPONS_FULL_POWER.get();
        com.hooman.hypercrown.config.HypercrownConfig.FORGED_WEAPONS_FULL_POWER.set(true);
    }

    @net.minecraft.gametest.framework.AfterBatch(batch = "full_power")
    public static void fullPowerOff(net.minecraft.server.level.ServerLevel level) {
        com.hooman.hypercrown.config.HypercrownConfig.FORGED_WEAPONS_FULL_POWER.set(fullPowerBefore);
    }

    /** Stages come with charge time, and the diamonds carried cap them (all four with full power). */
    @GameTest(template = "test_floor", batch = "full_power")
    public static void diamondbackStagesScaleWithChargeAndAmmo(GameTestHelper helper) {
        WeaponTuning.RailStage[] stages = WeaponTuning.RAIL_STAGES;
        helper.assertTrue(stages.length == 4, "the railgun should have four stages");
        helper.assertTrue(stages[0].diamonds() == 1 && stages[3].diamonds() == 20, "wrong diamond costs");
        helper.assertTrue(stages[0].shot().primary() == 8, "a tap should do 8 damage");
        helper.assertTrue(stages[0].shot().primary() * stages[1].diamonds() / stages[0].diamonds() < stages[1].shot().primary(),
                "taps should never beat a Stage II shot for the same diamonds");
        for (int i = 1; i < stages.length; i++)
            helper.assertTrue(stages[i].shot().primary() > stages[i - 1].shot().primary() && stages[i].chargeTicks() > stages[i - 1].chargeTicks(), "stage " + i + " is not a step up");
        helper.assertTrue(Diamondback.stage(0, 0) == -1, "fired with no diamonds");
        helper.assertTrue(Diamondback.stage(0, 64) == 0, "a tap should be stage I");
        helper.assertTrue(Diamondback.stage(stages[3].chargeTicks(), 64) == 3, "a full charge should be stage IV");
        helper.assertTrue(Diamondback.stage(stages[3].chargeTicks(), 5) == 1, "stage should be capped by ammo");
        helper.succeed();
    }

    /** A tap costs one diamond, hits a zombie for 80% of its health, and leaves the ground alone. */
    @GameTest(template = "test_floor")
    public static void diamondbackTapFireHitsWithoutTerrainDamage(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 110, 1)); // clear of the test floor's own blocks
        ServerPlayer shooter = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "rail_test"));
        shooter.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        shooter.setYRot(-90); // east
        shooter.setXRot(0);
        shooter.getInventory().clearContent();
        shooter.setItemSlot(EquipmentSlot.MAINHAND, CrownWeaponKind.DIAMONDBACK.outputStack());
        shooter.getInventory().add(new ItemStack(Items.DIAMOND, 3));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 5, 110, 1);
        zombie.setNoAi(true);
        zombie.setPos(at.getX() + 4.5, at.getY(), at.getZ() + 0.5);
        Diamondback.startCharge(shooter);
        Diamondback.fire(shooter);
        helper.assertTrue(Diamondback.ammo(shooter) == 2, "tap fire should cost exactly one diamond, left " + Diamondback.ammo(shooter));
        double expected = 20 - WeaponTuning.RAIL_STAGES[0].shot().primary() * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        helper.assertTrue(Math.abs(zombie.getHealth() - expected) < 0.01, "zombie health should be " + expected + ", was " + zombie.getHealth());
        helper.assertTrue(shooter.getCooldowns().isOnCooldown(shooter.getMainHandItem().getItem()), "no cooldown after firing");
        helper.succeed();
    }

    /** A sharpened scythe's rift stops at the first solid block and takes nothing with it. */
    @GameTest(template = "test_floor")
    public static void scytheSlashLeavesTerrainAlone(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(2, 140, 2));
        BlockPos wall = base.east(8);
        level.setBlock(wall, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        try {
            RiftShape shape = new RiftShape(Vec3.atCenterOf(base), new Vec3(1, 0, 0), RiftProfile.SLASH, 0.4);
            VoidRift.Plan plan = VoidRift.plan(level, GemTerrain.begin(level, null), shape, RiftProfile.SLASH.length());
            helper.assertTrue(plan.cells().isEmpty(), "a slash planned to take blocks");
            helper.assertTrue(plan.length() <= 8, "a slash passed through stone: " + plan.length());
            helper.assertTrue(Math.abs(shape.right().y) > 0.1, "a slash should be angled, not level");
            helper.assertFalse(RiftProfile.SLASH.cutsTerrain(), "slashes must not cut terrain");
        } finally {
            level.setBlock(wall, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeed();
    }

    /**
     * Rift Cut never reaches behind its caster: a husk 3 blocks behind them is neither hurt nor pulled, however the
     * crescent's tips sweep back or its pull reaches; one 10 blocks ahead is cut.
     */
    @GameTest(template = "test_floor", batch = "rift_cut_behind", timeoutTicks = 120)
    public static void riftCutNeverReachesBehind(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "rift_cut_test"));
        BlockPos at = helper.absolutePos(new BlockPos(1, 170, 1));
        net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos(at);
        for (int cx = -1; cx <= 2; cx++)
            for (int cz = -1; cz <= 1; cz++)
                level.setChunkForced(chunk.x + cx, chunk.z + cz, true);
        // Facing east, down the X axis.
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90, 0);
        java.util.function.Function<Double, net.minecraft.world.entity.monster.Husk> husk = dx -> {
            var h = net.minecraft.world.entity.EntityType.HUSK.create(level);
            h.moveTo(player.getX() + dx, player.getY(), player.getZ() + 1, 0, 0);
            h.setNoGravity(true);
            h.setNoAi(true);
            level.addFreshEntity(h);
            return h;
        };
        var behind = husk.apply(-3.0);
        var ahead = husk.apply(10.0);
        double behindX = behind.getX();
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> VoidRift.launch(level, player, player.getEyePosition(), new net.minecraft.world.phys.Vec3(1, 0, 0), 1, 0))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(behind.isAlive() && behind.getHealth() >= behind.getMaxHealth(), "the rift hurt a husk behind its caster");
                    helper.assertTrue(behind.getX() <= behindX + 0.05, "the rift pulled a husk behind its caster toward it: " + (behind.getX() - behindX));
                    helper.assertTrue(!ahead.isAlive() || ahead.getHealth() < ahead.getMaxHealth(), "the rift missed a husk 10 blocks ahead");
                    behind.discard();
                    ahead.discard();
                })
                .thenSucceed();
    }

    /** Using a sharpened scythe puts you at your last rift and stops it; it waits until it has run out to go on cooldown. */
    @GameTest(template = "test_floor")
    public static void scytheStepsThroughItsRift(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "reaper_test"));
        BlockPos at = helper.absolutePos(new BlockPos(1, 200, 1));
        // Facing east, down the X axis.
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90, 0);
        var scythe = com.hooman.hypercrown.forge.CrownWeaponKind.VOID_REAPER.outputStack();
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, scythe);
        var item = (com.hooman.hypercrown.item.weapon.VoidReaperItem) scythe.getItem();
        item.use(level, player, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(com.hooman.hypercrown.item.weapon.VoidReaperItem.sharpened(scythe), "using it should sharpen it");
        helper.assertFalse(player.getCooldowns().isOnCooldown(item), "a cooldown now would stop it being used while sharpened");

        double startX = player.getX();
        boolean firstCutRises = com.hooman.hypercrown.item.weapon.VoidReaperItem.nextCutRises(scythe);
        item.onSwing(player, scythe);
        helper.assertTrue(com.hooman.hypercrown.item.weapon.VoidReaperItem.nextCutRises(scythe) != firstCutRises, "cuts should take turns");
        VoidRift rift = VoidRift.latestSlash(player);
        helper.assertTrue(rift != null, "a swing should have cut a rift");
        // A fake player has no client to be moved by, so where it would go is asked directly.
        var feet = com.hooman.hypercrown.item.weapon.VoidReaperItem.standingRoom(player, rift);
        helper.assertTrue(feet != null && Math.abs(feet.x - startX - rift.progress()) < 0.01, "should land " + rift.progress() + " along, not at " + feet);
        item.use(level, player, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(VoidRift.latestSlash(player) == null, "the rift should have been stopped");
        helper.assertTrue(player.getCooldowns().isOnCooldown(item), "no cooldown after stepping through");

        player.getCooldowns().removeCooldown(item);
        item.use(level, player, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertFalse(player.getCooldowns().isOnCooldown(item), "no rift should mean no step and no cooldown");

        scythe.set(com.hooman.hypercrown.registry.ModRegistries.SHARPENED_UNTIL.get(), level.getGameTime());
        item.inventoryTick(scythe, level, player, 0, true);
        helper.assertFalse(com.hooman.hypercrown.item.weapon.VoidReaperItem.sharpened(scythe), "the edge should wear off");
        helper.assertTrue(player.getCooldowns().isOnCooldown(item), "the cooldown should start when the edge wears off");
        helper.succeed();
    }

    /** A tomb is a hollow shell, so the target freezes without suffocating. */
    @GameTest(template = "test_floor")
    public static void iceTombIsHollow(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        var previousMode = HypercrownConfig.TERRAIN_DAMAGE_MODE.get();
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 2, 100, 2);
        zombie.setNoAi(true);
        zombie.setNoGravity(true);
        BlockPos feet = zombie.blockPosition();
        try {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(HypercrownConfig.TerrainDamageMode.NATURAL_ONLY);
            FrostPowers.entomb(level, null, zombie);
            GemTerrain.tick(level);
            helper.assertTrue(level.getBlockState(feet.below()).is(ModRegistries.FLASH_ICE.get()), "no ice under the target");
            helper.assertTrue(level.getBlockState(feet.above(2)).is(ModRegistries.FLASH_ICE.get()), "no ice over the target");
            helper.assertTrue(level.getBlockState(feet.west()).is(ModRegistries.FLASH_ICE.get()), "no ice beside the target");
            helper.assertTrue(level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir(), "ice inside the tomb would suffocate the target");
            helper.assertTrue(ControlRules.tempered(zombie), "a tomb should leave the target Tempered");
        } finally {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(previousMode);
            for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, -2, -2), feet.offset(2, 3, 2))) level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeed();
    }

    /** The Last Hour's banked damage arrives by itself after the delay. */
    @GameTest(template = "test_floor")
    public static void lastHourEchoLandsLater(GameTestHelper helper) {
        ServerPlayer wielder = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "echo_test"));
        // A husk, because a zombie would also burn in the test world's daylight.
        var husk = helper.spawn(EntityType.HUSK, 1, 1, 1);
        husk.setNoAi(true);
        DeferredStrikes.bank(helper.getLevel(), wielder, husk, 5);
        helper.assertTrue(husk.getHealth() == 20, "the echo landed early");
        helper.runAfterDelay(WeaponTuning.ECHO_DELAY + 3, () -> {
            double expected = 20 - 5 * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
            helper.assertTrue(Math.abs(husk.getHealth() - expected) < 0.01, "echo should leave " + expected + ", left " + husk.getHealth());
            helper.succeed();
        });
    }

    /** Each hit's echo runs on its own clock: a later hit neither delays an earlier one nor lands with it. */
    @GameTest(template = "test_floor")
    public static void lastHourEchoesKeepTheirOwnTime(GameTestHelper helper) {
        ServerPlayer wielder = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "echo_time_test"));
        var husk = helper.spawn(EntityType.HUSK, 1, 1, 1);
        husk.setNoAi(true);
        double scale = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        DeferredStrikes.bank(helper.getLevel(), wielder, husk, 5);
        helper.runAfterDelay(10, () -> DeferredStrikes.bank(helper.getLevel(), wielder, husk, 3));
        helper.runAfterDelay(WeaponTuning.ECHO_DELAY + 3, () -> helper.assertTrue(Math.abs(husk.getHealth() - (20 - 5 * scale)) < 0.01, "first echo should land alone, left " + husk.getHealth()));
        helper.runAfterDelay(WeaponTuning.ECHO_DELAY + 13, () -> {
            helper.assertTrue(Math.abs(husk.getHealth() - (20 - 8 * scale)) < 0.01, "second echo should have landed, left " + husk.getHealth());
            helper.succeed();
        });
    }

    /** A black hole eats through solid ground in bulk, not a scattering of blocks (with full power; without, it takes none). */
    @GameTest(template = "test_floor", timeoutTicks = 400, batch = "full_power")
    public static void blackHoleEatsTerrain(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos middle = helper.absolutePos(new BlockPos(1, 190, 1)); // tests run side by side: above the others' blocks
        Iterable<BlockPos> cube = BlockPos.betweenClosed(middle.offset(-5, -5, -5), middle.offset(5, 5, 5));
        // The cube can straddle chunks the test does not keep loaded, where the hole's edits are rightly skipped.
        var chunks = new java.util.ArrayList<net.minecraft.world.level.ChunkPos>();
        for (int cx = (middle.getX() - 14) >> 4; cx <= (middle.getX() + 14) >> 4; cx++)
            for (int cz = (middle.getZ() - 14) >> 4; cz <= (middle.getZ() + 14) >> 4; cz++) {
                chunks.add(new net.minecraft.world.level.ChunkPos(cx, cz));
                level.setChunkForced(cx, cz, true);
            }
        for (BlockPos pos : cube) level.setBlock(pos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        com.hooman.hypercrown.weapon.BlackHole.open(level, null, net.minecraft.world.phys.Vec3.atCenterOf(middle));
        // Terrain edits share a per-tick queue with every other terrain edit in the level (other tests' too, still
        // draining), so the hole gets its time and then as long as the queue needs: the whole cube must go.
        long opened = level.getGameTime();
        helper.succeedWhen(() -> {
            helper.assertTrue(level.getGameTime() - opened >= WeaponTuning.HOLE_TICKS, "the hole is still open");
            int left = 0;
            StringBuilder where = new StringBuilder();
            for (BlockPos pos : cube) {
                if (!level.getBlockState(pos).isAir()) {
                    left++;
                    if (left <= 40) where.append(' ').append(pos.subtract(middle).toShortString().replace(" ", ""));
                }
            }
            helper.assertTrue(left == 0, "the hole should have eaten all 1331 blocks of the cube, left " + left + ", at" + where);
            for (var item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(middle).inflate(32))) item.discard();
            for (var chunk : chunks) level.setChunkForced(chunk.x, chunk.z, false);
        });
    }

    /** Luck of the Sea makes the bigger stars likelier: at the same roll it can only ever improve the star (with full power). */
    @GameTest(template = "test_floor", batch = "full_power")
    public static void luckImprovesTheStar(GameTestHelper helper) {
        for (double roll = 0; roll < 1; roll += 0.01)
            for (int luck = 0; luck < 3; luck++)
                if (com.hooman.hypercrown.weapon.StarStrike.Tier.of(luck + 1, roll).ordinal() < com.hooman.hypercrown.weapon.StarStrike.Tier.of(luck, roll).ordinal())
                    helper.fail("the star got worse with luck at roll " + roll);
        helper.assertTrue(com.hooman.hypercrown.weapon.StarStrike.Tier.of(0, 0.9) == com.hooman.hypercrown.weapon.StarStrike.Tier.STAR, "without luck a high roll is a plain star");
        helper.assertTrue(com.hooman.hypercrown.weapon.StarStrike.Tier.of(3, 0.1) == com.hooman.hypercrown.weapon.StarStrike.Tier.SUPERNOVA, "luck III should make a low roll a supernova");
        helper.succeed();
    }

    /** On a bite the Starcaster lands a catch and calls no strike: no cooldown, and something comes up. */
    @GameTest(template = "test_floor")
    public static void starcasterFishesOnABite(GameTestHelper helper) {
        var level = helper.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "angler_test"));
        BlockPos at = helper.absolutePos(new BlockPos(1, 250, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        var rod = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(com.hooman.hypercrown.HypercrownMod.id("starcaster"));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(rod));
        var hook = new net.minecraft.world.entity.projectile.FishingHook(player, level, 0, 0);
        try {
            var nibble = net.minecraft.world.entity.projectile.FishingHook.class.getDeclaredField("nibble");
            nibble.setAccessible(true);
            nibble.setInt(hook, 20);
        } catch (ReflectiveOperationException e) {
            helper.fail("no nibble field: " + e);
        }
        player.fishing = hook;
        rod.use(level, player, net.minecraft.world.InteractionHand.MAIN_HAND);
        var box = new net.minecraft.world.phys.AABB(hook.position(), hook.position()).inflate(4);
        var caught = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box);
        boolean any = !caught.isEmpty();
        caught.forEach(net.minecraft.world.entity.Entity::discard);
        helper.assertTrue(any, "a bite should bring something up");
        helper.assertTrue(hook.isRemoved(), "the bobber should come back in");
        helper.assertFalse(player.getCooldowns().isOnCooldown(rod), "a catch should not call a strike");
        helper.succeed();
    }

    /** A creature out past the star's blast is still hurt and thrown by the shockwave. */
    // In a batch of its own: a blast from a test running beside this one would throw its pig too.
    @GameTest(template = "test_floor", timeoutTicks = 200, batch = "star_shockwave")
    public static void starShockwaveThrowsWhatItMisses(GameTestHelper helper) {
        var level = helper.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "star_test"));
        BlockPos middle = helper.absolutePos(new BlockPos(1, 240, 1));
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-16, -1, -3), middle.offset(16, -1, 3))) level.setBlock(pos, net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState(), 2);
        var pig = net.minecraft.world.entity.EntityType.PIG.create(level);
        pig.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(500);
        pig.setHealth(500);
        // It panics when hurt and could run back toward the blast, but with no speed of its own only the shove moves it.
        pig.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
        pig.moveTo(middle.getX() + 13.5, middle.getY(), middle.getZ() + 0.5, 0, 0);
        // It stands outside the test's own area, and in an unticked chunk it would not move however hard it was thrown:
        // its chunk and the next along the way it is thrown are kept ticking.
        net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos(pig.blockPosition());
        net.minecraft.world.level.ChunkPos beyond = new net.minecraft.world.level.ChunkPos(BlockPos.containing(pig.getX() + 12, pig.getY(), pig.getZ()));
        for (int cx = chunk.x; cx <= beyond.x; cx++) level.setChunkForced(cx, chunk.z, true);
        level.addFreshEntity(pig);
        double startX = pig.getX();
        com.hooman.hypercrown.weapon.StarStrike.call(level, player, net.minecraft.world.phys.Vec3.atBottomCenterOf(middle), null, com.hooman.hypercrown.weapon.StarStrike.Tier.STAR);
        helper.runAfterDelay(WeaponTuning.STAR_CHARGE_TICKS + 15, () -> {
            float health = pig.getHealth();
            double moved = pig.getX() - startX;
            pig.discard();
            for (int cx = chunk.x; cx <= beyond.x; cx++) level.setChunkForced(cx, chunk.z, false);
            for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-16, -1, -3), middle.offset(16, -1, 3))) level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            helper.assertTrue(health < 500, "the shockwave should hurt beyond the star's radius");
            helper.assertTrue(moved > 1, "the shockwave should throw it away from the impact, moved " + moved);
            helper.succeed();
        });
    }

    /** The lock warning beeps faster and higher the closer the missile is, and never slower than its slowest pulse. */
    @GameTest(template = "test_floor")
    public static void lockWarningQuickensAsMissileCloses(GameTestHelper helper) {
        int far = com.hooman.hypercrown.weapon.MissileWarning.interval(400), mid = com.hooman.hypercrown.weapon.MissileWarning.interval(60),
                near = com.hooman.hypercrown.weapon.MissileWarning.interval(5);
        if (far != com.hooman.hypercrown.weapon.WeaponTuning.WARNING_SLOWEST || !(far > mid && mid > near) || near != 2)
            helper.fail("beep gaps should shrink with range, got " + far + ", " + mid + ", " + near);
        if (!(com.hooman.hypercrown.weapon.MissileWarning.pitch(5) > com.hooman.hypercrown.weapon.MissileWarning.pitch(60)
                && com.hooman.hypercrown.weapon.MissileWarning.pitch(60) > com.hooman.hypercrown.weapon.MissileWarning.pitch(400)))
            helper.fail("pitch should rise as the missile closes");
        helper.succeed();
    }

    /** Held under the sight for long enough, a spot locks, and a slip of the aim to elsewhere does not lose it. */
    @GameTest(template = "test_floor")
    public static void horizonSeekerLocksOn(GameTestHelper helper) {
        var level = helper.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "seeker_test"));
        BlockPos wall = helper.absolutePos(new BlockPos(1, 260, 8));
        level.setBlock(wall, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        player.moveTo(wall.getX() + 0.5, wall.getY() + 0.5 - player.getEyeHeight(), wall.getZ() - 6.5, 0, 0);
        com.hooman.hypercrown.weapon.HorizonLock.begin(player);
        for (int i = 1; i < WeaponTuning.HORIZON_LOCK_TICKS; i++) com.hooman.hypercrown.weapon.HorizonLock.track(player);
        helper.assertTrue(com.hooman.hypercrown.weapon.HorizonLock.lock(player) == null, "locked too soon");
        com.hooman.hypercrown.weapon.HorizonLock.track(player);
        var lock = com.hooman.hypercrown.weapon.HorizonLock.lock(player);
        helper.assertTrue(lock != null && lock.entity() == null && lock.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(wall)) < 1, "did not lock onto the block");
        player.setYRot(180);
        for (int i = 0; i < 10; i++) com.hooman.hypercrown.weapon.HorizonLock.track(player);
        helper.assertTrue(com.hooman.hypercrown.weapon.HorizonLock.lock(player) != null, "looking away should not lose the lock");
        com.hooman.hypercrown.weapon.HorizonLock.end(player);
        level.setBlock(wall, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        helper.succeed();
    }

    /** A rocket strapped to someone burns out the moment they are inside a black hole. */
    @GameTest(template = "test_floor")
    public static void blackHoleBurnsOutRockets(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 280, 1));
        var pig = net.minecraft.world.entity.EntityType.PIG.create(level);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        level.addFreshEntity(pig);
        var rocket = new net.minecraft.world.entity.projectile.FireworkRocketEntity(level, new ItemStack(Items.FIREWORK_ROCKET), pig);
        level.addFreshEntity(rocket);
        com.hooman.hypercrown.weapon.BlackHole.open(level, null, net.minecraft.world.phys.Vec3.atCenterOf(at).add(3, 0, 0));
        helper.runAfterDelay(5, () -> {
            boolean burnedOut = rocket.isRemoved();
            pig.discard();
            rocket.discard();
            helper.assertTrue(burnedOut, "the rocket should have burned out inside the black hole");
            helper.succeed();
        });
    }

    /** A creature near the middle of the sight is locked quickly, and kept while it drifts across the sight. */
    @GameTest(template = "test_floor")
    public static void horizonSeekerFollowsACreature(GameTestHelper helper) {
        var level = helper.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "seeker_creature"));
        BlockPos at = helper.absolutePos(new BlockPos(1, 270, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        var target = net.minecraft.world.entity.EntityType.PIG.create(level);
        target.setNoAi(true);
        target.setNoGravity(true);
        target.moveTo(at.getX() + 0.5 + 1.0, at.getY() + 1, at.getZ() + 0.5 + 14, 0, 0);
        level.addFreshEntity(target);
        com.hooman.hypercrown.weapon.HorizonLock.begin(player);
        for (int i = 0; i < WeaponTuning.HORIZON_ENTITY_LOCK_TICKS + 2; i++) {
            target.moveTo(target.getX() - 0.05, target.getY(), target.getZ(), 0, 0);
            com.hooman.hypercrown.weapon.HorizonLock.track(player);
        }
        var lock = com.hooman.hypercrown.weapon.HorizonLock.lock(player);
        com.hooman.hypercrown.weapon.HorizonLock.end(player);
        target.discard();
        helper.assertTrue(lock != null && lock.entity() == target, "the seeker should have locked onto the pig");
        helper.succeed();
    }

    /** A locked missile turns to its target at its turn rate, and goes off on arriving. */
    @GameTest(template = "test_floor")
    public static void lockedMissileHuntsItsTarget(GameTestHelper helper) {
        var level = helper.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "missile_test"));
        BlockPos start = helper.absolutePos(new BlockPos(1, 230, 1));
        player.moveTo(start.getX(), start.getY(), start.getZ(), 0, 0);
        var missile = new com.hooman.hypercrown.entity.SingularityMissile(level, player);
        missile.setDeltaMovement(new net.minecraft.world.phys.Vec3(0, 0, WeaponTuning.ROCKET_LAUNCH_SPEED));
        var target = missile.position().add(20, 0, 0);
        missile.lockOn(new com.hooman.hypercrown.weapon.HorizonLock.Target(null, target));
        var ahead = new net.minecraft.world.phys.Vec3(0, 0, 1);
        var turned = com.hooman.hypercrown.entity.SingularityMissile.steer(ahead, new net.minecraft.world.phys.Vec3(1, 0, 0), Math.toRadians(10));
        helper.assertTrue(Math.abs(turned.dot(ahead) - Math.cos(Math.toRadians(10))) < 1e-6, "steering should turn by exactly the limit");
        // Ticked by hand: on its way it can leave the few chunks a test keeps loaded, where the world would stop ticking it.
        for (int i = 0; i < 40 && !missile.isRemoved(); i++) missile.tick();
        helper.assertTrue(missile.isRemoved(), "the missile should have reached its target and gone off");
        helper.succeed();
    }

    /** Gem profiles saved in the old particle-layer format carried a gold tint, which must not repaint the gem's effects. */
    @GameTest(template = "test_floor")
    public static void oldGemProfilesKeepTheirOwnColor(GameTestHelper helper) {
        var workspace = com.hooman.hypercrown.dev.DeveloperWorkspace.defaults();
        var legacy = workspace.visualEffects.stream().filter(v -> v.id.equals("gem_frost_topaz")).findFirst().orElseThrow();
        var wanted = new double[]{legacy.red, legacy.green, legacy.blue};
        legacy.red = 1; legacy.green = 0.75; legacy.blue = 0.2;
        legacy.layers.add(new com.hooman.hypercrown.dev.DeveloperWorkspace.VisualLayer());
        var parsed = com.hooman.hypercrown.dev.DeveloperWorkspace.parse(com.hooman.hypercrown.dev.DeveloperWorkspace.GSON.toJson(workspace));
        var migrated = parsed.visualEffects.stream().filter(v -> v.id.equals("gem_frost_topaz")).findFirst().orElseThrow();
        helper.assertTrue(migrated.layers.isEmpty(), "the old layers should be dropped");
        helper.assertTrue(migrated.red == wanted[0] && migrated.green == wanted[1] && migrated.blue == wanted[2], "the gem should have its own color back");
        helper.succeed();
    }

    /** A world forges each weapon once; the record survives a save, and releasing it gives the weapon back. */
    @GameTest(template = "test_floor")
    public static void eachForgedWeaponIsMadeOnce(GameTestHelper helper) {
        UUID first = UUID.randomUUID();
        var registry = new com.hooman.hypercrown.forge.ForgedWeaponRegistry();
        for (CrownWeaponKind kind : CrownWeaponKind.values()) {
            helper.assertTrue(registry.claim(kind, first, "Maker"), kind + " could not be forged the first time");
            helper.assertFalse(registry.claim(kind, UUID.randomUUID(), "Rival"), kind + " could be forged a second time");
        }
        var saved = registry.save(new net.minecraft.nbt.CompoundTag(), helper.getLevel().registryAccess());
        var loaded = com.hooman.hypercrown.forge.ForgedWeaponRegistry.load(saved, helper.getLevel().registryAccess());
        for (CrownWeaponKind kind : CrownWeaponKind.values())
            helper.assertTrue(loaded.forger(kind) != null && loaded.forger(kind).forger().equals(first) && loaded.forger(kind).name().equals("Maker"), kind + " was not remembered");
        helper.assertTrue(loaded.release(CrownWeaponKind.FROSTMAW) && loaded.claim(CrownWeaponKind.FROSTMAW, UUID.randomUUID(), "Next"), "a released weapon should be forgeable again");
        helper.assertFalse(loaded.release(CrownWeaponKind.FROSTMAW) && loaded.release(CrownWeaponKind.FROSTMAW), "released twice");
        helper.succeed();
    }

    /** Every weapon damage type is registered, worded, and takes the tags that keep armor and knockback as they were. */
    @GameTest(template = "test_floor")
    public static void weaponDeathsAreWorded(GameTestHelper helper) throws java.io.IOException {
        var level = helper.getLevel();
        var types = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE);
        String lang;
        try (var in = HypercrownGameTests.class.getResourceAsStream("/assets/hypercrown/lang/en_us.json")) {
            lang = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        for (var key : com.hooman.hypercrown.weapon.WeaponDamage.ALL) {
            var type = types.getHolder(key);
            helper.assertTrue(type.isPresent(), key.location() + " is not a damage type");
            String message = "death.attack." + type.get().value().msgId();
            helper.assertTrue(lang.contains("\"" + message + "\"") && lang.contains("\"" + message + ".item\""), message + " has no words");
            if (!key.equals(com.hooman.hypercrown.weapon.WeaponDamage.FROSTMAW_THROW))
                helper.assertTrue(type.get().is(net.minecraft.tags.DamageTypeTags.NO_KNOCKBACK), key.location() + " should not knock back");
        }
        helper.assertTrue(types.getHolderOrThrow(com.hooman.hypercrown.weapon.WeaponDamage.HELIOSCOPE).is(net.minecraft.tags.DamageTypeTags.IS_FIRE), "the Helioscope burns");
        helper.assertTrue(types.getHolderOrThrow(com.hooman.hypercrown.weapon.WeaponDamage.FROSTMAW).is(net.minecraft.tags.DamageTypeTags.IS_FREEZING), "the Frostmaw freezes");
        helper.assertTrue(types.getHolderOrThrow(com.hooman.hypercrown.weapon.WeaponDamage.DIAMONDBACK).is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR), "the railgun goes through armor");
        helper.succeed();
    }

    /** Every weapon has its advancement, and the arsenal wants all ten. */
    @GameTest(template = "test_floor")
    public static void weaponAdvancementsExist(GameTestHelper helper) {
        var advancements = helper.getLevel().getServer().getAdvancements();
        for (String path : new String[]{"forge_weapon", "fire_and_forget"})
            helper.assertTrue(advancements.get(com.hooman.hypercrown.HypercrownMod.id(path)) != null, path + " is missing");
        var armory = advancements.get(com.hooman.hypercrown.HypercrownMod.id("armory"));
        helper.assertTrue(armory != null, "armory is missing");
        for (CrownWeaponKind kind : CrownWeaponKind.values()) {
            helper.assertTrue(advancements.get(com.hooman.hypercrown.HypercrownMod.id("weapon_" + kind.id())) != null, kind + " has no advancement");
            helper.assertTrue(armory.value().criteria().containsKey(kind.id()), "the arsenal does not ask for " + kind);
        }
        helper.succeed();
    }

    /** A plain socket keeps its own power; only an enhanced one counts as enhanced. */
    @GameTest(template = "test_floor")
    public static void enhancedSocketIsDetected(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "socket_test"));
        ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
        sword.set(ModRegistries.SOCKETED_CATASTROPHE_GEM.get(), CatastropheGem.SHADOW_AMETHYST.id());
        player.setItemSlot(EquipmentSlot.MAINHAND, sword);
        helper.assertFalse(GemSocketEvents.hasEnhancedSocket(player, CatastropheGem.SHADOW_AMETHYST), "plain socket counted as enhanced");
        sword.set(ModRegistries.SOCKETED_GEM_ENHANCED.get(), true);
        helper.assertTrue(GemSocketEvents.hasEnhancedSocket(player, CatastropheGem.SHADOW_AMETHYST), "enhanced socket not detected");
        helper.assertFalse(GemSocketEvents.hasEnhancedSocket(player, CatastropheGem.WIND_SAPPHIRE), "wrong gem detected");
        player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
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

    /** The world's crown is always worn, hangs briefly for a holder who logs out, falls at once for one fleeing a fight, and goes to a killer. */
    @GameTest(template = "test_floor", batch = "crown_contest")
    public static void crownContestRules(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ServerPlayer holder = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "contest_holder"));
        ServerPlayer rival = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "contest_rival"));
        holder.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 1.5)));
        CrownWorldData world = CrownWorldData.get(level.getServer());
        world.reset();
        try {
            UUID crownId = UUID.randomUUID();
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            crown.set(ModRegistries.OWNER.get(), new CrownOwner(holder.getUUID(), "contest_holder"));
            crown.set(ModRegistries.CROWN_ID.get(), crownId);
            world.recordUncountedForge(holder.getUUID(), crownId);

            // Carried in the inventory, it goes on the head, and the helmet that was there takes its place.
            ItemStack helmet = new ItemStack(net.minecraft.world.item.Items.IRON_HELMET);
            holder.setItemSlot(EquipmentSlot.HEAD, helmet);
            holder.getInventory().items.set(5, crown);
            com.hooman.hypercrown.event.CrownContest.enforceWorn(holder, crown);
            helper.assertTrue(holder.getItemBySlot(EquipmentSlot.HEAD) == crown, "crown was not moved onto the head");
            helper.assertTrue(holder.getInventory().items.get(5) == helmet, "helmet did not take the crown's slot");

            // Logging out calmly: it hangs, and coming back in time puts it back on.
            var hanging = com.hooman.hypercrown.event.CrownContest.leave(holder, crown, false);
            helper.assertTrue(holder.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "crown stayed on a player who left");
            helper.assertTrue(hanging.isNoGravity() && hanging.getItem().has(ModRegistries.HANG_UNTIL.get()), "crown did not hang");
            helper.assertTrue(holder.getUUID().equals(world.hangingFor()), "hanging crown not recorded");
            helper.assertTrue(com.hooman.hypercrown.event.CrownContest.reclaimHanging(holder), "returning holder did not get the crown back");
            ItemStack back = holder.getItemBySlot(EquipmentSlot.HEAD);
            helper.assertTrue(com.hooman.hypercrown.event.CrownContest.isWorldCrown(level.getServer(), back), "reclaimed crown is not the world's crown");
            helper.assertFalse(back.has(ModRegistries.HANG_UNTIL.get()), "reclaimed crown still marked as hanging");
            helper.assertTrue(hanging.isRemoved(), "hanging crown was left behind as well");

            // Logging out in a fight: it falls straight away, with no grace.
            var fallen = com.hooman.hypercrown.event.CrownContest.leave(holder, back, true);
            helper.assertFalse(fallen.isNoGravity() || fallen.getItem().has(ModRegistries.HANG_UNTIL.get()), "combat-logged crown hung");
            helper.assertTrue(world.hangingFor() == null, "combat-logged crown recorded as hanging");
            helper.assertFalse(com.hooman.hypercrown.event.CrownContest.reclaimHanging(holder), "combat logger got the crown back");
            ItemStack dropped = fallen.getItem().copy();
            fallen.discard();

            // Killed by another player: it goes straight onto the killer's head, and they own it.
            holder.setItemSlot(EquipmentSlot.HEAD, dropped);
            com.hooman.hypercrown.event.CrownContest.giveToKiller(holder, rival, dropped);
            helper.assertTrue(rival.getItemBySlot(EquipmentSlot.HEAD) == dropped, "killer is not wearing the crown");
            helper.assertTrue(rival.getUUID().equals(world.currentOwner()), "killer is not the recorded owner");
            helper.assertTrue(rival.getUUID().equals(dropped.get(ModRegistries.OWNER.get()).id()), "crown not bound to the killer");
        } finally {
            holder.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            rival.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            holder.getInventory().clearContent();
            world.reset();
        }
        helper.succeed();
    }

    /** A mob made to hold the Dragon Egg lets go of it, and the dropped egg cannot be destroyed. */
    @GameTest(template = "test_floor", batch = "crown_contest")
    public static void dragonEggCannotBeKeptByMobs(GameTestHelper helper) {
        var zombie = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.DRAGON_EGG));
        helper.succeedWhen(() -> {
            helper.assertTrue(zombie.getMainHandItem().isEmpty(), "zombie kept the egg");
            var eggs = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, zombie.getBoundingBox().inflate(3),
                    e -> e.getItem().is(net.minecraft.world.item.Items.DRAGON_EGG));
            helper.assertFalse(eggs.isEmpty(), "egg was not dropped");
            helper.assertTrue(eggs.get(0).isInvulnerable(), "dropped egg can be destroyed");
            eggs.forEach(net.minecraft.world.entity.Entity::discard);
        });
    }

    /** Hold time needs other players online, starts over when the crown changes hands, and wins when it is reached. */
    @GameTest(template = "test_floor", batch = "crown_contest")
    public static void holdTimeWinsTheCrown(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ServerPlayer holder = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "hold_holder"));
        ServerPlayer rival = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "hold_rival"));
        CrownWorldData world = CrownWorldData.get(level.getServer());
        world.reset();
        try {
            UUID crownId = UUID.randomUUID();
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            crown.set(ModRegistries.OWNER.get(), new CrownOwner(holder.getUUID(), "hold_holder"));
            crown.set(ModRegistries.CROWN_ID.get(), crownId);
            world.recordUncountedForge(holder.getUUID(), crownId);
            int needed = com.hooman.hypercrown.config.HypercrownConfig.MIN_OTHER_PLAYERS.get();
            long target = com.hooman.hypercrown.event.CrownHold.target();

            if (needed > 0) {
                helper.assertFalse(com.hooman.hypercrown.event.CrownHold.advance(holder, needed - 1, 1200), "time counted with too few players online");
                helper.assertTrue(world.holdTicks() == 0, "time was added with too few players online");
            }
            helper.assertTrue(com.hooman.hypercrown.event.CrownHold.advance(holder, needed, 1200), "time did not count");
            helper.assertTrue(world.holdTicks() == 1200, "wrong hold time: " + world.holdTicks());

            com.hooman.hypercrown.event.CrownContest.claim(rival, crown);
            helper.assertTrue(world.holdTicks() == 0, "hold time survived the crown changing hands");
            com.hooman.hypercrown.event.CrownContest.claim(rival, crown);
            com.hooman.hypercrown.event.CrownHold.advance(rival, needed, 600);
            com.hooman.hypercrown.event.CrownContest.claim(rival, crown);
            helper.assertTrue(world.holdTicks() == 600, "reclaiming your own crown cost the time held");

            com.hooman.hypercrown.event.CrownHold.advance(rival, needed, target);
            helper.assertTrue(rival.getUUID().equals(world.winnerId()), "holding to the end did not win");
            helper.assertFalse(com.hooman.hypercrown.event.CrownHold.advance(rival, needed, 20), "time kept counting after the win");
        } finally {
            world.reset();
        }
        helper.succeed();
    }

    /** Positions are given by the middle of a grid cell, and the grid narrows from the start size to the end size. */
    @GameTest(template = "test_floor")
    public static void revealIsRough(GameTestHelper helper) {
        helper.assertTrue(com.hooman.hypercrown.event.CrownHold.rough(10, 32) == 16, "rough position of 10");
        helper.assertTrue(com.hooman.hypercrown.event.CrownHold.rough(-1, 32) == -16, "rough position of -1");
        helper.assertTrue(com.hooman.hypercrown.event.CrownHold.rough(-33, 32) == -48, "rough position of -33");
        int start = com.hooman.hypercrown.config.HypercrownConfig.REVEAL_START_BLOCKS.get(), end = com.hooman.hypercrown.config.HypercrownConfig.REVEAL_END_BLOCKS.get();
        helper.assertTrue(com.hooman.hypercrown.event.CrownHold.revealGrid(0) == start, "reveal does not start rough");
        helper.assertTrue(com.hooman.hypercrown.event.CrownHold.revealGrid(1) == end, "reveal does not end precise");
        helper.assertTrue(com.hooman.hypercrown.event.CrownHold.duration(1200 * 125) .equals("2h 05m"), "duration format");
        helper.succeed();
    }

    /** A placed egg that teleports is followed to where it landed, and forgotten once it is gone. */
    @GameTest(template = "test_floor", batch = "crown_contest")
    public static void placedEggIsFollowed(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        CrownWorldData world = CrownWorldData.get(level.getServer());
        BlockPos first = helper.absolutePos(new BlockPos(1, 2, 1)), second = helper.absolutePos(new BlockPos(3, 2, 2));
        try {
            level.setBlock(first, net.minecraft.world.level.block.Blocks.DRAGON_EGG.defaultBlockState(), 3);
            world.setEgg(CrownWorldData.EggState.PLACED, level.dimension().location().toString(), first.asLong(), null);
            level.setBlock(first, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(second, net.minecraft.world.level.block.Blocks.DRAGON_EGG.defaultBlockState(), 3);
            com.hooman.hypercrown.event.DragonEggTracker.update(level.getServer());
            helper.assertTrue(world.eggState() == CrownWorldData.EggState.PLACED && world.eggPos() == second.asLong(), "teleported egg was not followed");
            level.setBlock(second, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            com.hooman.hypercrown.event.DragonEggTracker.update(level.getServer());
            helper.assertTrue(world.eggState() != CrownWorldData.EggState.PLACED || world.eggPos() != second.asLong(), "a missing egg is still shown as placed");
        } finally {
            level.setBlock(second, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            world.clearEgg();
        }
        helper.succeed();
    }

    /** A falling egg is followed until it lands, and one that falls out of the world is caught as a dropped egg floating above the void. */
    @GameTest(template = "test_floor", batch = "crown_contest")
    public static void fallingEggIsCaughtAboveTheVoid(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        CrownWorldData world = CrownWorldData.get(level.getServer());
        BlockPos at = helper.absolutePos(new BlockPos(2, 3, 2));
        java.util.List<net.minecraft.world.entity.Entity> made = new java.util.ArrayList<>();
        try {
            // Falling and landing: the record follows it, then sees it placed where it landed.
            level.setBlock(at, net.minecraft.world.level.block.Blocks.DRAGON_EGG.defaultBlockState(), 2);
            var falling = net.minecraft.world.entity.item.FallingBlockEntity.fall(level, at, net.minecraft.world.level.block.Blocks.DRAGON_EGG.defaultBlockState());
            made.add(falling);
            com.hooman.hypercrown.event.DragonEggTracker.onFallingTick(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(falling));
            helper.assertTrue(world.eggState() == CrownWorldData.EggState.DROPPED && world.eggPos() == falling.blockPosition().asLong(), "a falling egg is not followed");
            level.setBlock(at, net.minecraft.world.level.block.Blocks.DRAGON_EGG.defaultBlockState(), 2);
            com.hooman.hypercrown.event.DragonEggTracker.update(level.getServer());
            helper.assertTrue(world.eggState() == CrownWorldData.EggState.PLACED && world.eggPos() == at.asLong(), "a landed egg is not seen as placed");
            level.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);

            // Out of the world: caught just above the floor as a dropped egg that floats and can't be destroyed.
            int minY = level.getMinBuildHeight();
            falling.setPos(at.getX() + 0.5, minY - 3, at.getZ() + 0.5);
            com.hooman.hypercrown.event.DragonEggTracker.onFallingTick(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(falling));
            helper.assertTrue(falling.isRemoved(), "the falling egg was left to fall out of the world");
            var caught = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(at.getX() - 1, minY - 1, at.getZ() - 1, at.getX() + 2, minY + 3, at.getZ() + 2),
                    e -> e.getItem().is(net.minecraft.world.item.Items.DRAGON_EGG));
            made.addAll(caught);
            helper.assertTrue(caught.size() == 1, "the egg was not caught above the void: " + caught.size());
            var item = caught.get(0);
            helper.assertTrue(item.getY() >= minY + 1 && item.isNoGravity() && item.isInvulnerable(), "the caught egg does not float safely");
            helper.assertTrue(world.eggState() == CrownWorldData.EggState.DROPPED, "the caught egg is not recorded as dropped");
        } finally {
            made.forEach(net.minecraft.world.entity.Entity::discard);
            level.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            world.clearEgg();
        }
        helper.succeed();
    }

    /** The holder sets the crown on a pedestal, time counts slower there, a rival takes it, a logout sends it home, and breaking it drops it. */
    @GameTest(template = "test_floor", batch = "crown_contest", timeoutTicks = 100)
    public static void pedestalHoldsTheCrown(GameTestHelper helper) {
        // The pedestal needs open sky. Test spots are reused from batch to batch, and other tests build floors high up
        // that stay: clear the sky over this one, and wait for the light to follow.
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-1, 3, -1), new BlockPos(at.getX() + 1, level.getMaxBuildHeight() - 1, at.getZ() + 1)))
            if (!level.getBlockState(pos).isAir()) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(com.hooman.hypercrown.block.CrownPedestalBlock.openSky(level, at), "the test pedestal never got open sky"))
                .thenExecute(() -> pedestalHoldsTheCrownNow(helper));
    }

    private static void pedestalHoldsTheCrownNow(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ServerPlayer holder = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "pedestal_holder"));
        ServerPlayer rival = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "pedestal_rival"));
        CrownWorldData world = CrownWorldData.get(level.getServer());
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        world.reset();
        try {
            level.setBlock(pos, ModRegistries.CROWN_PEDESTAL_BLOCK.get().defaultBlockState(), 3);
            var pedestal = (com.hooman.hypercrown.block.CrownPedestalBlockEntity) level.getBlockEntity(pos);
            helper.assertTrue(pedestal != null, "pedestal has no block entity");
            helper.assertTrue(com.hooman.hypercrown.block.CrownPedestalBlock.openSky(level, pos), "test pedestal is not under open sky");
            UUID crownId = UUID.randomUUID();
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            crown.set(ModRegistries.OWNER.get(), new CrownOwner(holder.getUUID(), "pedestal_holder"));
            crown.set(ModRegistries.CROWN_ID.get(), crownId);
            world.recordUncountedForge(holder.getUUID(), crownId);
            holder.setItemSlot(EquipmentSlot.HEAD, crown);

            com.hooman.hypercrown.block.CrownPedestalBlock.use(holder, pedestal);
            helper.assertTrue(pedestal.crown() == crown && holder.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "crown was not set on the pedestal");
            helper.assertTrue(com.hooman.hypercrown.block.CrownPedestalBlock.spot(level, pos).equals(world.crownPedestal()), "pedestal not recorded");
            helper.assertTrue(com.hooman.hypercrown.event.CrownHold.pedestal(level.getServer()) == pedestal, "pedestal not found by the hold timer");

            int needed = com.hooman.hypercrown.config.HypercrownConfig.MIN_OTHER_PLAYERS.get();
            long rate = Math.round(20 * com.hooman.hypercrown.config.HypercrownConfig.PEDESTAL_HOLD_RATE.get());
            com.hooman.hypercrown.event.CrownHold.tickPedestal(level.getServer(), pedestal, needed);
            helper.assertTrue(world.holdTicks() == rate, "pedestal time counted " + world.holdTicks() + ", not " + rate);

            com.hooman.hypercrown.block.CrownPedestalBlock.use(rival, pedestal);
            helper.assertTrue(rival.getItemBySlot(EquipmentSlot.HEAD) == crown && !pedestal.holds(), "rival did not take the crown");
            helper.assertTrue(rival.getUUID().equals(world.currentOwner()) && world.holdTicks() == 0, "taking the crown did not change owner and reset time");
            helper.assertTrue(world.crownPedestal() == null, "empty pedestal still recorded as holding the crown");

            world.setPedestal(rival.getUUID(), com.hooman.hypercrown.block.CrownPedestalBlock.spot(level, pos));
            helper.assertTrue(com.hooman.hypercrown.block.CrownPedestalBlock.sendHome(rival, crown), "crown was not sent home");
            helper.assertTrue(pedestal.crown() == crown && rival.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "sent-home crown is not on the pedestal");

            level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            var dropped = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(2),
                    e -> e.getItem().is(ModRegistries.HYPERCROWN.get()));
            helper.assertTrue(dropped.size() == 1, "breaking the pedestal did not drop the crown");
            helper.assertTrue(world.crownPedestal() == null && world.pedestalOf(rival.getUUID()) == null, "broken pedestal still recorded");
            dropped.forEach(net.minecraft.world.entity.Entity::discard);
        } finally {
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            holder.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            rival.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            world.reset();
        }
        helper.succeed();
    }

    /** The ward drains faster with more attackers, no hit drains more than its share, nothing kills through it, and breaking it exposes the wearer. */
    @GameTest(template = "test_floor", batch = "crown_contest")
    public static void crownWardBreaksUnderTeamwork(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ServerPlayer wearer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ward_wearer"));
        ServerPlayer first = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ward_first"));
        ServerPlayer second = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ward_second"));
        CrownWorldData world = CrownWorldData.get(level.getServer());
        world.reset();
        try {
            UUID crownId = UUID.randomUUID();
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            crown.set(ModRegistries.OWNER.get(), new CrownOwner(wearer.getUUID(), "ward_wearer"));
            crown.set(ModRegistries.CROWN_ID.get(), crownId);
            // The defenses the ward is about come from these gems.
            com.hooman.hypercrown.crown.CrownGems.add(crown, CatastropheGem.TECTONIC_JADE, false);
            com.hooman.hypercrown.crown.CrownGems.add(crown, CatastropheGem.TIME_QUARTZ, false);
            world.recordUncountedForge(wearer.getUUID(), crownId);
            wearer.setItemSlot(EquipmentSlot.HEAD, crown);
            wearer.setHealth(20);
            com.hooman.hypercrown.event.CrownWard.reset(wearer);
            helper.assertTrue(CrownHelper.has(wearer, com.hooman.hypercrown.ability.Ability.INVINCIBILITY_FRAMES)
                    && CrownHelper.has(wearer, com.hooman.hypercrown.ability.Ability.KNOCKBACK_IMMUNITY), "the crown's gems gave no defenses");
            helper.assertTrue(com.hooman.hypercrown.event.CrownWard.applies(wearer), "ward does not apply to the Hypercrown");

            double solo = com.hooman.hypercrown.config.HypercrownConfig.WARD_SOLO_FACTOR.get();
            double step = com.hooman.hypercrown.config.HypercrownConfig.WARD_FACTOR_PER_PLAYER.get();
            double max = com.hooman.hypercrown.config.HypercrownConfig.WARD_POINTS.get();
            double share = com.hooman.hypercrown.config.HypercrownConfig.WARD_MAX_HIT_SHARE.get();
            var byFirst = level.damageSources().playerAttack(first);
            var bySecond = level.damageSources().playerAttack(second);

            // Nothing kills through a ward that holds.
            helper.assertTrue(com.hooman.hypercrown.event.CrownWard.cap(wearer, 1000) == 19, "a lethal hit was not stopped by the ward");

            double drained = com.hooman.hypercrown.event.CrownWard.drain(wearer, byFirst, 10);
            helper.assertTrue(Math.abs(drained - 10 * solo) < 1e-6, "a lone attacker drained " + drained);
            drained = com.hooman.hypercrown.event.CrownWard.drain(wearer, bySecond, 10);
            helper.assertTrue(Math.abs(drained - 10 * (solo + step)) < 1e-6, "a second attacker drained " + drained);
            drained = com.hooman.hypercrown.event.CrownWard.drain(wearer, byFirst, 10_000);
            helper.assertTrue(Math.abs(drained - max * share) < 1e-6, "one huge hit drained " + drained);
            helper.assertFalse(com.hooman.hypercrown.event.CrownWard.exposed(wearer), "the ward broke early");

            for (int i = 0; i < 20 && !com.hooman.hypercrown.event.CrownWard.exposed(wearer); i++)
                com.hooman.hypercrown.event.CrownWard.drain(wearer, i % 2 == 0 ? byFirst : bySecond, 10_000);
            helper.assertTrue(com.hooman.hypercrown.event.CrownWard.exposed(wearer), "the ward never broke");
            helper.assertFalse(CrownHelper.has(wearer, com.hooman.hypercrown.ability.Ability.INVINCIBILITY_FRAMES), "invulnerability frames survived the break");
            helper.assertFalse(CrownHelper.has(wearer, com.hooman.hypercrown.ability.Ability.KNOCKBACK_IMMUNITY), "knockback immunity survived the break");
            helper.assertTrue(CrownHelper.has(wearer, com.hooman.hypercrown.ability.Ability.DAMAGE_REDUCTION), "damage reduction should stay, weakened");

            // The breaking hit is still capped; after it, hits land in full.
            helper.assertTrue(com.hooman.hypercrown.event.CrownWard.cap(wearer, 1000) == 19, "the breaking hit was not capped");
            CrownHelper.data(wearer).wardBrokeAt -= 1;
            helper.assertTrue(com.hooman.hypercrown.event.CrownWard.cap(wearer, 1000) == 1000, "an exposed wearer is still protected");
        } finally {
            com.hooman.hypercrown.event.CrownWard.reset(wearer);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            world.reset();
        }
        helper.succeed();
    }

    /** Winning ascends the winner; ending the season shatters the crown, records the champion, and sets a new egg. */
    @GameTest(template = "test_floor", batch = "crown_contest", timeoutTicks = 400)
    public static void seasonEndsWithAscension(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ServerPlayer winner = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "season_winner"));
        CrownWorldData world = CrownWorldData.get(level.getServer());
        world.reset();
        int season = world.season();
        net.minecraft.core.BlockPos egg = null;
        var end = level.getServer().getLevel(net.minecraft.world.level.Level.END);
        try {
            UUID crownId = UUID.randomUUID();
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            crown.set(ModRegistries.OWNER.get(), new CrownOwner(winner.getUUID(), "season_winner"));
            crown.set(ModRegistries.CROWN_ID.get(), crownId);
            world.recordUncountedForge(winner.getUUID(), crownId);
            winner.setItemSlot(EquipmentSlot.HEAD, crown);

            int needed = com.hooman.hypercrown.config.HypercrownConfig.MIN_OTHER_PLAYERS.get();
            com.hooman.hypercrown.event.CrownHold.advance(winner, needed, com.hooman.hypercrown.event.CrownHold.target());
            helper.assertTrue(winner.getUUID().equals(world.winnerId()), "no winner");
            if (com.hooman.hypercrown.config.HypercrownConfig.ASCENSION_HOURS.get() > 0) {
                helper.assertTrue(com.hooman.hypercrown.event.CrownSeasons.ascended(winner), "winner did not ascend");
                helper.assertFalse(com.hooman.hypercrown.event.CrownWard.applies(winner), "the ward still applies to the ascended");
                double scale = com.hooman.hypercrown.config.HypercrownConfig.ASCENSION_COOLDOWN_SCALE.get();
                helper.assertTrue(com.hooman.hypercrown.event.CrownSeasons.cooldown(winner, 100) == (int) Math.round(100 * scale), "cooldowns not shortened");
                com.hooman.hypercrown.event.CrownSeasons.endSeason(level.getServer());
            }
            winner.refreshDisplayName();
            helper.assertTrue(winner.getDisplayName().getString().startsWith("\u2654"), "champion has no crown before their name: " + winner.getDisplayName().getString());

            helper.assertTrue(world.season() == season + 1, "season did not advance");
            helper.assertTrue(world.crownId() == null && world.winnerId() == null && world.crownsForged() == 0, "the old crown is still on record");
            helper.assertTrue(world.isRetired(crownId), "the old crown was not retired");
            helper.assertTrue(world.isChampion(winner.getUUID()), "the winner is not a champion");
            com.hooman.hypercrown.event.CrownSeasons.shatterHeld(winner);
            helper.assertTrue(winner.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "the retired crown did not shatter");

            if (com.hooman.hypercrown.config.HypercrownConfig.NEW_EGG_EACH_SEASON.get() && end != null) {
                helper.assertTrue(world.eggState() == CrownWorldData.EggState.PLACED, "no new egg was set");
                egg = net.minecraft.core.BlockPos.of(world.eggPos());
                helper.assertTrue(end.getBlockState(egg).is(net.minecraft.world.level.block.Blocks.DRAGON_EGG), "the new egg is not in the End");
            }
            helper.assertTrue(com.hooman.hypercrown.event.CrownSeasons.trophy(season).has(net.minecraft.core.component.DataComponents.LORE), "trophy has no inscription");
        } finally {
            if (egg != null && end != null) end.setBlockAndUpdate(egg, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            winner.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            world.clearEgg();
            world.reset();
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ queued terrain edits

    private static net.minecraft.world.level.block.state.BlockState stone() { return net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(); }

    /** A queued edit is dropped if the block was replaced, or changed state on its own, before the edit was applied. */
    @GameTest(template = "test_floor", batch = "terrain_safety")
    public static void staleTerrainEditsAreSkipped(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos replaced = helper.absolutePos(new BlockPos(1, 2, 1)), reshaped = helper.absolutePos(new BlockPos(3, 2, 3)), untouched = helper.absolutePos(new BlockPos(1, 2, 3));
        var previousMode = HypercrownConfig.TERRAIN_DAMAGE_MODE.get();
        boolean previousSpawn = HypercrownConfig.ALLOW_GEMS_IN_SPAWN.get();
        try {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(HypercrownConfig.TerrainDamageMode.FULL);
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(true);
            GemTerrain.clear();
            var fence = net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState();
            level.setBlock(replaced, stone(), 3);
            level.setBlock(reshaped, fence, 3);
            level.setBlock(untouched, stone(), 3);
            GemTerrain.Session terrain = GemTerrain.begin(level, null);
            helper.assertTrue(terrain.remove(replaced, 50, false) && terrain.remove(reshaped, 50, false) && terrain.remove(untouched, 50, false), "edits were not queued");

            // Before the queue runs: a player swaps one block for another, and another block changes state where it stands.
            var cobble = net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState();
            level.setBlock(replaced, cobble, 3);
            var turned = fence.setValue(net.minecraft.world.level.block.FenceBlock.NORTH, true);
            level.setBlock(reshaped, turned, 2 | 16);
            GemTerrain.tick(level);

            helper.assertTrue(level.getBlockState(replaced) == cobble, "an edit overwrote a block placed after it was queued");
            helper.assertTrue(level.getBlockState(reshaped) == turned, "an edit removed a block whose state had changed since it was queued");
            helper.assertTrue(level.getBlockState(untouched).isAir(), "an edit whose block had not changed was not applied");
            helper.assertTrue(GemTerrain.queued(level) == 0, "skipped edits were left in the queue");
        } finally {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(previousMode);
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(previousSpawn);
            for (BlockPos pos : new BlockPos[]{replaced, reshaped, untouched}) level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            GemTerrain.clear();
        }
        helper.succeed();
    }

    /** A block reshaped by the queue's own neighbouring edit (a fence losing the block it was joined to) is still removed. */
    @GameTest(template = "test_floor", batch = "terrain_safety")
    public static void terrainEditsFollowTheirOwnKnockOnChanges(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos block = helper.absolutePos(new BlockPos(2, 2, 2)), post = block.east();
        var previousMode = HypercrownConfig.TERRAIN_DAMAGE_MODE.get();
        boolean previousSpawn = HypercrownConfig.ALLOW_GEMS_IN_SPAWN.get();
        try {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(HypercrownConfig.TerrainDamageMode.FULL);
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(true);
            GemTerrain.clear();
            level.setBlock(block, stone(), 3);
            level.setBlock(post, net.minecraft.world.level.block.Block.updateFromNeighbourShapes(
                    net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState(), level, post), 3);
            helper.assertTrue(level.getBlockState(post).getValue(net.minecraft.world.level.block.FenceBlock.WEST), "the fence did not join the block beside it");
            GemTerrain.Session terrain = GemTerrain.begin(level, null);
            helper.assertTrue(terrain.remove(block, 50, false) && terrain.remove(post, 50, false), "edits were not queued");
            GemTerrain.tick(level);
            helper.assertTrue(level.getBlockState(block).isAir(), "the block was not removed");
            helper.assertTrue(level.getBlockState(post).isAir(), "the fence was left behind after the edit beside it reshaped it");
        } finally {
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(previousMode);
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(previousSpawn);
            level.setBlock(block, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(post, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            GemTerrain.clear();
        }
        helper.succeed();
    }

    /** Protection and the terrain rules are asked again when an edit is applied, and an edit they now refuse is dropped. */
    @GameTest(template = "test_floor", batch = "terrain_safety")
    public static void terrainEditsRecheckProtectionAndRules(GameTestHelper helper) {
        registerClaimListener();
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos claimed = helper.absolutePos(new BlockPos(1, 2, 1)), ruled = helper.absolutePos(new BlockPos(3, 2, 1));
        var previousMode = HypercrownConfig.TERRAIN_DAMAGE_MODE.get();
        boolean previousSpawn = HypercrownConfig.ALLOW_GEMS_IN_SPAWN.get(), previousClaims = HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.get();
        try {
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(true);
            HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(false);
            GemTerrain.clear();
            level.setBlock(claimed, stone(), 3);
            level.setBlock(ruled, stone(), 3);

            // The land is claimed after the edit is queued.
            helper.assertTrue(GemTerrain.begin(level, null).remove(claimed, 50, false), "edit was not queued in unclaimed land");
            claimedChunkX = claimed.getX() >> 4;
            GemTerrain.tick(level);
            claimedChunkX = null;
            helper.assertTrue(level.getBlockState(claimed) == stone(), "an edit was applied in land claimed after it was queued");

            // Terrain damage is switched off after the edit is queued.
            helper.assertTrue(GemTerrain.begin(level, null).remove(ruled, 50, false), "edit was not queued");
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(HypercrownConfig.TerrainDamageMode.OFF);
            GemTerrain.tick(level);
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(previousMode);
            helper.assertTrue(level.getBlockState(ruled) == stone(), "an edit was applied after terrain damage was switched off");

            // And with nothing in the way, the same edit goes through.
            helper.assertTrue(GemTerrain.begin(level, null).remove(ruled, 50, false), "edit was not queued");
            GemTerrain.tick(level);
            helper.assertTrue(level.getBlockState(ruled).isAir(), "an allowed edit was not applied");

            // Nothing is planned for, or loads, a chunk that is not loaded.
            BlockPos far = claimed.offset(160_000, 0, 0);
            helper.assertFalse(GemTerrain.begin(level, null).remove(far, 50, false), "an edit was queued in an unloaded chunk");
            helper.assertTrue(level.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "planning an edit loaded a chunk");
        } finally {
            claimedChunkX = null;
            HypercrownConfig.TERRAIN_DAMAGE_MODE.set(previousMode);
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(previousSpawn);
            HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(previousClaims);
            level.setBlock(claimed, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(ruled, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            GemTerrain.clear();
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ protected places

    /** A blast breaks blocks only if every chunk it reaches allows it; entities in a protected place are shielded only when the server asks for that. */
    @GameTest(template = "test_floor", batch = "terrain_safety")
    public static void protectedPlacesCoverBlastsAndOptionallyEntities(GameTestHelper helper) {
        registerClaimListener();
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ServerPlayer caster = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "shield_caster"));
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        BlockPos origin = helper.absolutePos(new BlockPos(1, 2, 1));
        boolean previousSpawn = HypercrownConfig.ALLOW_GEMS_IN_SPAWN.get(), previousClaims = HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.get(),
                previousShield = HypercrownConfig.SHIELD_ENTITIES.get();
        try {
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(true);
            HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(false);

            // The next chunk east is claimed. A blast that stays in this chunk is fine; one that reaches across is not.
            int here = origin.getX() >> 4;
            claimedChunkX = here + 1;
            Vec3 nearEdge = new Vec3((here + 1) * 16 - 3, origin.getY(), origin.getZ() + 0.5);
            helper.assertTrue(new GemProtection(level, caster).allowsArea(nearEdge, 2), "a blast that stays out of the claim was refused");
            helper.assertFalse(new GemProtection(level, caster).allowsArea(nearEdge, 6), "a blast reaching into the claim was allowed to break blocks");
            helper.assertTrue(GemProtection.startVerdict(caster, level, nearEdge, 2) == GemProtection.Verdict.ALLOWED, "a gem that stays out of the claim was refused");
            helper.assertTrue(GemProtection.startVerdict(caster, level, nearEdge, 6) == GemProtection.Verdict.CLAIM, "a gem reaching into the claim was allowed");

            // The zombie's own chunk is claimed. By default that protects blocks, not the zombie.
            claimedChunkX = zombie.blockPosition().getX() >> 4;
            HypercrownConfig.SHIELD_ENTITIES.set(false);
            helper.assertTrue(GemTargeting.canAffect(caster, zombie, false), "an entity was shielded with shielding off");
            HypercrownConfig.SHIELD_ENTITIES.set(true);
            helper.assertFalse(GemTargeting.canAffect(caster, zombie, false), "an entity in a protected place was not shielded");
            helper.assertTrue(GemTargeting.canAffect(caster, caster, true), "a player was shielded from their own gem");
            HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(true);
            helper.assertTrue(GemTargeting.canAffect(caster, zombie, false), "claims shielded an entity although claimed land is allowed");
        } finally {
            claimedChunkX = null;
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(previousSpawn);
            HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(previousClaims);
            HypercrownConfig.SHIELD_ENTITIES.set(previousShield);
            zombie.discard();
        }
        helper.succeed();
    }

    /** With FTB Chunks or Open Parties and Claims loaded (gradlew runGameTestServer -PclaimMods=ftb or opac), their real claims protect land. */
    @GameTest(template = "test_floor", batch = "terrain_safety")
    public static void claimModIntegrationsRespectRealClaims(GameTestHelper helper) {
        boolean previousSpawn = HypercrownConfig.ALLOW_GEMS_IN_SPAWN.get(), previousClaims = HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.get();
        try {
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(true);
            HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(false);
            // Each helper class is only touched when its mod is loaded, so this test passes (as a no-op) without them.
            if (net.neoforged.fml.ModList.get().isLoaded("ftbchunks")) com.hooman.hypercrown.protection.FtbChunksClaimsTest.run(helper);
            if (net.neoforged.fml.ModList.get().isLoaded("openpartiesandclaims")) com.hooman.hypercrown.protection.OpenPartiesAndClaimsTest.run(helper);
            // Said in the log as well: run by command on a dedicated server, a test's result is otherwise only told to players.
            var tested = com.hooman.hypercrown.protection.ProtectionIntegrations.active();
            if (tested.isEmpty()) HypercrownMod.LOGGER.info("Hypercrown claim-mod GameTest skipped: no claim mod is loaded (use -PclaimMods=ftb or opac).");
            else HypercrownMod.LOGGER.info("Hypercrown claim-mod GameTest passed against: {}", tested);
        } catch (RuntimeException | Error e) {
            HypercrownMod.LOGGER.error("Hypercrown claim-mod GameTest FAILED: {}", e.getMessage());
            throw e;
        } finally {
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(previousSpawn);
            HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(previousClaims);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ gem binding

    /** A refused or interrupted activation leaves the gem unbound and unspent; only one that fires binds it. */
    @GameTest(template = "test_floor", batch = "gem_binding")
    public static void gemBindsOnlyWhenActivationFires(GameTestHelper helper) {
        registerClaimListener();
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "bind_user"));
        player.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        CatastropheGem gem = CatastropheGem.WIND_SAPPHIRE;
        ItemStack stack = new ItemStack(ModRegistries.CATASTROPHE_GEMS.get(gem).get());
        player.setItemSlot(EquipmentSlot.MAINHAND, stack);
        var data = CrownHelper.data(player);
        var request = new com.hooman.hypercrown.network.GemActivationPayload(gem.ordinal(), false, false, false);
        boolean previousSpawn = HypercrownConfig.ALLOW_GEMS_IN_SPAWN.get(), previousClaims = HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.get(),
                previousBinding = HypercrownConfig.GEM_OWNER_BINDING.get();
        long now = level.getServer().overworld().getGameTime();
        try {
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(true);
            HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(false);
            HypercrownConfig.GEM_OWNER_BINDING.set(true);
            data.resetGemCooldowns();

            // Refused: the land is claimed.
            claimedChunkX = player.blockPosition().getX() >> 4;
            GemActivationHandler.activate(player, request);
            claimedChunkX = null;
            helper.assertFalse(stack.has(ModRegistries.OWNER.get()), "a refused activation bound the gem");
            helper.assertTrue(data.gemRemaining(gem.id(), now) == 0, "a refused activation started the cooldown");
            helper.assertTrue(stack.getCount() == 1 && stack.getDamageValue() == 0, "a refused activation spent the gem");

            // Interrupted: the channel starts, and a heavy hit ends it before it fires.
            GemActivationHandler.activate(player, request);
            helper.assertTrue(data.gemRemaining(gem.id(), now) > 0, "the channel did not start");
            helper.assertFalse(stack.has(ModRegistries.OWNER.get()), "the gem was bound when the channel started");
            GemActivationHandler.onDamaged(player, 1000);
            helper.assertFalse(stack.has(ModRegistries.OWNER.get()), "an interrupted channel bound the gem");
            helper.assertTrue(stack.getDamageValue() == 0, "an interrupted channel spent a charge");
            data.resetGemCooldowns();

            // Fired: the channel runs to its end.
            GemActivationHandler.activate(player, request);
            for (int i = 0; i < gem.channelTicks(); i++) GemActivationHandler.tick(player);
            CrownOwner owner = stack.get(ModRegistries.OWNER.get());
            helper.assertTrue(owner != null && owner.id().equals(player.getUUID()), "a gem that fired was not bound to its user");
            helper.assertTrue(stack.getDamageValue() == 1, "a gem that fired did not spend a charge");
        } finally {
            claimedChunkX = null;
            GemActivationHandler.cancel(player);
            GemEffects.releaseAll();
            data.resetGemCooldowns();
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(previousSpawn);
            HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(previousClaims);
            HypercrownConfig.GEM_OWNER_BINDING.set(previousBinding);
        }
        helper.succeed();
    }

    /** A refused socketing changes neither the gem nor the tool; a successful one sockets, binds and consumes together. */
    @GameTest(template = "test_floor", batch = "gem_binding")
    public static void gemBindsOnlyWhenSocketingSucceeds(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "socket_user"));
        CatastropheGem gem = CatastropheGem.FROST_TOPAZ;
        var request = new com.hooman.hypercrown.network.GemActivationPayload(gem.ordinal(), false, false, true);
        boolean previousBinding = HypercrownConfig.GEM_OWNER_BINDING.get();
        try {
            HypercrownConfig.GEM_OWNER_BINDING.set(true);

            // Refused: the tool has no socket.
            ItemStack stack = new ItemStack(ModRegistries.CATASTROPHE_GEMS.get(gem).get());
            ItemStack sword = new ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
            player.setItemSlot(EquipmentSlot.MAINHAND, stack);
            player.setItemSlot(EquipmentSlot.OFFHAND, sword);
            GemActivationHandler.activate(player, request);
            helper.assertFalse(stack.has(ModRegistries.OWNER.get()), "a refused socketing bound the gem");
            helper.assertTrue(stack.getCount() == 1, "a refused socketing consumed the gem");
            helper.assertFalse(sword.has(ModRegistries.SOCKETED_CATASTROPHE_GEM.get()), "a refused socketing changed the tool");

            // Refused: the gem belongs to someone else, even though the crown could take it.
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            CrownOwner other = new CrownOwner(UUID.randomUUID(), "someone_else");
            stack.set(ModRegistries.OWNER.get(), other);
            player.setItemSlot(EquipmentSlot.OFFHAND, crown);
            GemActivationHandler.activate(player, request);
            helper.assertTrue(other.equals(stack.get(ModRegistries.OWNER.get())) && stack.getCount() == 1, "socketing changed a gem bound to another player");
            helper.assertTrue(com.hooman.hypercrown.crown.CrownGems.count(crown) == 0, "another player's gem was socketed");

            // Succeeds, without consuming (as in creative): the gem that is left is bound to its user.
            stack.remove(ModRegistries.OWNER.get());
            player.getAbilities().instabuild = true;
            GemActivationHandler.activate(player, request);
            player.getAbilities().instabuild = false;
            helper.assertTrue(com.hooman.hypercrown.crown.CrownGems.has(crown, gem), "the gem was not socketed");
            CrownOwner owner = stack.get(ModRegistries.OWNER.get());
            helper.assertTrue(owner != null && owner.id().equals(player.getUUID()), "a socketed gem was not bound to its user");

            // Succeeds in survival: socketed and consumed together.
            ItemStack second = new ItemStack(ModRegistries.CATASTROPHE_GEMS.get(gem).get());
            ItemStack secondCrown = new ItemStack(ModRegistries.HYPERCROWN.get());
            player.setItemSlot(EquipmentSlot.MAINHAND, second);
            player.setItemSlot(EquipmentSlot.OFFHAND, secondCrown);
            GemActivationHandler.activate(player, request);
            helper.assertTrue(com.hooman.hypercrown.crown.CrownGems.has(secondCrown, gem) && second.isEmpty(), "socketing did not consume the gem it socketed");
        } finally {
            player.getAbilities().instabuild = false;
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            HypercrownConfig.GEM_OWNER_BINDING.set(previousBinding);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ ritual policy

    /** Boss credit goes to everyone within the configured radius, and an announced ritual makes its player wait. */
    @GameTest(template = "test_floor", batch = "crown_contest")
    public static void ritualPolicyIsConfigurable(GameTestHelper helper) {
        int previousRadius = HypercrownConfig.BOSS_CREDIT_RADIUS.get(), previousAnnounce = HypercrownConfig.RITUAL_ANNOUNCE_SECONDS.get();
        try {
            HypercrownConfig.BOSS_CREDIT_RADIUS.set(10);
            helper.assertTrue(com.hooman.hypercrown.event.CrownLifecycleEvents.earnsBossCredit(new Vec3(9, 0, 0), Vec3.ZERO), "a player inside the radius got no boss credit");
            helper.assertFalse(com.hooman.hypercrown.event.CrownLifecycleEvents.earnsBossCredit(new Vec3(11, 0, 0), Vec3.ZERO), "a player outside the radius got boss credit");

            UUID player = UUID.randomUUID();
            var open = com.hooman.hypercrown.event.CrownLifecycleEvents.RitualGate.OPEN;
            var announced = com.hooman.hypercrown.event.CrownLifecycleEvents.RitualGate.ANNOUNCED;
            var waiting = com.hooman.hypercrown.event.CrownLifecycleEvents.RitualGate.WAITING;
            HypercrownConfig.RITUAL_ANNOUNCE_SECONDS.set(0);
            helper.assertTrue(com.hooman.hypercrown.event.CrownLifecycleEvents.ritualGate(player, 1000) == open, "an unannounced ritual was delayed");

            HypercrownConfig.RITUAL_ANNOUNCE_SECONDS.set(30);
            helper.assertTrue(com.hooman.hypercrown.event.CrownLifecycleEvents.ritualGate(player, 1000) == announced, "the first use did not announce the ritual");
            helper.assertTrue(com.hooman.hypercrown.event.CrownLifecycleEvents.ritualGate(player, 1010) == waiting, "the ritual could be finished during the wait");
            helper.assertTrue(com.hooman.hypercrown.event.CrownLifecycleEvents.ritualWait(player, 1010) == 590, "wrong wait remaining");
            helper.assertTrue(com.hooman.hypercrown.event.CrownLifecycleEvents.ritualGate(player, 1600) == open, "the ritual could not be finished after the wait");
            // Announced again, then left too long: the chance lapses and the next use announces afresh.
            helper.assertTrue(com.hooman.hypercrown.event.CrownLifecycleEvents.ritualGate(player, 2000) == announced, "a second ritual was not announced");
            long lapsed = 2000 + 600 + com.hooman.hypercrown.event.CrownLifecycleEvents.RITUAL_CLAIM_TICKS + 1;
            helper.assertTrue(com.hooman.hypercrown.event.CrownLifecycleEvents.ritualGate(player, lapsed) == announced, "a lapsed ritual could still be finished");
            HypercrownConfig.RITUAL_ANNOUNCE_SECONDS.set(0);
            com.hooman.hypercrown.event.CrownLifecycleEvents.ritualGate(player, lapsed);
        } finally {
            HypercrownConfig.BOSS_CREDIT_RADIUS.set(previousRadius);
            HypercrownConfig.RITUAL_ANNOUNCE_SECONDS.set(previousAnnounce);
        }
        helper.succeed();
    }
}
