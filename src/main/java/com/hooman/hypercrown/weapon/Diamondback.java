package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.gem.Railgun;
import com.hooman.hypercrown.item.weapon.DiamondbackItem;
import com.hooman.hypercrown.network.WeaponStatePayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Diamondback's server side. The attack button starts and releases a charge; the server times it, so the stage a
 * shot fires at never depends on what the client claims. The stage is capped by the diamonds carried.
 */
public final class Diamondback {
    private static final Map<UUID, Charge> CHARGING = new HashMap<>();

    private Diamondback() {}

    private static final class Charge {
        private final long start;
        private int stage;

        private Charge(long start) { this.start = start; }
    }

    /** Diamonds available as ammo: everything in the inventory, or as many as could be wanted in creative. */
    public static int ammo(Player player) {
        if (player.hasInfiniteMaterials()) return Integer.MAX_VALUE;
        int count = 0;
        for (ItemStack stack : player.getInventory().items) if (stack.is(Items.DIAMOND)) count += stack.getCount();
        for (ItemStack stack : player.getInventory().offhand) if (stack.is(Items.DIAMOND)) count += stack.getCount();
        return count;
    }

    /** The highest stage reached after {@code ticks} of charging that {@code ammo} diamonds can pay for; -1 if none. */
    public static int stage(int ticks, int ammo) {
        int best = -1;
        for (int i = 0; i < WeaponTuning.railStages(); i++) {
            WeaponTuning.RailStage stage = WeaponTuning.RAIL_STAGES[i];
            if (ticks >= stage.chargeTicks() && ammo >= stage.diamonds()) best = i;
        }
        return best;
    }

    public static void startCharge(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof DiamondbackItem) || player.getCooldowns().isOnCooldown(stack.getItem())) return;
        if (ammo(player) < WeaponTuning.RAIL_STAGES[0].diamonds()) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.8f, 1.6f);
            return;
        }
        CHARGING.put(player.getUUID(), new Charge(player.level().getGameTime()));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new WeaponStatePayload(player.getId(), true));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.5f, 1.9f);
    }

    public static void fire(ServerPlayer player) {
        Charge charge = CHARGING.remove(player.getUUID());
        if (charge == null) return;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new WeaponStatePayload(player.getId(), false));
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof DiamondbackItem)) return;
        int stage = stage((int) (player.level().getGameTime() - charge.start), ammo(player));
        if (stage < 0) return;
        WeaponTuning.RailStage shot = WeaponTuning.RAIL_STAGES[stage];
        consume(player, shot.diamonds());
        player.getCooldowns().addCooldown(stack.getItem(), shot.cooldown());
        stack.hurtAndBreak(stage + 1, player, EquipmentSlot.MAINHAND);
        int flags = stage == WeaponTuning.RAIL_STAGES.length - 1 ? GemVisuals.FLAG_IMPACT : 0;
        Railgun.fire((ServerLevel) player.level(), player, player.getEyePosition(), player.getLookAngle(),
                HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get(), flags, shot.shot());
        GunHandling.shot(player, GunHandling.DIAMONDBACK, stage, shot.cooldown());
        if (stage == WeaponTuning.RAIL_STAGES.length - 1) WeaponAchievements.feat(player, com.hooman.hypercrown.forge.CrownWeaponKind.DIAMONDBACK);
    }

    public static void cancel(ServerPlayer player) {
        if (CHARGING.remove(player.getUUID()) != null)
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new WeaponStatePayload(player.getId(), false));
    }

    /** Switching away drops the charge; reaching a new stage rings out so the shooter hears it without looking. */
    public static void tick(ServerPlayer player) {
        Charge charge = CHARGING.get(player.getUUID());
        if (charge == null) return;
        if (!(player.getMainHandItem().getItem() instanceof DiamondbackItem)) {
            cancel(player);
            return;
        }
        int stage = stage((int) (player.level().getGameTime() - charge.start), ammo(player));
        if (stage > charge.stage) {
            charge.stage = stage;
            player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1f, 1.1f + 0.3f * stage);
        }
    }

    public static void forget(UUID player) { CHARGING.remove(player); }

    private static void consume(Player player, int diamonds) {
        if (player.hasInfiniteMaterials()) return;
        int left = diamonds;
        for (ItemStack stack : player.getInventory().items) left = take(stack, left);
        for (ItemStack stack : player.getInventory().offhand) left = take(stack, left);
    }

    private static int take(ItemStack stack, int left) {
        if (left <= 0 || !stack.is(Items.DIAMOND)) return left;
        int taken = Math.min(left, stack.getCount());
        stack.shrink(taken);
        return left - taken;
    }
}
