package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.bot.SparringBot;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.crown.CrownMoves;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.CraterProfile;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.network.ModNetwork;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.WeaponTasks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * ATOMIC, the Apocalyptic Ruby's fourth move and an ultimate (V while the crown is switched to it): the wearer becomes
 * the bomb. In violet, not the ruby's fire: a homage to the "I Am Atomic" technique.
 *
 * <p><b>The charge</b> ({@link CrownTuning#ATOMIC_CHARGE_TICKS}): the wearer is lifted slowly off the ground, held in
 * place, while everything near is drawn in toward them and the sky turns violet. Everyone within
 * {@link CrownTuning#ATOMIC_WARNED} blocks is told. Hitting the wearer does nothing to it; killing them stops it (its
 * cooldown stays spent). Then the world goes silent and white for {@link CrownTuning#ATOMIC_HUSH_TICKS}.</p>
 *
 * <p><b>The blast</b>: {@code tuning.atomic.damage} (72, the least that kills a player at full health in full Protection
 * IV netherite) within {@link CrownTuning#ATOMIC_CORE} blocks, falling away to nothing at
 * {@link CrownTuning#ATOMIC_REACH}; beyond the core, someone wholly behind solid blocks takes half. It lands as its front
 * passes, {@link CrownTuning#ATOMIC_FRONT_SPEED} blocks a tick. A glassed crater is left under it, by the gem terrain
 * rules.</p>
 *
 * <p><b>The cost</b>: the wearer lives, at half a heart, floats down, and for {@link CrownTuning#ATOMIC_SPENT_TICKS} has
 * no crown moves and none of its healing.</p>
 */
public final class Atomic {
    private Atomic() {}

    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, HypercrownMod.id("atomic"));
    private static final int VIOLET = 0xB45CFF, DEEP_VIOLET = 0x5A12C8;

    /** Charges under way, by wearer. */
    private static final Map<UUID, Charge> CHARGING = new HashMap<>();
    /** Wearers spent by their own blast: the server time their crown's moves come back. */
    private static final Map<UUID, Long> SPENT = new HashMap<>();

    public static boolean charging(Player p) {
        return CHARGING.containsKey(p.getUUID());
    }

    /** Ticks until this wearer's crown moves come back after their own ATOMIC (0: they have them). */
    public static long spentLeft(ServerPlayer p) {
        Long until = SPENT.get(p.getUUID());
        if (until == null) return 0;
        long left = until - CrownHelper.serverTime(p);
        if (left > 0 && !CrownHelper.data(p).noCooldowns) return left;
        SPENT.remove(p.getUUID());
        return 0;
    }

    /** Whether the wearer's crown can do nothing else just now (charging this, or spent by it); tells them so. */
    public static boolean busy(ServerPlayer p, boolean tell) {
        if (charging(p)) return true;
        long left = spentLeft(p);
        if (left <= 0) return false;
        if (tell) p.displayClientMessage(Component.translatable("message.hypercrown.atomic.spent", CrownHelper.timeLeft(left)), true);
        return true;
    }

    /** Begins the charge. Returns whether it began (its cooldown is spent then). */
    public static boolean use(ServerPlayer p) {
        if (charging(p) || spentLeft(p) > 0 || !p.isAlive()) return false;
        if (ShootingStar.active((Player) p)) ShootingStar.end(p, true);
        p.stopFallFlying();
        p.stopRiding();
        Charge charge = new Charge(p);
        CHARGING.put(p.getUUID(), charge);
        Hover.hold(p);
        WeaponTasks.add(charge);
        return true;
    }

    /** The damage the blast does: armour and enchantments count, a shield doesn't. */
    public static DamageSource source(ServerLevel level, @Nullable ServerPlayer wearer) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), wearer, wearer);
    }

    /** The share of the full damage {@code distance} blocks out, in the open: all of it in the core, none at the reach. */
    public static double share(double distance) {
        if (distance <= CrownTuning.ATOMIC_CORE) return 1;
        if (distance >= CrownTuning.ATOMIC_REACH) return 0;
        double t = (distance - CrownTuning.ATOMIC_CORE) / (CrownTuning.ATOMIC_REACH - CrownTuning.ATOMIC_CORE);
        return Math.pow(1 - t, 1.5);
    }

    /** Whether solid blocks hide all of a creature (its eyes, middle and feet) from a point. */
    public static boolean covered(ServerLevel level, Vec3 from, LivingEntity target) {
        Vec3 feet = target.position();
        for (Vec3 to : new Vec3[]{target.getEyePosition(), feet.add(0, target.getBbHeight() * 0.5, 0), feet.add(0, 0.15, 0)})
            if (level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target)).getType() == HitResult.Type.MISS)
                return false;
        return true;
    }

    private static Vec3 middle(Entity entity) {
        return entity.position().add(0, entity.getBbHeight() * 0.5, 0);
    }

    // ------------------------------------------------------------------ the charge

    private static final class Charge implements WeaponTasks.Task {
        final ServerLevel level;
        final ServerPlayer wearer;
        final double power;
        final int visual;
        int age;

        Charge(ServerPlayer wearer) {
            this.level = wearer.serverLevel();
            this.wearer = wearer;
            this.power = CrownHelper.power(wearer);
            int ticks = CrownTuning.ATOMIC_CHARGE_TICKS + CrownTuning.ATOMIC_HUSH_TICKS;
            this.visual = CrownVisuals.send(wearer, Ability.ATOMIC, CrownVisuals.MODE_ATOMIC_CHARGE, wearer.position(),
                    new Vec3(0, CrownTuning.ATOMIC_SEEN, 0), (float) CrownTuning.ATOMIC_PULL_RADIUS, ticks, (float) wearer.getId());
            float heard = (float) CrownTuning.ATOMIC_WARNED / 16f;
            level.playSound(null, wearer, ModRegistries.ATOMIC_CHARGE.get(), SoundSource.PLAYERS, heard, 1f);
            for (ServerPlayer near : level.players()) {
                double d = near.distanceTo(wearer);
                if (near == wearer || d > CrownTuning.ATOMIC_WARNED) continue;
                near.displayClientMessage(Component.translatable("message.hypercrown.atomic.warning", wearer.getDisplayName(), (int) Math.round(d))
                        .withStyle(s -> s.withColor(VIOLET).withBold(true)), true);
            }
        }

        @Override public ServerLevel level() { return level; }

        @Override
        public boolean tick() {
            if (!wearer.isAlive() || wearer.hasDisconnected() || wearer.level() != level) {
                stopped();
                return true;
            }
            age++;
            // Lifted, and held: they can turn and swing, not walk away with it.
            double lift = age <= CrownTuning.ATOMIC_CHARGE_TICKS ? CrownTuning.ATOMIC_LIFT : 0.02;
            wearer.setDeltaMovement(0, lift, 0);
            wearer.hurtMarked = true;
            wearer.fallDistance = 0;
            if (age % 5 == 0) GemVisuals.move(visual, wearer.position());
            if (age <= CrownTuning.ATOMIC_CHARGE_TICKS) {
                pull();
                if (age % 20 == 0) {
                    float strength = 0.15f + 0.45f * age / CrownTuning.ATOMIC_CHARGE_TICKS;
                    for (ServerPlayer near : level.players())
                        if (near.distanceTo(wearer) <= CrownTuning.ATOMIC_REACH) GemActivationHandler.requestShake(near, 22, strength);
                }
            }
            if (age == CrownTuning.ATOMIC_CHARGE_TICKS - 28) title("first", VIOLET, 6, 22, 2);
            if (age == CrownTuning.ATOMIC_CHARGE_TICKS + 1) title("second", DEEP_VIOLET, 0, 16, 8);
            if (age < CrownTuning.ATOMIC_CHARGE_TICKS + CrownTuning.ATOMIC_HUSH_TICKS) return false;
            release();
            GemVisuals.end(level, visual);
            detonate(level, wearer, power);
            return true;
        }

        /** Creatures and loose items near are drawn in, harder as it nears its end. Players can still fight their way out. */
        private void pull() {
            Vec3 to = middle(wearer);
            double radius = CrownTuning.ATOMIC_PULL_RADIUS, build = build(age);
            AABB box = new AABB(to, to).inflate(radius);
            for (Entity entity : level.getEntities(wearer, box, e -> e instanceof ItemEntity || e instanceof LivingEntity)) {
                Vec3 in = to.subtract(middle(entity));
                double distance = in.length();
                if (distance > radius || distance < 1.5) continue;
                boolean item = entity instanceof ItemEntity;
                // A real player's own client draws them in (client.fx.AtomicClient): the server only guesses at how fast they
                // are walking, and setting their speed from here would stop them in their tracks.
                if (entity instanceof ServerPlayer && !(entity instanceof FakePlayer) && !(entity instanceof SparringBot)) continue;
                if (entity instanceof Player player && Shadowstalk.phased(player)) continue;
                if (!item && !GemTargeting.canAffect(wearer, entity, false)) continue;
                // On the ground friction eats most of it; in the air it would carry someone off, so it is much gentler there.
                double strength = CrownTuning.ATOMIC_PULL * build * (item || entity.onGround() ? 1 : CrownTuning.ATOMIC_PULL_AIR);
                Vec3 motion = entity.getDeltaMovement().add(in.x / distance * strength, item ? in.y / distance * strength + 0.03 : 0, in.z / distance * strength);
                entity.setDeltaMovement(motion);
                entity.hurtMarked = true;
            }
        }

        private void title(String line, int color, int in, int stay, int out) {
            Component text = Component.translatable("message.hypercrown.atomic.title." + line).withStyle(s -> s.withColor(color).withBold(true));
            for (ServerPlayer near : level.players()) {
                if (near.connection == null || near.distanceTo(wearer) > CrownTuning.ATOMIC_TITLED) continue;
                near.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
                near.connection.send(new ClientboundSetSubtitleTextPacket(Component.empty()));
                near.connection.send(new ClientboundSetTitleTextPacket(text));
            }
        }

        /** Its wearer died (or left): nothing goes off. */
        private void stopped() {
            release();
            GemVisuals.end(level, visual);
            Vec3 at = middle(wearer);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 6f, 0.5f);
            for (ServerPlayer near : level.players()) {
                if (near.position().distanceTo(at) > CrownTuning.ATOMIC_WARNED) continue;
                if (near.connection != null)
                    near.connection.send(new ClientboundStopSoundPacket(ModRegistries.ATOMIC_CHARGE.get().getLocation(), SoundSource.PLAYERS));
                near.displayClientMessage(Component.translatable("message.hypercrown.atomic.stopped", wearer.getDisplayName())
                        .withStyle(ChatFormatting.GRAY), true);
            }
        }

        @Override
        public void release() {
            CHARGING.remove(wearer.getUUID(), this);
            Hover.letGo(wearer);
        }
    }

    /** How hard the pull is, {@code age} ticks into the charge: from two fifths of its strength to all of it. */
    public static double build(double age) {
        return 0.4 + 0.6 * Mth.clamp(age / CrownTuning.ATOMIC_CHARGE_TICKS, 0, 1);
    }

    // ------------------------------------------------------------------ the blast

    /** Someone the blast will reach: when its front gets to them, and how hard. */
    private record Victim(LivingEntity entity, int tick, float amount, double distance) {}

    /**
     * The blast about the wearer: who it will hit is settled at once (so the crater it digs doesn't uncover anyone), and
     * lands as the front passes them. Then the ground, the look and sound of it, and what it costs. Public for tests.
     */
    public static void detonate(ServerLevel level, ServerPlayer wearer, double power) {
        Vec3 center = middle(wearer);
        double reach = CrownTuning.ATOMIC_REACH;
        double full = HypercrownConfig.ATOMIC_DAMAGE.get() * power;
        List<Victim> victims = new ArrayList<>();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(reach))) {
            if (entity == wearer || !GemTargeting.canAffect(wearer, entity, false) || entity instanceof Player player && Shadowstalk.phased(player)) continue;
            double distance = middle(entity).distanceTo(center);
            double amount = full * share(distance);
            if (distance > CrownTuning.ATOMIC_CORE && amount > 0 && covered(level, center, entity)) amount *= CrownTuning.ATOMIC_COVER;
            if (amount < 0.5) continue;
            victims.add(new Victim(entity, (int) (distance / CrownTuning.ATOMIC_FRONT_SPEED), (float) amount, distance));
        }
        WeaponTasks.add(new Front(level, wearer, center, victims));

        // The ground under them, if there is any near: a bowl of glass.
        BlockPos ground = ground(level, wearer.blockPosition());
        long seed = level.getRandom().nextLong();
        int crater = 0;
        if (ground != null) {
            int radius = Math.min(CrownTuning.ATOMIC_CRATER, HypercrownConfig.MAX_CRATER_SIZE.get());
            RandomSource random = level.getRandom();
            crater = GemEffects.crater(level, GemTerrain.begin(level, wearer), ground.above(), radius, () -> glass(random),
                    CrownTuning.ATOMIC_CRATER_DEPTH, seed);
        }
        Vec3 at = ground != null ? new Vec3(wearer.getX(), ground.getY() + 1, wearer.getZ()) : wearer.position();
        CrownVisuals.sendSeeded(wearer, Ability.ATOMIC, CrownVisuals.MODE_ATOMIC_BLAST, at, new Vec3(0, CrownTuning.ATOMIC_SEEN, 0),
                (float) reach, CrownTuning.ATOMIC_VISUAL_TICKS, 0, seed, crater, (float) (center.y - at.y));
        level.playSound(null, center.x, center.y, center.z, ModRegistries.ATOMIC_BLAST.get(), SoundSource.PLAYERS, (float) CrownTuning.ATOMIC_WARNED / 16f, 1f);
        for (ServerPlayer near : level.players()) {
            double d = near.position().distanceTo(center);
            if (d <= CrownTuning.ATOMIC_WARNED)
                GemActivationHandler.requestShake(near, (int) (70 - d / 6), (float) Mth.clamp(1.8 - d / 140, 0.25, 1.8));
        }
        spend(wearer);
    }

    private static BlockState glass(RandomSource random) {
        float roll = random.nextFloat();
        return (roll < 0.45f ? Blocks.BLACK_STAINED_GLASS : roll < 0.85f ? Blocks.PURPLE_STAINED_GLASS
                : roll < 0.95f ? Blocks.MAGENTA_STAINED_GLASS : Blocks.CRYING_OBSIDIAN).defaultBlockState();
    }

    /** The first block that isn't air under a place, no further down than a crater looks; null if there is none. */
    private static @Nullable BlockPos ground(ServerLevel level, BlockPos from) {
        for (int i = 0; i <= CraterProfile.SURFACE_SCAN + 4; i++) {
            BlockPos pos = from.below(i);
            if (!level.isInWorldBounds(pos)) return null;
            if (!level.getBlockState(pos).isAir()) return pos;
        }
        return null;
    }

    /** What it costs: half a heart left (and nothing in their stomach or crown to heal it fast), a slow fall, and no
     * crown moves for a while (shown as their cooldowns). */
    private static void spend(ServerPlayer wearer) {
        wearer.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, CrownTuning.ATOMIC_FALL_TICKS, 0, false, false, true));
        wearer.fallDistance = 0;
        if (!wearer.isCreative()) {
            wearer.setAbsorptionAmount(0);
            wearer.setHealth(Math.min(wearer.getHealth(), 1f));
            wearer.getFoodData().setSaturation(0); // a full stomach would have them half healed again in seconds
        }
        CrownPlayerData data = CrownHelper.data(wearer);
        if (data.noCooldowns) return;
        long now = CrownHelper.serverTime(wearer);
        int ticks = CrownTuning.ATOMIC_SPENT_TICKS;
        SPENT.put(wearer.getUUID(), now + ticks);
        for (CatastropheGem gem : CatastropheGem.values())
            for (int slot = 0; slot < CrownMoves.COUNT; slot++) {
                Ability move = CrownMoves.move(gem, slot);
                if (move != null && data.remaining(move, now) < ticks) data.startCooldown(move, now, ticks);
            }
        ModNetwork.syncTo(wearer);
    }

    /** The blast's front running out: each creature takes its blow, and is thrown, as it passes them. */
    private static final class Front implements WeaponTasks.Task {
        final ServerLevel level;
        final ServerPlayer wearer;
        final Vec3 center;
        final List<Victim> victims;
        final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        int age;

        Front(ServerLevel level, ServerPlayer wearer, Vec3 center, List<Victim> victims) {
            this.level = level;
            this.wearer = wearer;
            this.center = center;
            this.victims = victims;
        }

        @Override public ServerLevel level() { return level; }

        @Override
        public boolean tick() {
            DamageSource source = source(level, wearer);
            victims.removeIf(victim -> {
                if (victim.tick() > age) return false;
                LivingEntity entity = victim.entity();
                if (!entity.isAlive() || entity.level() != level) return true;
                entity.invulnerableTime = 0;
                // Players take all of it (not halved, as gem damage to them is).
                if (entity instanceof Player) entity.hurt(source, victim.amount());
                else GemTargeting.hurt(entity, source, victim.amount(), wearer, budget);
                if (entity.isAlive() && !GemTargeting.isBoss(entity)) {
                    Vec3 out = middle(entity).subtract(center);
                    out = out.lengthSqr() < 1e-4 ? new Vec3(0, 1, 0) : out.normalize();
                    double shove = 0.6 + CrownTuning.ATOMIC_SHOVE * (1 - victim.distance() / CrownTuning.ATOMIC_REACH);
                    entity.setDeltaMovement(out.x * shove, 0.35 + 0.35 * shove, out.z * shove);
                    entity.hurtMarked = true;
                }
                return true;
            });
            age++;
            return victims.isEmpty();
        }
    }
}
