package com.hooman.hypercrown.crown;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.ActiveAbilities;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.ability.GuidingLight;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * The crown's progression and passive limit ({@link CrownPowers}): a gem's later moves are locked until Crown Upgraders
 * of their tiers unlock them, in order, each spending one from the inventory (a move still to be made can't be); the
 * unlocks go with the crown; with {@code crownProgression} off everything is open. Only {@code crownPassiveLimit} of the
 * crown's passives work, the first ones in its order until its wearer chooses; a choice must be the crown's own, within
 * the limit, and not made mid-fight. The upgraders' recipes each take the tier below.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class CrownPowersTests {
    private CrownPowersTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        player.getInventory().clearContent();
        CrownHelper.data(player).lastPvpTick = -10_000;
        return player;
    }

    private static ItemStack crown(CatastropheGem... gems) {
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        for (CatastropheGem gem : gems) CrownGems.add(crown, gem, false);
        return crown;
    }

    private static int count(ServerPlayer player, int tier) {
        return player.getInventory().countItem(ModRegistries.upgrader(tier));
    }

    /** Moves unlock one after another, each with a Crown Upgrader of its tier, and the unlocks belong to the crown. */
    @GameTest(template = "test_floor", batch = "crown_powers")
    public static void movesUnlockInTurnWithUpgraders(GameTestHelper helper) {
        ServerPlayer player = player(helper, "unlocker");
        ServerPlayer other = player(helper, "inheritor");
        CatastropheGem sapphire = CatastropheGem.CELESTIAL_SAPPHIRE;
        try {
            helper.assertTrue(CrownMoves.progression(), "progression is off by default");
            ItemStack crown = crown(sapphire, CatastropheGem.APOCALYPTIC_RUBY);
            player.setItemSlot(EquipmentSlot.HEAD, crown);
            CrownPlayerData data = CrownHelper.data(player);
            data.startCooldown(Ability.GUIDING_LIGHT, 0, 0);

            // Locked: only the first move works.
            helper.assertTrue(CrownMoves.unlocked(crown, sapphire) == 1, "a new crown's gem had more than its first move");
            helper.assertTrue(CrownHelper.has(player, Ability.ENERGY_BEAM), "a gem's first move needs unlocking");
            helper.assertTrue(CrownHelper.locked(player, Ability.GUIDING_LIGHT) && !CrownHelper.has(player, Ability.GUIDING_LIGHT),
                    "Guiding Light worked before it was unlocked");
            ActiveAbilities.handle(player, Ability.GUIDING_LIGHT, false, false);
            helper.assertFalse(GuidingLight.active(player), "a locked move could be used");
            helper.assertTrue(data.remaining(Ability.GUIDING_LIGHT, CrownHelper.serverTime(player)) == 0, "a locked move started its cooldown");

            // In order, and only with the right tier.
            helper.assertTrue(CrownPowers.unlock(player, sapphire, 2) == CrownPowers.Result.NOT_NEXT, "a gem's third move unlocked before its second");
            helper.assertTrue(CrownPowers.unlock(player, sapphire, 1) == CrownPowers.Result.NO_UPGRADER, "a move unlocked with no upgrader");
            player.getInventory().add(new ItemStack(ModRegistries.upgrader(2)));
            helper.assertTrue(CrownPowers.unlock(player, sapphire, 1) == CrownPowers.Result.NO_UPGRADER && count(player, 2) == 1,
                    "a Crown Upgrader II unlocked a gem's second move");
            player.getInventory().add(new ItemStack(ModRegistries.upgrader(1)));
            helper.assertTrue(CrownPowers.unlock(player, sapphire, 1) == CrownPowers.Result.DONE, "a Crown Upgrader I did not unlock the second move");
            helper.assertTrue(count(player, 1) == 0 && count(player, 2) == 1, "unlocking did not spend exactly one Crown Upgrader I");
            helper.assertTrue(CrownHelper.has(player, Ability.GUIDING_LIGHT) && !CrownHelper.locked(player, Ability.GUIDING_LIGHT),
                    "Guiding Light did not work once unlocked");
            helper.assertFalse(CrownHelper.has(player, Ability.SHOOTING_STAR), "unlocking the second move unlocked the third");
            helper.assertTrue(CrownPowers.unlock(player, sapphire, 2) == CrownPowers.Result.DONE && count(player, 2) == 0,
                    "a Crown Upgrader II did not unlock the third move");
            helper.assertTrue(CrownPowers.unlock(player, sapphire, 3) == CrownPowers.Result.NO_UPGRADER, "the ultimate unlocked without a Crown Upgrader III");
            player.getInventory().add(new ItemStack(ModRegistries.upgrader(3)));
            helper.assertTrue(CrownPowers.unlock(player, sapphire, 3) == CrownPowers.Result.DONE && CrownHelper.has(player, Ability.TRUE_ORBITAL),
                    "a Crown Upgrader III did not unlock the ultimate");
            helper.assertTrue(CrownPowers.unlock(player, sapphire, 3) == CrownPowers.Result.ALL_UNLOCKED, "a fully unlocked gem took another upgrader");

            // A move still to be made can't be unlocked, and nothing is spent on it.
            player.getInventory().add(new ItemStack(ModRegistries.upgrader(1)));
            helper.assertTrue(CrownPowers.unlock(player, CatastropheGem.APOCALYPTIC_RUBY, 1) == CrownPowers.Result.NOT_MADE && count(player, 1) == 1,
                    "a move still to be made was unlocked, or its upgrader spent");
            helper.assertTrue(CrownPowers.unlock(player, CatastropheGem.VOID_EMERALD, 1) == CrownPowers.Result.NO_GEM, "a gem not in the crown was unlocked");

            // The unlocks belong to the crown: whoever wears it next has them.
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            other.setItemSlot(EquipmentSlot.HEAD, crown);
            helper.assertTrue(CrownHelper.has(other, Ability.TRUE_ORBITAL) && CrownHelper.has(other, Ability.GUIDING_LIGHT),
                    "the unlocks did not go with the crown");
            CrownMoves.setUnlocked(crown, sapphire, 0);
            helper.assertFalse(CrownHelper.has(other, Ability.GUIDING_LIGHT), "locking the gem again left its moves");

            // With progression off, every move works at once.
            HypercrownConfig.CROWN_PROGRESSION.set(false);
            helper.assertTrue(CrownHelper.has(other, Ability.TRUE_ORBITAL) && !CrownHelper.locked(other, Ability.GUIDING_LIGHT),
                    "with progression off, moves were still locked");
        } finally {
            HypercrownConfig.CROWN_PROGRESSION.set(true);
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            other.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            player.getInventory().clearContent();
        }
        helper.succeed();
    }

    /** Only so many passives work at once: the first ones in the crown's order, until its wearer chooses others. */
    @GameTest(template = "test_floor", batch = "crown_powers")
    public static void passivesAreLimitedAndChosen(GameTestHelper helper) {
        ServerPlayer player = player(helper, "chooser");
        try {
            helper.assertTrue(CrownGems.passiveLimit() == 4, "the passive limit is not 4 by default");
            // Five gems, nine passives (a crafted crown holds three, but the test sets them directly).
            ItemStack crown = crown(CatastropheGem.CELESTIAL_SAPPHIRE, CatastropheGem.APOCALYPTIC_RUBY, CatastropheGem.VOID_EMERALD,
                    CatastropheGem.FROST_TOPAZ, CatastropheGem.TECTONIC_JADE);
            player.setItemSlot(EquipmentSlot.HEAD, crown);
            helper.assertTrue(CrownGems.passives(crown).size() == 9, "five gems did not bring nine passives");
            List<Ability> first = List.of(Ability.FLIGHT, Ability.ELEMENTAL_IMMUNITY, Ability.WEAPON_MASTERY, Ability.INSTANT_KILL);
            helper.assertTrue(CrownGems.passivesOn(crown).equals(first), "the first four passives in order are not the ones on: " + CrownGems.passivesOn(crown));
            for (Ability passive : CrownGems.passives(crown))
                helper.assertTrue(CrownHelper.has(player, passive) == first.contains(passive), passive + " is on when it shouldn't be, or off");

            // Choosing: only its own passives, no more than the limit, kept in the crown's order.
            helper.assertTrue(CrownPowers.choosePassives(player, List.of("damage_reduction", "flight")) == CrownPowers.Result.DONE,
                    "choosing two of the crown's passives was refused");
            helper.assertTrue(CrownGems.passivesOn(crown).equals(List.of(Ability.FLIGHT, Ability.DAMAGE_REDUCTION)), "the choice did not take");
            helper.assertTrue(CrownHelper.has(player, Ability.DAMAGE_REDUCTION) && !CrownHelper.has(player, Ability.ELEMENTAL_IMMUNITY),
                    "the chosen passives are not the ones that work");
            helper.assertTrue(CrownPowers.choosePassives(player, List.of("flight", "damage_reduction", "status_immunity", "instant_mining", "auto_smelt"))
                    == CrownPowers.Result.NOT_ITS_OWN, "a passive of a gem not in the crown was taken");
            helper.assertTrue(CrownPowers.choosePassives(player, List.of("flight", "damage_reduction", "status_immunity", "instant_mining", "instant_kill"))
                    == CrownPowers.Result.TOO_MANY, "five passives were turned on");
            helper.assertTrue(CrownGems.passivesOn(crown).size() == 2, "a refused choice changed the passives");

            // Not mid-fight.
            CrownHelper.data(player).lastPvpTick = CrownHelper.serverTime(player);
            helper.assertTrue(CrownPowers.choosePassives(player, List.of("instant_mining")) == CrownPowers.Result.IN_FIGHT,
                    "the passives could be changed in a fight");
            helper.assertTrue(CrownGems.passiveOn(crown, Ability.FLIGHT), "a refused choice in a fight changed the passives");
            CrownHelper.data(player).lastPvpTick = -10_000;

            // A lower limit cuts the choice down, in the crown's order.
            HypercrownConfig.CROWN_PASSIVE_LIMIT.set(1);
            helper.assertTrue(CrownGems.passivesOn(crown).equals(List.of(Ability.FLIGHT)), "a lower limit did not cut the passives down");
            helper.assertFalse(CrownHelper.has(player, Ability.DAMAGE_REDUCTION), "a passive past the limit still worked");
        } finally {
            HypercrownConfig.CROWN_PASSIVE_LIMIT.set(4);
            CrownHelper.data(player).lastPvpTick = -10_000;
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /** Each Crown Upgrader is crafted from the tier below; the first from plain materials. */
    @GameTest(template = "test_floor", batch = "crown_powers")
    public static void upgraderRecipesClimbTheTiers(GameTestHelper helper) {
        var recipes = helper.getLevel().getRecipeManager();
        for (int tier = 1; tier <= 3; tier++) {
            ResourceLocation id = HypercrownMod.id("crown_upgrader_" + tier);
            RecipeHolder<?> holder = recipes.byKey(id).orElse(null);
            helper.assertTrue(holder != null && holder.value() instanceof CraftingRecipe, "no crafting recipe for Crown Upgrader " + tier);
            CraftingRecipe recipe = (CraftingRecipe) holder.value();
            helper.assertTrue(recipe.getResultItem(helper.getLevel().registryAccess()).is(ModRegistries.upgrader(tier)), "recipe " + id + " makes something else");
            boolean takesLower = false;
            for (Ingredient ingredient : recipe.getIngredients())
                if (tier > 1 && ingredient.test(new ItemStack(ModRegistries.upgrader(tier - 1)))) takesLower = true;
            helper.assertTrue(tier == 1 || takesLower, "Crown Upgrader " + tier + " is not crafted from the tier below");
        }
        helper.succeed();
    }
}
