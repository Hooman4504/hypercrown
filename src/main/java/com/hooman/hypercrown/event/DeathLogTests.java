package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.forge.ForgedWeaponRegistry;
import com.hooman.hypercrown.network.TrackerPayload;
import com.hooman.hypercrown.omen.OmenData;
import com.hooman.hypercrown.relic.RegaliaItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** /deaths keeps each player's last three deaths, newest first; the Tracker Tablet's cards name who carries the Regalia and forged weapons. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class DeathLogTests {
    private DeathLogTests() {}

    @GameTest(template = "test_floor", batch = "death_log")
    public static void deathLogKeepsTheLastThree(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "deaths_test"));
        DeathLog log = DeathLog.get(helper.getLevel().getServer());
        for (int i = 0; i < 4; i++) {
            player.setPos(100 + i, 70, -50 - i);
            DeathLog.record(player, "death " + i);
        }
        List<DeathLog.Death> deaths = log.of(player.getUUID());
        helper.assertTrue(deaths.size() == 3, "kept " + deaths.size() + " deaths, not 3");
        helper.assertTrue(deaths.get(0).cause().equals("death 3") && deaths.get(0).x() == 103 && deaths.get(0).z() == -53
                && deaths.get(2).cause().equals("death 1"), "not the newest three, newest first: " + deaths);
        helper.assertTrue(deaths.get(0).dim().equals(helper.getLevel().dimension().location().toString()), "the dimension wasn't kept");
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "tracker_cards")
    public static void trackerCardsNameWhoCarriesWhat(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        String name = "tracker_" + (System.nanoTime() % 10000);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        OmenData omens = OmenData.get(server);
        int given = omens.regaliaGiven();
        ForgedWeaponRegistry registry = ForgedWeaponRegistry.get(server);
        CrownWeaponKind kind = CrownWeaponKind.values()[0];
        boolean wasForged = registry.isForged(kind);
        try {
            player.getInventory().clearContent();
            player.getInventory().setItem(0, RegaliaItem.create(RegaliaItem.Piece.VISOR, server.registryAccess(), true));
            player.getInventory().setItem(1, kind.outputStack());
            omens.giveRegalia(RegaliaItem.Piece.VISOR.ordinal());
            if (!wasForged) registry.claim(kind, player.getUUID(), name);
            Trackables.look(player, System.currentTimeMillis());
            List<TrackerPayload.Card> cards = Trackables.cards(server);
            String regalia = text(cards, "tracker.hypercrown.regalia_title"), weapons = text(cards, "tracker.hypercrown.weapons_title");
            helper.assertTrue(regalia.contains(name), "the Regalia card doesn't name who has the Visor: " + regalia);
            helper.assertTrue(weapons.contains(name), "the forged weapons card doesn't name who has it: " + weapons);
            helper.assertTrue(text(cards, "tracker.hypercrown.omen_title") != null && text(cards, "tracker.hypercrown.stars_title") != null, "a card is missing");
        } finally {
            Trackables.Seen.get(server).forget(Trackables.regaliaKey(RegaliaItem.Piece.VISOR));
            Trackables.Seen.get(server).forget(Trackables.weaponKey(kind));
            if (!wasForged) registry.release(kind);
            if ((given & 1 << RegaliaItem.Piece.VISOR.ordinal()) == 0) omens.ungiveRegalia(RegaliaItem.Piece.VISOR.ordinal());
        }
        helper.succeed();
    }

    /** A card's lines as plain text, found by its title's key (null if there is no such card). */
    private static String text(List<TrackerPayload.Card> cards, String titleKey) {
        for (TrackerPayload.Card card : cards) {
            if (card.title().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals(titleKey))
                return String.join(" | ", card.lines().stream().map(Component::getString).toList());
        }
        return null;
    }
}
