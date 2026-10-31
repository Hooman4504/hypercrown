package com.hooman.hypercrown.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

/**
 * Ice made in an instant by Frostmaw. It keeps its own clock, so a world saved mid-freeze still thaws, drops nothing, and
 * leaves no water behind when it goes.
 */
public final class FlashIceBlock extends HalfTransparentBlock {
    private static final int MIN_LIFE = 60, MAX_LIFE = 90;

    public FlashIceBlock() {
        super(BlockBehaviour.Properties.ofFullCopy(Blocks.ICE).strength(1.0f).randomTicks().noLootTable().pushReaction(PushReaction.BLOCK));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!level.isClientSide) level.scheduleTick(pos, this, level.getRandom().nextIntBetweenInclusive(MIN_LIFE, MAX_LIFE));
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.removeBlock(pos, false);
        level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(state));
        if (random.nextInt(4) == 0) level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.4f, 1.4f);
    }

    /** A safety net in case the scheduled thaw was lost. */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.removeBlock(pos, false);
    }
}
