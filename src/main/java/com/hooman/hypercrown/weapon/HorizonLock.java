package com.hooman.hypercrown.weapon;

import com.hooman.hypercrown.network.HorizonLockPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The Event Horizon's seeker, one per player looking through its sight. Hold a creature or a spot under the sight for long
 * enough and it locks; aim away and the lock stays until something else has been held as long. A brief slip of the aim
 * is forgiven. The server decides all of this, and tells the wielder what the seeker sees.
 */
public final class HorizonLock {
    private static final Map<ServerPlayer, HorizonLock> ACTIVE = new WeakHashMap<>();

    /** What a missile is sent after: a creature, or else a place. */
    public record Target(@Nullable Entity entity, Vec3 position) {}

    private Entity seekEntity, lockEntity;
    private Vec3 seekPos, lockPos;
    private int held, slipped;

    private HorizonLock() {}

    public static void begin(ServerPlayer player) {
        ACTIVE.put(player, new HorizonLock());
    }

    public static void end(ServerPlayer player) {
        ACTIVE.remove(player);
    }

    public static void track(ServerPlayer player) {
        ACTIVE.computeIfAbsent(player, p -> new HorizonLock()).look(player);
    }

    /** The lock the player holds, if any. */
    @Nullable
    public static Target lock(ServerPlayer player) {
        HorizonLock lock = ACTIVE.get(player);
        if (lock == null) return null;
        if (lock.lockEntity != null) return new Target(lock.lockEntity, lock.lockEntity.getBoundingBox().getCenter());
        return lock.lockPos != null ? new Target(null, lock.lockPos) : null;
    }

    private void look(ServerPlayer player) {
        if (lockEntity != null && (!lockEntity.isAlive() || lockEntity.level() != player.level())) lockEntity = null;
        if (seekEntity != null && (!seekEntity.isAlive() || seekEntity.level() != player.level())) { seekEntity = null; held = 0; }
        HitResult aim = WeaponTrace.look(player, player.getEyePosition(), player.getLookAngle(), WeaponTuning.HORIZON_LOCK_RANGE, WeaponTuning.HORIZON_LOCK_INFLATE);
        Entity entity = aim instanceof EntityHitResult hit ? hit.getEntity() : null;
        Vec3 spot = entity == null && aim.getType() == HitResult.Type.BLOCK ? aim.getLocation() : null;
        boolean same = entity != null ? entity == seekEntity
                : spot != null && seekEntity == null && seekPos != null && spot.distanceTo(seekPos) <= WeaponTuning.HORIZON_LOCK_SLOP;
        if (same) {
            slipped = 0;
            held++;
        } else if ((seekEntity == null && seekPos == null) || ++slipped > WeaponTuning.HORIZON_LOCK_GRACE) {
            seekEntity = entity;
            seekPos = spot;
            held = entity != null || spot != null ? 1 : 0;
            slipped = 0;
        }
        if (held >= WeaponTuning.HORIZON_LOCK_TICKS) {
            lockEntity = seekEntity;
            lockPos = seekPos;
        }
        PacketDistributor.sendToPlayer(player, new HorizonLockPayload(lockEntity == null ? -1 : lockEntity.getId(), vector(lockPos), lockEntity != null || lockPos != null,
                seekEntity == null ? -1 : seekEntity.getId(), vector(seekPos), Math.min(1f, (float) held / WeaponTuning.HORIZON_LOCK_TICKS)));
    }

    private static Vector3f vector(@Nullable Vec3 pos) {
        return pos == null ? new Vector3f() : pos.toVector3f();
    }
}
