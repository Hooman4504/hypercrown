package com.hooman.hypercrown.block;

import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.data.CrownWorldData.Spot;
import com.hooman.hypercrown.event.CrownContest;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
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
 * Where the crown is kept while its holder is away. A pedestal belongs to whoever placed it or last claimed it with an
 * empty hand. Use it while wearing your crown to set the crown on it; use it while it holds a crown to take the crown,
 * which makes you its owner. A holder who logs out calmly has their crown sent to their pedestal. It only works under
 * open sky, so a crown on it can be seen and reached, and time held on it counts at a slower rate.
 */
public class CrownPedestalBlock extends BaseEntityBlock {
    public static final MapCodec<CrownPedestalBlock> CODEC = simpleCodec(CrownPedestalBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(box(1, 0, 1, 15, 4, 15), box(4, 4, 4, 12, 12, 12), box(2, 12, 2, 14, 15, 14));

    public CrownPedestalBlock(Properties properties) {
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
        return new CrownPedestalBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModRegistries.CROWN_PEDESTAL_ENTITY.get(), CrownPedestalBlockEntity::serverTick);
    }

    public static Spot spot(Level level, BlockPos pos) {
        return new Spot(level.dimension().location().toString(), pos.asLong());
    }

    /** A pedestal only holds a crown where the sky is open above it: in a dimension with a sky, with nothing overhead. */
    public static boolean openSky(Level level, BlockPos pos) {
        return level.dimensionType().hasSkyLight() && level.canSeeSky(pos.above());
    }

    private static void announce(MinecraftServer server, String key, Object... args) {
        server.getPlayerList().broadcastSystemMessage(Component.translatable(key, args).withStyle(ChatFormatting.GOLD), false);
    }

    private static void tell(Player player, String key, ChatFormatting color, Object... args) {
        player.displayClientMessage(Component.translatable(key, args).withStyle(color), true);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof ServerPlayer player) {
            CrownWorldData.get(player.getServer()).setPedestal(player.getUUID(), spot(level, pos));
            tell(player, "message.hypercrown.pedestal.yours", ChatFormatting.YELLOW);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer user) || !(level.getBlockEntity(pos) instanceof CrownPedestalBlockEntity pedestal)) return InteractionResult.PASS;
        use(user, pedestal);
        return InteractionResult.CONSUME;
    }

    /** Takes the crown off the pedestal, sets the player's crown on it, or makes the pedestal theirs. */
    public static void use(ServerPlayer player, CrownPedestalBlockEntity pedestal) {
        MinecraftServer server = player.getServer();
        Level level = pedestal.getLevel();
        BlockPos pos = pedestal.getBlockPos();
        CrownWorldData world = CrownWorldData.get(server);
        if (pedestal.holds()) {
            if (com.hooman.hypercrown.event.CrownSeasons.ascending(server) && !com.hooman.hypercrown.event.CrownSeasons.isAscendedWinner(player)
                    && CrownContest.isWorldCrown(server, pedestal.crown())) {
                tell(player, "message.hypercrown.pedestal.ascended", ChatFormatting.RED);
                return;
            }
            take(player, pedestal);
            return;
        }
        world.setPedestal(player.getUUID(), spot(level, pos));
        ItemStack crown = player.getItemBySlot(EquipmentSlot.HEAD);
        if (!CrownContest.active() || !CrownContest.isWorldCrown(server, crown) || !CrownHelper.isCanonicalHypercrown(player)) {
            tell(player, "message.hypercrown.pedestal.yours", ChatFormatting.YELLOW);
            return;
        }
        if (!openSky(level, pos)) {
            tell(player, "message.hypercrown.pedestal.no_sky", ChatFormatting.RED);
            return;
        }
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        set(pedestal, crown);
        announce(server, "message.hypercrown.pedestal.set", player.getDisplayName());
    }

    private static void set(CrownPedestalBlockEntity pedestal, ItemStack crown) {
        ServerLevel level = (ServerLevel) pedestal.getLevel();
        pedestal.setCrown(crown);
        CrownWorldData.get(level.getServer()).setCrownPedestal(spot(level, pedestal.getBlockPos()));
        CrownContest.keepLoaded(level, new ChunkPos(pedestal.getBlockPos()));
        level.playSound(null, pedestal.getBlockPos(), SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.2f, 0.8f);
    }

    /** The crown goes onto this player's head, and they become its owner (keeping the time held if it was already theirs). */
    public static void take(ServerPlayer player, CrownPedestalBlockEntity pedestal) {
        if (CrownContest.excluded(player)) return;
        MinecraftServer server = player.getServer();
        ItemStack crown = pedestal.crown();
        pedestal.setCrown(ItemStack.EMPTY);
        CrownWorldData world = CrownWorldData.get(server);
        if (spot(pedestal.getLevel(), pedestal.getBlockPos()).equals(world.crownPedestal())) world.setCrownPedestal(null);
        if (!CrownContest.isWorldCrown(server, crown)) {
            CrownContest.wear(player, crown);
            return;
        }
        CrownOwner owner = crown.get(ModRegistries.OWNER.get());
        boolean own = player.getUUID().equals(world.currentOwner());
        CrownContest.claim(player, crown);
        CrownContest.wear(player, crown);
        pedestal.getLevel().playSound(null, pedestal.getBlockPos(), SoundEvents.ARMOR_EQUIP_NETHERITE.value(), SoundSource.BLOCKS, 1.2f, 1f);
        if (own) announce(server, "message.hypercrown.pedestal.retrieved", player.getDisplayName());
        else announce(server, "message.hypercrown.pedestal.taken", player.getDisplayName(), owner == null ? "?" : owner.name());
    }

    /**
     * Sends a leaving holder's crown to their pedestal, if they have one that still stands, is empty and has open sky.
     * Returns false if it couldn't, in which case the crown is left in the world instead.
     */
    public static boolean sendHome(ServerPlayer player, ItemStack crown) {
        MinecraftServer server = player.getServer();
        Spot spot = CrownWorldData.get(server).pedestalOf(player.getUUID());
        if (spot == null) return false;
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(spot.dim())));
        BlockPos pos = BlockPos.of(spot.pos());
        if (level == null || !(level.getBlockEntity(pos) instanceof CrownPedestalBlockEntity pedestal) || pedestal.holds() || !openSky(level, pos)) return false;
        CrownContest.remove(player, crown);
        set(pedestal, crown);
        announce(server, "message.hypercrown.pedestal.sent_home", player.getDisplayName());
        return true;
    }

    /** However the pedestal goes (broken, blown up, replaced), its crown falls where it stood, and the time held on it is lost. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) {
            CrownWorldData world = CrownWorldData.get(server.getServer());
            if (level.getBlockEntity(pos) instanceof CrownPedestalBlockEntity pedestal && pedestal.holds()) {
                ItemStack crown = pedestal.crown();
                pedestal.setCrown(ItemStack.EMPTY);
                level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, crown, 0, 0.1, 0));
                if (CrownContest.isWorldCrown(server.getServer(), crown)) {
                    world.resetHold();
                    announce(server.getServer(), "message.hypercrown.pedestal.broken");
                }
            }
            world.forgetPedestal(spot(level, pos));
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
