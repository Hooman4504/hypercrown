package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemActivationHandler;
import com.hooman.hypercrown.gem.GemEffects;
import com.hooman.hypercrown.gem.GemTargeting;
import com.hooman.hypercrown.gem.GemTerrain;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The Starcaster's orbital strike: a star is seen falling on the bobber, a ring of shells lands around it, and the star
 * hits, sending a shockwave out across everything nearby. How big a star answers is a roll, which Luck of the Sea improves.
 * A hooked target is followed until just before impact, so it can run, but cannot simply outwait the fuse.
 */
public final class StarStrike implements WeaponTasks.Task {
    /** What can answer the call. Bigger stars take longer to arrive and hit far harder and wider. */
    public enum Tier {
        //        fuse shells radius core  coreDmg edgeDmg crater depth shock shockDmg shove  name
        STAR(     40,  4,    9,     4,    70,     30,     6,     3,    18,   14,      1.5,  "star"),
        COMET(    50,  6,    12,    6,    110,    48,     8,     4,    26,   22,      2.3,  "comet"),
        SUPERNOVA(60,  8,   16,    8,    180,    75,     20,    10,    40,   32,      3.2,  "supernova");

        final int fuse, shells, crater, craterDepth;
        final double radius, core, coreDamage, edgeDamage, shock, shockDamage, shove;
        final String key;

        Tier(int fuse, int shells, double radius, double core, double coreDamage, double edgeDamage, int crater, int craterDepth,
             double shock, double shockDamage, double shove, String key) {
            this.fuse = fuse; this.shells = shells; this.radius = radius; this.core = core; this.coreDamage = coreDamage; this.edgeDamage = edgeDamage;
            this.crater = crater; this.craterDepth = craterDepth; this.shock = shock; this.shockDamage = shockDamage; this.shove = shove; this.key = key;
        }

        /** The tier a roll in [0, 1) gives at this level of Luck of the Sea. */
        public static Tier of(int luck, double roll) {
            if (!WeaponTuning.fullPower()) return STAR;
            double supernova = WeaponTuning.SUPERNOVA_CHANCE + luck * WeaponTuning.STAR_LUCK_CHANCE;
            double comet = WeaponTuning.COMET_CHANCE + luck * WeaponTuning.STAR_LUCK_CHANCE;
            if (roll < supernova) return SUPERNOVA;
            return roll < supernova + comet ? COMET : STAR;
        }
    }

    private final ServerLevel level;
    private final UUID owner;
    private final @Nullable Entity tracked;
    private final GemTerrain.Session terrain;
    private final GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
    private final Tier tier;
    private final int visual;
    private final double startAngle;
    private final int firstShell;
    /** Who the star itself caught: the shockwave only throws them, and everyone else it also hurts. */
    private final Set<LivingEntity> struck = new HashSet<>();
    private Vec3 center;
    private int age;

    private StarStrike(ServerLevel level, ServerPlayer user, Vec3 center, @Nullable Entity tracked, Tier tier) {
        this.level = level;
        this.owner = user.getUUID();
        this.center = center;
        this.tracked = tracked;
        this.tier = tier;
        this.firstShell = tier.fuse / 2;
        this.terrain = GemTerrain.begin(level, user);
        this.startAngle = level.getRandom().nextDouble() * Math.PI * 2;
        this.visual = GemVisuals.channel(level, CatastropheGem.CELESTIAL_SAPPHIRE, center, Vec3.ZERO, (float) tier.radius, tier.ordinal(), tier.fuse + 1, false);
        // One sound for all three, drawn out and deepened to fill the longer fuses of the bigger stars.
        float pitch = (float) WeaponTuning.STAR_CHARGE_TICKS / tier.fuse;
        level.playSound(null, BlockPos.containing(center), ModRegistries.STAR_CHARGE.get(), SoundSource.PLAYERS, 6f, pitch);
        user.displayClientMessage(Component.translatable("message.hypercrown.starcaster_" + tier.key), true);
    }

    public static void call(ServerLevel level, ServerPlayer user, Vec3 target, @Nullable Entity tracked, int luck) {
        call(level, user, target, tracked, Tier.of(luck, level.getRandom().nextDouble()));
    }

    public static void call(ServerLevel level, ServerPlayer user, Vec3 target, @Nullable Entity tracked, Tier tier) {
        WeaponAchievements.feat(user, com.hooman.hypercrown.forge.CrownWeaponKind.STARCASTER);
        WeaponTasks.add(new StarStrike(level, user, WeaponTrace.ground(level, target, 64), tracked, tier));
    }

