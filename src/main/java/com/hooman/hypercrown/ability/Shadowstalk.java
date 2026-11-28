package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.GemProtection;
import com.hooman.hypercrown.network.ModNetwork;
import com.hooman.hypercrown.network.ShadowstalkPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Shadowstalk, the Shadow Amethyst's second move (H while the crown is switched to it): its wearer steps into the
 * shadows, much as a spectator, for up to three minutes.
 *
 * <ul>
 * <li><b>Unseen.</b> They are not sent to anyone else's game (see {@code ServerPlayerMixin}): nothing to draw, name, hit
 * or put on a minimap. Mobs lose them and can't take them as a target. A puff of shadow marks where they go and come
 * back. Players in spectator mode still see them.</li>
 * <li><b>Through blocks.</b> They fly and pass through blocks ({@code PlayerMixin} keeps their {@code noPhysics}), but
 * not bedrock or any other unbreakable block, nor blocks at least as blast resistant as obsidian
 * ({@code stopResistance}), nor blocks in claimed land or spawn protection, nor the world border or the bottom of the
 * world. Their own game stops them at those ({@link #resolve}); the server checks again, and puts them back if not.</li>
 * <li><b>Touching nothing.</b> They can't attack, break, place, open or use anything, pick anything up, use the crown's
 * other moves or switch its gem, and nothing can hurt them (bar the void and /kill).</li>
 * <li><b>Felt.</b> Anyone within {@code watchRadius} of them is told now and then that they feel watched, but not from
 * where.</li>
 * <li><b>Not mid-fight.</b> It can't be started while the escape lock is on: within {@code escapeLockSeconds} (three
 * minutes) of hitting or being hit by a player (see {@link CrownHelper#escapeLockLeft}).</li>
 * </ul>
 *
 * Pressing the key again steps out at once; otherwise it ends when time runs out, the crown comes off or stops giving
 * the move, the wearer dies, logs out or changes dimension. Stepping out inside blocks moves them to the nearest place
 * they fit, and in the air they float down. The cooldown starts then: {@code cooldowns.shadowstalk} after a moment in
 * the shadows, growing to {@code cooldownMaxSeconds} after a stay of the full length.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class Shadowstalk {
    private Shadowstalk() {}

    private static final ResourceLocation FLIGHT = HypercrownMod.id("shadowstalk_flight");
    /** The furthest a stay is moved in one step when it is checked against the blocks that stop it. */
    private static final double STEP = 0.4;
    /** How far from where a stay ends a place to stand is looked for. */
    private static final int SAFE_REACH = 8;
    /** How often someone near a player in the shadows is told they feel watched, in ticks. */
    private static final int WATCH_NOTICE_TICKS = 120;

    /** Why a stay in the shadows ended. */
    public enum End { CHOSEN, TIMED_OUT, LOST, LEFT, DIED }

    // ------------------------------------------------------------------ the local player (client only)

    /** Whether this game's own player is in the shadows, and until what game time (from {@link ShadowstalkPayload}). */
    public static volatile boolean localPhased;
    public static volatile long localEndsAt = -1;
    public static volatile int localTotal = 1;
    private static Vec3 localLastGood;

    /** The client's side of {@link ShadowstalkPayload}. */
    public static void receive(Player local, ShadowstalkPayload payload) {
        localPhased = payload.ticksLeft() > 0;
        localTotal = Math.max(1, payload.total());
        localEndsAt = localPhased && local != null ? local.level().getGameTime() + payload.ticksLeft() : -1;
        localLastGood = local == null ? null : local.position();
        if (!localPhased && local != null) local.noPhysics = local.isSpectator();
    }

    // ------------------------------------------------------------------ state

    /** Whether this player is in the shadows: on the server for anyone, on a client only for its own player. */
    public static boolean phased(Player player) {
        if (player instanceof ServerPlayer serverPlayer) return CrownHelper.data(serverPlayer).shadowstalkStart >= 0;
        return localPhased && player.isLocalPlayer();
    }

    /** Ticks left of this player's stay in the shadows (0 if they aren't in them). */
    public static long ticksLeft(ServerPlayer player) {
        CrownPlayerData data = CrownHelper.data(player);
        return data.shadowstalkStart < 0 ? 0 : Math.max(0, data.shadowstalkUntil - CrownHelper.serverTime(player));
    }

    /** How long a full stay lasts, in ticks. */
    public static int fullTicks() {
        return HypercrownConfig.SHADOWSTALK_SECONDS.get() * 20;
    }

    // ------------------------------------------------------------------ the move key

    /** The move key: steps into the shadows, or back out of them. Returns true if it did either. */
    public static boolean toggle(ServerPlayer player) {
        if (phased(player)) {
            // Not straight back out: a held key's own repeat would otherwise undo the step at once.
            if (CrownHelper.serverTime(player) - CrownHelper.data(player).shadowstalkStart < 10) return false;
            end(player, End.CHOSEN);
            return true;
        }
        CrownPlayerData data = CrownHelper.data(player);
        long now = CrownHelper.serverTime(player);
        long left = data.remaining(Ability.SHADOWSTALK, now);
        if (left > 0) {
            player.displayClientMessage(Component.translatable("message.hypercrown.shadowstalk.cooldown", clock(left)), true);
            return false;
        }
        if (CrownHelper.escapeLocked(player, Ability.SHADOWSTALK)) return false;
        if (player.isSleeping()) return false;
        start(player, now);
        return true;
    }

    /** Puts a player in the shadows now, whatever their cooldown. */
    public static void start(ServerPlayer player, long now) {
        CrownPlayerData data = CrownHelper.data(player);
        ServerLevel level = player.serverLevel();
        player.stopRiding();
        player.ejectPassengers();
        player.stopUsingItem();
        Vec3 from = player.position();
        puff(player, from.add(0, player.getBbHeight() * 0.5, 0), 0.6f); // the last anyone sees of them
        data.shadowstalkStart = now;
        data.shadowstalkUntil = now + fullTicks();
        data.shadowstalkEntry = from;
        data.shadowstalkLastGood = from;
        data.shadowstalkSaved = true;
        AttributeInstance flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight != null && !flight.hasModifier(FLIGHT))
            flight.addTransientModifier(new AttributeModifier(FLIGHT, 1, AttributeModifier.Operation.ADD_VALUE));
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.noPhysics = true;
        player.resetFallDistance();
        player.clearFire();
        // Whatever was hunting them loses them.
        for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(64), mob -> true)) {
            if (mob.getTarget() == player) mob.setTarget(null);
            if (mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                    && mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == player)
                mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        }
        retrack(player);
        sync(player);
        player.displayClientMessage(Component.translatable("message.hypercrown.shadowstalk.in", clock(fullTicks()))
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    /** Brings a player out of the shadows, starting the cooldown. Does nothing if they aren't in them. */
    public static void end(ServerPlayer player, End why) {
        CrownPlayerData data = CrownHelper.data(player);
        if (data.shadowstalkStart < 0) return;
        ServerLevel level = player.serverLevel();
        long now = CrownHelper.serverTime(player);
        long stayed = Math.max(0, now - data.shadowstalkStart);
        Vec3 entry = data.shadowstalkEntry;
        data.shadowstalkStart = -1;
        data.shadowstalkUntil = -1;
        data.shadowstalkSaved = false;
        data.shadowstalkEntry = null;
        data.shadowstalkLastGood = null;
        AttributeInstance flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight != null) flight.removeModifier(FLIGHT);
        if (!player.mayFly()) player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.noPhysics = player.isSpectator();
        if (why != End.DIED) {
            bringOut(player, entry);
            boolean grounded = !level.noCollision(player, player.getBoundingBox().move(0, -0.3, 0));
            if (!grounded && !player.mayFly())
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, false, true));
        }
        player.resetFallDistance();
        data.startCooldown(Ability.SHADOWSTALK, now, cooldownAfter(player, stayed));
        retrack(player);
        puff(player, player.position().add(0, player.getBbHeight() * 0.5, 0), 1.2f);
        sync(player);
        ModNetwork.syncTo(player);
        if (why != End.LEFT && why != End.DIED)
            player.displayClientMessage(Component.translatable("message.hypercrown.shadowstalk.out." + why.name().toLowerCase(Locale.ROOT))
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    /** The cooldown after a stay of {@code stayed} ticks: from the shortest to the longest, by how much of a full stay it was. */
    public static int cooldownAfter(ServerPlayer player, long stayed) {
        int shortest = HypercrownConfig.cooldownTicks(Ability.SHADOWSTALK);
        int longest = Math.max(shortest, HypercrownConfig.SHADOWSTALK_COOLDOWN_MAX.get() * 20);
        double share = Mth.clamp(stayed / (double) fullTicks(), 0, 1);
        return ActiveAbilities.cooldown(player, Ability.SHADOWSTALK, (int) Math.round(Mth.lerp(share, shortest, longest)));
    }

    // ------------------------------------------------------------------ what stops them

    /** Whether a block stops a player in the shadows wherever it is: unbreakable, or at least {@code stopResistance} blast resistant. */
    public static boolean unpassable(Level level, BlockPos pos, BlockState state) {
        return state.getDestroySpeed(level, pos) < 0 || state.getBlock().getExplosionResistance() >= HypercrownConfig.SHADOWSTALK_STOP_RESISTANCE.get();
    }

    /**
     * Whether a player in the shadows can't be in {@code box}: below the world, past its border, or overlapping a block
     * that stops them ({@link #unpassable}, or any solid block where {@code protection} doesn't allow changes).
     */
    public static boolean blocked(Player player, AABB box, @Nullable GemProtection protection) {
        Level level = player.level();
        if (box.minY < level.getMinBuildHeight() || !level.getWorldBorder().isWithinBounds(box)) return true;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x0 = Mth.floor(box.minX + 1e-7), x1 = Mth.floor(box.maxX - 1e-7);
        int y0 = Mth.floor(box.minY + 1e-7), y1 = Mth.floor(box.maxY - 1e-7);
        int z0 = Mth.floor(box.minZ + 1e-7), z1 = Mth.floor(box.maxZ - 1e-7);
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++) {
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()) continue;
                    if (!unpassable(level, pos, state) && (protection == null || protection.allows(pos, 0))) continue;
                    VoxelShape shape = state.getCollisionShape(level, pos);
                    if (shape.isEmpty()) continue;
                    for (AABB part : shape.toAabbs()) if (part.move(pos).intersects(box)) return true;
                }
        return false;
    }

    private static AABB boxAt(Player player, Vec3 at) {
        return player.getDimensions(player.getPose()).makeBoundingBox(at);
    }

    /**
     * How far a player in the shadows gets moving from {@code from} toward {@code to}: in short steps, each axis on its
     * own (so they slide along a wall that stops them instead of sticking to it), stopping at whatever blocks them. A
     * start that is itself blocked (a block placed on them) lets them go anywhere not blocked, so they are never stuck.
     */
    public static Vec3 resolve(Player player, Vec3 from, Vec3 to, @Nullable GemProtection protection) {
        if (!blocked(player, boxAt(player, to), protection)) return to;
        if (blocked(player, boxAt(player, from), protection)) return to;
        Vec3 travel = to.subtract(from);
        int steps = Math.max(1, (int) Math.ceil(travel.length() / STEP));
        Vec3 step = travel.scale(1.0 / steps);
        Vec3 at = from;
        for (int i = 0; i < steps; i++) {
            Vec3 x = at.add(step.x, 0, 0);
            if (!blocked(player, boxAt(player, x), protection)) at = x;
            Vec3 y = at.add(0, step.y, 0);
            if (!blocked(player, boxAt(player, y), protection)) at = y;
            Vec3 z = at.add(0, 0, step.z);
            if (!blocked(player, boxAt(player, z), protection)) at = z;
        }
        return at;
    }

    // ------------------------------------------------------------------ stepping out

    /** Whether a player can stand at {@code at}: room for them, inside the world and its border. */
    private static boolean fits(Player player, Vec3 at) {
        Level level = player.level();
        AABB box = player.getDimensions(Pose.STANDING).makeBoundingBox(at);
        return at.y >= level.getMinBuildHeight() && level.getWorldBorder().isWithinBounds(box) && level.noCollision(player, box);
    }

    /**
     * The nearest place within {@link #SAFE_REACH} blocks of {@code around} where a player fits, standing on something if
     * any such place is that close, or null if there is none.
     */
    public static @Nullable Vec3 safeSpot(Player player, Vec3 around) {
        BlockPos base = BlockPos.containing(around);
        Vec3 loose = null;
        double looseScore = Double.MAX_VALUE;
        for (int r = 0; r <= SAFE_REACH; r++) {
            Vec3 grounded = null;
            double groundedScore = Double.MAX_VALUE;
            for (int dx = -r; dx <= r; dx++)
                for (int dy = -r; dy <= r; dy++)
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) != r) continue;
                        Vec3 at = Vec3.atBottomCenterOf(base.offset(dx, dy, dz));
                        if (!fits(player, at)) continue;
                        // Up is a little nearer than down: out of a wall, onto it, before into the cave below.
                        double score = at.distanceToSqr(around) + (dy < 0 ? 2 : 0);
                        boolean ground = !player.level().noCollision(player, player.getDimensions(Pose.STANDING).makeBoundingBox(at).move(0, -0.3, 0));
                        if (ground && score < groundedScore) {
                            grounded = at;
                            groundedScore = score;
                        }
                        if (score < looseScore) {
                            loose = at;
                            looseScore = score;
                        }
                    }
            if (grounded != null) return grounded;
        }
        return loose;
    }

    /** Moves a player who has just stepped out of the shadows to a place they fit, if they don't where they are. */
    private static void bringOut(ServerPlayer player, @Nullable Vec3 entry) {
        if (fits(player, player.position())) return;
        Vec3 spot = safeSpot(player, player.position());
        if (spot == null && entry != null && fits(player, entry)) spot = entry;
        if (spot == null)
            spot = Vec3.atBottomCenterOf(player.serverLevel().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, player.blockPosition()));
        player.teleportTo(spot.x, spot.y, spot.z);
    }

    // ------------------------------------------------------------------ the server's side, each tick

    private record Guard(GemProtection protection, long until) {}

    /** Each player's protection answers, kept two seconds so a claim mod is asked once a chunk, not every tick. */
    private static final Map<UUID, Guard> GUARDS = new HashMap<>();

    private static GemProtection protection(ServerPlayer player, long now) {
        Guard guard = GUARDS.get(player.getUUID());
        if (guard == null || guard.until <= now || guard.protection == null) {
            guard = new Guard(new GemProtection(player.serverLevel(), player), now + 40);
            GUARDS.put(player.getUUID(), guard);
        }
        return guard.protection;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player entity = event.getEntity();
        if (entity.level().isClientSide) {
            clientTick(entity);
            return;
        }
        if (!(entity instanceof ServerPlayer player) || !phased(player)) return;
        CrownPlayerData data = CrownHelper.data(player);
        long now = CrownHelper.serverTime(player);
        if (now >= data.shadowstalkUntil) {
            end(player, End.TIMED_OUT);
            return;
        }
        if (!player.isAlive() || !CrownHelper.has(player, Ability.SHADOWSTALK)) {
            end(player, End.LOST);
            return;
        }
        if (!player.getAbilities().flying) {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }
        player.resetFallDistance();
        player.clearFire();
        Vec3 last = data.shadowstalkLastGood == null ? player.position() : data.shadowstalkLastGood;
        Vec3 allowed = resolve(player, last, player.position(), protection(player, now));
        if (allowed.distanceToSqr(player.position()) > 1e-6) {
            player.connection.teleport(allowed.x, allowed.y, allowed.z, player.getYRot(), player.getXRot());
            player.setDeltaMovement(Vec3.ZERO);
        }
        data.shadowstalkLastGood = allowed;
        if (now % 10 == 0) watch(player, now, player.serverLevel().players());
        long left = data.shadowstalkUntil - now;
        if (left == 200) player.displayClientMessage(Component.translatable("message.hypercrown.shadowstalk.fading", 10)
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    /** Players near someone in the shadows feel watched now and then, without learning where from. */
    private static void watch(ServerPlayer stalker, long now, Iterable<ServerPlayer> players) {
        int radius = HypercrownConfig.SHADOWSTALK_WATCH_RADIUS.get();
        if (radius <= 0) return;
        for (ServerPlayer other : players) {
            if (other == stalker || other.isSpectator() || phased(other) || other.distanceToSqr(stalker) > (double) radius * radius) continue;
            CrownPlayerData data = CrownHelper.data(other);
            if (now - data.watchedNoticeAt < WATCH_NOTICE_TICKS && data.watchedNoticeAt <= now) continue;
            data.watchedNoticeAt = now;
            other.displayClientMessage(Component.translatable("message.hypercrown.shadowstalk.watched")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC), true);
            other.playNotifySound(SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.55f, 0.6f);
        }
    }

    /** Whether this player was told just now that someone is watching them (for tests). */
    public static boolean toldWatched(ServerPlayer player) {
        return CrownHelper.data(player).watchedNoticeAt == CrownHelper.serverTime(player);
    }

    /** Runs one watch check for a stalker now, among these players (for tests: the tick checks every half second, among the level's players). */
    public static void watchNow(ServerPlayer stalker, Iterable<ServerPlayer> players) {
        watch(stalker, CrownHelper.serverTime(stalker), players);
    }

    /** The client's own player in the shadows: keeps flying, and is stopped where the server would stop them. */
    private static void clientTick(Player player) {
        if (!player.isLocalPlayer()) return;
        if (!localPhased) {
            localLastGood = null;
            return;
        }
        player.getAbilities().flying = true;
        player.resetFallDistance();
        Vec3 last = localLastGood == null ? player.position() : localLastGood;
        Vec3 allowed = resolve(player, last, player.position(), null);
        Vec3 tried = player.position();
        if (allowed.distanceToSqr(tried) > 1e-6) {
            // Stopped along an axis: no more speed that way (so they don't keep pressing into it).
            Vec3 motion = player.getDeltaMovement();
            player.setPos(allowed.x, allowed.y, allowed.z);
            player.setDeltaMovement(allowed.x != tried.x ? 0 : motion.x, allowed.y != tried.y ? 0 : motion.y, allowed.z != tried.z ? 0 : motion.z);
        }
        localLastGood = allowed;
    }

    // ------------------------------------------------------------------ touching nothing

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!phased(event.getEntity())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!phased(event.getEntity())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteractEntity(PlayerInteractEvent.EntityInteract event) {
        if (!phased(event.getEntity())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteractEntityAt(PlayerInteractEvent.EntityInteractSpecific event) {
        if (!phased(event.getEntity())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (phased(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(AttackEntityEvent event) {
        if (phased(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (phased(event.getPlayer())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player player && phased(player)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        if (phased(event.getPlayer())) event.setCanPickup(TriState.FALSE);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPickupXp(PlayerXpEvent.PickupXp event) {
        if (phased(event.getEntity())) event.setCanceled(true);
    }

    /** Nothing hurts a player in the shadows but the void and /kill. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player && phased(player) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY))
            event.setCanceled(true);
    }

    /** Shots pass through where they are. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof Player player && phased(player))
            event.setCanceled(true);
    }

    /** Blasts don't push them about. */
    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedEntities().removeIf(entity -> entity instanceof Player player && phased(player));
    }

    /** Mobs can't take them as a target. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof Player player && phased(player)) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ endings

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) end(player, End.DIED);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player, End.LEFT);
            GUARDS.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) end(player, End.LOST);
    }

    /** A player who was in the shadows when the server last stopped (a crash) is brought out of any wall they were left in. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CrownPlayerData data = CrownHelper.data(player);
        if (data.shadowstalkSaved && data.shadowstalkStart < 0) {
            bringOut(player, data.shadowstalkEntry);
            data.shadowstalkSaved = false;
            data.shadowstalkEntry = null;
            sync(player); // a game left thinking it was in the shadows is told otherwise
        }
    }

    // ------------------------------------------------------------------ helpers

    /** Sends the stay's state to the player's own game (no one else's). */
    private static void sync(ServerPlayer player) {
        // Only to a game that can take it (one without the mod's channels, or a test's mock player, can't).
        if (player instanceof FakePlayer || player.connection == null || player.connection.getConnection().channel() == null
                || !player.connection.hasChannel(ShadowstalkPayload.TYPE)) return;
        PacketDistributor.sendToPlayer(player, new ShadowstalkPayload((int) Math.min(Integer.MAX_VALUE, ticksLeft(player)), fullTicks()));
    }

    /** Re-asks, at once, who may see the player (see ServerPlayerMixin), so they vanish or appear without waiting to move. */
    private static void retrack(ServerPlayer player) {
        if (player instanceof FakePlayer || !player.serverLevel().players().contains(player)) return;
        player.serverLevel().getChunkSource().chunkMap.move(player);
    }

    /** A puff of shadow and its sound, seen and heard by those nearby (the shadow isn't drawn in its own wearer's eyes). */
    private static void puff(ServerPlayer wearer, Vec3 at, float pitch) {
        ServerLevel level = wearer.serverLevel();
        for (ServerPlayer viewer : level.players()) {
            if (viewer == wearer || viewer.distanceToSqr(at) > 64 * 64) continue;
            level.sendParticles(viewer, ParticleTypes.SQUID_INK, false, at.x, at.y, at.z, 26, 0.35, 0.6, 0.35, 0.04);
            level.sendParticles(viewer, ParticleTypes.REVERSE_PORTAL, false, at.x, at.y, at.z, 40, 0.4, 0.7, 0.4, 0.06);
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.9f, pitch);
    }

    /** Ticks as m:ss. */
    public static String clock(long ticks) {
        long seconds = (ticks + 19) / 20;
        if (seconds >= 3600) return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
