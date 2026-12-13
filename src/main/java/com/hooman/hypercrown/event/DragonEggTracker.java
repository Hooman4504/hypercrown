package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.data.CrownWorldData.EggState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.EndPodiumFeature;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Keeps track of the world's Dragon Egg, so that everyone can see roughly where it is and no one can hide it: who is
 * carrying it, or where it lies or has been placed. A player who logs out with it leaves it where they stood. The
 * record is kept in {@link CrownWorldData}, so it survives restarts and unloaded chunks.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class DragonEggTracker {
    private DragonEggTracker() {}

    /** A dragon egg teleports up to 15 blocks across and 7 up or down when it is hit; this covers where it can land. */
    private static final int TELEPORT_REACH = 16, TELEPORT_RISE = 8;

    static boolean enabled() {
        return HypercrownConfig.SPEC.isLoaded() && HypercrownConfig.GUARD_DRAGON_EGG.get();
    }

    private static String dim(Level level) {
        return level.dimension().location().toString();
    }

    private static @Nullable ServerLevel level(MinecraftServer server, String dim) {
        return dim == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dim)));
    }

    /** Called from the dropped egg's tick. */
    static void seenDropped(ItemEntity item) {
        CrownWorldData.get(item.getServer()).setEgg(EggState.DROPPED, dim(item.level()), item.blockPosition().asLong(), null);
    }

    /** The ritual has used the egg up. */
    public static void consumed(MinecraftServer server) {
        CrownWorldData.get(server).clearEgg();
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!enabled() || !(event.getLevel() instanceof ServerLevel level) || !event.getPlacedBlock().is(Blocks.DRAGON_EGG)) return;
        CrownWorldData.get(level.getServer()).setEgg(EggState.PLACED, dim(level), event.getPos().asLong(), null);
    }

    /**
     * A placed egg falls like sand, and a falling block that drops out of the world is gone: an egg over the void (at an
     * End island's edge, or where hitting it sent it) would be lost. Just below the world's floor it is caught and
     * becomes a dropped egg instead, floating above the void like any dropped egg (see {@code CrownContest.guardDropped}).
     * While it falls, it is followed, so the record knows where it lands.
     */
    @SubscribeEvent
    public static void onFallingTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof FallingBlockEntity falling) || !(falling.level() instanceof ServerLevel level) || falling.isRemoved()
                || !enabled() || !falling.getBlockState().is(Blocks.DRAGON_EGG)) return;
        if (falling.getY() >= level.getMinBuildHeight()) {
            CrownWorldData.get(level.getServer()).setEgg(EggState.DROPPED, dim(level), falling.blockPosition().asLong(), null);
            return;
        }
        falling.discard();
        ItemEntity item = new ItemEntity(level, falling.getX(), level.getMinBuildHeight() + 1, falling.getZ(), new ItemStack(Items.DRAGON_EGG), 0, 0, 0);
        item.setNoGravity(true);
        item.setInvulnerable(true);
        item.setUnlimitedLifetime();
        level.addFreshEntity(item);
        seenDropped(item);
        level.getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("message.hypercrown.egg.caught").withStyle(ChatFormatting.LIGHT_PURPLE), false);
    }

    /** The egg can't leave the world with a player: it falls where they stood. */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;
        boolean left = false;
        Inventory inventory = player.getInventory();
        for (var list : java.util.List.of(inventory.items, inventory.armor, inventory.offhand)) {
            for (int i = 0; i < list.size(); i++) {
                ItemStack stack = list.get(i);
                if (!stack.is(Items.DRAGON_EGG)) continue;
                list.set(i, ItemStack.EMPTY);
                ItemEntity item = new ItemEntity(player.level(), player.getX(), player.getY() + 0.5, player.getZ(), stack, 0, 0, 0);
                player.level().addFreshEntity(item);
                seenDropped(item);
                left = true;
            }
        }
        if (left) player.getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("message.hypercrown.egg.left", player.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE), false);
    }

    /** Once a second: finds who carries the egg, follows a placed egg that has teleported, and spots the first one on the podium. */
    public static void update(MinecraftServer server) {
        if (!enabled()) return;
        CrownWorldData world = CrownWorldData.get(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator() || !player.getInventory().hasAnyMatching(s -> s.is(Items.DRAGON_EGG))) continue;
            world.setEgg(EggState.CARRIED, dim(player.level()), player.blockPosition().asLong(), player.getGameProfile().getName());
            return;
        }
        switch (world.eggState()) {
            // Nobody has it any more, and it was neither dropped nor placed: it went somewhere this can't follow.
            case CARRIED -> world.clearEgg();
            case PLACED -> {
                ServerLevel level = level(server, world.eggDim());
                BlockPos pos = BlockPos.of(world.eggPos());
                if (level == null || !level.isLoaded(pos) || level.getBlockState(pos).is(Blocks.DRAGON_EGG)) return;
                BlockPos moved = search(level, pos);
                if (moved != null) world.setEgg(EggState.PLACED, world.eggDim(), moved.asLong(), null);
                else world.clearEgg();
            }
            case DROPPED -> {
                // A falling egg that landed is a placed one again (a dropped egg item keeps saying where it lies).
                ServerLevel level = level(server, world.eggDim());
                BlockPos pos = BlockPos.of(world.eggPos());
                if (level == null || !level.isLoaded(pos)) return;
                for (BlockPos at : new BlockPos[]{pos, pos.below(), pos.above()})
                    if (level.getBlockState(at).is(Blocks.DRAGON_EGG)) world.setEgg(EggState.PLACED, world.eggDim(), at.asLong(), null);
            }
            case UNKNOWN -> {
                // The egg the first dragon leaves is set on the exit portal directly, without a placement event.
                ServerLevel end = server.getLevel(Level.END);
                if (end == null) return;
                BlockPos podium = EndPodiumFeature.getLocation(BlockPos.ZERO);
                if (!end.isLoaded(podium)) return;
                BlockPos top = end.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, podium);
                for (BlockPos pos : new BlockPos[]{top, top.below()})
                    if (end.getBlockState(pos).is(Blocks.DRAGON_EGG)) world.setEgg(EggState.PLACED, dim(end), pos.asLong(), null);
            }
            default -> {}
        }
    }

    private static @Nullable BlockPos search(ServerLevel level, BlockPos from) {
        for (BlockPos pos : BlockPos.betweenClosed(from.offset(-TELEPORT_REACH, -TELEPORT_RISE, -TELEPORT_REACH), from.offset(TELEPORT_REACH, TELEPORT_RISE, TELEPORT_REACH)))
            if (level.isLoaded(pos) && level.getBlockState(pos).is(Blocks.DRAGON_EGG)) return pos.immutable();
        return null;
    }

    /** The egg bar's text, or null when no one knows where the egg is. */
    static @Nullable Component barText(CrownWorldData world) {
        if (!enabled() || world.eggState() == EggState.UNKNOWN) return null;
        ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(world.eggDim()));
        Object[] place = CrownHold.where(dim, Vec3.atCenterOf(BlockPos.of(world.eggPos())), HypercrownConfig.EGG_REVEAL_BLOCKS.get());
        return switch (world.eggState()) {
            case CARRIED -> Component.translatable("bar.hypercrown.egg.carried", world.eggCarrier(), place[0], place[1], place[2]);
            case DROPPED -> Component.translatable("bar.hypercrown.egg.dropped", place);
            default -> Component.translatable("bar.hypercrown.egg.placed", place);
        };
    }
}
