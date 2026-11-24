package com.hooman.hypercrown.gem;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;

/**
 * Which bound gem this is ({@code id}, for its whole life) and which copy of it is the real one ({@code seal}, changed
 * each time the gem is sent home). Every copy of a gem shares its id; only the copy whose seal matches the world's
 * {@link GemLedger} is genuine, so a copy left behind in a grave, a corpse or anywhere else is known for what it is.
 */
public record GemIdentity(UUID id, long seal) {
    public static final Codec<GemIdentity> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(GemIdentity::id),
            Codec.LONG.fieldOf("seal").forGetter(GemIdentity::seal)
    ).apply(i, GemIdentity::new));

    public static final StreamCodec<ByteBuf, GemIdentity> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, GemIdentity::id,
            ByteBufCodecs.VAR_LONG, GemIdentity::seal,
            GemIdentity::new);
}
