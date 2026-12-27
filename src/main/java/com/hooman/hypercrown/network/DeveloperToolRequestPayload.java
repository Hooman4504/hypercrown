package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.dev.DeveloperWorkspace;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Client request for a developer workspace operation. The server validates all content and permissions. Its data (a
 * whole workspace, for a save) is sent compressed: a packet from a client holds at most 32 KiB, and a workspace grows
 * with every move added.
 */
public record DeveloperToolRequestPayload(String action, String data) implements CustomPacketPayload {
    public static final Type<DeveloperToolRequestPayload> TYPE = new Type<>(HypercrownMod.id("developer_tool_request"));
    /** What fits in a client's packet, with room for the action. */
    private static final int MAX_COMPRESSED_BYTES = 30_000;
    public static final StreamCodec<ByteBuf, DeveloperToolRequestPayload> STREAM_CODEC = StreamCodec.of(
            DeveloperToolRequestPayload::encode, DeveloperToolRequestPayload::decode);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    private static void encode(ByteBuf buffer, DeveloperToolRequestPayload payload) {
        ByteBufCodecs.STRING_UTF8.encode(buffer, payload.action);
        byte[] compressed;
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(payload.data.getBytes(StandardCharsets.UTF_8));
            gzip.finish();
            compressed = bytes.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not compress a developer tool request.", exception);
        }
        if (compressed.length > MAX_COMPRESSED_BYTES) throw new IllegalArgumentException("Developer tool request is too large.");
        ByteBufCodecs.VAR_INT.encode(buffer, compressed.length);
        buffer.writeBytes(compressed);
    }

    private static DeveloperToolRequestPayload decode(ByteBuf buffer) {
        String action = ByteBufCodecs.STRING_UTF8.decode(buffer);
        int length = ByteBufCodecs.VAR_INT.decode(buffer);
        if (length < 0 || length > MAX_COMPRESSED_BYTES || length > buffer.readableBytes())
            throw new IllegalArgumentException("Developer tool request has an invalid size.");
        byte[] compressed = new byte[length];
        buffer.readBytes(compressed);
        // A little over the most the server reads (it refuses more anyway), so a crafted packet can't inflate without end.
        int most = DeveloperWorkspace.MAX_JSON_CHARS * 4 + 16;
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(compressed)); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[4096];
            int read;
            while ((read = gzip.read(chunk)) != -1) {
                if (output.size() + read > most) throw new IllegalArgumentException("Developer tool request exceeds the decompressed size limit.");
                output.write(chunk, 0, read);
            }
            return new DeveloperToolRequestPayload(action, output.toString(StandardCharsets.UTF_8));
        } catch (IOException exception) {
            throw new IllegalArgumentException("Could not decompress a developer tool request.", exception);
        }
    }
}
