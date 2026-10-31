package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> client description of one gem visual. It carries only what a client needs to draw a coherent effect
 * (kind, gem, dimension, anchor points, size, timing and a seed); never per-frame geometry or gameplay results.
 * Clients compute the effect's age from {@code startTick} against their level's game time, so every viewer sees
 * the same phase.
 *
 * @param id        instance id (used to update or end a persistent effect); unique per server session
 * @param kind      ordinal of {@code GemVisuals.Kind}
 * @param gem       ordinal of {@code CatastropheGem}
 * @param action    0 start (idempotent; re-sent for late viewers), 1 update position, 2 end
 * @param extra     small kind-specific numbers (chain points, fissure segments, crater depth), at most 96
 */
public record GemVisualPayload(int id, byte kind, byte gem, byte action, byte flags, ResourceLocation dimension,
                               double x, double y, double z, float ax, float ay, float az,
                               float radius, float radius2, int duration, long startTick, long seed, float[] extra)
        implements CustomPacketPayload {
    public static final int MAX_EXTRA = 96;
    public static final Type<GemVisualPayload> TYPE = new Type<>(HypercrownMod.id("gem_visual"));
    public static final StreamCodec<FriendlyByteBuf, GemVisualPayload> STREAM_CODEC =
            StreamCodec.of((buf, p) -> p.write(buf), GemVisualPayload::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(id);
        buf.writeByte(kind);
        buf.writeByte(gem);
        buf.writeByte(action);
        buf.writeByte(flags);
        buf.writeResourceLocation(dimension);
        buf.writeDouble(x); buf.writeDouble(y); buf.writeDouble(z);
        buf.writeFloat(ax); buf.writeFloat(ay); buf.writeFloat(az);
        buf.writeFloat(radius);
        buf.writeFloat(radius2);
        buf.writeVarInt(duration);
        buf.writeVarLong(startTick);
        buf.writeLong(seed);
        int count = extra == null ? 0 : Math.min(MAX_EXTRA, extra.length);
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) buf.writeFloat(extra[i]);
    }

    private static GemVisualPayload read(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        byte kind = buf.readByte(), gem = buf.readByte(), action = buf.readByte(), flags = buf.readByte();
        ResourceLocation dimension = buf.readResourceLocation();
        double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
        float ax = buf.readFloat(), ay = buf.readFloat(), az = buf.readFloat();
        float radius = buf.readFloat(), radius2 = buf.readFloat();
        int duration = buf.readVarInt();
        long startTick = buf.readVarLong();
        long seed = buf.readLong();
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_EXTRA) throw new IllegalArgumentException("Too many gem visual values: " + count);
        float[] extra = new float[count];
        for (int i = 0; i < count; i++) extra[i] = buf.readFloat();
        return new GemVisualPayload(id, kind, gem, action, flags, dimension, x, y, z, ax, ay, az, radius, radius2,
                duration, startTick, seed, extra);
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
