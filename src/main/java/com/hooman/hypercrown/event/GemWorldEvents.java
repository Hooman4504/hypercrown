package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.data.CrownPlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

import static com.hooman.hypercrown.HypercrownMod.MODID;

/** Deepslate discovery and ticking for channels and persistent gemstone zones. */
@EventBusSubscriber(modid = MODID)
public final class GemWorldEvents {
    private GemWorldEvents() {}

    @SubscribeEvent
    public static void onBlockDrops(BlockDropsEvent event) {
        BlockPos pos = event.getPos();
        if (!isGemLayerDeepslate(pos, event.getState())) return;
        ServerLevel level = event.getLevel();
        // Player-placed deepslate never rolls (closes the place-and-break farm); forget the mark either way.
        LevelChunk chunk = level.getChunkAt(pos);
        boolean placed = false;
        if (chunk.hasData(ModRegistries.PLACED_BLOCKS)) {
            placed = chunk.getData(ModRegistries.PLACED_BLOCKS).remove(pos);
            if (placed) chunk.setUnsaved(true);
        }
        if (!com.hooman.hypercrown.config.HypercrownConfig.GEMS_ENABLED.get()) return;
        if (placed && com.hooman.hypercrown.config.HypercrownConfig.DEEPSLATE_NATURAL_ONLY.get()) return;
        var random = level.getRandom();
        double rate = 0.0001 * com.hooman.hypercrown.config.HypercrownConfig.DEEPSLATE_GEM_CHANCE.get() * com.hooman.hypercrown.omen.Omens.gemFactor(level.getServer());
        if (rate <= 0) return;
        if (random.nextDouble() < rate) {
            int ordinaryCount = com.hooman.hypercrown.gem.CatastropheGem.values().length - 1;
            var gem = com.hooman.hypercrown.gem.CatastropheGem.values()[random.nextInt(ordinaryCount)];
            if (claimWorldDrop(level, gem)) addDrop(event, pos, gem.stack());
        }
        // Time Quartz has its own independent 1-in-200,000 roll, so it is rarer than any single ordinary gem.
        if (random.nextDouble() < rate * 0.05 && claimWorldDrop(level, com.hooman.hypercrown.gem.CatastropheGem.TIME_QUARTZ))
            addDrop(event, pos, com.hooman.hypercrown.gem.CatastropheGem.TIME_QUARTZ.stack());
    }

    /** Remembers deepslate placed by players in the gem layer, so breaking it again cannot drop gems. */
    @SubscribeEvent
    public static void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof net.minecraft.world.entity.player.Player)) return;
        BlockPos pos = event.getPos();
        if (!isGemLayerDeepslate(pos, event.getPlacedBlock())) return;
        LevelChunk chunk = level.getChunkAt(pos);
        chunk.getData(ModRegistries.PLACED_BLOCKS).add(pos);
        chunk.setUnsaved(true);
    }

    private static boolean isGemLayerDeepslate(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (pos.getY() < -60 || pos.getY() > -40) return false;
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("deepslate");
    }

    /** Applies deepslateWorldCapPerGem; returns false (no drop) once a gem type has reached the cap. */
    private static boolean claimWorldDrop(ServerLevel level, com.hooman.hypercrown.gem.CatastropheGem gem) {
        int cap = com.hooman.hypercrown.config.HypercrownConfig.DEEPSLATE_WORLD_CAP_PER_GEM.get();
        com.hooman.hypercrown.data.CrownWorldData world = com.hooman.hypercrown.data.CrownWorldData.get(level.getServer());
        if (cap > 0 && world.deepslateGemDrops(gem.id()) >= cap) return false;
        world.recordDeepslateGemDrop(gem.id());
        return true;
    }

    private static void addDrop(BlockDropsEvent event, BlockPos pos, ItemStack stack) {
        event.getDrops().add(new ItemEntity(event.getLevel(), pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, stack));
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            GemActivationHandler.tick(player);
            if (player.tickCount % 20 == 0) updateGemAdvancements(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            GemActivationHandler.cancel(player);
            WeaponProcRules.forget(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onGemPickup(ItemEntityPickupEvent.Post event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)
                || !(event.getOriginalStack().getItem() instanceof com.hooman.hypercrown.item.CatastropheGemItem)) return;
        updateGemAdvancements(player);
    }

    private static void updateGemAdvancements(ServerPlayer player) {
        CrownPlayerData data = player.getData(ModRegistries.PLAYER_DATA.get());
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof com.hooman.hypercrown.item.CatastropheGemItem gem)
                data.discoveredCatastropheGemMask |= 1 << gem.gem().ordinal();
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (stack.getItem() instanceof com.hooman.hypercrown.item.CatastropheGemItem gem)
                data.discoveredCatastropheGemMask |= 1 << gem.gem().ordinal();
        }
        int found = Integer.bitCount(data.discoveredCatastropheGemMask);
        if (found > 0) GemActivationHandler.award(player, "first_discovery", "found");
        if (found >= 5) GemActivationHandler.award(player, "collector", "collected");
        if (found >= com.hooman.hypercrown.gem.CatastropheGem.values().length)
            GemActivationHandler.award(player, "gem_master", "collected");
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerLevel level : event.getServer().getAllLevels()) GemEffects.tick(level);
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide()) GemEffects.onEntityJoin(event.getEntity());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        GemEffects.releaseAll();
    }
}
