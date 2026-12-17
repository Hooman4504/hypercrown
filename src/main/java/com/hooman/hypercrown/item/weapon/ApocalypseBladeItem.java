package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.event.WeaponProcRules;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.weapon.Meltdown;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A greatsword. Full swings throw a crescent of flame, hits go up in a fireball, and a charged slam is a small nuclear blast. */
public final class ApocalypseBladeItem extends ChargedMeleeItem {
    private static final Map<UUID, Long> NEXT_ARC = new HashMap<>();

    public ApocalypseBladeItem(CrownWeaponKind kind) {
        super(kind, 1.5, WeaponTuning.MELTDOWN_CHARGE);
    }

    @Override void unleash(ServerLevel level, ServerPlayer player) { Meltdown.slam(level, player); }
    @Override int cooldown() { return WeaponTuning.MELTDOWN_COOLDOWN; }

    @Override
    public void onSwing(ServerPlayer player, ItemStack stack) {
        long now = player.level().getGameTime();
        if (now < NEXT_ARC.getOrDefault(player.getUUID(), 0L)) return;
        NEXT_ARC.put(player.getUUID(), now + (long) player.getCurrentItemAttackStrengthDelay() - 2);
        Meltdown.blazingArc(player.serverLevel(), player);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker instanceof ServerPlayer player && WeaponTuning.fullPower() && player.getAttackStrengthScale(0.5f) >= WeaponProcRules.FULL_CHARGE)
            Meltdown.hitBlast(player.serverLevel(), player, target);
        return super.hurtEnemy(stack, target, attacker);
    }

    /** A blade this size breaks a shield on a full-charge hit, like an axe. */
    @Override
    public boolean canDisableShield(ItemStack stack, ItemStack shield, LivingEntity entity, LivingEntity attacker) {
        return attacker instanceof Player player && player.getAttackStrengthScale(0.5f) >= WeaponProcRules.FULL_CHARGE;
    }
}
