package com.hooman.hypercrown.relic;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.gem.ControlRules;
import com.hooman.hypercrown.gem.GemBinding;
import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.omen.OmenData;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.WeaponTasks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What each artifact does (see {@link Artifact}), and handing them out. Effects that last a while are kept in memory,
 * by player; they end early if the server stops, as a potion's would not, so none of them lasts long.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class Artifacts {
    private Artifacts() {}

    /** Until when (overworld game time) a player has an artifact's lasting effect, by kind. */
    private static final Map<UUID, Map<Artifact, Long>> LASTING = new HashMap<>();
    /** Size changes from the Chaos Dice, and when they end. */
    private record Timed(Holder<Attribute> attribute, ResourceLocation id, long until) {}
    private static final Map<UUID, List<Timed>> TIMED = new HashMap<>();
    private static final ResourceLocation DICE_SCALE = HypercrownMod.id("chaos_dice_scale");

    public static ItemStack stack(Artifact artifact) {
        return new ItemStack(ModRegistries.ARTIFACTS.get(artifact).get());
    }

    private static long now(ServerPlayer player) { return player.getServer().overworld().getGameTime(); }

    private static void lasting(ServerPlayer player, Artifact artifact, int ticks) {
        LASTING.computeIfAbsent(player.getUUID(), k -> new HashMap<>()).put(artifact, now(player) + ticks);
    }

    public static boolean lasts(Player player, Artifact artifact) {
        Map<Artifact, Long> map = LASTING.get(player.getUUID());
        if (map == null || !(player instanceof ServerPlayer serverPlayer)) return false;
        Long until = map.get(artifact);
        return until != null && until > now(serverPlayer);
    }

    private static void say(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.hypercrown.artifact." + key, args).withStyle(ChatFormatting.LIGHT_PURPLE), false);
    }

    private static void announce(MinecraftServer server, String key, Object... args) {
        server.getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.artifact." + key, args).withStyle(ChatFormatting.LIGHT_PURPLE), false);
    }

    // ------------------------------------------------------------------ handing out

    /** An artifact chosen at random, preferring ones that haven't come lately. */
    public static Artifact random(MinecraftServer server, RandomSource random) {
        List<String> recent = OmenData.get(server).recentArtifacts();
        List<Artifact> fresh = new ArrayList<>();
        for (Artifact artifact : Artifact.values()) if (!recent.contains(artifact.id())) fresh.add(artifact);
        List<Artifact> pool = fresh.isEmpty() ? List.of(Artifact.values()) : fresh;
        return pool.get(random.nextInt(pool.size()));
    }

    /** Gives a player an artifact (to their feet if their inventory is full) and tells the server. */
    public static void give(ServerPlayer player, Artifact artifact, String reason) {
        ItemStack stack = stack(artifact);
        OmenData.get(player.getServer()).artifactGiven(artifact.id());
        Component name = stack.getHoverName();
        if (!player.getInventory().add(stack)) player.drop(stack, false);
        announce(player.getServer(), "given." + reason, player.getDisplayName(), name);
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.6f);
    }

    // ------------------------------------------------------------------ using

    /** Uses an artifact. Returns whether it worked; the item is used up only then. */
    public static boolean use(ServerPlayer player, Artifact artifact, InteractionHand hand) {
        ServerLevel level = player.serverLevel();
        boolean done = switch (artifact) {
            case GRANDMAS_LAST_COOKIE -> {
                player.setHealth(player.getMaxHealth());
                player.getFoodData().setFoodLevel(20);
                player.getFoodData().setSaturation(20);
                for (Holder<MobEffect> effect : List.copyOf(player.getActiveEffectsMap().keySet()))
                    if (effect.value().getCategory() == MobEffectCategory.HARMFUL) player.removeEffect(effect);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 30 * 20, 1));
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 120 * 20, 1));
                level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 1f, 1f);
                say(player, "cookie");
                yield true;
            }
            case POCKET_THUNDERSTORM -> thunderstorm(player);
            case THE_UNFAIR_ADVANTAGE -> {
                int ticks = 180 * 20;
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, ticks, 1));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 1));
                player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, ticks, 1));
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, ticks, 0));
                level.playSound(null, player.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1f, 1.3f);
                say(player, "unfair");
                yield true;
            }
            case BOTTLED_TUESDAY -> {
                ServerLevel overworld = player.getServer().overworld();
                long day = overworld.getDayTime() / 24000L;
                overworld.setDayTime((day + 1) * 24000L + 1000L);
                overworld.setWeatherParameters(12000, 0, false, false);
                announce(player.getServer(), "tuesday", player.getDisplayName());
                level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1.2f, 0.7f);
                yield true;
            }
            case RUBBER_CHICKEN_OF_DESTINY -> {
                lasting(player, artifact, 60 * 20);
                level.playSound(null, player.blockPosition(), SoundEvents.CHICKEN_AMBIENT, SoundSource.PLAYERS, 1.5f, 1.6f);
                say(player, "chicken");
                yield true;
            }
            case DEED_TO_THE_MOON -> {
                lasting(player, artifact, 300 * 20);
                say(player, "moon");
                level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.2f, 0.6f);
                yield true;
            }
            case SUSPICIOUSLY_LARGE_MAGNET -> {
                lasting(player, artifact, 120 * 20);
                say(player, "magnet");
                level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6f, 1.6f);
                yield true;
            }
            case MIRROR_OF_SOMEBODY_ELSE -> mirror(player);
            case THE_SECOND_OPINION -> {
                say(player, "second_opinion_carry");
                yield false; // it works by being carried
            }
            case CHAOS_DICE -> dice(player);
            case GEM_GLUE -> glue(player, hand);
            case CROWN_POLISH -> polish(player);
        };
        if (done) com.hooman.hypercrown.ability.ActiveAbilities.award(player, "artifact_used");
        return done;
    }

    /** Eight bolts over three seconds around where the player points, up to 48 blocks off. */
    private static boolean thunderstorm(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        HitResult hit = player.pick(48, 1f, false);
        Vec3 center = hit.getLocation();
        RandomSource random = player.getRandom();
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        int[] left = {8};
        int[] wait = {0};
        WeaponTasks.add(new WeaponTasks.Task() {
            @Override public ServerLevel level() { return level; }
            @Override public boolean tick() {
                if (wait[0]-- > 0) return false;
                wait[0] = 7;
                double angle = random.nextDouble() * Math.PI * 2, distance = random.nextDouble() * 6;
                Vec3 at = center.add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
                Vec3 ground = new Vec3(at.x, Math.min(y, center.y + 8), at.z);
                LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                if (bolt != null) {
                    bolt.moveTo(ground);
                    bolt.setVisualOnly(true);
                    level.addFreshEntity(bolt);
                }
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(ground, ground).inflate(3),
                        e -> e.distanceToSqr(ground) <= 9 && GemTargeting.canAffect(player, e, false))) {
                    GemTargeting.hurt(target, level.damageSources().lightningBolt(), 14, player, budget);
                    target.igniteForSeconds(4);
                }
                return --left[0] <= 0;
            }
        });
        say(player, "thunderstorm");
        return true;
    }

    private static boolean mirror(ServerPlayer player) {
        List<ServerPlayer> others = new ArrayList<>(player.serverLevel().players().stream()
                .filter(p -> p != player && !p.isSpectator() && !p.isCreative() && p.isAlive()).toList());
        if (others.isEmpty()) {
            say(player, "mirror_alone");
            return false;
        }
        ServerPlayer other = others.get(player.getRandom().nextInt(others.size()));
        Vec3 here = player.position(), there = other.position();
        float yaw = player.getYRot(), otherYaw = other.getYRot();
        player.teleportTo(player.serverLevel(), there.x, there.y, there.z, otherYaw, player.getXRot());
        other.teleportTo(other.serverLevel(), here.x, here.y, here.z, yaw, other.getXRot());
        for (ServerPlayer p : List.of(player, other)) {
            p.resetFallDistance();
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 3));
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 25, 0));
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 0.6f);
        }
        say(player, "mirror", other.getDisplayName());
        other.displayClientMessage(Component.translatable("message.hypercrown.artifact.mirror_other", player.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE), false);
        return true;
    }

    private static boolean dice(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        int roll = player.getRandom().nextInt(8);
        level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_FALL, SoundSource.PLAYERS, 1f, 1.5f);
        switch (roll) {
            case 0 -> give(player, new ItemStack(Items.DIAMOND, 8));
            case 1 -> {
                player.setHealth(player.getMaxHealth());
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 600, 1));
            }
            case 2 -> resize(player, -0.5);
            case 3 -> resize(player, 1.0);
            case 4 -> {
                LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                if (bolt != null) {
                    bolt.moveTo(player.position());
                    bolt.setVisualOnly(true);
                    level.addFreshEntity(bolt);
                }
                player.hurt(level.damageSources().lightningBolt(), 4);
            }
            case 5 -> player.giveExperienceLevels(15);
            case 6 -> {
                ItemStack gem = player.getOffhandItem();
                if (gem.getItem() instanceof CatastropheGemItem && GemQuality.of(gem) != GemQuality.PRISTINE)
                    GemQuality.set(gem, GemQuality.byTier(GemQuality.of(gem).tier() + 1));
                else give(player, new ItemStack(Items.GOLDEN_CARROT, 16));
            }
            default -> { }
        }
        say(player, "dice." + roll);
        return true;
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    /** Five minutes of being half (or twice) the size. */
    private static void resize(ServerPlayer player, double amount) {
        AttributeInstance scale = player.getAttribute(Attributes.SCALE);
        if (scale == null) return;
        scale.addOrUpdateTransientModifier(new AttributeModifier(DICE_SCALE, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        List<Timed> list = TIMED.computeIfAbsent(player.getUUID(), k -> new ArrayList<>());
        list.removeIf(t -> t.id().equals(DICE_SCALE));
        list.add(new Timed(Attributes.SCALE, DICE_SCALE, now(player) + 300 * 20));
    }

    private static boolean glue(ServerPlayer player, InteractionHand hand) {
        ItemStack gem = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!(gem.getItem() instanceof CatastropheGemItem) || (GemBinding.enabled() && gem.has(ModRegistries.OWNER.get()) && !GemBinding.ownedBy(gem, player))) {
            say(player, "glue_no_gem");
            return false;
        }
        boolean whole = GemQuality.of(gem) == GemQuality.PRISTINE && gem.getDamageValue() == 0 && !gem.has(ModRegistries.GEM_SPENT.get());
        if (whole) {
            say(player, "glue_whole");
            return false;
        }
        GemQuality.set(gem, GemQuality.PRISTINE);
        gem.setDamageValue(0);
        gem.remove(ModRegistries.GEM_SPENT.get());
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.SLIME_BLOCK_PLACE, SoundSource.PLAYERS, 1f, 1.2f);
        say(player, "glue", gem.getHoverName());
        return true;
    }

    private static boolean polish(ServerPlayer player) {
        if (!CrownHelper.isCanonicalHypercrown(player)) {
            say(player, "polish_no_crown");
            return false;
        }
        int others = (int) player.getServer().getPlayerList().getPlayers().stream().filter(p -> p != player && !p.isSpectator()).count();
        if (!com.hooman.hypercrown.event.CrownHold.advance(player, others, 10 * 60 * 20)) {
            say(player, "polish_no_witness");
            return false;
        }
        com.hooman.hypercrown.event.CrownWard.reset(player);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GOLD.value(), SoundSource.PLAYERS, 1.2f, 1.4f);
        announce(player.getServer(), "polish", player.getDisplayName());
        return true;
    }

    // ------------------------------------------------------------------ lasting effects

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        long now = now(player);
        if (player.tickCount % 20 == 0 && lasts(player, Artifact.DEED_TO_THE_MOON)) {
            player.addEffect(new MobEffectInstance(MobEffects.JUMP, 40, 2, true, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, true, false, true));
        }
        if (player.tickCount % 2 == 0 && lasts(player, Artifact.SUSPICIOUSLY_LARGE_MAGNET)) {
            AABB box = player.getBoundingBox().inflate(24);
            Vec3 to = player.position().add(0, 0.5, 0);
            for (ItemEntity item : player.serverLevel().getEntitiesOfClass(ItemEntity.class, box, i -> !i.hasPickUpDelay() || i.getAge() > 10))
                pull(item, to);
            for (ExperienceOrb orb : player.serverLevel().getEntitiesOfClass(ExperienceOrb.class, box)) pull(orb, to);
        }
        List<Timed> timed = TIMED.get(player.getUUID());
        if (timed != null && player.tickCount % 20 == 0) {
            timed.removeIf(t -> {
                if (t.until() > now) return false;
                AttributeInstance instance = player.getAttribute(t.attribute());
                if (instance != null) instance.removeModifier(t.id());
                return true;
            });
            if (timed.isEmpty()) TIMED.remove(player.getUUID());
        }
    }

    private static void pull(net.minecraft.world.entity.Entity entity, Vec3 to) {
        Vec3 d = to.subtract(entity.position());
        double length = d.length();
        if (length < 1.2) return;
        entity.setDeltaMovement(d.scale(Math.min(0.9, 0.18 + 3 / length) / length));
        entity.hurtMarked = true;
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof Player player && lasts(player, Artifact.DEED_TO_THE_MOON)) event.setDamageMultiplier(0);
    }

    /** The Rubber Chicken's hit: the target goes up, a long way. */
    @SubscribeEvent
    public static void onHit(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || event.getSource().getDirectEntity() != player
                || !lasts(player, Artifact.RUBBER_CHICKEN_OF_DESTINY)) return;
        LivingEntity target = event.getEntity();
        if (!GemTargeting.canAffect(player, target, false)) return;
        LASTING.get(player.getUUID()).remove(Artifact.RUBBER_CHICKEN_OF_DESTINY);
        double up = GemTargeting.isBoss(target) ? 0.8 : 2.8;
        target.setDeltaMovement(target.getDeltaMovement().x * 0.3, up, target.getDeltaMovement().z * 0.3);
        target.hurtMarked = true;
        ControlRules.temper(target, 0);
        target.level().playSound(null, target.blockPosition(), SoundEvents.CHICKEN_HURT, SoundSource.PLAYERS, 2f, 0.5f);
        player.displayClientMessage(Component.translatable("message.hypercrown.artifact.chicken_hit", target.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    /** The Second Opinion: carried anywhere in the inventory, it turns one death away. Not /kill, and not the void. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        ItemStack opinion = find(player, Artifact.THE_SECOND_OPINION);
        if (opinion.isEmpty()) return;
        opinion.shrink(1);
        event.setCanceled(true);
        player.setHealth(player.getMaxHealth() / 2);
        player.removeAllEffects();
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 1));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1f, 0.8f);
        announce(player.getServer(), "second_opinion", player.getDisplayName());
    }

    /** The first stack of this artifact anywhere in the player's inventory, or empty. */
    public static ItemStack find(Player player, Artifact artifact) {
        for (var list : List.of(player.getInventory().items, player.getInventory().offhand, player.getInventory().armor))
            for (ItemStack stack : list) if (stack.getItem() instanceof ArtifactItem item && item.artifact() == artifact) return stack;
        return ItemStack.EMPTY;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LASTING.remove(event.getEntity().getUUID());
        List<Timed> timed = TIMED.remove(event.getEntity().getUUID());
        if (timed != null) for (Timed t : timed) {
            AttributeInstance instance = event.getEntity().getAttribute(t.attribute());
            if (instance != null) instance.removeModifier(t.id());
        }
    }
}
