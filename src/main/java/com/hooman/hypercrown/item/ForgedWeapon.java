package com.hooman.hypercrown.item;

import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.network.WeaponInputPayload;
import com.hooman.hypercrown.weapon.Diamondback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * A weapon from the Crown Forge. They share no base class, since a trident, a mace and a railgun inherit from different
 * things in vanilla, but all carry a gem's power and describe themselves the same way.
 */
public interface ForgedWeapon {
    int DURABILITY = 4096;
    int ENCHANTABILITY = 15;

    CrownWeaponKind kind();

    /** The attack button came down with this weapon in the main hand, whether or not it hit anything. */
    default void onSwing(ServerPlayer player, ItemStack stack) {}

    /** One short line; what the weapon does and how to use it are on its manual page (the manual key opens it). */
    default void appendWeaponTooltip(List<Component> tooltip) {
        tooltip.add(Component.translatable("tooltip.hypercrown.forged_weapon." + kind().id() + ".short").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /** A client's input; everything it asks for is checked again here. */
    static void handleInput(ServerPlayer player, WeaponInputPayload.Action action) {
        // In the shadows (Shadowstalk) nothing can be used, a weapon's own moves included.
        if (com.hooman.hypercrown.ability.Shadowstalk.phased(player)) {
            if (action == WeaponInputPayload.Action.RAIL_CHARGE || action == WeaponInputPayload.Action.RAIL_FIRE) Diamondback.cancel(player);
            return;
        }
        // A banned weapon has no powers: no swing, no railgun.
        if (action != WeaponInputPayload.Action.RAIL_CANCEL && com.hooman.hypercrown.ban.BanEnforcer.refuse(player, player.getMainHandItem())) {
            if (action == WeaponInputPayload.Action.RAIL_CHARGE || action == WeaponInputPayload.Action.RAIL_FIRE) Diamondback.cancel(player);
            return;
        }
        switch (action) {
            case SWING -> {
                ItemStack stack = player.getMainHandItem();
                if (stack.getItem() instanceof ForgedWeapon weapon) weapon.onSwing(player, stack);
            }
            case RAIL_CHARGE -> Diamondback.startCharge(player);
            case RAIL_FIRE -> Diamondback.fire(player);
            case RAIL_CANCEL -> Diamondback.cancel(player);
            case HELIO_FLARE -> com.hooman.hypercrown.weapon.HelioFlare.charge(player.serverLevel(), player);
            case HELIO_FLARE_RELEASE -> com.hooman.hypercrown.weapon.HelioFlare.release(player);
            case HELIO_FLARE_CANCEL -> com.hooman.hypercrown.weapon.HelioFlare.cancel(player);
        }
    }
}
