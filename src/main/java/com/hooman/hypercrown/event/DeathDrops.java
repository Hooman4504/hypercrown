package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/**
 * What a player drops when they die is harder to lose: it lands in one heap where they fell instead of flying in every
 * direction, nothing but the void or {@code /kill} destroys it (not fire, lava, cactus, lightning or explosions, and
 * blasts don't scatter it), and it lasts {@code lifetimeMinutes} (15) before it despawns instead of 5. Lava still holds
 * it up at the surface, as it does netherite. Runs after everything else that takes things out of the drops (the
 * crown, bound gems, grave mods that take the drops over), on whatever is left.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class DeathDrops {
    private DeathDrops() {}

    /** Marks an item entity as a player's death drop (kept with the entity when the world saves). */
    public static final String TAG = "hypercrown:death_drop";

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !HypercrownConfig.SPEC.isLoaded()) return;
        for (ItemEntity drop : event.getDrops()) protect(drop, player);
    }

    /** Makes one item entity a death drop: gathered at the player, tough and long-lived, as the config says. */
    public static void protect(ItemEntity drop, Player at) {
        drop.getPersistentData().putBoolean(TAG, true);
        if (HypercrownConfig.DEATH_DROPS_RESISTANT.get()) drop.setInvulnerable(true);
        if (HypercrownConfig.DEATH_DROPS_GATHER.get()) {
            RandomSource random = at.getRandom();
            drop.setPos(at.getX(), at.getY() + 0.4, at.getZ());
            drop.setDeltaMovement((random.nextDouble() - 0.5) * 0.06, 0.12, (random.nextDouble() - 0.5) * 0.06);
        }
        // An item that never despawns (the world crown, relics) keeps that; otherwise it lasts at least this long.
        if (drop.getAge() != -32768) drop.lifespan = Math.max(drop.lifespan, Math.min(Short.MAX_VALUE - 1, HypercrownConfig.DEATH_DROPS_MINUTES.get() * 1200));
    }

    public static boolean isDeathDrop(ItemEntity item) {
        return item.getPersistentData().getBoolean(TAG);
    }

    /** Blasts neither hurt nor throw death drops about. */
    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!HypercrownConfig.SPEC.isLoaded() || !HypercrownConfig.DEATH_DROPS_RESISTANT.get()) return;
        event.getAffectedEntities().removeIf(entity -> entity instanceof ItemEntity item && isDeathDrop(item));
    }
}
