package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Lightning Rush, the Thunder Diamond's first move: the wearer dashes where they look as a bolt of lightning, up to
 * {@link CrownTuning#RUSH_DASHES} times within {@link CrownTuning#RUSH_WINDOW}, striking whoever they pass through, and
 * lightning leaps from each of those to foes near them. It needs no target. The cooldown starts when the run of dashes is
 * over: all of them used, or the time for them up.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class LightningRush {
    private LightningRush() {}

    private static final class Run {
        final ServerPlayer player;
        final long until;
        int left = CrownTuning.RUSH_DASHES;

        Run(ServerPlayer player, long until) {
            this.player = player;
            this.until = until;
        }
    }

    private static final Map<UUID, Run> RUNS = new HashMap<>();

    /** How many dashes of this run are left (0: no run is under way). */
    public static int left(ServerPlayer p) {
        Run run = RUNS.get(p.getUUID());
        return run == null ? 0 : run.left;
    }

    /** The key: a dash, starting a run or going on with one. Returns whether they dashed. */
    public static boolean use(ServerPlayer p, CrownPlayerData data, long now) {
        Run run = RUNS.get(p.getUUID());
        if (run == null) {
            long left = data.remaining(Ability.LIGHTNING_RUSH, now);
            if (left > 0) {
                p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                        Component.translatable(Ability.LIGHTNING_RUSH.langKey()), CrownHelper.timeLeft(left)), true);
                return false;
            }
            run = new Run(p, now + CrownTuning.RUSH_WINDOW);
        }
        if (!dash(p, run.left - 1, (int) (run.until - now))) {
            p.displayClientMessage(Component.translatable("message.hypercrown.blink_blocked"), true);
            return false;
        }
        run.left--;
        if (run.left > 0) RUNS.put(p.getUUID(), run);
        else over(run);
        return true;
    }

    private static void over(Run run) {
        RUNS.remove(run.player.getUUID());
        ActiveAbilities.spend(run.player, Ability.LIGHTNING_RUSH);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (RUNS.isEmpty()) return;
        for (Run run : new ArrayList<>(RUNS.values()))
            if (!run.player.isAlive() || CrownHelper.serverTime(run.player) >= run.until) over(run);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Run run = RUNS.remove(event.getEntity().getUUID());
        if (run != null) CrownHelper.data(run.player).startCooldown(Ability.LIGHTNING_RUSH, CrownHelper.serverTime(run.player),
                ActiveAbilities.cooldown(run.player, Ability.LIGHTNING_RUSH));
    }

    private static Vec3 middle(LivingEntity entity) {
        return entity.position().add(0, entity.getBbHeight() * 0.55, 0);
    }

    private static boolean dash(ServerPlayer p, int left, int ticks) {
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle().normalize();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(CrownTuning.RUSH_LENGTH)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        double open = hit.getType() == HitResult.Type.MISS ? CrownTuning.RUSH_LENGTH : Math.max(0, hit.getLocation().distanceTo(eye) - 0.4);
        // As far as they fit; looking a little down along the ground, they skim it rather than stop.
        for (double length = open; length >= 1; length -= 0.25)
            for (double lift = 0; lift <= 1.01; lift += 0.5) {
                Vec3 to = p.position().add(look.scale(length)).add(0, lift, 0);
                if (!level.noCollision(p, p.getBoundingBox().move(to.subtract(p.position())))) continue;
                strike(p, level, middle(p), to.add(0, p.getBbHeight() * 0.55, 0));
                Vec3 from = middle(p);
                p.stopRiding();
                p.teleportTo(to.x, to.y, to.z);
                p.resetFallDistance();
                p.setDeltaMovement(look.scale(0.35));
                p.hurtMarked = true;
                Vec3 end = middle(p);
                CrownVisuals.send(p, Ability.LIGHTNING_RUSH, CrownVisuals.MODE_RUSH, from, end.subtract(from), (float) CrownTuning.RUSH_WIDTH, 18,
                        p.getId(), left, ticks, p.getYRot());
                level.playSound(null, end.x, end.y, end.z, ModRegistries.THUNDER_DASH.get(), SoundSource.PLAYERS, 1.2f, 0.95f + 0.08f * (CrownTuning.RUSH_DASHES - left));
                return true;
            }
        return false;
    }

    /** Whoever the dash passes through is struck, and lightning leaps from each to foes near them that it didn't reach. */
    private static void strike(ServerPlayer p, ServerLevel level, Vec3 from, Vec3 to) {
        double width = CrownTuning.RUSH_WIDTH, power = CrownHelper.power(p);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        var source = p.damageSources().indirectMagic(p, p);
        List<LivingEntity> passed = new ArrayList<>();
        for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(width + 1), e -> GemTargeting.canAffect(p, e, false))) {
            AABB box = foe.getBoundingBox().inflate(width);
            if (box.contains(from) || box.clip(from, to).isPresent()) passed.add(foe);
        }
        Set<LivingEntity> struck = new HashSet<>(passed);
        for (LivingEntity foe : passed) GemTargeting.hurt(foe, source, CrownTuning.RUSH_DAMAGE * power, p, budget);
        for (LivingEntity foe : passed) {
            Vec3 at = middle(foe);
            List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(CrownTuning.RUSH_LEAP),
                    e -> !struck.contains(e) && middle(e).distanceTo(at) <= CrownTuning.RUSH_LEAP && GemTargeting.canAffect(p, e, false) && foe.hasLineOfSight(e));
            near.sort(Comparator.comparingDouble(foe::distanceToSqr));
            for (LivingEntity next : near.subList(0, Math.min(CrownTuning.RUSH_LEAPS, near.size()))) {
                struck.add(next);
                GemTargeting.hurt(next, source, CrownTuning.RUSH_LEAP_DAMAGE * power, p, budget);
                CrownVisuals.send(p, Ability.LIGHTNING_RUSH, CrownVisuals.MODE_CHAIN, at, null, (float) CrownTuning.RUSH_LEAP, 12,
                        CrownVisuals.points(at, List.of(at, middle(next))));
            }
        }
        if (!passed.isEmpty()) level.playSound(null, to.x, to.y, to.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.8f, 1.5f);
    }
}
