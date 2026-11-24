package com.hooman.hypercrown.protection;

import com.hooman.hypercrown.event.GemProtectionCheckEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import xaero.pac.common.server.api.OpenPACServerAPI;

/**
 * Open Parties and Claims: a claimed chunk is protected from a player who does not have access to that claim (its
 * owner, the owner's party and allies as the claim is configured, and anyone with a full pass, do). The same rule
 * answers every kind of question. With no player to ask about, any claimed chunk is protected. Only loaded when Open
 * Parties and Claims is installed.
 */
public final class OpenPartiesAndClaims implements ProtectionIntegrations.Claims {
    @Override
    public boolean protects(@Nullable ServerPlayer user, ServerLevel level, ChunkPos chunk, GemProtectionCheckEvent.Action action) {
        OpenPACServerAPI api = OpenPACServerAPI.get(level.getServer());
        ResourceLocation dimension = level.dimension().location();
        if (api.getServerClaimsManager().get(dimension, chunk) == null) return false;
        if (user == null) return true;
        return !api.getChunkProtection().hasChunkAccess(user, dimension, chunk.x, chunk.z);
    }
}
