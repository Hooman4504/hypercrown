package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Fallen stars (artifacts an omen dropped in the world, see {@code omen.Omens}): a beam of light over each, a slow ring on
 * the ground and a soft star where it hangs, so one can be spotted from as far as the item itself can be seen.
 */
final class RelicFxPainters {
    private RelicFxPainters() {}

    private static final float[] VIOLET = Fx.rgb(0.78, 0.55, 1.0), GOLD = Fx.rgb(1.0, 0.82, 0.35);

    static void fallenStars(FxDraw d, ClientLevel level, Camera camera, float partial) {
        Vec3 eye = camera.getPosition();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof ItemEntity item) || !item.getItem().has(ModRegistries.STARFALL_CACHE.get())) continue;
            Vec3 at = item.getPosition(partial).add(0, 0.25, 0);
            double distance = at.distanceTo(eye);
            if (distance > 160) continue;
            // Close up the beam gives way, so the star itself can be seen and taken.
            float near = Fx.clamp01((distance - 2) / 10);
            float pulse = 0.75f + 0.25f * (float) Math.sin(d.time * 0.12 + item.getId());
            d.beam(FxLayer.BAND, at, at.add(0, 90, 0), 1.6, VIOLET, 0.55f * pulse * near, d.time * 0.05f, d.time * 0.05f + 12);
            d.beam(FxLayer.ARC, at.add(0, 0.6, 0), at.add(0, 90, 0), 0.35, Fx.WHITE, 0.6f * near, d.time * 0.3f, d.time * 0.3f + 30);
            d.billboard(FxLayer.DISC, at, 0.9 + 0.2 * pulse, GOLD, 0.7f * d.flash, d.time * 0.02f);
            Vec3 ground = at.subtract(0, 1.1, 0);
            double r = 1.4 + 0.6 * ((d.time * 0.02 + item.getId() * 0.13) % 1.0);
            d.ring(FxLayer.BAND, ground, r - 0.15, r, 0.05, VIOLET, 0.6f * (float) (1 - (r - 1.4) / 0.6), d.time * 0.03f, 40);
            d.ring(FxLayer.BAND, ground, 0.9, 1.0, 0.04, GOLD, 0.5f, -d.time * 0.04f, 40);
        }
    }
}
