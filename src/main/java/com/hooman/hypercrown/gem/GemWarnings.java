package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.config.HypercrownConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Server-sent telegraphs: an action-bar warning and sound for players inside a channeling gem's area, a shader ring
 * at the effect's edge (see {@link GemVisuals}), and (for the Apocalyptic Ruby) a dimension-wide notice with only a coarse eight-way direction.
 */
public final class GemWarnings {
    private static final String[] DIRECTIONS = {"south", "southwest", "west", "northwest", "north", "northeast", "east", "southeast"};

    private GemWarnings() {}

    public static void channelStarted(ServerLevel level, ServerPlayer user, CatastropheGem gem, Vec3 center,
                                      double radius, int ticks) {
        if (!HypercrownConfig.GEM_WARNINGS.get()) return;
        double reach = radius + HypercrownConfig.WARNING_RANGE_BONUS.get();
        int seconds = Math.max(1, (ticks + 19) / 20);
        Component name = Component.translatable("item.hypercrown." + gem.id());
        for (ServerPlayer player : level.players()) {
            if (player == user) continue;
            double distanceSq = player.position().distanceToSqr(center);
            if (distanceSq <= reach * reach) {
                player.displayClientMessage(Component.translatable("message.hypercrown.gem.warning", name, seconds), true);
                player.playNotifySound(SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 1.0f, 0.6f);
            } else if (gem == CatastropheGem.APOCALYPTIC_RUBY) {
                player.displayClientMessage(Component.translatable("message.hypercrown.gem.warning_far", name,
                        Component.translatable("message.hypercrown.direction." + direction(player.position(), center))), true);
            }
        }
        GemVisuals.ring(level, gem, center, (float) radius, ticks);
    }

    /** Eight-way compass direction from {@code from} toward {@code to}; never coordinates. */
    static String direction(Vec3 from, Vec3 to) {
        double angle = Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z)); // 0 = south, matches Minecraft yaw
        int index = (int) Math.floorMod(Math.round(angle / 45.0), 8);
        return DIRECTIONS[index];
    }
}
