package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.gem.ControlRules;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.item.CrownForgedWeaponItem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Forged-weapon procs. Each weapon is a skill rider for its gem: one target or a small cone, triggered only by
 * full-charge melee hits, built from stacks or marks rather than flat burst. See {@link WeaponProcRules}.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class CrownWeaponEvents {
    private CrownWeaponEvents() {}

    public enum ForgingStage {
        INITIATE,
        HEAT_TEMPER,
        INCARNATE_FORM,
        FINAL_BINDING
    }

    public static void triggerEvent(ForgingStage stage, String weaponName) {
        HypercrownMod.LOGGER.info("Forging {}: {}", stage, weaponName);
    }

    /** Damage bonuses that must apply to the hit itself (backstab, airborne targets). */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || event.getSource().getDirectEntity() != player
                || !(player.getMainHandItem().getItem() instanceof CrownForgedWeaponItem weapon)
                || player.getAttackStrengthScale(0.5f) < WeaponProcRules.FULL_CHARGE) return;
        LivingEntity target = event.getEntity();
        if (weapon.kind() == CrownWeaponKind.SHADOW_SCYTHE && behind(player, target))
            event.setAmount(event.getAmount() + 6.0f);
        if (weapon.kind() == CrownWeaponKind.GALE_DANCER && !target.onGround() && !target.isInWater())
            event.setAmount(event.getAmount() * 1.15f);
    }

    @SubscribeEvent
    public static void onForgedWeaponHit(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)
                || !(player.level() instanceof ServerLevel level)
                || !(player.getMainHandItem().getItem() instanceof CrownForgedWeaponItem weapon)
                || !WeaponProcRules.qualifies(event, player)) return;

        CrownWeaponKind kind = weapon.kind();
        LivingEntity target = event.getEntity();
        if (!GemTargeting.canAffect(player, target, false)) return;
        CrownPlayerData data = player.getData(ModRegistries.PLAYER_DATA.get());
        String cooldownKey = "crown_weapon_" + kind.id();
        long now = player.getServer().overworld().getGameTime();
        boolean ready = data.gemRemaining(cooldownKey, now) <= 0;
        UUID me = player.getUUID();
        DamageSource melee = level.damageSources().playerAttack(player);

        WeaponProcRules.run(() -> {
            switch (kind) {
                case CELESTIAL_EDGE -> {
                    // Hit 1 marks; a later full-charge hit on a marked target detonates the radiant shockwave.
                    if (ready && WeaponProcRules.hasStack(target, "celestial_mark", me, now)) {
                        if (!WeaponProcRules.spendProc(player, now)) return;
                        data.startGemCooldown(cooldownKey, now, kind.procCooldownTicks());
                        WeaponProcRules.clearStack(target, "celestial_mark");
                        target.removeEffect(MobEffects.GLOWING);
                        WeaponProcRules.hurtExtra(target, melee, 8.0f);
                        for (LivingEntity nearby : nearby(level, target, 4.0, player, target))
                            nearby.hurt(melee, WeaponProcRules.scaled(nearby, 8.0f));
                        proc(level, target, kind, 1.6f);
                        level.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.4f, 1.6f);
                    } else if (!WeaponProcRules.hasStack(target, "celestial_mark", me, now)) {
                        WeaponProcRules.addStack(target, "celestial_mark", me, now, 120);
                        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0));
                        proc(level, target, kind, 1.0f);
                    }
                }
                case APOCALYPSE_BLADE -> {
                    target.igniteForSeconds(6);
                    int stacks = WeaponProcRules.addStack(target, "scorch", me, now, 80);
                    proc(level, target, kind, 1.0f);
                    if (stacks >= 3 && ready && WeaponProcRules.spendProc(player, now)) {
                        data.startGemCooldown(cooldownKey, now, kind.procCooldownTicks());
                        WeaponProcRules.clearStack(target, "scorch");
                        WeaponProcRules.hurtExtra(target, melee, 10.0f);
                        for (LivingEntity nearby : nearby(level, target, 4.0, player, target)) {
                            nearby.hurt(melee, WeaponProcRules.scaled(nearby, 10.0f));
                            nearby.igniteForSeconds(4);
                        }
                        proc(level, target, kind, 1.6f);
                        level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.4f, 0.9f);
                    }
                }
                case VOID_REAPER -> {
                    if (!ready || !WeaponProcRules.spendProc(player, now)) return;
                    data.startGemCooldown(cooldownKey, now, kind.procCooldownTicks());
                    player.heal(Math.min(4.0f, event.getNewDamage() * 0.12f));
                    for (LivingEntity nearby : nearby(level, target, 6.0, player, target)) {
                        if (nearby.distanceToSqr(player) <= 4.0) continue;
                        Vec3 pull = target.position().subtract(nearby.position()).normalize();
                        nearby.push(pull.x * 0.6, 0.15, pull.z * 0.6);
                        nearby.hurtMarked = true;
                    }
                    proc(level, target, kind, 1.0f);
                }
                case THUNDER_FANG -> {
                    int stacks = WeaponProcRules.addStack(target, "static", me, now, 80);
                    proc(level, target, kind, 0.5f + 0.3f * stacks);
                    if (stacks >= 3 && ready && WeaponProcRules.spendProc(player, now)) {
                        data.startGemCooldown(cooldownKey, now, kind.procCooldownTicks());
                        WeaponProcRules.clearStack(target, "static");
                        Set<UUID> struck = new HashSet<>();
                        GemEffects.chainLightning(level, player, target, struck, melee, new GemTargeting.BossBudget(),
                                10.0, 4, 7.0, 1.0);
                        proc(level, target, kind, 1.0f);
                        level.playSound(null, target.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.3f, 1.45f);
                    }
                }
                case FROSTMAW -> {
                    if (!ready || !WeaponProcRules.spendProc(player, now)) return;
                    data.startGemCooldown(cooldownKey, now, kind.procCooldownTicks());
                    int stacks = WeaponProcRules.addStack(target, "rime", me, now, 120);
                    WeaponProcRules.hurtExtra(target, level.damageSources().freeze(), 3.0f);
                    if (stacks >= 3) {
                        WeaponProcRules.clearStack(target, "rime");
                        ControlRules.root(target, ControlRules.MAX_ROOT_TICKS);
                        proc(level, target, kind, 1.6f);
                        level.playSound(null, target.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.2f, 1.4f);
                    } else {
                        ControlRules.slow(target, stacks - 1, 60);
                        proc(level, target, kind, 1.0f);
                    }
                }
                case SOLAR_BRAND -> {
                    if (!ready || !WeaponProcRules.spendProc(player, now)) return;
                    data.startGemCooldown(cooldownKey, now, kind.procCooldownTicks());
                    boolean sunlit = level.isDay() && level.canSeeSky(BlockPos.containing(player.getEyePosition()));
                    float damage = sunlit ? 10.0f : 8.0f;
                    target.igniteForSeconds(5);
                    target.addEffect(new MobEffectInstance(ModRegistries.BRANDED, 100, 0, false, true));
                    for (LivingEntity nearby : nearby(level, target, 3.5, player, target))
                        nearby.hurt(melee, WeaponProcRules.scaled(nearby, damage));
                    proc(level, target, kind, 1.0f);
                }
                case SHADOW_SCYTHE -> {
                    if (!ready || !WeaponProcRules.spendProc(player, now)) return;
                    data.startGemCooldown(cooldownKey, now, kind.procCooldownTicks());
                    ControlRules.weaken(target, 120);
                    if (behind(player, target)) target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0));
                    if (target instanceof Enemy || target instanceof Player) player.heal(2.0f);
                    proc(level, target, kind, 1.0f);
                }
                case TECTONIC_BREAKER -> {
                    if (!ready || !WeaponProcRules.spendProc(player, now)) return;
                    data.startGemCooldown(cooldownKey, now, kind.procCooldownTicks());
                    Vec3 forward = new Vec3(player.getLookAngle().x, 0, player.getLookAngle().z).normalize();
                    Vec3 origin = player.position();
                    for (LivingEntity nearby : nearby(level, target, 6.0, player, target)) {
                        Vec3 offset = nearby.position().subtract(origin);
                        double along = offset.dot(forward);
                        double across = offset.subtract(forward.scale(along)).horizontalDistance();
                        if (along < 0 || along > 5.5 || across > 1.5 || !nearby.onGround()) continue;
                        float damage = nearby.isBlocking() ? 8.0f * 1.3f : 8.0f;
                        nearby.hurt(melee, WeaponProcRules.scaled(nearby, damage));
                        nearby.knockback(0.4, origin.x - nearby.getX(), origin.z - nearby.getZ());
                        nearby.hurtMarked = true;
                    }
                    GemVisuals.send(level, GemVisuals.Kind.PROC, kind.gem(), origin, forward.scale(5.5), 1.5f, 5.5f, 14,
                            level.getRandom().nextLong(), 0, null); // fault-line streak along the ground
                }
                case GALE_DANCER -> {
                    if (!ready || !player.isSprinting() || !WeaponProcRules.spendProc(player, now)) return;
                    data.startGemCooldown(cooldownKey, now, kind.procCooldownTicks());
                    target.knockback(0.3, player.getX() - target.getX(), player.getZ() - target.getZ());
                    Vec3 motion = target.getDeltaMovement();
                    target.setDeltaMovement(motion.x, Math.max(motion.y, 0.6 * (1 - knockbackResistance(target))), motion.z);
                    target.hurtMarked = true;
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0));
                    proc(level, target, kind, 1.0f);
                }
                case CHRONO_BLADE -> {
                    if (!ready || !WeaponProcRules.perTargetReady(target, "chrono", now, 120)
                            || !WeaponProcRules.spendProc(player, now)) return;
                    data.startGemCooldown(cooldownKey, now, kind.procCooldownTicks());
                    ControlRules.slow(target, 2, 60);
                    // Tempo control: the target loses its charged swing instead of being rooted.
                    if (target instanceof Player victim) victim.resetAttackStrengthTicker();
                    proc(level, target, kind, 1.0f);
                    level.playSound(null, target.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8f, 1.8f);
                }
            }
        });
    }

    private static double knockbackResistance(LivingEntity entity) {
        return Math.max(0, Math.min(1, entity.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE)));
    }

    /** True when the attacker stands outside the target's 180-degree field of view. */
    static boolean behind(LivingEntity attacker, LivingEntity target) {
        Vec3 facing = Vec3.directionFromRotation(0, target.getYHeadRot());
        Vec3 toAttacker = attacker.position().subtract(target.position());
        toAttacker = new Vec3(toAttacker.x, 0, toAttacker.z);
        return toAttacker.lengthSqr() > 1.0e-4 && facing.dot(toAttacker.normalize()) < 0;
    }

    private static List<LivingEntity> nearby(ServerLevel level, LivingEntity center, double radius,
                                             ServerPlayer player, LivingEntity excluded) {
        return level.getEntitiesOfClass(LivingEntity.class, center.getBoundingBox().inflate(radius), entity ->
                entity != excluded && entity.distanceToSqr(center) <= radius * radius
                        && GemTargeting.canAffect(player, entity, false));
    }

    /** A small shader flash in the weapon's gem colour at the target (rendered client-side). */
    private static void proc(ServerLevel level, LivingEntity target, CrownWeaponKind kind, float size) {
        GemVisuals.proc(level, kind.gem(), target.position().add(0, target.getBbHeight() * 0.5, 0), size);
    }
}
