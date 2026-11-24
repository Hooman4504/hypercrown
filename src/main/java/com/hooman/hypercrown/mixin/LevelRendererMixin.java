package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.ability.Shadowstalk;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * With the camera inside a solid block, the world's chunks are culled as if nothing could be seen past it, except for a
 * spectator. A player in the shadows (Shadowstalk) passes through blocks as a spectator does, so they see as one does:
 * the caves, rooms and tunnels around them while inside rock or walls. (Sodium takes the same flag.)
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;setupRender(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;ZZ)V"),
            index = 3)
    private boolean hypercrown$seeAsASpectator(boolean spectator) {
        return spectator || Shadowstalk.localPhased;
    }
}
