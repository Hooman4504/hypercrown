package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.weapon.TimeCollapse;
import com.hooman.hypercrown.weapon.WeaponTrace;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A halberd made from a clock's hand, and the rarest gem's answer to being merely clever. Each full swing lands twice:
 * once now and again a moment later, and blows struck during Time Stop are kept and paid double when time resumes (see
 * {@link com.hooman.hypercrown.weapon.DeferredStrikes}). A charged cast collapses a sphere of time at the aimed point.
 */
public final class LastHourItem extends ChargedMeleeItem {
    public LastHourItem(CrownWeaponKind kind) {
        super(kind, 1.5, WeaponTuning.COLLAPSE_CHARGE);
    }

    @Override
    void unleash(ServerLevel level, ServerPlayer player) {
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        HitResult hit = WeaponTrace.look(player, eye, look, WeaponTuning.COLLAPSE_RANGE, 0.5);
        TimeCollapse.open(level, player, hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(WeaponTuning.COLLAPSE_RANGE)) : hit.getLocation());
    }

    @Override int cooldown() { return WeaponTuning.COLLAPSE_COOLDOWN; }
}
