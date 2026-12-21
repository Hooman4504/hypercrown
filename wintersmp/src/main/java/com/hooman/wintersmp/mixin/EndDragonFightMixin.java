package com.hooman.wintersmp.mixin;

import com.hooman.wintersmp.events.Dragon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.EndPodiumFeature;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/** The first dragon's egg, as it is set on the exit portal, goes to the team that dealt the dragon more damage ({@link Dragon#eggPlaced}). */
@Mixin(EndDragonFight.class)
public abstract class EndDragonFightMixin {
    @Shadow private boolean previouslyKilled;
    @Shadow @Final private BlockPos origin;
    @Shadow @Final private ServerLevel level;
    @Shadow private UUID dragonUUID;
    @Unique private BlockPos wintersmp$egg;

    @Inject(method = "setDragonKilled", at = @At("HEAD"))
    private void wintersmp$whereTheEggGoes(EnderDragon dragon, CallbackInfo ci) {
        wintersmp$egg = !previouslyKilled && dragon.getUUID().equals(dragonUUID)
                ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, EndPodiumFeature.getLocation(origin)) : null;
    }

    @Inject(method = "setDragonKilled", at = @At("TAIL"))
    private void wintersmp$claimTheEgg(EnderDragon dragon, CallbackInfo ci) {
        if (wintersmp$egg != null) Dragon.eggPlaced(level, wintersmp$egg);
        wintersmp$egg = null;
    }
}
