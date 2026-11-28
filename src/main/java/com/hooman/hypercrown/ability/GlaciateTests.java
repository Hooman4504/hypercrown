package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.CatastropheGem;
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
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Glaciate: making the ice and changing its form, the shield taking a blow, the hammer's smash and shockwave, the spear. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class GlaciateTests {
    private GlaciateTests() {}

    /** A crowned wearer on a stone floor {@code height} up (each test its own height: tests run side by side), holding a stick, an apple in the off hand. */
    private static ServerPlayer wearer(GameTestHelper helper, Vec3 at) {
        ServerLevel level = helper.getLevel();
        BlockPos base = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-3, -1, -2), base.offset(3, 3, 6)))
            level.setBlock(pos, pos.getY() == base.getY() - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        ServerPlayer wearer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "glaciate"));
        wearer.moveTo(at.x, at.y, at.z, 0, 0); // facing south
        wearer.setOnGround(true);
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        CrownGems.add(crown, CatastropheGem.FROST_TOPAZ, false);
        CrownMoves.unlockAll(crown);
        CrownGems.select(crown, CatastropheGem.FROST_TOPAZ);
        wearer.setItemSlot(EquipmentSlot.HEAD, crown);
        wearer.getInventory().selected = 0;
        wearer.getInventory().setItem(0, new ItemStack(Items.STICK));
        wearer.getInventory().setItem(Glaciate.OFFHAND, new ItemStack(Items.APPLE));
        CrownPlayerData data = CrownHelper.data(wearer);
        data.startCooldown(Ability.GLACIATE, 0, 0);
        data.glaciateForm = 0;
        data.glaciateStash = ItemStack.EMPTY;
        data.glaciateSlot = -1;
        data.lastPvpTick = -10_000;
        return wearer;
    }

    private static Vec3 spot(GameTestHelper helper, int height) {
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5)).add(0, height, 0);
        ChunkPos chunk = new ChunkPos(BlockPos.containing(at));
        helper.getLevel().setChunkForced(chunk.x, chunk.z, true);
        return at;
    }

    private static Husk husk(GameTestHelper helper, Vec3 at) {
        Husk husk = EntityType.HUSK.create(helper.getLevel());
        husk.moveTo(at.x, at.y, at.z, 180, 0);
        husk.goalSelector.removeAllGoals(goal -> true);
        husk.targetSelector.removeAllGoals(goal -> true);
        // Its chunk kept ticking: one over a chunk border from the test's own would never move.
        ChunkPos chunk = new ChunkPos(BlockPos.containing(at));
        helper.getLevel().setChunkForced(chunk.x, chunk.z, true);
        helper.getLevel().addFreshEntity(husk);
        return husk;
    }

    private static void press(ServerPlayer wearer) {
        ActiveAbilities.handle(wearer, Ability.GLACIATE, false, false);
    }

    @GameTest(template = "test_floor", batch = "glaciate_forms", timeoutTicks = 100)
    public static void glaciateMakesAndChangesForms(GameTestHelper helper) {
        helper.assertTrue(CrownMoves.move(CatastropheGem.FROST_TOPAZ, 2) == Ability.GLACIATE, "Glaciate is not the Frost Topaz's third move");
        ServerPlayer wearer = wearer(helper, spot(helper, 14));
        CrownPlayerData data = CrownHelper.data(wearer);
        var inv = wearer.getInventory();
        long now = CrownHelper.serverTime(wearer);
        press(wearer);
        helper.assertTrue(inv.getItem(0).is(ModRegistries.ICE_HAMMER.get()), "the first making wasn't a hammer in the hand: " + inv.getItem(0));
        helper.assertTrue(data.glaciateStash.is(Items.STICK), "what was in the hand wasn't set aside: " + data.glaciateStash);
        helper.assertTrue(data.remaining(Ability.GLACIATE, now) == 0, "making the ice started the cooldown");
        press(wearer);
        helper.assertTrue(inv.getItem(0).is(ModRegistries.ICE_SPEAR.get()), "pressed again, the hammer didn't become a spear: " + inv.getItem(0));
        helper.assertTrue(wearer.getAttribute(Attributes.ENTITY_INTERACTION_RANGE) != null, "no reach to speak of");
        press(wearer);
        helper.assertTrue(inv.getItem(Glaciate.OFFHAND).is(ModRegistries.ICE_SHIELD.get()), "the spear didn't become a shield in the off hand");
        helper.assertTrue(inv.getItem(0).is(Items.STICK), "the hand's stick didn't come back with the shield in the off hand: " + inv.getItem(0));
        helper.assertTrue(data.glaciateStash.is(Items.APPLE), "the off hand's apple wasn't set aside: " + data.glaciateStash);
        press(wearer);
        helper.assertTrue(inv.getItem(0).is(ModRegistries.ICE_HAMMER.get()) && inv.getItem(Glaciate.OFFHAND).is(Items.APPLE),
                "the shield didn't become a hammer again, the apple back");
        helper.assertTrue(data.remaining(Ability.GLACIATE, now) == 0, "changing the form started the cooldown");
        helper.startSequence()
                .thenIdle(1)
                .thenExecute(() -> {
                    // Moved out of its slot: it breaks, and the stick comes back.
                    ItemStack hammer = inv.getItem(0);
                    inv.setItem(0, ItemStack.EMPTY);
                    inv.setItem(5, hammer);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(Glaciate.out(wearer) == null, "moving the hammer out of its slot didn't break it");
                    helper.assertTrue(inv.getItem(0).is(Items.STICK), "the stick didn't come back: " + inv.getItem(0));
                    helper.assertTrue(inv.getItem(5).isEmpty(), "the moved hammer was kept: " + inv.getItem(5));
                    helper.assertTrue(data.remaining(Ability.GLACIATE, CrownHelper.serverTime(wearer)) > 20, "breaking it didn't start the cooldown");
                    // On its cooldown: nothing.
                    press(wearer);
                    helper.assertTrue(Glaciate.out(wearer) == null, "it was made again on its cooldown");
                    // A last one, left unused: it melts, the hammer remembered as the form made last.
                    data.startCooldown(Ability.GLACIATE, 0, 0);
                    press(wearer);
                    helper.assertTrue(Glaciate.out(wearer) == Glaciate.Form.HAMMER, "the form made last wasn't made: " + Glaciate.out(wearer));
                    Glaciate.meltSoon(wearer);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(Glaciate.out(wearer) == null && inv.getItem(0).is(Items.STICK), "left unused, it didn't melt back into the stick");
                    helper.assertTrue(data.glaciateStash.isEmpty() && data.glaciateSlot == -1, "something was still set aside");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "glaciate_shield", timeoutTicks = 100)
    public static void glaciateShieldTakesOneBlow(GameTestHelper helper) {
        ServerPlayer wearer = wearer(helper, spot(helper, 22));
        CrownPlayerData data = CrownHelper.data(wearer);
        var inv = wearer.getInventory();
        data.glaciateForm = Glaciate.Form.SHIELD.ordinal();
        press(wearer);
        helper.assertTrue(inv.getItem(Glaciate.OFFHAND).is(ModRegistries.ICE_SHIELD.get()), "the shield wasn't made in the off hand");
        // A fall, a fire: not for the shield.
        var fall = new LivingIncomingDamageEvent(wearer, new DamageContainer(wearer.damageSources().fall(), 4));
        Glaciate.onIncomingDamage(fall);
        var burn = new LivingIncomingDamageEvent(wearer, new DamageContainer(wearer.damageSources().onFire(), 4));
        Glaciate.onIncomingDamage(burn);
        helper.assertFalse(fall.isCanceled() || burn.isCanceled(), "the shield took a fall or a burn");
        helper.assertTrue(Glaciate.out(wearer) == Glaciate.Form.SHIELD, "a fall used the shield up");
        Husk husk = husk(helper, wearer.position().add(0, 0, 2));
        var blow = new LivingIncomingDamageEvent(wearer, new DamageContainer(wearer.damageSources().mobAttack(husk), 6));
        Glaciate.onIncomingDamage(blow);
        helper.assertTrue(blow.isCanceled(), "the shield didn't take a husk's blow");
        var arrow = new LivingIncomingDamageEvent(wearer, new DamageContainer(wearer.damageSources().mobAttack(husk), 6));
        Glaciate.onIncomingDamage(arrow);
        helper.assertFalse(arrow.isCanceled(), "the shield took a second blow");
        helper.assertTrue(Glaciate.takes(wearer.damageSources().explosion(null, null)), "the shield wouldn't take an explosion");
        helper.assertFalse(Glaciate.takes(wearer.damageSources().fellOutOfWorld()), "the shield would take the void");
        helper.startSequence()
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(Glaciate.out(wearer) == null, "the shield didn't break");
                    helper.assertTrue(inv.getItem(Glaciate.OFFHAND).is(Items.APPLE), "the apple didn't come back: " + inv.getItem(Glaciate.OFFHAND));
                    helper.assertTrue(data.remaining(Ability.GLACIATE, CrownHelper.serverTime(wearer)) > 20, "the shield breaking didn't start the cooldown");
                    husk.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "glaciate_hammer", timeoutTicks = 100)
    public static void glaciateHammerSmashesAndShakes(GameTestHelper helper) {
        helper.assertTrue(Glaciate.smashBonus(1) == 0 && Glaciate.smashBonus(3) == 12 && Glaciate.smashBonus(6) == 18
                && Glaciate.smashBonus(200) == CrownTuning.HAMMER_SMASH_MAX, "the smash bonus isn't a mace's, capped");
        ServerPlayer wearer = wearer(helper, spot(helper, 30));
        var inv = wearer.getInventory();
        Husk struck = husk(helper, wearer.position().add(0, 0, 1.5));
        Husk near = husk(helper, wearer.position().add(2, 0, 4));
        float before = struck.getHealth(), nearBefore = near.getHealth();
        double[] highest = {near.getY()};
        helper.onEachTick(() -> highest[0] = Math.max(highest[0], near.getY()));
        helper.startSequence()
                .thenIdle(5) // the husks' chunks ticking first
                .thenExecute(() -> {
                    press(wearer);
                    wearer.fallDistance = 6; // falling onto it: a smash
                    wearer.attack(struck);
                    helper.assertTrue(before - struck.getHealth() >= 17, "the smash didn't hit as a mace's would: " + (before - struck.getHealth()));
                    helper.assertTrue(wearer.fallDistance == 0, "the smash didn't spend the fall");
                })
                .thenIdle(CrownTuning.WAVE_TICKS + 3)
                .thenExecute(() -> {
                    helper.assertTrue(near.getHealth() < nearBefore, "the shockwave didn't reach the husk nearby");
                    helper.assertTrue(near.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the shockwave didn't slow the husk nearby");
                    helper.assertTrue(highest[0] > wearer.getY() + 1, "the shockwave didn't throw the husk nearby up: " + (highest[0] - wearer.getY()));
                    helper.assertTrue(Glaciate.out(wearer) == null && inv.getItem(0).is(Items.STICK), "the hammer didn't shatter after its hit");
                    // The spear: harder the faster they come at what it hits.
                    helper.assertTrue(Glaciate.spearBonus(0) == 0 && Glaciate.spearBonus(1) == CrownTuning.SPEAR_SPEED_BONUS
                            && Glaciate.spearBonus(100) == CrownTuning.SPEAR_MAX - CrownTuning.SPEAR_DAMAGE, "the spear's bonus is off");
                    struck.discard();
                    near.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "glaciate_spear", timeoutTicks = 100)
    public static void glaciateSpearHitsHarderAtSpeed(GameTestHelper helper) {
        Vec3 at = spot(helper, 38);
        ServerPlayer wearer = wearer(helper, at);
        CrownPlayerData data = CrownHelper.data(wearer);
        var inv = wearer.getInventory();
        Husk husk = husk(helper, at.add(0, 0, 4));
        data.glaciateForm = Glaciate.Form.SPEAR.ordinal();
        press(wearer);
        helper.assertTrue(inv.getItem(0).is(ModRegistries.ICE_SPEAR.get()), "the spear wasn't made");
        float before = husk.getHealth();
        helper.startSequence()
                .thenIdle(1)
                .thenExecute(() -> wearer.moveTo(at.x, at.y, at.z + 1, 0, 0)) // a block a tick, toward it
                .thenIdle(1)
                .thenExecute(() -> {
                    helper.assertTrue(Glaciate.toward(wearer, husk) > 0.8, "moving at the husk wasn't seen: " + Glaciate.toward(wearer, husk));
                    wearer.attack(husk);
                    helper.assertTrue(before - husk.getHealth() >= CrownTuning.SPEAR_SPEED_BONUS * 0.8, "the spear didn't hit harder at speed: " + (before - husk.getHealth()));
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(Glaciate.out(wearer) == null && inv.getItem(0).is(Items.STICK), "the spear didn't shatter after its hit");
                    husk.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "test_floor", batch = "glaciate_brace", timeoutTicks = 100)
    public static void glaciateSpearHeldOutStrikesAtSpeed(GameTestHelper helper) {
        Vec3 at = spot(helper, 46);
        ServerPlayer wearer = wearer(helper, at);
        CrownPlayerData data = CrownHelper.data(wearer);
        var inv = wearer.getInventory();
        Husk husk = husk(helper, at.add(0, 0, 4.5));
        data.glaciateForm = Glaciate.Form.SPEAR.ordinal();
        press(wearer);
        float before = husk.getHealth();
        double[] z = {at.z};
        helper.startSequence()
                // Walking up to it slowly (a tenth of a block a tick), held out: not fast enough to strike.
                .thenExecuteFor(4, () -> {
                    z[0] += 0.1;
                    wearer.moveTo(at.x, at.y, z[0], 0, 0);
                    helper.assertTrue(Glaciate.brace(wearer) == null, "held out, a slow walk struck the husk");
                })
                // Charging (0.6 a tick): the first tick it is seen, it strikes.
                .thenExecuteFor(3, () -> {
                    if (Glaciate.out(wearer) == null) return;
                    z[0] += 0.6;
                    wearer.moveTo(at.x, at.y, z[0], 0, 0);
                    Glaciate.brace(wearer);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(before - husk.getHealth() >= CrownTuning.SPEAR_DAMAGE + CrownTuning.SPEAR_SPEED_BONUS * 0.5,
                            "charging held out didn't strike as hard as its speed: " + (before - husk.getHealth()));
                    helper.assertTrue(Glaciate.out(wearer) == null && inv.getItem(0).is(Items.STICK), "the spear didn't shatter after striking");
                    husk.discard();
                })
                .thenSucceed();
    }
}
