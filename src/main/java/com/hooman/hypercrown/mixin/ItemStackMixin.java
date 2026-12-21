package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.forge.NetheriteLimit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Consumer;

/**
 * An item worn out: if it was the world's netherite piece (uniqueNetheriteArmor), another can be made. And a neon name
 * ({@link com.hooman.hypercrown.name.NameStyle}) is coloured wherever the name is shown, still where it can't move.
 */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Inject(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V"))
    private void hypercrown$wornOut(int amount, ServerLevel level, LivingEntity entity, Consumer<Item> onBreak, CallbackInfo ci) {
        NetheriteLimit.lost(level, (ItemStack) (Object) this);
    }

    @Inject(method = "getHoverName", at = @At("RETURN"), cancellable = true)
    private void hypercrown$neonName(CallbackInfoReturnable<net.minecraft.network.chat.Component> cir) {
        com.hooman.hypercrown.name.NameStyle style = ((ItemStack) (Object) this).get(com.hooman.hypercrown.registry.ModRegistries.NAME_STYLE.get());
        if (style != null) cir.setReturnValue(style.colour(cir.getReturnValue()));
    }
}
