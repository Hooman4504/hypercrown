package com.hooman.hypercrown.client.fx;

import com.hooman.hypercrown.client.gun.GunView;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** Whether someone's Helioscope flare is charging or burning, as this client knows it: from its visuals, or your own input. */
public final class FlareState {
    private FlareState() {}

    public static boolean flaring(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        if (entity == mc.player && GunView.helioFlaring()) return true;
        long now = mc.level.getGameTime();
        for (FxEffect e : GemFxClient.effects()) {
            if (e.kind != GemVisuals.Kind.WEAPON || e.gem != CatastropheGem.SOLAR_OPAL) continue;
            int mode = Math.round(e.radius2);
            if (mode != WeaponTuning.MODE_FLARE_STAR && mode != WeaponTuning.MODE_FLARE_RAY) continue;
            if (Math.round(e.extra(0, -1)) == entity.getId() && e.age(now, 0) <= e.duration) return true;
        }
        return false;
    }
}
