package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.item.weapon.EventHorizonItem;
import com.hooman.hypercrown.item.weapon.EventHorizonItem.Round;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Event Horizon's two rounds: crafted Singularity Missiles, and Ender Pearls for a small burst, a moment's pull and rocket jumps. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class HorizonAmmoTests {
    private HorizonAmmoTests() {}

    @GameTest(template = "test_floor")
    public static void sneakingFiresAPearlAndMissilesAreCrafted(GameTestHelper helper) {
        helper.assertTrue(EventHorizonItem.round(false, true, true) == Round.MISSILE, "with both, a plain shot should be a missile");
        helper.assertTrue(EventHorizonItem.round(true, true, true) == Round.PEARL, "sneaking should fire a pearl");
        helper.assertTrue(EventHorizonItem.round(true, true, false) == Round.MISSILE, "sneaking with no pearls should still fire a missile");
        helper.assertTrue(EventHorizonItem.round(false, false, true) == Round.PEARL, "with no missiles, it should fire a pearl");
        helper.assertTrue(EventHorizonItem.round(true, false, false) == null, "it fired with nothing loaded");

        var recipe = helper.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(HypercrownMod.MODID, "singularity_missile"));
        helper.assertTrue(recipe.isPresent(), "no Singularity Missile recipe");
        var result = recipe.get().value().getResultItem(helper.getLevel().registryAccess());
        helper.assertTrue(result.is(ModRegistries.SINGULARITY_MISSILE.get()) && result.getCount() == 1, "the recipe should make one missile");
        helper.assertTrue(ModRegistries.SINGULARITY_MISSILE.get().getDefaultMaxStackSize() == 16, "missiles should stack to 16");
        helper.succeed();
    }

    @GameTest(template = "test_floor")
    public static void aPearlAtYourFeetThrowsYouUp(GameTestHelper helper) {
        Vec3 center = new Vec3(0, 0, 0);
        Vec3 under = PearlBurst.launch(center, new Vec3(0, 0, 0), 1.8);
        helper.assertTrue(under.y > 0.8 && Math.abs(under.x) < 1e-6 && Math.abs(under.z) < 1e-6, "a burst at your feet should throw you straight up, was " + under);
        Vec3 beside = PearlBurst.launch(center, new Vec3(-2, 0, 0), 1.8);
        helper.assertTrue(beside.x < -0.2 && beside.y > 0.2 && beside.length() < under.length(), "a burst beside you should throw you up and away, less hard, was " + beside);
        helper.assertTrue(PearlBurst.launch(center, new Vec3(6, 0, 0), 1.8).lengthSqr() == 0, "a burst out of reach threw you");
        helper.succeed();
    }

    @GameTest(template = "test_floor", timeoutTicks = 60)
    public static void aPearlBurstHurtsAndPullsThenCloses(GameTestHelper helper) {
        net.minecraft.world.entity.monster.Husk near = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 2, 1);
        net.minecraft.world.entity.monster.Husk pulled = helper.spawnWithNoFreeWill(EntityType.HUSK, 5, 2, 1);
        Vec3 center = helper.absoluteVec(new Vec3(1.5, 3, 1.5));
        double startX = pulled.getX();
        PearlBurst.open(helper.getLevel(), null, center);
        double expected = 20 - WeaponTuning.PEARL_BLAST_DAMAGE * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        helper.assertTrue(Math.abs(near.getHealth() - expected) < 0.01, "the burst should do " + (20 - expected) + ", left " + near.getHealth());
        helper.assertTrue(pulled.getHealth() == 20, "the burst reached past its radius");
        helper.runAfterDelay(15, () -> {
            helper.assertTrue(pulled.getX() < startX - 0.3, "the hole didn't pull the zombie in");
            helper.assertTrue(pulled.getHealth() == 20, "the pearl's hole should do no damage");
            helper.succeed();
        });
    }
}
