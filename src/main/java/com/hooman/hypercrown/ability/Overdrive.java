package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.bot.SparringBot;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Overdrive, the Thunder Diamond's ultimate: for {@link CrownTuning#OVERDRIVE_TICKS} an area about the wearer, moving with
 * them, in which everyone else is slower (they move, attack and use things slower, and shots that aren't the wearer's fly
 * at half speed), while the wearer is faster at all of it and leaves afterimages wherever they go.
 *
 * <p>The key again, before it is over, puts all of it into one shot: the area shrinks into the wearer over
 * {@link CrownTuning#OVERCHARGE_TICKS} as they slow to a stop, in the air too, and the cannon they are aiming turns only
 * slowly to where they look; then an overcharged beam. Not pressed, it simply ends.</p>
 *
 * <p>Players are made slower and faster with modifiers on their attributes, which their own games know of, so both sides
 * tell who is ({@link #fast}, {@link #slowed}). Other creatures simply miss some of their ticks.</p>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class Overdrive {
    private Overdrive() {}

    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, HypercrownMod.id("overdrive"));
    private static final ResourceLocation FAST = HypercrownMod.id("overdrive_fast"), SLOW = HypercrownMod.id("overdrive_slow");

    private static final class Drive {
        final ServerPlayer player;
        final ServerLevel level;
        final double power;
        int visual;
        int age;
        /** Ticks into the charge, or -1 before the key is pressed again. */
        int charge = -1;
        Vec3 aim = Vec3.ZERO;

        Drive(ServerPlayer player) {
            this.player = player;
            this.level = player.serverLevel();
            this.power = CrownHelper.power(player);
        }

        double radius() { return charge < 0 ? CrownTuning.OVERDRIVE_RADIUS * Math.min(1, (age + 2) / 8.0) : shrunk(charge); }

        boolean covers(Entity entity) {
            return entity.level() == level && entity.position().distanceToSqr(player.position()) <= radius() * radius();
        }
    }

    private static final Map<UUID, Drive> DRIVES = new HashMap<>();
    /** Players slowed just now, and shots flying at half speed, wherever they are. */
    private static final Set<ServerPlayer> SLOWED = new HashSet<>();
    private static final Set<Projectile> SHOTS = new HashSet<>();

    /** How far the area still reaches, {@code charge} ticks into the charge. */
    public static double shrunk(double charge) {
        double t = Mth.clamp(charge / (CrownTuning.OVERCHARGE_TICKS * 0.9), 0, 1);
        return CrownTuning.OVERDRIVE_RADIUS * (1 - t * t * (3 - 2 * t));
    }

    /** The cannon's aim a tick later: turned toward the look, no more than {@link CrownTuning#OVERCHARGE_TURN} degrees. */
    public static Vec3 turn(Vec3 aim, Vec3 look) {
        double angle = Math.acos(Mth.clamp(aim.dot(look), -1, 1)), most = Math.toRadians(CrownTuning.OVERCHARGE_TURN);
        if (angle <= most) return look;
        Vec3 side = look.subtract(aim.scale(aim.dot(look)));
        if (side.lengthSqr() < 1e-8) side = aim.cross(new Vec3(0, Math.abs(aim.y) > 0.9 ? 0 : 1, Math.abs(aim.y) > 0.9 ? 1 : 0)); // right behind: either way round
        return aim.scale(Math.cos(most)).add(side.normalize().scale(Math.sin(most))).normalize();
    }

    public static boolean active(Player p) { return DRIVES.containsKey(p.getUUID()); }

    /** Whether they are charging its shot: they can do nothing else. */
    public static boolean charging(Player p) {
        Drive drive = DRIVES.get(p.getUUID());
        return drive != null && drive.charge >= 0;
    }

    /** Ticks until it is over, while its shot can still be called for (0: it can't). */
    public static int left(Player p) {
        Drive drive = DRIVES.get(p.getUUID());
        return drive == null || drive.charge >= 0 ? 0 : CrownTuning.OVERDRIVE_TICKS - drive.age;
    }

    /** Where the cannon points while they charge it. */
    public static Vec3 aim(Player p) {
        Drive drive = DRIVES.get(p.getUUID());
        return drive == null ? Vec3.ZERO : drive.aim;
    }

    /** Whether this player is the wearer of an Overdrive, on either side. */
    public static boolean fast(LivingEntity entity) { return modified(entity, FAST); }

    /** Whether this player is slowed by someone else's, on either side. */
    public static boolean slowed(LivingEntity entity) { return modified(entity, SLOW); }

    private static boolean modified(LivingEntity entity, ResourceLocation id) {
        AttributeInstance speed = entity instanceof Player ? entity.getAttribute(Attributes.MOVEMENT_SPEED) : null;
        return speed != null && speed.hasModifier(id);
    }

    private static void modify(Player p, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        AttributeInstance instance = p.getAttribute(attribute);
        if (instance == null) return;
        if (amount == 0) instance.removeModifier(id);
        else if (!instance.hasModifier(id)) instance.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void fasten(Player p, boolean on) {
        modify(p, Attributes.MOVEMENT_SPEED, FAST, on ? CrownTuning.OVERDRIVE_SPEED : 0);
        modify(p, Attributes.ATTACK_SPEED, FAST, on ? CrownTuning.OVERDRIVE_ATTACK : 0);
    }

    private static void slow(Player p, boolean on) {
        modify(p, Attributes.MOVEMENT_SPEED, SLOW, on ? -CrownTuning.OVERDRIVE_SLOW : 0);
        modify(p, Attributes.ATTACK_SPEED, SLOW, on ? -CrownTuning.OVERDRIVE_SLOW : 0);
    }

    /** The key, the first time. */
    public static boolean use(ServerPlayer p) {
        if (active(p) || !p.isAlive()) return false;
        Drive drive = new Drive(p);
        drive.visual = CrownVisuals.send(p, Ability.OVERDRIVE, CrownVisuals.MODE_OVERDRIVE, p.position(), null, (float) CrownTuning.OVERDRIVE_RADIUS,
                CrownTuning.OVERDRIVE_TICKS, p.getId());
        DRIVES.put(p.getUUID(), drive);
        fasten(p, true);
        p.serverLevel().playSound(null, p, ModRegistries.OVERDRIVE_ON.get(), SoundSource.PLAYERS, 3f, 1f);
        for (ServerPlayer near : p.serverLevel().players())
            if (near.distanceTo(p) <= CrownTuning.OVERDRIVE_RADIUS) GemActivationHandler.requestShake(near, 10, 0.5f);
        return true;
    }

    /** The key again: everything goes into the shot. Returns whether the charge began. */
    public static boolean overcharge(ServerPlayer p) {
        Drive drive = DRIVES.get(p.getUUID());
        if (drive == null || drive.charge >= 0 || Speedblitz.vanished(p)) return false;
        if (ShootingStar.active((Player) p)) ShootingStar.end(p, true);
        p.stopFallFlying();
        p.stopRiding();
        p.stopUsingItem();
        drive.charge = 0;
        drive.aim = p.getLookAngle().normalize();
        fasten(p, false);
        Hover.hold(p);
        GemVisuals.end(drive.level, drive.visual);
        drive.visual = CrownVisuals.send(p, Ability.OVERDRIVE, CrownVisuals.MODE_OVERCHARGE, p.position(), drive.aim, (float) CrownTuning.OVERDRIVE_RADIUS,
                CrownTuning.OVERCHARGE_TICKS + 2, p.getId());
        drive.level.playSound(null, p, ModRegistries.OVERDRIVE_CHARGE.get(), SoundSource.PLAYERS, 6f, 1f);
        return true;
    }

    private static void end(Drive drive) {
        DRIVES.remove(drive.player.getUUID(), drive);
        fasten(drive.player, false);
        Hover.letGo(drive.player);
        GemVisuals.end(drive.level, drive.visual);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (DRIVES.isEmpty() && SLOWED.isEmpty() && SHOTS.isEmpty()) return;
        for (Drive drive : new ArrayList<>(DRIVES.values())) tick(drive);
        slowPlayers();
        slowShots();
    }

    private static void tick(Drive drive) {
        ServerPlayer p = drive.player;
        if (p.isRemoved() || !p.isAlive() || p.level() != drive.level || !CrownHelper.has(p, Ability.OVERDRIVE)) {
            if (drive.charge >= 0) hushed(drive);
            end(drive);
            return;
        }
        drive.age++;
        if (drive.age % 5 == 0) GemVisuals.move(drive.visual, p.position());
        if (drive.charge < 0) {
            p.getCooldowns().tick(); // a second time each tick: whatever they reload is ready twice as fast
            if (drive.age >= CrownTuning.OVERDRIVE_TICKS) {
                end(drive);
                drive.level.playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.5f, 1.4f);
            }
            return;
        }
        drive.charge++;
        drive.aim = turn(drive.aim, p.getLookAngle().normalize());
        p.resetFallDistance();
        // A real player's own game brings them to a stop (client.fx.ThunderClient); it is the one that moves them.
        if (p instanceof FakePlayer || p instanceof SparringBot) p.setDeltaMovement(p.getDeltaMovement().scale(1 - held(drive.charge)));
        if (drive.charge % 10 == 0)
            for (ServerPlayer near : drive.level.players())
                if (near.distanceTo(p) <= 48) GemActivationHandler.requestShake(near, 12, 0.1f + 0.6f * drive.charge / CrownTuning.OVERCHARGE_TICKS);
        if (drive.charge < CrownTuning.OVERCHARGE_TICKS) return;
        end(drive);
        fire(drive.level, p, drive.aim, drive.power);
    }

    /** How much of a wearer's movement the charge has taken, {@code charge} ticks into it: 1 is all of it. */
    public static double held(double charge) {
        double t = Mth.clamp(charge / CrownTuning.OVERCHARGE_STOP_TICKS, 0, 1);
        return t * t;
    }

    private static void hushed(Drive drive) {
        for (ServerPlayer near : drive.level.players())
            if (near.connection != null && near.position().distanceTo(drive.player.position()) < 100)
                near.connection.send(new ClientboundStopSoundPacket(ModRegistries.OVERDRIVE_CHARGE.get().getLocation(), SoundSource.PLAYERS));
    }

    public static DamageSource source(ServerLevel level, ServerPlayer wearer) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), wearer, wearer);
    }

    /** The shot: everything on its line, up to the first solid block. Public for tests. */
    public static void fire(ServerLevel level, ServerPlayer p, Vec3 aim, double power) {
        Vec3 eye = p.getEyePosition(), end = eye.add(aim.scale(CrownTuning.OVERCHARGE_RANGE));
        BlockHitResult wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        double wide = CrownTuning.OVERCHARGE_WIDTH;
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(wide + 1), e -> GemTargeting.canAffect(p, e, false))) {
            AABB box = foe.getBoundingBox().inflate(wide);
            if (!box.contains(eye) && box.clip(eye, end).isEmpty()) continue;
            // Wide as it is, it doesn't reach through a wall beside it.
            if (level.clip(new ClipContext(eye, foe.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS
                    && level.clip(new ClipContext(eye, foe.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) continue;
            foe.invulnerableTime = 0;
            float amount = (float) (HypercrownConfig.OVERDRIVE_DAMAGE.get() * power);
            // Players take all of it (not halved, as gem damage to them is).
            if (foe instanceof Player) foe.hurt(source(level, p), amount);
            else GemTargeting.hurt(foe, source(level, p), amount, p, budget);
            if (foe.isAlive() && !GemTargeting.isBoss(foe)) {
                foe.setDeltaMovement(aim.x * CrownTuning.OVERCHARGE_SHOVE, 0.35 + Math.max(0, aim.y) * 0.6, aim.z * CrownTuning.OVERCHARGE_SHOVE);
                foe.hurtMarked = true;
            }
        }
        // The kick of it.
        p.setDeltaMovement(aim.x * -0.9, Mth.clamp(aim.y * -0.9, -0.2, 0.6) + 0.12, aim.z * -0.9);
        p.hurtMarked = true;
        p.resetFallDistance();
        Vec3 muzzle = eye.add(aim.scale(1.3)).add(0, -0.25, 0);
        CrownVisuals.send(p, Ability.OVERDRIVE, CrownVisuals.MODE_OVERBEAM, muzzle, end.subtract(muzzle), (float) wide, CrownTuning.OVERBEAM_TICKS,
                p.getId(), wall.getType() == HitResult.Type.MISS ? 0 : 1);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), ModRegistries.OVERDRIVE_FIRE.get(), SoundSource.PLAYERS, 8f, 1f);
        if (wall.getType() != HitResult.Type.MISS) level.playSound(null, end.x, end.y, end.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 5f, 0.7f);
        for (ServerPlayer near : level.players()) {
            double d = near.position().distanceTo(p.position());
            if (d <= 96) GemActivationHandler.requestShake(near, 34, (float) Mth.clamp(1.8 - d / 70, 0.3, 1.8));
        }
    }

    /** Whoever is in someone else's area is slowed; whoever has left it (or it, them) isn't any more. */
    private static void slowPlayers() {
        Set<ServerPlayer> now = new HashSet<>();
        for (Drive drive : DRIVES.values())
            for (ServerPlayer p : drive.level.players())
                if (p != drive.player && drive.covers(p) && GemTargeting.canAffect(drive.player, p, false) && !Shadowstalk.phased(p)) now.add(p);
        SLOWED.removeIf(p -> {
            if (now.contains(p)) return false;
            slow(p, false);
            return true;
        });
        for (ServerPlayer p : now) if (SLOWED.add(p)) slow(p, true);
    }

    private static void slowShots() {
        for (Drive drive : DRIVES.values())
            for (Projectile shot : drive.level.getEntitiesOfClass(Projectile.class, new AABB(drive.player.position(), drive.player.position()).inflate(drive.radius()), drive::covers)) {
                Entity owner = shot.getOwner();
                if (owner == drive.player || owner != null && !GemTargeting.canAffect(drive.player, owner, false) || shot.getDeltaMovement().lengthSqr() < 0.01) continue;
                if (SHOTS.add(shot)) pace(shot, CrownTuning.OVERDRIVE_SHOTS);
            }
        for (Iterator<Projectile> it = SHOTS.iterator(); it.hasNext(); ) {
            Projectile shot = it.next();
            if (!shot.isRemoved() && DRIVES.values().stream().anyMatch(drive -> drive.covers(shot))) continue;
            it.remove();
            if (!shot.isRemoved() && shot.getDeltaMovement().lengthSqr() > 0.01) pace(shot, 1 / CrownTuning.OVERDRIVE_SHOTS);
        }
    }

    private static void pace(Projectile shot, double by) {
        shot.setDeltaMovement(shot.getDeltaMovement().scale(by));
        if (shot instanceof AbstractHurtingProjectile ball) ball.accelerationPower *= by;
        shot.hurtMarked = true;
    }

    /** Whether something slowed misses this tick: {@link CrownTuning#OVERDRIVE_SLOW} of them, spread evenly. */
    private static boolean missed(long time) {
        return Math.floorMod(time * Math.round(CrownTuning.OVERDRIVE_SLOW * 100), 100) < CrownTuning.OVERDRIVE_SLOW * 100;
    }

    /** Creatures: some of their ticks don't happen, so all they do is slower alike. */
    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Pre event) {
        if (DRIVES.isEmpty() || !(event.getEntity() instanceof LivingEntity entity) || entity instanceof Player || entity.level().isClientSide()) return;
        if (!missed(entity.level().getGameTime() + entity.getId())) return;
        for (Drive drive : DRIVES.values())
            if (drive.covers(entity) && GemTargeting.canAffect(drive.player, entity, false)) {
                event.setCanceled(true);
                return;
            }
    }

    /** Eating, drinking, drawing a bow: twice as fast for the wearer, slower for everyone else. Both sides count alike. */
    @SubscribeEvent
    public static void onUsing(LivingEntityUseItemEvent.Tick event) {
        LivingEntity entity = event.getEntity();
        int left = event.getDuration();
        if (fast(entity)) event.setDuration(Math.max(1, left - 1));
        else if (slowed(entity) && missed(entity.level().getGameTime()) && left < event.getItem().getUseDuration(entity)) event.setDuration(left + 1);
    }

    /** The wearer's own blows come faster than a creature could be hurt again: they leave it a shorter hurt cooldown. */
    @SubscribeEvent
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (!DRIVES.isEmpty() && event.getSource().getEntity() instanceof ServerPlayer p && event.getSource().getDirectEntity() == p && fast(p))
            event.setInvulnerabilityTicks(10 + CrownTuning.OVERDRIVE_HURT_TICKS);
    }
}
