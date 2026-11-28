package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.event.GemProtectionCheckEvent;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemProtection;
import com.hooman.hypercrown.network.CrownGemPayload;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Shadowstalk: unseen, untouchable, touching nothing, through blocks but not hard ones or claimed land, felt by those
 * near, never started mid-fight, and a cooldown that grows with the stay. Test players are FakePlayers, which the server
 * never ticks, so the move's parts are called directly.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class ShadowstalkTests {
    private ShadowstalkTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name, double x, int height, double z) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(x, height, z));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        player.setHealth(player.getMaxHealth());
        player.getInventory().clearContent();
        return player;
    }

    private static ItemStack crown(CatastropheGem... gems) {
        ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
        for (CatastropheGem gem : gems) CrownGems.add(crown, gem, false);
        com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown); // every move unlocked: what is tested here is the move itself
        return crown;
    }

    /** In the shadows: hidden from others, untouchable, touching nothing, felt nearby; out again with a cooldown by the stay. */
    @GameTest(template = "test_floor", batch = "shadowstalk")
    public static void shadowstalkHidesAndTouchesNothing(GameTestHelper helper) {
        ServerPlayer stalker = player(helper, "stalker", 1.5, 60, 1.5);
        ServerPlayer near = player(helper, "near", 4.5, 60, 1.5);
        ServerPlayer far = player(helper, "far", 30.5, 60, 1.5);
        CrownPlayerData data = CrownHelper.data(stalker);
        List<Husk> husks = new ArrayList<>();
        try {
            helper.assertTrue(CrownMoves.move(CatastropheGem.SHADOW_AMETHYST, 1) == Ability.SHADOWSTALK && CrownMoves.slotOf(Ability.SHADOWSTALK) == 1
                    && CrownGems.source(Ability.SHADOWSTALK) == CatastropheGem.SHADOW_AMETHYST, "Shadowstalk is not the Shadow Amethyst's second move");
            ItemStack crown = crown(CatastropheGem.SHADOW_AMETHYST, CatastropheGem.TIME_QUARTZ);
            stalker.setItemSlot(EquipmentSlot.HEAD, crown);
            long now = CrownHelper.serverTime(stalker);
            data.startCooldown(Ability.SHADOWSTALK, 0, 0);

            // Not mid-fight.
            data.lastPvpTick = now;
            ActiveAbilities.handle(stalker, Ability.SHADOWSTALK, false, false);
            helper.assertFalse(Shadowstalk.phased(stalker), "Shadowstalk started straight after a fight");
            data.lastPvpTick = now - 20L * (com.hooman.hypercrown.config.HypercrownConfig.ESCAPE_LOCK_SECONDS.get() + 1);

            // In: flying, hidden from other players, with no cooldown until it ends.
            ActiveAbilities.handle(stalker, Ability.SHADOWSTALK, false, false);
            helper.assertTrue(Shadowstalk.phased(stalker), "Shadowstalk did not start");
            helper.assertTrue(stalker.mayFly() && stalker.getAbilities().flying, "a player in the shadows can't fly");
            helper.assertTrue(data.remaining(Ability.SHADOWSTALK, now) == 0, "Shadowstalk's cooldown started before it ended");
            helper.assertTrue(Shadowstalk.ticksLeft(stalker) == Shadowstalk.fullTicks(), "a stay is not the full length");
            helper.assertFalse(stalker.broadcastToPlayer(near), "a player in the shadows is still sent to others");
            helper.assertTrue(near.broadcastToPlayer(stalker), "a player in the shadows stopped seeing others");

            // Untouchable, bar the void.
            var hit = new LivingIncomingDamageEvent(stalker, new DamageContainer(stalker.damageSources().generic(), 5));
            helper.assertTrue(NeoForge.EVENT_BUS.post(hit).isCanceled(), "a player in the shadows can be hurt");
            var fall = new LivingIncomingDamageEvent(stalker, new DamageContainer(stalker.damageSources().fellOutOfWorld(), 5));
            helper.assertFalse(NeoForge.EVENT_BUS.post(fall).isCanceled(), "the void can't hurt a player in the shadows");
            Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(1, 1, 1));
            husks.add(husk);
            var hunt = new LivingChangeTargetEvent(husk, stalker, LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
            helper.assertTrue(NeoForge.EVENT_BUS.post(hunt).isCanceled(), "a mob could target a player in the shadows");

            // Touching nothing: no attacking, no using blocks, no other moves, no switching the crown's gem.
            helper.assertTrue(NeoForge.EVENT_BUS.post(new AttackEntityEvent(stalker, husk)).isCanceled(), "a player in the shadows could attack");
            BlockPos chest = helper.absolutePos(new BlockPos(1, 1, 1));
            var open = new PlayerInteractEvent.RightClickBlock(stalker, InteractionHand.MAIN_HAND, chest,
                    new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
            helper.assertTrue(NeoForge.EVENT_BUS.post(open).isCanceled(), "a player in the shadows could use a block");
            ActiveAbilities.handle(stalker, Ability.PHASE_DASH, false, false);
            helper.assertTrue(data.remaining(Ability.PHASE_DASH, now) == 0, "another move worked from the shadows");
            var select = new CrownGemPayload(CrownGemPayload.SELECT, CatastropheGem.TIME_QUARTZ.ordinal(), 0);
            helper.assertFalse(CrownGemPayload.apply(stalker, select), "the crown switched gems in the shadows");
            helper.assertTrue(CrownGems.active(crown).gem() == CatastropheGem.SHADOW_AMETHYST, "the crown left the Shadow Amethyst");

            // Felt nearby, not far off.
            Shadowstalk.watchNow(stalker, List.of(stalker, near, far));
            helper.assertTrue(Shadowstalk.toldWatched(near), "a player beside someone in the shadows didn't feel watched");
            helper.assertFalse(Shadowstalk.toldWatched(far), "a player far away felt watched");

            // Not straight back out (a held key's repeat), but a moment later, yes.
            ActiveAbilities.handle(stalker, Ability.SHADOWSTALK, false, false);
            helper.assertTrue(Shadowstalk.phased(stalker), "Shadowstalk's key stepped straight back out (a held key's repeat would)");
            data.shadowstalkStart -= 20;

            // Out: flight gone, seen again, and the shortest cooldown after so short a stay.
            ActiveAbilities.handle(stalker, Ability.SHADOWSTALK, false, false);
            helper.assertFalse(Shadowstalk.phased(stalker), "Shadowstalk's key did not bring them out");
            helper.assertFalse(stalker.mayFly(), "flight stayed after the shadows");
            helper.assertTrue(stalker.broadcastToPlayer(near), "a player out of the shadows is still hidden");
            long cooldown = data.remaining(Ability.SHADOWSTALK, CrownHelper.serverTime(stalker));
            helper.assertTrue(cooldown > 0 && cooldown == Shadowstalk.cooldownAfter(stalker, 20), "the cooldown after a short stay is " + cooldown);
            ActiveAbilities.handle(stalker, Ability.SHADOWSTALK, false, false);
            helper.assertFalse(Shadowstalk.phased(stalker), "Shadowstalk started again during its cooldown");

            // A longer stay, a longer cooldown: shortest to longest.
            int shortest = Shadowstalk.cooldownAfter(stalker, 0), half = Shadowstalk.cooldownAfter(stalker, Shadowstalk.fullTicks() / 2),
                    full = Shadowstalk.cooldownAfter(stalker, Shadowstalk.fullTicks()), over = Shadowstalk.cooldownAfter(stalker, Shadowstalk.fullTicks() * 3L);
            helper.assertTrue(shortest < half && half < full && full == over, "cooldowns by stay: " + shortest + ", " + half + ", " + full + ", " + over);
            helper.assertTrue(full == ActiveAbilities.cooldown(stalker, Ability.SHADOWSTALK,
                    com.hooman.hypercrown.config.HypercrownConfig.SHADOWSTALK_COOLDOWN_MAX.get() * 20), "a full stay's cooldown is not the longest");

            // Taking the crown off ends it (the tick checks this; here it is asked directly).
            data.startCooldown(Ability.SHADOWSTALK, 0, 0);
            ActiveAbilities.handle(stalker, Ability.SHADOWSTALK, false, false);
            helper.assertTrue(Shadowstalk.phased(stalker), "Shadowstalk did not start a second time");
            stalker.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            helper.assertFalse(CrownHelper.has(stalker, Ability.SHADOWSTALK), "Shadowstalk stayed with the crown off");
            Shadowstalk.end(stalker, Shadowstalk.End.LOST);
            helper.assertFalse(Shadowstalk.phased(stalker), "ending Shadowstalk left them in the shadows");
        } finally {
            Shadowstalk.end(stalker, Shadowstalk.End.LOST);
            husks.forEach(Husk::discard);
            stalker.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
            CrownHelper.data(near).watchedNoticeAt = -10_000;
        }
        helper.succeed();
    }

    /**
     * The escape lock: Anchor's return (not setting it) and Shadowstalk are held for three minutes after a hit either
     * way, not only fifteen seconds, and the fight's time is kept through a save (a relog doesn't clear it).
     */
    @GameTest(template = "test_floor", batch = "shadowstalk")
    public static void escapeMovesAreLockedInAFight(GameTestHelper helper) {
        ServerPlayer wearer = player(helper, "fighter", 1.5, 60, 1.5);
        CrownPlayerData data = CrownHelper.data(wearer);
        try {
            ItemStack crown = crown(CatastropheGem.TECTONIC_JADE, CatastropheGem.SHADOW_AMETHYST);
            wearer.setItemSlot(EquipmentSlot.HEAD, crown);
            long now = CrownHelper.serverTime(wearer);
            int lock = com.hooman.hypercrown.config.HypercrownConfig.ESCAPE_LOCK_SECONDS.get() * 20;
            helper.assertTrue(lock >= 120 * 20, "the escape lock is shorter than two minutes: " + lock / 20 + "s");
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);

            // Setting the anchor is free, even mid-fight.
            data.lastPvpTick = now;
            data.anchorPos = null;
            ActiveAbilities.handle(wearer, Ability.ANCHOR, true, false);
            helper.assertTrue(data.anchorPos != null, "the anchor couldn't be set during a fight");

            // Returning: not straight after a hit, nor near the end of the lock; then it works.
            ActiveAbilities.handle(wearer, Ability.ANCHOR, false, false);
            helper.assertTrue(data.remaining(Ability.ANCHOR, now) == 0, "Anchor returned straight after a hit");
            data.lastPvpTick = now - lock + 200;
            helper.assertTrue(CrownHelper.escapeLockLeft(wearer) == 200, "the lock's time left is " + CrownHelper.escapeLockLeft(wearer));
            ActiveAbilities.handle(wearer, Ability.ANCHOR, false, false);
            helper.assertTrue(data.remaining(Ability.ANCHOR, now) == 0, "Anchor returned ten seconds before the lock ended");
            data.lastPvpTick = now - lock - 1;
            helper.assertTrue(CrownHelper.escapeLockLeft(wearer) == 0, "the lock outlasted itself");
            ActiveAbilities.handle(wearer, Ability.ANCHOR, false, false);
            helper.assertTrue(data.remaining(Ability.ANCHOR, now) > 0, "Anchor didn't return once the lock was over");

            // Shadowstalk too, under the same lock.
            CrownGems.select(crown, CatastropheGem.SHADOW_AMETHYST);
            data.lastPvpTick = now - 20 * 20;
            ActiveAbilities.handle(wearer, Ability.SHADOWSTALK, false, false);
            helper.assertFalse(Shadowstalk.phased(wearer), "Shadowstalk started twenty seconds after a hit");

            // The fight's time is saved with the player.
            data.lastPvpTick = now - 77;
            CrownPlayerData reloaded = new CrownPlayerData();
            reloaded.deserializeNBT(helper.getLevel().registryAccess(), data.serializeNBT(helper.getLevel().registryAccess()));
            helper.assertTrue(reloaded.lastPvpTick == now - 77, "the last fight was forgotten on reload: " + reloaded.lastPvpTick);
        } finally {
            Shadowstalk.end(wearer, Shadowstalk.End.LOST);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            for (Ability ability : Ability.values()) data.startCooldown(ability, 0, 0);
            data.lastPvpTick = -10_000;
            data.anchorPos = null;
            data.anchorDim = null;
        }
        helper.succeed();
    }

    /** The chunk a test treats as claimed, or null. */
    private static volatile ChunkPos claimed;
    private static boolean listening;

    private static void claims(GemProtectionCheckEvent event) {
        ChunkPos chunk = claimed;
        if (chunk != null && new ChunkPos(event.center()).equals(chunk)) event.setCanceled(true);
    }

    /** Through stone, not through obsidian, bedrock, the bottom of the world or a claim; out of a wall to the nearest open place. */
    @GameTest(template = "test_floor", batch = "shadowstalk")
    public static void shadowstalkStopsAtHardBlocks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer stalker = player(helper, "wall_walker", 1.5, 70, 1.5);
        List<BlockPos> placed = new ArrayList<>();
        boolean claimsWereAllowed = com.hooman.hypercrown.config.HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.get();
        try {
            helper.assertFalse(Shadowstalk.unpassable(level, BlockPos.ZERO, Blocks.ENDER_CHEST.defaultBlockState()), "an ender chest stops the shadows");
            helper.assertFalse(Shadowstalk.unpassable(level, BlockPos.ZERO, Blocks.STONE.defaultBlockState()), "stone stops the shadows");
            for (var block : List.of(Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN, Blocks.NETHERITE_BLOCK, Blocks.ANCIENT_DEBRIS, Blocks.BEDROCK, Blocks.BARRIER))
                helper.assertTrue(Shadowstalk.unpassable(level, BlockPos.ZERO, block.defaultBlockState()), block + " doesn't stop the shadows");

            // A wall of stone, then one of obsidian, then bedrock, along +Z.
            BlockPos origin = BlockPos.containing(stalker.position());
            for (int y = 0; y < 3; y++)
                for (int x = -3; x <= 3; x++) { // wide enough that sliding along a wall stays in front of it
                    placed.add(origin.offset(x, y, 3));
                    level.setBlockAndUpdate(origin.offset(x, y, 3), Blocks.STONE.defaultBlockState());
                    placed.add(origin.offset(x, y, 6));
                    level.setBlockAndUpdate(origin.offset(x, y, 6), Blocks.OBSIDIAN.defaultBlockState());
                    placed.add(origin.offset(x, y, -3));
                    level.setBlockAndUpdate(origin.offset(x, y, -3), Blocks.BEDROCK.defaultBlockState());
                }
            Vec3 start = stalker.position();
            Vec3 inStone = start.add(0, 0, 3.0);
            helper.assertTrue(Shadowstalk.resolve(stalker, start, inStone, null).distanceTo(inStone) < 1e-6, "the shadows were stopped by stone");
            Vec3 throughObsidian = start.add(0, 0, 6.0);
            Vec3 stopped = Shadowstalk.resolve(stalker, inStone, throughObsidian, null);
            double face = origin.getZ() + 6 - stalker.getBbWidth() / 2.0;
            helper.assertTrue(stopped.z <= face + 1e-6 && stopped.z > face - 0.45, "obsidian didn't stop the shadows at its face: " + stopped.z + " vs " + face);
            // Sliding along it: sideways movement against the wall still goes through.
            Vec3 slide = Shadowstalk.resolve(stalker, stopped, stopped.add(1.0, 0, 1.0), null);
            helper.assertTrue(slide.x > stopped.x + 0.9 && slide.z <= face + 1e-6, "pressing into obsidian stuck instead of sliding: " + slide);
            Vec3 back = Shadowstalk.resolve(stalker, start, start.add(0, 0, -3.0), null);
            helper.assertTrue(back.z > origin.getZ() - 2 - 1e-6, "bedrock didn't stop the shadows");
            AABB underWorld = stalker.getBoundingBox().move(0, level.getMinBuildHeight() - stalker.getY() - 1, 0);
            helper.assertTrue(Shadowstalk.blocked(stalker, underWorld, null), "the shadows go below the world");

            // Claimed land: its blocks are solid to the shadows, its air isn't.
            if (!listening) {
                NeoForge.EVENT_BUS.addListener(ShadowstalkTests::claims);
                listening = true;
            }
            com.hooman.hypercrown.config.HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(false);
            claimed = new ChunkPos(origin.offset(0, 0, 3));
            GemProtection protection = new GemProtection(level, stalker);
            boolean stoneClaimed = new ChunkPos(origin.offset(0, 0, 3)).equals(new ChunkPos(origin));
            Vec3 intoClaim = Shadowstalk.resolve(stalker, start, inStone, protection);
            helper.assertTrue(intoClaim.z < origin.getZ() + 3 - stalker.getBbWidth() / 2.0 + 1e-6,
                    "stone in claimed land didn't stop the shadows (same chunk as start: " + stoneClaimed + ")");

            // Out of a wall: to the nearest place they fit.
            claimed = null;
            Vec3 buried = Vec3.atBottomCenterOf(origin.offset(0, 0, 3));
            Vec3 out = Shadowstalk.safeSpot(stalker, buried);
            helper.assertTrue(out != null && level.noCollision(stalker, stalker.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(out))
                    && out.distanceTo(buried) <= 3, "no open place found next to a stone wall: " + out);
        } finally {
            claimed = null;
            com.hooman.hypercrown.config.HypercrownConfig.ALLOW_GEMS_IN_CLAIMED_LAND.set(claimsWereAllowed);
            for (BlockPos pos : placed) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }
}
