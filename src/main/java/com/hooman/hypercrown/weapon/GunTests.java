package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** How the guns handle, the parts the server decides: no dip after a shot, when the reload plays, whose hit it was. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class GunTests {
    private GunTests() {}

    @GameTest(template = "test_floor")
    public static void gunsKeepStillAndReloadAtTheEnd(GameTestHelper helper) {
        for (CrownWeaponKind kind : new CrownWeaponKind[]{CrownWeaponKind.DIAMONDBACK, CrownWeaponKind.EVENT_HORIZON, CrownWeaponKind.HELIOSCOPE}) {
            ItemStack gun = kind.outputStack();
            helper.assertTrue(GunHandling.gun(gun) >= 0, kind + " isn't a gun");
            ItemStack worn = gun.copy();
            worn.setDamageValue(gun.getDamageValue() + 3);
            helper.assertFalse(gun.getItem().shouldCauseReequipAnimation(gun, worn, false), kind + " dips when it wears");
            helper.assertTrue(gun.getItem().shouldCauseReequipAnimation(gun, worn, true), kind + " doesn't come up in a new slot");
            helper.assertTrue(gun.getItem().shouldCauseReequipAnimation(gun, new ItemStack(Items.DIAMOND_SWORD), false), kind + " doesn't come up for a new item");
        }
        helper.assertTrue(GunHandling.gun(new ItemStack(Items.CROSSBOW)) < 0, "a crossbow counts as a gun");

        // A 240-tick cooldown: waits, then reloads over the last 32 ticks. A 10-tick one reloads throughout.
        helper.assertTrue(GunHandling.reloadPhase(200, 240, 32) == 0, "the reload started too soon");
        helper.assertTrue(Math.abs(GunHandling.reloadPhase(16, 240, 32) - 0.5f) < 1e-4, "half way through the window isn't half the reload");
        helper.assertTrue(Math.abs(GunHandling.reloadPhase(10, 10, 22)) < 1e-4 && Math.abs(GunHandling.reloadPhase(5, 10, 22) - 0.5f) < 1e-4,
                "a short cooldown doesn't reload throughout");
        helper.assertTrue(GunHandling.reloadPhase(0, 240, 32) == 0, "a finished reload still plays");
        helper.succeed();
    }

    @GameTest(template = "test_floor")
    public static void gunHitsAreCreditedToTheShooter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player shooter = helper.makeMockPlayer(GameType.SURVIVAL);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
        var source = WeaponDamage.of(level, DamageTypes.PLAYER_ATTACK, shooter, shooter);

        shooter.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
        helper.assertTrue(GunHandling.shooter(source, zombie) == null, "a sword hit shows a hit marker");
        shooter.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, CrownWeaponKind.DIAMONDBACK.outputStack());
        helper.assertTrue(GunHandling.shooter(source, zombie) == shooter, "a Diamondback hit isn't the shooter's");
        helper.assertTrue(GunHandling.shooter(source, shooter) == null, "hurting yourself shows a hit marker");
        helper.assertTrue(GunHandling.shooter(level.damageSources().magic(), zombie) == null, "a hit with no shooter is credited");
        helper.succeed();
    }
}
