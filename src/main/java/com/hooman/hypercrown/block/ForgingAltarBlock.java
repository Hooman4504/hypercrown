package com.hooman.hypercrown.block;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.quest.ForgingQuests;
import com.hooman.hypercrown.quest.WeaponQuestData;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * The Forging Altar: where forged weapons are made. It stands in the middle of its platform ({@link AltarStructure}),
 * which the world builds on the nearest good land to 0, 0 when it first starts and makes the world's spawn. Everything is
 * done by dropping items on the platform (which spawn protection allows): a catastrophe gem begins its questline, the
 * gathering's items are taken, and the finished book with the weapon's parts starts the ritual. Using the altar itself
 * shows your progress. See {@link ForgingQuests}.
 */
public class ForgingAltarBlock extends BaseEntityBlock {
    public static final MapCodec<ForgingAltarBlock> CODEC = simpleCodec(ForgingAltarBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(box(0, 0, 0, 16, 4, 16), box(3, 4, 3, 13, 10, 13), box(1, 10, 1, 15, 14, 15));

    public ForgingAltarBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ForgingAltarBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModRegistries.FORGING_ALTAR_ENTITY.get(), ForgingAltarBlockEntity::serverTick);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Used, it shows where your questline stands (everything else is done by dropping items on the platform). */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer user) ForgingQuests.showProgress(user);
        return InteractionResult.CONSUME;
    }

    /** Broken (only by an op in creative, or a command): a ritual on it fails and gives its items back. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server
                && level.getBlockEntity(pos) instanceof ForgingAltarBlockEntity altar && altar.busy()) {
            altar.fail(server, server.getServer().getPlayerList().getPlayer(altar.forger()), "message.hypercrown.altar.failed_broken");
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    /**
     * Builds the world's altar on its first start (with weapon questlines on): on the nearest dry, fairly level land to
     * (0, 0), and makes it the world's spawn. A world with the first build's single altar block gets the platform instead.
     */
    public static void placeAtSpawn(MinecraftServer server) {
        WeaponQuestData data = WeaponQuestData.get(server);
        if (data.altarPlaced() || !ForgingQuests.enabled()) return;
        ServerLevel level = server.overworld();
        BlockPos pos = relocate(server, AltarStructure.findSite(level));
        HypercrownMod.LOGGER.info("Built the Forging Altar at {} and made it the world's spawn", pos.toShortString());
    }

    /**
     * Builds the altar's structure with its floor at {@code floor} and makes it the world's altar and spawn. An altar
     * elsewhere loses its altar block (its stones stay, no longer protected), failing any ritual on it.
     */
    public static BlockPos relocate(MinecraftServer server, BlockPos floor) {
        ServerLevel level = server.overworld();
        WeaponQuestData data = WeaponQuestData.get(server);
        BlockPos old = data.altar();
        if (old != null && level.getBlockState(old).is(ModRegistries.FORGING_ALTAR_BLOCK.get())) level.removeBlock(old, false);
        BlockPos altar = AltarStructure.build(level, floor);
        data.setAltar(altar);
        level.setDefaultSpawnPos(new BlockPos(floor.getX(), floor.getY() + 2, floor.getZ() + 3), 180f);
        return altar;
    }
}
