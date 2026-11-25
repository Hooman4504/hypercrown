package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.ability.Shadowstalk;
import com.hooman.hypercrown.ability.ShootingStar;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every tick a player's {@code noPhysics} is set back to whether they are a spectator. A player in the shadows
 * (Shadowstalk) keeps it, on the server and on their own client alike, so they pass through blocks as a spectator does;
 * which blocks still stop them is up to {@link Shadowstalk}. And a shooting star ({@link ShootingStar}) may start gliding
 * without an elytra.
 */
@Mixin(Player.class)
public abstract class PlayerMixin {
    @Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;noPhysics:Z",
            opcode = Opcodes.PUTFIELD, ordinal = 0, shift = At.Shift.AFTER))
    private void hypercrown$shadowstalkPhysics(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (Shadowstalk.phased(self)) {
            self.noPhysics = true;
            self.setOnGround(false);
        }
    }

    @WrapOperation(method = "tryToStartFallFlying", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;canElytraFly(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean hypercrown$starTakesOff(ItemStack stack, LivingEntity entity, Operation<Boolean> original) {
        return ShootingStar.active(entity) || original.call(stack, entity);
    }
}
