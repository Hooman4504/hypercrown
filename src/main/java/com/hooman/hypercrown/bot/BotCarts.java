package com.hooman.hypercrown.bot;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The rails and TNT carts sparring bots put down. A bot's cart blows up as any does and hurts as much, but breaks no
 * blocks unless {@code sparringBots.terrainDamage} is on; its rail is taken up 10 seconds after it was laid (if it is
 * still there), and a cart nobody set off is taken away after 20.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class BotCarts {
    private BotCarts() {}

    private record Placed(ServerLevel level, BlockPos pos, long until) {}
    private record Cart(UUID bot, ServerLevel level, UUID cart, long until) {}

    private static final List<Placed> RAILS = new ArrayList<>();
    private static final Map<UUID, Cart> CARTS = new HashMap<>();

    static void placedRail(SparringBot bot, BlockPos pos) {
        RAILS.add(new Placed(bot.serverLevel(), pos.immutable(), bot.serverLevel().getGameTime() + 200));
    }

    static void placedCart(SparringBot bot, MinecartTNT cart) {
        CARTS.put(cart.getUUID(), new Cart(bot.getUUID(), bot.serverLevel(), cart.getUUID(), bot.serverLevel().getGameTime() + 400));
    }

    /** The bot whose cart this is, or null. */
    public static @Nullable UUID owner(@Nullable Entity entity) {
        if (!(entity instanceof MinecartTNT)) return null;
        Cart cart = CARTS.get(entity.getUUID());
        return cart == null ? null : cart.bot();
    }

    @SubscribeEvent
    public static void onDetonate(ExplosionEvent.Detonate event) {
        if (!event.getLevel().isClientSide && owner(event.getExplosion().getDirectSourceEntity()) != null && !HypercrownConfig.BOT_TERRAIN_DAMAGE.get())
            event.getAffectedBlocks().clear();
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        for (Iterator<Placed> it = RAILS.iterator(); it.hasNext(); ) {
            Placed rail = it.next();
            if (rail.level().getGameTime() < rail.until()) continue;
            it.remove();
            if (rail.level().isLoaded(rail.pos()) && rail.level().getBlockState(rail.pos()).getBlock() instanceof BaseRailBlock)
                rail.level().setBlockAndUpdate(rail.pos(), Blocks.AIR.defaultBlockState());
        }
        for (Iterator<Cart> it = CARTS.values().iterator(); it.hasNext(); ) {
            Cart cart = it.next();
            Entity entity = cart.level().getEntity(cart.cart());
            if (entity == null || entity.isRemoved()) {
                it.remove();
                continue;
            }
            if (cart.level().getGameTime() >= cart.until()) {
                entity.discard();
                it.remove();
            }
        }
    }
}
