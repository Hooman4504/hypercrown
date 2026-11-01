package com.hooman.hypercrown.client.weapon;

import com.hooman.hypercrown.entity.SingularityMissile;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.weapon.WeaponTuning;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** The roar of a missile's motor, following it, rising as it comes toward you and falling as it goes away. */
final class MissileSound extends AbstractTickableSoundInstance {
    private static final float VOLUME = 5f, BASE_PITCH = 0.95f, DOPPLER = 0.3f;
    private final SingularityMissile missile;

    MissileSound(SingularityMissile missile) {
        super(ModRegistries.MISSILE_FLIGHT.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.missile = missile;
        looping = true;
        delay = 0;
        volume = VOLUME; // sets its range too, and only at the start
        pitch = BASE_PITCH;
        x = missile.getX();
        y = missile.getY();
        z = missile.getZ();
    }

    @Override
    public void tick() {
        if (missile.isRemoved()) {
            stop();
            return;
        }
        x = missile.getX();
        y = missile.getY();
        z = missile.getZ();
        Vec3 toListener = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(x, y, z);
        double closing = toListener.lengthSqr() < 1 ? 0 : missile.getDeltaMovement().dot(toListener.normalize()) / WeaponTuning.ROCKET_CRUISE_SPEED;
        pitch = BASE_PITCH * (1 + DOPPLER * (float) closing);
    }
}
