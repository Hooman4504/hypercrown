package com.hooman.wintersmp.network;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Server -> client: the auction as one viewer sees it: whether it's open, the player up (if any), both teams, who is
 * still unsold, which team the viewer leads (-1: none), whether they may put players up, and the minimum raise.
 */
public record AuctionStatePayload(boolean open, Optional<LotView> lot, List<TeamView> teams, List<PickView> pool, int leads,
                                  boolean canPutUp, int minRaise) implements CustomPacketPayload {
    public record LotView(UUID player, String name, int value, int bid, int bidder, int ticksLeft, int ticksTotal, int minimum) {
        public static final StreamCodec<RegistryFriendlyByteBuf, LotView> STREAM_CODEC = new StreamCodec<>() {
            @Override public LotView decode(RegistryFriendlyByteBuf buf) {
                return new LotView(UUIDUtil.STREAM_CODEC.decode(buf), buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                        buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
            }
            @Override public void encode(RegistryFriendlyByteBuf buf, LotView v) {
                UUIDUtil.STREAM_CODEC.encode(buf, v.player());
                buf.writeUtf(v.name());
                buf.writeVarInt(v.value());
                buf.writeVarInt(v.bid());
                buf.writeVarInt(v.bidder());
                buf.writeVarInt(v.ticksLeft());
                buf.writeVarInt(v.ticksTotal());
                buf.writeVarInt(v.minimum());
            }
        };
    }

    public record TeamView(String name, int color, String leader, int budget, int maxBid, int placesLeft, List<String> members) {
        public static final StreamCodec<RegistryFriendlyByteBuf, TeamView> STREAM_CODEC = new StreamCodec<>() {
            @Override public TeamView decode(RegistryFriendlyByteBuf buf) {
                return new TeamView(buf.readUtf(), buf.readInt(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                        ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).decode(buf));
            }
            @Override public void encode(RegistryFriendlyByteBuf buf, TeamView v) {
                buf.writeUtf(v.name());
                buf.writeInt(v.color());
                buf.writeUtf(v.leader());
                buf.writeVarInt(v.budget());
                buf.writeVarInt(v.maxBid());
                buf.writeVarInt(v.placesLeft());
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).encode(buf, v.members());
            }
        };
    }

    public record PickView(UUID player, String name, int value) {
        public static final StreamCodec<RegistryFriendlyByteBuf, PickView> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, PickView::player, ByteBufCodecs.STRING_UTF8, PickView::name, ByteBufCodecs.VAR_INT, PickView::value,
                PickView::new);
    }

    public static final Type<AuctionStatePayload> TYPE = new Type<>(WinterSmp.id("auction_state"));
    private static final StreamCodec<RegistryFriendlyByteBuf, Optional<LotView>> LOT = ByteBufCodecs.optional(LotView.STREAM_CODEC);
    private static final StreamCodec<RegistryFriendlyByteBuf, List<TeamView>> TEAMS = TeamView.STREAM_CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<RegistryFriendlyByteBuf, List<PickView>> POOL = PickView.STREAM_CODEC.apply(ByteBufCodecs.list());

    public static final StreamCodec<RegistryFriendlyByteBuf, AuctionStatePayload> STREAM_CODEC = new StreamCodec<>() {
        @Override public AuctionStatePayload decode(RegistryFriendlyByteBuf buf) {
            return new AuctionStatePayload(buf.readBoolean(), LOT.decode(buf), TEAMS.decode(buf), POOL.decode(buf), buf.readInt(),
                    buf.readBoolean(), buf.readVarInt());
        }
        @Override public void encode(RegistryFriendlyByteBuf buf, AuctionStatePayload v) {
            buf.writeBoolean(v.open());
            LOT.encode(buf, v.lot());
            TEAMS.encode(buf, v.teams());
            POOL.encode(buf, v.pool());
            buf.writeInt(v.leads());
            buf.writeBoolean(v.canPutUp());
            buf.writeVarInt(v.minRaise());
        }
    };

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
