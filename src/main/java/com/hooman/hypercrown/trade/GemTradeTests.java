package com.hooman.hypercrown.trade;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemBinding;
import com.hooman.hypercrown.gem.GemDuplicates;
import com.hooman.hypercrown.gem.GemIdentity;
import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Gem trades: a confirmed trade swaps the gems and binds each to its new owner; gems of different quality don't trade. */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class GemTradeTests {
    private GemTradeTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        player.getInventory().clearContent();
        return player;
    }

    private static ItemStack gem(MinecraftServer server, CatastropheGem kind, ServerPlayer owner, GemQuality quality) {
        ItemStack stack = kind.stack();
        stack.set(ModRegistries.OWNER.get(), new CrownOwner(owner.getUUID(), owner.getGameProfile().getName()));
        GemQuality.set(stack, quality);
        GemDuplicates.stamp(server, stack);
        return stack;
    }

    @GameTest(template = "test_floor", batch = "gem_trade")
    public static void tradeSwapsAndRebindsGems(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer a = player(helper, "trade_a"), b = player(helper, "trade_b");
        ItemStack emerald = gem(server, CatastropheGem.VOID_EMERALD, a, GemQuality.WORN);
        ItemStack sapphire = gem(server, CatastropheGem.CELESTIAL_SAPPHIRE, b, GemQuality.WORN);
        GemIdentity oldEmerald = emerald.get(ModRegistries.GEM_IDENTITY.get());
        ItemStack leftBehind = emerald.copy(); // a copy of the old emerald, as a grave mod might leave
        a.getInventory().setItem(3, emerald);
        b.getInventory().setItem(7, sapphire);
        GemTrades.Trade trade = new GemTrades.Trade(a.getUUID(), b.getUUID());
        trade.pick(a.getUUID(), 3, a.getInventory().getItem(3));
        trade.pick(b.getUUID(), 7, b.getInventory().getItem(7));
        trade.confirm(a.getUUID(), true);
        trade.confirm(b.getUUID(), true);
        helper.assertTrue(GemTrades.swap(server, trade, a, b), "a confirmed trade of two Worn gems didn't go through");
        ItemStack gotA = a.getInventory().getItem(3), gotB = b.getInventory().getItem(7);
        helper.assertTrue(gotA.is(CatastropheGem.CELESTIAL_SAPPHIRE.stack().getItem()) && gotB.is(CatastropheGem.VOID_EMERALD.stack().getItem()),
                "the gems didn't swap: " + gotA + ", " + gotB);
        helper.assertTrue(GemBinding.ownedBy(gotA, a) && GemBinding.ownedBy(gotB, b), "the traded gems aren't bound to their new owners");
        helper.assertTrue(GemQuality.of(gotA) == GemQuality.WORN && GemQuality.of(gotB) == GemQuality.WORN, "a trade changed a gem's quality");
        GemIdentity newEmerald = gotB.get(ModRegistries.GEM_IDENTITY.get());
        helper.assertTrue(newEmerald != null && !newEmerald.id().equals(oldEmerald.id()), "the traded gem kept its old identity");
        helper.assertTrue(GemDuplicates.verified(server, gotB), "the traded gem isn't genuine for its new owner");
        helper.assertFalse(GemDuplicates.verified(server, leftBehind), "a copy of the gem from before the trade is still genuine");
        helper.succeed();
    }

    @GameTest(template = "test_floor", batch = "gem_trade_quality")
    public static void gemsOfDifferentQualityDontTrade(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer a = player(helper, "trade_c"), b = player(helper, "trade_d");
        a.getInventory().setItem(0, gem(server, CatastropheGem.VOID_EMERALD, a, GemQuality.PRISTINE));
        b.getInventory().setItem(0, gem(server, CatastropheGem.CELESTIAL_SAPPHIRE, b, GemQuality.CRACKED));
        GemTrades.Trade trade = new GemTrades.Trade(a.getUUID(), b.getUUID());
        trade.pick(a.getUUID(), 0, a.getInventory().getItem(0));
        trade.pick(b.getUUID(), 0, b.getInventory().getItem(0));
        trade.confirm(a.getUUID(), true);
        trade.confirm(b.getUUID(), true);
        helper.assertFalse(GemTrades.swap(server, trade, a, b), "a Pristine gem traded for a Cracked one");
        helper.assertTrue(GemBinding.ownedBy(a.getInventory().getItem(0), a) && a.getInventory().getItem(0).is(CatastropheGem.VOID_EMERALD.stack().getItem()),
                "a refused trade moved a gem");
        helper.assertFalse(trade.okA || trade.okB, "a refused trade kept its confirmations");
        // Changing a pick takes back both confirmations.
        trade.confirm(a.getUUID(), true);
        trade.confirm(b.getUUID(), true);
        trade.pick(b.getUUID(), -1, ItemStack.EMPTY);
        helper.assertFalse(trade.okA || trade.okB, "changing a pick didn't take back the confirmations");
        helper.succeed();
    }
}
