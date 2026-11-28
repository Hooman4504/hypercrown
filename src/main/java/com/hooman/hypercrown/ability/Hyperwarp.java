package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.network.HyperwarpPayload;
import com.hooman.hypercrown.pocket.PocketDimension;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Hyperwarp, the Void Emerald's fourth move and an ultimate (J while the crown is switched to it): a warp to anywhere
 * picked on the crown's map, as long as it is no further out from the middle of the world than {@code tuning.hyperwarp.limit}
 * (10,000 blocks) along X and along Z. Space cracks about the wearer for three seconds, holding them still, while the far
 * end loads; then it shatters, shards of reality flying out at both ends, and they are there. It lands them on the ground
 * where they chose (or at the height they typed, if there is room), never inside blocks, in lava or fire, or over the
 * void: on the nearest safe place within {@link CrownTuning#WARP_NUDGE} blocks, or not at all.
 *
 * <p>A height typed with nothing under it lands them in the open air, as long as there is safe ground (or water)
 * somewhere below: they float down (Slow Falling until they land). A grand warp, one at least
 * {@link CrownTuning#WARP_GRAND_DISTANCE} blocks long arriving high in open air, takes longer: space cracks at the far end
 * too, spreading from a point in the sky with cracking heard far around, and when it shatters, shards fly out there and
 * a hole into the End opens, jagged glass about its edge, and they come out of it.</p>
 *
 * <p>Arriving, the shatter is heard {@link CrownTuning#WARP_HEARD} blocks off, everyone that close is told who has
 * arrived, and what is right about them is thrown back (not hurt). It works within the dimension its wearer is in, not
 * in the pocket dimension, and not while the escape lock is on; a fight starting during the cracking (a hit on, or by,
 * another player) stops it, as does the move key again. The cooldown (an hour, in real time) starts only when they warp.</p>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class Hyperwarp {
    private Hyperwarp() {}

    /** Keeps the far end loaded while space cracks. */
    public static final TicketType<ChunkPos> TICKET = TicketType.create("hypercrown_hyperwarp", Comparator.comparingLong(ChunkPos::toLong), 100);
    private static final ResourceLocation ROOT = HypercrownMod.id("hyperwarp_root");

    /** Warps still cracking, by who is warping. */
    private static final Map<UUID, Warp> WARPS = new HashMap<>();
    /** Who arrived in open air and is floating down. */
    private static final java.util.Set<UUID> FLOATING = new java.util.HashSet<>();
    /** How long a warp has to be to be a grand one: lowered by the screenshot harness to show one up close. */
    public static int grandDistance = CrownTuning.WARP_GRAND_DISTANCE;

    /** The nearest places first, out to {@link CrownTuning#WARP_NUDGE} blocks: where a landing is looked for. */
    private static final List<int[]> NEAREST = new ArrayList<>();

    static {
        int r = CrownTuning.WARP_NUDGE;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++)
                if (dx * dx + dz * dz <= r * r) NEAREST.add(new int[]{dx, dz});
        NEAREST.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
    }

    private static void tell(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.hypercrown.hyperwarp." + key, args), true);
    }

    /** How far out from the middle of the world it reaches, along X and along Z. */
    public static int limit() {
        return HypercrownConfig.HYPERWARP_LIMIT.get();
    }

    /** Whether a warp may go to (x, z): within the limit and the world border. */
    public static boolean inReach(ServerLevel level, int x, int z) {
        return Math.abs(x) <= limit() && Math.abs(z) <= limit() && level.getWorldBorder().isWithinBounds(new BlockPos(x, 0, z));
    }

    public static boolean warping(ServerPlayer p) {
        return WARPS.containsKey(p.getUUID());
    }

    /** Whether the map may open for it (and a warp start): not in the pocket dimension, not under the escape lock. */
    public static boolean canStart(ServerPlayer p) {
        if (PocketDimension.is(p.level())) {
            tell(p, "pocket");
            return false;
        }
        return !CrownHelper.escapeLocked(p, Ability.HYPERWARP);
    }

    /** The move key while space cracks: calls the warp off. Returns whether there was one. */
    public static boolean cancel(ServerPlayer p) {
        Warp warp = WARPS.remove(p.getUUID());
        if (warp == null) return false;
        warp.stop(p, "cancelled");
        return true;
    }

    /** Starts a warp to (x, z), at about {@code y} if one was typed, from the map. Returns whether it began. */
    public static boolean start(ServerPlayer p, int x, int z, @Nullable Integer y) {
        if (warping(p) || !canStart(p)) return false;
        ServerLevel level = p.serverLevel();
        if (!inReach(level, x, z)) {
            tell(p, "too_far", limit());
            return false;
        }
        if (y != null) y = Math.max(level.getMinBuildHeight() + 1, Math.min(level.getMaxBuildHeight() - 2, y));
        Warp warp = new Warp(p, x, z, y);
        WARPS.put(p.getUUID(), warp);
        warp.begin(p);
        return true;
    }

    // ------------------------------------------------------------------ where it lands

    /**
     * Where a warp to (x, z) lands: on the ground there (or as near {@code y} as there is room, if one was typed), or the
     * nearest such place within {@link CrownTuning#WARP_NUDGE} blocks; null if there is none, or the place isn't loaded.
     * The position is the block their feet are in.
     */
    public static @Nullable BlockPos landing(ServerLevel level, int x, int z, @Nullable Integer y) {
        for (int[] off : NEAREST) {
            int cx = x + off[0], cz = z + off[1];
            BlockPos column = new BlockPos(cx, 0, cz);
            if (!level.getWorldBorder().isWithinBounds(column)) continue;
            if (level.getChunkSource().getChunkNow(cx >> 4, cz >> 4) == null) continue;
            Integer found = y != null ? nearHeight(level, cx, cz, y) : ground(level, cx, cz);
            if (found != null) return new BlockPos(cx, found, cz);
        }
        return null;
    }

    /** The ground in a column: the top in the open, or the highest floor under a roof (the Nether's). */
    private static @Nullable Integer ground(ServerLevel level, int x, int z) {
        if (level.dimensionType().hasCeiling()) {
            int top = Math.min(level.getMaxBuildHeight() - 2, level.getMinBuildHeight() + level.dimensionType().logicalHeight() - 2);
            for (int y = top; y > level.getMinBuildHeight(); y--) if (standable(level, x, y, z)) return y;
            return null;
        }
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (top <= level.getMinBuildHeight()) return null; // nothing to stand on: the void
        return standable(level, x, top, z) ? top : null;
    }

    /** The place with room nearest a typed height in a column, up to 8 blocks above or below it. */
    private static @Nullable Integer nearHeight(ServerLevel level, int x, int z, int y) {
        for (int d = 0; d <= 8; d++) {
            if (room(level, x, y + d, z)) return y + d;
            if (d > 0 && room(level, x, y - d, z)) return y - d;
        }
        return null;
    }

    /**
     * Room for a player with their feet at (x, y, z), for a typed height: standing on something, or in open air (not in
     * water) over safe ground or water, to float down to.
     */
    public static boolean room(ServerLevel level, int x, int y, int z) {
        if (standable(level, x, y, z)) return true;
        if (y <= level.getMinBuildHeight() || y + 1 >= level.getMaxBuildHeight()) return false;
        BlockPos feet = new BlockPos(x, y, z), head = feet.above();
        BlockState f = level.getBlockState(feet), h = level.getBlockState(head);
        if (!clear(level, feet, f) || !clear(level, head, h) || !f.getFluidState().isEmpty() || !h.getFluidState().isEmpty()) return false;
        return airBelow(level, x, y, z) >= 0;
    }

    /**
     * How many blocks of air are under a player with their feet at (x, y, z) before safe ground or water (0 standing on
     * it); -1 over the void, or if what they would come down on is lava, fire or the like.
     */
    public static int airBelow(ServerLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int below = y - 1; below > level.getMinBuildHeight(); below--) {
            BlockState state = level.getBlockState(pos.set(x, below, z));
            if (state.getFluidState().is(FluidTags.LAVA) || harmful(state)) return -1;
            if (state.getFluidState().is(FluidTags.WATER) || !state.getCollisionShape(level, pos).isEmpty()) return y - 1 - below;
        }
        return -1;
    }

    /** Whether a warp of this length to this place is a grand one: long, and arriving high in open air. */
    public static boolean grand(ServerLevel level, BlockPos spot, double distance) {
        return distance >= grandDistance && airBelow(level, spot.getX(), spot.getY(), spot.getZ()) >= CrownTuning.WARP_GRAND_AIR;
    }

    /** Whether a player can stand with their feet at (x, y, z): room for them, something under them, nothing that burns. */
    public static boolean standable(ServerLevel level, int x, int y, int z) {
        if (y <= level.getMinBuildHeight() || y + 1 >= level.getMaxBuildHeight()) return false;
        BlockPos feet = new BlockPos(x, y, z), head = feet.above(), below = feet.below();
        BlockState f = level.getBlockState(feet), h = level.getBlockState(head), floor = level.getBlockState(below);
        if (!clear(level, feet, f) || !clear(level, head, h) || !h.getFluidState().isEmpty()) return false;
        if (harmful(floor) || floor.getFluidState().is(FluidTags.LAVA)) return false;
        // Water to land in is as good as ground; anything else has to be something to stand on.
        return floor.getFluidState().is(FluidTags.WATER) || !floor.getCollisionShape(level, below).isEmpty();
    }

    private static boolean clear(ServerLevel level, BlockPos pos, BlockState state) {
        return state.getCollisionShape(level, pos).isEmpty() && !state.getFluidState().is(FluidTags.LAVA) && !harmful(state);
    }

    private static boolean harmful(BlockState state) {
        return state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CAMPFIRE)
                || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.CACTUS) || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.COBWEB)
                || state.is(Blocks.POINTED_DRIPSTONE) || state.is(Blocks.LAVA_CAULDRON);
    }

    // ------------------------------------------------------------------ each tick

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (WARPS.isEmpty()) return;
        MinecraftServer server = event.getServer();
        for (Warp warp : new ArrayList<>(WARPS.values())) {
            ServerPlayer p = server.getPlayerList().getPlayer(warp.player);
            if (warp.tick(p)) WARPS.remove(warp.player, warp);
        }
    }

    /** For tests: runs a warp's cracking on to its end at once (as if the time had passed). */
    public static void finish(ServerPlayer p) {
        Warp warp = WARPS.get(p.getUUID());
        for (int i = 0; warp != null && i < 400 && WARPS.get(p.getUUID()) == warp; i++) {
            warp.age = Math.max(warp.age, warp.windup - 1);
            if (warp.tick(p)) WARPS.remove(p.getUUID(), warp);
        }
    }

    /** Whether a player is floating down after arriving in open air. */
    public static boolean floating(ServerPlayer p) {
        return FLOATING.contains(p.getUUID());
    }

    /** Someone floating down after arriving in open air stops once they land (or glide, or swim). */
    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (FLOATING.isEmpty() || !(event.getEntity() instanceof ServerPlayer p) || !FLOATING.contains(p.getUUID())) return;
        if (p.isAlive() && !p.onGround() && !p.isInWater() && !p.isFallFlying() && !p.getAbilities().flying) return;
        FLOATING.remove(p.getUUID());
        p.removeEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING);
    }

    /** One warp, from when space starts cracking to the shatter (or being called off). */
    private static final class Warp {
        final UUID player;
        final ServerLevel level;
        final int x, z;
        final @Nullable Integer y;
        final ChunkPos far;
        final long fightAt;
        int age, visual, rift;
        /** How long space cracks: longer for a grand warp. */
        int windup = CrownTuning.WARP_WINDUP_TICKS;
        /** Where it lands, once the far end has loaded; whether it is a grand warp; the far end's cracks' pattern. */
        @Nullable BlockPos spot;
        boolean grand;
        long seed;

        Warp(ServerPlayer p, int x, int z, @Nullable Integer y) {
            this.player = p.getUUID();
            this.level = p.serverLevel();
            this.x = x;
            this.z = z;
            this.y = y;
            this.far = new ChunkPos(x >> 4, z >> 4);
            this.fightAt = CrownHelper.data(p).lastPvpTick;
        }

        void begin(ServerPlayer p) {
            if (p.isPassenger()) p.stopRiding();
            root(p, true);
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
            load();
            int ticks = CrownTuning.WARP_WINDUP_TICKS;
            visual = CrownVisuals.send(p, Ability.HYPERWARP, CrownVisuals.MODE_WARP_CRACK, p.position(), null, 2.5f,
                    ticks + CrownTuning.WARP_LOAD_TICKS, (float) p.getId(), ticks);
            CrownHelper.send(p, new HyperwarpPayload(HyperwarpPayload.CRACKING, ticks));
            level.playSound(null, p.blockPosition(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1.4f, 0.55f);
            level.playSound(null, p.blockPosition(), SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 0.5f, 1.6f);
            tell(p, "cracking", x, z);
        }

        /** Keeps the far end (and around it, for a landing nearby) loaded, or starts loading it. */
        void load() {
            level.getChunkSource().addRegionTicket(TICKET, far, 2, far);
        }

        boolean loaded() {
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    if (level.getChunkSource().getChunkNow(far.x + dx, far.z + dz) == null) return false;
            return true;
        }

        /** Returns true when it is over. */
        boolean tick(@Nullable ServerPlayer p) {
            if (p == null || !p.isAlive() || p.serverLevel() != level || !CrownHelper.isHypercrown(p)) {
                if (p != null) stop(p, "broken");
                else end();
                return true;
            }
            if (Shadowstalk.phased(p)) {
                stop(p, "broken");
                return true;
            }
            if (CrownHelper.data(p).lastPvpTick != fightAt && !CrownHelper.data(p).noCooldowns) {
                stop(p, "fight");
                return true;
            }
            age++;
            if (age % 20 == 0) load();
            p.setDeltaMovement(0, Math.min(0, p.getDeltaMovement().y), 0);
            // Once the far end is loaded: where it lands, and whether that makes it a grand warp.
            if (spot == null && loaded()) {
                spot = landing(level, x, z, y);
                if (spot == null) {
                    stop(p, "no_room");
                    return true;
                }
                if (grand(level, spot, Math.hypot(spot.getX() + 0.5 - p.getX(), spot.getZ() + 0.5 - p.getZ()))) beginGrand(p);
            }
            if (age % 10 == 0 && age < windup)
                level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS,
                        0.6f + age / (float) windup, 0.5f + 0.75f * age / windup);
            if (grand && age < windup && age % 7 == 0) riftSound();
            if (age < windup) return false;
            if (spot == null) {
                if (age >= windup + CrownTuning.WARP_LOAD_TICKS) {
                    stop(p, "unloaded");
                    return true;
                }
                return false;
            }
            // Things may have changed there while space cracked: still room, or the nearest that now is.
            BlockPos at = room(level, spot.getX(), spot.getY(), spot.getZ()) ? spot : landing(level, x, z, y);
            if (at == null) {
                stop(p, "no_room");
                return true;
            }
            warp(p, at);
            return true;
        }

        /** Where the far end's cracks spread from, and its hole opens: about where the warper's middle will be. */
        Vec3 riftAt() {
            return Vec3.atBottomCenterOf(spot).add(0, 0.9, 0);
        }

        /** A grand warp: it cracks longer, and space cracks at the far end as well. */
        void beginGrand(ServerPlayer p) {
            grand = true;
            windup = Math.max(CrownTuning.WARP_GRAND_WINDUP_TICKS, age + 40);
            seed = level.getRandom().nextLong();
            rift = CrownVisuals.sendSeeded(p, Ability.HYPERWARP, CrownVisuals.MODE_WARP_RIFT, riftAt(), new Vec3(0, 150, 0),
                    (float) CrownTuning.WARP_HOLE_RADIUS, windup - age + CrownTuning.WARP_LOAD_TICKS, 0, seed, (float) (windup - age));
            CrownHelper.send(p, new HyperwarpPayload(HyperwarpPayload.CRACKING, windup));
        }

        /** Space cracking at the far end of a grand warp: loud, and louder as it goes. */
        void riftSound() {
            float grow = Math.min(1, age / (float) windup);
            float volume = CrownTuning.WARP_RIFT_HEARD / 16f * (0.55f + 0.45f * grow);
            var random = level.getRandom();
            BlockPos at = BlockPos.containing(riftAt());
            net.minecraft.sounds.SoundEvent[] cracks = {SoundEvents.GLASS_BREAK, SoundEvents.AMETHYST_CLUSTER_BREAK,
                    SoundEvents.SNIFFER_EGG_CRACK, SoundEvents.AMETHYST_BLOCK_BREAK};
            level.playSound(null, at, cracks[random.nextInt(cracks.length)], SoundSource.PLAYERS, volume, 0.35f + 0.4f * random.nextFloat());
        }

        /** Called off or failed: nothing spent. */
        void stop(ServerPlayer p, String why) {
            root(p, false);
            end();
            CrownHelper.send(p, new HyperwarpPayload(HyperwarpPayload.STOPPED, 0));
            level.playSound(null, p.blockPosition(), SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, 1f, 1.2f);
            if (p.isAlive()) tell(p, why);
        }

        void end() {
            if (visual > 0) GemVisuals.end(level, visual);
            if (rift > 0) GemVisuals.end(level, rift);
            visual = rift = 0;
            level.getChunkSource().removeRegionTicket(TICKET, far, 2, far);
        }

        /** The shatter: out of here, into there. */
        void warp(ServerPlayer p, BlockPos spot) {
            Vec3 from = p.position().add(0, p.getBbHeight() / 2, 0);
            root(p, false);
            end();
            CrownVisuals.send(p, Ability.HYPERWARP, CrownVisuals.MODE_WARP_SHATTER, from, null, 3.2f, 70, 0);
            shatterSound(level, from, 6f);
            CrownHelper.send(p, new HyperwarpPayload(HyperwarpPayload.WARPED, 0));
            double distance = Math.sqrt(Math.pow(spot.getX() + 0.5 - p.getX(), 2) + Math.pow(spot.getZ() + 0.5 - p.getZ(), 2));
            p.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, p.getYRot(), p.getXRot());
            p.setDeltaMovement(Vec3.ZERO);
            p.resetFallDistance();
            p.hurtMarked = true;
            Vec3 at = p.position().add(0, p.getBbHeight() / 2, 0);
            if (grand) {
                // The far end shatters along its cracks, and a hole into the End opens where they come out.
                CrownVisuals.sendSeeded(p, Ability.HYPERWARP, CrownVisuals.MODE_WARP_HOLE, riftAt(), new Vec3(0, 150, 0),
                        (float) CrownTuning.WARP_HOLE_RADIUS, CrownTuning.WARP_HOLE_TICKS + 30, GemVisuals.FLAG_IMPACT, seed,
                        (float) CrownTuning.WARP_HOLE_TICKS);
                shatterSound(level, at, CrownTuning.WARP_RIFT_HEARD / 16f);
                level.playSound(null, BlockPos.containing(at), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, CrownTuning.WARP_RIFT_HEARD / 32f, 0.8f);
            } else {
                CrownVisuals.sendImpact(p, Ability.HYPERWARP, CrownVisuals.MODE_WARP_SHATTER, at, null, 4.5f, 70, 1);
                shatterSound(level, at, CrownTuning.WARP_HEARD / 16f);
            }
            // In open air, they float down.
            if (airBelow(level, spot.getX(), spot.getY(), spot.getZ()) > 0) {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 1200, 0, false, false, true));
                FLOATING.add(p.getUUID());
            }
            arrive(p, at);
            ActiveAbilities.spend(p, Ability.HYPERWARP);
            tell(p, "arrived", spot.getX(), spot.getY(), spot.getZ(), Math.round(distance));
        }
    }

    /** Space shattering: heard {@code volume} x 16 blocks off. */
    private static void shatterSound(ServerLevel level, Vec3 at, float volume) {
        BlockPos pos = BlockPos.containing(at);
        level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, volume, 0.5f);
        level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, volume, 0.75f);
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, volume, 0.5f);
        level.playSound(null, pos, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, volume, 0.7f);
        level.playSound(null, pos, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, volume * 0.5f, 1.7f);
    }

    /** Arriving: what is near is thrown back, and everyone within earshot is told who has arrived. */
    private static void arrive(ServerPlayer p, Vec3 at) {
        ServerLevel level = p.serverLevel();
        double r = CrownTuning.WARP_SHOVE_RADIUS;
        for (Entity entity : level.getEntities(p, new AABB(at, at).inflate(r))) {
            if (!(entity instanceof LivingEntity || entity instanceof ItemEntity)) continue;
            if (entity instanceof LivingEntity living && !GemTargeting.canAffect(p, living, false)) continue;
            Vec3 away = entity.position().add(0, entity.getBbHeight() / 2, 0).subtract(at);
            double distance = away.length();
            if (distance > r) continue;
            Vec3 dir = distance < 0.1 ? new Vec3(1, 0, 0) : away.scale(1 / distance);
            double push = CrownTuning.WARP_SHOVE * (1 - distance / r * 0.6);
            entity.setDeltaMovement(entity.getDeltaMovement().add(dir.x * push, 0.35 + Math.max(0, dir.y) * push * 0.5, dir.z * push));
            entity.hurtMarked = true;
            if (entity instanceof ServerPlayer near) GemActivationHandler.requestShake(near, 14, 0.7f);
        }
        Component name = Component.literal(p.getGameProfile().getName().toUpperCase(Locale.ROOT));
        Component title = Component.translatable("message.hypercrown.hyperwarp.alert", name).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD);
        double heard = CrownTuning.WARP_HEARD;
        for (ServerPlayer near : level.players()) {
            if (near == p || near.position().distanceToSqr(at) > heard * heard) continue;
            near.connection.send(new ClientboundSetTitlesAnimationPacket(4, 50, 20));
            near.connection.send(new ClientboundSetSubtitleTextPacket(Component.empty()));
            near.connection.send(new ClientboundSetTitleTextPacket(title));
            if (near.position().distanceToSqr(at) <= 48 * 48) GemActivationHandler.requestShake(near, 12, 0.5f);
        }
    }

    /** Holds the wearer still (or lets them go): no walking, jumping or flying while space cracks. */
    private static void root(ServerPlayer p, boolean on) {
        for (var attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH, Attributes.FLYING_SPEED)) {
            AttributeInstance instance = p.getAttribute(attribute);
            if (instance == null) continue;
            instance.removeModifier(ROOT);
            if (on) instance.addTransientModifier(new AttributeModifier(ROOT, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /** Whether a player is held still by a warp right now. */
    public static boolean rooted(ServerPlayer p) {
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        return speed != null && speed.hasModifier(ROOT);
    }

    /** The server is stopping: nothing carries over. */
    public static void clear() {
        WARPS.clear();
        FLOATING.clear();
    }
}
