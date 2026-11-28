package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.ability.ShootingStar;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The mace (and the Tectonic Breaker, a mace) during Shooting Star: a mace smashes only while falling and never while
 * gliding, so a shooting star's dive counts as the fall instead ({@link ShootingStar#diveSmash}): whether it smashes,
 * how hard (no cap, as for a fall), its sound and how far it throws what is around. The smash stops the drop as it stops
 * a fall, and the dive starts over.
 */
@Mixin(MaceItem.class)
public abstract class MaceItemMixin {
    @ModifyReturnValue(method = "canSmashAttack", at = @At("RETURN"))
    private static boolean hypercrown$diveSmashes(boolean smashes, LivingEntity entity) {
        return smashes || ShootingStar.diveSmash(entity);
    }

    @WrapOperation(method = "getAttackDamageBonus", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;fallDistance:F", opcode = Opcodes.GETFIELD))
    private float hypercrown$diveDamage(LivingEntity wielder, Operation<Float> original) {
        return ShootingStar.maceFall(wielder, original.call(wielder));
    }

    @WrapOperation(method = "hurtEnemy", at = @At(value = "FIELD",
            target = "Lnet/minecraft/server/level/ServerPlayer;fallDistance:F", opcode = Opcodes.GETFIELD))
    private float hypercrown$diveSound(ServerPlayer wielder, Operation<Float> original) {
        return ShootingStar.maceFall(wielder, original.call(wielder));
    }

    @WrapOperation(method = "getKnockbackPower", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/player/Player;fallDistance:F", opcode = Opcodes.GETFIELD))
    private static float hypercrown$diveThrow(Player wielder, Operation<Float> original) {
        return ShootingStar.maceFall(wielder, original.call(wielder));
    }

    @Inject(method = "postHurtEnemy", at = @At("TAIL"))
    private void hypercrown$diveOver(ItemStack stack, LivingEntity target, LivingEntity attacker, CallbackInfo ci) {
        if (attacker instanceof ServerPlayer) ShootingStar.smashed(attacker);
    }
}
