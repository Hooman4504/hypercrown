package com.hooman.hypercrown.mixin;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The pocket dimension under a shader pack (Iris). A pack draws its own sky, picking its program by dimension: a pack
 * doesn't know the pocket, so it falls back to its overworld one, which draws a night sky with stars (the pocket's clock
 * is fixed at midnight), not the black void the pocket is. Iris is told the pocket is the End, so packs draw it with
 * their End program: a dark void sky, as near as a pack comes to it. Only when Iris is installed ({@code @Pseudo}); its
 * types are reached by name, so Hypercrown neither needs Iris to build nor to run.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.Iris", remap = false)
public abstract class IrisDimensionMixin {
    private static final ResourceLocation HYPERCROWN$POCKET = HypercrownMod.id("pocket");
    private static Object hypercrown$end;
    private static boolean hypercrown$looked;

    @Inject(method = "getCurrentDimension", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void hypercrown$pocketIsTheEnd(CallbackInfoReturnable<Object> cir) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(HYPERCROWN$POCKET)) return;
        if (!hypercrown$looked) {
            hypercrown$looked = true;
            try {
                hypercrown$end = Class.forName("net.irisshaders.iris.shaderpack.DimensionId").getField("END").get(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                HypercrownMod.LOGGER.warn("Iris's End dimension id wasn't found; shader packs will draw the pocket as the overworld", e);
            }
        }
        if (hypercrown$end != null) cir.setReturnValue(hypercrown$end);
    }
}
