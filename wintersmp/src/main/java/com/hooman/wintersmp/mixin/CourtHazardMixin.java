package com.hooman.wintersmp.mixin;

import com.hooman.wintersmp.honored.CourtProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Natural spread, dispensers and fire from explosions bypass ordinary player placement events. */
@Mixin(Level.class)
public abstract class CourtHazardMixin {
    @Inject(method="setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at=@At("HEAD"),cancellable=true)
    private void wintersmp$protectCourt(BlockPos pos,BlockState state,int flags,int depth,CallbackInfoReturnable<Boolean> result) {
        if(!((Object)this instanceof ServerLevel world) || world.dimension()!=Level.OVERWORLD) return;
        if(!(state.getBlock() instanceof LiquidBlock) && !state.is(BlockTags.FIRE)) return;
        if(!world.getServer().isSameThread() || !world.getServer().isReady()) return;
        if(CourtProtection.inside(world,pos) && world.getBlockState(pos).getFluidState().isEmpty())
            result.setReturnValue(false);
    }
}
