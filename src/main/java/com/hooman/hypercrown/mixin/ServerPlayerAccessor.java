package com.hooman.hypercrown.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A sparring bot starts with no respawn protection: it is there to be fought ({@code bot.SparringBots}). */
@Mixin(ServerPlayer.class)
public interface ServerPlayerAccessor {
    @Accessor("spawnInvulnerableTime")
    void hypercrown$setSpawnInvulnerableTime(int ticks);
}
