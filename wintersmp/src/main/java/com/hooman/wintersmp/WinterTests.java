package com.hooman.wintersmp;

import com.hooman.hypercrown.network.TrackerPayload;
import com.hooman.wintersmp.auction.Auction;
import com.hooman.wintersmp.combat.Combat;
import com.hooman.wintersmp.combat.CombatLog;
import com.hooman.wintersmp.combat.Lunge;
import com.hooman.wintersmp.fairplay.FairPlay;
import com.hooman.wintersmp.season.Season;
import com.hooman.wintersmp.team.Team;
import com.hooman.wintersmp.team.TeamChat;
import com.hooman.wintersmp.team.TeamId;
import com.hooman.wintersmp.team.Teams;
import com.mojang.authlib.GameProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Winter SMP's GameTests: teams, the stash, the auction, the combat timer and the lunge, the combat log, the season. */
@GameTestHolder(WinterSmp.MODID)
@PrefixGameTestTemplate(false)
public final class WinterTests {
    private WinterTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return player;
    }

    private static WinterData fresh(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        WinterData data = WinterData.get(server);
        data.reset();
        Auction.reset();
        Combat.clearAll();
        com.hooman.wintersmp.events.EventData.get(server).reset();
        return data;
    }

    @GameTest(template = "test_floor", batch = "winter")
    public static void teamsAreColouredLabelsWithAStash(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        WinterData data = fresh(helper);
        ServerPlayer a = player(helper, "winter_a"), b = player(helper, "winter_b"), c = player(helper, "winter_c");
        Teams.lead(server, a.getUUID(), "winter_a", TeamId.RED);
        Teams.assign(server, b.getUUID(), "winter_b", TeamId.RED);
        helper.assertTrue(data.team(TeamId.RED).budget == WinterConfig.DEFAULT_BUDGET.get(), "a new leader gets the default budget");
        helper.assertTrue(Teams.sameTeam(a, b) && Teams.of(c) == null, "a and b are teammates, c is on no team");

        PlayerTeam vanilla = server.getScoreboard().getPlayersTeam("winter_b");
        helper.assertTrue(vanilla != null && vanilla.getName().equals("wintersmp_red") && vanilla.getColor() == ChatFormatting.RED,
                "b's name is coloured by the red scoreboard team");
        helper.assertTrue(vanilla.isAllowFriendlyFire(), "teammates can still hurt each other");
        helper.assertTrue(vanilla.getPlayerPrefix().getString().equals("[Red] "), "with a [Red] tag");

        var oldStash = Teams.of(a).stash;
        helper.assertTrue(oldStash.stillValid(a), "member may use stash");
        Teams.assign(server, a.getUUID(), "winter_a", TeamId.BLUE);
        helper.assertTrue(!oldStash.stillValid(a), "team transfer invalidates old open stash");
        helper.assertTrue(data.team(TeamId.RED).leader == null && data.team(TeamId.BLUE).has(a.getUUID()), "moving the leader leaves Red leaderless");
        helper.assertTrue(server.getScoreboard().getPlayersTeam("winter_a").getName().equals("wintersmp_blue"), "and the board follows");
        Teams.assign(server, a.getUUID(), "winter_a", TeamId.RED);

        Team red = Teams.of(a);
        red.stash.setItem(3, new ItemStack(Items.DIAMOND, 5));
        helper.assertTrue(Teams.of(b).stash.getItem(3).is(Items.DIAMOND), "the stash is shared by the team");
        helper.assertTrue(data.team(TeamId.BLUE).stash.getItem(3).isEmpty(), "and not the other team's");
        helper.assertTrue(data.isDirty(), "changing the stash marks the world's data to be saved");

        CompoundTag saved = data.save(new CompoundTag(), server.registryAccess());
        WinterData loaded = WinterData.load(saved, server.registryAccess());
        helper.assertTrue(loaded.team(TeamId.RED).stash.getItem(3).getCount() == 5 && loaded.team(TeamId.RED).has(b.getUUID()),
                "the teams and stash survive a save");

        helper.assertTrue(TeamChat.send(a, "hi") && !TeamChat.send(c, "hi"), "team chat: a member can send, someone teamless can't");
        data.reset();
        Teams.sync(server);
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "winter")
    public static void crownRemarksFitCourtBreak(GameTestHelper helper) {
        String player="SixteenCharName1";
        for(int price:new int[]{0,50,90,240,1000}) {
            var variants=new java.util.HashSet<String>();
            for(int turn=0;turn<8;turn++) {
                var line=com.hooman.wintersmp.network.CrownRemark.sale(player,price,turn).text();
                helper.assertTrue(line.contains(player) && line.length()<=50,"complete caption before fade: "+line);
                variants.add(line);
            }
            helper.assertTrue(variants.size()>=3,"varied comments");
        }
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "winter")
    public static void courtLateJoinAndReconnect(GameTestHelper helper) {
        var data=fresh(helper);
        var server=helper.getLevel().getServer();
        var red=player(helper,"redCourt");
        var blue=player(helper,"blueCourt");
        Teams.lead(server,red.getUUID(),"redCourt",TeamId.RED);
        Teams.lead(server,blue.getUUID(),"blueCourt",TeamId.BLUE);
        Teams.assign(server,UUID.randomUUID(),"extraRed",TeamId.RED);
        var late=player(helper,"lateCourt");
        var join=new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(late);
        com.hooman.wintersmp.auction.CourtSession.login(join);
        helper.assertTrue(Teams.of(late)==null,"no assignment before completion");
        data.courtCompleted=true;
        com.hooman.wintersmp.auction.CourtSession.login(join);
        helper.assertTrue(Teams.of(late)==data.team(TeamId.BLUE),"late player joins smaller roster");
        Teams.assign(server,UUID.randomUUID(),"extraBlue",TeamId.BLUE);
        com.hooman.wintersmp.auction.CourtSession.login(join);
        helper.assertTrue(Teams.of(late)==data.team(TeamId.BLUE),"reconnect does not shuffle");
        var loaded=WinterData.load(data.save(new CompoundTag(),server.registryAccess()),server.registryAccess());
        helper.assertTrue(loaded.courtCompleted && loaded.team(TeamId.BLUE).has(late.getUUID()),"assignment survives save");
        data.reset();
        Teams.sync(server);
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "winter")
    public static void skyCourtElectionAndBids(GameTestHelper helper) {
        var ids=java.util.stream.Stream.generate(UUID::randomUUID).limit(7).toList();
        var names=new java.util.LinkedHashMap<UUID,String>();
        for(int i=0;i<ids.size();i++) names.put(ids.get(i),"Player"+i);
        var draft=new com.hooman.wintersmp.auction.CourtDraft(names);
        UUID red=ids.get(0),blue=ids.get(1);
        helper.assertTrue(!draft.vote(red,red) && !draft.vote(UUID.randomUUID(),red),"no self votes or outsiders");
        draft.vote(red,blue);
        draft.vote(blue,red);
        draft.vote(ids.get(2),ids.get(3));
        draft.vote(ids.get(2),red);
        draft.vote(ids.get(3),red);
        draft.vote(ids.get(4),blue);
        helper.assertTrue(draft.leaders(names.keySet()).equals(List.of(red,blue)),"votes rank captains");
        var absent=new java.util.HashSet<>(names.keySet());
        absent.remove(red);
        helper.assertTrue(draft.leaders(absent).equals(List.of(blue)),"no offline winners or duplicated ballots");
        draft.elect(red,blue);
        helper.assertTrue(draft.budget(TeamId.RED)==1000 && draft.budget(TeamId.BLUE)==1000,"equal starting funds");
        var picks=new java.util.HashSet<UUID>();
        while(draft.next()!=null) {
            helper.assertTrue(picks.add(draft.next()) && !draft.next().equals(red) && !draft.next().equals(blue),"unique walk up");
            draft.call(false);
            helper.assertTrue(draft.ticksLeft()==2400,"two-minute final bid window");
            if(picks.size()==1) {
                helper.assertTrue(draft.bid(ids.get(3),50,false)!=null && draft.bid(red,49,false)!=null,"captains only, $50 minimum");
                helper.assertTrue(draft.bid(red,1000,false)!=null && draft.bid(red,50,false)==null,"hold money for remaining picks");
                helper.assertTrue(draft.bid(red,100,false)!=null && draft.bid(blue,100,false)==null,"rival outbids");
            }
            draft.settle();
        }
        helper.assertTrue(picks.size()==5 && draft.budget(TeamId.BLUE)==900,"one charge, five sales");
        helper.assertTrue(com.hooman.wintersmp.auction.CourtDraft.lateTeam(2,3,false)==TeamId.RED
            && com.hooman.wintersmp.auction.CourtDraft.lateTeam(3,2,true)==TeamId.BLUE
            && com.hooman.wintersmp.auction.CourtDraft.lateTeam(3,3,true)==TeamId.RED
            && com.hooman.wintersmp.auction.CourtDraft.lateTeam(3,3,false)==TeamId.BLUE,"late join balance and both tie outcomes");
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "winter")
    public static void practiceDraftIsPrivate(GameTestHelper helper) {
        var live=WinterData.get(helper.getLevel().getServer());
        int before=live.picks.size(), timer=live.crownHandoff;
        var practice=new com.hooman.wintersmp.auction.PracticeDraft();
        var pool=practice.view().pool();
        helper.assertTrue(pool.size()==8,"practice roster");
        var first=pool.get(0);
        practice.select(first.player());
        practice.bid(pool.get(1).player(),300);
        practice.bid(first.player(),1001);
        helper.assertTrue(practice.view().lot().orElseThrow().bidder()==-1,"stale and over-budget bids refused");
        for(int i=0;i<30;i++) practice.tick();
        helper.assertTrue(practice.view().lot().orElseThrow().bidder()==1,"rival opens");
        practice.bid(first.player(),300);
        for(int i=0;i<160;i++) practice.tick();
        helper.assertTrue(practice.view().teams().get(0).budget()==700 && practice.view().pool().size()==7,"charged once");
        for(var pick:practice.view().pool()) {
            practice.select(pick.player());
            practice.finish();
        }
        helper.assertTrue(practice.view().teams().stream().allMatch(t->t.members().size()==4),"balanced no-bid placements");
        helper.assertTrue(live.picks.size()==before && live.crownHandoff==timer,"practice leaves world alone");
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "winter")
    public static void theAuctionDraftsByBids(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        WinterData data = fresh(helper);
        ServerPlayer red = player(helper, "lead_red"), blue = player(helper, "lead_blue");
        helper.assertTrue(Auction.open(server) != null, "no auction without both leaders");
        Teams.lead(server, red.getUUID(), "lead_red", TeamId.RED);
        Teams.lead(server, blue.getUUID(), "lead_blue", TeamId.BLUE);
        UUID[] ids = new UUID[4];
        int[] values = {300, 100, 200, 400};
        for (int i = 0; i < 4; i++) {
            ids[i] = UUID.randomUUID();
            data.picks.put(ids[i], new WinterData.Pick("pick" + i, values[i]));
        }
        helper.assertTrue(Auction.putUp(server, ids[0]) != null, "nobody goes up before the auction opens");
        helper.assertTrue(Auction.open(server) == null && Auction.isOpen(), "it opens with both leaders");
        helper.assertTrue(Auction.putUp(server, ids[0]) == null, "pick0 goes up");
        helper.assertTrue(Auction.putUp(server, ids[1]) != null, "one at a time");

        helper.assertTrue(Auction.screenBid(server, red.getUUID(), ids[1], 300) != null
                && Auction.lot().bidder == null, "a delayed bid cannot buy another player");
        helper.assertTrue(Auction.screenBid(server, red.getUUID(), ids[0], 300) == null, "matching screen bid");
        data.team(TeamId.RED).budget = 50;
        Auction.hammer(server);
        helper.assertTrue(!data.picks.get(ids[0]).sold() && data.team(TeamId.RED).budget == 50,
                "budget cut cancels an unaffordable sale");
        data.team(TeamId.RED).budget = 1000;
        Auction.putUp(server, ids[0]);
        data.picks.get(ids[0]).value = 350;
        Auction.changed(server);
        helper.assertTrue(Auction.lot() == null, "repricing cancels stale lot");
        data.picks.get(ids[0]).value = 300;
        Auction.putUp(server, ids[0]);
        helper.assertTrue(Auction.bid(server, UUID.randomUUID(), 500) != null, "only leaders bid");
        helper.assertTrue(Auction.bid(server, red.getUUID(), 250) != null, "the first bid is at least the value");
        helper.assertTrue(Auction.bid(server, red.getUUID(), 300) == null, "red opens at 300");
        helper.assertTrue(Auction.bid(server, red.getUUID(), 400) != null, "red can't outbid itself");
        helper.assertTrue(Auction.bid(server, blue.getUUID(), 305) != null, "a raise is at least 10");
        // Each team fills 2 places; with the cheapest other player at 100, a team must keep 100 back.
        helper.assertTrue(Auction.maxBid(data, TeamId.BLUE, ids[0]) == 900, "blue can bid up to 900: " + Auction.maxBid(data, TeamId.BLUE, ids[0]));
        helper.assertTrue(Auction.bid(server, blue.getUUID(), 950) != null, "so not 950");
        Auction.lot().ticksLeft = 40;
        helper.assertTrue(Auction.bid(server, blue.getUUID(), 310) == null, "blue bids 310");
        helper.assertTrue(Auction.lot().ticksLeft == WinterConfig.LATE_BID_SECONDS.get() * 20, "a late bid puts the clock back to 15 s");

        Auction.hammer(server);
        helper.assertTrue(data.picks.get(ids[0]).team == TeamId.BLUE && data.team(TeamId.BLUE).has(ids[0]), "the highest bid wins");
        helper.assertTrue(data.team(TeamId.BLUE).budget == 690, "and is paid: " + data.team(TeamId.BLUE).budget);
        helper.assertTrue(data.notices.containsKey(ids[0]), "drafted while offline: told on joining");
        helper.assertTrue(server.getScoreboard().getPlayersTeam("pick0").getName().equals("wintersmp_blue"), "named on the board too");

        Auction.putUp(server, ids[1]);
        Auction.hammer(server);
        helper.assertTrue(data.picks.get(ids[1]).team == TeamId.RED && data.picks.get(ids[1]).price == 0, "no bids: to the smaller team, free");

        Auction.putUp(server, ids[2]);
        Auction.bid(server, blue.getUUID(), 200);
        Auction.hammer(server);
        helper.assertTrue(Auction.placesLeft(data, TeamId.BLUE) == 0, "blue is full");
        Auction.putUp(server, ids[3]);
        helper.assertTrue(Auction.bid(server, blue.getUUID(), 400) != null, "a full team can't bid");
        helper.assertTrue(Auction.maxBid(data, TeamId.RED, ids[3]) == 1000, "red's last place: it can spend everything");
        Auction.hammer(server);
        helper.assertTrue(data.picks.get(ids[3]).team == TeamId.RED, "the last one goes to the team with room");
        Teams.assign(server, ids[0], "pick0", TeamId.RED);
        helper.assertTrue(!data.notices.containsKey(ids[0]), "reassignment clears outdated draft notice");
        helper.assertTrue(data.crownHandoff==-1,"no gems while bids are open");
        Auction.close(server);
        helper.assertTrue(data.crownHandoff==760 && !com.hooman.wintersmp.auction.CrownHandoff.begin(server),"one reveal on close");
        var viewer=player(helper,"wisp_viewer");
        helper.assertTrue(com.hooman.hypercrown.gem.StarterGems.choose(viewer,0)==null,"screen choice cannot bypass the wisp");
        data.reset();
        Teams.sync(server);
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "winter")
    public static void combatLocksTheElytra(GameTestHelper helper) {
        fresh(helper);
        ServerPlayer a = player(helper, "fighter_a"), b = player(helper, "fighter_b");
        a.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
        a.setOnGround(false);
        helper.assertTrue(a.tryToStartFallFlying(), "out of combat an Elytra opens");
        a.stopFallFlying();

        // A creature's hit, and a player's own, start nothing.
        Wolf stray = EntityType.WOLF.create(helper.getLevel());
        NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(a, new DamageContainer(a.damageSources().mobAttack(stray), 4)));
        helper.assertFalse(Combat.inCombat(a), "a wild wolf's bite isn't PvP");

        NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(a, new DamageContainer(a.damageSources().playerAttack(b), 4)));
        helper.assertTrue(Combat.inCombat(a) && Combat.inCombat(b), "a player's hit puts both in combat");
        helper.assertTrue(Combat.ticksLeft(a) == WinterConfig.COMBAT_SECONDS.get() * 20, "for three minutes");
        helper.assertTrue(Combat.fight(a).opponent().equals("fighter_b"), "against b");
        helper.assertFalse(a.tryToStartFallFlying(), "an Elytra won't open in combat");
        a.startFallFlying();
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(a));
        helper.assertFalse(a.isFallFlying(), "and one gliding closes");

        Combat.clearAll();
        Arrow arrow = EntityType.ARROW.create(helper.getLevel());
        arrow.setOwner(b);
        helper.assertTrue(Combat.attacker(a.damageSources().arrow(arrow, b)) == b, "an arrow counts as its shooter's hit");
        // A pet finds its owner among the world's players, so the owner here is a player who has really joined.
        ServerPlayer owner = player(helper, "pet_owner");
        helper.getLevel().addNewPlayer(owner);
        Wolf pet = EntityType.WOLF.create(helper.getLevel());
        pet.tame(owner);
        helper.assertTrue(Combat.attacker(a.damageSources().mobAttack(pet)) == owner, "a tamed wolf's bite as its owner's");
        helper.getLevel().removePlayerImmediately(owner, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        Combat.clearAll();
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "winter")
    public static void theLungeHasACooldown(GameTestHelper helper) throws Exception {
        fresh(helper);
        ServerPlayer player = player(helper, "spear_user");
        player.getFoodData().setFoodLevel(20);
        if (!ModList.get().isLoaded("vanillabackport")) {
            helper.assertFalse(Lunge.blockAfterJab(player), "without Vanilla Backport there's no lunge to hold back");
            helper.succeed();
            return;
        }
        ItemStack spear = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace("iron_spear")));
        helper.assertFalse(spear.isEmpty(), "Vanilla Backport's iron spear");
        spear.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Lunge.LUNGE), 1);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, spear);
        player.setYRot(0);
        player.setXRot(0);
        var effects = Class.forName("com.blackgear.vanillabackport.common.registries.enchantment.EnchantmentUtils")
                .getMethod("doPostPiercingAttackEffects", net.minecraft.server.level.ServerLevel.class, net.minecraft.world.entity.LivingEntity.class);

        player.setDeltaMovement(Vec3.ZERO);
        effects.invoke(null, helper.getLevel(), player);
        double first = player.getDeltaMovement().horizontalDistance();
        helper.assertTrue(first > 0.3, "the first jab lunges: " + first);
        helper.assertTrue(Lunge.ticksLeft(player) == WinterConfig.LUNGE_COOLDOWN_SECONDS.get() * 20, "and starts the cooldown");

        player.setDeltaMovement(Vec3.ZERO);
        effects.invoke(null, helper.getLevel(), player);
        helper.assertTrue(player.getDeltaMovement().horizontalDistance() < 1e-6, "a jab during the cooldown doesn't");

        Lunge.reset(player);
        player.setDeltaMovement(Vec3.ZERO);
        effects.invoke(null, helper.getLevel(), player);
        helper.assertTrue(player.getDeltaMovement().horizontalDistance() > 0.3, "once it's over, it lunges again");
        Lunge.reset(player);
        helper.succeed();
    }

    private static void hit(ServerPlayer attacker, ServerPlayer victim) {
        NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(victim, new DamageContainer(victim.damageSources().playerAttack(attacker), 4)));
    }

    private static void chat(ServerPlayer player, String text) {
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.ServerChatEvent(player, text, net.minecraft.network.chat.Component.literal(text)));
    }

    @GameTest(template = "test_floor", batch = "winter")
    public static void sayingMbAllEndsAFight(GameTestHelper helper) {
        fresh(helper);
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer a = player(helper, "truce_a"), b = player(helper, "truce_b"), c = player(helper, "truce_c");
        for (ServerPlayer p : new ServerPlayer[]{a, b, c}) helper.getLevel().addNewPlayer(p);
        try {
            // Both have to say it, in any case and among other words.
            hit(a, b);
            chat(a, "MB  all, gg");
            helper.assertTrue(Combat.inCombat(a) && Combat.inCombat(b), "one player saying it ends nothing");
            chat(b, "lmb allies");
            helper.assertTrue(Combat.inCombat(a), "other words don't count");
            var crown = com.hooman.hypercrown.ability.CrownHelper.data(a);
            crown.lastPvpTick = Combat.now(a);
            chat(b, "mb all");
            helper.assertFalse(Combat.inCombat(a) || Combat.inCombat(b), "both saying it ends the fight");
            helper.assertTrue(crown.lastPvpTick == -10_000, "and Hypercrown forgets it too");

            // What was said in the last fight is no part of the next.
            hit(a, b);
            chat(b, "mb all");
            helper.assertTrue(Combat.inCombat(a) && Combat.inCombat(b), "a new fight needs both to say it again");
            // Hitting them takes it back.
            hit(b, a);
            chat(a, "mb all");
            helper.assertTrue(Combat.inCombat(a) && Combat.inCombat(b), "a hit after saying it takes it back");
            chat(b, "mb all");
            helper.assertFalse(Combat.inCombat(a) || Combat.inCombat(b), "until it is said again");

            // A friend can't talk you out of someone else's fight.
            hit(b, a);
            hit(c, a);
            chat(a, "mb all");
            chat(c, "mb all");
            helper.assertFalse(Combat.inCombat(c), "c is out of it");
            helper.assertTrue(Combat.inCombat(a) && Combat.fight(a).opponent().equals("truce_b"), "a is still in combat with b");
            helper.assertTrue(Combat.inCombat(b), "and b with a");

            // Said to your team, the other side never sees it.
            Teams.lead(server, b.getUUID(), "truce_b", TeamId.RED);
            TeamChat.setTeamMode(b, true);
            chat(b, "mb all");
            helper.assertTrue(Combat.inCombat(a), "team chat doesn't count");
            TeamChat.setTeamMode(b, false);
            chat(b, "mb all");
            helper.assertFalse(Combat.inCombat(a) || Combat.inCombat(b), "said to everyone it does");
        } finally {
            TeamChat.setTeamMode(b, false);
            for (ServerPlayer p : new ServerPlayer[]{a, b, c})
                helper.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            fresh(helper);
        }
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "winter")
    public static void blockedModsAndFreecamAreRecorded(GameTestHelper helper) {
        WinterData data = fresh(helper);
        MinecraftServer server = helper.getLevel().getServer();
        var mods = java.util.List.of(new com.hooman.wintersmp.network.ModListPayload.Entry("minecraft", "Minecraft"),
                new com.hooman.wintersmp.network.ModListPayload.Entry("Meteor_Client", "Meteor"),
                new com.hooman.wintersmp.network.ModListPayload.Entry("my_freecam2", "Harmless"),
                new com.hooman.wintersmp.network.ModListPayload.Entry("sodium", "Sodium"));
        helper.assertTrue(FairPlay.blocked(mods, WinterConfig.BLOCKED_MODS.get()).equals(java.util.List.of("Meteor", "Harmless")), "the blocked mods are found by id");
        helper.assertTrue(FairPlay.blocked(mods, java.util.List.of("", "sod")).isEmpty(), "part of an id isn't a match, nor is nothing");
        helper.assertTrue(FairPlay.blocked(com.hooman.wintersmp.network.ModListPayload.ofThisGame().mods(), WinterConfig.BLOCKED_MODS.get()).isEmpty(), "our own mods pass");

        ServerPlayer player = player(helper, "roamer");
        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        FairPlay.cameraLeft(player, 30, "freecam: FreeCamera");
        helper.assertTrue(data.cheatLog.isEmpty(), "in creative the camera may go anywhere");
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        FairPlay.cameraLeft(player, Float.NaN, "");
        helper.assertTrue(data.cheatLog.isEmpty(), "nonsense isn't recorded");
        FairPlay.cameraLeft(player, 30, "freecam: FreeCamera");
        FairPlay.cameraLeft(player, 40, "");
        helper.assertTrue(FairPlay.entries(server, player.getUUID()).size() == 1, "once a minute at most");
        WinterData loaded = WinterData.load(data.save(new net.minecraft.nbt.CompoundTag(), server.registryAccess()), server.registryAccess());
        helper.assertTrue(loaded.cheatLog.equals(data.cheatLog), "it is saved");
        data.reset();
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "winter")
    public static void leavingInCombatIsRecorded(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        WinterData data = fresh(helper);
        helper.assertTrue(CombatLog.classify(true, "disconnect.endOfStream") == CombatLog.How.ANNOUNCED, "the client said it was leaving");
        helper.assertTrue(CombatLog.classify(false, "disconnect.timeout") == CombatLog.How.TIMED_OUT, "a timeout");
        helper.assertTrue(CombatLog.classify(false, "multiplayer.disconnect.kicked") == CombatLog.How.KICKED, "a kick");
        helper.assertTrue(CombatLog.classify(false, "disconnect.endOfStream") == CombatLog.How.CLOSED, "closed without a word");

        ServerPlayer player = player(helper, "logger");
        long now = System.currentTimeMillis();
        CombatLog.record(server, player.getUUID(), new CombatLog.Entry(now, "logger", CombatLog.How.ANNOUNCED, "foe", 120, ""));
        CombatLog.crashed(player, now - 30_000);
        helper.assertTrue(data.combatLog.get(player.getUUID()).get(0).how() == CombatLog.How.CRASHED,
                "a crash report from just before the leave excuses it");
        CombatLog.record(server, player.getUUID(), new CombatLog.Entry(now, "logger", CombatLog.How.TIMED_OUT, "foe", 60, "disconnect.timeout"));
        CombatLog.crashed(player, now - 3_600_000);
        helper.assertTrue(data.combatLog.get(player.getUUID()).get(1).how() == CombatLog.How.TIMED_OUT, "an old crash doesn't");
        for (int i = 0; i < 30; i++) CombatLog.record(server, player.getUUID(), new CombatLog.Entry(now, "logger", CombatLog.How.CLOSED, "foe", 1, ""));
        helper.assertTrue(data.combatLog.get(player.getUUID()).size() == CombatLog.KEPT, "the last 20 are kept");
        data.reset();
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "winter")
    public static void theSeasonOpensTheNetherAndTheEnd(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        WinterData data = fresh(helper);
        ServerPlayer player = player(helper, "traveller");
        long now = System.currentTimeMillis();
        helper.assertFalse(Season.closed(server, Level.NETHER, now) || travelBlocked(player, Level.NETHER), "no season: nothing held back");

        Season.start(server, now - 2 * Season.DAY_MS);
        helper.assertTrue(Season.day(server, now) == 3, "two days in, it's day 3");
        helper.assertTrue(travelBlocked(player, Level.NETHER) && travelBlocked(player, Level.END), "the Nether and the End are shut");
        helper.assertFalse(travelBlocked(player, Level.OVERWORLD), "the way home is always open");

        Season.start(server, now - 3 * Season.DAY_MS - 60_000);
        helper.assertFalse(travelBlocked(player, Level.NETHER), "on day 4 the Nether opens");
        helper.assertTrue(travelBlocked(player, Level.END), "the End waits for day 8");
        data.endDay = 4;
        helper.assertTrue(travelBlocked(player, Level.END), "moved to today, the End still waits for half of each team");
        com.hooman.wintersmp.events.Dragon.open(server);
        helper.assertFalse(travelBlocked(player, Level.END), "and then opens");

        Teams.lead(server, player.getUUID(), "traveller", TeamId.BLUE);
        List<TrackerPayload.Card> cards = WinterTracker.cards(player);
        TrackerPayload.Card season = cards.stream().filter(c -> c.id().equals("season")).findFirst().orElse(null);
        helper.assertTrue(cards.stream().anyMatch(c -> c.id().equals("team") && c.category().equals(TrackerPayload.TEAM)), "the tablet shows the team");
        helper.assertTrue(season != null && season.category().equals(TrackerPayload.WORLD), "and the season, on the World tab");
        helper.assertTrue(season.lines().get(0).getString().equals("Day 4"), "with the day: " + season.lines().get(0).getString());
        Season.stop(server);
        helper.assertFalse(travelBlocked(player, Level.END), "stopped: nothing held back");
        data.reset();
        Teams.sync(server);
        helper.succeed();
    }

    private static boolean travelBlocked(ServerPlayer player, net.minecraft.resources.ResourceKey<Level> to) {
        return NeoForge.EVENT_BUS.post(new EntityTravelToDimensionEvent(player, to)).isCanceled();
    }
}
