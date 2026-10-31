package com.hooman.hypercrown.weapon;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Aim helpers shared by the server (what a weapon hits) and the client (what it draws and shows on the HUD). */
public final class WeaponTrace {
    private WeaponTrace() {}

    /** The first entity or block along the viewer's line of sight; a miss when nothing is in range. */
    public static HitResult look(Entity viewer, Vec3 eye, Vec3 look, double range, double inflate) {
        Vec3 end = eye.add(look.scale(range));
        BlockHitResult block = viewer.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
        double reach = block.getType() == HitResult.Type.MISS ? range : block.getLocation().distanceTo(eye);
        Vec3 stop = eye.add(look.scale(reach));
        AABB box = viewer.getBoundingBox().expandTowards(look.scale(reach)).inflate(1 + inflate);
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(viewer, eye, stop, box,
                e -> !e.isSpectator() && e.isPickable() && e instanceof LivingEntity, reach * reach);
        return entity != null ? entity : block;
    }

    /** True if {@code point} is within {@code halfAngle} degrees of the line from {@code eye} along {@code look}. */
    public static boolean inCone(Vec3 eye, Vec3 look, Vec3 point, double halfAngle) {
        Vec3 to = point.subtract(eye);
        return to.lengthSqr() < 1e-4 || to.normalize().dot(look) >= Math.cos(Math.toRadians(halfAngle));
    }

    public static boolean clearLine(Level level, Vec3 from, Vec3 to, Entity viewer) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer)).getType() == HitResult.Type.MISS;
    }

    /** The point on the ground at or below {@code from}, looking down at most {@code depth} blocks. */
    public static Vec3 ground(Level level, Vec3 from, int depth) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(from).mutable();
        for (int i = 0; i < depth && pos.getY() > level.getMinBuildHeight(); i++) {
            if (!level.getBlockState(pos.below()).isAir()) return new Vec3(from.x, pos.getY(), from.z);
            pos.move(0, -1, 0);
        }
        return from;
    }
}
