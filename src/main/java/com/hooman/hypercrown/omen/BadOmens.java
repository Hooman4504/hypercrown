package com.hooman.hypercrown.omen;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * The bad omens (see {@link Omen#bad()}), off unless the config's {@code omens.badOmens} is on:
 * <ul>
 *     <li>The Glaring Sun: for a Minecraft day, a player looking within {@value #STARE_DEGREES} degrees of the sun, with
 *     open sky between, takes {@value #SUN_DAMAGE} damage a second through armour.</li>
 *     <li>Powder Kegs: each second, each animal within {@value #KEG_RANGE} blocks of a player has a
 *     {@value #KEG_CHANCE} chance to hiss, swell and, {@value #KEG_FUSE} ticks later, blow up (power {@value #KEG_POWER},
 *     a creeper's is 3, breaking no blocks). One killed by a player blows up at once.</li>
 *     <li>The Beasts Turn: animals within {@value #BEAST_RANGE} blocks chase the nearest player and hit them for
 *     {@value #BEAST_DAMAGE} once a second.</li>
 *     <li>Leaden Hour: fall damage counts double (in {@link Omens#onFall}).</li>
 *     <li>Butterfingers: each second, each player has a 1 in {@value #SLIP_ODDS} chance that the item in their main hand
 *     slips out.</li>
 * </ul>
 * Pets (tamed animals and horses) and name-tagged animals are always spared. Survival and adventure players only.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class BadOmens {
    private BadOmens() {}

    public static final ResourceKey<DamageType> SUN_DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE, HypercrownMod.id("glaring_sun"));
    public static final double STARE_DEGREES = 10;
    private static final double STARE_COS = Math.cos(Math.toRadians(STARE_DEGREES));
    public static final float SUN_DAMAGE = 2;
    public static final double KEG_RANGE = 4, KEG_CHANCE = 0.15;
    public static final int KEG_FUSE = 30;
    public static final float KEG_POWER = 2;
    public static final double BEAST_RANGE = 16, BEAST_SPEED = 1.5;
    public static final float BEAST_DAMAGE = 3;
    public static final int SLIP_ODDS = 60;
    private static final ResourceLocation SWELL = HypercrownMod.id("powder_keg_swell");

    /** Whether the Powder Kegs and the Beasts Turn are under way: kept here, since every animal asks often. */
    private static volatile boolean kegs, beasts;

    private record Fuse(Animal animal, long at) {}
    private record Blast(ServerLevel level, Vec3 at, @Nullable Entity source) {}
    private static final List<Fuse> FUSES = new ArrayList<>();
    private static final List<Blast> BLASTS = new ArrayList<>();

    /** Reads which bad omens are under way (when one starts or ends, and each second). */
    public static void refresh(MinecraftServer server) {
        kegs = Omens.active(server, Omen.POWDER_KEGS);
        beasts = Omens.active(server, Omen.BEASTS_TURN);
    }

    /** Players a bad omen can touch: alive, in survival or adventure. */
    private static List<ServerPlayer> victims(MinecraftServer server) {
        return server.getPlayerList().getPlayers().stream().filter(BadOmens::victim).toList();
    }

    private static boolean victim(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    /** Pets and named animals: no omen turns them. */
    public static boolean spared(Animal animal) {
        return animal.hasCustomName() || (animal instanceof TamableAnimal tame && tame.isTame())
                || (animal instanceof AbstractHorse horse && horse.isTamed());
    }

    /** Each second of a bad omen under way (from {@link Omens}). */
    static void during(MinecraftServer server, Omen omen) {
        switch (omen) {
            case GLARING_SUN -> {
                for (ServerPlayer player : victims(server)) if (staring(player)) burn(player);
            }
            case POWDER_KEGS -> {
                for (ServerPlayer player : victims(server)) {
                    for (Animal animal : player.serverLevel().getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(KEG_RANGE),
                            a -> a.isAlive() && !spared(a) && a.distanceToSqr(player) <= KEG_RANGE * KEG_RANGE))
                        if (player.getRandom().nextDouble() < KEG_CHANCE) light(animal);
                }
            }
            case BUTTERFINGERS -> {
                for (ServerPlayer player : victims(server)) if (player.getRandom().nextInt(SLIP_ODDS) == 0) slip(player);
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------------ the Glaring Sun

    /** Where the sun is in a level's sky now, as a unit vector from the viewer. */
    public static Vec3 sun(Level level) { return sunAt(level.getTimeOfDay(1f)); }

    /** Where the sun is at a time of day (0 noon, 0.25 sunset, 0.75 sunrise), as the sky is drawn: it rises in the east (+x). */
    public static Vec3 sunAt(float timeOfDay) {
        double angle = timeOfDay * Math.PI * 2;
        return new Vec3(-Math.sin(angle), Math.cos(angle), 0);
    }

    /**
     * Whether a player is looking at the sun: in the overworld, by day, under a clear sky, with nothing in the way that
     * stops sunlight (glass doesn't; leaves, water and solid blocks do).
     */
    public static boolean staring(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        return level.dimension() == Level.OVERWORLD && staring(player, sun(level), level.isRaining());
    }

    /** Whether a player is looking at a sun in a given place in the sky, in rain or not. */
    public static boolean staring(ServerPlayer player, Vec3 sun, boolean raining) {
        ServerLevel level = player.serverLevel();
        if (raining || sun.y < 0.05) return false; // hidden, set, or about to
        if (player.getViewVector(1f).dot(sun) < STARE_COS) return false;
        Vec3 eye = player.getEyePosition();
        return BlockGetter.traverseBlocks(eye, eye.add(sun.scale(256)), level,
                (l, pos) -> l.getBlockState(pos).propagatesSkylightDown(l, pos) ? null : Boolean.FALSE, l -> Boolean.TRUE);
    }

    /** One second of looking at the sun. */
    public static void burn(ServerPlayer player) {
        DamageSource source = new DamageSource(player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(SUN_DAMAGE_TYPE));
        player.hurt(source, SUN_DAMAGE);
    }

    // ------------------------------------------------------------------ Powder Kegs

    /** Lights an animal: it hisses and swells, and blows up {@value #KEG_FUSE} ticks later. Once only. */
    public static boolean light(Animal animal) {
        for (Fuse fuse : FUSES) if (fuse.animal() == animal) return false;
        if (!(animal.level() instanceof ServerLevel level)) return false;
        FUSES.add(new Fuse(animal, level.getServer().overworld().getGameTime() + KEG_FUSE));
        level.playSound(null, animal.blockPosition(), SoundEvents.CREEPER_PRIMED, SoundSource.NEUTRAL, 1f, 1.2f);
        return true;
    }

    /** Whether an animal is lit and about to blow up. */
    public static boolean lit(Animal animal) {
        for (Fuse fuse : FUSES) if (fuse.animal() == animal) return true;
        return false;
    }

    private static void tickFuses(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        FUSES.removeIf(fuse -> {
            Animal animal = fuse.animal();
            if (animal.isRemoved() || !animal.isAlive() || !(animal.level() instanceof ServerLevel level)) return true;
            float swell = 1 - Math.max(0, fuse.at() - now) / (float) KEG_FUSE;
            AttributeInstance scale = animal.getAttribute(Attributes.SCALE);
            if (scale != null) scale.addOrUpdateTransientModifier(new AttributeModifier(SWELL, 0.5 * swell, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            if (now % 2 == 0) level.sendParticles(ParticleTypes.LARGE_SMOKE, animal.getX(), animal.getY(0.7), animal.getZ(), 2, 0.25, 0.2, 0.25, 0.01);
            if (now < fuse.at()) return false;
            if (scale != null) scale.removeModifier(SWELL);
            BLASTS.add(new Blast(level, animal.position().add(0, animal.getBbHeight() * 0.5, 0), animal));
            animal.discard(); // blown to bits, as a creeper is
            return true;
        });
        List<Blast> blasts = List.copyOf(BLASTS);
        BLASTS.clear();
        for (Blast blast : blasts)
            blast.level().explode(blast.source(), blast.at().x, blast.at().y, blast.at().z, KEG_POWER, Level.ExplosionInteraction.NONE);
    }

    /** An animal killed by a player during Powder Kegs blows up, the next tick. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDeath(LivingDeathEvent event) {
        if (!kegs || event.isCanceled() || !(event.getEntity() instanceof Animal animal) || spared(animal)
                || !(animal.level() instanceof ServerLevel level) || !(event.getSource().getEntity() instanceof Player)) return;
        FUSES.removeIf(fuse -> fuse.animal() == animal);
        BLASTS.add(new Blast(level, animal.position().add(0, animal.getBbHeight() * 0.5, 0), animal));
    }

    // ------------------------------------------------------------------ the Beasts Turn

    /** Every animal gets the hunt; it only runs during the Beasts Turn. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Animal animal)) return;
        if (animal.goalSelector.getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof Hunt))
            animal.goalSelector.addGoal(0, new Hunt(animal));
    }

    /** The nearest player an animal can go for, or null. */
    private static @Nullable Player prey(Animal animal) {
        Player best = null;
        double bestDistance = BEAST_RANGE * BEAST_RANGE;
        for (Player player : animal.level().players()) {
            if (!victim(player)) continue;
            double distance = animal.distanceToSqr(player);
            if (distance <= bestDistance) { best = player; bestDistance = distance; }
        }
        return best;
    }

    /** An animal's hit on a player. */
    public static void bite(Animal animal, Player target) {
        animal.swing(InteractionHand.MAIN_HAND);
        target.hurt(animal.damageSources().mobAttack(animal), BEAST_DAMAGE); // knocked back by the hit, as by any mob's
    }

    /** Chases the nearest player and hits them once a second, while the Beasts Turn is on. */
    static final class Hunt extends Goal {
        private final Animal animal;
        private @Nullable Player target;
        private int repath, cooldown;

        Hunt(Animal animal) {
            this.animal = animal;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override public boolean canUse() {
            if (!beasts || spared(animal)) return false;
            target = prey(animal);
            return target != null;
        }

        @Override public boolean canContinueToUse() {
            return beasts && target != null && victim(target) && !spared(animal) && target.level() == animal.level()
                    && animal.distanceToSqr(target) < (BEAST_RANGE + 8) * (BEAST_RANGE + 8);
        }

        @Override public void start() { repath = 0; }

        @Override public void stop() {
            target = null;
            animal.getNavigation().stop();
        }

        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override public void tick() {
            if (target == null) return;
            animal.getLookControl().setLookAt(target, 30, 30);
            if (--repath <= 0) {
                repath = 10;
                animal.getNavigation().moveTo(target, BEAST_SPEED);
            }
            if (cooldown > 0) cooldown--;
            double reach = animal.getBbWidth() * 0.5 + target.getBbWidth() * 0.5 + 0.9;
            if (cooldown <= 0 && animal.distanceToSqr(target) <= reach * reach && animal.hasLineOfSight(target)) {
                cooldown = 20;
                bite(animal, target);
            }
            if (animal.tickCount % 10 == 0 && animal.level() instanceof ServerLevel level)
                level.sendParticles(ParticleTypes.ANGRY_VILLAGER, animal.getX(), animal.getY() + animal.getBbHeight() + 0.3, animal.getZ(), 2, 0.25, 0.1, 0.25, 0);
        }
    }

    // ------------------------------------------------------------------ Butterfingers

    /** The item in a player's main hand slips out in front of them. Returns whether there was one. */
    public static boolean slip(ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) return false;
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ItemEntity dropped = player.drop(held, false, true);
        if (dropped != null) dropped.setPickUpDelay(30);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.PLAYERS, 1f, 0.8f);
        return true;
    }

    // ------------------------------------------------------------------ upkeep

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.overworld().getGameTime() % 20 == 0) refresh(server);
        if (!FUSES.isEmpty() || !BLASTS.isEmpty()) tickFuses(server);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        FUSES.clear();
        BLASTS.clear();
        kegs = beasts = false;
    }
}
