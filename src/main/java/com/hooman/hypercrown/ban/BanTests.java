package com.hooman.hypercrown.ban;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.event.DeathDrops;
import com.hooman.hypercrown.event.GemSocketEvents;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.item.CraftedBy;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Bans by vote (the rules, calling, voting, passing, failing, lifting, running out, and what a ban stops), death drops
 * that resist fire and blasts, and gear that remembers its maker. The ban tests change the world's bans and the
 * config, so each runs in a batch of its own and puts everything back.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class BanTests {
    private BanTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        player.getInventory().clearContent();
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    /** Clears every ban, vote and cooldown, and the clock skew. */
    private static void clear(MinecraftServer server) {
        BanData data = BanData.get(server);
        data.bans.clear();
        data.votes.clear();
        data.clearCooldowns();
        Bans.skewClockForTests(0);
        Bans.rebuild(server);
    }

    private record Saved(int minutes, int minVoters, double turnout, double pass, int playtime, int cooldown, int retry, boolean votes, boolean mods) {
        static Saved now() {
            return new Saved(HypercrownConfig.BAN_VOTE_MINUTES.get(), HypercrownConfig.BAN_MIN_VOTERS.get(), HypercrownConfig.BAN_TURNOUT_SHARE.get(),
                    HypercrownConfig.BAN_PASS_SHARE.get(), HypercrownConfig.BAN_MIN_PLAYTIME_MINUTES.get(), HypercrownConfig.BAN_PROPOSAL_COOLDOWN_HOURS.get(),
                    HypercrownConfig.BAN_RETRY_HOURS.get(), HypercrownConfig.BAN_VOTES.get(), HypercrownConfig.BAN_ALLOW_MODS.get());
        }

        void restore() {
            HypercrownConfig.BAN_VOTE_MINUTES.set(minutes);
            HypercrownConfig.BAN_MIN_VOTERS.set(minVoters);
            HypercrownConfig.BAN_TURNOUT_SHARE.set(turnout);
            HypercrownConfig.BAN_PASS_SHARE.set(pass);
            HypercrownConfig.BAN_MIN_PLAYTIME_MINUTES.set(playtime);
            HypercrownConfig.BAN_PROPOSAL_COOLDOWN_HOURS.set(cooldown);
            HypercrownConfig.BAN_RETRY_HOURS.set(retry);
            HypercrownConfig.BAN_VOTES.set(votes);
            HypercrownConfig.BAN_ALLOW_MODS.set(mods);
        }
    }

    /** A vote needs the larger of minVoters and turnoutShare of those online, and at least passShare of it yes. */
    @GameTest(template = "test_floor", batch = "bans_rules")
    public static void banVotesNeedTurnoutAndShare(GameTestHelper helper) {
        Saved saved = Saved.now();
        try {
            HypercrownConfig.BAN_MIN_VOTERS.set(3);
            HypercrownConfig.BAN_TURNOUT_SHARE.set(0.5);
            HypercrownConfig.BAN_PASS_SHARE.set(0.6);
            helper.assertTrue(Bans.needed(0) == 3 && Bans.needed(4) == 3 && Bans.needed(10) == 5 && Bans.needed(11) == 6, "votes needed are wrong");
            helper.assertTrue(Bans.passes(3, 0, 2), "3-0 with 2 online did not pass");
            helper.assertFalse(Bans.passes(2, 0, 2), "2 votes passed where 3 are needed");
            helper.assertTrue(Bans.passes(3, 2, 2), "3-2 (60%) did not pass");
            helper.assertFalse(Bans.passes(2, 2, 2), "2-2 passed");
            helper.assertFalse(Bans.passes(4, 0, 10), "4 votes passed with 10 online (5 needed)");
            helper.assertTrue(Bans.passes(5, 0, 10), "5-0 with 10 online did not pass");
            helper.assertTrue(BanText.parse("3d") == 72 && BanText.parse("12h") == 12 && BanText.parse("permanent") == 0 && BanText.parse("soon") == -1,
                    "lengths don't read");
            helper.assertTrue(BanText.token(72).equals("3d") && BanText.token(0).equals("permanent"), "lengths don't write");
        } finally {
            saved.restore();
        }
        helper.succeed();
    }

    /** Calling, refusing, voting, passing, failing, lifting and running out, as the rules say. */
    @GameTest(template = "test_floor", batch = "bans_votes")
    public static void playersVoteToBanAndLift(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Saved saved = Saved.now();
        clear(server);
        try {
            HypercrownConfig.BAN_MIN_PLAYTIME_MINUTES.set(0);
            HypercrownConfig.BAN_MIN_VOTERS.set(2);
            HypercrownConfig.BAN_TURNOUT_SHARE.set(0.0);
            HypercrownConfig.BAN_PASS_SHARE.set(0.6);
            HypercrownConfig.BAN_PROPOSAL_COOLDOWN_HOURS.set(12);
            HypercrownConfig.BAN_RETRY_HOURS.set(12);
            HypercrownConfig.BAN_VOTES.set(true);
            HypercrownConfig.BAN_ALLOW_MODS.set(true);
            ServerPlayer a = player(helper, "ban_a"), b = player(helper, "ban_b"), c = player(helper, "ban_c");
            BanTarget mace = BanTarget.item(Items.MACE);
            BanData data = BanData.get(server);

            helper.assertTrue(Bans.propose(a, mace, false, 72, "too strong") == null, "a vote couldn't be called");
            BanVote vote = data.voteOn(mace);
            helper.assertTrue(vote != null && vote.yes() == 1 && vote.reason.equals("too strong"), "the vote isn't open with its caller's yes");
            helper.assertTrue(Bans.propose(a, BanTarget.item(Items.TRIDENT), false, 24, "") != null, "a player called two votes in a row");
            helper.assertTrue(Bans.propose(b, mace, false, 24, "") != null, "a second vote on the same thing opened");
            helper.assertTrue(Bans.propose(c, BanTarget.mod("minecraft"), false, 24, "") != null, "the game itself could be voted out");
            helper.assertTrue(Bans.propose(c, BanTarget.item(Items.TRIDENT), false, 5, "") != null, "a length not on offer was accepted");
            helper.assertTrue(Bans.propose(c, BanTarget.mod("no_such_mod"), false, 24, "") != null, "a mod that isn't there was accepted");

            helper.assertTrue(Bans.vote(b, vote.id, false) == null && Bans.vote(b, vote.id, true) == null && vote.yes() == 2 && vote.no() == 0,
                    "changing a vote didn't count once");
            long before = Bans.now();
            Bans.closeNow(server, vote.id);
            Ban ban = BanBook.server().find(new ItemStack(Items.MACE));
            helper.assertTrue(ban != null && ban.byVote() && ban.yes() == 2 && ban.reason().equals("too strong"), "the passed vote didn't ban the mace");
            helper.assertTrue(Math.abs(ban.until() - (before + 72 * BanText.HOUR)) < 60_000, "the ban isn't 3 days long");
            helper.assertTrue(Bans.propose(c, mace, false, 24, "") != null, "a banned thing could be voted on again");

            // A vote to lift it with only one voter fails, and can't be called again for a while.
            helper.assertTrue(Bans.propose(c, mace, true, 0, "") == null, "a vote to lift couldn't be called");
            Bans.closeNow(server, data.voteOn(mace).id);
            helper.assertTrue(BanBook.server().find(new ItemStack(Items.MACE)) != null, "a lift vote with too few votes passed");
            data.lastProposal.remove(b.getUUID());
            helper.assertTrue(Bans.propose(b, mace, true, 0, "") != null, "a failed vote could be called again at once");
            helper.assertTrue(data.history().get(0).outcome() == BanRecord.Outcome.STAYS, "the failed lift isn't in the history");

            // Three days on, it runs out.
            Bans.skewClockForTests(73 * BanText.HOUR);
            Bans.tick(server);
            helper.assertTrue(BanBook.server().find(new ItemStack(Items.MACE)) == null && data.ban(mace) == null, "the ban didn't run out");
            helper.assertTrue(data.history().get(0).outcome() == BanRecord.Outcome.EXPIRED, "the ban's end isn't in the history");

            // An open vote closes by itself when its time is up.
            Bans.skewClockForTests(0);
            data.clearCooldowns();
            helper.assertTrue(Bans.propose(a, BanTarget.item(Items.TRIDENT), false, 24, "") == null, "a vote couldn't be called");
            Bans.vote(c, data.voteOn(BanTarget.item(Items.TRIDENT)).id, true);
            Bans.skewClockForTests(HypercrownConfig.BAN_VOTE_MINUTES.get() * BanText.MINUTE + 1000);
            Bans.tick(server);
            helper.assertTrue(data.voteOn(BanTarget.item(Items.TRIDENT)) == null && BanBook.server().find(new ItemStack(Items.TRIDENT)) != null,
                    "the vote didn't close and pass when its time was up");
            // And an operator can lift what a vote banned.
            helper.assertTrue(Bans.adminLift(server, BanTarget.item(Items.TRIDENT), "test"), "the operator couldn't lift the ban");
            helper.assertTrue(BanBook.server().find(new ItemStack(Items.TRIDENT)) == null, "the lifted ban still applies");
        } finally {
            clear(server);
            saved.restore();
        }
        helper.succeed();
    }

    /** A banned thing can't be used from the hand, swung, worn or used as a totem; creative players aren't held to it. */
    @GameTest(template = "test_floor", batch = "bans_use")
    public static void bannedThingsCantBeUsed(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        clear(server);
        try {
            for (var item : List.of(Items.MACE, Items.ELYTRA, Items.TOTEM_OF_UNDYING, Items.TNT, Items.GOLDEN_APPLE))
                Bans.adminBan(server, BanTarget.item(item), 0, "", "test");
            ServerPlayer player = player(helper, "ban_user");

            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE));
            helper.assertTrue(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND)).isCanceled(),
                    "a banned apple could be eaten");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
            helper.assertFalse(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND)).isCanceled(),
                    "bread was refused");

            BlockPos floor = helper.absolutePos(new BlockPos(1, 0, 1));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TNT));
            var place = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, floor,
                    new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false)));
            helper.assertTrue(place.isCanceled() && place.getUseItem() == TriState.FALSE, "banned TNT could be placed");
            // Nor put into a block that takes items (a flower pot here), though the block's empty-handed use is still allowed.
            BlockPos pot = helper.absolutePos(new BlockPos(1, 1, 2));
            helper.getLevel().setBlockAndUpdate(pot, net.minecraft.world.level.block.Blocks.FLOWER_POT.defaultBlockState());
            Bans.adminBan(server, BanTarget.item(Items.POPPY), 0, "", "test");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.POPPY));
            var potted = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pot,
                    new BlockHitResult(Vec3.atCenterOf(pot), Direction.UP, pot, false)));
            helper.assertTrue(potted.isCanceled() && helper.getLevel().getBlockState(pot).is(net.minecraft.world.level.block.Blocks.FLOWER_POT),
                    "a banned poppy went into a flower pot");

            Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(2, 1, 2));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.MACE));
            helper.assertTrue(NeoForge.EVENT_BUS.post(new AttackEntityEvent(player, husk)).isCanceled(), "a banned mace could be swung");

            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
            helper.assertTrue(BanEnforcer.takeOffBanned(player) == 1 && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
                    && player.getInventory().contains(new ItemStack(Items.ELYTRA)), "a banned elytra stayed on, or was lost");

            helper.assertTrue(NeoForge.EVENT_BUS.post(new LivingUseTotemEvent(player, helper.getLevel().damageSources().generic(),
                    new ItemStack(Items.TOTEM_OF_UNDYING), InteractionHand.OFF_HAND)).isCanceled(), "a banned totem saved its holder");

            player.setGameMode(GameType.CREATIVE);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE));
            helper.assertFalse(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND)).isCanceled(),
                    "a creative player was held to a ban");
            player.setGameMode(GameType.SURVIVAL);
            helper.assertTrue(BanBook.server().find(new ItemStack(Items.WRITABLE_BOOK)) == null, "something not banned is banned");
        } finally {
            clear(server);
        }
        helper.succeed();
    }

    /**
     * A crafting ban: the thing can still be used, but can't be taken from a crafting grid's result (creative players
     * aren't held to it), and isn't a ban on use; lifting it lets it be crafted again.
     */
    @GameTest(template = "test_floor", batch = "bans_craft")
    public static void craftingBansStopCraftingNotUse(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        clear(server);
        try {
            Bans.adminBan(server, BanTarget.item(Items.GOLDEN_APPLE), 0, "", "test", true);
            helper.assertTrue(BanBook.server().find(new ItemStack(Items.GOLDEN_APPLE)) == null, "a crafting ban stopped use");
            helper.assertTrue(BanBook.server().craftBan(new ItemStack(Items.GOLDEN_APPLE)) != null, "the crafting ban isn't there");
            helper.assertTrue(BanBook.server().craftBan(new ItemStack(Items.BREAD)) == null, "something not banned is banned from crafting");

            ServerPlayer player = player(helper, "ban_crafter");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE));
            helper.assertFalse(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND)).isCanceled(),
                    "an apple banned only from crafting couldn't be eaten");

            // The inventory's crafting result: not to be taken while banned from crafting.
            var result = player.inventoryMenu.getSlot(net.minecraft.world.inventory.InventoryMenu.RESULT_SLOT);
            helper.assertTrue(result instanceof net.minecraft.world.inventory.ResultSlot, "slot 0 isn't the crafting result");
            result.set(new ItemStack(Items.GOLDEN_APPLE));
            helper.assertFalse(result.mayPickup(player), "an apple banned from crafting could be taken from the crafting grid");
            result.set(new ItemStack(Items.BREAD));
            helper.assertTrue(result.mayPickup(player), "bread couldn't be taken from the crafting grid");
            result.set(new ItemStack(Items.GOLDEN_APPLE));
            player.setGameMode(GameType.CREATIVE);
            helper.assertTrue(result.mayPickup(player), "a creative player was held to a crafting ban");
            player.setGameMode(GameType.SURVIVAL);

            // Lifted, it can be crafted again.
            helper.assertTrue(Bans.adminLift(server, BanTarget.item(Items.GOLDEN_APPLE), "test"), "the crafting ban couldn't be lifted");
            helper.assertTrue(result.mayPickup(player), "a lifted crafting ban still stopped crafting");
            result.set(ItemStack.EMPTY);

            // Saved and loaded, it is still a crafting ban.
            Ban saved = Ban.load(new Ban(BanTarget.item(Items.TNT), 1, 0, 0, 0, "test", "", true).save());
            helper.assertTrue(saved != null && saved.craftOnly(), "a crafting ban didn't survive saving");
        } finally {
            clear(server);
        }
        helper.succeed();
    }

    /** A banned gem is off everywhere: both its forms, in a worn crown, and set in a weapon; lifting it turns it back on. */
    @GameTest(template = "test_floor", batch = "bans_gems")
    public static void bannedGemsAreOffEverywhere(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        clear(server);
        try {
            ServerPlayer player = player(helper, "ban_gems");
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            CrownGems.add(crown, CatastropheGem.CELESTIAL_SAPPHIRE, false);
            player.setItemSlot(EquipmentSlot.HEAD, crown);
            ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
            sword.set(ModRegistries.SOCKETED_CATASTROPHE_GEM.get(), CatastropheGem.CELESTIAL_SAPPHIRE.id());
            helper.assertTrue(CrownHelper.has(player, Ability.FLIGHT) && GemSocketEvents.procAllowed(player, sword), "the gem doesn't work before the ban");

            Bans.adminBan(server, BanTarget.item(ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(CatastropheGem.CELESTIAL_SAPPHIRE).get()), 24, "", "test");
            helper.assertTrue(BanBook.server().find(CatastropheGem.CELESTIAL_SAPPHIRE.stack()) != null, "banning the enhanced form didn't ban the gem");
            helper.assertFalse(CrownHelper.has(player, Ability.FLIGHT), "a crown still gives a banned gem's passive");
            helper.assertFalse(CrownHelper.has(player, Ability.STAR_WHEEL), "a crown still gives a banned gem's move");
            helper.assertFalse(GemSocketEvents.procAllowed(player, sword), "a banned gem set in a weapon still works");

            Bans.adminLift(server, BanTarget.item(ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(CatastropheGem.CELESTIAL_SAPPHIRE).get()), "test");
            helper.assertTrue(CrownHelper.has(player, Ability.FLIGHT), "lifting the ban didn't give the gem back");

            Bans.adminBan(server, BanTarget.item(ModRegistries.HYPERCROWN.get()), 0, "", "test");
            helper.assertFalse(CrownHelper.has(player, Ability.FLIGHT), "a banned crown still works");
            helper.assertTrue(BanEnforcer.takeOffBanned(player) == 1 && player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "a banned crown stayed on");
        } finally {
            clear(server);
        }
        helper.succeed();
    }

    /** A tag bans every item in it, a set bans its items together; both are named, voted, protected and lifted as one. */
    @GameTest(template = "test_floor", batch = "bans_groups")
    public static void tagsAndSetsBanTheirItems(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Saved saved = Saved.now();
        List<? extends String> protectedBefore = List.copyOf(HypercrownConfig.BAN_PROTECTED.get());
        clear(server);
        try {
            BanTarget set = BanTarget.set(List.of(Items.TRIDENT, Items.MACE, Items.MACE));
            helper.assertTrue(set != null && set.kind() == BanTarget.Kind.SET && set.encode().equals("set:minecraft:mace,minecraft:trident")
                    && set.equals(BanTarget.decode(set.encode())), "a set doesn't read back as itself");
            helper.assertTrue(BanTarget.set(List.of(Items.MACE, Items.AIR)).kind() == BanTarget.Kind.ITEM, "a set of one item isn't that item");
            BanTarget swords = BanTarget.tag(net.minecraft.resources.ResourceLocation.withDefaultNamespace("swords"));
            helper.assertTrue(swords.equals(BanTarget.decode("tag:#minecraft:swords")) && swords.exists() && swords.tagItems().contains(Items.DIAMOND_SWORD),
                    "the swords tag doesn't read or hold the diamond sword");

            Bans.adminBan(server, swords, 24, "", "test");
            helper.assertTrue(BanBook.server().find(new ItemStack(Items.DIAMOND_SWORD)) != null && BanBook.server().find(new ItemStack(Items.WOODEN_SWORD)) != null,
                    "a tag ban didn't ban the swords in it");
            helper.assertTrue(BanBook.server().find(new ItemStack(Items.MACE)) == null, "a tag ban banned something not in it");
            ServerPlayer player = player(helper, "ban_groups");
            Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(2, 1, 2));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            helper.assertTrue(NeoForge.EVENT_BUS.post(new AttackEntityEvent(player, husk)).isCanceled(), "a sword under a tag ban could be swung");

            Bans.adminBan(server, set, 24, "", "test");
            helper.assertTrue(BanBook.server().find(new ItemStack(Items.MACE)) != null && BanBook.server().find(new ItemStack(Items.TRIDENT)) != null,
                    "a set ban didn't ban its items");
            helper.assertTrue(BanBook.server().find(new ItemStack(Items.BOW)) == null, "a set ban banned something not in it");

            HypercrownConfig.BAN_MIN_PLAYTIME_MINUTES.set(0);
            HypercrownConfig.BAN_MIN_VOTERS.set(1);
            HypercrownConfig.BAN_TURNOUT_SHARE.set(0.0);
            HypercrownConfig.BAN_PROPOSAL_COOLDOWN_HOURS.set(0);
            HypercrownConfig.BAN_PROTECTED.set(List.of("minecraft", "#minecraft:logs", "minecraft:oak_planks"));
            helper.assertTrue(Bans.propose(player, BanTarget.tag(net.minecraft.resources.ResourceLocation.withDefaultNamespace("logs")), false, 24, "") != null,
                    "a protected tag could be voted on");
            helper.assertTrue(Bans.propose(player, BanTarget.tag(net.minecraft.resources.ResourceLocation.withDefaultNamespace("planks")), false, 24, "") != null,
                    "a tag holding a protected item could be voted on");
            helper.assertTrue(Bans.propose(player, BanTarget.set(List.of(Items.OAK_PLANKS, Items.STICK)), false, 24, "") != null,
                    "a set holding a protected item could be voted on");
            helper.assertTrue(Bans.propose(player, BanTarget.set(List.of(Items.IRON_SWORD, Items.GOLDEN_SWORD)), false, 24, "") != null,
                    "a set already banned by a tag could be voted on");
            helper.assertTrue(Bans.propose(player, BanTarget.tag(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("hypercrown", "no_such_tag")), false, 24, "") != null,
                    "an empty tag could be voted on");

            BanTarget axes = BanTarget.tag(net.minecraft.resources.ResourceLocation.withDefaultNamespace("axes"));
            helper.assertTrue(Bans.propose(player, axes, false, 24, "") == null, "a vote on a tag couldn't be called");
            Bans.closeNow(server, BanData.get(server).voteOn(axes).id);
            helper.assertTrue(BanBook.server().find(new ItemStack(Items.NETHERITE_AXE)) != null, "a passed tag vote didn't ban its items");

            helper.assertTrue(Bans.adminLift(server, set, "test") && BanBook.server().find(new ItemStack(Items.MACE)) == null
                    && BanBook.server().find(new ItemStack(Items.TRIDENT)) == null, "lifting a set didn't free its items");
        } finally {
            clear(server);
            saved.restore();
            HypercrownConfig.BAN_PROTECTED.set(protectedBefore);
        }
        helper.succeed();
    }

    /** Death drops land together, can't be blown up or burnt, aren't thrown by blasts, and last longer; other items don't. */
    @GameTest(template = "test_floor")
    public static void deathDropsResistFireAndBlasts(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = player(helper, "drop_test");
        // In the middle of the walled-in test box, clear of its walls, so the blast reaches both items.
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);

        ItemEntity drop = new ItemEntity(level, at.x + 3, at.y + 2, at.z + 3, new ItemStack(Items.DIAMOND_CHESTPLATE));
        drop.setDeltaMovement(0.4, 0.2, -0.4);
        List<ItemEntity> drops = new ArrayList<>(List.of(drop));
        NeoForge.EVENT_BUS.post(new LivingDropsEvent(player, level.damageSources().generic(), drops, false));
        helper.assertTrue(DeathDrops.isDeathDrop(drop), "the death drop wasn't marked");
        helper.assertTrue(drop.position().distanceTo(player.position()) < 1 && Math.abs(drop.getDeltaMovement().x) < 0.05, "the drop wasn't gathered");
        helper.assertTrue(drop.lifespan == HypercrownConfig.DEATH_DROPS_MINUTES.get() * 1200, "the drop doesn't last longer");
        helper.assertFalse(drop.hurt(level.damageSources().lava(), 4), "lava hurt a death drop");
        helper.assertFalse(drop.hurt(level.damageSources().inFire(), 4), "fire hurt a death drop");

        level.addFreshEntity(drop);
        drop.setDeltaMovement(Vec3.ZERO);
        ItemEntity plain = new ItemEntity(level, at.x, at.y, at.z + 0.6, new ItemStack(Items.DIAMOND_CHESTPLATE));
        plain.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(plain);
        Vec3 dropAt = drop.position();
        level.explode(null, at.x, at.y, at.z, 4, Level.ExplosionInteraction.NONE);
        helper.assertTrue(drop.isAlive() && drop.getDeltaMovement().length() < 0.01 && drop.position().equals(dropAt), "a blast hurt or threw the death drop");
        helper.assertFalse(plain.isAlive(), "the blast didn't destroy an ordinary item (the test proves nothing)");
        drop.discard();
        helper.succeed();
    }

    /** Crafted gear is signed by its maker; food isn't; a shift-clicked one in the inventory is; a grid repair keeps the first maker. */
    @GameTest(template = "test_floor")
    public static void craftedGearRemembersItsMaker(GameTestHelper helper) {
        ServerPlayer player = player(helper, "smith");
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        CraftedBy mark = CraftedBy.sign(player, sword, null);
        helper.assertTrue(mark != null && sword.get(ModRegistries.CRAFTED_BY.get()) != null && sword.get(ModRegistries.CRAFTED_BY.get()).name().equals("smith"),
                "a crafted sword wasn't signed");
        helper.assertTrue(CraftedBy.sign(player, new ItemStack(Items.BREAD), null) == null, "bread was signed");
        helper.assertTrue(CraftedBy.signs(new ItemStack(ModRegistries.HYPERCROWN.get())), "the Hypercrown isn't signed when crafted");

        ItemStack helmet = new ItemStack(Items.IRON_HELMET);
        player.getInventory().add(helmet);
        CraftedBy.sign(player, new ItemStack(Items.IRON_HELMET), null);
        helper.assertTrue(player.getInventory().items.stream().anyMatch(s -> s.is(Items.IRON_HELMET) && s.has(ModRegistries.CRAFTED_BY.get())),
                "a shift-clicked helmet wasn't signed in the inventory");

        SimpleContainer grid = new SimpleContainer(9);
        ItemStack older = new ItemStack(Items.IRON_SWORD);
        older.set(ModRegistries.CRAFTED_BY.get(), new CraftedBy(UUID.randomUUID(), "first_maker", 1000L));
        grid.setItem(0, older);
        grid.setItem(1, new ItemStack(Items.IRON_SWORD));
        ItemStack repaired = new ItemStack(Items.IRON_SWORD);
        CraftedBy.sign(player, repaired, grid);
        helper.assertTrue("first_maker".equals(repaired.get(ModRegistries.CRAFTED_BY.get()).name()), "a grid repair didn't keep the first maker");
        CraftedBy.sign(player, older, null);
        helper.assertTrue("first_maker".equals(older.get(ModRegistries.CRAFTED_BY.get()).name()), "signing again replaced the maker");
        helper.succeed();
    }
}
