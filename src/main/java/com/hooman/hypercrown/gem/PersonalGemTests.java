package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.event.CrownContest;
import com.hooman.hypercrown.event.GemAnvilEvents;
import com.hooman.hypercrown.event.GemSocketEvents;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.network.GemActivationPayload;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * Personal gems: the offhand passive and ability of all ten, the ultimate under quality and ownership, the one-time
 * starter grant, bound gems following their owner, quality loss and repair, and that nothing is copied or lost.
 *
 * Test players are FakePlayers: they are not in the server's player list (so a gem sent to one waits in the world's
 * record until {@link GemBinding#deliver} is called, as for an offline owner), they can't be hurt, and teleporting
 * one does nothing, so movement abilities are checked by where they would go and by what they move.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class PersonalGemTests {
    private PersonalGemTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return player(helper, name, 1);
    }

    /**
     * A test player facing +Z. The test floor is only 3x4x3 and walled in by the test framework, so tests that need
     * room put their player high above it, in open air.
     */
    private static ServerPlayer player(GameTestHelper helper, String name, int height) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, height, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0); // facing south, along +Z
        player.setHealth(player.getMaxHealth());
        player.getInventory().clearContent();
        CrownHelper.data(player).resetGemCooldowns();
        return player;
    }

    private static ItemStack bound(CatastropheGem gem, Player owner) {
        ItemStack stack = gem.stack();
        stack.set(ModRegistries.OWNER.get(), new CrownOwner(owner.getUUID(), owner.getGameProfile().getName()));
        return stack;
    }

    private static long now(GameTestHelper helper) {
        return helper.getLevel().getServer().overworld().getGameTime();
    }

    /** Every copy of gems bound to this player: in their inventory and waiting for them. */
    private static int copies(ServerPlayer player) {
        int count = 0;
        for (var list : List.of(player.getInventory().items, player.getInventory().armor, player.getInventory().offhand))
            for (ItemStack stack : list) if (GemBinding.ownedBy(stack, player)) count++;
        return count + GemBinding.waiting(player.getServer(), player.getUUID());
    }

    private static void clearWaiting(ServerPlayer player) {
        CrownWorldData world = CrownWorldData.get(player.getServer());
        while (!world.returningGems(player.getUUID()).isEmpty()) world.takeReturningGem(player.getUUID(), 0);
    }

    // ------------------------------------------------------------------ passives

    /** A passive needs the gem in the offhand, bound to its holder, not Dormant, and passives switched on. */
    @GameTest(template = "test_floor", batch = "personal_gems")
    public static void passivesNeedABoundOffhandGem(GameTestHelper helper) {
        ServerPlayer player = player(helper, "passive_owner");
        boolean previous = HypercrownConfig.GEM_PASSIVES.get();
        try {
            for (CatastropheGem gem : CatastropheGem.values()) {
                ItemStack stack = bound(gem, player);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                helper.assertTrue(GemPowers.passive(player) == null, gem + ": passive from the main hand");
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, stack);
                GemPowers.Held held = GemPowers.passive(player);
                helper.assertTrue(held != null && held.gem() == gem, gem + ": no passive from the offhand");
                player.setItemInHand(InteractionHand.OFF_HAND, gem.stack());
                helper.assertTrue(GemPowers.passive(player) == null, gem + ": passive from an unbound gem");
                ItemStack others = gem.stack();
                others.set(ModRegistries.OWNER.get(), new CrownOwner(UUID.randomUUID(), "someone_else"));
                player.setItemInHand(InteractionHand.OFF_HAND, others);
                helper.assertTrue(GemPowers.passive(player) == null, gem + ": passive from another player's gem");
                GemQuality.set(stack, GemQuality.DORMANT);
                player.setItemInHand(InteractionHand.OFF_HAND, stack);
                helper.assertTrue(GemPowers.passive(player) == null, gem + ": passive from a Dormant gem");
                GemQuality.set(stack, GemQuality.CRACKED);
                helper.assertTrue(GemPowers.passive(player) != null, gem + ": no passive from a Cracked gem");
                HypercrownConfig.GEM_PASSIVES.set(false);
                helper.assertTrue(GemPowers.passive(player) == null, gem + ": passive with passives switched off");
                HypercrownConfig.GEM_PASSIVES.set(true);
            }

            // What a few passives do, through the same helpers the events use.
            CrownPlayerData data = CrownHelper.data(player);
            player.setItemInHand(InteractionHand.OFF_HAND, bound(CatastropheGem.TIME_QUARTZ, player));
            helper.assertTrue(GemPowers.borrowedTime(player) == GemTuning.BORROWED_TIME_SCALE, "Borrowed Time did not shorten cooldowns");
            player.setItemInHand(InteractionHand.OFF_HAND, bound(CatastropheGem.TECTONIC_JADE, player));
            player.setOnGround(true);
            GemPowers.tickPassive(player);
            helper.assertTrue(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= GemTuning.STONEBLOOD_RESISTANCE - 1e-6, "Stoneblood gave no knockback resistance");
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            GemPowers.tickPassive(player);
            helper.assertTrue(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) < 1e-6, "Stoneblood stayed after the gem left the offhand");
            helper.assertTrue(GemPowers.borrowedTime(player) == 1.0, "Borrowed Time without Time Quartz");
            player.setPose(net.minecraft.world.entity.Pose.CROUCHING);
            data.gemShadowLockoutUntil = -1;
            boolean dark = player.level().getMaxLocalRawBrightness(player.blockPosition()) <= GemTuning.UMBRAL_LIGHT;
            helper.assertTrue(GemPowers.umbral(player, data, now(helper)) == dark, "Umbral did not follow the light");
            data.gemShadowLockoutUntil = now(helper) + 10;
            helper.assertFalse(GemPowers.umbral(player, data, now(helper)), "Umbral survived an attack");
        } finally {
            HypercrownConfig.GEM_PASSIVES.set(previous);
            player.setPose(net.minecraft.world.entity.Pose.STANDING);
            player.getInventory().clearContent();
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ abilities

    private static Husk husk(GameTestHelper helper, ServerPlayer player, double ahead) {
        Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(2, 1, 1));
        husk.moveTo(player.getX(), player.getY(), player.getZ() + ahead, 180, 0);
        return husk;
    }

    private static String hitInfo(ServerLevel level, ServerPlayer player, net.minecraft.world.entity.LivingEntity target) {
        var hit = level.clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(), target.getEyePosition(),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        return hit.getType() + " " + hit.getBlockPos().subtract(BlockPos.containing(player.position())) + " " + level.getBlockState(hit.getBlockPos())
                + " from " + player.getEyePosition() + " to " + target.getEyePosition();
    }

    /** Each gem's ability works from the offhand, does what it says, starts its cooldown, and binds the gem. */
    @GameTest(template = "test_floor", batch = "gem_abilities", timeoutTicks = 200)
    public static void abilitiesWorkFromTheOffhand(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = player(helper, "ability_user", 40);
        CrownPlayerData data = CrownHelper.data(player);
        boolean previousSpawn = HypercrownConfig.ALLOW_GEMS_IN_SPAWN.get();
        List<Husk> husks = new java.util.ArrayList<>();
        try {
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(true);
            for (CatastropheGem gem : CatastropheGem.values()) {
                // Not from the main hand.
                player.setItemInHand(InteractionHand.MAIN_HAND, bound(gem, player));
                helper.assertFalse(GemPowers.useAbility(player), gem + ": ability from the main hand");
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
            long now = now(helper);

            // Celestial Sapphire: foes in sight glow; the user gets Speed. Unbound, it binds on use.
            ItemStack sapphire = CatastropheGem.CELESTIAL_SAPPHIRE.stack();
            player.setItemInHand(InteractionHand.OFF_HAND, sapphire);
            Husk seen = husk(helper, player, 4);
            husks.add(seen);
            helper.assertTrue(GemPowers.useAbility(player), "Guiding Star failed");
            helper.assertTrue(seen.hasEffect(MobEffects.GLOWING) && player.hasEffect(MobEffects.MOVEMENT_SPEED), "Guiding Star revealed nothing (glowing "
                    + seen.hasEffect(MobEffects.GLOWING) + ", speed " + player.hasEffect(MobEffects.MOVEMENT_SPEED) + ", line "
                    + com.hooman.hypercrown.weapon.WeaponTrace.clearLine(level, player.getEyePosition(), seen.getEyePosition(), player)
                    + ", can affect " + GemTargeting.canAffect(player, seen, false) + ", alive " + seen.isAlive() + ", hit " + hitInfo(level, player, seen) + ")");
            helper.assertTrue(GemBinding.ownedBy(sapphire, player), "a gem whose ability worked was not bound");
            helper.assertTrue(data.gemRemaining(GemPowers.abilityKey(CatastropheGem.CELESTIAL_SAPPHIRE), now) > 0, "Guiding Star started no cooldown");
            helper.assertFalse(GemPowers.useAbility(player), "Guiding Star worked again during its cooldown");
            seen.discard();

            // Apocalyptic Ruby: Overheat.
            player.setItemInHand(InteractionHand.OFF_HAND, bound(CatastropheGem.APOCALYPTIC_RUBY, player));
            helper.assertTrue(GemPowers.useAbility(player) && player.hasEffect(MobEffects.DAMAGE_BOOST) && data.gemOverheatUntil > now, "Overheat failed");

            // Void Emerald: Fold swaps places with the target.
            player.setItemInHand(InteractionHand.OFF_HAND, bound(CatastropheGem.VOID_EMERALD, player));
            Husk folded = husk(helper, player, 5);
            husks.add(folded);
            Vec3 start = player.position();
            helper.assertTrue(GemPowers.useAbility(player), "Fold failed");
            helper.assertTrue(folded.position().distanceTo(start) < 0.01, "Fold did not move its target to where the user stood");
            folded.discard();

            // Thunder Diamond: Arc Dash needs static, spends it, and hits what it passes.
            player.setItemInHand(InteractionHand.OFF_HAND, bound(CatastropheGem.THUNDER_DIAMOND, player));
            data.gemStatic = GemTuning.ARC_MIN_STATIC - 1;
            helper.assertFalse(GemPowers.useAbility(player), "Arc Dash worked without enough static");
            helper.assertTrue(data.gemRemaining(GemPowers.abilityKey(CatastropheGem.THUNDER_DIAMOND), now) == 0, "a refused Arc Dash started its cooldown");
            data.gemStatic = GemTuning.STATIC_MAX;
            Vec3 end = GemPowers.arcEnd(player, GemTuning.STATIC_MAX);
            helper.assertTrue(end.z - player.getZ() > GemTuning.ARC_BASE_DISTANCE, "Arc Dash would not go far on full static");
            Husk passed = husk(helper, player, 3);
            husks.add(passed);
            helper.assertTrue(GemPowers.useAbility(player) && data.gemStatic == 0, "Arc Dash did not spend its static");
            helper.assertTrue(passed.getHealth() < passed.getMaxHealth(), "Arc Dash did not hit what it passed");
            passed.discard();

            // Frost Topaz: a wall of frosted ice ahead, gone when its time is up.
            player.setItemInHand(InteractionHand.OFF_HAND, bound(CatastropheGem.FROST_TOPAZ, player));
            List<BlockPos> wall = GemPowers.iceWall(player);
            helper.assertTrue(GemPowers.useAbility(player), "Ice Wall failed");
            GemTerrain.tick(level);
            helper.assertTrue(wall.stream().anyMatch(pos -> level.getBlockState(pos).is(Blocks.FROSTED_ICE)), "Ice Wall placed no ice");
            com.hooman.hypercrown.weapon.WeaponTasks.releaseAll();
            helper.assertTrue(wall.stream().noneMatch(pos -> level.getBlockState(pos).is(Blocks.FROSTED_ICE)), "the ice wall did not melt");

            // Solar Opal: needs sunlight; blinds foes and burns the undead.
            player.setItemInHand(InteractionHand.OFF_HAND, bound(CatastropheGem.SOLAR_OPAL, player));
            data.gemSunlight = 0;
            helper.assertFalse(GemPowers.useAbility(player), "Radiant Flash worked without sunlight");
            data.gemSunlight = GemTuning.SUN_STORE_MAX;
            Husk flashed = husk(helper, player, 3);
            husks.add(flashed);
            helper.assertTrue(GemPowers.useAbility(player) && data.gemSunlight == 0, "Radiant Flash did not spend its sunlight");
            helper.assertTrue(flashed.hasEffect(MobEffects.BLINDNESS) && flashed.getRemainingFireTicks() > 0, "Radiant Flash did not blind and burn the undead");
            flashed.discard();

            // Shadow Amethyst: behind the target, and the next hit is primed.
            player.setItemInHand(InteractionHand.OFF_HAND, bound(CatastropheGem.SHADOW_AMETHYST, player));
            Husk stalked = husk(helper, player, 4);
            husks.add(stalked);
            Vec3 behind = GemPowers.behind(player, stalked);
            helper.assertTrue(behind != null && behind.z > stalked.getZ(), "Shadowstep found no spot behind its target");
            helper.assertTrue(GemPowers.useAbility(player) && data.gemShadowStrikeUntil > now, "Shadowstep failed");
            stalked.discard();

            // Tectonic Jade: Earthen Bulwark.
            player.setItemInHand(InteractionHand.OFF_HAND, bound(CatastropheGem.TECTONIC_JADE, player));
            helper.assertTrue(GemPowers.useAbility(player), "Earthen Bulwark failed");
            GemPowers.tickPassive(player);
            var resistance = player.getEffect(MobEffects.DAMAGE_RESISTANCE);
            helper.assertTrue(resistance != null && resistance.getAmplifier() == 1, "Earthen Bulwark gave no Resistance II");
            helper.assertTrue(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= 1, "Earthen Bulwark left the user movable");

            // Wind Sapphire: Updraft lifts the user and pushes foes away.
            player.setItemInHand(InteractionHand.OFF_HAND, bound(CatastropheGem.WIND_SAPPHIRE, player));
            Husk pushed = husk(helper, player, 2);
            husks.add(pushed);
            helper.assertTrue(GemPowers.useAbility(player) && player.hasEffect(MobEffects.SLOW_FALLING), "Updraft failed");
            helper.assertTrue(pushed.getDeltaMovement().z > 0, "Updraft did not push a foe away");
            pushed.discard();

            // Time Quartz: the first use only anchors (no cooldown); the second returns and starts the cooldown.
            player.setItemInHand(InteractionHand.OFF_HAND, bound(CatastropheGem.TIME_QUARTZ, player));
            String key = GemPowers.abilityKey(CatastropheGem.TIME_QUARTZ);
            helper.assertTrue(GemPowers.useAbility(player) && data.gemAnchorUntil > now, "Moment Anchor did not anchor");
            helper.assertTrue(data.gemRemaining(key, now) == 0, "anchoring started the cooldown");
            helper.assertTrue(GemPowers.useAbility(player) && data.gemAnchorUntil < 0, "Moment Anchor did not return");
            helper.assertTrue(data.gemRemaining(key, now) > 0, "returning started no cooldown");

            // Abilities off: none works.
            HypercrownConfig.GEM_ACTIVES.set(false);
            player.setItemInHand(InteractionHand.OFF_HAND, bound(CatastropheGem.APOCALYPTIC_RUBY, player));
            data.resetGemCooldowns();
            helper.assertFalse(GemPowers.useAbility(player), "an ability worked with abilities switched off");
        } finally {
            HypercrownConfig.GEM_ACTIVES.set(true);
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(previousSpawn);
            husks.forEach(net.minecraft.world.entity.Entity::discard);
            com.hooman.hypercrown.weapon.WeaponTasks.releaseAll();
            GemTerrain.clear();
            player.getInventory().clearContent();
            data.resetGemCooldowns();
            data.gemOverheatUntil = -1;
            data.gemBulwarkUntil = -1;
        }
        helper.succeed();
    }

    /** Ability cooldowns follow quality, enhancement and Borrowed Time. */
    @GameTest(template = "test_floor", batch = "personal_gems")
    public static void abilityCooldownsFollowQuality(GameTestHelper helper) {
        ServerPlayer player = player(helper, "cooldown_user");
        CatastropheGem gem = CatastropheGem.WIND_SAPPHIRE;
        ItemStack stack = bound(gem, player);
        int base = GemPowers.abilitySeconds(gem) * 20;
        double scale = HypercrownConfig.GEM_ACTIVE_COOLDOWN_MULTIPLIER.get();
        for (GemQuality quality : List.of(GemQuality.PRISTINE, GemQuality.WORN, GemQuality.CRACKED)) {
            GemQuality.set(stack, quality);
            int ticks = GemPowers.abilityCooldown(player, new GemPowers.Held(gem, stack, false, quality));
            helper.assertTrue(ticks == (int) Math.round(base * quality.abilityCooldown() * scale), quality + ": wrong cooldown " + ticks);
        }
        int enhanced = GemPowers.abilityCooldown(player, new GemPowers.Held(gem, stack, true, GemQuality.PRISTINE));
        helper.assertTrue(enhanced == (int) Math.round(base * 0.8 * scale), "an enhanced gem's ability cooldown was not shortened");
        helper.succeed();
    }

    // ------------------------------------------------------------------ the ultimate

    /** The ultimate still fires from the offhand key, and quality and spent charges are respected; a bound gem never breaks. */
    @GameTest(template = "test_floor", batch = "gem_ultimate", timeoutTicks = 200)
    public static void ultimateStillWorksAndRespectsQuality(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ultimate_user", 70);
        CrownPlayerData data = CrownHelper.data(player);
        CatastropheGem gem = CatastropheGem.WIND_SAPPHIRE;
        GemActivationPayload offhand = new GemActivationPayload(gem.ordinal(), true, false, false);
        boolean previousSpawn = HypercrownConfig.ALLOW_GEMS_IN_SPAWN.get();
        try {
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(true);
            long now = now(helper);
            ItemStack stack = bound(gem, player);
            player.setItemInHand(InteractionHand.OFF_HAND, stack);

            for (GemQuality low : List.of(GemQuality.CRACKED, GemQuality.DORMANT)) {
                GemQuality.set(stack, low);
                GemActivationHandler.activate(player, offhand);
                helper.assertTrue(data.gemRemaining(gem.id(), now) == 0, low + ": the ultimate started");
            }

            GemQuality.set(stack, GemQuality.WORN);
            GemActivationHandler.activate(player, offhand);
            long worn = data.gemRemaining(gem.id(), now);
            helper.assertTrue(worn == Math.round(gem.cooldownTicks(false) * GemQuality.WORN.ultimateCooldown()), "a Worn ultimate had the wrong cooldown: " + worn);
            for (int i = 0; i < gem.channelTicks(); i++) GemActivationHandler.tick(player);
            helper.assertTrue(stack.getDamageValue() == 1, "the ultimate did not fire from the offhand key");

            // The last charge leaves a bound gem spent, not broken.
            stack.setDamageValue(stack.getMaxDamage() - 1);
            GemActivationHandler.finishStack(player, stack, gem);
            helper.assertTrue(!stack.isEmpty() && GemActivationHandler.spent(stack), "a bound gem broke on its last charge");
            data.resetGemCooldowns();
            GemQuality.set(stack, GemQuality.PRISTINE);
            GemActivationHandler.activate(player, offhand);
            helper.assertTrue(data.gemRemaining(gem.id(), now) == 0, "a spent gem's ultimate started");

            // Time Quartz's single use leaves a bound one spent; an unbound one is used up as before.
            ItemStack quartz = bound(CatastropheGem.TIME_QUARTZ, player);
            GemActivationHandler.finishStack(player, quartz, CatastropheGem.TIME_QUARTZ);
            helper.assertTrue(quartz.getCount() == 1 && GemActivationHandler.spent(quartz), "a bound Time Quartz was used up");
            ItemStack loose = CatastropheGem.TIME_QUARTZ.stack();
            GemActivationHandler.finishStack(player, loose, CatastropheGem.TIME_QUARTZ);
            helper.assertTrue(loose.isEmpty(), "an unbound Time Quartz was not used up");

            // Recharging at an anvil with another of its kind, keeping its owner and quality. (A bound gem reaches the
            // anvil from its owner's inventory, where it has been given its identity; see GemDuplicates.)
            ItemStack other = gem.stack();
            GemQuality.set(stack, GemQuality.WORN);
            GemDuplicates.stamp(player.getServer(), stack);
            GemAnvilEvents.Result recharged = GemAnvilEvents.result(stack, other, player);
            helper.assertTrue(recharged != null && !GemActivationHandler.spent(recharged.output()), "a spent gem could not be recharged");
            helper.assertTrue(GemBinding.ownedBy(recharged.output(), player) && GemQuality.of(recharged.output()) == GemQuality.WORN, "recharging changed owner or quality");
            GemDuplicates.stamp(player.getServer(), quartz);
            GemAnvilEvents.Result quartzRecharge = GemAnvilEvents.result(quartz, CatastropheGem.TIME_QUARTZ.stack(), player);
            helper.assertTrue(quartzRecharge != null && !GemActivationHandler.spent(quartzRecharge.output()), "a spent Time Quartz could not be made whole");
        } finally {
            GemActivationHandler.cancel(player);
            GemEffects.releaseAll();
            HypercrownConfig.ALLOW_GEMS_IN_SPAWN.set(previousSpawn);
            player.getInventory().clearContent();
            data.resetGemCooldowns();
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ starter gems

    /** A starter gem is given once: a second pick, an offer, a restart or another mode never gives another. */
    @GameTest(template = "test_floor", batch = "personal_gems")
    public static void starterGemIsGivenOnce(GameTestHelper helper) {
        ServerPlayer player = player(helper, "starter_player");
        CrownWorldData world = CrownWorldData.get(helper.getLevel().getServer());
        var previous = HypercrownConfig.STARTER_GEM.get();
        try {
            HypercrownConfig.STARTER_GEM.set(HypercrownConfig.StarterMode.PICK);
            helper.assertFalse(StarterGems.pool().contains(CatastropheGem.TIME_QUARTZ), "Time Quartz is a starter by default");
            StarterGems.choose(player, CatastropheGem.TIME_QUARTZ.ordinal());
            helper.assertFalse(world.starterGranted(player.getUUID()), "a gem that wasn't on offer was granted");
            StarterGems.choose(player, -1);
            StarterGems.choose(player, 999);
            helper.assertFalse(world.starterGranted(player.getUUID()), "a forged pick was granted");

            StarterGems.choose(player, CatastropheGem.FROST_TOPAZ.ordinal());
            ItemStack granted = player.getOffhandItem();
            helper.assertTrue(granted.is(ModRegistries.CATASTROPHE_GEMS.get(CatastropheGem.FROST_TOPAZ).get()), "the starter gem is not in the offhand");
            helper.assertTrue(GemBinding.ownedBy(granted, player) && GemQuality.of(granted) == GemQuality.PRISTINE, "the starter gem is not bound and Pristine");

            StarterGems.choose(player, CatastropheGem.SOLAR_OPAL.ordinal());
            helper.assertFalse(StarterGems.grant(player, CatastropheGem.VOID_EMERALD), "a second starter gem was granted");
            HypercrownConfig.STARTER_GEM.set(HypercrownConfig.StarterMode.RANDOM);
            StarterGems.offer(player);
            helper.assertTrue(copies(player) == 1, "a second pick, an offer or a mode change gave another gem: " + copies(player));

            // After a restart, the world still remembers.
            CrownWorldData restarted = CrownWorldData.roundTrip(world, helper.getLevel().registryAccess());
            helper.assertTrue(restarted.starterGranted(player.getUUID()), "the starter grant did not survive a restart");
            helper.assertFalse(StarterGems.owed(player), "the player is still owed a starter gem");

            // ROLL (the default): the server picks at random from the pool, whatever is asked for, and only once.
            HypercrownConfig.STARTER_GEM.set(HypercrownConfig.StarterMode.ROLL);
            ServerPlayer roller = player(helper, "starter_roller");
            CatastropheGem rolled = StarterGems.choose(roller, CatastropheGem.TIME_QUARTZ.ordinal());
            helper.assertTrue(rolled != null && StarterGems.pool().contains(rolled), "ROLL gave no gem, or one not in the pool: " + rolled);
            helper.assertTrue(StarterGems.choose(roller, -1) == null && copies(roller) == 1, "ROLL gave a second gem");
            java.util.Set<CatastropheGem> seen = java.util.EnumSet.noneOf(CatastropheGem.class);
            for (int i = 0; i < 60; i++) {
                ServerPlayer fresh = player(helper, "starter_roll_" + i);
                CatastropheGem got = StarterGems.choose(fresh, -1);
                if (got != null) seen.add(got);
                world.clearStarter(fresh.getUUID());
                fresh.getInventory().clearContent();
                clearWaiting(fresh);
            }
            helper.assertTrue(seen.size() > 3, "ROLL is not random: only " + seen);
            world.clearStarter(roller.getUUID());
            roller.getInventory().clearContent();
            clearWaiting(roller);

            // RANDOM gives a gem from the pool without a choice, also once.
            HypercrownConfig.STARTER_GEM.set(HypercrownConfig.StarterMode.RANDOM);
            ServerPlayer second = player(helper, "starter_random");
            world.clearStarter(second.getUUID());
            helper.assertTrue(StarterGems.grant(second, StarterGems.pool().get(0)) && !StarterGems.grant(second, StarterGems.pool().get(1)), "RANDOM granted twice");
            world.clearStarter(second.getUUID());
            second.getInventory().clearContent();
            clearWaiting(second);
        } finally {
            HypercrownConfig.STARTER_GEM.set(previous);
            world.clearStarter(player.getUUID());
            player.getInventory().clearContent();
            clearWaiting(player);
        }
        helper.succeed();
    }

    /**
     * While a new player has the starter choice open they can't be hurt and mobs leave them be (not the void); closing
     * it, picking, or moving off where they stood ends that, and a choice reopened mid-fight gives none.
     */
    @GameTest(template = "test_floor", batch = "personal_gems")
    public static void choosingAStarterGemIsSafe(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = com.hooman.hypercrown.ability.HyperwarpTests.standIn(level, "starter_safe");
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        CrownWorldData world = CrownWorldData.get(level.getServer());
        world.clearStarter(player.getUUID());
        var previous = HypercrownConfig.STARTER_GEM.get();
        net.minecraft.world.entity.monster.Husk husk = net.minecraft.world.entity.EntityType.HUSK.create(level);
        husk.moveTo(at.x + 1, at.y, at.z, 0, 0);
        level.addFreshEntity(husk);
        try {
            HypercrownConfig.STARTER_GEM.set(HypercrownConfig.StarterMode.ROLL);
            CrownHelper.data(player).lastPvpTick = -10_000;
            husk.setTarget(player);
            StarterGems.protect(player);
            helper.assertTrue(StarterGems.choosing(player), "the choice didn't keep its player safe");
            helper.assertTrue(husk.getTarget() == null, "a husk already after them kept after them");
            husk.setTarget(player);
            helper.assertTrue(husk.getTarget() == null, "a husk took them as its target while they chose");
            float full = player.getHealth();
            player.hurt(level.damageSources().mobAttack(husk), 6);
            player.hurt(level.damageSources().playerAttack(com.hooman.hypercrown.ability.HyperwarpTests.standIn(level, "starter_bully")), 6);
            helper.assertTrue(player.getHealth() == full, "they were hurt while choosing: " + player.getHealth());
            player.hurt(level.damageSources().fellOutOfWorld(), 2);
            helper.assertTrue(player.getHealth() < full, "the void didn't hurt them while choosing");
            player.setHealth(full);
            player.invulnerableTime = 0;

            // Closing the choice ends it.
            StarterGems.closed(player);
            player.hurt(level.damageSources().mobAttack(husk), 2);
            helper.assertTrue(player.getHealth() < full, "they were still safe after closing the choice");
            player.setHealth(full);
            player.invulnerableTime = 0;
            CrownHelper.data(player).lastPvpTick = -10_000;

            // Moving off where they stood ends it; falling straight down doesn't.
            StarterGems.protect(player);
            player.setPos(at.x, at.y - 0.5, at.z);
            StarterGems.tick(player);
            helper.assertTrue(StarterGems.choosing(player), "falling straight down ended it");
            player.setPos(at.x + 2, at.y, at.z);
            StarterGems.tick(player);
            helper.assertFalse(StarterGems.choosing(player), "walking off didn't end it");
            player.setPos(at.x, at.y, at.z);

            // Reopened in the middle of a fight with another player: no safety.
            CrownHelper.data(player).lastPvpTick = CrownHelper.serverTime(player);
            StarterGems.protect(player);
            helper.assertFalse(StarterGems.choosing(player), "a choice reopened mid-fight kept them safe");
            CrownHelper.data(player).lastPvpTick = -10_000;

            // Picking ends it.
            StarterGems.protect(player);
            helper.assertTrue(StarterGems.grant(player, CatastropheGem.FROST_TOPAZ), "the gem wasn't given");
            helper.assertFalse(StarterGems.choosing(player), "they were still safe after taking their gem");
        } finally {
            HypercrownConfig.STARTER_GEM.set(previous);
            StarterGems.closed(player);
            world.clearStarter(player.getUUID());
            player.getInventory().clearContent();
            clearWaiting(player);
            husk.discard();
            for (ServerPlayer p : List.copyOf(level.players()))
                if (p.getGameProfile().getName().startsWith("starter_")) level.removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ following the owner

    /** Through a death, a full inventory and an offline owner, the gem ends up with its owner, once. */
    @GameTest(template = "test_floor", batch = "personal_gems")
    public static void boundGemReturnsAfterDeath(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = player(helper, "returning_owner");
        try {
            player.getInventory().add(bound(CatastropheGem.SHADOW_AMETHYST, player));
            ItemStack gem = player.getInventory().items.stream().filter(s -> GemBinding.ownedBy(s, player)).findFirst().orElseThrow();

            // Death: one tier lost, the gem taken out of the drops, and given back on respawn.
            helper.assertTrue(GemBinding.degradeOnDeath(player) == 1, "death did not cost the gem a tier");
            player.getInventory().clearContent();
            player.setHealth(0);
            java.util.List<ItemEntity> drops = new java.util.ArrayList<>(List.of(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), gem.copy())));
            helper.assertTrue(GemBinding.takeFromDrops(level.getServer(), drops) == 1 && drops.isEmpty(), "the gem stayed in the drops");
            helper.assertTrue(GemBinding.waiting(level.getServer(), player.getUUID()) == 1, "the gem is not waiting for its dead owner");
            player.setHealth(player.getMaxHealth());

            // A full inventory: it waits until there is room.
            for (int i = 0; i < player.getInventory().items.size(); i++) player.getInventory().items.set(i, new ItemStack(Items.DIRT));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DIRT));
            helper.assertTrue(GemBinding.deliver(player) == 1, "a gem was given to a full inventory");
            player.getInventory().items.set(7, ItemStack.EMPTY);
            helper.assertTrue(GemBinding.deliver(player) == 0, "the gem was not given once there was room");
            ItemStack back = player.getInventory().items.get(7);
            helper.assertTrue(GemBinding.ownedBy(back, player) && GemQuality.of(back) == GemQuality.WORN, "the returned gem changed owner or quality");
            helper.assertTrue(copies(player) == 1, "the gem was copied or lost: " + copies(player));

            // An offline owner: it waits in the world's record, saved with the world, until they are back.
            UUID offline = UUID.randomUUID();
            ItemStack theirs = CatastropheGem.FROST_TOPAZ.stack();
            theirs.set(ModRegistries.OWNER.get(), new CrownOwner(offline, "offline_owner"));
            helper.assertTrue(GemBinding.sendHome(level.getServer(), theirs) == GemBinding.Destination.WAITING, "a gem went somewhere for an offline owner");
            CrownWorldData saved = CrownWorldData.roundTrip(CrownWorldData.get(level.getServer()), level.registryAccess());
            helper.assertTrue(saved.returningGems(offline).size() == 1, "a waiting gem would not survive a restart");
            ServerPlayer returning = FakePlayerFactory.get(level, new GameProfile(offline, "offline_owner"));
            returning.getInventory().clearContent();
            helper.assertTrue(GemBinding.deliver(returning) == 0 && copies(returning) == 1, "the returning owner did not get their gem");
            returning.getInventory().clearContent();
        } finally {
            player.setHealth(player.getMaxHealth());
            player.getInventory().clearContent();
            clearWaiting(player);
        }
        helper.succeed();
    }

    /** Nobody else can pick it up, keep it, use it, socket it or get its procs; it can't be stored or framed. */
    @GameTest(template = "test_floor", batch = "personal_gems")
    public static void othersCannotTakeABoundGem(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer owner = player(helper, "gem_owner");
        ServerPlayer other = player(helper, "gem_thief");
        try {
            ItemStack gem = bound(CatastropheGem.TECTONIC_JADE, owner);

            // Dropped into the world: never there to be picked up, it goes home.
            ItemEntity dropped = new ItemEntity(level, other.getX(), other.getY(), other.getZ(), gem.copy());
            helper.assertFalse(level.addFreshEntity(dropped), "a bound gem entered the world as an item");
            helper.assertTrue(GemBinding.waiting(level.getServer(), owner.getUUID()) == 1, "the dropped gem did not go home");
            GemBinding.deliver(owner);

            // In someone else's inventory: back to its owner.
            ItemStack held = owner.getInventory().items.stream().filter(s -> GemBinding.ownedBy(s, owner)).findFirst().orElseThrow();
            owner.getInventory().clearContent();
            other.getInventory().add(held.copy());
            ItemStack stolen = other.getInventory().items.stream().filter(s -> GemBinding.ownedBy(s, owner)).findFirst().orElseThrow();
            GemBinding.checkHolder(other, stolen);
            helper.assertTrue(other.getInventory().items.stream().noneMatch(s -> GemBinding.ownedBy(s, owner)), "another player kept a bound gem");
            helper.assertTrue(copies(owner) == 1, "the gem was copied or lost on its way home: " + copies(owner));

            // Using, socketing and procs.
            ItemStack theirs = bound(CatastropheGem.TECTONIC_JADE, owner);
            other.setItemInHand(InteractionHand.OFF_HAND, theirs);
            helper.assertTrue("message.hypercrown.gem.bound_to_other".equals(GemPowers.abilityRefusal(other, GemPowers.offhand(other))), "another player's ability was allowed");
            helper.assertTrue(GemActivationHandler.boundToOther(other, theirs), "another player's ultimate was allowed");
            helper.assertTrue("message.hypercrown.gem.bound_to_other".equals(GemActivationHandler.socketRefusal(other, theirs, new ItemStack(ModRegistries.HYPERCROWN.get()))),
                    "another player could socket a bound gem");
            ItemStack sword = new ItemStack(Items.IRON_SWORD);
            sword.set(ModRegistries.SOCKETED_CATASTROPHE_GEM.get(), CatastropheGem.TECTONIC_JADE.id());
            sword.set(ModRegistries.SOCKETED_GEM_OWNER.get(), new CrownOwner(owner.getUUID(), "gem_owner"));
            helper.assertTrue(GemSocketEvents.procAllowed(owner, sword) && !GemSocketEvents.procAllowed(other, sword), "a socket's procs worked for someone else");
            sword.remove(ModRegistries.SOCKETED_GEM_OWNER.get());
            helper.assertTrue(GemSocketEvents.procAllowed(other, sword), "a socket made before ownership stopped working");

            // Containers, item frames and mobs refuse it (the same rules as the Hypercrown).
            helper.assertTrue(CrownContest.contested(level.getServer(), theirs), "a bound gem can be stored");
            helper.assertFalse(CrownContest.contested(level.getServer(), CatastropheGem.TECTONIC_JADE.stack()), "an unbound gem can't be stored");
        } finally {
            owner.getInventory().clearContent();
            other.getInventory().clearContent();
            clearWaiting(owner);
            clearWaiting(other);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ quality

    /** One tier per death and never twice for one; nothing else costs one; Dormant does nothing; repair restores it. */
    @GameTest(template = "test_floor", batch = "personal_gems")
    public static void qualityFallsOnDeathAndRepairs(GameTestHelper helper) {
        ServerPlayer player = player(helper, "quality_owner");
        CrownPlayerData data = CrownHelper.data(player);
        try {
            ItemStack gem = bound(CatastropheGem.VOID_EMERALD, player);
            player.setItemInHand(InteractionHand.OFF_HAND, gem);
            // A gem in the world's record for this player loses a tier too, so dropping it can't save it.
            ItemStack waiting = bound(CatastropheGem.FROST_TOPAZ, player);
            GemBinding.sendHome(player.getServer(), waiting);

            GemQuality[] expected = {GemQuality.WORN, GemQuality.CRACKED, GemQuality.DORMANT, GemQuality.DORMANT};
            for (GemQuality next : expected) {
                data.gemLastDeathTick = -1; // a new death
                GemBinding.degradeOnDeath(player);
                GemBinding.degradeOnDeath(player); // the same death handled twice
                helper.assertTrue(GemQuality.of(gem) == next, "after a death the gem was " + GemQuality.of(gem) + ", not " + next);
            }
            helper.assertTrue(GemQuality.of(CrownWorldData.get(player.getServer()).returningGems(player.getUUID()).get(0)) == GemQuality.DORMANT,
                    "a waiting gem kept its quality through its owner's deaths");

            // Nothing but death lowers it.
            ItemStack fresh = bound(CatastropheGem.WIND_SAPPHIRE, player);
            player.setItemInHand(InteractionHand.MAIN_HAND, fresh);
            GemBinding.deliver(player);
            GemPowers.tickPassive(player);
            CrownWorldData.roundTrip(CrownWorldData.get(player.getServer()), player.level().registryAccess());
            helper.assertTrue(GemQuality.of(fresh) == GemQuality.PRISTINE, "something other than death lowered quality");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

            // Dormant: no passive, ability, ultimate or socketing; still bound.
            helper.assertTrue(GemPowers.passive(player) == null, "a Dormant gem has a passive");
            helper.assertTrue("message.hypercrown.gem.dormant".equals(GemPowers.abilityRefusal(player, GemPowers.offhand(player))), "a Dormant gem has an ability");
            helper.assertTrue("message.hypercrown.gem.dormant".equals(GemActivationHandler.ultimateRefusal(gem)), "a Dormant gem has an ultimate");
            helper.assertTrue("message.hypercrown.gem.dormant".equals(GemActivationHandler.socketRefusal(player, gem, new ItemStack(ModRegistries.HYPERCROWN.get()))),
                    "a Dormant gem can be socketed");
            helper.assertTrue(GemBinding.ownedBy(gem, player), "a Dormant gem lost its owner");

            // Repair: one material per tier, owner kept; another player can't.
            ItemStack one = new ItemStack(Items.DIAMOND_BLOCK);
            GemAnvilEvents.Result partial = GemAnvilEvents.result(gem, one, player);
            helper.assertTrue(partial != null && GemQuality.of(partial.output()) == GemQuality.CRACKED && partial.materials() == 1
                    && partial.levels() == HypercrownConfig.GEM_REPAIR_LEVELS.get(), "one material did not restore one tier");
            GemAnvilEvents.Result full = GemAnvilEvents.result(gem, new ItemStack(Items.DIAMOND_BLOCK, 5), player);
            helper.assertTrue(full != null && GemQuality.of(full.output()) == GemQuality.PRISTINE && full.materials() == 3, "repair did not stop at Pristine");
            helper.assertTrue(GemBinding.ownedBy(full.output(), player), "repair changed the owner");
            helper.assertTrue(GemAnvilEvents.result(gem, new ItemStack(Items.DIRT), player) == null, "repair worked with the wrong material");
            ServerPlayer other = player(helper, "quality_thief");
            helper.assertTrue(GemAnvilEvents.result(gem, one, other) == null, "another player repaired a bound gem");
            helper.assertTrue(GemAnvilEvents.result(full.output(), one, player) == null, "a Pristine gem took a repair");
        } finally {
            player.getInventory().clearContent();
            clearWaiting(player);
        }
        helper.succeed();
    }

    /** However often a gem is dropped, carried through death, delivered or moved between dimensions, there is one copy. */
    @GameTest(template = "test_floor", batch = "personal_gems")
    public static void boundGemsAreNeverCopiedOrLost(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = player(helper, "copy_owner");
        try {
            ItemStack gem = bound(CatastropheGem.THUNDER_DIAMOND, player);
            player.setItemInHand(InteractionHand.OFF_HAND, gem);
            for (int round = 0; round < 3; round++) {
                // Dropped: taken back before it is ever in the world.
                ItemStack toss = player.getOffhandItem().copy();
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                ItemEntity thrown = new ItemEntity(level, player.getX(), player.getY(), player.getZ(), toss);
                thrown.setThrower(player);
                level.addFreshEntity(thrown);
                // Died with it: out of the drops (twice, as if two mods posted the event), and back.
                GemBinding.deliver(player);
                ItemStack carried = player.getInventory().items.stream().filter(s -> GemBinding.ownedBy(s, player)).findFirst().orElse(ItemStack.EMPTY);
                helper.assertFalse(carried.isEmpty(), "round " + round + ": the gem did not come back");
                player.getInventory().clearContent();
                java.util.List<ItemEntity> drops = new java.util.ArrayList<>(List.of(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), carried)));
                GemBinding.takeFromDrops(level.getServer(), drops);
                GemBinding.takeFromDrops(level.getServer(), drops);
                // Delivered on respawn, again on a dimension change, and once more by the tick.
                GemBinding.deliver(player);
                GemBinding.deliver(player);
                GemBinding.deliver(player);
                helper.assertTrue(copies(player) == 1, "round " + round + ": " + copies(player) + " copies");
                ItemStack now = player.getInventory().items.stream().filter(s -> GemBinding.ownedBy(s, player)).findFirst().orElseThrow();
                player.getInventory().clearContent();
                player.setItemInHand(InteractionHand.OFF_HAND, now);
            }
        } finally {
            player.getInventory().clearContent();
            clearWaiting(player);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ copies

    private static ItemStack stamped(CatastropheGem gem, ServerPlayer owner) {
        ItemStack stack = bound(gem, owner);
        GemDuplicates.stamp(owner.getServer(), stack);
        return stack;
    }

    private static List<GemLedger.SetAside> setAside(ServerPlayer player) {
        return GemLedger.get(player.getServer()).setAside(player.getUUID());
    }

    private static String lastReason(ServerPlayer player) {
        List<GemLedger.SetAside> copies = setAside(player);
        return copies.isEmpty() ? "none" : copies.get(copies.size() - 1).reason();
    }

    private static ItemStack home(ServerPlayer player, ItemStack gem) {
        return player.getInventory().items.stream().filter(s -> GemDuplicates.sameGem(s, gem)).findFirst().orElseThrow();
    }

    /**
     * A grave mod copies the inventory on death while the gem leaves the drops and comes home: the grave's copy is taken
     * away once it turns up, in its owner's inventory or anyone else's, and kept aside, and the real one stays.
     */
    @GameTest(template = "test_floor", batch = "personal_gems")
    public static void copiesLeftBehindAreTakenAway(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = player(helper, "grave_owner");
        ServerPlayer other = player(helper, "grave_robber");
        try {
            ItemStack gem = stamped(CatastropheGem.THUNDER_DIAMOND, player);
            player.setItemInHand(InteractionHand.OFF_HAND, gem);
            ItemStack inGrave = gem.copy(), secondGraveCopy = gem.copy();

            player.getInventory().clearContent();
            java.util.List<ItemEntity> drops = new java.util.ArrayList<>(List.of(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), gem.copy())));
            GemBinding.takeFromDrops(level.getServer(), drops);
            GemBinding.deliver(player);
            helper.assertTrue(copies(player) == 1, "the gem did not come home once: " + copies(player));
            helper.assertFalse(GemDuplicates.verified(level.getServer(), inGrave), "the copy left in the grave is still genuine");
            ItemStack home = home(player, gem);
            helper.assertTrue(GemDuplicates.verified(level.getServer(), home), "the gem that came home is not genuine");

            // Taken out of the grave: gone at its first tick, kept aside.
            player.getInventory().items.set(20, inGrave);
            helper.assertTrue(GemDuplicates.check(player, inGrave), "the grave's copy was not taken away");
            helper.assertTrue(copies(player) == 1 && player.getInventory().items.get(20).isEmpty(), "the grave's copy stayed: " + copies(player));
            helper.assertTrue("left_behind".equals(lastReason(player)), "the copy was not kept aside as left behind: " + lastReason(player));
            helper.assertTrue(player.getInventory().items.contains(home), "the real gem was taken instead of the copy");

            // A grave copy in someone else's hands is set aside on its way home, not given to the owner.
            int before = setAside(player).size();
            other.getInventory().items.set(0, secondGraveCopy);
            GemBinding.checkHolder(other, secondGraveCopy);
            helper.assertTrue(other.getInventory().items.get(0).isEmpty(), "another player kept the grave's copy");
            helper.assertTrue(copies(player) == 1 && setAside(player).size() == before + 1, "the grave's copy went home as a second gem");

            // The real one still goes home and back as before, and stays genuine.
            player.getInventory().clearContent();
            level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), home.copy()));
            GemBinding.deliver(player);
            helper.assertTrue(copies(player) == 1 && GemDuplicates.audit(player) == 0, "the real gem was lost or taken on its way home");
        } finally {
            player.getInventory().clearContent();
            other.getInventory().clearContent();
            clearWaiting(player);
        }
        helper.succeed();
    }

    /** An exact second copy goes, wherever it is: the inventory, the reliquary vault or waiting. The first stays. */
    @GameTest(template = "test_floor", batch = "personal_gems")
    public static void twinCopiesAreTakenAway(GameTestHelper helper) {
        ServerPlayer player = player(helper, "twin_owner");
        CrownPlayerData data = CrownHelper.data(player);
        try {
            ItemStack gem = stamped(CatastropheGem.FROST_TOPAZ, player);
            player.setItemInHand(InteractionHand.OFF_HAND, gem);
            player.getInventory().items.set(5, gem.copy());
            data.reliquary.setItem(3, gem.copy());
            CrownWorldData.get(player.getServer()).addReturningGem(player.getUUID(), gem.copy());
            helper.assertTrue(GemDuplicates.audit(player) == 3, "not every twin was taken away");
            helper.assertTrue(player.getOffhandItem() == gem && copies(player) == 1 && data.reliquary.getItem(3).isEmpty(),
                    "the wrong copy stayed, or a twin did: " + copies(player));
            helper.assertTrue("twin".equals(lastReason(player)), "a twin was kept aside as " + lastReason(player));
            helper.assertTrue(GemDuplicates.audit(player) == 0, "the real gem was taken on a second look");
        } finally {
            player.getInventory().clearContent();
            data.reliquary.clearContent();
            clearWaiting(player);
        }
        helper.succeed();
    }

    /**
     * A used-up gem has no genuine copy left; copies can't be used up (anvil, socket); and a gem whose recorded seal is
     * nowhere (the world saved before the player, in a crash) is kept, not lost.
     */
    @GameTest(template = "test_floor", batch = "personal_gems")
    public static void copiesCannotBeUsedAndRealGemsAreNeverLost(GameTestHelper helper) {
        ServerPlayer player = player(helper, "spent_owner");
        try {
            var server = player.getServer();
            // A copy of a gem given up at an anvil: taken away when it turns up.
            ItemStack given = stamped(CatastropheGem.VOID_EMERALD, player);
            ItemStack copy = given.copy();
            GemDuplicates.spend(server, given);
            player.getInventory().items.set(2, copy);
            helper.assertTrue(GemDuplicates.audit(player) == 1 && copies(player) == 0, "a copy of a used-up gem stayed");
            helper.assertTrue("used_up".equals(lastReason(player)), "it was kept aside as " + lastReason(player));

            // A copy left behind can't recharge, be recharged or be set; nor can one gem recharge itself.
            ItemStack real = stamped(CatastropheGem.SOLAR_OPAL, player);
            ItemStack stale = real.copy();
            helper.assertTrue(GemBinding.sendHome(server, real) != GemBinding.Destination.SET_ASIDE, "the real gem was set aside");
            GemBinding.deliver(player);
            ItemStack other = stamped(CatastropheGem.SOLAR_OPAL, player);
            other.setDamageValue(1);
            helper.assertTrue(GemAnvilEvents.result(other, stale, player) == null && GemAnvilEvents.result(stale, other, player) == null,
                    "a copy left behind was used at an anvil");
            helper.assertTrue(GemAnvilEvents.result(other, other.copy(), player) == null, "a gem recharged itself with its own copy");
            helper.assertTrue(GemAnvilEvents.result(other, home(player, real), player) != null, "two real gems could not recharge");
            helper.assertTrue("message.hypercrown.gem.not_genuine".equals(GemActivationHandler.socketRefusal(player, stale,
                    new ItemStack(ModRegistries.HYPERCROWN.get()))), "a copy left behind could be set in a crown");

            // The world was saved before the player: none of their copies has the recorded seal. The one they have stays.
            player.getInventory().clearContent();
            ItemStack lone = stamped(CatastropheGem.WIND_SAPPHIRE, player);
            GemIdentity identity = lone.get(ModRegistries.GEM_IDENTITY.get());
            GemLedger.get(server).record(identity.id(), player.getUUID(), identity.seal() + 1);
            player.setItemInHand(InteractionHand.OFF_HAND, lone);
            helper.assertTrue(GemDuplicates.audit(player) == 0 && player.getOffhandItem() == lone, "a real gem was lost to an out-of-date record");
            helper.assertTrue(GemDuplicates.verified(server, lone), "the kept gem is not genuine afterwards");

            // The record survives a restart.
            GemLedger saved = GemLedger.roundTrip(GemLedger.get(server), player.level().registryAccess());
            helper.assertTrue(saved.entry(identity.id()) != null && saved.entry(identity.id()).seal() == identity.seal()
                    && saved.setAside(player.getUUID()).size() == setAside(player).size(), "the ledger would not survive a restart");
        } finally {
            player.getInventory().clearContent();
            clearWaiting(player);
        }
        helper.succeed();
    }

    /**
     * Gems bound before copies could be told apart: one of each stays (the best), the rest are kept aside, and an
     * operator can give one back as a gem of its own. With removeOldDuplicates off, all stay.
     */
    @GameTest(template = "test_floor", batch = "personal_gems")
    public static void oldDuplicatesKeepTheBest(GameTestHelper helper) {
        ServerPlayer player = player(helper, "old_owner");
        boolean previous = HypercrownConfig.GEM_REMOVE_OLD_DUPLICATES.get();
        try {
            ItemStack worn = bound(CatastropheGem.TECTONIC_JADE, player);
            GemQuality.set(worn, GemQuality.WORN);
            ItemStack pristine = bound(CatastropheGem.TECTONIC_JADE, player);
            ItemStack wind = bound(CatastropheGem.WIND_SAPPHIRE, player);
            player.setItemInHand(InteractionHand.OFF_HAND, worn);
            player.getInventory().items.set(4, pristine);
            player.getInventory().items.set(6, wind);
            helper.assertTrue(GemDuplicates.audit(player) == 1, "not exactly one old duplicate was taken");
            helper.assertTrue(player.getOffhandItem().isEmpty() && player.getInventory().items.get(4) == pristine
                    && player.getInventory().items.get(6) == wind, "the best of the old duplicates was not the one kept");
            helper.assertTrue(pristine.has(ModRegistries.GEM_IDENTITY.get()) && wind.has(ModRegistries.GEM_IDENTITY.get()),
                    "the kept gems were not given identities");
            helper.assertTrue("old_duplicate".equals(lastReason(player)), "it was kept aside as " + lastReason(player));

            // Given back by an operator: a gem of its own, never taken for a copy again.
            ItemStack back = GemDuplicates.restore(player, setAside(player).size() - 1);
            helper.assertFalse(back.isEmpty(), "nothing was given back");
            helper.assertTrue(copies(player) == 3 && GemDuplicates.audit(player) == 0, "the gem given back was lost or taken again: " + copies(player));

            // An old copy turning up next to a gem with an identity goes.
            player.getInventory().items.set(9, bound(CatastropheGem.WIND_SAPPHIRE, player));
            helper.assertTrue(GemDuplicates.audit(player) == 1 && copies(player) == 3, "an old copy stayed beside the gem");

            // With removeOldDuplicates off, old gems all stay (and get identities).
            HypercrownConfig.GEM_REMOVE_OLD_DUPLICATES.set(false);
            player.getInventory().clearContent();
            clearWaiting(player);
            ItemStack a = bound(CatastropheGem.CELESTIAL_SAPPHIRE, player), b = bound(CatastropheGem.CELESTIAL_SAPPHIRE, player);
            player.getInventory().items.set(0, a);
            player.getInventory().items.set(1, b);
            helper.assertTrue(GemDuplicates.audit(player) == 0 && copies(player) == 2 && a.has(ModRegistries.GEM_IDENTITY.get())
                    && b.has(ModRegistries.GEM_IDENTITY.get()), "old gems were taken with removeOldDuplicates off");
        } finally {
            HypercrownConfig.GEM_REMOVE_OLD_DUPLICATES.set(previous);
            player.getInventory().clearContent();
            clearWaiting(player);
        }
        helper.succeed();
    }
}
