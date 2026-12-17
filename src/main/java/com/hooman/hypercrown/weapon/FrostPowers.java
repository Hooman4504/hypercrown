package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.ControlRules;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Frostmaw's ice: tombs around what a full-charge throw hits, and the ring of shards from a riptide into wet ground. Both
 * are real blocks of {@link com.hooman.hypercrown.block.FlashIceBlock}, which melts by itself. Placing them goes through
 * {@link GemTerrain} like any other gem edit, so with terrain changes off the freeze still lands without the ice.
 */
public final class FrostPowers {
    /** Players in a downward riptide begun in the air while it is raining: when they land, the shards go out. */
    private static final Map<UUID, Dive> DIVES = new HashMap<>();
    private static final int DIVE_TIMEOUT = 40;
    private static final double MIN_DIVE_DROP = 2;

    private FrostPowers() {}

    private record Dive(long start, double fromY) {}

    /** Rain, or snow where it would rain. */
    public static boolean stormy(Level level, BlockPos pos) {
        return level.isRaining() && level.canSeeSky(pos) && level.getBiome(pos).value().getPrecipitationAt(pos) != Biome.Precipitation.NONE;
    }

    /** Freezes {@code target} and walls it in with a hollow shell of ice, leaving the air inside so it cannot suffocate. */
    public static void entomb(ServerLevel level, @Nullable ServerPlayer user, LivingEntity target) {
        if (target.canFreeze()) target.setTicksFrozen(target.getTicksRequiredToFreeze() + WeaponTuning.TOMB_TICKS);
        boolean frozen = ControlRules.tomb(target, WeaponTuning.TOMB_TICKS);
        level.playSound(null, target.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.5f, 0.6f);
        level.playSound(null, target.blockPosition(), SoundEvents.POWDER_SNOW_FALL, SoundSource.PLAYERS, 2f, 0.7f);
        if (!frozen) return;
        if (user != null) WeaponAchievements.feat(user, com.hooman.hypercrown.forge.CrownWeaponKind.FROSTMAW);
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        GemTerrain.Session terrain = GemTerrain.begin(level, user);
        AABB box = target.getBoundingBox();
        int x0 = Mth.floor(box.minX) - 1, x1 = Mth.floor(box.maxX) + 1;
        int y0 = Mth.floor(box.minY) - 1, y1 = Mth.floor(box.maxY) + 1;
        int z0 = Mth.floor(box.minZ) - 1, z1 = Mth.floor(box.maxZ) + 1;
        BlockState ice = ModRegistries.FLASH_ICE.get().defaultBlockState();
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            if (x != x0 && x != x1 && y != y0 && y != y1 && z != z0 && z != z1) continue; // the hollow inside
            BlockPos pos = new BlockPos(x, y, z);
            if (level.getBlockState(pos).canBeReplaced() && level.getBlockState(pos).getFluidState().isEmpty()) terrain.replaceSoft(pos, ice);
        }
    }

    /** Called when a riptide starts on the server: a downward one begun in the air during rain will set off the wave. */
    public static void noteRiptide(ServerPlayer player) {
        if (!WeaponTuning.fullPower() || player.onGround() || player.getXRot() < 25 || !stormy(player.level(), player.blockPosition())) return;
        DIVES.put(player.getUUID(), new Dive(player.level().getGameTime(), player.getY()));
    }

    public static void tick(ServerPlayer player) {
        Dive dive = DIVES.get(player.getUUID());
        if (dive == null) return;
        long now = player.level().getGameTime();
        if (now - dive.start > DIVE_TIMEOUT) {
            DIVES.remove(player.getUUID());
        } else if (player.onGround() && now > dive.start) {
            DIVES.remove(player.getUUID());
            if (dive.fromY - player.getY() >= MIN_DIVE_DROP) {
                player.resetFallDistance();
                WeaponTasks.add(new ShardWave((ServerLevel) player.level(), player));
            }
        }
    }

    public static void forget(UUID player) { DIVES.remove(player); }

    /** A ring that widens across the ground, raising spikes of ice and freezing whatever it passes. */
    private static final class ShardWave implements WeaponTasks.Task {
        private final ServerLevel level;
        private final UUID owner;
        private final Vec3 center;
        private final GemTerrain.Session terrain;
        private final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        private final Set<UUID> struck = new HashSet<>();
        private double radius = 1;

        private ShardWave(ServerLevel level, ServerPlayer user) {
            this.level = level;
            this.owner = user.getUUID();
            this.center = user.position();
            this.terrain = GemTerrain.begin(level, user);
            GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.FROST_TOPAZ, center, null, WeaponTuning.FROST_WAVE_RADIUS, 0,
                    (int) (WeaponTuning.FROST_WAVE_RADIUS / WeaponTuning.FROST_WAVE_SPEED) + 24, level.getRandom().nextLong(), 0, null);
            level.playSound(null, BlockPos.containing(center), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 3f, 0.5f);
            level.playSound(null, BlockPos.containing(center), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 2f, 1.4f);
            for (ServerPlayer player : level.players())
                if (player.position().distanceToSqr(center) <= 625) GemActivationHandler.requestShake(player, 12, 0.5f);
        }

        @Override public ServerLevel level() { return level; }

        @Override
        public boolean tick() {
            raiseSpikes();
            ServerPlayer user = level.getServer().getPlayerList().getPlayer(owner);
            DamageSource source = user == null ? level.damageSources().freeze() : WeaponDamage.source(level, user, WeaponDamage.FROSTMAW);
            double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
            for (LivingEntity entity : GemEffects.living(level, center, radius + 1, 64)) {
                if (struck.contains(entity.getUUID()) || !GemTargeting.canAffect(level, owner, entity, false)
                        || Math.abs(entity.getY() - center.y) > 4) continue;
                struck.add(entity.getUUID());
                GemTargeting.hurt(entity, source, WeaponTuning.FROST_WAVE_DAMAGE * strength, user, budget);
                if (entity.canFreeze()) entity.setTicksFrozen(entity.getTicksRequiredToFreeze() + 60);
                ControlRules.slow(entity, 2, 60);
                Vec3 away = entity.position().subtract(center);
                if (away.horizontalDistanceSqr() > 0.01) {
                    away = away.normalize().scale(0.7);
                    entity.push(away.x, 0.55, away.z);
                    entity.hurtMarked = true;
                }
            }
            radius += WeaponTuning.FROST_WAVE_SPEED;
            return radius > WeaponTuning.FROST_WAVE_RADIUS;
        }

        private void raiseSpikes() {
            BlockState ice = ModRegistries.FLASH_ICE.get().defaultBlockState();
            int count = Math.max(6, (int) (radius * 3));
            for (int i = 0; i < count; i++) {
                if (level.getRandom().nextFloat() > 0.55f) continue;
                double angle = Math.PI * 2 * i / count + level.getRandom().nextDouble() * 0.2;
                BlockPos column = BlockPos.containing(center.x + Math.cos(angle) * radius, center.y, center.z + Math.sin(angle) * radius);
                if (!level.hasChunkAt(column)) continue;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
                if (Math.abs(top - center.y) > 4) continue;
                int height = 1 + level.getRandom().nextInt(3);
                for (int y = 0; y < height; y++) {
                    BlockPos pos = new BlockPos(column.getX(), top + y, column.getZ());
                    if (level.getBlockState(pos).canBeReplaced() && level.getBlockState(pos).getFluidState().isEmpty()) terrain.replaceSoft(pos, ice);
                }
            }
        }
    }

    /** Riptide strength for this moment: at least the built-in strength, more with the enchantment, more again in rain. */
    public static float riptideStrength(Player player, float enchanted) {
        float strength = Math.max(WeaponTuning.RIPTIDE_STRENGTH, enchanted);
        return stormy(player.level(), player.blockPosition()) ? strength * WeaponTuning.RIPTIDE_RAIN_SCALE : strength;
    }
}
