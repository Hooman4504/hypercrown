package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.ControlRules;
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
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The Last Hour's cast: a sphere ages thousands of years at once. For a moment everything in it hangs still while a clock
 * winds down; then the blocks inside are gone, the ground around it has rotted to gravel, and whatever stood there has
 * been struck and its armor worn thin.
 */
public final class TimeCollapse implements WeaponTasks.Task {
    /** How much of the sphere's edge rots to gravel rather than vanishing. */
    private static final double SHELL = 1.5;

    private final ServerLevel level;
    private final UUID owner;
    private final Vec3 center;
    private int age;

    private TimeCollapse(ServerLevel level, ServerPlayer user, Vec3 center) {
        this.level = level;
        this.owner = user.getUUID();
        this.center = center;
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.TIME_QUARTZ, center, null, (float) WeaponTuning.COLLAPSE_RADIUS,
                WeaponTuning.MODE_CLOCK, WeaponTuning.COLLAPSE_FUSE, level.getRandom().nextLong(), 0, null);
    }

    public static void open(ServerLevel level, ServerPlayer user, Vec3 center) {
        WeaponAchievements.feat(user, com.hooman.hypercrown.forge.CrownWeaponKind.LAST_HOUR);
        WeaponTasks.add(new TimeCollapse(level, user, center));
    }

    @Override public ServerLevel level() { return level; }

    @Override
    public boolean tick() {
        if (age % Math.max(2, 10 - age / 5) == 0) // the ticking speeds up toward the end
            level.playSound(null, BlockPos.containing(center), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 2.5f, 0.7f + age * 0.02f);
        if (age % 5 == 0)
            for (LivingEntity entity : GemEffects.living(level, center, WeaponTuning.COLLAPSE_RADIUS, 64))
                if (GemTargeting.canAffect(level, owner, entity, false)) ControlRules.slow(entity, ControlRules.MAX_SLOW_AMPLIFIER, 10);
        if (++age < WeaponTuning.COLLAPSE_FUSE) return false;
        collapse();
        return true;
    }

    private void collapse() {
        ServerPlayer user = user();
        DamageSource source = WeaponDamage.source(level, user, WeaponDamage.LAST_HOUR);
        GemTargeting.BossBudget budget = new GemTargeting.BossBudget();
        double strength = HypercrownConfig.GEM_DAMAGE_MULTIPLIER.get();
        double radius = WeaponTuning.COLLAPSE_RADIUS;
        for (LivingEntity entity : GemEffects.living(level, center, radius, 96)) {
            if (!GemTargeting.canAffect(level, owner, entity, false)) continue;
            double near = 1 - entity.position().distanceTo(center) / radius;
            double raw = WeaponTuning.COLLAPSE_EDGE_DAMAGE + (WeaponTuning.COLLAPSE_CORE_DAMAGE - WeaponTuning.COLLAPSE_EDGE_DAMAGE) * near;
            wearArmor(entity);
            GemTargeting.hurt(entity, source, raw * strength, user, budget);
        }
        carve(user);
        for (ServerPlayer player : level.players())
            if (player.position().distanceToSqr(center) <= 2500) GemActivationHandler.requestShake(player, 26, 1f);
        GemVisuals.send(level, GemVisuals.Kind.WEAPON, CatastropheGem.TIME_QUARTZ, center, null, (float) radius, WeaponTuning.MODE_COLLAPSE, 50,
                level.getRandom().nextLong(), GemVisuals.FLAG_IMPACT, null);
        level.playSound(null, BlockPos.containing(center), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 6f, 0.5f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 6f, 0.5f);
        level.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 6f, 0.5f);
    }

    /** Armor that has just lived through the ages shows it. */
    private static void wearArmor(LivingEntity entity) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!slot.isArmor()) continue;
            ItemStack armor = entity.getItemBySlot(slot);
            if (armor.isDamageableItem()) armor.hurtAndBreak((int) Math.ceil(armor.getMaxDamage() * WeaponTuning.COLLAPSE_ARMOR_WEAR), entity, slot);
        }
    }

    private void carve(@Nullable ServerPlayer user) {
        GemTerrain.Session terrain = GemTerrain.begin(level, user);
        if (!terrain.enabled()) return;
        int reach = (int) Math.ceil(Math.min(WeaponTuning.COLLAPSE_RADIUS, HypercrownConfig.MAX_CRATER_SIZE.get()) + SHELL);
        BlockPos origin = BlockPos.containing(center);
        List<BlockPos> blocks = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-reach, -reach, -reach), origin.offset(reach, reach, reach)))
            if (Vec3.atCenterOf(pos).distanceTo(center) <= reach && !level.getBlockState(pos).isAir()) blocks.add(pos.immutable());
        blocks.sort(Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).distanceToSqr(center)));
        double hollow = reach - SHELL;
        for (BlockPos pos : blocks) {
            if (Vec3.atCenterOf(pos).distanceTo(center) <= hollow) terrain.remove(pos, WeaponTuning.COLLAPSE_MAX_HARDNESS, false);
            else if (terrain.breakable(pos, WeaponTuning.COLLAPSE_MAX_HARDNESS)) rot(terrain, pos);
        }
    }

    private void rot(GemTerrain.Session terrain, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.LEAVES)) terrain.remove(pos, WeaponTuning.COLLAPSE_MAX_HARDNESS, false);
        else terrain.replaceSoft(pos, Blocks.GRAVEL.defaultBlockState());
    }

    private @Nullable ServerPlayer user() {
        return level.getServer().getPlayerList().getPlayer(owner);
    }
}
