package com.hooman.wintersmp;

import com.hooman.hypercrown.network.TrackerPayload;
import com.hooman.hypercrown.quest.AltarRites;
import com.hooman.wintersmp.auction.Auction;
import com.hooman.wintersmp.betrayal.Betrayal;
import com.hooman.wintersmp.combat.Combat;
import com.hooman.wintersmp.events.BigEvents;
import com.hooman.wintersmp.events.Dragon;
import com.hooman.wintersmp.events.EventData;
import com.hooman.wintersmp.events.EventKind;
import com.hooman.wintersmp.mace.FinalVerdictRite;
import com.hooman.wintersmp.mace.MaceKind;
import com.hooman.wintersmp.mace.Maces;
import com.hooman.wintersmp.season.Season;
import com.hooman.wintersmp.team.Team;
import com.hooman.wintersmp.team.TeamId;
import com.hooman.wintersmp.team.Teams;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Stage 2's GameTests: betrayal windows, the big events, the opening of the End, and the maces with The Final Verdict. */
@GameTestHolder(WinterSmp.MODID)
@PrefixGameTestTemplate(false)
public final class StageTwoTests {
    private StageTwoTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.getInventory().clearContent();
        return player;
    }

    private static MinecraftServer fresh(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        WinterData.get(server).reset();
        EventData.get(server).reset();
        Auction.reset();
        Combat.clearAll();
        return server;
    }

    private static void done(GameTestHelper helper, MinecraftServer server) {
        WinterData.get(server).reset();
        EventData.get(server).reset();
        Teams.sync(server);
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "winter_two")
    public static void betrayalWindowsLetPlayersDefect(GameTestHelper helper) {
        MinecraftServer server = fresh(helper);
        WinterData teams = WinterData.get(server);
        EventData data = EventData.get(server);
        ServerPlayer redLead = player(helper, "red_lead"), b = player(helper, "turncoat_b"), c = player(helper, "exile_c"), blueLead = player(helper, "blue_lead");
        Teams.lead(server, redLead.getUUID(), "red_lead", TeamId.RED);
        Teams.assign(server, b.getUUID(), "turncoat_b", TeamId.RED);
        Teams.assign(server, c.getUUID(), "exile_c", TeamId.RED);
        Teams.lead(server, blueLead.getUUID(), "blue_lead", TeamId.BLUE);
        Team red = teams.team(TeamId.RED), blue = teams.team(TeamId.BLUE);

        long next = Betrayal.nextAt(System.currentTimeMillis(), 14);
        helper.assertTrue(Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()).getHour() == WinterConfig.BETRAYAL_HOUR.get(), "windows open at the set hour");
        helper.assertTrue(Betrayal.defect(b) != null, "no defecting without a window");

        long now = System.currentTimeMillis();
        Betrayal.openNow(server, now, 60);
        helper.assertTrue(Betrayal.open(server) && data.windowNumber == 1, "an operator opens a window");
        helper.assertTrue(Betrayal.offer(blueLead, b.getUUID(), "turncoat_b", 10) != null, "an offer needs the diamonds in the stash");
        blue.stash.addItem(new ItemStack(Items.DIAMOND, 20));
        helper.assertTrue(Betrayal.offer(blueLead, b.getUUID(), "turncoat_b", 10) == null, "Blue's leader offers b ten diamonds");
        helper.assertTrue(blue.stash.countItem(Items.DIAMOND) == 10, "they're set aside from the stash");
        helper.assertTrue(Betrayal.offer(blueLead, redLead.getUUID(), "red_lead", 5) == null && blue.stash.countItem(Items.DIAMOND) == 5,
                "and five for Red's leader");
        helper.assertTrue(Betrayal.offer(redLead, blueLead.getUUID(), "blue_lead", 1) != null, "Red's stash has nothing to offer");

        helper.assertTrue(Betrayal.defect(redLead) != null, "a leader can't defect");
        helper.assertTrue(Betrayal.defect(b) == null, "b defects");
        helper.assertTrue(blue.has(b.getUUID()) && !red.has(b.getUUID()), "b is on Blue now");
        helper.assertTrue(b.getInventory().countItem(Items.DIAMOND) == 10, "and was paid");
        helper.assertTrue(Betrayal.turncoat(server, b.getUUID()), "and is marked a turncoat");
        helper.assertTrue(Betrayal.defect(b) != null, "but can't defect twice in a window");

        helper.assertTrue(Betrayal.exile(blueLead, c.getUUID(), "exile_c") != null, "a leader exiles only their own");
        helper.assertTrue(Betrayal.exile(redLead, c.getUUID(), "exile_c") == null, "Red's leader exiles c");
        helper.assertTrue(teams.teamOf(c.getUUID()) == null, "c is teamless");
        helper.assertTrue(Betrayal.exile(redLead, redLead.getUUID(), "red_lead") != null, "one exile a window (and never the leader)");
        helper.assertTrue(Betrayal.defect(c) == null && blue.has(c.getUUID()), "the exile may join the other team");
        helper.assertFalse(Betrayal.turncoat(server, c.getUUID()), "without being marked");

        Betrayal.close(server, now + 60 * 60_000L);
        helper.assertFalse(Betrayal.open(server), "the window closes");
        helper.assertTrue(blue.stash.countItem(Items.DIAMOND) == 10, "the offer not taken goes back to Blue's stash");
        Betrayal.openNow(server, now, 60);
        helper.assertTrue(Betrayal.defect(b) != null && blue.has(b.getUUID()), "b defected last window, so not in this one");
        Betrayal.close(server, now);
        done(helper, server);
    }

    @GameTest(template = "test_floor", batch = "winter_two")
    public static void kingOfTheHillIsWonByHoldingTheRingAlone(GameTestHelper helper) {
        MinecraftServer server = fresh(helper);
        ServerLevel level = helper.getLevel();
        ServerPlayer red = player(helper, "koth_red"), blue = player(helper, "koth_blue");
        Teams.lead(server, red.getUUID(), "koth_red", TeamId.RED);
        Teams.lead(server, blue.getUUID(), "koth_blue", TeamId.BLUE);
        BlockPos ring = helper.absolutePos(new BlockPos(1, 2, 1));
        long now = System.currentTimeMillis();
        helper.assertTrue(BigEvents.schedule(server, EventKind.KOTH, now + 3_600_000, level.dimension(), ring) == null, "king of the hill is scheduled");
        helper.assertTrue(BigEvents.schedule(server, EventKind.RACE, now, level.dimension(), ring) != null, "one event at a time");
        EventData.Event event = EventData.get(server).event;
        helper.assertTrue(event.state == EventData.State.SCHEDULED, "it waits for its time");

        List<TrackerPayload.Card> cards = WinterTracker.cards(red);
        TrackerPayload.Card card = cards.stream().filter(c -> c.id().equals("event")).findFirst().orElse(null);
        helper.assertTrue(card != null && card.spots().size() == 1 && card.spots().get(0).x() == ring.getX(), "the tablet shows the ring, for the radar");

        BigEvents.start(server, event, now);
        blue.moveTo(ring.getX() + 40, ring.getY(), ring.getZ());
        for (int i = 0; i < 5; i++) BigEvents.kothSecond(server, level, List.of(red, blue), now);
        helper.assertTrue(event.score(TeamId.RED) == 5 && event.score(TeamId.BLUE) == 0, "Red holds it alone for five seconds");
        blue.moveTo(ring.getX() + 2.5, ring.getY(), ring.getZ() + 0.5);
        for (int i = 0; i < 5; i++) BigEvents.kothSecond(server, level, List.of(red, blue), now);
        helper.assertTrue(event.score(TeamId.RED) == 5 && event.score(TeamId.BLUE) == 0, "with both in it, no one scores");
        blue.moveTo(ring.getX() + 40, ring.getY(), ring.getZ());
        int need = WinterConfig.KOTH_HOLD_SECONDS.get();
        for (int i = 5; i < need && EventData.get(server).event != null; i++) BigEvents.kothSecond(server, level, List.of(red, blue), now);
        EventData data = EventData.get(server);
        helper.assertTrue(data.event == null && data.done.contains(EventKind.KOTH), "Red wins once it has held it long enough");
        List<ItemStack> owed = data.owed.getOrDefault(red.getUUID(), List.of());
        helper.assertTrue(owed.size() == 1 && owed.get(0).is(WinterRegistries.mace(MaceKind.WIND_BURST).get()),
                "the Red player who held it gets the Wind Burst mace (kept for them, being offline)");
        helper.assertTrue(Maces.made(server, MaceKind.WIND_BURST), "and the world has had its Wind Burst mace");
        helper.assertTrue(BigEvents.schedule(server, EventKind.KOTH, now, level.dimension(), ring) != null, "each kind once a season");
        done(helper, server);
    }

    @GameTest(template = "test_floor", batch = "winter_two")
    public static void theRaceAndTheVault(GameTestHelper helper) {
        MinecraftServer server = fresh(helper);
        ServerLevel level = helper.getLevel();
        ServerPlayer red = player(helper, "race_red");
        Teams.lead(server, red.getUUID(), "race_red", TeamId.RED);
        Team team = WinterData.get(server).team(TeamId.RED);
        long now = System.currentTimeMillis();
        BigEvents.schedule(server, EventKind.RACE, now, level.dimension(), BlockPos.ZERO);
        EventData.Event race = EventData.get(server).event;
        BigEvents.start(server, race, now);
        List<BigEvents.Need> list = BigEvents.raceList();
        helper.assertTrue(list.size() == 8, "the race has eight things on its list");
        for (int i = 0; i < list.size() - 1; i++) team.stash.addItem(new ItemStack(list.get(i).item(), list.get(i).count()));
        BigEvents.raceCheck(server, race, now);
        helper.assertTrue(BigEvents.raceProgress(team) == list.size() - 1 && EventData.get(server).event == race, "seven of eight: not yet");
        race.part.put(red.getUUID(), 5); // online while it ran (raceCheck counts who is)
        BigEvents.Need last = list.get(list.size() - 1);
        team.stash.addItem(new ItemStack(last.item(), last.count()));
        BigEvents.raceCheck(server, race, now);
        helper.assertTrue(EventData.get(server).event == null && EventData.get(server).done.contains(EventKind.RACE), "the whole list in the stash wins");
        List<ItemStack> owed = EventData.get(server).owed.getOrDefault(red.getUUID(), List.of());
        helper.assertTrue(owed.size() == 1 && owed.get(0).is(WinterRegistries.mace(MaceKind.DENSITY).get()), "the race's prize is the Density mace");
        List<ItemStack> vaultPrizes = BigEvents.prizes(server, EventKind.VAULT);
        helper.assertTrue(vaultPrizes.size() == 1 && vaultPrizes.get(0).is(WinterRegistries.mace(MaceKind.BREACH).get()), "and the vault's the Breach mace");

        BlockPos chest = helper.absolutePos(new BlockPos(1, 8, 1));
        BigEvents.buildVault(level, chest, List.of(new ItemStack(Items.NETHERITE_INGOT)), 42);
        helper.assertTrue(level.getBlockState(chest).is(Blocks.CHEST) && level.getBlockState(chest.below()).is(Blocks.DEEPSLATE_BRICKS)
                || level.getBlockState(chest.below()).is(Blocks.CRACKED_DEEPSLATE_BRICKS), "the vault is a room round a chest");
        helper.assertTrue(level.getBlockEntity(chest) instanceof ChestBlockEntity box && box.getItem(0).is(Items.NETHERITE_INGOT), "with the prize in it");
        BigEvents.schedule(server, EventKind.VAULT, now, Level.OVERWORLD, BlockPos.ZERO);
        EventData.Event vault = EventData.get(server).event;
        vault.state = EventData.State.RUNNING;
        vault.x = chest.getX();
        vault.y = chest.getY();
        vault.z = chest.getZ();
        BigEvents.vaultOpened(red, chest.above());
        helper.assertTrue(EventData.get(server).event == vault, "opening some other chest isn't finding it");
        BigEvents.vaultOpened(red, chest);
        helper.assertTrue(EventData.get(server).event == null && EventData.get(server).done.contains(EventKind.VAULT), "opening it ends the event");
        for (BlockPos pos : BlockPos.betweenClosed(chest.offset(-3, -1, -3), chest.offset(3, 3, 3))) {
            level.removeBlockEntity(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        done(helper, server);
    }

    @GameTest(template = "test_floor", batch = "winter_two")
    public static void theTeamThatHurtTheDragonMostClaimsTheEgg(GameTestHelper helper) {
        MinecraftServer server = fresh(helper);
        ServerLevel level = helper.getLevel();
        ServerPlayer red = player(helper, "dragon_red"), blue = player(helper, "dragon_blue"), blue2 = player(helper, "dragon_blue2");
        Teams.lead(server, red.getUUID(), "dragon_red", TeamId.RED);
        Teams.lead(server, blue.getUUID(), "dragon_blue", TeamId.BLUE);
        Teams.assign(server, blue2.getUUID(), "dragon_blue2", TeamId.BLUE);
        long now = System.currentTimeMillis();
        Season.start(server, now - 7 * Season.DAY_MS - 60_000);
        helper.assertTrue(Dragon.waiting(server, now) && Season.closed(server, Level.END, now), "on its day the End waits for the teams");
        Dragon.open(server);
        helper.assertFalse(Season.closed(server, Level.END, now), "then opens");

        Dragon.hit(server, red.getUUID(), "dragon_red", 60);
        Dragon.hit(server, blue.getUUID(), "dragon_blue", 30);
        Dragon.hit(server, blue2.getUUID(), "dragon_blue2", 40);
        EventData data = EventData.get(server);
        helper.assertTrue(Dragon.ahead(data) == TeamId.BLUE, "Blue dealt more in all (70 to 60), though Red's player dealt the most alone");

        BlockPos egg = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlock(egg, Blocks.DRAGON_EGG.defaultBlockState(), 3);
        Map<UUID, ServerPlayer> online = Map.of(blue.getUUID(), blue, blue2.getUUID(), blue2);
        Dragon.eggPlaced(level, egg, online::get);
        helper.assertTrue(level.getBlockState(egg).isAir(), "the egg is taken off the portal");
        helper.assertTrue(blue2.getInventory().countItem(Items.DRAGON_EGG) == 1, "and goes to Blue's player who dealt the most");
        Dragon.hit(server, red.getUUID(), "dragon_red", 500);
        helper.assertTrue(data.dragonDamage.get(TeamId.RED) == 60, "the first dragon is dead: nothing more is counted");
        Season.stop(server);
        done(helper, server);
    }

    @GameTest(template = "test_floor", batch = "winter_two")
    public static void namedMacesAndTheFinalVerdict(GameTestHelper helper) {
        MinecraftServer server = fresh(helper);
        ServerLevel level = helper.getLevel();
        var enchantments = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var density = enchantments.getOrThrow(Enchantments.DENSITY);
        ItemStack plain = new ItemStack(Items.MACE);
        helper.assertFalse(plain.supportsEnchantment(density) || plain.isPrimaryItemFor(density), "an ordinary mace can't be enchanted");
        helper.assertFalse(plain.supportsEnchantment(enchantments.getOrThrow(Enchantments.UNBREAKING)), "not even with Unbreaking");

        ItemStack densityMace = Maces.make(server, MaceKind.DENSITY);
        helper.assertTrue(densityMace.getEnchantments().getLevel(density) == 5, "the Density mace has Density V");
        helper.assertTrue(Maces.make(server, MaceKind.DENSITY).isEmpty(), "one Density mace a world");
        helper.assertTrue(densityMace.supportsEnchantment(enchantments.getOrThrow(Enchantments.MENDING))
                && !densityMace.supportsEnchantment(enchantments.getOrThrow(Enchantments.BREACH)), "named maces take Mending, not another mace's enchantment");

        ServerPlayer wielder = player(helper, "mace_wielder");
        wielder.setItemInHand(InteractionHand.MAIN_HAND, densityMace);
        wielder.fallDistance = 5;
        helper.assertTrue(MaceItem.canSmashAttack(wielder), "falling, it smashes");
        Zombie target = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        densityMace.getItem().hurtEnemy(densityMace, target, wielder);
        densityMace.getItem().postHurtEnemy(densityMace,target,wielder);
        wielder.fallDistance=5;
        helper.assertTrue(Maces.remaining(densityMace)>0 && MaceItem.canSmashAttack(wielder)
                && densityMace.getEnchantmentLevel(density)==0 && densityMace.getTagEnchantments().getLevel(density)==5,
                "density rests without losing the vanilla smash or stored enchantment");
        ItemStack wind = Maces.make(server, MaceKind.WIND_BURST);
        wielder.setItemInHand(InteractionHand.MAIN_HAND, wind);
        wind.getItem().hurtEnemy(wind,target,wielder);
        wind.getItem().postHurtEnemy(wind,target,wielder);
        helper.assertTrue(Maces.remaining(wind)>0,"wind burst recharges independently");
        target.discard();

        FinalVerdictRite rite = (FinalVerdictRite) AltarRites.byId(FinalVerdictRite.ID);
        helper.assertTrue(rite != null, "the rite is registered with Hypercrown's altar");
        ItemStack breach = Maces.make(server, MaceKind.BREACH);
        List<ItemEntity> dropped = new ArrayList<>();
        for (ItemStack stack : List.of(wind, densityMace, breach)) dropped.add(new ItemEntity(level, 0, 0, 0, stack.copy()));
        helper.assertTrue(rite.gather(dropped) == null, "without the egg, no ritual");
        helper.assertTrue(rite.missing(dropped).size() == 1 && rite.missing(dropped).get(0).getString().equals(new ItemStack(Items.DRAGON_EGG).getHoverName().getString()),
                "the egg is what's missing");
        dropped.add(new ItemEntity(level, 0, 0, 0, new ItemStack(Items.DRAGON_EGG)));
        List<ItemEntity> parts = rite.gather(dropped);
        helper.assertTrue(parts != null && parts.size() == 4, "the three maces and the egg begin it");
        helper.assertTrue(rite.refuse(wielder) == null, "it hasn't been made yet");
        List<ItemStack> back = new ArrayList<>();
        ItemStack verdict = rite.finish(wielder, parts.stream().map(ItemEntity::getItem).toList(), back);
        helper.assertTrue(verdict.is(WinterRegistries.mace(MaceKind.FINAL_VERDICT).get()), "the maces become The Final Verdict");
        helper.assertTrue(back.size() == 1 && back.get(0).is(Items.DRAGON_EGG), "and the egg is given back");
        helper.assertTrue(verdict.getEnchantments().size() == 3, "with all three enchantments");
        Maces.recharge(verdict);
        helper.assertTrue(verdict.getAllEnchantments(enchantments).size()==0
                && verdict.getTagEnchantments().size()==3 && Maces.remaining(verdict)>0,
                "Final Verdict temporarily suppresses all three powers");
        helper.assertTrue(rite.refuse(wielder) != null, "once a world");
        done(helper, server);
    }
}
