package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.pocket.PocketDimension;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/**
 * The pocket dimension's walls: whatever an entity moving there collides with gains the walls of the pocket it is in,
 * as it gains the world border's near the border. On both sides, so a player's own client stops at a wall too.
 */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @ModifyReturnValue(method = "collectColliders", at = @At("RETURN"))
    private static List<VoxelShape> hypercrown$pocketWalls(List<VoxelShape> colliders, @Local(argsOnly = true) Entity entity,
                                                           @Local(argsOnly = true) Level level, @Local(argsOnly = true) AABB reach) {
        return PocketDimension.withWalls(entity, level, reach, colliders);
    }
}
