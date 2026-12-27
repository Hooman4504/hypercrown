package com.hooman.hypercrown.ban;

import com.hooman.hypercrown.HypercrownMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What the ban board asks the server to do: call a vote to ban something ({@code target}, {@code hours}, {@code reason};
 * from use, or only from crafting with {@link Kind#PROPOSE_CRAFT}),
 * call one to lift a ban, or vote on an open one ({@code vote}, {@code yes}). The server checks everything again.
 */
public record BanAction(Kind kind, String target, int hours, String reason, int vote, boolean yes) implements CustomPacketPayload {
    public enum Kind { PROPOSE, LIFT, VOTE, PROPOSE_CRAFT }

    public static final Type<BanAction> TYPE = new Type<>(HypercrownMod.id("ban_action"));
    public static final StreamCodec<ByteBuf, BanAction> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Kind.values()[Math.floorMod(i, Kind.values().length)], Kind::ordinal), BanAction::kind,
            ByteBufCodecs.stringUtf8(300), BanAction::target,
            ByteBufCodecs.VAR_INT, BanAction::hours,
            ByteBufCodecs.stringUtf8(200), BanAction::reason,
            ByteBufCodecs.VAR_INT, BanAction::vote,
            ByteBufCodecs.BOOL, BanAction::yes,
            BanAction::new);

    public static BanAction propose(BanTarget target, int hours, String reason) {
        return propose(target, hours, reason, false);
    }

    /** A vote to ban it from use, or ({@code craftOnly}) only from crafting. */
    public static BanAction propose(BanTarget target, int hours, String reason, boolean craftOnly) {
        return new BanAction(craftOnly ? Kind.PROPOSE_CRAFT : Kind.PROPOSE, target.encode(), hours, reason, 0, true);
    }

    public static BanAction lift(BanTarget target, String reason) {
        return new BanAction(Kind.LIFT, target.encode(), 0, reason, 0, true);
    }

    public static BanAction vote(int vote, boolean yes) {
        return new BanAction(Kind.VOTE, "", 0, "", vote, yes);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
