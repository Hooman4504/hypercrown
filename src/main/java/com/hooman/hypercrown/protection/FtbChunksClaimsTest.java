package com.hooman.hypercrown.protection;

import com.hooman.hypercrown.gem.GemProtection;
import com.hooman.hypercrown.gem.GemTerrain;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.ClaimResult;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.util.UUID;

/**
 * The FTB Chunks half of the claim-mod GameTest. It claims the test's chunk for a server team through FTB Chunks' own
 * API and checks that Hypercrown then treats it as protected. Only loaded when FTB Chunks is (it is not shipped or
 * needed otherwise): {@code gradlew runGameTestServer -PclaimMods=ftb}.
 */
public final class FtbChunksClaimsTest {
    private FtbChunksClaimsTest() {}

    private static final String TEAM = "hypercrown_gametest";

    public static void run(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(ProtectionIntegrations.active().contains("FTB Chunks"), "FTB Chunks is loaded but its integration is not active");
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        ChunkDimPos chunk = new ChunkDimPos(level.dimension(), new ChunkPos(pos));
        CommandSourceStack source = level.getServer().createCommandSourceStack();
        ServerPlayer outsider = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "claim_outsider"));
        outsider.moveTo(Vec3.atCenterOf(pos));
        Vec3 center = Vec3.atCenterOf(pos);

        level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
        helper.assertTrue(GemProtection.startVerdict(outsider, level, center, 4) == GemProtection.Verdict.ALLOWED, "unclaimed land refused a gem");
        helper.assertTrue(new GemProtection(level, outsider).allows(pos, 0), "unclaimed land refused block edits");

        Team team;
        try {
            team = FTBTeamsAPI.api().getManager().getTeamByName(TEAM).orElse(null);
            if (team == null) team = FTBTeamsAPI.api().getManager().createServerTeam(source, TEAM, "", Color4I.WHITE);
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException("could not make a team to claim with", e);
        }
        ChunkTeamData data = FTBChunksAPI.api().getManager().getOrCreateData(team);
        ClaimResult claimed = data.claim(source, chunk, false);
        helper.assertTrue(claimed.isSuccess(), "FTB Chunks refused the test claim: " + claimed.getResultId());
        try {
            helper.assertTrue(GemProtection.startVerdict(outsider, level, center, 4) == GemProtection.Verdict.CLAIM, "a gem was allowed in an FTB Chunks claim");
            helper.assertFalse(new GemProtection(level, outsider).allows(pos, 0), "block edits were allowed in an FTB Chunks claim");
            helper.assertFalse(new GemProtection(level, null).allows(pos, 0), "block edits with no player to answer for them were allowed in a claim");
            helper.assertFalse(GemTerrain.begin(level, outsider).remove(pos, 50, false), "a block removal was queued in an FTB Chunks claim");
        } finally {
            data.unclaim(source, chunk, false);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
        helper.assertTrue(new GemProtection(level, outsider).allows(pos, 0), "land stayed protected after it was unclaimed");
    }
}
