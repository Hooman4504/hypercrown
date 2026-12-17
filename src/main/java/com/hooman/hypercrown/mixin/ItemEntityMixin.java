package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.item.CatastropheGemItem;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A gem held at the Forging Altar's heart (a catastrophe gem with no gravity, standing still) spins faster and faster;
 * moving, it turns at the usual speed. Only the client's drawing asks for the spin.
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    @Unique private float hypercrown$angle = Float.NaN, hypercrown$speed, hypercrown$last;

    @Inject(method = "getSpin", at = @At("HEAD"), cancellable = true)
    private void hypercrown$altarSpin(float partialTick, CallbackInfoReturnable<Float> cir) {
        ItemEntity self = (ItemEntity) (Object) this;
        if (!self.level().isClientSide() || !self.isNoGravity() || !(self.getItem().getItem() instanceof CatastropheGemItem)) {
            hypercrown$angle = Float.NaN;
            return;
        }
        float now = self.getAge() + partialTick;
        if (Float.isNaN(hypercrown$angle)) {
            hypercrown$angle = now / 20f + self.bobOffs;
            hypercrown$speed = 0.05f;
            hypercrown$last = now;
        }
        float dt = now - hypercrown$last;
        hypercrown$last = now;
        if (dt < 0 || dt > 10) dt = 0;
        boolean still = self.getDeltaMovement().lengthSqr() < 1.0e-4;
        hypercrown$speed = still ? Math.min(1.1f, hypercrown$speed + 0.013f * dt) : 0.05f;
        hypercrown$angle += hypercrown$speed * dt;
        cir.setReturnValue(hypercrown$angle);
    }
}
