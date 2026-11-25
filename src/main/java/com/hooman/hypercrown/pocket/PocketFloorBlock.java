package com.hooman.hypercrown.pocket;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * The pocket dimension's floor: solid to stand and build on, unbreakable, and drawn as nothing at all (only its edge
 * glows; see {@code PocketFxPainters}). It lets light through and darkens nothing set on it. It has no item.
 */
public final class PocketFloorBlock extends Block {
    public PocketFloorBlock() {
        super(BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(-1.0F, 3_600_000.0F).noLootTable().noOcclusion()
                .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
                .pushReaction(PushReaction.BLOCK).sound(SoundType.AMETHYST));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}
