package com.hooman.hypercrown.crown;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.ActiveAbilities;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.item.GlaciateItem;
import com.hooman.hypercrown.item.PermafrostBowItem;
import com.hooman.hypercrown.network.CrownGemPayload;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * The Hyperswap Module ({@link Hyperswap}): set into a crown from the inventory, once; its keys take unlocked moves of the
 * crown's gems, each on one key, not mid-fight; switched to, only those moves work, each from the cooldown it has anywhere,
 * and the aura worn is the gem's whose move was used last; it goes with the crown; and its recipe.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class HyperswapTests {
    private HyperswapTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        player.getInventory().clearContent();
        CrownHelper.data(player).lastPvpTick = -10_000;
        return player;
    }

    /** Set in from the inventory, once; its keys take the crown's unlocked moves, each on one key, and not in a fight. */
    @GameTest(template = "test_floor", batch = "hyperswap")
    public static void moduleInstallsAndTakesMovesOnItsKeys(GameTestHelper helper) {
        ServerPlayer player = player(helper, "swapper");
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.FROST_TOPAZ, false);
        CrownGems.add(crown, CatastropheGem.VOID_EMERALD, false);
        CrownMoves.setUnlocked(crown, CatastropheGem.FROST_TOPAZ, CrownMoves.COUNT - 1);
        player.setItemSlot(EquipmentSlot.HEAD, crown);

        // Nothing to set in: refused. One in the inventory: set in and spent. A second: refused, kept.
        helper.assertTrue(CrownPowers.install(player) == CrownPowers.Result.NO_MODULE, "a module was set in from nothing");
        helper.assertFalse(Hyperswap.installed(crown), "the crown has a module it was never given");
        helper.assertTrue(CrownPowers.assign(player, 0, Ability.PERMAFROST) == CrownPowers.Result.NOT_INSTALLED, "keys were set without the module");
        player.getInventory().add(new ItemStack(ModRegistries.HYPERSWAP_MODULE.get()));
        player.getInventory().add(new ItemStack(ModRegistries.HYPERSWAP_MODULE.get()));
        helper.assertTrue(CrownPowers.install(player) == CrownPowers.Result.DONE, "the module wasn't set in");
        helper.assertTrue(Hyperswap.installed(crown), "the crown has no module after it was set in");
        helper.assertTrue(player.getInventory().countItem(ModRegistries.HYPERSWAP_MODULE.get()) == 1, "setting it in didn't spend one module");
        helper.assertTrue(CrownPowers.install(player) == CrownPowers.Result.INSTALLED, "a second module went into the crown");
        helper.assertTrue(player.getInventory().countItem(ModRegistries.HYPERSWAP_MODULE.get()) == 1, "a refused module was spent");

        // Its keys: unlocked moves of the crown's gems only.
        helper.assertTrue(CrownPowers.assign(player, 0, Ability.PERMAFROST) == CrownPowers.Result.DONE, "the Permafrost Bow wasn't put on a key");
        helper.assertTrue(CrownPowers.assign(player, 1, Ability.BLINK) == CrownPowers.Result.DONE, "Blink wasn't put on a key");
        helper.assertTrue(CrownPowers.assign(player, 2, Ability.BLACK_HOLE) == CrownPowers.Result.NOT_ASSIGNABLE, "a locked move went on a key");
        helper.assertTrue(CrownPowers.assign(player, 2, Ability.TRUE_ORBITAL) == CrownPowers.Result.NOT_ASSIGNABLE, "a move of a gem not in the crown went on a key");
        helper.assertTrue(CrownPowers.assign(player, 2, Ability.HYPERSTEP) == CrownPowers.Result.NOT_ASSIGNABLE, "a Crown of Tactics move went on a key");
        helper.assertTrue(CrownPowers.assign(player, 4, Ability.GLACIATE) == CrownPowers.Result.NOT_ASSIGNABLE, "a fifth key was filled");
        helper.assertTrue(Hyperswap.key(crown, 0) == Ability.PERMAFROST && Hyperswap.key(crown, 1) == Ability.BLINK
                && Hyperswap.key(crown, 2) == null, "the keys aren't as set");
        // A move is on one key at most: put on another, it leaves the first.
        CrownPowers.assign(player, 3, Ability.PERMAFROST);
        helper.assertTrue(Hyperswap.key(crown, 3) == Ability.PERMAFROST && Hyperswap.key(crown, 0) == null, "a move was on two keys");
        CrownPowers.assign(player, 0, Ability.PERMAFROST);
        CrownPowers.assign(player, 3, null);
        helper.assertTrue(Hyperswap.key(crown, 0) == Ability.PERMAFROST && Hyperswap.key(crown, 3) == null, "a key wasn't moved or cleared");
        // Not in a fight.
        CrownHelper.data(player).lastPvpTick = CrownHelper.serverTime(player);
        helper.assertTrue(CrownPowers.assign(player, 2, Ability.GLACIATE) == CrownPowers.Result.IN_FIGHT, "the keys changed in a fight");
        helper.assertTrue(Hyperswap.key(crown, 2) == null, "a key refused in a fight was set");
        helper.succeed();
    }

    /**
     * Switched to the Hyperswap slot, its keys' moves work and no others; a move's cooldown is the same there and on its
     * gem; the aura is the gem's whose move was used last; switching to a gem leaves it; it goes with the crown.
     */
    @GameTest(template = "test_floor", batch = "hyperswap")
    public static void hyperswapSlotUsesMovesOfSeveralGems(GameTestHelper helper) {
        ServerPlayer player = player(helper, "multitasker");
        ServerPlayer other = player(helper, "heir");
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.FROST_TOPAZ, false);
        CrownGems.add(crown, CatastropheGem.VOID_EMERALD, false);
        CrownMoves.unlockAll(crown);
        player.setItemSlot(EquipmentSlot.HEAD, crown);
        CrownPlayerData data = CrownHelper.data(player);
        for (Ability ability : new Ability[]{Ability.PERMAFROST, Ability.BLINK, Ability.GLACIATE}) data.startCooldown(ability, 0, 0);

        // Without the module there is no slot to switch to.
        helper.assertFalse(CrownGemPayload.apply(player, new CrownGemPayload(CrownGemPayload.HYPERSWAP, 0, 0)), "switched to a slot the crown hasn't got");
        helper.assertTrue(CrownGems.step(crown, 1).gem() == CatastropheGem.VOID_EMERALD && CrownGems.step(crown, 2).gem() == CatastropheGem.FROST_TOPAZ,
                "the gem bar went past its gems without a module");
        Hyperswap.install(crown);
        helper.assertTrue(CrownGems.step(crown, 2) == null, "the Hyperswap slot isn't after the gems");
        CrownPowers.assign(player, 0, Ability.PERMAFROST);
        CrownPowers.assign(player, 1, Ability.BLINK);
        helper.assertTrue(CrownGemPayload.apply(player, new CrownGemPayload(CrownGemPayload.HYPERSWAP, 0, 0)), "didn't switch to the Hyperswap slot");
        helper.assertTrue(Hyperswap.on(crown) && CrownGems.activeIndex(crown) == 2, "not on the Hyperswap slot after the gems");
        helper.assertTrue(Hyperswap.moveOn(crown, 1) == Ability.BLINK && Hyperswap.moveOn(crown, 2) == null, "the keys aren't the slot's");
        // Before any use, the aura is the first key's gem.
        helper.assertTrue(CrownGems.active(crown).gem() == CatastropheGem.FROST_TOPAZ, "the aura isn't the first key's gem before a use");
        helper.assertTrue(CrownHelper.onActiveGem(player, Ability.PERMAFROST) && CrownHelper.onActiveGem(player, Ability.BLINK),
                "the keys' moves of two gems aren't both on the crown's keys");
        helper.assertFalse(CrownHelper.onActiveGem(player, Ability.GLACIATE), "a move not on the slot's keys is on them");

        // A move not on its keys does nothing; the Frost Topaz's bow and the Void Emerald's Blink both work.
        ActiveAbilities.handle(player, Ability.GLACIATE, false, false);
        helper.assertFalse(player.getMainHandItem().getItem() instanceof GlaciateItem, "a move not on the slot's keys was used");
        // (A stand-in player doesn't really move when teleported: that Blink went off shows in its cooldown.)
        ActiveAbilities.handle(player, Ability.BLINK, false, false);
        helper.assertTrue(data.remaining(Ability.BLINK, CrownHelper.serverTime(player)) > 0, "Blink wasn't used from the Hyperswap slot");
        helper.assertTrue(CrownGems.active(crown).gem() == CatastropheGem.VOID_EMERALD, "the aura didn't follow the Void Emerald's move");
        ActiveAbilities.handle(player, Ability.PERMAFROST, false, false);
        helper.assertTrue(player.getMainHandItem().getItem() instanceof PermafrostBowItem, "the bow wasn't made from the Hyperswap slot");
        helper.assertTrue(CrownGems.active(crown).gem() == CatastropheGem.FROST_TOPAZ, "the aura didn't follow the Frost Topaz's move");

        // On the Void Emerald itself Blink is still cooling down: one cooldown.
        helper.assertTrue(CrownGemPayload.apply(player, new CrownGemPayload(CrownGemPayload.SELECT, CatastropheGem.VOID_EMERALD.ordinal(), 0)),
                "didn't switch from the Hyperswap slot to a gem");
        helper.assertFalse(Hyperswap.on(crown), "still on the Hyperswap slot after switching to a gem");
        helper.assertFalse(CrownHelper.onActiveGem(player, Ability.PERMAFROST), "the slot's keys still worked on a gem");
        helper.assertTrue(CrownHelper.onActiveGem(player, Ability.BLINK) && data.remaining(Ability.BLINK, CrownHelper.serverTime(player)) > 0,
                "Blink's cooldown wasn't the same on its gem");
        // Switching to the gem whose aura was worn on the slot still switches.
        helper.assertTrue(CrownGemPayload.apply(player, new CrownGemPayload(CrownGemPayload.HYPERSWAP, 0, 0)), "didn't switch back to the slot");
        helper.assertTrue(CrownGemPayload.apply(player, new CrownGemPayload(CrownGemPayload.SELECT, CatastropheGem.FROST_TOPAZ.ordinal(), 0))
                && !Hyperswap.on(crown), "switching to the aura's own gem didn't leave the slot");

        // It goes with the crown.
        CrownGemPayload.apply(player, new CrownGemPayload(CrownGemPayload.HYPERSWAP, 0, 0));
        ItemStack moved = crown.copy();
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        other.setItemSlot(EquipmentSlot.HEAD, moved);
        helper.assertTrue(Hyperswap.on(moved) && Hyperswap.key(moved, 1) == Ability.BLINK && CrownHelper.onActiveGem(other, Ability.BLINK),
                "the module and its keys didn't go with the crown");
        helper.succeed();
    }

    /** The module's recipe: a Nether Star, Netherite Ingots, Diamond Blocks and Echo Shards. */
    @GameTest(template = "test_floor", batch = "hyperswap")
    public static void moduleRecipe(GameTestHelper helper) {
        ResourceLocation id = HypercrownMod.id("hyperswap_module");
        RecipeHolder<?> holder = helper.getLevel().getRecipeManager().byKey(id).orElse(null);
        helper.assertTrue(holder != null && holder.value() instanceof CraftingRecipe, "no crafting recipe for the Hyperswap Module");
        CraftingRecipe recipe = (CraftingRecipe) holder.value();
        helper.assertTrue(recipe.getResultItem(helper.getLevel().registryAccess()).is(ModRegistries.HYPERSWAP_MODULE.get()), "the recipe makes something else");
        int star = 0, netherite = 0, diamond = 0, echo = 0;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient.test(new ItemStack(Items.NETHER_STAR))) star++;
            if (ingredient.test(new ItemStack(Items.NETHERITE_INGOT))) netherite++;
            if (ingredient.test(new ItemStack(Items.DIAMOND_BLOCK))) diamond++;
            if (ingredient.test(new ItemStack(Items.ECHO_SHARD))) echo++;
        }
        helper.assertTrue(star == 1 && netherite == 4 && diamond == 2 && echo == 2,
                "the recipe isn't 1 star, 4 netherite, 2 diamond blocks, 2 echo shards: " + star + " " + netherite + " " + diamond + " " + echo);
        helper.succeed();
    }
}
