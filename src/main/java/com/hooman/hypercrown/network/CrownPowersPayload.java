package com.hooman.hypercrown.network;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Client -> server, from the Crown Powers screen: {@link #PASSIVES} sets which of the worn crown's passives are on (by
 * ability key); {@link #UNLOCK} spends a Crown Upgrader from the inventory on a gem's next move (gem ordinal, move slot);
 * {@link #INSTALL} sets a Hyperswap Module from the inventory into the crown; {@link #ASSIGN} puts a move (the one key in
 * {@code passives}, or none to clear it) on one of the Hyperswap slot's keys ({@code slot}).
 * The server checks everything ({@code crown.CrownPowers}).
 */
public record CrownPowersPayload(int action, int gem, int slot, List<String> passives) implements CustomPacketPayload {
    public static final int PASSIVES = 0, UNLOCK = 1, INSTALL = 2, ASSIGN = 3;

    public static final Type<CrownPowersPayload> TYPE = new Type<>(HypercrownMod.id("crown_powers"));
    public static final StreamCodec<ByteBuf, CrownPowersPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CrownPowersPayload::action,
            ByteBufCodecs.VAR_INT, CrownPowersPayload::gem,
            ByteBufCodecs.VAR_INT, CrownPowersPayload::slot,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(32)), CrownPowersPayload::passives,
            CrownPowersPayload::new);

    public static CrownPowersPayload passives(List<String> keys) { return new CrownPowersPayload(PASSIVES, 0, 0, keys); }

    public static CrownPowersPayload unlock(int gem, int slot) { return new CrownPowersPayload(UNLOCK, gem, slot, List.of()); }

    public static CrownPowersPayload install() { return new CrownPowersPayload(INSTALL, 0, 0, List.of()); }

    public static CrownPowersPayload assign(int slot, @org.jetbrains.annotations.Nullable String ability) {
        return new CrownPowersPayload(ASSIGN, 0, slot, ability == null ? List.of() : List.of(ability));
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
