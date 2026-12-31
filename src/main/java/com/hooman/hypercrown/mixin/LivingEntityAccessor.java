package com.hooman.hypercrown.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How hard a creature was last hurt: with its hurt cooldown, what decides whether the next blow counts. */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
    @Accessor("lastHurt")
    float hypercrown$lastHurt();

    @Accessor("lastHurt")
    void hypercrown$setLastHurt(float amount);

    /** Ticks since its last swing: a player's attack charge. */
    @Accessor("attackStrengthTicker")
    void hypercrown$setAttackStrengthTicker(int ticks);
}
