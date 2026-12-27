package com.hooman.hypercrown.ability;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.dev.DeveloperToolService;
import com.hooman.hypercrown.gem.GemProtection;
import com.hooman.hypercrown.network.ModNetwork;
import com.hooman.hypercrown.crown.CrownGems;
import com.hooman.hypercrown.crown.CrownTuning;
import com.hooman.hypercrown.crown.CrownVisuals;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.ControlRules;
import com.hooman.hypercrown.gem.GemTargeting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-side logic for keybind abilities. All validation happens here. The Hypercrown's ten abilities each come from
 * a gem set in it ({@link CrownGems}); their strength follows the crown's resonance, and what they do to others follows
 * the gem rules ({@link GemTargeting}). Their visuals are sent to clients as shader effects ({@link CrownVisuals});
 * only teleports also keep their particles.
 */
public final class ActiveAbilities {
    private static final DustParticleOptions CROWN_GOLD =
            new DustParticleOptions(new Vector3f(1.0f, 0.78f, 0.18f), 1.15f);
    private static final DustParticleOptions CROWN_VIOLET =
            new DustParticleOptions(new Vector3f(0.62f, 0.24f, 1.0f), 0.95f);

    private ActiveAbilities() {
    }

    public static void handle(ServerPlayer p, Ability ability, boolean sneaking, boolean released) {
        if (!released && ability.active && tellBanned(p, ability)) return;
        // A move still locked in this crown says what unlocks it.
        if (CrownHelper.locked(p, ability)) {
            if (!released && CrownHelper.isCrownActive(p) && CrownHelper.onActiveGem(p, ability)) tellLocked(p, ability);
            return;
        }
        if (!ability.active || !CrownHelper.has(p, ability)) return;
        CrownPlayerData data = CrownHelper.data(p);
        // Only the moves of the gem the crown is switched to are on its keys.
        if (!CrownHelper.onActiveGem(p, ability)) {
            if (ability == Ability.ENERGY_BEAM) dropBeamCharge(p);
            if (ability == Ability.BACKBLAST) RubyMoves.takeCharge(p, 0);
            return;
        }
        long now = CrownHelper.serverTime(p);

        // Shadowstalk's key steps into the shadows or back out; in them, the crown's other moves are out of reach.
        if (ability == Ability.SHADOWSTALK) {
            if (released) return;
            boolean wasIn = Shadowstalk.phased(p);
            if (Shadowstalk.toggle(p) && !wasIn) {
                markUsed(p, data, ability);
                ModNetwork.syncTo(p);
            }
            return;
        }
        if (Shadowstalk.phased(p)) {
            if (ability == Ability.ENERGY_BEAM) dropBeamCharge(p);
            if (ability == Ability.BACKBLAST) RubyMoves.takeCharge(p, 0);
            if (!released) p.displayClientMessage(Component.translatable("message.hypercrown.shadowstalk.busy"), true);
            return;
        }

        if (ability == Ability.ENERGY_BEAM) {
            handleBeam(p, data, now, released);
            return;
        }
        // Backblast is charged: the press starts it, letting go fires it.
        if (ability == Ability.BACKBLAST) {
            handleBackblast(p, data, now, released);
            return;
        }
        // Shadow Summon keeps its own count: only summoning starts the cooldown (storing and marking a corner are free).
        if (ability == Ability.SHADOW_SUMMON) {
            if (released) return;
            ShadowSummon.Result result = ShadowSummon.use(p, sneaking, data.remaining(ability, now));
            if (result == ShadowSummon.Result.SUMMONED) data.startCooldown(ability, now, cooldown(p, ability));
            if (result != ShadowSummon.Result.NONE) {
                markUsed(p, data, ability);
                flareAura(p, ability);
                ModNetwork.syncTo(p);
            }
            return;
        }
        // Zero Hook: the press throws the hook; letting go of the key ends a swing. A miss shortens the hook's cooldown when
        // the hook comes back empty, and a dive that ends in the wave spends the wave's cooldown instead (ZeroHook).
        if (ability == Ability.ZERO_HOOK) {
            ZeroHook.Result result = ZeroHook.use(p, sneaking, released, data, now);
            if (result != ZeroHook.Result.NONE) {
                markUsed(p, data, ability);
                flareAura(p, ability);
                ModNetwork.syncTo(p);
            }
            return;
        }
        // Star Wheel's key throws the star, or catches it coming back and throws it again; the cooldown starts when the
        // run of throws ends (StarWheel).
        if (ability == Ability.STAR_WHEEL) {
            if (released) return;
            StarWheel.Result result = StarWheel.use(p, data, now);
            if (result == StarWheel.Result.THROWN) {
                markUsed(p, data, ability);
                flareAura(p, ability);
            }
            return;
        }
        // Shooting Star's key starts the flight, or ends it; only starting it starts the cooldown.
        if (ability == Ability.SHOOTING_STAR) {
            if (released) return;
            if (ShootingStar.use(p, data.remaining(ability, now))) {
                data.startCooldown(ability, now, cooldown(p, ability));
                markUsed(p, data, ability);
                flareAura(p, ability);
                ModNetwork.syncTo(p);
            }
            return;
        }
        // The Permafrost Bow's key makes the bow; its cooldown starts when the bow is gone (PermafrostBow).
        if (ability == Ability.PERMAFROST) {
            if (released) return;
            if (PermafrostBow.use(p, data, now) == PermafrostBow.Result.MADE) {
                markUsed(p, data, ability);
                flareAura(p, ability);
                ModNetwork.syncTo(p);
            }
            return;
        }
        // Glaciate's key makes an ice weapon or shield, or changes the one out to the next form; its cooldown starts when
        // the ice breaks (Glaciate).
        if (ability == Ability.GLACIATE) {
            if (released) return;
            Glaciate.Result result = Glaciate.use(p, data, now);
            if (result == Glaciate.Result.MADE) {
                markUsed(p, data, ability);
                flareAura(p, ability);
            }
            if (result != Glaciate.Result.NONE) ModNetwork.syncTo(p);
            return;
        }
        // Guiding Light's key starts it; while it lasts, the key only says how long is left.
        if (ability == Ability.GUIDING_LIGHT) {
            if (released) return;
            if (GuidingLight.use(p, data.remaining(ability, now))) {
                data.startCooldown(ability, now, cooldown(p, ability));
                markUsed(p, data, ability);
                flareAura(p, ability);
                ModNetwork.syncTo(p);
            }
            return;
        }
        // Pocket Dimension's key opens a gateway, or closes the one that is open; only opening one starts the cooldown.
        if (ability == Ability.POCKET_DIMENSION) {
            if (released) return;
            if (com.hooman.hypercrown.pocket.PocketGateways.use(p, data.remaining(ability, now))) {
                data.startCooldown(ability, now, cooldown(p, ability));
                markUsed(p, data, ability);
                flareAura(p, ability);
                ModNetwork.syncTo(p);
            }
            return;
        }
        // The ultimates pick their target on the crown's map: the key opens it, once the server has checked they can be
        // used now; the target comes back in target(). Hyperwarp's key again, while space cracks, calls it off.
        if (ability.ultimate()) {
            if (released) return;
            if (ability == Ability.HYPERWARP && Hyperwarp.cancel(p)) return;
            if (ability == Ability.TRUE_ORBITAL && TrueOrbital.pending(p)) {
                p.displayClientMessage(Component.translatable("message.hypercrown.true_orbital.coming"), true);
                return;
            }
            long left = data.remaining(ability, now);
            if (left > 0) {
                p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                        Component.translatable(ability.langKey()), CrownHelper.timeLeft(left)), true);
                return;
            }
            // Whiteout needs no map: it rages about the wearer, from the moment the key is pressed.
            if (ability == Ability.WHITEOUT) {
                if (Whiteout.use(p)) {
                    data.startCooldown(ability, now, cooldown(p, ability));
                    markUsed(p, data, ability);
                    flareAura(p, ability);
                    ModNetwork.syncTo(p);
                }
                return;
            }
            if (ability == Ability.HYPERWARP ? Hyperwarp.canStart(p) : TrueOrbital.canStart(p)) openMap(p, ability);
            return;
        }
        // Black Hole is held: letting go of its key closes the hole, quietly, whatever the cooldown. A press while one is
        // open (a key's own repeat) does nothing.
        if (ability == Ability.BLACK_HOLE && released) {
            CrownBlackHole.cancel(p);
            return;
        }
        if (ability == Ability.BLACK_HOLE && CrownBlackHole.openFor(p.getUUID()) != null) return;
        if (released) return;

        long left = data.remaining(ability, now);
        if (left > 0) {
            p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                    Component.translatable(ability.langKey()), CrownHelper.timeLeft(left)), true);
            return;
        }
        boolean consumed = switch (ability) {
            case HYPERSTEP -> hyperstep(p);
            case HYPERBREAK -> hyperbreak(p, data, now);
            case CROWN_GUARD -> guard(p, data, now);
            case TACTICAL_AWARENESS -> awareness(p);
            case BLINK -> blink(p);
            case PHASE_DASH -> phaseDash(p);
            case ANCHOR -> anchor(p, data, sneaking);
            case TIME_SNARE -> timeSnare(p);
            case CHAIN_LIGHTNING -> chainLightning(p);
            case WEATHER_CONTROL -> weather(p);
            case THIRD_LAW -> RubyMoves.thirdLaw(p);
            case LIFTOFF -> RubyMoves.liftoff(p);
            case CORONA -> corona(p, data, now);
            case BLACK_HOLE -> CrownBlackHole.cast(p);
            case REAP -> reap(p, data, now);
            default -> false;
        };
        if (consumed) {
            data.startCooldown(ability, now, cooldown(p, ability));
            markUsed(p, data, ability);
            playActivationSound(p, ability);
            flareAura(p, ability);
            ModNetwork.syncTo(p);
        }
    }

    /** Opens the crown's map on the wearer's screen, to pick an ultimate's target. */
    private static void openMap(ServerPlayer p, Ability ability) {
        // Their own respawn point, or (with none set) the world's spawn, if it is in this dimension.
        BlockPos respawn = p.getRespawnPosition();
        boolean here = respawn != null && p.getRespawnDimension() == p.level().dimension();
        if (respawn == null && p.level().dimension() == Level.OVERWORLD) {
            respawn = p.serverLevel().getSharedSpawnPos();
            here = true;
        }
        CrownHelper.send(p, new com.hooman.hypercrown.network.CrownMapPayload(ability.ordinal(),
                ability == Ability.HYPERWARP ? Hyperwarp.limit() : 0, here, here ? respawn.getX() : 0, here ? respawn.getZ() : 0));
    }

    /**
     * The target picked on the crown's map for an ultimate: everything is checked again (the map may have been open a
     * while), then the move begins. Its own code starts the cooldown, when it is spent ({@link #spend}).
     */
    public static void target(ServerPlayer p, Ability ability, int x, int z, @org.jetbrains.annotations.Nullable Integer y) {
        if (!ability.ultimate() || !CrownHelper.has(p, ability) || !CrownHelper.onActiveGem(p, ability) || tellBanned(p, ability)) return;
        if (Shadowstalk.phased(p)) {
            p.displayClientMessage(Component.translatable("message.hypercrown.shadowstalk.busy"), true);
            return;
        }
        CrownPlayerData data = CrownHelper.data(p);
        long left = data.remaining(ability, CrownHelper.serverTime(p));
        if (left > 0) {
            p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                    Component.translatable(ability.langKey()), CrownHelper.timeLeft(left)), true);
            return;
        }
        boolean started = ability == Ability.HYPERWARP ? Hyperwarp.start(p, x, z, y) : TrueOrbital.start(p, x, z);
        if (started) flareAura(p, ability);
    }

    /** A move that keeps its own time spends its cooldown now: started, marked as used, and the client told. */
    public static void spend(ServerPlayer p, Ability ability) {
        CrownPlayerData data = CrownHelper.data(p);
        data.startCooldown(ability, CrownHelper.serverTime(p), cooldown(p, ability));
        markUsed(p, data, ability);
        ModNetwork.syncTo(p);
    }

    /**
     * An ability's cooldown for this player: the configured one, shortened by an enhanced gem in its socket (x0.8), an
     * offhand Time Quartz and an ascended wearer.
     */
    /** Tells the wearer that this move is still locked in their crown, and which Crown Upgrader unlocks it. */
    private static void tellLocked(ServerPlayer p, Ability ability) {
        int tier = com.hooman.hypercrown.crown.CrownMoves.tier(com.hooman.hypercrown.crown.CrownMoves.slotOf(ability));
        p.displayClientMessage(Component.translatable("message.hypercrown.move_locked", Component.translatable(ability.langKey()),
                upgraderName(tier)).withStyle(net.minecraft.ChatFormatting.GRAY), true);
    }

    private static Component upgraderName(int tier) {
        return com.hooman.hypercrown.registry.ModRegistries.upgrader(tier).getDescription();
    }

    /** Tells the wearer that this move is banned (the crown, or the gem it comes from). Returns whether it is. */
    private static boolean tellBanned(ServerPlayer p, Ability ability) {
        net.minecraft.world.item.ItemStack crown = CrownHelper.wornCrown(p);
        if (crown.isEmpty()) return false;
        com.hooman.hypercrown.ban.Ban ban = com.hooman.hypercrown.ban.BanEnforcer.ban(p, crown);
        if (ban != null) {
            com.hooman.hypercrown.ban.BanEnforcer.tell(p, ban, crown.getHoverName());
            return true;
        }
        com.hooman.hypercrown.gem.CatastropheGem gem = com.hooman.hypercrown.crown.CrownGems.source(ability);
        if (gem == null || !CrownHelper.isHypercrown(p) || !com.hooman.hypercrown.crown.CrownGems.has(crown, gem)) return false;
        ban = com.hooman.hypercrown.ban.BanEnforcer.gem(p, gem);
        if (ban == null) return false;
        com.hooman.hypercrown.ban.BanEnforcer.tell(p, ban, gem.stack().getHoverName());
        return true;
    }

    public static int cooldown(ServerPlayer p, Ability ability) {
        return cooldown(p, ability, HypercrownConfig.cooldownTicks(ability));
    }

    /** A cooldown of {@code baseTicks} for this ability, with everything that shortens or lengthens cooldowns applied. */
    public static int cooldown(ServerPlayer p, Ability ability, int baseTicks) {
        double ticks = com.hooman.hypercrown.event.CrownSeasons.cooldown(p, baseTicks)
                * com.hooman.hypercrown.gem.GemPowers.borrowedTime(p) * com.hooman.hypercrown.omen.Omens.cooldownFactor(p);
        CatastropheGem gem = CrownGems.source(ability);
        CrownGems.Socketed socket = gem == null ? null : CrownGems.find(CrownHelper.wornCrown(p), gem);
        if (socket != null && socket.enhanced() && HypercrownConfig.GEM_ENHANCEMENTS_ENABLED.get()) ticks *= 0.8;
        return (int) Math.round(ticks);
    }

    /** A Hypercrown move flares the aura of its gem about the wearer, as a gem's ability flares its own. */
    private static void flareAura(ServerPlayer player, Ability ability) {
        if (CrownHelper.isHypercrown(player)) com.hooman.hypercrown.crown.Hyperswap.used(CrownHelper.wornCrown(player), ability);
        if (CrownGems.source(ability) != null && CrownHelper.isHypercrown(player))
            com.hooman.hypercrown.network.StandActionPayload.sendCrown(player, com.hooman.hypercrown.network.StandActionPayload.ABILITY, 24);
    }

    private static void playActivationSound(ServerPlayer player, Ability ability) {
        float pitch = 0.9f + (ability.ordinal() % 5) * 0.12f;
        player.serverLevel().playSound(null, player.blockPosition(), switch (ability) {
            case BLINK, PHASE_DASH, HYPERSTEP -> SoundEvents.ENDERMAN_TELEPORT;
            case ANCHOR -> SoundEvents.RESPAWN_ANCHOR_CHARGE;
            case ENERGY_BEAM, CHAIN_LIGHTNING -> SoundEvents.BEACON_ACTIVATE;
            case WEATHER_CONTROL, TIME_SNARE -> SoundEvents.EVOKER_CAST_SPELL;
            case THIRD_LAW, LIFTOFF, BACKBLAST -> SoundEvents.FIRECHARGE_USE;
            case PERMAFROST -> SoundEvents.GLASS_BREAK;
            case BLACK_HOLE -> SoundEvents.ENDER_EYE_DEATH;
            case REAP -> SoundEvents.SOUL_ESCAPE.value();
            case CORONA -> SoundEvents.BLAZE_SHOOT;
            case HYPERBREAK -> SoundEvents.PLAYER_ATTACK_CRIT;
            case CROWN_GUARD -> SoundEvents.SHIELD_BLOCK;
            case TACTICAL_AWARENESS -> SoundEvents.AMETHYST_BLOCK_CHIME;
            default -> SoundEvents.EXPERIENCE_ORB_PICKUP;
        }, SoundSource.PLAYERS, 0.8f, pitch);
    }

    /** Everything a crown ability started by {@code p} may affect within {@code radius} of a point. */
    private static List<LivingEntity> foes(ServerPlayer p, Vec3 center, double radius) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
                target -> target.position().add(0, target.getBbHeight() * 0.5, 0).distanceToSqr(center) <= radius * radius
                        && GemTargeting.canAffect(p, target, false));
    }

    private static boolean hurt(ServerPlayer p, LivingEntity target, double amount, GemTargeting.BossBudget budget) {
        return GemTargeting.hurt(target, p.damageSources().indirectMagic(p, p), amount * CrownHelper.power(p), p, budget);
    }

    private static Vec3 middle(LivingEntity entity) {
        return entity.position().add(0, entity.getBbHeight() * 0.55, 0);
    }

    private static boolean hyperstep(ServerPlayer p) {
        Vec3 look = p.getLookAngle();
        Vec3 impulse = new Vec3(look.x, Mth.clamp(look.y, -0.15, 0.25), look.z).normalize().scale(1.05);
        Vec3 current = p.getDeltaMovement();
        p.setDeltaMovement(current.x * 0.25 + impulse.x, Math.max(current.y, impulse.y), current.z * 0.25 + impulse.z);
        p.hasImpulse = true;
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.7f, 1.6f);
        return true;
    }

    private static boolean hyperbreak(ServerPlayer p, CrownPlayerData data, long now) {
        if (data.momentum < 3) {
            p.displayClientMessage(Component.translatable("message.hypercrown.momentum.required"), true);
            return false;
        }
        data.momentum = 0;
        data.hyperbreakUntil = now + 100;
        p.displayClientMessage(Component.translatable("message.hypercrown.hyperbreak.armed"), true);
        return true;
    }

    private static boolean guard(ServerPlayer p, CrownPlayerData data, long now) {
        data.guardUntil = now + 80;
        data.guardRemaining = 6.0f;
        p.serverLevel().sendParticles(ParticleTypes.WAX_ON, p.getX(), p.getY() + 1.0, p.getZ(), 14, 0.35, 0.55, 0.35, 0.02);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8f, 1.1f);
        return true;
    }

    private static boolean awareness(ServerPlayer p) {
        LivingEntity nearest = p.serverLevel().getEntitiesOfClass(ServerPlayer.class,
                        p.getBoundingBox().inflate(16), other -> other != p && other.isAlive() && !other.isInvisible()
                                && p.distanceToSqr(other) <= 16 * 16 && p.hasLineOfSight(other)).stream()
                .min(java.util.Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
        if (nearest == null) {
            p.displayClientMessage(Component.translatable("message.hypercrown.awareness.none"), true);
            return false;
        }
        Vec3 offset = nearest.position().subtract(p.position());
        double angle = Math.toDegrees(Math.atan2(offset.z, offset.x)) - p.getYRot() + 90;
        String[] directions = {"north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest"};
        int sector = Math.floorMod((int) Math.round(angle / 45.0), 8);
        p.displayClientMessage(Component.translatable("message.hypercrown.awareness.direction", directions[sector]), true);
        p.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 1.4, p.getZ(), 12, 0.35, 0.35, 0.35, 0.02);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6f, 1.5f);
        return true;
    }

    // ---------- REAP (Shadow Amethyst) ----------
    /** REAP: the full cooldown if the chains took hold; a miss spends a shorter one, and a refusal nothing. */
    private static boolean reap(ServerPlayer p, CrownPlayerData d, long now) {
        Reap.Cast cast = Reap.cast(p);
        if (cast == Reap.Cast.MISSED) {
            d.startCooldown(Ability.REAP, now, cooldown(p, Ability.REAP, HypercrownConfig.REAP_MISS_COOLDOWN.get() * 20));
            ModNetwork.syncTo(p);
        }
        return cast == Reap.Cast.HELD;
    }

    // ---------- Blink (Void Emerald) ----------
    private static boolean blink(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        HitResult hit = p.pick(HypercrownConfig.BLINK_RANGE.get(), 1.0F, false);
        Vec3 target = hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK
                ? Vec3.atBottomCenterOf(bhr.getBlockPos().relative(bhr.getDirection()))
                : hit.getLocation();
        for (int up = 0; up < 3; up++) {
            Vec3 t = target.add(0, up, 0);
            AABB box = p.getBoundingBox().move(t.subtract(p.position()));
            if (level.noCollision(p, box)) {
                Vec3 from = middle(p);
                crownBurst(level, from, 42);
                p.teleportTo(t.x, t.y, t.z);
                p.resetFallDistance();
                Vec3 to = t.add(0, p.getBbHeight() * 0.55, 0);
                crownBurst(level, to, 48);
                CrownVisuals.send(p, Ability.BLINK, CrownVisuals.MODE_WARP, from, null, 3.0f, 18, 0f);
                CrownVisuals.send(p, Ability.BLINK, CrownVisuals.MODE_WARP, to, null, (float) CrownTuning.BLINK_BURST_RADIUS, 22, 1f);
                // Space snaps back around the arrival: what stands there is hurt and thrown clear.
                GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
                for (LivingEntity foe : foes(p, to, CrownTuning.BLINK_BURST_RADIUS)) {
                    hurt(p, foe, CrownTuning.BLINK_BURST_DAMAGE, budget);
                    Vec3 away = foe.position().subtract(t).multiply(1, 0, 1);
                    away = away.lengthSqr() < 1e-4 ? p.getLookAngle().multiply(1, 0, 1) : away;
                    away = away.normalize();
                    foe.push(away.x * 0.9, 0.35, away.z * 0.9);
                    foe.hurtMarked = true;
                }
                level.playSound(null, t.x, t.y, t.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 1.4f);
                return true;
            }
        }
        p.displayClientMessage(Component.translatable("message.hypercrown.blink_blocked"), true);
        return false;
    }

    // ---------- Phase Dash (Shadow Amethyst) ----------
    private static boolean phaseDash(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(CrownTuning.DASH_LENGTH));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        Vec3 travel = (hit.getType() == HitResult.Type.BLOCK
                ? hit.getLocation().subtract(eye).subtract(look.scale(0.8))
                : look.scale(CrownTuning.DASH_LENGTH));
        for (double distance = 1.0; distance >= 0.0; distance -= 0.1) {
            Vec3 target = p.position().add(travel.scale(distance));
            if (!level.noCollision(p, p.getBoundingBox().move(target.subtract(p.position())))) continue;
            Vec3 from = middle(p);
            Vec3 to = target.add(0, p.getBbHeight() * 0.55, 0);
            // Everything the dash passes through is cut by it.
            GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
            for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(CrownTuning.DASH_WIDTH + 1),
                    foe -> GemTargeting.canAffect(p, foe, false))) {
                if (foe.getBoundingBox().inflate(CrownTuning.DASH_WIDTH).clip(from, to).isEmpty()
                        && !foe.getBoundingBox().inflate(CrownTuning.DASH_WIDTH).contains(from)) continue;
                if (hurt(p, foe, CrownTuning.DASH_DAMAGE, budget) && foe instanceof net.minecraft.world.entity.player.Player)
                    foe.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, CrownTuning.DASH_BLIND_TICKS, 0, false, true));
            }
            crownBurst(level, from, 20);
            p.teleportTo(target.x, target.y, target.z);
            p.resetFallDistance();
            crownBurst(level, to, 24);
            CrownVisuals.send(p, Ability.PHASE_DASH, CrownVisuals.MODE_STREAK, from, to.subtract(from), (float) CrownTuning.DASH_WIDTH, 16);
            CrownVisuals.send(p, Ability.PHASE_DASH, CrownVisuals.MODE_WARP, to, null, 2.5f, 16, 1f);
            level.playSound(null, target.x, target.y, target.z, SoundEvents.ENDERMAN_TELEPORT,
                    SoundSource.PLAYERS, 0.8f, 1.8f);
            return true;
        }
        p.displayClientMessage(Component.translatable("message.hypercrown.blink_blocked"), true);
        return false;
    }

    // ---------- Time Snare (Time Quartz) ----------
    private static boolean timeSnare(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 center = middle(p);
        List<LivingEntity> targets = foes(p, center, CrownTuning.SNARE_RADIUS);
        // Time thickens for everything flying through it too: shots that aren't the wearer's fall out of the air.
        List<net.minecraft.world.entity.projectile.Projectile> shots = level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class,
                new AABB(center, center).inflate(CrownTuning.SNARE_RADIUS), shot -> shot.getOwner() != p
                        && shot.position().distanceToSqr(center) <= CrownTuning.SNARE_RADIUS * CrownTuning.SNARE_RADIUS && !GemProtection.shields(p, shot));
        if (targets.isEmpty() && shots.isEmpty()) {
            p.displayClientMessage(Component.translatable("message.hypercrown.snare.none"), true);
            return false;
        }
        for (LivingEntity target : targets) {
            ControlRules.slow(target, ControlRules.MAX_SLOW_AMPLIFIER, CrownTuning.SNARE_TICKS);
            ControlRules.weaken(target, CrownTuning.SNARE_TICKS);
            target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, CrownTuning.SNARE_TICKS, 1, false, true));
        }
        for (net.minecraft.world.entity.projectile.Projectile shot : shots) {
            shot.setDeltaMovement(Vec3.ZERO);
            shot.hurtMarked = true;
        }
        CrownVisuals.send(p, Ability.TIME_SNARE, CrownVisuals.MODE_SNARE, p.position(), null, (float) CrownTuning.SNARE_RADIUS, 36);
        level.playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1f, 1.7f);
        return true;
    }

    // ---------- Chain Lightning (Thunder Diamond) ----------
    private static boolean chainLightning(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        List<LivingEntity> candidates = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(CrownTuning.CHAIN_RANGE + CrownTuning.CHAIN_JUMP * CrownTuning.CHAIN_TARGETS),
                target -> GemTargeting.canAffect(p, target, false)));
        List<LivingEntity> targets = new ArrayList<>();
        LivingEntity previous = p;
        while (targets.size() < CrownTuning.CHAIN_TARGETS) {
            LivingEntity from = previous;
            double reach = from == p ? CrownTuning.CHAIN_RANGE : CrownTuning.CHAIN_JUMP;
            LivingEntity next = candidates.stream().filter(target -> !targets.contains(target)
                            && from.distanceToSqr(target) <= reach * reach && from.hasLineOfSight(target))
                    .min(java.util.Comparator.comparingDouble(from::distanceToSqr)).orElse(null);
            if (next == null) break;
            targets.add(next);
            previous = next;
        }
        if (targets.isEmpty()) {
            p.displayClientMessage(Component.translatable("message.hypercrown.lightning.none"), true);
            return false;
        }
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        double damage = CrownTuning.CHAIN_DAMAGE;
        List<Vec3> points = new ArrayList<>();
        Vec3 origin = p.getEyePosition().add(0, 0.35, 0);
        points.add(origin);
        for (LivingEntity target : targets) {
            hurt(p, target, damage, budget);
            ControlRules.slow(target, 1, 30);
            points.add(middle(target));
            damage *= CrownTuning.CHAIN_FALLOFF;
        }
        CrownVisuals.send(p, Ability.CHAIN_LIGHTNING, CrownVisuals.MODE_CHAIN, origin, null, (float) CrownTuning.CHAIN_RANGE, 14,
                CrownVisuals.points(origin, points));
        level.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER,
                SoundSource.PLAYERS, 0.8f, 1.5f);
        level.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 1.0f, 1.3f);
        return true;
    }

    // ---------- Corona (Solar Opal) ----------
    private static boolean corona(ServerPlayer p, CrownPlayerData data, long now) {
        data.coronaUntil = now + CrownTuning.CORONA_TICKS;
        p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, CrownTuning.CORONA_TICKS, 0, false, false, true));
        CrownVisuals.send(p, Ability.CORONA, CrownVisuals.MODE_CORONA, middle(p), null, (float) CrownTuning.CORONA_RADIUS, CrownTuning.CORONA_TICKS,
                (float) p.getId());
        return true;
    }

    /** Called every tick for a wearer whose corona is burning: it sears what stands close, twice a second. */
    public static void coronaTick(ServerPlayer p, CrownPlayerData data, long now) {
        if (data.coronaUntil <= now) return;
        if (!CrownHelper.has(p, Ability.CORONA)) { data.coronaUntil = -1; return; }
        if ((data.coronaUntil - now) % CrownTuning.CORONA_INTERVAL != 0) return;
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        for (LivingEntity target : foes(p, middle(p), CrownTuning.CORONA_RADIUS)) {
            boolean undead = target.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD);
            hurt(p, target, CrownTuning.CORONA_DAMAGE * (undead ? 2 : 1), budget);
            target.igniteForSeconds(CrownTuning.CORONA_IGNITE_SECONDS);
        }
    }

    // ---------- Anchor (Tectonic Jade; sneak = set, normal = recall) ----------
    private static boolean anchor(ServerPlayer p, CrownPlayerData d, boolean sneaking) {
        if (sneaking) {
            // An anchor in a pocket would be a way into it without its gateway: only its owner may set one there.
            if (com.hooman.hypercrown.pocket.PocketDimension.is(p.level()) && !com.hooman.hypercrown.pocket.PocketGateways.inOwnPocket(p)) {
                p.displayClientMessage(Component.translatable("message.hypercrown.pocket.no_anchor_set"), true);
                return false;
            }
            d.anchorDim = p.level().dimension();
            d.anchorPos = p.blockPosition();
            p.displayClientMessage(Component.translatable("message.hypercrown.anchor_set", d.anchorPos.toShortString()), true);
            ServerLevel level = p.serverLevel();
            crownBurst(level, Vec3.atBottomCenterOf(d.anchorPos).add(0, 0.7, 0), 30);
            CrownVisuals.send(p, Ability.ANCHOR, CrownVisuals.MODE_SIGIL, Vec3.atBottomCenterOf(d.anchorPos), null, 2.5f, 40);
            level.playSound(null, p.blockPosition(), SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.PLAYERS, 1f, 1f);
            level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.6f);
            return false; // setting is free
        }
        if (d.anchorPos == null) {
            p.displayClientMessage(Component.translatable("message.hypercrown.no_anchor"), true);
            return false;
        }
        ServerLevel target = p.getServer().getLevel(d.anchorDim);
        if (target == null) {
            p.displayClientMessage(Component.translatable("message.hypercrown.anchor_missing_dim"), true);
            return false;
        }
        // Returning takes the wearer out of whatever fight they are in: not while the escape lock is on.
        if (CrownHelper.escapeLocked(p, Ability.ANCHOR)) return false;
        BlockPos a = d.anchorPos;
        ServerLevel origin = p.serverLevel();
        Vec3 from = middle(p);
        crownBurst(origin, from, 36);
        CrownVisuals.send(origin, p, CatastropheGem.TECTONIC_JADE, CrownVisuals.MODE_WARP, from, null, 3.0f, 18, 0f);
        p.teleportTo(target, a.getX() + 0.5, a.getY(), a.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.resetFallDistance();
        Vec3 to = new Vec3(a.getX() + 0.5, a.getY() + 0.9, a.getZ() + 0.5);
        crownBurst(target, to, 48);
        CrownVisuals.send(target, p, CatastropheGem.TECTONIC_JADE, CrownVisuals.MODE_WARP, to, null, (float) CrownTuning.ANCHOR_QUAKE_RADIUS, 22, 1f);
        // The ground answers the return: what stands on the anchor is thrown off it.
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        for (LivingEntity foe : foes(p, to, CrownTuning.ANCHOR_QUAKE_RADIUS)) {
            hurt(p, foe, CrownTuning.ANCHOR_QUAKE_DAMAGE, budget);
            Vec3 away = foe.position().subtract(to).multiply(1, 0, 1);
            away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
            foe.push(away.x * 0.8, 0.6, away.z * 0.8);
            foe.hurtMarked = true;
        }
        target.playSound(null, a, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, 1f, 1.2f);
        return true;
    }

    // ---------- Weather Control (Wind Sapphire): clear -> rain -> thunder -> clear, and the storm strikes ----------
    private static boolean weather(ServerPlayer p) {
        ServerLevel ow = p.getServer().overworld();
        String state;
        if (ow.isThundering()) {
            ow.setWeatherParameters(12000, 0, false, false);
            state = "clear";
        } else if (ow.isRaining()) {
            ow.setWeatherParameters(0, 12000, true, true);
            state = "thunder";
        } else {
            ow.setWeatherParameters(0, 12000, true, false);
            state = "rain";
        }
        ServerLevel level = p.serverLevel();
        Vec3 center = middle(p);
        // Whatever the sky turns to, it answers the call: lightning finds the nearest foes.
        List<LivingEntity> struck = new ArrayList<>(foes(p, center, CrownTuning.TEMPEST_RADIUS));
        struck.sort(java.util.Comparator.comparingDouble(p::distanceToSqr));
        if (struck.size() > CrownTuning.TEMPEST_STRIKES) struck = struck.subList(0, CrownTuning.TEMPEST_STRIKES);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        List<Vec3> points = new ArrayList<>();
        for (LivingEntity target : struck) {
            hurt(p, target, CrownTuning.TEMPEST_DAMAGE, budget);
            target.push(0, 0.35, 0);
            target.hurtMarked = true;
            points.add(target.position());
        }
        CrownVisuals.send(p, Ability.WEATHER_CONTROL, CrownVisuals.MODE_TEMPEST, p.position(), null, (float) CrownTuning.TEMPEST_RADIUS, 30,
                CrownVisuals.points(p.position(), points));
        if (!struck.isEmpty()) level.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 2.0f, 1.1f);
        level.playSound(null, p.blockPosition(), SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.6f, 1.4f);
        p.displayClientMessage(Component.translatable("message.hypercrown.weather",
                Component.translatable("message.hypercrown.weather." + state)), true);
        return true;
    }

    // ---------- Backblast (Apocalyptic Ruby): press = start charge, release = fire (charge timed server-side) ----------
    private static void handleBackblast(ServerPlayer p, CrownPlayerData d, long now, boolean released) {
        if (!released) {
            long left = d.remaining(Ability.BACKBLAST, now);
            if (left > 0) {
                p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                        Component.translatable(Ability.BACKBLAST.langKey()), CrownHelper.timeLeft(left)), true);
                RubyMoves.takeCharge(p, now);
                return;
            }
            RubyMoves.startCharge(p, now);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.5f, 0.5f);
            return;
        }
        float charge = RubyMoves.takeCharge(p, now);
        if (charge < 0) return;
        RubyMoves.backblast(p, charge);
        d.startCooldown(Ability.BACKBLAST, now, cooldown(p, Ability.BACKBLAST));
        markUsed(p, d, Ability.BACKBLAST);
        flareAura(p, Ability.BACKBLAST);
        ModNetwork.syncTo(p);
    }

    // ---------- Energy Beam (Thunder Diamond): press = start charge, release = fire (charge timed server-side) ----------

    /** The charge each wearer is showing (its visual's id), ended when they let go or the charge is dropped. */
    private static final java.util.Map<java.util.UUID, Integer> BEAM_CHARGE = new java.util.HashMap<>();

    /** Lets go of an Energy Beam being charged, without firing it. */
    public static void dropBeamCharge(ServerPlayer p) {
        CrownHelper.data(p).beamChargeStart = -1;
        Integer visual = BEAM_CHARGE.remove(p.getUUID());
        if (visual != null) com.hooman.hypercrown.gem.GemVisuals.end(p.serverLevel(), visual);
    }
    private static void handleBeam(ServerPlayer p, CrownPlayerData d, long now, boolean released) {
        if (!released) {
            long left = d.remaining(Ability.ENERGY_BEAM, now);
            if (left > 0) {
                p.displayClientMessage(Component.translatable("message.hypercrown.cooldown",
                        Component.translatable(Ability.ENERGY_BEAM.langKey()), CrownHelper.timeLeft(left)), true);
                dropBeamCharge(p);
                return;
            }
            dropBeamCharge(p);
            d.beamChargeStart = now;
            // Everyone near sees it gather before the wearer's brow, and hears it crackle.
            BEAM_CHARGE.put(p.getUUID(), CrownVisuals.send(p, Ability.ENERGY_BEAM, CrownVisuals.MODE_BEAM_CHARGE, p.position(), null, 1,
                    20 * 60, p.getId(), CrownTuning.BEAM_CHARGE_TICKS));
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1f, 1.5f);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.45f, 1.8f);
            return;
        }
        if (d.beamChargeStart < 0) return;
        float charge = Mth.clamp((now - d.beamChargeStart) / (float) CrownTuning.BEAM_CHARGE_TICKS, 0.2f, 1f); // full charge in 2 s
        dropBeamCharge(p);
        fireBeam(p, charge);
        d.startCooldown(Ability.ENERGY_BEAM, now, cooldown(p, Ability.ENERGY_BEAM));
        markUsed(p, d, Ability.ENERGY_BEAM);
        playActivationSound(p, Ability.ENERGY_BEAM);
        flareAura(p, Ability.ENERGY_BEAM);
        ModNetwork.syncTo(p);
    }

    private static void fireBeam(ServerPlayer p, float charge) {
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition();
        Vec3 dir = p.getViewVector(1f);
        Vec3 end = eye.add(dir.scale(HypercrownConfig.BEAM_RANGE.get()));
        BlockHitResult bh = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (bh.getType() != HitResult.Type.MISS) end = bh.getLocation();

        double damage = HypercrownConfig.BEAM_DAMAGE.get() * charge;
        double radius = CrownTuning.BEAM_RADIUS * (0.5 + 0.5 * charge);
        final Vec3 beamEnd = end;
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        java.util.Set<LivingEntity> pierced = new java.util.HashSet<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(radius + 1),
                e -> GemTargeting.canAffect(p, e, false))) {
            if (e.getBoundingBox().inflate(radius).clip(eye, beamEnd).isPresent() || e.getBoundingBox().inflate(radius).contains(eye)) { // piercing
                hurt(p, e, damage, budget);
                e.igniteForSeconds(CrownTuning.BEAM_IGNITE_SECONDS);
                pierced.add(e);
            }
        }
        // Where the beam ends it bursts: everything near the impact that the line itself missed takes a share.
        double blast = CrownTuning.BEAM_BLAST_RADIUS * (0.5 + 0.5 * charge);
        for (LivingEntity e : foes(p, end, blast)) {
            if (pierced.contains(e)) continue;
            hurt(p, e, damage * CrownTuning.BEAM_BLAST_SHARE, budget);
            Vec3 away = middle(e).subtract(end);
            away = away.lengthSqr() < 1e-4 ? dir : away.normalize();
            e.push(away.x * 0.8, 0.3 + away.y * 0.4, away.z * 0.8);
            e.hurtMarked = true;
        }
        Vec3 muzzle = eye.add(dir.scale(0.9)).add(0, -0.15, 0);
        CrownVisuals.send(p, Ability.ENERGY_BEAM, CrownVisuals.MODE_BEAM, muzzle, end.subtract(muzzle), (float) radius, 26, charge, (float) blast);
        if (charge >= 0.999f) com.hooman.hypercrown.gem.GemActivationHandler.requestShake(p, 8, 0.6f);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1f, 1.2f);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.6f + 0.6f * charge, 1.6f);
        level.playSound(null, end.x, end.y, end.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2f + charge, 1.3f);
    }

    /** The gold and violet particles of a crown teleport. */
    private static void crownBurst(ServerLevel level, Vec3 center, int strength) {
        DeveloperToolService.sendVisualParticles(level, "crown_abilities", ParticleTypes.FLASH, center.x, center.y, center.z, 1, 0, 0, 0, 0);
        DeveloperToolService.sendVisualParticles(level, "crown_abilities", ParticleTypes.REVERSE_PORTAL, center.x, center.y, center.z,
                strength, 0.45, 0.7, 0.45, 0.08);
        DeveloperToolService.sendVisualParticles(level, "crown_abilities", ParticleTypes.TOTEM_OF_UNDYING, center.x, center.y, center.z,
                strength, 0.55, 0.75, 0.55, 0.12);
        DeveloperToolService.sendVisualParticles(level, "crown_abilities", ParticleTypes.END_ROD, center.x, center.y, center.z,
                strength / 2, 0.45, 0.8, 0.45, 0.08);
        DeveloperToolService.sendVisualParticles(level, "crown_abilities", CROWN_GOLD, center.x, center.y, center.z,
                strength, 0.55, 0.55, 0.55, 0.04);
        DeveloperToolService.sendVisualParticles(level, "crown_abilities", CROWN_VIOLET, center.x, center.y, center.z,
                strength / 2, 0.55, 0.65, 0.55, 0.03);

        for (int i = 0; i < 24; i++) {
            double angle = i * (Math.PI * 2 / 24);
            double radius = 0.72 + 0.16 * Math.sin(angle * 3);
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            DeveloperToolService.sendVisualParticles(level, "crown_abilities", CROWN_GOLD, x, center.y - 0.25, z, 1, 0, 0, 0, 0);
            if (i % 2 == 0)
                DeveloperToolService.sendVisualParticles(level, "crown_abilities", CROWN_VIOLET, x * 0.96 + center.x * 0.04,
                        center.y + 0.24, z * 0.96 + center.z * 0.04, 1, 0, 0, 0, 0);
        }
    }

    // ---------- Advancements ----------
    private static void markUsed(ServerPlayer p, CrownPlayerData d, Ability a) {
        award(p, "use_" + a.key());
        com.hooman.hypercrown.bot.FightTracker.move(p, a);
        // On the Hyperswap slot, the aura worn is the gem's whose move was used last.
        if (CrownHelper.isHypercrown(p)) com.hooman.hypercrown.crown.Hyperswap.used(CrownHelper.wornCrown(p), a);
        d.usedMask |= 1L << a.ordinal();
        long all = 0;
        for (CatastropheGem gem : CatastropheGem.values()) all |= 1L << CrownGems.grant(gem).active().ordinal();
        if ((d.usedMask & all) == all) award(p, "master_of_the_crown");
    }

    public static void award(ServerPlayer p, String path) {
        AdvancementHolder h = p.getServer().getAdvancements().get(HypercrownMod.id(path));
        if (h != null) p.getAdvancements().award(h, "used");
    }
}
