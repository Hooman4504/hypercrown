package com.hooman.hypercrown.item;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.event.CrownHold;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** The Tracker Tablet: the contest's bars are only for those holding one (or the crown's holder), unless everyone sees them. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class TrackerTabletTests {
    private TrackerTabletTests() {}

    @GameTest(template = "test_floor", batch = "tracker_tablet")
    public static void trackerTabletShowsTheBars(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "tablet_test"));
        boolean everyone = HypercrownConfig.CONTEST_BARS_FOR_EVERYONE.get();
        try {
            HypercrownConfig.CONTEST_BARS_FOR_EVERYONE.set(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            helper.assertFalse(CrownHold.seesBars(player), "a player without a tablet sees the contest's bars");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModRegistries.TRACKER_TABLET.get()));
            helper.assertTrue(CrownHold.seesBars(player), "a tablet in hand doesn't show the bars");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModRegistries.TRACKER_TABLET.get()));
            helper.assertTrue(CrownHold.seesBars(player), "a tablet in the offhand doesn't show the bars");
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            HypercrownConfig.CONTEST_BARS_FOR_EVERYONE.set(true);
            helper.assertTrue(CrownHold.seesBars(player), "contestBarsForEveryone doesn't show everyone the bars");
        } finally {
            HypercrownConfig.CONTEST_BARS_FOR_EVERYONE.set(everyone);
        }
        helper.succeed();
    }

    /** The tablet's pins: the crown and the egg to start, at most three, kept on the tablet; and every card in a tab. */
    @GameTest(template = "test_floor", batch = "tracker_tablet")
    public static void trackerTabletPinsCards(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "pin_test"));
        ItemStack tablet = new ItemStack(ModRegistries.TRACKER_TABLET.get());
        player.setItemInHand(InteractionHand.OFF_HAND, tablet);
        helper.assertTrue(com.hooman.hypercrown.event.Trackables.pins(tablet).equals(java.util.List.of("crown", "egg")), "a new tablet doesn't pin the crown and the egg");
        com.hooman.hypercrown.event.Trackables.pin(player, "egg", false);
        com.hooman.hypercrown.event.Trackables.pin(player, "stars", true);
        com.hooman.hypercrown.event.Trackables.pin(player, "team", true);
        helper.assertTrue(com.hooman.hypercrown.event.Trackables.pins(player.getOffhandItem()).equals(java.util.List.of("crown", "stars", "team")),
                "pins weren't kept on the tablet: " + com.hooman.hypercrown.event.Trackables.pins(player.getOffhandItem()));
        com.hooman.hypercrown.event.Trackables.pin(player, "egg", true);
        helper.assertTrue(com.hooman.hypercrown.event.Trackables.pins(player.getOffhandItem()).size() == com.hooman.hypercrown.event.Trackables.MAX_PINS, "a fourth pin was let on");
        var cards = com.hooman.hypercrown.event.Trackables.cards(player);
        for (var card : cards) helper.assertTrue(com.hooman.hypercrown.network.TrackerPayload.CATEGORIES.contains(card.category()), "a card outside the tabs: " + card.id());
        helper.assertTrue(cards.stream().anyMatch(c -> c.id().equals("stars") && c.category().equals("world")), "fallen stars aren't on the World tab");
        helper.assertTrue(cards.stream().anyMatch(c -> c.id().equals("weapons") && c.category().equals("relics")), "forged weapons aren't on the Relics tab");
        helper.succeed();
    }
}
