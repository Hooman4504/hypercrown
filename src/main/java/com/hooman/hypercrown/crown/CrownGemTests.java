package com.hooman.hypercrown.crown;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.ActiveAbilities;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.network.CrownStylePayload;
import com.hooman.hypercrown.network.GemActivationPayload;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * The gem-set Hypercrown: every power comes from a gem, sockets and resonance follow their rules, abilities do what
 * they say at the crown's strength, the recipes exist, and the crown's looks never change what it does.
 *
 * Test players are FakePlayers: they can't be hurt and teleporting one does nothing, so abilities are checked by
 * what they do to others. Tests that need room stand high above the walled-in test floor.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class CrownGemTests {
    private CrownGemTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name, int height) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, height, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0); // facing south, along +Z
        player.setHealth(player.getMaxHealth());
        player.getInventory().clearContent();
        return player;
    }

    private static ItemStack crown(CatastropheGem... gems) {
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        for (CatastropheGem gem : gems) CrownGems.add(crown, gem, false);
        return crown;
    }

    private static Husk husk(GameTestHelper helper, ServerPlayer player, double ahead) {
        Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(2, 1, 1));
        husk.moveTo(player.getX(), player.getY(), player.getZ() + ahead, 180, 0);
        husk.setNoGravity(true);
        return husk;
    }

    /** Every Hypercrown ability comes from exactly one gem, and each gem brings one active and at least one passive. */
    @GameTest(template = "test_floor")
    public static void everyCrownPowerHasItsGem(GameTestHelper helper) {
        for (Ability ability : Ability.values())
            helper.assertTrue(ability.tactical() == (CrownGems.source(ability) == null), ability + " is not a tactical ability and has no gem, or is one and has");
        java.util.Set<Ability> seen = new java.util.HashSet<>();
        for (CatastropheGem gem : CatastropheGem.values()) {
            CrownGems.Grant grant = CrownGems.grant(gem);
            helper.assertTrue(grant != null && grant.active().active && !grant.passives().isEmpty(), gem + " does not give an active and a passive");
            helper.assertTrue(seen.add(grant.active()), grant.active() + " comes from two gems");
            for (Ability passive : grant.passives()) helper.assertTrue(!passive.active && seen.add(passive), passive + " is not a passive, or comes from two gems");
        }
        helper.assertTrue(Math.abs(CrownGems.resonance(1) - 0.55) < 1e-9 && CrownGems.resonance(10) == 1.0 && CrownGems.resonance(0) == 0,
                "resonance is not 55% with one gem and 100% with ten");
        helper.succeed();
    }

    /** A bare crown does nothing; each gem set in it brings its own powers; sockets fill up; an awakened copy is inert. */
    @GameTest(template = "test_floor")
    public static void crownGainsPowersGemByGem(GameTestHelper helper) {
        ServerPlayer player = player(helper, "crown_gems", 1);
        ItemStack crown = crown();
        try {
            player.setItemSlot(EquipmentSlot.HEAD, crown);
            helper.assertFalse(CrownHelper.has(player, Ability.FLIGHT) || CrownHelper.has(player, Ability.STAR_WHEEL), "a crown with no gems has powers");
            helper.assertTrue(CrownHelper.power(player) == 0, "a crown with no gems has strength");

            CrownGems.add(crown, CatastropheGem.CELESTIAL_SAPPHIRE, false);
            helper.assertTrue(CrownHelper.has(player, Ability.FLIGHT) && CrownHelper.has(player, Ability.STAR_WHEEL), "the Celestial Sapphire's powers are missing");
            helper.assertFalse(CrownHelper.has(player, Ability.BLINK) || CrownHelper.has(player, Ability.DAMAGE_REDUCTION), "a gem gave another gem's powers");
            helper.assertTrue(Math.abs(CrownHelper.power(player) - 0.55 * HypercrownConfig.POWER_SCALE.get()) < 1e-9, "one gem is not 55% strength");
            helper.assertTrue("message.hypercrown.crown.gem_already_set".equals(CrownGems.refusal(crown, CatastropheGem.CELESTIAL_SAPPHIRE)), "a gem could be set twice");

            int sockets = HypercrownConfig.UNAWAKENED_SOCKETS.get();
            for (CatastropheGem gem : CatastropheGem.values()) {
                if (CrownGems.count(crown) >= sockets) break;
                if (CrownGems.refusal(crown, gem) == null) CrownGems.add(crown, gem, false);
            }
            helper.assertTrue(CrownGems.count(crown) == sockets, "the crafted crown did not fill its " + sockets + " sockets");
            helper.assertTrue("message.hypercrown.crown.sockets_full_unawakened".equals(CrownGems.refusal(crown, CatastropheGem.TIME_QUARTZ)),
                    "a crafted crown took more gems than it has sockets");

            // Awakened, it has all ten sockets; but a crown carrying a record that isn't the world's is inert.
            crown.set(ModRegistries.OWNER.get(), new CrownOwner(player.getUUID(), "crown_gems"));
            crown.set(ModRegistries.CROWN_ID.get(), UUID.randomUUID());
            helper.assertTrue(CrownGems.capacity(crown) == CatastropheGem.values().length, "an awakened crown does not have all ten sockets");
            helper.assertFalse(CrownHelper.has(player, Ability.FLIGHT), "a crown with a record that is not the world's still works");
        } finally {
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /** Setting a gem in a worn crown asks twice, then sets it and consumes the gem; the crown held in the other hand needs no asking. */
    @GameTest(template = "test_floor", batch = "gem_binding")
    public static void gemsAreSetInTheCrown(GameTestHelper helper) {
        ServerPlayer player = player(helper, "crown_setter", 1);
        CatastropheGem gem = CatastropheGem.FROST_TOPAZ;
        var request = new GemActivationPayload(gem.ordinal(), false, false, true);
        try {
            ItemStack worn = crown();
            player.setItemSlot(EquipmentSlot.HEAD, worn);
            ItemStack stack = gem.stack();
            player.setItemSlot(EquipmentSlot.MAINHAND, stack);
            GemActivationHandler.activate(player, request);
            helper.assertTrue(CrownGems.count(worn) == 0 && stack.getCount() == 1, "a gem was set in a worn crown without being asked twice");
            GemActivationHandler.activate(player, request);
            helper.assertTrue(CrownGems.has(worn, gem) && stack.isEmpty(), "the second use did not set the gem and consume it");
            helper.assertTrue(CrownHelper.has(player, Ability.PERMAFROST) && CrownHelper.has(player, Ability.STATUS_IMMUNITY), "the gem's powers did not arrive");

            // A second gem of the same kind is refused, and nothing is consumed.
            ItemStack again = gem.stack();
            player.setItemSlot(EquipmentSlot.MAINHAND, again);
            GemActivationHandler.activate(player, request);
            GemActivationHandler.activate(player, request);
            helper.assertTrue(CrownGems.count(worn) == 1 && again.getCount() == 1, "the same gem was set twice");

            // From the main hand into a crown held in the other: no second asking.
            ItemStack held = crown();
            ItemStack third = gem.stack();
            player.setItemSlot(EquipmentSlot.MAINHAND, third);
            player.setItemSlot(EquipmentSlot.OFFHAND, held);
            GemActivationHandler.activate(player, request);
            helper.assertTrue(CrownGems.has(held, gem) && third.isEmpty(), "a gem was not set in the crown held in the other hand");
        } finally {
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            CrownHelper.data(player).crownSocketConfirm = -1;
        }
        helper.succeed();
    }

    /** Abilities hurt what they should by the crown's strength, start their cooldowns, and need their gem. */
    @GameTest(template = "test_floor", batch = "crown_abilities", timeoutTicks = 200)
    public static void crownAbilitiesWorkAtTheCrownsStrength(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = player(helper, "crown_caster", 60);
        CrownPlayerData data = CrownHelper.data(player);
        List<Husk> husks = new java.util.ArrayList<>();
        try {
            ItemStack crown = crown(CatastropheGem.APOCALYPTIC_RUBY, CatastropheGem.FROST_TOPAZ, CatastropheGem.THUNDER_DIAMOND);
            player.setItemSlot(EquipmentSlot.HEAD, crown);
            double power = CrownHelper.power(player);
            helper.assertTrue(Math.abs(power - 0.65 * HypercrownConfig.POWER_SCALE.get()) < 1e-9, "three gems are not 65% strength");

            // Backblast: a tap (press and let go at once) fires the jet behind the wearer, which hurts what stands there,
            // and starts the cooldown; the wearer's next landing is forgiven.
            Husk near = husk(helper, player, -2);
            husks.add(near);
            near.setHealth(near.getMaxHealth());
            float before = near.getHealth();
            ActiveAbilities.handle(player, Ability.BACKBLAST, false, false);
            helper.assertTrue(data.remaining(Ability.BACKBLAST, CrownHelper.serverTime(player)) <= 0, "Backblast fired on the press, not the release");
            ActiveAbilities.handle(player, Ability.BACKBLAST, false, true);
            float lost = before - near.getHealth();
            helper.assertTrue(lost > 0 && lost <= com.hooman.hypercrown.ability.RubyMoves.BACKBLAST_DAMAGE_MIN * power + 0.01,
                    "a tapped Backblast took " + lost + " from a husk behind the wearer");
            helper.assertTrue(data.remaining(Ability.BACKBLAST, CrownHelper.serverTime(player)) > 0, "Backblast started no cooldown");
            helper.assertTrue(com.hooman.hypercrown.ability.RubyMoves.protectedLanding(player), "Backblast's launch did not forgive the landing");
            near.discard();

            // The Permafrost Bow: only once the crown is switched to its gem. A heavy shot's arrow hurts by the crown's
            // strength, freezes and slows, capped at Slowness III.
            Husk cold = husk(helper, player, 3);
            husks.add(cold);
            before = cold.getHealth();
            ActiveAbilities.handle(player, Ability.PERMAFROST, false, false);
            helper.assertTrue(!com.hooman.hypercrown.ability.PermafrostBow.out(player) && data.remaining(Ability.PERMAFROST, CrownHelper.serverTime(player)) == 0,
                    "the Permafrost Bow was made while the crown was switched to another gem");
            CrownGems.select(crown, CatastropheGem.FROST_TOPAZ);
            ActiveAbilities.handle(player, Ability.PERMAFROST, false, false);
            helper.assertTrue(com.hooman.hypercrown.ability.PermafrostBow.out(player), "the Permafrost Bow was not made");
            var heavy = com.hooman.hypercrown.ability.PermafrostBow.Shot.HEAVY;
            com.hooman.hypercrown.ability.PermafrostBow.hit(new com.hooman.hypercrown.entity.FrostArrow(level, player, heavy, 1), player, cold, heavy, 1);
            float chilled = before - cold.getHealth();
            helper.assertTrue(chilled > 0 && chilled <= CrownTuning.BOW_DAMAGE[1] * power + 0.01, "the Permafrost Bow's heavy shot took " + chilled);
            var slow = cold.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            helper.assertTrue(slow != null && slow.getAmplifier() == 2, "the Permafrost Bow's heavy shot did not slow to Slowness III");
            helper.assertTrue(cold.getTicksFrozen() >= cold.getTicksRequiredToFreeze(), "the Permafrost Bow's arrow did not freeze");
            com.hooman.hypercrown.ability.PermafrostBow.end(player, com.hooman.hypercrown.ability.PermafrostBow.End.LET_GO);
            cold.discard();

            // Lightning Rush: whoever is in the way of the dash is hit.
            Husk struck = husk(helper, player, 6);
            husks.add(struck);
            before = struck.getHealth();
            CrownGems.select(crown, CatastropheGem.THUNDER_DIAMOND);
            ActiveAbilities.handle(player, Ability.LIGHTNING_RUSH, false, false);
            helper.assertTrue(struck.getHealth() < before, "Lightning Rush did not hit a husk in its way");
            struck.discard();

            // An ability whose gem isn't in the crown does nothing.
            Husk safe = husk(helper, player, 2);
            husks.add(safe);
            before = safe.getHealth();
            ActiveAbilities.handle(player, Ability.TIME_SNARE, false, false);
            ActiveAbilities.handle(player, Ability.ENERGY_BEAM, false, false);
            ActiveAbilities.handle(player, Ability.ENERGY_BEAM, false, true);
            helper.assertTrue(safe.getHealth() == before && !safe.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "an ability worked without its gem");

            // An enhanced gem's ability recovers faster.
            ItemStack enhanced = new ItemStack(ModRegistries.HYPERCROWN.get());
            CrownGems.add(enhanced, CatastropheGem.APOCALYPTIC_RUBY, true);
            int plain = ActiveAbilities.cooldown(player, Ability.BACKBLAST);
            player.setItemSlot(EquipmentSlot.HEAD, enhanced);
            helper.assertTrue(ActiveAbilities.cooldown(player, Ability.BACKBLAST) == Math.round(plain * 0.8), "an enhanced gem did not shorten its ability's cooldown");
        } finally {
            husks.forEach(Husk::discard);
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
        }
        helper.succeed();
    }

    /**
     * The crown is switched to one gem at a time, in an order its wearer sets: switching and moving only take gems in the
     * crown, never change which it holds, and a packet for one it lacks does nothing. Each gem has four moves, its first
     * the ability it always gave.
     */
    @GameTest(template = "test_floor")
    public static void crownSwitchesAndOrdersItsGems(GameTestHelper helper) {
        ServerPlayer player = player(helper, "crown_switcher", 1);
        try {
            ItemStack crown = crown(CatastropheGem.CELESTIAL_SAPPHIRE, CatastropheGem.VOID_EMERALD, CatastropheGem.TIME_QUARTZ);
            player.setItemSlot(EquipmentSlot.HEAD, crown);
            helper.assertTrue(CrownGems.active(crown).gem() == CatastropheGem.CELESTIAL_SAPPHIRE, "a crown is not first switched to its first gem");
            helper.assertTrue(CrownHelper.onActiveGem(player, Ability.STAR_WHEEL) && !CrownHelper.onActiveGem(player, Ability.BLINK),
                    "the moves on the crown's keys are not the active gem's");
            helper.assertTrue(CrownHelper.has(player, Ability.INVINCIBILITY_FRAMES), "another gem's passive stopped while the crown was switched away");

            var select = new com.hooman.hypercrown.network.CrownGemPayload(com.hooman.hypercrown.network.CrownGemPayload.SELECT, CatastropheGem.VOID_EMERALD.ordinal(), 0);
            helper.assertTrue(com.hooman.hypercrown.network.CrownGemPayload.apply(player, select) && CrownGems.active(crown).gem() == CatastropheGem.VOID_EMERALD,
                    "switching to a gem in the crown did nothing");
            var missing = new com.hooman.hypercrown.network.CrownGemPayload(com.hooman.hypercrown.network.CrownGemPayload.SELECT, CatastropheGem.SOLAR_OPAL.ordinal(), 0);
            helper.assertFalse(com.hooman.hypercrown.network.CrownGemPayload.apply(player, missing), "the crown switched to a gem it doesn't hold");
            var garbage = new com.hooman.hypercrown.network.CrownGemPayload(7, 99, -3);
            helper.assertFalse(com.hooman.hypercrown.network.CrownGemPayload.apply(player, garbage), "a malformed packet changed the crown");
            helper.assertTrue(CrownGems.active(crown).gem() == CatastropheGem.VOID_EMERALD, "a refused switch changed the active gem");

            // Moving: the last gem to the front, then past either end (clamped).
            var move = new com.hooman.hypercrown.network.CrownGemPayload(com.hooman.hypercrown.network.CrownGemPayload.MOVE, CatastropheGem.TIME_QUARTZ.ordinal(), 0);
            helper.assertTrue(com.hooman.hypercrown.network.CrownGemPayload.apply(player, move), "moving a gem did nothing");
            List<CatastropheGem> order = CrownGems.of(crown).stream().map(CrownGems.Socketed::gem).toList();
            helper.assertTrue(order.equals(List.of(CatastropheGem.TIME_QUARTZ, CatastropheGem.CELESTIAL_SAPPHIRE, CatastropheGem.VOID_EMERALD)),
                    "the gem did not move to the front: " + order);
            CrownGems.move(crown, CatastropheGem.TIME_QUARTZ, 99);
            helper.assertTrue(CrownGems.of(crown).get(2).gem() == CatastropheGem.TIME_QUARTZ && CrownGems.count(crown) == 3, "a move past the end lost or added a gem");
            helper.assertTrue(CrownGems.active(crown).gem() == CatastropheGem.VOID_EMERALD && CrownGems.activeIndex(crown) == 1,
                    "moving gems changed which one the crown is switched to");
            helper.assertTrue(CrownGems.step(crown, 1).gem() == CatastropheGem.TIME_QUARTZ && CrownGems.step(crown, 2).gem() == CatastropheGem.CELESTIAL_SAPPHIRE,
                    "stepping through the gems does not follow the crown's order round");

            // Four moves a gem: the first is its ability; of the rest, only those made so far.
            for (CatastropheGem gem : CatastropheGem.values()) {
                helper.assertTrue(CrownMoves.move(gem, 0) == CrownGems.grant(gem).active(), gem + "'s first move is not its crown ability");
                for (int i = 1; i < CrownMoves.COUNT; i++) {
                    Ability expected = gem == CatastropheGem.SHADOW_AMETHYST && i == 1 ? Ability.SHADOWSTALK
                            : gem == CatastropheGem.SHADOW_AMETHYST && i == 2 ? Ability.SHADOW_SUMMON
                            : gem == CatastropheGem.SHADOW_AMETHYST && i == 3 ? Ability.REAP
                            : gem == CatastropheGem.VOID_EMERALD && i == 1 ? Ability.BLACK_HOLE
                            : gem == CatastropheGem.VOID_EMERALD && i == 2 ? Ability.POCKET_DIMENSION
                            : gem == CatastropheGem.VOID_EMERALD && i == 3 ? Ability.HYPERWARP
                            : gem == CatastropheGem.CELESTIAL_SAPPHIRE && i == 1 ? Ability.GUIDING_LIGHT
                            : gem == CatastropheGem.CELESTIAL_SAPPHIRE && i == 2 ? Ability.SHOOTING_STAR
                            : gem == CatastropheGem.CELESTIAL_SAPPHIRE && i == 3 ? Ability.TRUE_ORBITAL
                            : gem == CatastropheGem.FROST_TOPAZ && i == 1 ? Ability.ZERO_HOOK
                            : gem == CatastropheGem.FROST_TOPAZ && i == 2 ? Ability.GLACIATE
                            : gem == CatastropheGem.FROST_TOPAZ && i == 3 ? Ability.WHITEOUT
                            : gem == CatastropheGem.APOCALYPTIC_RUBY && i == 1 ? Ability.THIRD_LAW
                            : gem == CatastropheGem.APOCALYPTIC_RUBY && i == 2 ? Ability.LIFTOFF
                            : gem == CatastropheGem.APOCALYPTIC_RUBY && i == 3 ? Ability.ATOMIC
                            : gem == CatastropheGem.THUNDER_DIAMOND && i == 1 ? Ability.ENERGY_BEAM
                            : gem == CatastropheGem.THUNDER_DIAMOND && i == 2 ? Ability.SPEEDBLITZ
                            : gem == CatastropheGem.THUNDER_DIAMOND && i == 3 ? Ability.OVERDRIVE : null;
                    helper.assertTrue(CrownMoves.move(gem, i) == expected, gem + "'s move " + (i + 1) + " is " + CrownMoves.move(gem, i));
                }
                helper.assertTrue(CrownMoves.slotOf(CrownGems.grant(gem).active()) == 0, gem + "'s ability is not on the first move key");
            }

            // Not worn: nothing to switch.
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            helper.assertFalse(com.hooman.hypercrown.network.CrownGemPayload.apply(player, select), "a crown that isn't worn was switched");
        } finally {
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /**
     * While a Hypercrown is worn, the catastrophe gems its wearer carries do nothing of their own (no passive, ability or
     * ultimate), though gems can still be set in the crown; the Crown of Tactics leaves gems alone.
     */
    @GameTest(template = "test_floor", batch = "gem_binding")
    public static void wornCrownSealsCarriedGems(GameTestHelper helper) {
        ServerPlayer player = player(helper, "crown_sealed", 1);
        CatastropheGem gem = CatastropheGem.WIND_SAPPHIRE;
        try {
            ItemStack offhand = gem.stack();
            offhand.set(ModRegistries.OWNER.get(), new CrownOwner(player.getUUID(), "crown_sealed"));
            player.setItemSlot(EquipmentSlot.OFFHAND, offhand);
            helper.assertTrue(com.hooman.hypercrown.gem.GemPowers.passive(player) != null, "a bound gem in the offhand has no passive without a crown");

            player.setItemSlot(EquipmentSlot.HEAD, crown(CatastropheGem.FROST_TOPAZ));
            helper.assertTrue(CrownHelper.sealsGems(player), "a worn Hypercrown does not hold the gems' power");
            helper.assertTrue(com.hooman.hypercrown.gem.GemPowers.passive(player) == null, "a carried gem's passive works under a Hypercrown");
            helper.assertTrue("message.hypercrown.gem.crowned".equals(com.hooman.hypercrown.gem.GemPowers.abilityRefusal(player, com.hooman.hypercrown.gem.GemPowers.offhand(player))),
                    "a carried gem's ability works under a Hypercrown");
            CrownPlayerData data = CrownHelper.data(player);
            long now = CrownHelper.serverTime(player);
            data.startGemCooldown(gem.id(), now, 0);
            GemActivationHandler.activate(player, new GemActivationPayload(gem.ordinal(), true, false, false));
            helper.assertTrue(data.gemRemaining(gem.id(), now) == 0, "a carried gem's ultimate went off under a Hypercrown");

            // Setting a gem in the worn crown still works.
            ItemStack setting = CatastropheGem.SOLAR_OPAL.stack();
            player.setItemSlot(EquipmentSlot.MAINHAND, setting);
            var request = new GemActivationPayload(CatastropheGem.SOLAR_OPAL.ordinal(), false, false, true);
            GemActivationHandler.activate(player, request);
            GemActivationHandler.activate(player, request);
            helper.assertTrue(CrownGems.has(CrownHelper.wornCrown(player), CatastropheGem.SOLAR_OPAL), "a gem could not be set in the crown that seals gems");

            // The Crown of Tactics doesn't.
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModRegistries.TACTICAL_CROWN.get()));
            helper.assertTrue(!CrownHelper.sealsGems(player) && com.hooman.hypercrown.gem.GemPowers.passive(player) != null, "the Crown of Tactics sealed a gem");
        } finally {
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            CrownHelper.data(player).crownSocketConfirm = -1;
            CrownHelper.data(player).resetGemCooldowns();
        }
        helper.succeed();
    }

    /** The Hypercrown takes an armor trim at a smithing table, keeping everything else it carries. */
    @GameTest(template = "test_floor")
    public static void crownTakesATrim(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack crown = crown(CatastropheGem.TECTONIC_JADE);
        helper.assertTrue(crown.is(net.minecraft.tags.ItemTags.TRIMMABLE_ARMOR), "the Hypercrown is not trimmable armor");
        var input = new net.minecraft.world.item.crafting.SmithingRecipeInput(new ItemStack(Items.SILENCE_ARMOR_TRIM_SMITHING_TEMPLATE), crown,
                new ItemStack(Items.NETHERITE_INGOT));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMITHING, input, level);
        helper.assertTrue(recipe.isPresent(), "no smithing recipe trims the Hypercrown");
        ItemStack trimmed = recipe.get().value().assemble(input, level.registryAccess());
        var trim = trimmed.get(net.minecraft.core.component.DataComponents.TRIM);
        helper.assertTrue(trimmed.is(ModRegistries.HYPERCROWN.get()) && trim != null, "the smithing table did not trim the Hypercrown");
        helper.assertTrue(CrownGems.has(trimmed, CatastropheGem.TECTONIC_JADE), "trimming the crown lost its gems");
        // On the netherite helmet it is dressed as, a netherite trim takes netherite armor's darker shade.
        helper.assertTrue(trim.outerTexture(ModRegistries.CROWN_MATERIAL).getPath().endsWith("netherite_darker"),
                "a netherite trim on the crown is not drawn as on netherite armor: " + trim.outerTexture(ModRegistries.CROWN_MATERIAL));
        helper.succeed();
    }

    /** The Energy Beam (the Thunder Diamond's second move) pierces what stands on its line, and what stands by its end takes a share. */
    @GameTest(template = "test_floor", batch = "crown_abilities", timeoutTicks = 200)
    public static void energyBeamPiercesAndBursts(GameTestHelper helper) {
        // A full charge is faked by starting it a charge's length ago, which needs the clock to be past that (on a server
        // that has only just started, this batch can run first): until then, wait.
        long clock = helper.getLevel().getServer().overworld().getGameTime();
        if (clock <= CrownTuning.BEAM_CHARGE_TICKS) {
            helper.runAfterDelay(CrownTuning.BEAM_CHARGE_TICKS + 1 - clock, () -> energyBeamPiercesAndBursts(helper));
            return;
        }
        ServerPlayer player = player(helper, "beam_caster", 90);
        CrownPlayerData data = CrownHelper.data(player);
        List<Husk> husks = new java.util.ArrayList<>();
        try {
            ItemStack thunder = crown(CatastropheGem.THUNDER_DIAMOND);
            CrownMoves.unlockAll(thunder);
            player.setItemSlot(EquipmentSlot.HEAD, thunder);
            double eye = player.getEyeHeight() - 1;
            Husk first = husk(helper, player, 5), second = husk(helper, player, 12);
            husks.add(first);
            husks.add(second);
            first.moveTo(first.getX(), player.getY() + eye, first.getZ());
            second.moveTo(second.getX(), player.getY() + eye, second.getZ());
            float a = first.getHealth(), b = second.getHealth();
            long now = CrownHelper.serverTime(player);
            data.beamChargeStart = now - CrownTuning.BEAM_CHARGE_TICKS; // as if held for a full charge
            ActiveAbilities.handle(player, Ability.ENERGY_BEAM, false, true);
            helper.assertTrue(first.getHealth() < a && second.getHealth() < b, "the beam did not pierce both husks on its line");
            helper.assertTrue(first.isOnFire(), "the beam did not ignite");
            helper.assertTrue(data.remaining(Ability.ENERGY_BEAM, now) > 0, "the beam started no cooldown");
        } finally {
            husks.forEach(Husk::discard);
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
        }
        helper.succeed();
    }

    /** The Apex Core is fused from the three boss drops, and the Hypercrown is crafted from it on a Crown of Tactics. */
    @GameTest(template = "test_floor")
    public static void crownRecipesExist(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var recipes = level.getRecipeManager();
        CraftingInput core = CraftingInput.of(3, 1, List.of(new ItemStack(Items.NETHER_STAR), new ItemStack(ModRegistries.ABYSSAL_EYE.get()),
                new ItemStack(ModRegistries.SCULK_HEART.get())));
        var fused = recipes.getRecipeFor(RecipeType.CRAFTING, core, level);
        helper.assertTrue(fused.isPresent() && fused.get().value().assemble(core, level.registryAccess()).is(ModRegistries.APEX_CORE.get()),
                "a Nether Star, an Abyssal Eye and a Sculk Heart do not make an Apex Core");
        ItemStack n = new ItemStack(Items.NETHERITE_INGOT), g = new ItemStack(Items.GOLD_BLOCK);
        CraftingInput crown = CraftingInput.of(3, 2, List.of(n, new ItemStack(ModRegistries.APEX_CORE.get()), n.copy(),
                g, new ItemStack(ModRegistries.TACTICAL_CROWN.get()), g.copy()));
        var crafted = recipes.getRecipeFor(RecipeType.CRAFTING, crown, level);
        helper.assertTrue(crafted.isPresent(), "the Hypercrown has no recipe");
        ItemStack result = crafted.get().value().assemble(crown, level.registryAccess());
        helper.assertTrue(result.is(ModRegistries.HYPERCROWN.get()) && !CrownGems.awakened(result) && CrownGems.count(result) == 0,
                "the crafted Hypercrown is not a bare, unawakened crown");
        helper.succeed();
    }

    /** The atelier changes only how the worn crown looks, whatever a client sends. */
    @GameTest(template = "test_floor")
    public static void crownStyleIsOnlyCosmetic(GameTestHelper helper) {
        ServerPlayer player = player(helper, "crown_stylist", 1);
        try {
            ItemStack crown = crown(CatastropheGem.WIND_SAPPHIRE);
            player.setItemSlot(EquipmentSlot.HEAD, crown);
            ItemStack before = crown.copy();
            CrownStylePayload.apply(player, new CrownStyle(99, -4, 7, 2, 0x12345678, CrownStyle.GEM_COLORS, false, 9, false));
            CrownStyle style = CrownStyle.of(crown);
            helper.assertTrue(style.skin() == 0 && style.halo() == 0 && style.aura() == 0 && style.beam() == 2 && style.primary() == 0x345678 && !style.glints()
                            && style.bladesKind() == CrownStyle.Blades.RING && !style.gemAura(),
                    "a style from the client was not forced into range: " + style);
            before.remove(ModRegistries.CROWN_STYLE.get());
            ItemStack after = crown.copy();
            after.remove(ModRegistries.CROWN_STYLE.get());
            helper.assertTrue(ItemStack.isSameItemSameComponents(before, after), "styling the crown changed something other than its style");
            helper.assertTrue(CrownGems.has(crown, CatastropheGem.WIND_SAPPHIRE) && CrownHelper.has(player, Ability.SPEED), "styling the crown changed its powers");

            // No crown worn: nothing happens, and nothing is created.
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
            CrownStylePayload.apply(player, CrownStyle.DEFAULT);
            helper.assertFalse(player.getItemBySlot(EquipmentSlot.HEAD).has(ModRegistries.CROWN_STYLE.get()), "a style was put on something that is not a Hypercrown");
        } finally {
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /** The awakened crown still needs its gems for its defenses, and the ward is the awakened crown's alone. */
    @GameTest(template = "test_floor", batch = "crown_contest")
    public static void wardBelongsToTheAwakenedCrown(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer wearer = player(helper, "ward_gems", 1);
        CrownWorldData world = CrownWorldData.get(level.getServer());
        world.reset();
        try {
            ItemStack crafted = crown(CatastropheGem.TECTONIC_JADE);
            wearer.setItemSlot(EquipmentSlot.HEAD, crafted);
            helper.assertTrue(CrownHelper.has(wearer, Ability.DAMAGE_REDUCTION), "a crafted crown's gem gave no damage reduction");
            helper.assertFalse(com.hooman.hypercrown.event.CrownWard.applies(wearer), "a crafted crown has a ward");

            UUID crownId = UUID.randomUUID();
            crafted.set(ModRegistries.OWNER.get(), new CrownOwner(wearer.getUUID(), "ward_gems"));
            crafted.set(ModRegistries.CROWN_ID.get(), crownId);
            world.recordUncountedForge(wearer.getUUID(), crownId);
            helper.assertTrue(com.hooman.hypercrown.event.CrownWard.applies(wearer), "the awakened crown has no ward");
            helper.assertTrue(CrownHelper.has(wearer, Ability.DAMAGE_REDUCTION) && !CrownHelper.has(wearer, Ability.INVINCIBILITY_FRAMES),
                    "awakening changed which powers the crown's gems give");
        } finally {
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            world.reset();
        }
        helper.succeed();
    }
}
