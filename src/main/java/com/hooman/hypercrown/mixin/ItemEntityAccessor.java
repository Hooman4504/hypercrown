package com.hooman.hypercrown.mixin;

import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.UUID;

/** Who threw a dropped item (vanilla only resolves it to an entity in the level, which misses players elsewhere). */
@Mixin(ItemEntity.class)
public interface ItemEntityAccessor {
    @Accessor("thrower")
    UUID hypercrown$thrower();
}
