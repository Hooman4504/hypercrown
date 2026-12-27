package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;

/** The Helioscope: the held ray's burning spot, and the flare's length, tunnel, line and blast. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class HelioTests {
    private HelioTests() {}

    @GameTest(template = "test_floor")
    public static void theFlareLastsAsLongAsTheLight(GameTestHelper helper) {
        helper.assertTrue(HelioFlare.rayTicks(WeaponTuning.SUN_MAX) == WeaponTuning.FLARE_TICKS, "a full reserve should last the whole flare");
        helper.assertTrue(HelioFlare.rayTicks(WeaponTuning.SUN_MAX / 2) == WeaponTuning.FLARE_TICKS / 2, "half the light should last half as long");
        helper.assertTrue(HelioFlare.rayTicks(1) == 1, "a little light should still give a flash of ray");
        helper.assertTrue(HelioFlare.rayTicks(0) == 0, "no light, no flare");
        helper.succeed();
    }

    /** Let go before the star is full and nothing is spent; held, it fires once full; let go while it burns and it stops. */
    @GameTest(template = "test_floor", timeoutTicks = 140)
    public static void theFlareFiresOnAFullChargeAndStopsOnLettingGo(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("helio-test".getBytes()), "helio_test"));
        player.moveTo(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
        player.setXRot(-60);
        net.minecraft.world.item.ItemStack glass = new net.minecraft.world.item.ItemStack(com.hooman.hypercrown.registry.ModRegistries.CROWN_FORGED_WEAPONS.get(com.hooman.hypercrown.forge.CrownWeaponKind.HELIOSCOPE).get());
        glass.set(com.hooman.hypercrown.registry.ModRegistries.SOLAR_CHARGE.get(), WeaponTuning.SUN_MAX);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, glass);
        HelioFlare.charge(helper.getLevel(), player);
        helper.assertTrue(HelioFlare.active(player.getUUID()), "pressing should start a charge");
        helper.runAfterDelay(5, () -> {
            HelioFlare.release(player);
            helper.assertTrue(!HelioFlare.active(player.getUUID()), "letting go early should put the star out");
            helper.assertTrue(!player.getCooldowns().isOnCooldown(glass.getItem()), "letting go early shouldn't cool the glass");
            helper.assertTrue(com.hooman.hypercrown.item.weapon.HelioscopeItem.sun(player.getMainHandItem()) == WeaponTuning.SUN_MAX, "letting go early shouldn't spend light");
            HelioFlare.charge(helper.getLevel(), player);
        });
        helper.runAfterDelay(7 + WeaponTuning.FLARE_CHARGE, () ->
                helper.assertTrue(player.getCooldowns().isOnCooldown(glass.getItem()), "a full charge should fire by itself"));
        helper.runAfterDelay(7 + WeaponTuning.FLARE_CHARGE + 20, () -> HelioFlare.release(player));
        helper.runAfterDelay(10 + WeaponTuning.FLARE_CHARGE + 20, () -> {
            helper.assertTrue(!HelioFlare.active(player.getUUID()), "letting go should stop the ray");
            int left = com.hooman.hypercrown.item.weapon.HelioscopeItem.sun(player.getMainHandItem());
            helper.assertTrue(left > 0 && left < WeaponTuning.SUN_MAX, "stopping early should keep the light left, left " + left);
            helper.succeed();
        });
    }

    @GameTest(template = "test_floor")
    public static void theRaysBurnSquareToTheFace(GameTestHelper helper) {
        BlockPos hit = new BlockPos(10, 64, 10);
        for (Direction face : Direction.values()) {
            List<BlockPos> spot = SolarRay.spot(hit, face);
            helper.assertTrue(spot.size() == 9 && new HashSet<>(spot).size() == 9 && spot.get(0).equals(hit), "the held ray's spot isn't three by three on " + face);
            List<BlockPos> tunnel = HelioFlare.tunnelFace(hit, face, Vec3.atCenterOf(hit).add(0.2, 0.2, 0.2));
            helper.assertTrue(tunnel.size() == 4 && new HashSet<>(tunnel).size() == 4 && tunnel.contains(hit), "the flare's tunnel isn't two by two on " + face);
            for (List<BlockPos> blocks : List.of(spot, tunnel))
                for (BlockPos pos : blocks)
                    helper.assertTrue(face.getAxis().choose(pos.getX(), pos.getY(), pos.getZ()) == face.getAxis().choose(hit.getX(), hit.getY(), hit.getZ()),
                            "a burned block isn't in the face's plane on " + face);
        }
        // The tunnel follows the side of the block the ray lands on.
        List<BlockPos> lowSide = HelioFlare.tunnelFace(hit, Direction.NORTH, new Vec3(10.2, 64.2, 10));
        helper.assertTrue(lowSide.contains(hit.west()) && lowSide.contains(hit.below()), "the tunnel should lean toward where the ray lands");
        helper.assertTrue(HelioFlare.along(Vec3.ZERO, new Vec3(0, 0, 20), new Vec3(0.8, 0, 10), 1)
                && !HelioFlare.along(Vec3.ZERO, new Vec3(0, 0, 20), new Vec3(1.5, 0, 10), 1)
                && !HelioFlare.along(Vec3.ZERO, new Vec3(0, 0, 20), new Vec3(0, 0, 22), 1), "the flare's line should take in only what is on it");
        helper.succeed();
    }

    @GameTest(template = "test_floor", timeoutTicks = 40)
    public static void theFlareBurstsWhereItLands(GameTestHelper helper) {
        Husk near = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 2, 1);
        Husk far = helper.spawnWithNoFreeWill(EntityType.HUSK, 7, 2, 1);
        Vec3 center = helper.absoluteVec(new Vec3(1.5, 2.5, 1.5));
        HelioFlare.impact(helper.getLevel(), null, center, false, null);
        double full = WeaponTuning.pick(WeaponTuning.FLARE_IMPACT_DAMAGE, WeaponTuning.FLARE_IMPACT_DAMAGE_LIGHT) * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        float taken = near.getMaxHealth() - near.getHealth();
        helper.assertTrue(near.isDeadOrDying() || taken >= Math.min(near.getMaxHealth(), full * 0.5) - 0.01, "the blast should burn the husk at its middle, took " + taken);
        helper.assertTrue(near.getRemainingFireTicks() > 0 || near.isDeadOrDying(), "the blast should set the husk alight");
        helper.assertTrue(far.getHealth() == far.getMaxHealth(), "the blast reached past its radius");
        helper.succeed();
    }
}
