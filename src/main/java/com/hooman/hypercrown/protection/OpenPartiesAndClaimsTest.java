package com.hooman.hypercrown.protection;

import com.hooman.hypercrown.gem.GemProtection;
import com.hooman.hypercrown.gem.GemTerrain;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import xaero.pac.common.server.api.OpenPACServerAPI;
import xaero.pac.common.server.claims.api.IServerClaimsManagerAPI;

import java.util.UUID;

/**
 * The Open Parties and Claims half of the claim-mod GameTest. It claims the test's chunk for one player through the
 * mod's own API and checks that Hypercrown then protects it from another player, and not from its owner. Only loaded
 * when Open Parties and Claims is (it is not shipped or needed otherwise): {@code gradlew runGameTestServer -PclaimMods=opac}.
 */
public final class OpenPartiesAndClaimsTest {
    private OpenPartiesAndClaimsTest() {}

    public static void run(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(ProtectionIntegrations.active().contains("Open Parties and Claims"), "Open Parties and Claims is loaded but its integration is not active");
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        ChunkPos chunk = new ChunkPos(pos);
        ResourceLocation dimension = level.dimension().location();
        ServerPlayer owner = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "claim_owner"));
        ServerPlayer outsider = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "claim_outsider"));
        Vec3 center = Vec3.atCenterOf(pos);
        IServerClaimsManagerAPI claims = OpenPACServerAPI.get(level.getServer()).getServerClaimsManager();

        level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
        helper.assertTrue(GemProtection.startVerdict(outsider, level, center, 4) == GemProtection.Verdict.ALLOWED, "unclaimed land refused a gem");

        helper.assertTrue(claims.claim(dimension, owner.getUUID(), 0, chunk.x, chunk.z, false) != null, "Open Parties and Claims refused the test claim");
        try {
            helper.assertTrue(GemProtection.startVerdict(outsider, level, center, 4) == GemProtection.Verdict.CLAIM, "a gem was allowed in another player's claim");
            helper.assertFalse(new GemProtection(level, outsider).allows(pos, 0), "block edits were allowed in another player's claim");
            helper.assertFalse(new GemProtection(level, null).allows(pos, 0), "block edits with no player to answer for them were allowed in a claim");
            helper.assertFalse(GemTerrain.begin(level, outsider).remove(pos, 50, false), "a block removal was queued in another player's claim");
            helper.assertTrue(new GemProtection(level, owner).allows(pos, 0), "a claim's owner could not edit blocks in it");
            helper.assertTrue(GemProtection.startVerdict(owner, level, center, 4) == GemProtection.Verdict.ALLOWED, "a claim's owner could not use a gem in it");
        } finally {
            claims.unclaim(dimension, chunk.x, chunk.z);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
        helper.assertTrue(new GemProtection(level, outsider).allows(pos, 0), "land stayed protected after it was unclaimed");
    }
}