    @Override public ServerLevel level() { return level; }

    @Override
    public boolean tick() {
        age++;
        if (tracked != null && tracked.isAlive() && age < tier.fuse - WeaponTuning.STRIKE_COMMIT) {
            center = WeaponTrace.ground(level, tracked.position(), 64);
            if (age % 5 == 0) GemVisuals.move(visual, center);
        }
        int shellGap = Math.max(1, (tier.fuse - firstShell) / tier.shells);
        if (age >= firstShell && age < tier.fuse && (age - firstShell) % shellGap == 0) {
            double angle = startAngle + (age - firstShell) / shellGap * Math.PI * 2 / tier.shells;
            double ring = tier.core + WeaponTuning.SHELL_RADIUS / 2;
            shell(center.add(Math.cos(angle) * ring, 0, Math.sin(angle) * ring));
        }
        if (age < tier.fuse) return false;
        impact();
        return true;
    }

    private void shell(Vec3 aim) {
        Vec3 at = WeaponTrace.ground(level, aim.add(0, 12, 0), 32);
        ServerPlayer user = user();
        DamageSource source = WeaponDamage.source(level, user, WeaponDamage.STARCASTER);
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        for (LivingEntity entity : GemEffects.living(level, at, WeaponTuning.SHELL_RADIUS, 32))
            if (GemTargeting.canAffect(level, owner, entity, false))
                GemTargeting.hurt(entity, source, WeaponTuning.SHELL_DAMAGE * strength, user, budget);
        if (WeaponTuning.fullPower())
            GemEffects.crater(level, terrain, BlockPos.containing(at), WeaponTuning.SHELL_CRATER, false, WeaponTuning.SHELL_CRATER_DEPTH, level.getRandom().nextLong());
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.CELESTIAL_SAPPHIRE, at, null, (float) WeaponTuning.SHELL_RADIUS, WeaponTuning.MODE_STAR_SHELL, 18,
                level.getRandom().nextLong(), 0, null);
        level.playSound(null, BlockPos.containing(at), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.5f, 1.3f);
    }

    private void impact() {
        ServerPlayer user = user();
        DamageSource source = WeaponDamage.source(level, user, WeaponDamage.STARCASTER);
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get() * WeaponTuning.pick(1.0, WeaponTuning.STAR_LIGHT_SCALE);
        int crater = WeaponTuning.fullPower() ? tier.crater : 0, craterDepth = WeaponTuning.fullPower() ? tier.craterDepth : 0;
        for (LivingEntity entity : GemEffects.living(level, center, tier.radius, 64)) {
            if (!GemTargeting.canAffect(level, owner, entity, false)) continue;
            double raw = entity.position().distanceTo(center) <= tier.core ? tier.coreDamage : tier.edgeDamage;
            // A shell landing just before would otherwise leave it immune to all but the difference.
            entity.invulnerableTime = 0;
            GemTargeting.hurt(entity, source, raw * strength, user, budget);
            entity.igniteForSeconds(4 + 2 * tier.ordinal());
            struck.add(entity);
        }
        for (ServerPlayer player : level.players()) {
            double reach = tier.shock * 2;
            if (player.position().distanceToSqr(center) <= reach * reach) GemActivationHandler.requestShake(player, 18 + 8 * tier.ordinal(), 0.7f + 0.3f * tier.ordinal());
        }
        long seed = level.getRandom().nextLong();
        int reached = crater > 0 ? GemEffects.crater(level, terrain, BlockPos.containing(center), crater, false, craterDepth, seed) : 0;
        GemVisuals.send(level, GemVisuals.Kind.BURST, CatastropheGem.CELESTIAL_SAPPHIRE, center, null, (float) tier.radius, reached, 70, seed,
                GemVisuals.FLAG_IMPACT, new float[]{crater, craterDepth});
        StarShockwave.start(level, owner, user, source, center, tier.shock, tier.shockDamage * strength, tier.shove, struck, budget, false, tier.ordinal(), GemVisuals.FLAG_IMPACT);
        level.playSound(null, BlockPos.containing(center), ModRegistries.STAR_IMPACT.get(), SoundSource.PLAYERS, 8f + 4f * tier.ordinal(), 1.1f - 0.15f * tier.ordinal());
        level.playSound(null, BlockPos.containing(center), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 5f, 0.75f);
    }

    private @Nullable ServerPlayer user() {
        return level.getServer().getPlayerList().getPlayer(owner);
    }
}
