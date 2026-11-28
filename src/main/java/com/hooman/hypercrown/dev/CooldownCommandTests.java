package com.hooman.hypercrown.dev;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * {@code /hypercrown cooldowns}: {@code clear} ends running cooldowns; {@code off} keeps any from starting (crown moves
 * and gems) and lifts the escape lock, kept through saving; {@code on} puts them back; and only operators may use it.
 */
@GameTestHolder(HypercrownMod.MODID)
@PrefixGameTestTemplate(false)
public final class CooldownCommandTests {
    private CooldownCommandTests() {}

    private static void run(GameTestHelper helper, CommandSourceStack source, String command) {
        helper.getLevel().getServer().getCommands().performPrefixedCommand(source, command);
    }

    @GameTest(template = "test_floor", batch = "cooldown_command")
    public static void cooldownCommandClearsAndTurnsOff(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "tester"));
        CrownPlayerData data = CrownHelper.data(player);
        CommandSourceStack op = player.createCommandSourceStack().withPermission(2).withSuppressedOutput();
        long now = CrownHelper.serverTime(player);
        try {
            // Not for players who aren't operators.
            data.startCooldown(Ability.REAP, now, 1000);
            run(helper, player.createCommandSourceStack().withPermission(0).withSuppressedOutput(), "hypercrown cooldowns clear");
            helper.assertTrue(data.remaining(Ability.REAP, now) == 1000, "a player who isn't an operator cleared their cooldowns");

            // Clear: what is running ends.
            data.startGemCooldown("void_emerald", now, 500);
            run(helper, op, "hypercrown cooldowns clear");
            helper.assertTrue(data.remaining(Ability.REAP, now) == 0 && data.gemRemaining("void_emerald", now) == 0, "clear left a cooldown running");

            // Off: none start, and no escape lock; kept through saving.
            data.lastPvpTick = now;
            run(helper, op, "hypercrown cooldowns off");
            data.startCooldown(Ability.BLINK, now, 400);
            data.startGemCooldown("void_emerald", now, 400);
            helper.assertTrue(data.remaining(Ability.BLINK, now) == 0 && data.gemRemaining("void_emerald", now) == 0, "a cooldown started with cooldowns off");
            helper.assertTrue(CrownHelper.escapeLockLeft(player) == 0, "the escape lock held with cooldowns off");
            CrownPlayerData reloaded = new CrownPlayerData();
            CompoundTag saved = data.serializeNBT(helper.getLevel().registryAccess());
            reloaded.deserializeNBT(helper.getLevel().registryAccess(), saved);
            helper.assertTrue(reloaded.noCooldowns, "cooldowns being off was forgotten on reload");

            // On: they start again, and the lock is back.
            run(helper, op, "hypercrown cooldowns on");
            data.startCooldown(Ability.BLINK, now, 400);
            helper.assertTrue(data.remaining(Ability.BLINK, now) == 400, "cooldowns didn't come back on");
            helper.assertTrue(CrownHelper.escapeLockLeft(player) > 0, "the escape lock didn't come back");
        } finally {
            data.noCooldowns = false;
            data.clearCooldowns();
            data.lastPvpTick = -10_000;
        }
        helper.succeed();
    }
}
