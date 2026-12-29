package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Two anvil repairs for a catastrophe gem, both keeping who owns it:
 * <ul>
 * <li><b>Quality</b>: the gem on the left, {@code hypercrown:gem_repair_materials} on the right. One tier per item,
 * {@code repairLevelsPerTier} levels each (see {@link GemQuality}).</li>
 * <li><b>Charges</b>: two gems of the same kind. The right one is used up and the left one regains charges (a spent
 * Time Quartz is made whole). Charges and quality are separate: this never changes the left gem's quality.</li>
 * </ul>
 * Neither works on a gem bound to someone other than the player at the anvil.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class GemAnvilEvents {
    private GemAnvilEvents() {}

    /** The result of an anvil repair, or null if these two items aren't one. */
    public record Result(ItemStack output, int levels, int materials) {}

    /** A gem given up to recharge another is used up: no copy of it is genuine any more. */
    @SubscribeEvent
    public static void onTaken(net.neoforged.neoforge.event.entity.player.AnvilRepairEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player && event.getLeft().getItem() instanceof CatastropheGemItem
                && event.getRight().getItem() instanceof CatastropheGemItem)
            com.hooman.hypercrown.gem.GemDuplicates.spend(player.getServer(), event.getRight());
    }

    @SubscribeEvent
    public static void repairGem(AnvilUpdateEvent event) {
        Result result = result(event.getLeft(), event.getRight(), event.getPlayer());
        if (result == null) return;
        event.setOutput(result.output());
        event.setCost(result.levels());
        event.setMaterialCost(result.materials());
    }

    public static @Nullable Result result(ItemStack left, ItemStack right, @Nullable Player player) {
        if (!(left.getItem() instanceof CatastropheGemItem leftGem)) return null;
        if (player != null && (GemActivationHandler.boundToOther(player, left) || GemActivationHandler.boundToOther(player, right))) return null;
        // Only genuine gems (never a copy, see GemDuplicates), and never one gem twice.
        if (player instanceof net.minecraft.server.level.ServerPlayer owner && owner.getServer() != null) {
            var server = owner.getServer();
            if (!com.hooman.hypercrown.gem.GemDuplicates.verified(server, left) || !com.hooman.hypercrown.gem.GemDuplicates.verified(server, right)
                    || com.hooman.hypercrown.gem.GemDuplicates.sameGem(left, right)) return null;
        }
        // Another player's soul shard mends one tier, for fewer levels than diamond.
        if (GemQuality.broken(left)) return null;
        if (com.hooman.hypercrown.soul.SoulShards.mends(right, player) && GemQuality.of(left) != GemQuality.PRISTINE) {
            int tiers = Math.min(right.getCount(), GemQuality.PRISTINE.tier() - GemQuality.of(left).tier());
            ItemStack output = left.copy();
            GemQuality.set(output, GemQuality.byTier(GemQuality.of(left).tier() + tiers));
            return new Result(output, Math.max(1, tiers * com.hooman.hypercrown.config.HypercrownConfig.SOUL_REPAIR_LEVELS.get()), tiers);
        }
        GemQuality.Repair repair = GemQuality.repair(left, right);
        if (repair != null) return new Result(repair.output(), repair.levels(), repair.materials());
        if (!(right.getItem() instanceof CatastropheGemItem rightGem) || leftGem.gem() != rightGem.gem()
                || leftGem.isEnhanced() != rightGem.isEnhanced()) return null;
        ItemStack output = left.copy();
        if (leftGem.gem().consumed()) {
            // Only a spent Time Quartz can be made whole, by giving up another.
            if (!Boolean.TRUE.equals(left.get(ModRegistries.GEM_SPENT.get()))) return null;
            output.remove(ModRegistries.GEM_SPENT.get());
            return new Result(output, 5, 1);
        }
        int maxDamage = output.getMaxDamage();
        int remaining = Math.min(maxDamage,
                (maxDamage - left.getDamageValue()) + (maxDamage - right.getDamageValue()) + maxDamage / 8);
        output.setDamageValue(maxDamage - remaining);
        return new Result(output, 5, 1);
    }
}
