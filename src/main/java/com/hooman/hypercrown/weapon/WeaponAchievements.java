package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;

/** Advancements for the forged weapons: forging one, a feat with each, and a feat with all ten. */
public final class WeaponAchievements {
    private WeaponAchievements() {}

    public static void forged(ServerPlayer player, CrownWeaponKind kind) {
        award(player, "forge_weapon", "forged");
    }

    /** The weapon's signature moment. */
    public static void feat(ServerPlayer player, CrownWeaponKind kind) {
        award(player, "weapon_" + kind.id(), "used");
        award(player, "armory", kind.id());
    }

    public static void award(ServerPlayer player, String path, String criterion) {
        AdvancementHolder advancement = player.server.getAdvancements().get(HypercrownMod.id(path));
        if (advancement != null) player.getAdvancements().award(advancement, criterion);
    }
}
