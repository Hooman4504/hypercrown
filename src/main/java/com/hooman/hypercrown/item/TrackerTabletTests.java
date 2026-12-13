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
}
