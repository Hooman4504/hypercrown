package com.hooman.hypercrown.omen;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.relic.RegaliaItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * The King's Bequest on a small server: each player inherits one piece at most, ever; no one carrying a piece inherits
 * another; pieces with no heir wait for a later Bequest instead of falling near the players; and it only comes while
 * {@code bequestMinPlayers} could inherit. Test players are FakePlayers, handed to the Bequest directly.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class BequestTests {
    private BequestTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        player.getInventory().clearContent();
        return player;
    }

    private static long pieces(ServerPlayer player) {
        return player.getInventory().items.stream().filter(s -> s.getItem() instanceof RegaliaItem).count();
    }

    @GameTest(template = "test_floor", batch = "bequest")
    public static void bequestGivesEachHeirOnePieceEver(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        OmenData data = OmenData.get(server);
        int wasGiven = data.regaliaGiven();
        int pieceCount = RegaliaItem.Piece.values().length;
        helper.assertTrue(HypercrownConfig.BEQUEST_MIN_PLAYERS.get() == 2, "this test expects bequestMinPlayers at its default, 2");
        data.resetRegalia();
        try {
            ServerPlayer a = player(helper, "heir_a"), b = player(helper, "heir_b"), c = player(helper, "heir_c");

            // One player alone can't bring it, however many pieces are left.
            helper.assertFalse(Omens.bequestCanCome(data, List.of(a)), "the Bequest could come with one player on");
            helper.assertTrue(Omens.bequestCanCome(data, List.of(a, b, c)), "the Bequest couldn't come with three possible heirs");

            // Three heirs, four pieces: one each, and the fourth waits (it doesn't fall as a star).
            int starsBefore = data.caches().size();
            Omens.bequest(server, List.of(a, b, c));
            for (ServerPlayer heir : List.of(a, b, c)) {
                helper.assertTrue(pieces(heir) == 1, heir.getGameProfile().getName() + " got " + pieces(heir) + " pieces, not one");
                helper.assertTrue(data.regaliaHeir(heir.getUUID()), heir.getGameProfile().getName() + " wasn't remembered as an heir");
            }
            helper.assertTrue(Omens.regaliaLeft(data).size() == pieceCount - 3, "the piece with no heir didn't wait: " + Omens.regaliaLeft(data));
            helper.assertTrue(data.caches().size() == starsBefore, "the piece with no heir fell as a star");

            // The same three again: none of them can inherit, so it can't come, and forced it gives them nothing.
            helper.assertFalse(Omens.bequestCanCome(data, List.of(a, b, c)), "the Bequest could come again for the same heirs");
            Omens.bequest(server, List.of(a, b, c));
            for (ServerPlayer heir : List.of(a, b, c))
                helper.assertTrue(pieces(heir) == 1, heir.getGameProfile().getName() + " inherited a second piece");

            // Even after giving their piece away, an heir stays one; and no one carrying a piece inherits another.
            ItemStack passed = a.getInventory().items.stream().filter(s -> s.getItem() instanceof RegaliaItem).findFirst().orElseThrow();
            ServerPlayer holder = player(helper, "holder"), newcomer = player(helper, "newcomer");
            holder.getInventory().add(passed.copy());
            passed.setCount(0);
            helper.assertTrue(Omens.heirs(data, List.of(a, holder, newcomer)).equals(List.of(newcomer)),
                    "only the newcomer should be able to inherit: " + Omens.heirs(data, List.of(a, holder, newcomer)).stream().map(p -> p.getGameProfile().getName()).toList());
            helper.assertFalse(Omens.bequestCanCome(data, List.of(a, holder, newcomer)), "the Bequest could come with only one possible heir");

            // A second newcomer makes two: the last piece goes to one of them, and then the set is out.
            ServerPlayer another = player(helper, "another");
            helper.assertTrue(Omens.bequestCanCome(data, List.of(a, holder, newcomer, another)), "two new heirs couldn't bring the Bequest");
            Omens.bequest(server, List.of(a, holder, newcomer, another));
            helper.assertTrue(pieces(newcomer) + pieces(another) == 1, "the last piece didn't go to exactly one newcomer");
            helper.assertTrue(pieces(holder) == 1 && pieces(a) == 0, "a player who isn't a new heir got the last piece");
            helper.assertTrue(Omens.regaliaLeft(data).isEmpty(), "pieces were left after the last one went out");
            helper.assertFalse(Omens.bequestCanCome(data, List.of(player(helper, "late_a"), player(helper, "late_b"))), "the Bequest could come with no pieces left");

            // /hypercrown regalia reset forgets the heirs as well as the pieces.
            data.resetRegalia();
            helper.assertFalse(data.regaliaHeir(a.getUUID()), "the reset didn't forget the heirs");
            helper.assertTrue(Omens.regaliaLeft(data).size() == pieceCount, "the reset didn't make every piece available");
        } finally {
            data.resetRegalia();
            for (RegaliaItem.Piece piece : RegaliaItem.Piece.values())
                if ((wasGiven & (1 << piece.ordinal())) != 0) data.giveRegalia(piece.ordinal());
        }
        helper.succeed();
    }
}
