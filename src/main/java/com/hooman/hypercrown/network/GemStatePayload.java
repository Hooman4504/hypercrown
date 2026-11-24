package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> client: the offhand gem's state for the gem HUD. {@code gem} is -1 when there is none. Cooldowns are in
 * ticks; {@code ultimate} is one of the {@code ULTIMATE_*} states; {@code resource} is static or stored sunlight.
 */
public record GemStatePayload(int gem, int quality, int abilityTicks, int ultimateTicks, int ultimate, int resource, int resourceMax,
                              int ownership) implements CustomPacketPayload {
    public static final int ULTIMATE_READY = 0, ULTIMATE_CRACKED = 1, ULTIMATE_SPENT = 2, ULTIMATE_DORMANT = 3;
    /** Whose the gem is, as far as its holder is concerned: theirs (or binding is off), not bound yet, or someone else's. */
    public static final int YOURS = 0, UNBOUND = 1, OTHERS = 2;
    public static final GemStatePayload NONE = new GemStatePayload(-1, 0, 0, 0, 0, 0, 0, YOURS);
    public static final Type<GemStatePayload> TYPE = new Type<>(HypercrownMod.id("gem_state"));
    public static final StreamCodec<ByteBuf, GemStatePayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        for (int value : new int[]{p.gem + 1, p.quality, p.abilityTicks, p.ultimateTicks, p.ultimate, p.resource, p.resourceMax, p.ownership})
            ByteBufCodecs.VAR_INT.encode(buf, value);
    }, buf -> new GemStatePayload(ByteBufCodecs.VAR_INT.decode(buf) - 1, ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
            ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
            ByteBufCodecs.VAR_INT.decode(buf)));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
