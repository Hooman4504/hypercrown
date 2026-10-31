package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.gem.GemVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The Starcaster's orbital strike: a targeting column drops on the bobber, a ring of shells falls around it, and a lance
 * finishes it. A hooked target is followed until the shells start landing, so it can run but has to run early.
 */
public final class StarStrike implements WeaponTasks.Task {
    private final ServerLevel level;
    private final UUID owner;
    private final @Nullable Entity tracked;
    private final GemTerrain.Session terrain;
    private final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
    private final int visual;
    private final double startAngle;
    private final int firstShell = WeaponTuning.STRIKE_FUSE / 2;
    private Vec3 center;
    private int age;

    private StarStrike(ServerLevel level, ServerPlayer user, Vec3 center, @Nullable Entity tracked) {
        this.level = level;
        this.owner = user.getUUID();
        this.center = center;
        this.tracked = tracked;
        this.terrain = GemTerrain.begin(level, user);
        this.startAngle = level.getRandom().nextDouble() * Math.PI * 2;
        this.visual = GemVisuals.channel(level, CatastropheGem.CELESTIAL_SAPPHIRE, center, Vec3.ZERO, (float) WeaponTuning.LANCE_RADIUS,
                WeaponTuning.STRIKE_FUSE + 1, false);
        level.playSound(null, BlockPos.containing(center), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 3f, 1.6f);
    }

    public static void call(ServerLevel level, ServerPlayer user, Vec3 target, @Nullable Entity tracked) {
        WeaponTasks.add(new StarStrike(level, user, WeaponTrace.ground(level, target, 64), tracked));
    }

    @Override public ServerLevel level() { return level; }

    @Override
    public boolean tick() {
        age++;
        if (tracked != null && tracked.isAlive() && age < firstShell) {
            center = WeaponTrace.ground(level, tracked.position(), 64);
            if (age % 5 == 0) GemVisuals.move(visual, center);
        }
        int shellGap = (WeaponTuning.STRIKE_FUSE - firstShell) / WeaponTuning.STRIKE_SHELLS;
        if (age >= firstShell && age < WeaponTuning.STRIKE_FUSE && (age - firstShell) % shellGap == 0) {
            double angle = startAngle + (age - firstShell) / shellGap * Math.PI * 2 / WeaponTuning.STRIKE_SHELLS;
            shell(center.add(Math.cos(angle) * WeaponTuning.SHELL_RING, 0, Math.sin(angle) * WeaponTuning.SHELL_RING));
        }
        if (age < WeaponTuning.STRIKE_FUSE) return false;
        lance();
        return true;
    }

    private void shell(Vec3 aim) {
        Vec3 at = WeaponTrace.ground(level, aim.add(0, 12, 0), 32);
        ServerPlayer user = user();
        DamageSource source = GemTargeting.source(level, user);
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        for (LivingEntity entity : GemEffects.living(level, at, WeaponTuning.SHELL_RADIUS, 32))
            if (GemTargeting.canAffect(level, owner, entity, false))
                GemTargeting.hurt(entity, source, WeaponTuning.SHELL_DAMAGE * strength, user, budget);
        GemEffects.crater(level, terrain, BlockPos.containing(at), WeaponTuning.SHELL_CRATER, false, WeaponTuning.SHELL_CRATER_DEPTH, level.getRandom().nextLong());
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.CELESTIAL_SAPPHIRE, at, null, (float) WeaponTuning.SHELL_RADIUS, 0, 18,
                level.getRandom().nextLong(), 0, null);
        level.playSound(null, BlockPos.containing(at), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.5f, 1.3f);
    }

    private void lance() {
        ServerPlayer user = user();
        DamageSource source = GemTargeting.source(level, user);
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        for (LivingEntity entity : GemEffects.living(level, center, WeaponTuning.LANCE_RADIUS, 64)) {
            if (!GemTargeting.canAffect(level, owner, entity, false)) continue;
            double raw = entity.position().distanceTo(center) <= WeaponTuning.LANCE_CORE_RADIUS ? WeaponTuning.LANCE_CORE_DAMAGE : WeaponTuning.LANCE_EDGE_DAMAGE;
            GemTargeting.hurt(entity, source, raw * strength, user, budget);
            entity.igniteForSeconds(4);
        }
        for (ServerPlayer player : level.players())
            if (player.position().distanceToSqr(center) <= 900) GemActivationHandler.requestShake(player, 16, 0.6f);
        long seed = level.getRandom().nextLong();
        int reached = GemEffects.crater(level, terrain, BlockPos.containing(center), WeaponTuning.LANCE_CRATER, false, WeaponTuning.LANCE_CRATER_DEPTH, seed);
        GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.CELESTIAL_SAPPHIRE, center, null, (float) WeaponTuning.LANCE_RADIUS, reached, 70, seed,
                GemVisuals.FLAG_IMPACT, new float[]{WeaponTuning.LANCE_CRATER, WeaponTuning.LANCE_CRATER_DEPTH});
        level.playSound(null, BlockPos.containing(center), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 5f, 0.75f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 5f, 0.7f);
    }

    private @Nullable ServerPlayer user() {
        return level.getServer().getPlayerList().getPlayer(owner);
    }
}
