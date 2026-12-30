package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.ControlRules;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.mixin.LivingEntityAccessor;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.GunHandling;
import com.hooman.hypercrown.weapon.WeaponTasks;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Speedblitz, the Thunder Diamond's third move: for {@link CrownTuning#BLITZ_TICKS}, every hit on the same target without
 * being hit back by them brings out afterimages of the wearer that strike it, one after another, once each: one more for
 * every hit in a row. The {@link CrownTuning#BLITZ_HITS}th hit is the speedblitz itself: the wearer vanishes, six
 * afterimages stand about the target and zap across it over and over, and a last blow launches it into the air as the
 * wearer comes out behind it.
 *
 * <p>The count is lost, and the move ends there, if the target hits back, if the wearer hits someone else, or after
 * {@link CrownTuning#BLITZ_LAPSE} without a hit. (A target that dies leaves the move on, to be counted on the next.)</p>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class Speedblitz {
    private Speedblitz() {}

    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, HypercrownMod.id("speedblitz"));

    private static final class Blitz {
        final ServerPlayer player;
        final ServerLevel level;
        final long until;
        final int visual;
        final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        @Nullable LivingEntity target;
        int count;
        long lastHit;

        Blitz(ServerPlayer player, long until, int visual) {
            this.player = player;
            this.level = player.serverLevel();
            this.until = until;
            this.visual = visual;
        }
    }

    private static final Map<UUID, Blitz> ON = new HashMap<>();
    private static final Map<UUID, Finisher> FINISHING = new HashMap<>();
    /** What each player last swung at, and when: only that counts as their hit, not what the sweep of the blow also caught. */
    private static final Map<UUID, Swing> SWINGS = new HashMap<>();
    private record Swing(int target, long at) {}
    /** Set while an afterimage does its damage, so its strikes are never counted as the wearer's own. */
    private static boolean striking;

    public static boolean active(Player p) { return ON.containsKey(p.getUUID()); }

    /** Hits in a row so far (0 to 5). */
    public static int count(Player p) {
        Blitz blitz = ON.get(p.getUUID());
        return blitz == null ? 0 : blitz.count;
    }

    /** Whether this player is gone from sight in the speedblitz itself: nothing can hurt them. */
    public static boolean vanished(Player p) { return FINISHING.containsKey(p.getUUID()); }

    /** The key: switched on (false if it already is). */
    public static boolean use(ServerPlayer p) {
        if (active(p) || vanished(p)) return false;
        int visual = CrownVisuals.send(p, Ability.SPEEDBLITZ, CrownVisuals.MODE_BLITZ, p.position(), null, 1.5f, CrownTuning.BLITZ_TICKS, p.getId());
        ON.put(p.getUUID(), new Blitz(p, p.serverLevel().getGameTime() + CrownTuning.BLITZ_TICKS, visual));
        p.serverLevel().playSound(null, p.blockPosition(), ModRegistries.OVERDRIVE_ON.get(), SoundSource.PLAYERS, 0.7f, 1.5f);
        return true;
    }

    private static void end(Blitz blitz) {
        ON.remove(blitz.player.getUUID(), blitz);
        GemVisuals.end(blitz.level, blitz.visual);
    }

    /** The count is lost, and the move with it. */
    private static void lose(Blitz blitz) {
        end(blitz);
        blitz.level.playSound(null, blitz.player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.7f, 1.8f);
    }

    public static DamageSource source(ServerLevel level, @Nullable ServerPlayer wearer) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), wearer, wearer);
    }

    /** An afterimage's strike: it always lands, and leaves the target's hurt cooldown as it was, so it never eats a real hit. */
    private static void strike(ServerPlayer p, LivingEntity target, double damage, GemTargeting.BossBudget budget) {
        if (!target.isAlive() || !GemTargeting.canAffect(p, target, false)) return;
        int cooldown = target.invulnerableTime;
        LivingEntityAccessor hurt = (LivingEntityAccessor) target;
        float last = hurt.hypercrown$lastHurt();
        target.invulnerableTime = 0;
        striking = true;
        try {
            GemTargeting.hurt(target, source(p.serverLevel(), p), damage * CrownHelper.power(p), p, budget);
        } finally {
            striking = false;
        }
        target.invulnerableTime = cooldown;
        hurt.hypercrown$setLastHurt(last);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSwing(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) SWINGS.put(p.getUUID(), new Swing(event.getTarget().getId(), p.level().getGameTime()));
    }

    /** Gone from sight, they can't fight either. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(AttackEntityEvent event) {
        if (vanished(event.getEntity()) || Overdrive.charging(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!FINISHING.isEmpty() && event.getEntity() instanceof Player p && vanished(p) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (ON.isEmpty() || striking || event.getNewDamage() <= 0) return;
        LivingEntity victim = event.getEntity();
        Blitz theirs = ON.get(victim.getUUID());
        if (theirs != null && theirs.target != null && event.getSource().getEntity() == theirs.target) lose(theirs);
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || p == victim) return;
        Blitz blitz = ON.get(p.getUUID());
        if (blitz == null || !hit(p, event.getSource(), victim, blitz)) return;
        long now = p.level().getGameTime();
        if (blitz.target != null && blitz.target != victim && blitz.target.isAlive()) {
            lose(blitz);
            return;
        }
        if (blitz.target == victim && blitz.lastHit == now) return; // one blow, however many wounds
        if (blitz.target != victim) blitz.count = 0;
        blitz.target = victim;
        blitz.lastHit = now;
        blitz.count++;
        if (blitz.count >= CrownTuning.BLITZ_HITS) {
            end(blitz);
            if (!victim.isAlive()) return;
            Finisher finisher = new Finisher(blitz);
            FINISHING.put(p.getUUID(), finisher);
            WeaponTasks.add(finisher);
            return;
        }
        CrownVisuals.send(p, Ability.SPEEDBLITZ, CrownVisuals.MODE_ECHO, victim.position(), null, 2.2f,
                CrownTuning.ECHO_FIRST + CrownTuning.ECHO_EVERY * blitz.count + 12, p.getId(), victim.getId(), blitz.count);
        for (int i = 0; i < blitz.count; i++) WeaponTasks.add(new Echo(blitz, victim, now + CrownTuning.ECHO_FIRST + (long) i * CrownTuning.ECHO_EVERY));
    }

    /** Whether this wound is the wearer's own hit: what they swung at, an arrow or trident of theirs, or a gun's shot at their target. */
    private static boolean hit(ServerPlayer p, DamageSource source, LivingEntity victim, Blitz blitz) {
        Swing swing = SWINGS.get(p.getUUID());
        if (swing != null && swing.at() == p.level().getGameTime()) return swing.target() == victim.getId();
        if (source.getDirectEntity() instanceof AbstractArrow) return true;
        return GunHandling.gun(p.getMainHandItem()) >= 0 && !source.is(net.minecraft.world.damagesource.DamageTypes.INDIRECT_MAGIC)
                && (blitz.target == null || !blitz.target.isAlive() || blitz.target == victim);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (ON.isEmpty()) {
            if (!SWINGS.isEmpty()) SWINGS.clear();
            return;
        }
        for (Blitz blitz : new ArrayList<>(ON.values())) {
            ServerPlayer p = blitz.player;
            long now = blitz.level.getGameTime();
            if (p.isRemoved() || !p.isAlive() || p.level() != blitz.level || now >= blitz.until || !CrownHelper.has(p, Ability.SPEEDBLITZ)) {
                end(blitz);
                continue;
            }
            if (now % 5 == 0) GemVisuals.move(blitz.visual, p.position());
            if (blitz.target == null) continue;
            if (!blitz.target.isAlive() || blitz.target.isRemoved()) {
                blitz.target = null;
                blitz.count = 0;
            } else if (now - blitz.lastHit > CrownTuning.BLITZ_LAPSE) lose(blitz);
        }
    }

    /** One afterimage's strike, when its turn comes. */
    private static final class Echo implements WeaponTasks.Task {
        final Blitz blitz;
        final LivingEntity target;
        final long at;

        Echo(Blitz blitz, LivingEntity target, long at) {
            this.blitz = blitz;
            this.target = target;
            this.at = at;
        }

        @Override public ServerLevel level() { return blitz.level; }

        @Override
        public boolean tick() {
            if (blitz.level.getGameTime() < at) return false;
            if (blitz.player.level() != blitz.level || target.level() != blitz.level || !target.isAlive()) return true;
            strike(blitz.player, target, CrownTuning.BLITZ_DAMAGE, blitz.budget);
            blitz.level.playSound(null, target.getX(), target.getY(), target.getZ(), ModRegistries.THUNDER_ZAP.get(), SoundSource.PLAYERS, 0.6f,
                    0.9f + 0.3f * blitz.level.getRandom().nextFloat());
            return true;
        }
    }

    /** The speedblitz: zaps from {@link CrownTuning#BLITZ_GATHER} on, then the last blow, and the wearer back behind the target. */
    private static final class Finisher implements WeaponTasks.Task {
        final ServerPlayer player;
        final ServerLevel level;
        final LivingEntity target;
        final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        final int visual;
        int age;

        Finisher(Blitz blitz) {
            this.player = blitz.player;
            this.level = blitz.level;
            this.target = blitz.target;
            this.visual = CrownVisuals.send(player, Ability.SPEEDBLITZ, CrownVisuals.MODE_BLITZ_FINISH, target.position(), null, 3.4f,
                    CrownTuning.BLITZ_FINISH_AT + 24, player.getId(), target.getId());
            player.stopRiding();
            player.stopFallFlying();
            Hover.hold(player);
            level.playSound(null, player.blockPosition(), ModRegistries.THUNDER_DASH.get(), SoundSource.PLAYERS, 1.4f, 0.8f);
        }

        @Override public ServerLevel level() { return level; }

        @Override
        public boolean tick() {
            if (!player.isAlive() || player.isRemoved() || player.level() != level || target.isRemoved() || !target.isAlive() || target.level() != level) {
                release();
                GemVisuals.end(level, visual);
                return true;
            }
            age++;
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            if (age == 1) ControlRules.slow(target, 2, CrownTuning.BLITZ_FINISH_AT);
            int zap = age - CrownTuning.BLITZ_GATHER;
            if (zap >= 0 && zap % CrownTuning.BLITZ_ZAP_EVERY == 0 && zap / CrownTuning.BLITZ_ZAP_EVERY < CrownTuning.BLITZ_ZAPS) {
                strike(player, target, CrownTuning.BLITZ_DAMAGE, budget);
                level.playSound(null, target.getX(), target.getY(), target.getZ(), ModRegistries.THUNDER_ZAP.get(), SoundSource.PLAYERS, 0.8f,
                        0.8f + 0.04f * (zap / (float) CrownTuning.BLITZ_ZAP_EVERY) + 0.15f * level.getRandom().nextFloat());
            }
            if (age < CrownTuning.BLITZ_FINISH_AT) return false;
            release();
            strike(player, target, CrownTuning.BLITZ_LAST_DAMAGE, budget);
            if (!GemTargeting.isBoss(target)) {
                target.setDeltaMovement(target.getDeltaMovement().multiply(0.3, 0, 0.3).add(0, CrownTuning.BLITZ_LAUNCH, 0));
                target.hurtMarked = true;
            }
            behind();
            Vec3 at = target.position().add(0, target.getBbHeight() * 0.5, 0);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.2f, 1.6f);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.4f, 0.7f);
            for (ServerPlayer near : level.players())
                if (near.position().distanceTo(at) < 16) GemActivationHandler.requestShake(near, 8, 0.7f);
            return true;
        }

        /** Out behind the target, facing it: right behind, or as near to that as there is room for. */
        private void behind() {
            float yaw = target.getYRot();
            for (int turn : new int[]{0, 40, -40, 80, -80, 120, -120, 180})
                for (double up = 0; up <= 1.01; up += 0.5) {
                    Vec3 back = Vec3.directionFromRotation(0, yaw + 180 + turn);
                    Vec3 to = target.position().add(back.scale(CrownTuning.BLITZ_BEHIND + target.getBbWidth() * 0.5)).add(0, up, 0);
                    if (!level.noCollision(player, player.getBoundingBox().move(to.subtract(player.position())))) continue;
                    float facing = (float) (Mth.atan2(target.getZ() - to.z, target.getX() - to.x) * Mth.RAD_TO_DEG) - 90;
                    player.teleportTo(level, to.x, to.y, to.z, facing, 5);
                    player.resetFallDistance();
                    return;
                }
        }

        @Override
        public void release() {
            FINISHING.remove(player.getUUID(), this);
            Hover.letGo(player);
        }
    }
}
