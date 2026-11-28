package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.network.GuidingLightPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Guiding Light, the Celestial Sapphire's second move (H while the crown is switched to it). For
 * {@code tuning.guidingLight.seconds} (15) mysterious forces guide its wearer's weapons:
 *
 * <ul>
 *   <li><b>Swings.</b> A swing that would miss (at the air, or at a block) hits the creature nearest the crosshair that
 *   is in front of them ({@link CrownTuning#GUIDE_CONE} degrees either way), in sight and within
 *   {@code tuning.guidingLight.reach} (4.5 blocks, where a player's normal reach is 3). Their reach is that long while it
 *   lasts, aimed or not. With nothing in reach, swinging and mining work as normal. The swing is picked on the wearer's
 *   own client ({@code client.GuidingLightClient}, from {@code mixin.MinecraftMixin}) and sent as an ordinary attack: it
 *   is a normal hit, as strong as the swing was charged, and a shield still blocks it.</li>
 *   <li><b>Shots.</b> Arrows, crossbow bolts and thrown tridents they fire curve onto the creature nearest the crosshair
 *   ({@link CrownTuning#GUIDE_SHOT_CONE} degrees either way) within {@code tuning.guidingLight.shotRange} (64), in sight,
 *   turning toward it each tick and straight at it once close, until they hit something.</li>
 * </ul>
 *
 * <p>Who can be picked follows the gem rules ({@link GemTargeting#canAffect}: not teammates, pets, villagers or armour
 * stands). Invisible creatures are found too; nothing behind a wall is. Only the wearer sees a ring of light on whoever
 * their next swing would hit; everyone sees the light about their weapon hand, and each blow land as a streak of light
 * and a star. The cooldown ({@code cooldowns.guiding_light}, ten minutes) counts from when it starts.</p>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class GuidingLight {
    private GuidingLight() {}

    /** The reach it gives, as a modifier on the wearer's entity interaction range (transient: gone on a relog). */
    public static final ResourceLocation REACH = HypercrownMod.id("guiding_light_reach");
    /** A player's normal reach for creatures. */
    private static final double NORMAL_REACH = 3.0;

    // ------------------------------------------------------------------ the local player (client only)

    /** Until what game time this game's own player is guided (from {@link GuidingLightPayload}). */
    public static volatile long localUntil = -1;

    public static void receive(Player local, GuidingLightPayload payload) {
        localUntil = payload.ticksLeft() > 0 && local != null ? local.level().getGameTime() + payload.ticksLeft() : -1;
    }

    // ------------------------------------------------------------------ state

    /** Whether a player is guided: on the server for anyone, on a client only for its own player. */
    public static boolean active(Player player) {
        if (player.level().isClientSide) return player.isLocalPlayer() && localUntil > player.level().getGameTime();
        return CrownHelper.data(player).guideUntil > CrownHelper.serverTime(player);
    }

    public static int ticks() {
        return HypercrownConfig.SPEC.isLoaded() ? HypercrownConfig.GUIDING_LIGHT_SECONDS.get() * 20 : 300;
    }

    /** How far a guided swing reaches. */
    public static double reach() {
        return HypercrownConfig.SPEC.isLoaded() ? HypercrownConfig.GUIDING_LIGHT_REACH.get() : 4.5;
    }

    private static double shotRange() {
        return HypercrownConfig.SPEC.isLoaded() ? HypercrownConfig.GUIDING_LIGHT_SHOT_RANGE.get() : 64;
    }

    private static void tell(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.hypercrown.guiding_light." + key, args), true);
    }

    // ------------------------------------------------------------------ the move key

    /** The move key: starts it. Returns true only when it started (the cooldown starts then). */
    public static boolean use(ServerPlayer p, long cooldownLeft) {
        if (active(p)) {
            tell(p, "active", CrownHelper.timeLeft(CrownHelper.data(p).guideUntil - CrownHelper.serverTime(p)));
            return false;
        }
        if (cooldownLeft > 0) {
            p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                    Component.translatable(Ability.GUIDING_LIGHT.langKey()), CrownHelper.timeLeft(cooldownLeft)), true);
            return false;
        }
        start(p);
        return true;
    }

    public static void start(ServerPlayer p) {
        CrownPlayerData d = CrownHelper.data(p);
        int ticks = ticks();
        d.guideUntil = CrownHelper.serverTime(p) + ticks;
        AttributeInstance range = p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        if (range != null) range.addOrUpdateTransientModifier(new AttributeModifier(REACH, Math.max(0, reach() - NORMAL_REACH),
                AttributeModifier.Operation.ADD_VALUE));
        visual(p, ticks);
        CrownHelper.send(p, new GuidingLightPayload(ticks));
        ServerLevel level = p.serverLevel();
        level.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1f, 1.8f);
        level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.2f, 1.4f);
        tell(p, "started", ticks / 20);
    }

    /** The light everyone sees about the wearer's weapon hand while it lasts, in the world they are in. */
    private static void visual(ServerPlayer p, int ticks) {
        CrownPlayerData d = CrownHelper.data(p);
        if (d.guideVisual > 0) GemVisuals.end(p.serverLevel(), d.guideVisual);
        d.guideVisual = CrownVisuals.send(p, Ability.GUIDING_LIGHT, CrownVisuals.MODE_GUIDE, p.position(), null, 1.5f, ticks + 10, (float) p.getId());
    }

    /** Ends it (its time ran out, the crown came off or stopped giving it, or the wearer left). */
    public static void end(ServerPlayer p) {
        CrownPlayerData d = CrownHelper.data(p);
        if (d.guideUntil < 0) return;
        d.guideUntil = -1;
        AttributeInstance range = p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        if (range != null) range.removeModifier(REACH);
        if (d.guideVisual > 0) {
            GemVisuals.end(p.serverLevel(), d.guideVisual);
            d.guideVisual = 0;
        }
        CrownHelper.send(p, new GuidingLightPayload(0));
        if (p.isAlive()) {
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.7f, 1.8f);
            tell(p, "over");
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p) tick(p);
    }

    /** Each tick: it ends when its time is up, or the crown no longer gives it. */
    public static void tick(ServerPlayer p) {
        CrownPlayerData d = CrownHelper.data(p);
        if (d.guideUntil < 0) return;
        if (CrownHelper.serverTime(p) >= d.guideUntil || !p.isAlive() || !CrownHelper.has(p, Ability.GUIDING_LIGHT)) end(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) end(p);
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) visual(p, (int) (CrownHelper.data(p).guideUntil - CrownHelper.serverTime(p)));
    }

    // ------------------------------------------------------------------ picking a target

    /**
     * The creature a guided swing of this player's hits now: of those in reach, in front of them and in sight that the
     * gem rules let them hurt, the one nearest the crosshair (nearer ones first when two are close to it). Null for none.
     * The same on the client (which picks the swing) and the server.
     */
    public static @Nullable LivingEntity target(Player p) {
        return pick(p, reach(), CrownTuning.GUIDE_CONE, true);
    }

    /** The creature a shot this player fires now curves onto: nearest the crosshair, in sight, within the shot range. */
    public static @Nullable LivingEntity shotTarget(Player p) {
        return pick(p, shotRange(), CrownTuning.GUIDE_SHOT_CONE, false);
    }

    private static @Nullable LivingEntity pick(Player p, double reach, double cone, boolean melee) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getViewVector(1f);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (Entity entity : p.level().getEntities(p, p.getBoundingBox().inflate(reach + 2), e -> e instanceof LivingEntity && e.isPickable())) {
            LivingEntity living = (LivingEntity) entity;
            if (living instanceof ArmorStand || living.isSpectator() || entity == p.getVehicle() || p.isPassengerOfSameVehicle(entity)) continue;
            if (!GemTargeting.canAffect(p, living, false)) continue;
            AABB box = living.getBoundingBox();
            Vec3 near = new Vec3(Mth.clamp(eye.x, box.minX, box.maxX), Mth.clamp(eye.y, box.minY, box.maxY), Mth.clamp(eye.z, box.minZ, box.maxZ));
            double distance = eye.distanceTo(near);
            if (distance > reach) continue;
            // How far off the crosshair it is: to its middle, or (up close, where its middle may be well off) its nearest point.
            double angle = Math.min(angle(look, box.getCenter().subtract(eye)), distance < 1e-3 ? 0 : angle(look, near.subtract(eye)));
            if (angle > cone) continue;
            if (!sees(p, eye, box, near)) continue;
            double score = melee ? angle + distance * 6 : angle * 3 + distance * 0.1;
            if (score < bestScore) {
                bestScore = score;
                best = living;
            }
        }
        return best;
    }

    private static double angle(Vec3 look, Vec3 to) {
        double length = to.length();
        if (length < 1e-6) return 0;
        return Math.toDegrees(Math.acos(Mth.clamp(look.dot(to) / length, -1, 1)));
    }

    /** Whether nothing solid stands between the eye and some of the box: its middle, its top, or its nearest point. */
    private static boolean sees(Player p, Vec3 eye, AABB box, Vec3 near) {
        Vec3 center = box.getCenter();
        for (Vec3 point : new Vec3[]{center, new Vec3(center.x, box.maxY - 0.1, center.z), near}) {
            HitResult hit = p.level().clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(eye) >= point.distanceToSqr(eye) - 1e-4) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ guided shots

    /** A shot curving onto its target: how long it has flown, and where it was last tick (to see it has stuck). */
    private static final class Homing {
        final LivingEntity target;
        int age;
        Vec3 last;

        Homing(LivingEntity target) { this.target = target; }
    }

    private static final Map<AbstractArrow, Homing> HOMING = new WeakHashMap<>();

    /** Whether a shot is curving onto something now (for the tests). */
    public static @Nullable LivingEntity homingOn(Entity shot) {
        Homing homing = shot instanceof AbstractArrow arrow ? HOMING.get(arrow) : null;
        return homing == null ? null : homing.target;
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk() || !(event.getEntity() instanceof AbstractArrow arrow)) return;
        if (!(arrow.getOwner() instanceof ServerPlayer p) || !active(p)) return;
        LivingEntity target = shotTarget(p);
        if (target != null) HOMING.put(arrow, new Homing(target));
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Pre event) {
        if (event.getEntity().level().isClientSide || !(event.getEntity() instanceof AbstractArrow arrow) || HOMING.isEmpty()) return;
        Homing homing = HOMING.get(arrow);
        if (homing != null && !steer(arrow, homing)) HOMING.remove(arrow);
    }

    /** One tick of a guided shot: turns it toward its target, keeping its speed. Returns false once it should stop. */
    static boolean steer(AbstractArrow arrow, Homing homing) {
        LivingEntity target = homing.target;
        if (arrow.isRemoved() || arrow.isNoPhysics() || !target.isAlive() || target.isRemoved() || target.level() != arrow.level()
                || ++homing.age > CrownTuning.GUIDE_SHOT_TICKS) return false;
        Vec3 pos = arrow.position();
        if (homing.last != null && homing.age > 2 && pos.distanceToSqr(homing.last) < 1e-6) return false; // stuck in something
        homing.last = pos;
        Vec3 to = target.getBoundingBox().getCenter().subtract(pos);
        double distance = to.length();
        if (distance < 1e-3) return true;
        Vec3 motion = arrow.getDeltaMovement();
        double speed = Math.max(motion.length(), 1.2);
        Vec3 heading = motion.lengthSqr() < 1e-6 ? to.scale(1 / distance) : motion.normalize();
        double turn = distance < CrownTuning.GUIDE_LOCK ? 1 : CrownTuning.GUIDE_TURN;
        Vec3 dir = heading.add(to.scale(1 / distance).subtract(heading).scale(turn));
        dir = dir.lengthSqr() < 1e-6 ? to.scale(1 / distance) : dir.normalize();
        arrow.setDeltaMovement(dir.scale(speed));
        arrow.hasImpulse = true; // sent to the clients this tick, so they see it curve
        if (arrow.level() instanceof ServerLevel level)
            level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 1, 0, 0, 0, 0);
        return true;
    }

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        if (event.getProjectile() instanceof AbstractArrow arrow && HOMING.remove(arrow) != null
                && arrow.getOwner() instanceof ServerPlayer p && event.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hit) {
            Vec3 at = hit.getLocation();
            CrownVisuals.send(p, Ability.GUIDING_LIGHT, CrownVisuals.MODE_GUIDE_HIT, at, at.subtract(arrow.getDeltaMovement().scale(2)), 1f, 10);
        }
    }

    // ------------------------------------------------------------------ blows landing

    /** Every blow the wearer lands while it lasts is drawn as a streak of light from their hand and a star where it lands. */
    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !(event.getTarget() instanceof LivingEntity target) || !active(p)) return;
        if (!GemTargeting.canAffect(p, target, false)) return;
        Vec3 eye = p.getEyePosition();
        AABB box = target.getBoundingBox();
        Vec3 center = box.getCenter();
        Vec3 at = center.add(eye.subtract(center).normalize().scale(Math.min(box.getXsize(), box.getZsize()) * 0.5));
        float yaw = p.getYRot() * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        Vec3 hand = eye.add(p.getViewVector(1f).scale(0.4)).add(right.scale(p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 0.35 : -0.35)).add(0, -0.35, 0);
        CrownVisuals.send(p, Ability.GUIDING_LIGHT, CrownVisuals.MODE_GUIDE_HIT, at, hand, 1f, 10);
        p.serverLevel().playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 1.6f + p.getRandom().nextFloat() * 0.3f);
    }
}
