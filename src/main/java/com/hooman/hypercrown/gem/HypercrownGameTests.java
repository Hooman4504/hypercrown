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

    /** Stages come with charge time, and the diamonds carried cap them. */
    @GameTest(template = "test_floor")
    public static void diamondbackStagesScaleWithChargeAndAmmo(GameTestHelper helper) {
        WeaponTuning.RailStage[] stages = WeaponTuning.RAIL_STAGES;
        helper.assertTrue(stages.length == 4, "the railgun should have four stages");
        helper.assertTrue(stages[0].diamonds() == 1 && stages[3].diamonds() == 20, "wrong diamond costs");
        helper.assertTrue(stages[0].shot().primary() == 16, "a tap should do 80% of a zombie's 20 health");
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
        double expected = 20 - 16 * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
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

    /** A black hole eats through solid ground in bulk, not a scattering of blocks. */
    @GameTest(template = "test_floor", timeoutTicks = 200)
    public static void blackHoleEatsTerrain(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos middle = helper.absolutePos(new BlockPos(1, 190, 1)); // tests run side by side: above the others' blocks
        Iterable<BlockPos> cube = BlockPos.betweenClosed(middle.offset(-5, -5, -5), middle.offset(5, 5, 5));
        for (BlockPos pos : cube) level.setBlock(pos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        com.hooman.hypercrown.weapon.BlackHole.open(level, null, net.minecraft.world.phys.Vec3.atCenterOf(middle));
        // Terrain edits share a per-tick queue with any other hole in the level, so allow for them to drain.
        helper.runAfterDelay(WeaponTuning.HOLE_TICKS + 40, () -> {
            int left = 0;
            for (BlockPos pos : cube) {
                if (!level.getBlockState(pos).isAir()) left++;
                level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            }
            for (var item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(middle).inflate(32))) item.discard();
            helper.assertTrue(left == 0, "the hole should have eaten all 1331 blocks of the cube, left " + left);
            helper.succeed();
        });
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
}
