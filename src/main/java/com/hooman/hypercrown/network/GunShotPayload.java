package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> the shooter and everyone who can see them: a gun went off. The shooter's client kicks the view and plays the
 * reload over the {@code cooldown}; everyone else sees the arms kick and the muzzle flash. {@code gun} is a
 * {@link com.hooman.hypercrown.weapon.GunHandling} constant; {@code power} the Diamondback's stage (0 for the others).
 */
public record GunShotPayload(int entityId, int gun, int power, int cooldown) implements CustomPacketPayload {
    public static final Type<GunShotPayload> TYPE = new Type<>(HypercrownMod.id("gun_shot"));
    public static final StreamCodec<ByteBuf, GunShotPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GunShotPayload::entityId,
            ByteBufCodecs.VAR_INT, GunShotPayload::gun,
            ByteBufCodecs.VAR_INT, GunShotPayload::power,
            ByteBufCodecs.VAR_INT, GunShotPayload::cooldown,
            GunShotPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
