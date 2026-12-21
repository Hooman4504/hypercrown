package com.hooman.wintersmp.combat;

import com.hooman.wintersmp.WinterConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A cooldown on the spear's Lunge. Spears and Lunge come from Vanilla Backport, which is left as it is: its lunge runs
 * on the server after a spear's jab ({@code EnchantmentUtils.doPostPiercingAttackEffects}), and {@code mixin/LungeMixin}
 * asks here first. A lunge starts the cooldown; while it runs, a jab is only a jab (no dash, no hunger, no wear).
 */
public final class Lunge {
    private Lunge() {}

    public static final ResourceKey<Enchantment> LUNGE = ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.withDefaultNamespace("lunge"));
    private static final Map<UUID, Long> READY_AT = new HashMap<>();

    public static int ticksLeft(ServerPlayer player) {
        Long at = READY_AT.get(player.getUUID());
        return at == null ? 0 : (int) Math.max(0, at - Combat.now(player));
    }

    /** The weapon's Lunge level (0: none, or Vanilla Backport isn't there). */
    public static int level(LivingEntity entity, ItemStack weapon) {
        Optional<Holder.Reference<Enchantment>> lunge = entity.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(LUNGE);
        return lunge.map(weapon::getEnchantmentLevel).orElse(0);
    }

    /** Whether Vanilla Backport would lunge now: not riding, not gliding, and fed enough (or in creative). */
    static boolean wouldLunge(ServerPlayer player) {
        return !player.isPassenger() && !player.isFallFlying() && (player.isCreative() || player.getFoodData().getFoodLevel() >= 7);
    }

    /**
     * Called before a jab's after-effects. Returns true to stop them: a lunge while the cooldown runs. Otherwise, if this
     * jab lunges, the cooldown starts.
     */
    public static boolean blockAfterJab(LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) return false;
        int seconds = WinterConfig.LUNGE_COOLDOWN_SECONDS.get();
        if (seconds <= 0 || level(player, player.getWeaponItem()) <= 0 || !wouldLunge(player)) return false;
        int left = ticksLeft(player);
        if (left > 0) {
            player.displayClientMessage(Component.translatable("message.wintersmp.lunge_cooldown", (left + 19) / 20)
                    .withStyle(ChatFormatting.GRAY), true);
            return true;
        }
        READY_AT.put(player.getUUID(), Combat.now(player) + seconds * 20L);
        Combat.sync(player);
        return false;
    }

    public static void reset(ServerPlayer player) {
        READY_AT.remove(player.getUUID());
    }
}
