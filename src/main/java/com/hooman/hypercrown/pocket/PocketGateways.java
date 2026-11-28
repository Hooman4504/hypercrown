package com.hooman.hypercrown.pocket;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.ability.Shadowstalk;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.GemProtection;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pocket Dimension, the Void Emerald's third move (G while the crown is switched to it). Space warps open in front of
 * the wearer into a gateway to their own pocket dimension ({@link PocketDimension}): a floor big enough for a whole base,
 * theirs for good. For {@code tuning.pocketDimension.gatewaySeconds} anything may go through it: players, creatures,
 * dropped items and experience, boats and minecarts with whoever rides them; not bosses, the crown itself or the dragon
 * egg, nor anyone held by the escape lock. Pressing the key again closes it early. Only the owner opens one, so no one
 * gets in by themselves.
 *
 * <p>Inside, the pocket's way out is always open. Each who goes through it comes out where they went in (just in front
 * of the gateway, facing away from it), or at their spawn point if that place is now blocked or unsafe. What strays
 * past a pocket's walls is brought back to its middle. Beds and respawn anchors don't work there, and no blocks are set
 * outside the walls or in the way out.</p>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class PocketGateways {
    private PocketGateways() {}

    /** Ticks after going through a gateway before anything can go through one again. */
    public static final int TRAVEL_COOLDOWN = 60;
    /** How long a gateway takes to close, drawn after its time is up. */
    public static final int CLOSE_TICKS = 14;
    /** A press this soon after opening doesn't close it (a double press). */
    private static final int CLOSE_GRACE = 10;
    private static final String RETURN = HypercrownMod.MODID + ".pocketReturn";
    private static final Map<UUID, Gate> OPEN = new HashMap<>();

    /** An open gateway into its owner's pocket. */
    public static final class Gate {
        final UUID owner;
        final ServerLevel level;
        final Vec3 middle, facing;
        final int cell, visual;
        final long opened, closes;
        final AABB box;

        Gate(UUID owner, ServerLevel level, Vec3 middle, Vec3 facing, int cell, int visual, long opened, long closes) {
            this.owner = owner;
            this.level = level;
            this.middle = middle;
            this.facing = facing;
            this.cell = cell;
            this.visual = visual;
            this.opened = opened;
            this.closes = closes;
            this.box = PocketDimension.gateBox(middle, facing);
        }

        public Vec3 middle() { return middle; }
        public ServerLevel level() { return level; }
        public int cell() { return cell; }
    }

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    public static @Nullable Gate openFor(UUID owner) {
        return OPEN.get(owner);
    }

    /** How long gateways stay open, in ticks. */
    public static int openTicks() {
        return HypercrownConfig.POCKET_GATEWAY_SECONDS.get() * 20;
    }

    private static void tell(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.hypercrown.pocket." + key, args), true);
    }

    // ------------------------------------------------------------------ the move key

    /**
     * The move key: opens a gateway in front of the wearer, or closes the one they have open. Returns true only when one
     * opened (the cooldown starts then).
     */
    public static boolean use(ServerPlayer p, long cooldownLeft) {
        MinecraftServer server = p.getServer();
        long now = now(server);
        Gate open = OPEN.get(p.getUUID());
        if (open != null) {
            if (now - open.opened >= CLOSE_GRACE) {
                close(open, p);
                tell(p, "closed");
            }
            return false;
        }
        if (PocketDimension.is(p.level())) {
            tell(p, "inside");
            return false;
        }
        if (cooldownLeft > 0) {
            p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                    Component.translatable(Ability.POCKET_DIMENSION.langKey()), com.hooman.hypercrown.ability.CrownHelper.timeLeft(cooldownLeft)), true);
            return false;
        }
        if (CrownHelper.escapeLocked(p, Ability.POCKET_DIMENSION)) return false;
        if (server.getLevel(PocketDimension.key()) == null) {
            tell(p, "missing");
            return false;
        }
        Vec3 facing = flatLook(p);
        Vec3 middle = place(p, facing);
        if (middle == null) {
            tell(p, "no_room");
            return false;
        }
        ServerLevel level = p.serverLevel();
        GemProtection.Verdict verdict = GemProtection.startVerdict(p, level, middle, 2);
        if (verdict != GemProtection.Verdict.ALLOWED) {
            tell(p, verdict == GemProtection.Verdict.SPAWN ? "spawn_protected" : "claim_protected");
            return false;
        }
        int cell = PocketData.get(server).cellFor(p.getUUID());
        int ticks = openTicks();
        int visual = CrownVisuals.send(p, Ability.POCKET_DIMENSION, CrownVisuals.MODE_POCKET_GATE, middle, facing,
                (float) PocketDimension.GATE_HALF_HEIGHT, ticks + CLOSE_TICKS, 0f, ticks);
        OPEN.put(p.getUUID(), new Gate(p.getUUID(), level, middle, facing, cell, visual, now, now + ticks));
        level.playSound(null, BlockPos.containing(middle), SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 0.5f, 1.6f);
        level.playSound(null, BlockPos.containing(middle), SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 1.2f, 0.6f);
        level.playSound(null, BlockPos.containing(middle), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 0.6f, 1.8f);
        tell(p, "opened", ticks / 20);
        return true;
    }

    private static Vec3 flatLook(ServerPlayer p) {
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-4) flat = Vec3.directionFromRotation(0, p.getYRot());
        return flat.normalize();
    }

    /** Where a gateway opens: a couple of blocks in front of the wearer, standing on their level (or a little higher, or nearer, for room). */
    private static @Nullable Vec3 place(ServerPlayer p, Vec3 facing) {
        ServerLevel level = p.serverLevel();
        for (double ahead : new double[]{2.5, 2.0, 1.6}) {
            for (int up = 0; up <= 2; up++) {
                Vec3 middle = p.position().add(facing.scale(ahead)).add(0, up + PocketDimension.GATE_HALF_HEIGHT + 0.05, 0);
                if (level.noCollision(PocketDimension.gateBox(middle, facing))) return middle;
            }
        }
        return null;
    }

    /** Closes a gateway now (early, so its closing is drawn now too). */
    private static void close(Gate gate, @Nullable ServerPlayer owner) {
        OPEN.remove(gate.owner, gate);
        GemVisuals.end(gate.level, gate.visual);
        if (owner != null)
            CrownVisuals.send(gate.level, owner, com.hooman.hypercrown.gem.CatastropheGem.VOID_EMERALD, CrownVisuals.MODE_POCKET_GATE, gate.middle,
                    gate.facing, (float) PocketDimension.GATE_HALF_HEIGHT, CLOSE_TICKS, 1f, 0f);
        closingSound(gate.level, gate.middle);
    }

    private static void closingSound(ServerLevel level, Vec3 at) {
        level.playSound(null, BlockPos.containing(at), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1f, 1.4f);
        level.playSound(null, BlockPos.containing(at), SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 0.8f, 0.5f);
    }

    // ------------------------------------------------------------------ each tick

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) tick(level);
    }

    /** A level's tick: its open gateways (closing those whose time is up), and in the pocket dimension, the ways out. */
    public static void tick(ServerLevel level) {
        long now = now(level.getServer());
        for (Gate gate : new ArrayList<>(OPEN.values())) {
            if (gate.level != level) continue;
            if (now >= gate.closes) {
                OPEN.remove(gate.owner, gate); // its closing is drawn as part of its own visual
                closingSound(level, gate.middle);
                continue;
            }
            if ((now - gate.opened) % 40 == 20)
                level.playSound(null, BlockPos.containing(gate.middle), SoundEvents.PORTAL_AMBIENT, SoundSource.PLAYERS, 0.35f, 1.5f);
            for (Entity entity : level.getEntities((Entity) null, gate.box, PocketGateways::canTravel)) goIn(entity, gate);
        }
        if (PocketDimension.is(level)) pocketTick(level, now);
    }

    /** In the pocket dimension: each occupied pocket's way out, and anything that has strayed past its walls. */
    private static void pocketTick(ServerLevel level, long now) {
        // Every pocket with anything in it (anything loaded: a creature left alone in a pocket goes out just the same).
        Set<Integer> cells = new HashSet<>();
        for (Entity entity : level.getAllEntities()) cells.add(PocketDimension.cellAt(entity.getX()));
        for (int cell : cells) {
            AABB box = PocketDimension.gateBox(PocketDimension.exit(cell), PocketDimension.EXIT_FACING);
            for (Entity entity : level.getEntities((Entity) null, box, PocketGateways::canTravel)) goOut(entity);
            if (now % 40 == 0 && !level.players().isEmpty())
                level.playSound(null, BlockPos.containing(PocketDimension.exit(cell)), SoundEvents.PORTAL_AMBIENT, SoundSource.AMBIENT, 0.2f, 1.6f);
        }
        if (now % 10 == 0) bringBack(level);
    }

    /** Brings whatever has strayed past its pocket's walls back to the pocket's middle (shots are just gone). */
    public static void bringBack(ServerLevel level) {
        List<Entity> strays = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity.isPassenger() || entity.isRemoved()) continue;
            if (!PocketDimension.within(entity.getX(), entity.getZ(), PocketDimension.cellAt(entity.getX()))) strays.add(entity);
        }
        for (Entity entity : strays) {
            if (entity instanceof Projectile) { entity.discard(); continue; }
            Vec3 to = arrival(level, PocketDimension.cellAt(entity.getX()), entity, false);
            entity.teleportTo(to.x, to.y, to.z);
            entity.setDeltaMovement(Vec3.ZERO);
            entity.resetFallDistance();
        }
    }

    // ------------------------------------------------------------------ who may go through

    /** Whether something touching a gateway goes through it (with everything riding it). */
    static boolean canTravel(Entity entity) {
        if (!entity.isAlive() || entity.isRemoved() || entity.isSpectator() || entity.isPassenger() || entity.isOnPortalCooldown()) return false;
        if (!allowed(entity)) return false;
        for (Entity rider : entity.getIndirectPassengers()) if (!allowed(rider)) return false;
        return true;
    }

    private static boolean allowed(Entity entity) {
        if (entity.getType().is(Tags.EntityTypes.TELEPORTING_NOT_SUPPORTED)) return false;
        if (entity instanceof Player player) {
            if (player.isSpectator() || Shadowstalk.phased(player)) return false;
            if (player instanceof ServerPlayer server && CrownHelper.escapeLockLeft(server) > 0) {
                if (server.tickCount % 20 == 0) CrownHelper.escapeLocked(server, Ability.POCKET_DIMENSION);
                return false;
            }
            return true;
        }
        if (entity instanceof LivingEntity living) return !GemTargeting.isBoss(living);
        if (entity instanceof ItemEntity item) return !CrownHelper.isCrown(item.getItem()) && !item.getItem().is(Items.DRAGON_EGG);
        return entity instanceof ExperienceOrb || entity instanceof VehicleEntity;
    }

    // ------------------------------------------------------------------ going in and out

    /** Through an open gateway, into its owner's pocket: where it was is kept, to come back out to. */
    private static void goIn(Entity entity, Gate gate) {
        ServerLevel pocket = gate.level.getServer().getLevel(PocketDimension.key());
        if (pocket == null) return;
        // It comes back out just in front of the gateway, on the side it went in from, facing away from it.
        double side = entity.position().subtract(gate.middle).dot(gate.facing) >= 0 ? 1 : -1;
        Vec3 away = gate.facing.scale(side);
        Vec3 back = new Vec3(gate.middle.x, entity.getY(), gate.middle.z).add(away.scale(1.2 + entity.getBbWidth() / 2));
        CompoundTag tag = new CompoundTag();
        tag.putString("dim", gate.level.dimension().location().toString());
        tag.putDouble("x", back.x);
        tag.putDouble("y", back.y);
        tag.putDouble("z", back.z);
        tag.putFloat("yaw", (float) (Mth.atan2(away.z, away.x) * Mth.RAD_TO_DEG) - 90f);
        remember(entity, tag);
        Vec3 from = entity.position().add(0, entity.getBbHeight() / 2, 0);
        Vec3 to = arrival(pocket, gate.cell, entity, !(entity instanceof Player));
        Entity moved = travel(entity, pocket, to, 0f);
        if (moved == null) return;
        burst(gate.level, from);
        burst(pocket, to.add(0, moved.getBbHeight() / 2, 0));
        if (moved instanceof ServerPlayer player) {
            UUID owner = PocketData.get(player.getServer()).ownerOf(gate.cell);
            if (player.getUUID().equals(owner)) tell(player, "yours");
            else {
                tell(player, "theirs", ownerName(player.getServer(), owner));
                ServerPlayer host = owner == null ? null : player.getServer().getPlayerList().getPlayer(owner);
                if (host != null) tell(host, "guest", player.getDisplayName());
            }
        }
    }

    /** Through a pocket's way out: back where it went in, or to its spawn point if that place is gone. */
    static void goOut(Entity entity) {
        MinecraftServer server = entity.getServer();
        if (server == null) return;
        CompoundTag tag = entity.getPersistentData().getCompound(RETURN);
        ServerLevel level = null;
        Vec3 to = null;
        float yaw = entity.getYRot();
        if (tag.contains("dim")) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("dim"));
            level = id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
            to = new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
            yaw = tag.getFloat("yaw");
        }
        boolean lost = level == null || PocketDimension.is(level) || !safe(level, entity, to);
        if (lost) {
            DimensionTransition spawn = entity instanceof ServerPlayer player
                    ? player.findRespawnPositionAndUseSpawnBlock(true, DimensionTransition.DO_NOTHING)
                    : new DimensionTransition(server.overworld(), entity, DimensionTransition.DO_NOTHING);
            if (PocketDimension.is(spawn.newLevel())) spawn = new DimensionTransition(server.overworld(), entity, DimensionTransition.DO_NOTHING);
            level = spawn.newLevel();
            to = spawn.pos();
            yaw = spawn.yRot();
        }
        Vec3 from = entity.position().add(0, entity.getBbHeight() / 2, 0);
        ServerLevel pocket = (ServerLevel) entity.level();
        Entity moved = travel(entity, level, to, yaw);
        if (moved == null) return;
        forget(moved);
        if (lost && tag.contains("dim") && moved instanceof ServerPlayer player) tell(player, "lost_way");
        burst(pocket, from);
        burst(level, to.add(0, moved.getBbHeight() / 2, 0));
    }

    /**
     * Sends something (and what rides it) to another place, and keeps it from going straight back through. Anything but
     * a player waits (returns null) until the far side is fully loaded and running: something put into a chunk that is
     * only loaded would sit there frozen, out of reach, until a player came by. It is held there for a while after.
     */
    private static @Nullable Entity travel(Entity entity, ServerLevel level, Vec3 to, float yaw) {
        BlockPos at = BlockPos.containing(to);
        if (!(entity instanceof ServerPlayer) && !level.isPositionEntityTicking(at)) {
            level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.PORTAL, new net.minecraft.world.level.ChunkPos(at), 3, at);
            return null;
        }
        level.getChunk(SectionPos.blockToSectionCoord(to.x), SectionPos.blockToSectionCoord(to.z));
        List<Entity> riders = new ArrayList<>();
        entity.getIndirectPassengers().forEach(riders::add);
        Entity moved;
        if (entity instanceof ServerPlayer player) {
            player.teleportTo(level, to.x, to.y, to.z, yaw, player.getXRot());
            moved = player;
        } else {
            moved = entity.changeDimension(new DimensionTransition(level, to, Vec3.ZERO, yaw, entity.getXRot(), DimensionTransition.PLACE_PORTAL_TICKET));
        }
        if (moved == null) return null;
        moved.setPortalCooldown(TRAVEL_COOLDOWN);
        moved.resetFallDistance();
        for (Entity rider : moved.getIndirectPassengers()) rider.setPortalCooldown(TRAVEL_COOLDOWN);
        for (Entity rider : riders) if (rider instanceof ServerPlayer player) player.setPortalCooldown(TRAVEL_COOLDOWN);
        return moved;
    }

    private static void remember(Entity entity, CompoundTag tag) {
        entity.getPersistentData().put(RETURN, tag.copy());
        for (Entity rider : entity.getIndirectPassengers()) rider.getPersistentData().put(RETURN, tag.copy());
    }

    private static void forget(Entity entity) {
        entity.getPersistentData().remove(RETURN);
        for (Entity rider : entity.getIndirectPassengers()) rider.getPersistentData().remove(RETURN);
    }

    /** Whether something can come back out at a place: inside the world, with room for it, and no lava or fire there. */
    private static boolean safe(ServerLevel level, Entity entity, @Nullable Vec3 at) {
        if (at == null || !level.getWorldBorder().isWithinBounds(BlockPos.containing(at))) return false;
        if (at.y < level.getMinBuildHeight() || at.y > level.getMaxBuildHeight()) return false;
        level.getChunk(SectionPos.blockToSectionCoord(at.x), SectionPos.blockToSectionCoord(at.z));
        AABB box = entity.getDimensions(entity.getPose()).makeBoundingBox(at);
        if (!level.noCollision(entity, box)) return false;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY - 1, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            BlockState state = level.getBlockState(pos);
            if (state.getFluidState().is(FluidTags.LAVA) || (pos.getY() >= box.minY && state.is(net.minecraft.tags.BlockTags.FIRE))) return false;
        }
        return true;
    }

    /**
     * Where something arrives in a pocket: the arrival spot (creatures and things a little scattered about it), or, if
     * something has been built there, the first place above it with room.
     */
    private static Vec3 arrival(ServerLevel pocket, int cell, Entity entity, boolean scatter) {
        Vec3 base = PocketDimension.arrival(cell);
        if (scatter) base = base.add((pocket.getRandom().nextDouble() - 0.5) * 2.4, 0, pocket.getRandom().nextDouble() * 1.2);
        pocket.getChunk(SectionPos.blockToSectionCoord(base.x), SectionPos.blockToSectionCoord(base.z));
        for (int up = 0; up < pocket.getMaxBuildHeight() - PocketDimension.FLOOR - 2; up++) {
            Vec3 at = base.add(0, up, 0);
            if (pocket.noCollision(entity, entity.getDimensions(entity.getPose()).makeBoundingBox(at))) return at;
        }
        return base.add(0, pocket.getMaxBuildHeight() - PocketDimension.FLOOR - 2, 0);
    }

    private static Component ownerName(MinecraftServer server, @Nullable UUID owner) {
        if (owner == null) return Component.translatable("message.hypercrown.pocket.someone");
        ServerPlayer online = server.getPlayerList().getPlayer(owner);
        if (online != null) return online.getDisplayName();
        var profile = server.getProfileCache() == null ? null : server.getProfileCache().get(owner).orElse(null);
        return profile != null ? Component.literal(profile.getName()) : Component.translatable("message.hypercrown.pocket.someone");
    }

    private static void burst(ServerLevel level, Vec3 at) {
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, 30, 0.4, 0.7, 0.4, 0.06);
        level.sendParticles(ParticleTypes.PORTAL, at.x, at.y, at.z, 24, 0.3, 0.6, 0.3, 0.5);
        level.playSound(null, BlockPos.containing(at), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 0.7f);
    }

    // ------------------------------------------------------------------ house rules in a pocket

    /** Nothing sleeps in a pocket, and no respawn anchor works there (nor blows up the base). */
    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!PocketDimension.is(event.getLevel())) return;
        BlockState state = event.getLevel().getBlockState(event.getPos());
        String refusal = null;
        if (state.getBlock() instanceof BedBlock) refusal = "no_sleep";
        else if (state.getBlock() instanceof RespawnAnchorBlock && state.getValue(RespawnAnchorBlock.CHARGE) > 0
                && !(event.getItemStack().is(Items.GLOWSTONE) && state.getValue(RespawnAnchorBlock.CHARGE) < RespawnAnchorBlock.MAX_CHARGES))
            refusal = "no_anchor";
        if (refusal == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
        if (event.getEntity() instanceof ServerPlayer player) tell(player, refusal);
    }

    /** No blocks outside a pocket's walls, nor in its way out. */
    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof Level level) || !PocketDimension.is(level)) return;
        BlockPos pos = event.getPos();
        int cell = PocketDimension.cellAt(pos.getX() + 0.5);
        AABB block = new AABB(pos);
        boolean outside = !PocketDimension.within(block, cell);
        boolean inWayOut = PocketDimension.gateBox(PocketDimension.exit(cell), PocketDimension.EXIT_FACING).inflate(0.4).intersects(block);
        if (!outside && !inWayOut) return;
        event.setCanceled(true);
        if (event.getEntity() instanceof ServerPlayer player) tell(player, outside ? "past_wall" : "in_way_out");
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        OPEN.clear();
    }

    /** Whether a player stands in their own pocket (for moves that may only be used there by its owner). */
    public static boolean inOwnPocket(ServerPlayer player) {
        return PocketDimension.is(player.level())
                && PocketData.get(player.getServer()).cellOf(player.getUUID()) == PocketDimension.cellAt(player.getX());
    }
}
