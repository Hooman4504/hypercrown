package com.hooman.hypercrown.item.weapon;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.item.ForgedWeapon;
import com.hooman.hypercrown.weapon.StarStrike;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;

import java.util.List;

/**
 * An orbital fishing rod. Cast it, and reeling it back in calls a strike down wherever the bobber is, with Luck of the Sea
 * improving the odds of a bigger star. A bobber hooked into something follows it. The vanilla hook entity does the flying and the line, as it would for any rod.
 */
public final class StarcasterItem extends Item implements ForgedWeapon {
    private static final ResourceKey<LootTable> CATCH = ResourceKey.create(Registries.LOOT_TABLE, HypercrownMod.id("gameplay/starcaster_fishing"));
    private final CrownWeaponKind kind;

    public StarcasterItem(CrownWeaponKind kind) {
        super(CrownWeaponKind.properties().durability(DURABILITY));
        this.kind = kind;
    }

    @Override public CrownWeaponKind kind() { return kind; }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
        return ItemAbilities.DEFAULT_FISHING_ROD_ACTIONS.contains(ability);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.fishing != null) {
            if (player instanceof ServerPlayer user && level instanceof ServerLevel server) {
                FishingHook hook = player.fishing;
                // Vanilla's retrieve is what knows of a bite: it answers 1 for a catch, and the event below takes that catch away.
                if (hook.getHookedIn() == null && !hook.onGround() && hook.retrieve(stack) == 1) haul(server, user, hook, stack);
                else reel(server, user, hook, stack);
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            }
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.NEUTRAL, 1f, 0.6f);
        } else {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.NEUTRAL, 0.5f, 0.4f);
            if (level instanceof ServerLevel) {
                ServerLevel server = (ServerLevel) level;
                int lure = (int) (EnchantmentHelper.getFishingTimeReduction(server, stack, player) * 20);
                FishingHook hook = new FishingHook(player, level, EnchantmentHelper.getFishingLuckBonus(server, stack, player), lure);
                hook.setDeltaMovement(hook.getDeltaMovement().scale(WeaponTuning.CAST_SPEED));
                level.addFreshEntity(hook);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    /** The Starcaster's catch comes from its own table, so vanilla's roll is dropped. */
    public static void onFished(ItemFishedEvent event) {
        if (event.getHookEntity().getPlayerOwner() instanceof Player player
                && (player.getMainHandItem().getItem() instanceof StarcasterItem || player.getOffhandItem().getItem() instanceof StarcasterItem))
            event.setCanceled(true);
    }

    /** Reeled in on a bite, it is a fishing rod like any other, though what it reaches for is not all in the water. */
    private void haul(ServerLevel level, ServerPlayer user, FishingHook hook, ItemStack stack) {
        LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, hook.position()).withParameter(LootContextParams.TOOL, stack)
                .withParameter(LootContextParams.THIS_ENTITY, hook).withLuck(EnchantmentHelper.getFishingLuckBonus(level, stack, user) + user.getLuck()).create(LootContextParamSets.FISHING);
        List<ItemStack> caught = level.getServer().reloadableRegistries().getLootTable(CATCH).getRandomItems(params);
        CriteriaTriggers.FISHING_ROD_HOOKED.trigger(user, stack, hook, caught);
        for (ItemStack item : caught) {
            Vec3 to = user.position().subtract(hook.position());
            ItemEntity entity = new ItemEntity(level, hook.getX(), hook.getY(), hook.getZ(), item);
            entity.setDeltaMovement(to.x * 0.1, to.y * 0.1 + Math.sqrt(to.horizontalDistance()) * 0.08, to.z * 0.1);
            level.addFreshEntity(entity);
            level.addFreshEntity(new ExperienceOrb(level, user.getX(), user.getY() + 0.5, user.getZ() + 0.5, level.getRandom().nextInt(6) + 1));
            if (item.is(ItemTags.FISHES)) user.awardStat(Stats.FISH_CAUGHT, 1);
        }
        hook.discard();
    }

    private void reel(ServerLevel level, ServerPlayer user, FishingHook hook, ItemStack stack) {
        Entity hooked = hook.getHookedIn();
        int luck = EnchantmentHelper.getItemEnchantmentLevel(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LUCK_OF_THE_SEA), stack);
        StarStrike.call(level, user, hooked != null ? hooked.position() : hook.position(), hooked, luck);
        hook.discard();
        user.getCooldowns().addCooldown(this, WeaponTuning.pick(WeaponTuning.STAR_COOLDOWN, WeaponTuning.STAR_COOLDOWN_LIGHT));
    }

    @Override public int getEnchantmentValue() { return ENCHANTABILITY; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        appendWeaponTooltip(tooltip);
    }
}
