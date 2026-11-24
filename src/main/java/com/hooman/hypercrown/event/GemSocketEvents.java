package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.ControlRules;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * On-hit abilities for catastrophe gems socketed in the main-hand weapon. (Gems set in the Hypercrown give it abilities
 * and passives instead; see {@code CrownGems}.) An enhanced gem has its
 * own, stronger power (see {@link EnhancedGemProcs}). Procs follow {@link WeaponProcRules}; control effects are capped
 * by {@link ControlRules}.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class GemSocketEvents {
    private GemSocketEvents() {}

    @SubscribeEvent
    public static void onWeaponHit(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)
                || !(event.getEntity().level() instanceof ServerLevel level)
                || !WeaponProcRules.qualifies(event, player)
                || !GemTargeting.canAffect(player, event.getEntity(), false)) return;

        for (ItemStack stack : socketedItems(player)) {
            CatastropheGem gem = CatastropheGem.byId(stack.get(ModRegistries.SOCKETED_CATASTROPHE_GEM.get()));
            if (gem == null || !procAllowed(player, stack)) continue;
            if (isEnhanced(stack)) WeaponProcRules.run(() -> EnhancedGemProcs.apply(player, level, event.getEntity(), gem, event.getNewDamage()));
            else WeaponProcRules.run(() -> applyProc(player, level, event.getEntity(), gem));
        }
    }

    private static boolean isEnhanced(ItemStack stack) {
        return Boolean.TRUE.equals(stack.get(ModRegistries.SOCKETED_GEM_ENHANCED.get())) && HypercrownConfig.GEM_ENHANCEMENTS_ENABLED.get();
    }

    /** True if {@code player}'s main-hand weapon holds this gem in its enhanced form, and it works for them. */
    public static boolean hasEnhancedSocket(ServerPlayer player, CatastropheGem gem) {
        for (ItemStack stack : socketedItems(player))
            if (isEnhanced(stack) && procAllowed(player, stack) && gem.id().equals(stack.get(ModRegistries.SOCKETED_CATASTROPHE_GEM.get()))) return true;
        return false;
    }

    /**
     * Whether a socket's gem works for this player: gems are enabled, and the gem was theirs (with owner binding on).
     * Sockets made before sockets recorded an owner work for whoever holds the tool, as they always did. A dormant gem
     * can't be socketed, and a socketed gem keeps the quality it had, so a socket is never dormant.
     */
    public static boolean procAllowed(net.minecraft.world.entity.player.Player player, ItemStack tool) {
        if (!HypercrownConfig.GEMS_ENABLED.get()) return false;
        if (com.hooman.hypercrown.ban.BanEnforcer.gem(player, CatastropheGem.byId(tool.get(ModRegistries.SOCKETED_CATASTROPHE_GEM.get()))) != null) return false;
        com.hooman.hypercrown.item.CrownOwner owner = tool.get(ModRegistries.SOCKETED_GEM_OWNER.get());
        return owner == null || !HypercrownConfig.GEM_OWNER_BINDING.get() || owner.id().equals(player.getUUID());
    }

    /** The main-hand weapon. Off-hand sockets do not fire (one swing, one weapon). */
    private static List<ItemStack> socketedItems(ServerPlayer player) {
        List<ItemStack> result = new ArrayList<>(1);
        addIfSocketed(result, player.getMainHandItem());
        return result;
    }

    private static void addIfSocketed(List<ItemStack> items, ItemStack stack) {
        if (stack.has(ModRegistries.SOCKETED_CATASTROPHE_GEM.get()) && !stack.is(ModRegistries.HYPERCROWN.get())) items.add(stack);
    }

    private static void applyProc(ServerPlayer player, ServerLevel level, LivingEntity target, CatastropheGem gem) {
        long now = player.getServer().overworld().getGameTime();
        CrownPlayerData data = player.getData(ModRegistries.PLAYER_DATA.get());
        String cooldownKey = "socketed_gem_" + gem.id();
        if (data.gemRemaining(cooldownKey, now) > 0) return;
        if (!WeaponProcRules.spendProc(player, now)) return;
        data.startGemCooldown(cooldownKey, now, cooldownTicks(gem));

        float damage = (float) Math.min(18, 4 * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get());
        switch (gem) {
            case CELESTIAL_SAPPHIRE -> {
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0));
                radialDamage(player, level, target, 4.5, damage * 1.2f);
                GemVisuals.proc(level, gem, target.position().add(0, target.getBbHeight() * 0.5, 0), 1.0f);
            }
            case APOCALYPTIC_RUBY -> {
                target.igniteForSeconds(8);
                radialDamage(player, level, target, 5.0, damage * 1.5f);
                for (LivingEntity nearby : nearby(level, target, 5.0, player, target)) nearby.igniteForSeconds(5);
                GemVisuals.proc(level, gem, target.position().add(0, target.getBbHeight() * 0.5, 0), 1.4f);
                level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                        SoundSource.PLAYERS, 1.1f, 1.25f);
            }
            case VOID_EMERALD -> {
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 0));
                if (target instanceof net.minecraft.world.entity.monster.Enemy || target instanceof net.minecraft.world.entity.player.Player)
                    player.heal(3.0f);
                for (LivingEntity nearby : nearby(level, target, 6.0, player, target)) {
                    Vec3 pull = target.position().subtract(nearby.position()).normalize();
                    nearby.push(pull.x * 0.75, pull.y * 0.35, pull.z * 0.75);
                    nearby.hurtMarked = true;
                }
                GemVisuals.proc(level, gem, target.position().add(0, target.getBbHeight() * 0.5, 0), 1.4f);
            }
            case THUNDER_DIAMOND -> chainLightning(player, level, target, damage);
            case FROST_TOPAZ -> {
                ControlRules.slow(target, 1, 120);
                WeaponProcRules.hurtExtra(target, level.damageSources().freeze(), damage * 0.8f);
                target.setTicksFrozen(Math.min(target.getTicksRequiredToFreeze(), target.getTicksFrozen() + 80));
                GemVisuals.proc(level, gem, target.position().add(0, target.getBbHeight() * 0.5, 0), 1.4f);
            }
            case SOLAR_OPAL -> {
                target.igniteForSeconds(8);
                radialDamage(player, level, target, 3.5, damage);
                GemVisuals.proc(level, gem, target.position().add(0, target.getBbHeight() * 0.5, 0), 1.4f);
            }
            case SHADOW_AMETHYST -> {
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
                ControlRules.weaken(target, 100);
                if (target instanceof net.minecraft.world.entity.monster.Enemy || target instanceof net.minecraft.world.entity.player.Player)
                    player.heal(2.0f);
                GemVisuals.proc(level, gem, target.position().add(0, target.getBbHeight() * 0.5, 0), 1.0f);
            }
            case TECTONIC_JADE -> {
                for (LivingEntity nearby : nearby(level, target, 6.0, player, null)) {
                    nearby.knockback(0.9, target.getX() - nearby.getX(), target.getZ() - nearby.getZ());
                    nearby.hurtMarked = true;
                    if (nearby != target) nearby.hurt(player.damageSources().playerAttack(player), damage);
                }
                GemVisuals.proc(level, gem, target.position().add(0, target.getBbHeight() * 0.5, 0), 1.4f);
            }
            case WIND_SAPPHIRE -> {
                target.knockback(0.6, player.getX() - target.getX(), player.getZ() - target.getZ());
                target.hurtMarked = true;
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0));
                GemVisuals.proc(level, gem, target.position().add(0, target.getBbHeight() * 0.5, 0), 1.0f);
            }
            case TIME_QUARTZ -> {
                ControlRules.slow(target, 1, 80);
                ControlRules.weaken(target, 60);
                GemVisuals.proc(level, gem, target.position().add(0, target.getBbHeight() * 0.5, 0), 1.0f);
            }
        }
    }

    private static void chainLightning(ServerPlayer player, ServerLevel level, LivingEntity first, float damage) {
        GemEffects.chainLightning(level, player, first, new HashSet<>(), player.damageSources().indirectMagic(player, player),
                new GemTargeting.BossBudget(), damage, 5, 7.0, 1.0);
        level.playSound(null, first.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER,
                SoundSource.PLAYERS, 1.0f, 1.45f);
    }

    private static void radialDamage(ServerPlayer player, ServerLevel level, LivingEntity center,
                                     double radius, float damage) {
        for (LivingEntity entity : nearby(level, center, radius, player, center))
            entity.hurt(player.damageSources().playerAttack(player), damage);
    }

    private static List<LivingEntity> nearby(ServerLevel level, LivingEntity center, double radius,
                                             ServerPlayer player, LivingEntity excluded) {
        return level.getEntitiesOfClass(LivingEntity.class, center.getBoundingBox().inflate(radius), entity ->
                entity != excluded && entity.distanceToSqr(center) <= radius * radius
                        && GemTargeting.canAffect(player, entity, false));
    }

    private static int cooldownTicks(CatastropheGem gem) {
        return switch (gem) {
            case CELESTIAL_SAPPHIRE, TIME_QUARTZ -> 120;
            case APOCALYPTIC_RUBY -> 140;
            case VOID_EMERALD, SOLAR_OPAL, SHADOW_AMETHYST, TECTONIC_JADE -> 100;
            case THUNDER_DIAMOND -> 40;
            case FROST_TOPAZ, WIND_SAPPHIRE -> 80;
        };
    }
}
