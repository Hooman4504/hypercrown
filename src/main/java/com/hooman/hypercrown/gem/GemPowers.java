package com.hooman.hypercrown.gem;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.WeaponTrace;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static com.hooman.hypercrown.gem.GemTuning.*;

/**
 * The two everyday layers of a catastrophe gem held in the offhand: a passive, always on while it is there, and an
 * ability on the gem ability key. Its third layer, the ultimate, is the gem's original activation (see
 * {@link GemActivationHandler}). Each gem's three layers share a theme without repeating each other:
 *
 * <pre>
 * Gem                 Passive                                        Ability
 * Celestial Sapphire  Starmark: hits make the target glow           Guiding Star: reveal enemies, speed up allies
 * Apocalyptic Ruby    Ember Heart: less fire damage                 Overheat: Strength and burning hits, then Weakness
 * Void Emerald        Void Pull: drops and experience drift to you  Fold: swap places with a target
 * Thunder Diamond     Static: built by sprinting and hits           Arc Dash: spend it on a dash through enemies
 * Frost Topaz         Rime Skin: no freezing; attackers chilled     Ice Wall: a short-lived wall of frosted ice
 * Solar Opal          Sunlit: store sunlight and mend in the sun    Radiant Flash: spend it to blind, burn undead, heal
 * Shadow Amethyst     Umbral: invisible while sneaking in the dark  Shadowstep: behind a target, next hit harder
 * Tectonic Jade       Stoneblood: knockback resistance standing     Earthen Bulwark: Resistance II, unmovable, slow
 * Wind Sapphire       Featherfall: falls count for less             Updraft: lift yourself, push enemies away
 * Time Quartz         Borrowed Time: cooldowns 10% shorter          Moment Anchor: mark a spot, return to it
 * </pre>
 *
 * Everything runs on the server, from the player's real offhand item. A gem only works if gems are enabled, the
 * layer is enabled, its quality allows it ({@link GemQuality}), and it is bound to the player (an unbound gem binds on
 * its first successful ability or ultimate; its passive waits until then). Targets follow {@link GemTargeting}, control
 * follows {@link ControlRules}, and the ice wall follows {@link GemTerrain}, exactly like the ultimates.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class GemPowers {
    private GemPowers() {}

    private static final ResourceLocation STONEBLOOD = HypercrownMod.id("stoneblood"), BULWARK = HypercrownMod.id("earthen_bulwark");

    /** The usable gem in a player's offhand: which gem, the stack, whether it is enhanced, and its quality. */
    public record Held(CatastropheGem gem, ItemStack stack, boolean enhanced, GemQuality quality) {}

    /** The catastrophe gem in the offhand, whatever its state; null if there is none. */
    public static @Nullable Held offhand(Player player) {
        if (player instanceof ServerPlayer serverPlayer && com.hooman.hypercrown.event.CrownContest.excluded(serverPlayer)) return null;
        ItemStack stack = player.getOffhandItem();
        if (!(stack.getItem() instanceof CatastropheGemItem item)) return null;
        return new Held(item.gem(), stack, item.isEnhanced(), GemQuality.of(stack));
    }

    /** The offhand gem if its passive works for this player right now, else null. */
    public static @Nullable Held passive(Player player) {
        if (!HypercrownConfig.SPEC.isLoaded() || !HypercrownConfig.GEMS_ENABLED.get() || !HypercrownConfig.GEM_PASSIVES.get()) return null;
        if (player.isSpectator() || CrownHelper.sealsGems(player)) return null;
        Held held = offhand(player);
        if (held == null || !held.quality().passive()) return null;
        // A banned gem gives nothing.
        if (com.hooman.hypercrown.ban.BanEnforcer.ban(player, held.stack()) != null) return null;
        // The passive needs the gem to be the player's: with binding on, an unbound gem has to be bound by use first.
        if (GemBinding.enabled() ? !GemBinding.ownedBy(held.stack(), player) : false) return null;
        return held;
    }

    private static boolean passive(Player player, CatastropheGem gem) {
        Held held = passive(player);
        return held != null && held.gem() == gem;
    }

    // ------------------------------------------------------------------ the ability key

    /** Why an ability press did nothing, shown to the player. Null when it worked. */
    public static @Nullable String abilityRefusal(ServerPlayer player, @Nullable Held held) {
        if (!HypercrownConfig.GEMS_ENABLED.get()) return "message.hypercrown.gem.disabled";
        if (!HypercrownConfig.GEM_ACTIVES.get()) return "message.hypercrown.gem.ability_disabled";
        if (CrownHelper.sealsGems(player)) return "message.hypercrown.gem.crowned";
        if (held == null) return "message.hypercrown.gem.ability_needs_offhand";
        if (com.hooman.hypercrown.ban.BanEnforcer.ban(player, held.stack()) != null) return "message.hypercrown.gem.banned";
        if (GemActivationHandler.boundToOther(player, held.stack())) return "message.hypercrown.gem.bound_to_other";
        if (!held.quality().ability()) return "message.hypercrown.gem.dormant";
        return null;
    }

    /** The cooldown key of a gem's ability, beside its ultimate's (the gem id) in the player's gem cooldowns. */
    public static String abilityKey(CatastropheGem gem) {
        return "ability_" + gem.id();
    }

    /** The ability's cooldown in ticks, after quality, enhancement, the server multiplier and Borrowed Time. */
    public static int abilityCooldown(Player player, Held held) {
        double ticks = abilitySeconds(held.gem()) * 20.0 * held.quality().abilityCooldown() * HypercrownConfig.GEM_ACTIVE_COOLDOWN_MULTIPLIER.get();
        if (held.enhanced() && HypercrownConfig.GEM_ENHANCEMENTS_ENABLED.get()) ticks *= 0.8;
        return (int) Math.round(ticks * borrowedTime(player) * com.hooman.hypercrown.omen.Omens.cooldownFactor(player));
    }

    /** Time Quartz's passive: cooldowns started while it is in the offhand are 10% shorter. */
    public static double borrowedTime(Player player) {
        return passive(player, CatastropheGem.TIME_QUARTZ) ? BORROWED_TIME_SCALE : 1.0;
    }

    public static int abilitySeconds(CatastropheGem gem) {
        return switch (gem) {
            case CELESTIAL_SAPPHIRE -> GUIDE_COOLDOWN;
            case APOCALYPTIC_RUBY -> OVERHEAT_COOLDOWN;
            case VOID_EMERALD -> FOLD_COOLDOWN;
            case THUNDER_DIAMOND -> ARC_COOLDOWN;
            case FROST_TOPAZ -> ICE_WALL_COOLDOWN;
            case SOLAR_OPAL -> FLASH_COOLDOWN;
            case SHADOW_AMETHYST -> SHADOWSTEP_COOLDOWN;
            case TECTONIC_JADE -> BULWARK_COOLDOWN;
            case WIND_SAPPHIRE -> UPDRAFT_COOLDOWN;
            case TIME_QUARTZ -> ANCHOR_COOLDOWN;
        };
    }

    /** The gem ability key was pressed. Returns whether the ability happened. */
    public static boolean useAbility(ServerPlayer player) {
        Held held = offhand(player);
        String refusal = abilityRefusal(player, held);
        if (refusal != null) {
            tell(player, refusal);
            return false;
        }
        CrownPlayerData data = CrownHelper.data(player);
        long now = player.getServer().overworld().getGameTime();
        long left = data.gemRemaining(abilityKey(held.gem()), now);
        // Moment Anchor's second press (the return) is part of the same use, so its cooldown starts only then.
        boolean anchorReturn = held.gem() == CatastropheGem.TIME_QUARTZ && data.gemAnchorUntil > now;
        if (left > 0 && !anchorReturn) {
            player.displayClientMessage(Component.translatable("message.hypercrown.gem.ability_cooldown",
                    Component.translatable("ability.hypercrown.gem." + held.gem().id()), (left + 19) / 20), true);
            return false;
        }
        String failure = run(player, held, data, now);
        if (failure != null) {
            tell(player, failure);
            return false;
        }
        bind(player, held.stack());
        boolean startsCooldown = held.gem() != CatastropheGem.TIME_QUARTZ || anchorReturn;
        if (startsCooldown) data.startGemCooldown(abilityKey(held.gem()), now, abilityCooldown(player, held));
        GemVisuals.proc(player.serverLevel(), held.gem(), player.position().add(0, player.getBbHeight() * 0.5, 0), 0.8f);
        com.hooman.hypercrown.network.StandActionPayload.send(player, com.hooman.hypercrown.network.StandActionPayload.ABILITY, 18);
        return true;
    }

    private static void bind(ServerPlayer player, ItemStack stack) {
        if (GemBinding.enabled() && !stack.has(ModRegistries.OWNER.get())) {
            stack.set(ModRegistries.OWNER.get(), new CrownOwner(player.getUUID(), player.getGameProfile().getName()));
            GemDuplicates.stamp(player.getServer(), stack);
        }
    }

    /** Runs the held gem's ability. Returns a message key if it couldn't, with nothing spent. */
    private static @Nullable String run(ServerPlayer player, Held held, CrownPlayerData data, long now) {
        ServerLevel level = player.serverLevel();
        return switch (held.gem()) {
            case CELESTIAL_SAPPHIRE -> guidingStar(player, level);
            case APOCALYPTIC_RUBY -> overheat(player, data, now);
            case VOID_EMERALD -> fold(player, level);
            case THUNDER_DIAMOND -> arcDash(player, level, data);
            case FROST_TOPAZ -> iceWall(player, level);
            case SOLAR_OPAL -> radiantFlash(player, level, data);
            case SHADOW_AMETHYST -> shadowstep(player, level, data, now);
            case TECTONIC_JADE -> bulwark(player, data, now);
            case WIND_SAPPHIRE -> updraft(player, level);
            case TIME_QUARTZ -> momentAnchor(player, level, data, now);
        };
    }

    // ------------------------------------------------------------------ abilities

    private static @Nullable String guidingStar(ServerPlayer player, ServerLevel level) {
        Vec3 eye = player.getEyePosition();
        int revealed = 0;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(GUIDE_RANGE))) {
            if (entity == player || entity.distanceToSqr(player) > GUIDE_RANGE * GUIDE_RANGE) continue;
            boolean ally = entity instanceof Player && (entity.isAlliedTo(player) || player.isAlliedTo(entity));
            if (ally && entity.distanceToSqr(player) <= GUIDE_ALLY_RADIUS * GUIDE_ALLY_RADIUS) {
                entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, GUIDE_SPEED_TICKS, 0, false, true, true));
            } else if (!ally && GemTargeting.canAffect(player, entity, false) && WeaponTrace.clearLine(level, eye, entity.getEyePosition(), player)) {
                entity.addEffect(new MobEffectInstance(MobEffects.GLOWING, GUIDE_GLOW_TICKS, 0, false, false, true));
                revealed++;
            }
        }
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, GUIDE_SPEED_TICKS, 0, false, true, true));
        sound(level, player, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.4f);
        player.displayClientMessage(Component.translatable("message.hypercrown.gem.guiding_star", revealed).withStyle(ChatFormatting.AQUA), true);
        return null;
    }

    private static @Nullable String overheat(ServerPlayer player, CrownPlayerData data, long now) {
        data.gemOverheatUntil = now + OVERHEAT_TICKS;
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, OVERHEAT_TICKS, 0, false, true, true));
        sound(player.serverLevel(), player, SoundEvents.BLAZE_SHOOT, 0.7f);
        return null;
    }

    /** The living thing this player is looking straight at, within range, that their gems may affect; or null. */
    public static @Nullable LivingEntity lookTarget(ServerPlayer player, double range) {
        HitResult hit = WeaponTrace.look(player, player.getEyePosition(), player.getLookAngle(), range, 0);
        if (!(hit instanceof EntityHitResult entityHit) || !(entityHit.getEntity() instanceof LivingEntity target)) return null;
        return GemTargeting.canAffect(player, target, false) ? target : null;
    }

    private static @Nullable String fold(ServerPlayer player, ServerLevel level) {
        LivingEntity target = lookTarget(player, FOLD_RANGE);
        if (target == null) return "message.hypercrown.gem.no_target_entity";
        if (GemTargeting.isBoss(target)) return "message.hypercrown.gem.fold_boss";
        Vec3 mine = player.position(), theirs = target.position();
        float yaw = player.getYRot(), pitch = player.getXRot();
        target.teleportTo(mine.x, mine.y, mine.z);
        target.hurtMarked = true;
        player.teleportTo(level, theirs.x, theirs.y, theirs.z, yaw, pitch);
        player.resetFallDistance();
        GemVisuals.proc(level, CatastropheGem.VOID_EMERALD, mine.add(0, 1, 0), 1.0f);
        sound(level, player, SoundEvents.ENDERMAN_TELEPORT, 0.8f);
        return null;
    }

    /** Where Arc Dash ends: along the horizontal look, as far as the static allows, stopping short of anything solid. */
    public static Vec3 arcEnd(ServerPlayer player, int charge) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-6) return player.position();
        flat = flat.normalize();
        double reach = ARC_BASE_DISTANCE + ARC_EXTRA_DISTANCE * charge / (double) STATIC_MAX;
        Vec3 end = player.position();
        for (double step = 0.5; step <= reach; step += 0.5) {
            Vec3 next = player.position().add(flat.scale(step));
            if (!player.level().noCollision(player, player.getBoundingBox().move(next.subtract(player.position())))) break;
            end = next;
        }
        return end;
    }

    private static @Nullable String arcDash(ServerPlayer player, ServerLevel level, CrownPlayerData data) {
        if (data.gemStatic < ARC_MIN_STATIC) return "message.hypercrown.gem.arc_needs_static";
        int charge = data.gemStatic;
        data.gemStatic = 0;
        Vec3 start = player.position(), end = arcEnd(player, charge);
        double damage = (ARC_BASE_DAMAGE + ARC_EXTRA_DAMAGE * charge / (double) STATIC_MAX) * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        DamageSource source = GemTargeting.source(level, player);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(ARC_HIT_RADIUS).expandTowards(0, player.getBbHeight(), 0))) {
            if (!GemTargeting.canAffect(player, entity, false) || !entity.getBoundingBox().inflate(ARC_HIT_RADIUS).clip(start.add(0, 1, 0), end.add(0, 1, 0)).isPresent()
                    && !entity.getBoundingBox().inflate(ARC_HIT_RADIUS).contains(end.add(0, 1, 0))) continue;
            GemTargeting.hurt(entity, source, damage, player, budget);
            ControlRules.slow(entity, 1, ARC_SLOW_TICKS);
        }
        player.teleportTo(level, end.x, end.y, end.z, player.getYRot(), player.getXRot());
        player.resetFallDistance();
        GemVisuals.proc(level, CatastropheGem.THUNDER_DIAMOND, end.add(0, 1, 0), 1.0f);
        sound(level, player, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.3f);
        return null;
    }

    /** The spots Ice Wall fills: a wall across the player's facing, a few blocks ahead. */
    public static List<BlockPos> iceWall(ServerPlayer player) {
        Direction facing = player.getDirection();
        Direction across = facing.getClockWise();
        BlockPos center = player.blockPosition().relative(facing, ICE_WALL_DISTANCE);
        List<BlockPos> spots = new java.util.ArrayList<>();
        for (int w = -ICE_WALL_WIDTH / 2; w <= ICE_WALL_WIDTH / 2; w++)
            for (int h = 0; h < ICE_WALL_HEIGHT; h++) spots.add(center.relative(across, w).above(h));
        return spots;
    }

    private static @Nullable String iceWall(ServerPlayer player, ServerLevel level) {
        GemTerrain.Session terrain = GemTerrain.begin(level, player);
        List<BlockPos> placed = new java.util.ArrayList<>();
        for (BlockPos pos : iceWall(player)) {
            if (!level.isLoaded(pos) || !level.getBlockState(pos).canBeReplaced()) continue;
            if (!level.getEntities(null, new AABB(pos)).isEmpty()) continue; // never inside anyone
            if (terrain.replaceSoft(pos, Blocks.FROSTED_ICE.defaultBlockState())) placed.add(pos.immutable());
        }
        if (placed.isEmpty()) return GemTerrain.mayAlterTerrain(level) ? "message.hypercrown.gem.ice_wall_blocked" : "message.hypercrown.gem.ice_wall_no_terrain";
        com.hooman.hypercrown.weapon.WeaponTasks.add(new Thaw(level, player, placed, ICE_WALL_TICKS));
        sound(level, player, SoundEvents.GLASS_PLACE, 0.6f);
        return null;
    }

    /** Melts an ice wall back to air when its time is up, only where it is still the ice it placed. */
    private static final class Thaw implements com.hooman.hypercrown.weapon.WeaponTasks.Task {
        private final ServerLevel level;
        private final @Nullable ServerPlayer user;
        private final List<BlockPos> spots;
        private int ticks;

        private Thaw(ServerLevel level, @Nullable ServerPlayer user, List<BlockPos> spots, int ticks) {
            this.level = level;
            this.user = user;
            this.spots = spots;
            this.ticks = ticks;
        }

        @Override public ServerLevel level() { return level; }

        @Override
        public boolean tick() {
            if (--ticks > 0) return false;
            release();
            return true;
        }

        @Override
        public void release() {
            // Straight to air, bypassing the edit queue: removing this ability's own ice must not depend on terrain rules.
            for (BlockPos pos : spots)
                if (level.isLoaded(pos) && level.getBlockState(pos).is(Blocks.FROSTED_ICE)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    private static @Nullable String radiantFlash(ServerPlayer player, ServerLevel level, CrownPlayerData data) {
        if (data.gemSunlight < FLASH_MIN_SUN) return "message.hypercrown.gem.flash_needs_sun";
        int spent = data.gemSunlight;
        data.gemSunlight = 0;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(FLASH_RADIUS))) {
            if (entity.distanceToSqr(player) > FLASH_RADIUS * FLASH_RADIUS || !GemTargeting.canAffect(player, entity, false)) continue;
            entity.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, FLASH_BLIND_TICKS, 0, false, true, true));
            if (entity.isInvertedHealAndHarm()) entity.igniteForSeconds(FLASH_IGNITE_SECONDS); // the undead
        }
        player.heal((float) (spent * FLASH_HEAL_PER_SUN));
        GemVisuals.proc(level, CatastropheGem.SOLAR_OPAL, player.position().add(0, 1, 0), 1.4f);
        sound(level, player, SoundEvents.BEACON_POWER_SELECT, 1.6f);
        return null;
    }

    /** Where Shadowstep puts the player: just past the target, on the far side from them, if there is room; else null. */
    public static @Nullable Vec3 behind(ServerPlayer player, LivingEntity target) {
        Vec3 away = target.position().subtract(player.position());
        Vec3 flat = new Vec3(away.x, 0, away.z);
        if (flat.lengthSqr() < 1e-4) return null;
        flat = flat.normalize();
        for (double gap = target.getBbWidth() / 2 + 1.0; gap <= target.getBbWidth() / 2 + 2.5; gap += 0.5) {
            Vec3 spot = target.position().add(flat.scale(gap));
            if (player.level().noCollision(player, player.getBoundingBox().move(spot.subtract(player.position())))) return spot;
        }
        return null;
    }

    private static @Nullable String shadowstep(ServerPlayer player, ServerLevel level, CrownPlayerData data, long now) {
        LivingEntity target = lookTarget(player, SHADOWSTEP_RANGE);
        if (target == null) return "message.hypercrown.gem.no_target_entity";
        Vec3 spot = behind(player, target);
        if (spot == null) return "message.hypercrown.gem.shadowstep_blocked";
        Vec3 from = player.position();
        Vec3 face = target.position().subtract(spot);
        float yaw = (float) (Math.toDegrees(Math.atan2(-face.x, face.z)));
        player.teleportTo(level, spot.x, spot.y, spot.z, yaw, player.getXRot());
        player.resetFallDistance();
        data.gemShadowStrikeUntil = now + SHADOWSTEP_STRIKE_TICKS;
        GemVisuals.proc(level, CatastropheGem.SHADOW_AMETHYST, from.add(0, 1, 0), 0.8f);
        sound(level, player, SoundEvents.ENDERMAN_TELEPORT, 0.5f);
        return null;
    }

    private static @Nullable String bulwark(ServerPlayer player, CrownPlayerData data, long now) {
        data.gemBulwarkUntil = now + BULWARK_TICKS;
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, BULWARK_TICKS, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BULWARK_TICKS, 1, false, true, true));
        sound(player.serverLevel(), player, SoundEvents.ANVIL_LAND, 0.6f);
        return null;
    }

    private static @Nullable String updraft(ServerPlayer player, ServerLevel level) {
        player.setDeltaMovement(player.getDeltaMovement().x, UPDRAFT_LIFT, player.getDeltaMovement().z);
        player.hurtMarked = true;
        player.resetFallDistance();
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, UPDRAFT_SLOW_FALL_TICKS, 0, false, true, true));
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(UPDRAFT_PUSH_RADIUS))) {
            if (entity.distanceToSqr(player) > UPDRAFT_PUSH_RADIUS * UPDRAFT_PUSH_RADIUS || !GemTargeting.canAffect(player, entity, false)) continue;
            Vec3 away = entity.position().subtract(player.position());
            Vec3 flat = new Vec3(away.x, 0, away.z);
            if (flat.lengthSqr() < 1e-4) flat = new Vec3(1, 0, 0);
            flat = flat.normalize().scale(UPDRAFT_PUSH);
            entity.push(flat.x, 0.2, flat.z);
            entity.hurtMarked = true;
        }
        sound(level, player, SoundEvents.BREEZE_JUMP, 1.0f);
        return null;
    }

    private static @Nullable String momentAnchor(ServerPlayer player, ServerLevel level, CrownPlayerData data, long now) {
        if (data.gemAnchorUntil <= now || data.gemAnchorPos == null) {
            data.gemAnchorPos = player.position();
            data.gemAnchorDim = level.dimension();
            data.gemAnchorUntil = now + ANCHOR_TICKS;
            sound(level, player, SoundEvents.BELL_BLOCK, 1.8f);
            player.displayClientMessage(Component.translatable("message.hypercrown.gem.anchor_set", ANCHOR_TICKS / 20).withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return null;
        }
        Vec3 back = data.gemAnchorPos;
        data.gemAnchorUntil = -1;
        data.gemAnchorPos = null;
        if (!level.dimension().equals(data.gemAnchorDim)) return "message.hypercrown.gem.anchor_lost";
        if (back.distanceTo(player.position()) > ANCHOR_RANGE) return "message.hypercrown.gem.anchor_lost";
        if (!level.noCollision(player, player.getBoundingBox().move(back.subtract(player.position())))) return "message.hypercrown.gem.anchor_lost";
        Vec3 from = player.position();
        player.teleportTo(level, back.x, back.y, back.z, player.getYRot(), player.getXRot());
        player.resetFallDistance();
        GemVisuals.proc(level, CatastropheGem.TIME_QUARTZ, from.add(0, 1, 0), 0.8f);
        sound(level, player, SoundEvents.BELL_RESONATE, 1.4f);
        return null;
    }

    private static void sound(ServerLevel level, ServerPlayer player, SoundEvent sound, float pitch) {
        level.playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 1.0f, pitch);
    }

    private static void sound(ServerLevel level, ServerPlayer player, net.minecraft.core.Holder<SoundEvent> sound, float pitch) {
        level.playSound(null, player.blockPosition(), sound.value(), SoundSource.PLAYERS, 1.0f, pitch);
    }

    private static void tell(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.RED), true);
    }

    // ------------------------------------------------------------------ passives

    /** Every tick, for every player: the passive of the gem in their offhand, and whatever its ability left running. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        tickPassive(player);
    }

    public static void tickPassive(ServerPlayer player) {
        CrownPlayerData data = CrownHelper.data(player);
        long now = player.getServer().overworld().getGameTime();
        Held held = passive(player);
        CatastropheGem gem = held == null ? null : held.gem();
        boolean second = now % 20 == 0;

        // Overheat ends in Weakness, whatever is in the offhand by then.
        if (data.gemOverheatUntil > 0 && now >= data.gemOverheatUntil) {
            data.gemOverheatUntil = -1;
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, OVERHEAT_AFTER_TICKS, 0, false, true, true));
        }
        if (data.gemAnchorUntil > 0 && now >= data.gemAnchorUntil) {
            data.gemAnchorUntil = -1;
            data.gemAnchorPos = null;
            player.displayClientMessage(Component.translatable("message.hypercrown.gem.anchor_faded").withStyle(ChatFormatting.GRAY), true);
        }
        knockbackResistance(player, data, now, gem == CatastropheGem.TECTONIC_JADE);

        // Static fades whenever it isn't being built: not sprinting, or no Thunder Diamond in the offhand.
        if (second && (gem != CatastropheGem.THUNDER_DIAMOND || !player.isSprinting())) data.gemStatic = Math.max(0, data.gemStatic - STATIC_DECAY);
        if (gem == null) return;
        switch (gem) {
            case VOID_EMERALD -> { if (now % 2 == 0) voidPull(player); }
            case THUNDER_DIAMOND -> {
                if (second && player.isSprinting()) data.gemStatic = Math.min(STATIC_MAX, data.gemStatic + STATIC_PER_SECOND);
                if (data.gemStatic >= STATIC_SPEED_AT && second)
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 0, false, false, true));
            }
            // Only powder snow: freezing from a gem or weapon still works on the holder.
            case FROST_TOPAZ -> { if (player.isInPowderSnow) player.setTicksFrozen(0); }
            case SOLAR_OPAL -> {
                if (second && sunlit(player)) {
                    data.gemSunlight = Math.min(SUN_STORE_MAX, data.gemSunlight + SUN_PER_SECOND);
                    if (now % SUN_HEAL_INTERVAL == 0) player.heal((float) SUN_HEAL);
                }
            }
            case SHADOW_AMETHYST -> {
                if (now % 10 == 0 && umbral(player, data, now))
                    player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, UMBRAL_REFRESH_TICKS, 0, false, false, true));
            }
            default -> {}
        }
    }

    /** Whether the Solar Opal's holder is standing in direct sunlight. */
    public static boolean sunlit(Player player) {
        var level = player.level();
        return level.isDay() && !level.isRaining() && level.canSeeSky(BlockPos.containing(player.getEyePosition()));
    }

    /** Whether Umbral hides the Shadow Amethyst's holder: sneaking, in the dark, and not just after attacking. */
    public static boolean umbral(Player player, CrownPlayerData data, long now) {
        return player.isCrouching() && now >= data.gemShadowLockoutUntil
                && player.level().getMaxLocalRawBrightness(player.blockPosition()) <= UMBRAL_LIGHT;
    }

    private static void voidPull(ServerPlayer player) {
        Vec3 center = player.position().add(0, 0.5, 0);
        AABB box = player.getBoundingBox().inflate(DRIFT_RADIUS);
        for (Entity entity : player.level().getEntities(player, box, e -> e instanceof ItemEntity || e instanceof ExperienceOrb)) {
            if (entity.distanceToSqr(center) > DRIFT_RADIUS * DRIFT_RADIUS || entity.distanceToSqr(center) < 1) continue;
            if (entity instanceof ItemEntity item && (item.hasPickUpDelay() || item.getTarget() != null && !player.getUUID().equals(item.getTarget()))) continue;
            Vec3 pull = center.subtract(entity.position()).normalize().scale(DRIFT_SPEED);
            entity.setDeltaMovement(entity.getDeltaMovement().add(pull));
            entity.hasImpulse = true;
        }
    }

    private static void knockbackResistance(ServerPlayer player, CrownPlayerData data, long now, boolean jade) {
        AttributeInstance resistance = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (resistance == null) return;
        boolean standing = jade && player.onGround() && !player.isSprinting();
        update(resistance, STONEBLOOD, standing ? STONEBLOOD_RESISTANCE : 0);
        update(resistance, BULWARK, data.gemBulwarkUntil > now ? 1.0 : 0);
    }

    private static void update(AttributeInstance attribute, ResourceLocation id, double amount) {
        AttributeModifier existing = attribute.getModifier(id);
        if (amount <= 0) {
            if (existing != null) attribute.removeModifier(id);
        } else if (existing == null || existing.amount() != amount) {
            attribute.addOrUpdateTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    // ------------------------------------------------------------------ passives and abilities that react to fights

    /**
     * A melee blow: a player's or a mob's own attack, not an arrow, a gem, an ability or a proc. The passives that react
     * to hits only count these, so that an ability's damage (Arc Dash, say) can't feed them.
     */
    public static boolean melee(DamageSource source) {
        return source.getDirectEntity() != null && source.getDirectEntity() == source.getEntity()
                && (source.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK) || source.is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK)
                || source.is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK_NO_AGGRO));
    }

    /** Melee hits the holder lands: Starmark, Static, and Overheat's burning blows. */
    @SubscribeEvent
    public static void onHit(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !melee(event.getSource())
                || event.getNewDamage() <= 0 || event.getEntity() == player) return;
        LivingEntity target = event.getEntity();
        CrownPlayerData data = CrownHelper.data(player);
        long now = player.getServer().overworld().getGameTime();
        Held held = passive(player);
        if (held != null && held.gem() == CatastropheGem.CELESTIAL_SAPPHIRE && player.getAttackStrengthScale(0.5f) >= 0.9f
                && GemTargeting.canAffect(player, target, false))
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, STARMARK_TICKS, 0, false, false, true));
        if (held != null && held.gem() == CatastropheGem.THUNDER_DIAMOND)
            data.gemStatic = Math.min(STATIC_MAX, data.gemStatic + STATIC_PER_HIT);
        if (data.gemOverheatUntil > now && GemTargeting.canAffect(player, target, false))
            target.igniteForSeconds(OVERHEAT_IGNITE_SECONDS);
    }

    /** Damage the holder takes or deals before it lands: Ember Heart, and Shadowstep's harder next blow. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        if (event.getEntity() instanceof ServerPlayer victim && source.is(DamageTypeTags.IS_FIRE) && passive(victim, CatastropheGem.APOCALYPTIC_RUBY))
            event.setAmount((float) (event.getAmount() * EMBER_FIRE_SCALE));
        if (source.getEntity() instanceof ServerPlayer attacker && melee(source) && event.getEntity() != attacker) {
            CrownPlayerData data = CrownHelper.data(attacker);
            long now = attacker.getServer().overworld().getGameTime();
            if (data.gemShadowStrikeUntil > now) {
                data.gemShadowStrikeUntil = -1;
                event.setAmount((float) (event.getAmount() + SHADOWSTEP_BONUS * HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get()));
            }
        }
    }

    /** Rime Skin: whoever strikes the Frost Topaz's holder in melee is chilled, at most once every few seconds. */
    @SubscribeEvent
    public static void onHurt(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer victim) || !(event.getSource().getEntity() instanceof LivingEntity attacker)
                || !melee(event.getSource()) || attacker == victim || !passive(victim, CatastropheGem.FROST_TOPAZ)) return;
        CrownPlayerData data = CrownHelper.data(victim);
        long now = victim.getServer().overworld().getGameTime();
        if (now - data.gemLastChill < RIME_CHILL_INTERVAL || !GemTargeting.canAffect(victim, attacker, false)) return;
        data.gemLastChill = now;
        ControlRules.slow(attacker, 0, RIME_CHILL_TICKS);
    }

    /** Attacking breaks Umbral for a moment. */
    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CrownPlayerData data = CrownHelper.data(player);
        data.gemShadowLockoutUntil = player.getServer().overworld().getGameTime() + UMBRAL_LOCKOUT_TICKS;
        if (passive(player, CatastropheGem.SHADOW_AMETHYST)) player.removeEffect(MobEffects.INVISIBILITY);
    }

    /** Featherfall: falls count for fewer blocks, and the rest for half. */
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !passive(player, CatastropheGem.WIND_SAPPHIRE)) return;
        event.setDistance((float) Math.max(0, event.getDistance() - FEATHERFALL_BLOCKS));
        event.setDamageMultiplier((float) (event.getDamageMultiplier() * FEATHERFALL_SCALE));
    }
}
