package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * One damage type for each forged weapon, so that dying to one says so. They are data (data/hypercrown/damage_type), and take
 * the tags of what they replaced, so armor, knockback and immunities work as they did.
 */
public final class WeaponDamage {
    public static final ResourceKey<DamageType> STARCASTER = key("starcaster"), APOCALYPSE_BLADE = key("apocalypse_blade"),
            VOID_REAPER = key("void_reaper"), DIAMONDBACK = key("diamondback"), FROSTMAW = key("frostmaw"),
            FROSTMAW_THROW = key("frostmaw_throw"), HELIOSCOPE = key("helioscope"), EVENT_HORIZON = key("event_horizon"),
            TECTONIC_BREAKER = key("tectonic_breaker"), GALE_DANCER = key("gale_dancer"), LAST_HOUR = key("last_hour");
    public static final List<ResourceKey<DamageType>> ALL = List.of(STARCASTER, APOCALYPSE_BLADE, VOID_REAPER, DIAMONDBACK, FROSTMAW,
            FROSTMAW_THROW, HELIOSCOPE, EVENT_HORIZON, TECTONIC_BREAKER, GALE_DANCER, LAST_HOUR);

    private WeaponDamage() {}

    private static ResourceKey<DamageType> key(String id) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, HypercrownMod.id(id));
    }

    /** Damage dealt by {@code user} with the weapon; with nobody to name, plain magic. */
    public static DamageSource source(ServerLevel level, @Nullable Entity user, ResourceKey<DamageType> type) {
        return user == null ? level.damageSources().magic() : of(level, type, user, user);
    }

    public static DamageSource of(net.minecraft.world.level.Level level, ResourceKey<DamageType> type, Entity direct, Entity causing) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), direct, causing);
    }
}
