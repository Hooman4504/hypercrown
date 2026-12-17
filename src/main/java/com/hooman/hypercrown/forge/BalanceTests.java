package com.hooman.hypercrown.forge;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.gem.EarlyGems;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.item.weapon.ApocalypseBladeItem;
import com.hooman.hypercrown.item.weapon.LastHourItem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.Diamondback;
import com.hooman.hypercrown.weapon.StarStrike;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.UUID;

/**
 * The balance pass: forged weapons hit like netherite and keep one move each (forgedWeaponsFullPower gives the rest back);
 * gems are held back until someone goes into the Nether (weakUntilNether); one of each netherite piece per world
 * (uniqueNetheriteArmor). Its own batch, since it changes settings and world state other tests read.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class BalanceTests {
    private BalanceTests() {}

    /** Melee damage and attack speed as the weapon in the main hand gives them (a player's base 1 damage and 4 speed included). */
    private static double[] stats(ItemStack stack) {
        double[] out = {1, 4};
        stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (modifier.operation() != AttributeModifier.Operation.ADD_VALUE) return;
            if (attribute.is(Attributes.ATTACK_DAMAGE)) out[0] += modifier.amount();
            if (attribute.is(Attributes.ATTACK_SPEED)) out[1] += modifier.amount();
        });
        return out;
    }

    @GameTest(template = "test_floor", batch = "balance")
    public static void forgedWeaponsHitLikeNetheriteAndKeepOneMove(GameTestHelper helper) {
        boolean wasFull = HypercrownConfig.FORGED_WEAPONS_FULL_POWER.get();
        try {
            HypercrownConfig.FORGED_WEAPONS_FULL_POWER.set(false);
            // Sword 8 and 1.6, axe 10 and 1.0, trident 9 and 1.1.
            Map<CrownWeaponKind, double[]> light = Map.of(CrownWeaponKind.APOCALYPSE_BLADE, new double[]{8, 1.6}, CrownWeaponKind.VOID_REAPER, new double[]{8, 1.6},
                    CrownWeaponKind.GALE_DANCER, new double[]{8, 1.6}, CrownWeaponKind.LAST_HOUR, new double[]{10, 1.0},
                    CrownWeaponKind.TECTONIC_BREAKER, new double[]{10, 1.0}, CrownWeaponKind.FROSTMAW, new double[]{9, 1.1});
            light.forEach((kind, expected) -> {
                double[] got = stats(kind.outputStack());
                helper.assertTrue(Math.abs(got[0] - expected[0]) < 0.01 && Math.abs(got[1] - expected[1]) < 0.01,
                        kind.kindName() + " hits for " + got[0] + " at " + got[1] + ", not " + expected[0] + " at " + expected[1]);
            });
            // The big moves are gone: no Meltdown or Time Collapse, two railgun stages, never a comet or supernova.
            ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "balance_test"));
            for (CrownWeaponKind kind : new CrownWeaponKind[]{CrownWeaponKind.APOCALYPSE_BLADE, CrownWeaponKind.LAST_HOUR}) {
                player.setItemInHand(InteractionHand.MAIN_HAND, kind.outputStack());
                InteractionResult used = player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getResult();
                helper.assertTrue(used == InteractionResult.PASS && !player.isUsingItem(), kind.kindName() + " still winds up its charged move");
            }
            helper.assertTrue(Diamondback.stage(1000, 1000) == 1, "the Diamondback reached stage " + (Diamondback.stage(1000, 1000) + 1));
            helper.assertTrue(StarStrike.Tier.of(3, 0.0) == StarStrike.Tier.STAR, "the Starcaster still calls a " + StarStrike.Tier.of(3, 0.0));

            // Full power gives it all back.
            HypercrownConfig.FORGED_WEAPONS_FULL_POWER.set(true);
            double[] blade = stats(CrownWeaponKind.APOCALYPSE_BLADE.outputStack());
            helper.assertTrue(Math.abs(blade[0] - 26) < 0.01 && Math.abs(blade[1] - 0.8) < 0.01, "full power's Apocalypse Blade hits for " + blade[0] + " at " + blade[1]);
            helper.assertTrue(Diamondback.stage(1000, 1000) == 3, "full power's Diamondback reached stage " + (Diamondback.stage(1000, 1000) + 1));
            helper.assertTrue(StarStrike.Tier.of(3, 0.0) == StarStrike.Tier.SUPERNOVA, "full power's Starcaster never calls a supernova");
            player.setItemInHand(InteractionHand.MAIN_HAND, CrownWeaponKind.APOCALYPSE_BLADE.outputStack());
            player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            helper.assertTrue(player.isUsingItem(), "full power's Apocalypse Blade doesn't wind up Meltdown");
            player.stopUsingItem();
            helper.assertTrue(player.getMainHandItem().getItem() instanceof ApocalypseBladeItem && CrownWeaponKind.LAST_HOUR.outputStack().getItem() instanceof LastHourItem,
                    "the weapons' items changed");
        } finally {
            HypercrownConfig.FORGED_WEAPONS_FULL_POWER.set(wasFull);
        }
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "balance")
    public static void gemsAreHeldBackUntilTheNether(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        CrownWorldData data = CrownWorldData.get(server);
        boolean wasOpen = data.netherOpened();
        try {
            data.setNetherOpened(false);
            helper.assertTrue(EarlyGems.active(server), "the gems weren't held back before the Nether");
            helper.assertTrue(Math.abs(EarlyGems.ultimateScale(server) - HypercrownConfig.EARLY_ULTIMATE_SCALE.get()) < 1e-9, "ultimates weren't weakened");
            helper.assertFalse(GemTerrain.mayAlterTerrain(helper.getLevel()), "gems could break the ground before the Nether");
            EarlyGems.open(server, null);
            helper.assertTrue(data.netherOpened() && !EarlyGems.active(server) && EarlyGems.ultimateScale(server) == 1.0, "going into the Nether didn't wake the gems");
            helper.assertTrue(GemTerrain.mayAlterTerrain(helper.getLevel()), "gems still can't break the ground after the Nether");
        } finally {
            data.setNetherOpened(wasOpen);
        }
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "balance")
    public static void oneOfEachNetheritePiecePerWorld(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        NetheriteLimit limit = NetheriteLimit.get(server);
        limit.release("helmet");
        ServerPlayer first = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "netherite_first"));
        ServerPlayer second = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "netherite_second"));
        ItemStack diamond = new ItemStack(Items.DIAMOND_HELMET);

        ItemStack made = new ItemStack(Items.NETHERITE_HELMET);
        NetheriteLimit.mark(diamond, made);
        helper.assertTrue(Boolean.TRUE.equals(made.get(ModRegistries.WORLD_NETHERITE.get())), "the smithing table's helmet wasn't marked as the world's");
        helper.assertTrue(NetheriteLimit.mayTake(first, diamond, made), "the first netherite helmet couldn't be taken");
        NetheriteLimit.taken(first, diamond, made);
        helper.assertTrue(limit.maker("helmet") != null && first.getUUID().equals(limit.maker("helmet").maker()), "the helmet's maker wasn't recorded");

        ItemStack another = new ItemStack(Items.NETHERITE_HELMET);
        NetheriteLimit.mark(diamond, another);
        helper.assertFalse(NetheriteLimit.mayTake(second, diamond, another), "a second netherite helmet could be made");
        helper.assertTrue(NetheriteLimit.mayTake(second, new ItemStack(Items.DIAMOND_BOOTS), new ItemStack(Items.NETHERITE_BOOTS)),
                "the helmet being made stopped the boots");
        // Trimming the world's helmet makes nothing new.
        helper.assertTrue(NetheriteLimit.mayTake(second, made, made.copy()), "a netherite helmet couldn't be trimmed");

        // An unmarked helmet lost frees nothing; the world's one lost frees the helmet.
        NetheriteLimit.lost(helper.getLevel(), new ItemStack(Items.NETHERITE_HELMET));
        helper.assertTrue(limit.maker("helmet") != null, "losing an unmarked helmet freed the world's");
        made.hurtAndBreak(made.getMaxDamage() + 1, helper.getLevel(), first, item -> {});
        helper.assertTrue(made.isEmpty() && limit.maker("helmet") == null, "wearing out the world's helmet didn't free it");
        helper.assertTrue(NetheriteLimit.mayTake(second, diamond, another), "a new helmet couldn't be made after the first broke");
        limit.release("helmet");
        helper.succeed();
    }
}
