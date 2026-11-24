package com.hooman.hypercrown.protection;

import com.hooman.hypercrown.event.GemProtectionCheckEvent;
import dev.ftb.mods.ftbchunks.api.ClaimedChunkManager;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

/**
 * FTB Chunks: a claimed chunk is protected from a player whom FTB Chunks would stop from editing blocks there (its
 * block-edit rule, which covers team membership, allies, the team's settings and admin bypass). The same rule answers
 * every kind of question, including shielding entities: FTB Chunks has no general rule for harming them. With no
 * player to ask about, any claimed chunk is protected. Only loaded when FTB Chunks is installed.
 */
public final class FtbChunksClaims implements ProtectionIntegrations.Claims {
    @Override
    public boolean protects(@Nullable ServerPlayer user, ServerLevel level, ChunkPos chunk, GemProtectionCheckEvent.Action action) {
        if (!FTBChunksAPI.api().isManagerLoaded()) return false;
        ClaimedChunkManager manager = FTBChunksAPI.api().getManager();
        if (manager.getChunk(new ChunkDimPos(level.dimension(), chunk)) == null) return false;
        if (user == null) return true;
        return manager.shouldPreventInteraction(user, InteractionHand.MAIN_HAND, chunk.getMiddleBlockPosition(user.getBlockY()), Protection.EDIT_BLOCK, null);
    }
}
