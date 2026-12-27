package com.hooman.hypercrown.ban;

import com.hooman.hypercrown.HypercrownMod;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything a player's client knows about bans, sent whenever anything changes and on joining: what is banned, the
 * votes open (with this player's own vote), the recent history, the rules, and this player's own standing (when they
 * can next call a vote, how much longer they must play first). {@code open} also opens the ban board.
 */
public record BanState(long serverNow, List<Ban> bans, List<VoteView> votes, List<BanRecord> history, Rules rules, Me me,
                       Component notice, boolean open) implements CustomPacketPayload {
    public static final Type<BanState> TYPE = new Type<>(HypercrownMod.id("ban_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BanState> STREAM_CODEC = StreamCodec.of((buf, state) -> state.write(buf), BanState::read);

    public static final BanState NONE = new BanState(0, List.of(), List.of(), List.of(),
            new Rules(false, false, 5, 0.6, 3, 0.5, 12, 12, List.of(), false, 0, 3, false), new Me(0, 0, false), Component.empty(), false);

    /** An open vote as a client sees it. {@code mine}: 1 yes, 0 no, -1 not voted; {@code craftOnly}: a vote on a crafting ban. */
    public record VoteView(int id, BanTarget target, boolean lift, int hours, String proposerName, String reason, long opened, long closes,
                           int yes, int no, int mine, boolean craftOnly) {}

    /**
     * The rules in force: whether bans and player votes are on, how long votes last, what they need to pass, the
     * cooldowns, the ban lengths on offer, whether mods can be voted on, players online and the votes a vote needs now.
     */
    public record Rules(boolean enabled, boolean votes, int voteMinutes, double passShare, int minVoters, double turnoutShare,
                        int proposalCooldownHours, int retryHours, List<Integer> durations, boolean modVotes, int online, int needed,
                        boolean liftOperatorBans) {}

    /** This player: when they can next call a vote (epoch ms, 0 = now), minutes of play still needed, and whether they are an operator. */
    public record Me(long nextProposal, int playMinutesLeft, boolean admin) {}

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeLong(serverNow);
        buf.writeVarInt(bans.size());
        for (Ban ban : bans) ban.write(buf);
        buf.writeVarInt(votes.size());
        for (VoteView v : votes) {
            buf.writeVarInt(v.id());
            v.target().write(buf);
            buf.writeBoolean(v.lift());
            buf.writeVarInt(v.hours());
            buf.writeUtf(v.proposerName(), 64);
            buf.writeUtf(v.reason(), 200);
            buf.writeLong(v.opened());
            buf.writeLong(v.closes());
            buf.writeVarInt(v.yes());
            buf.writeVarInt(v.no());
            buf.writeByte(v.mine());
            buf.writeBoolean(v.craftOnly());
        }
        buf.writeVarInt(history.size());
        for (BanRecord record : history) record.write(buf);
        buf.writeBoolean(rules.enabled());
        buf.writeBoolean(rules.votes());
        buf.writeVarInt(rules.voteMinutes());
        buf.writeDouble(rules.passShare());
        buf.writeVarInt(rules.minVoters());
        buf.writeDouble(rules.turnoutShare());
        buf.writeVarInt(rules.proposalCooldownHours());
        buf.writeVarInt(rules.retryHours());
        buf.writeVarInt(rules.durations().size());
        for (int hours : rules.durations()) buf.writeVarInt(hours);
        buf.writeBoolean(rules.modVotes());
        buf.writeVarInt(rules.online());
        buf.writeVarInt(rules.needed());
        buf.writeBoolean(rules.liftOperatorBans());
        buf.writeLong(me.nextProposal());
        buf.writeVarInt(me.playMinutesLeft());
        buf.writeBoolean(me.admin());
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, notice);
        buf.writeBoolean(open);
    }

    private static BanState read(RegistryFriendlyByteBuf buf) {
        long now = buf.readLong();
        int count = Math.min(buf.readVarInt(), 4096);
        List<Ban> bans = new ArrayList<>(count);
        for (int i = 0; i < count; i++) bans.add(Ban.read(buf));
        count = Math.min(buf.readVarInt(), 64);
        List<VoteView> votes = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
            votes.add(new VoteView(buf.readVarInt(), BanTarget.read(buf), buf.readBoolean(), buf.readVarInt(), buf.readUtf(64), buf.readUtf(200),
                    buf.readLong(), buf.readLong(), buf.readVarInt(), buf.readVarInt(), buf.readByte(), buf.readBoolean()));
        count = Math.min(buf.readVarInt(), BanData.HISTORY * 2);
        List<BanRecord> history = new ArrayList<>(count);
        for (int i = 0; i < count; i++) history.add(BanRecord.read(buf));
        boolean enabled = buf.readBoolean(), voting = buf.readBoolean();
        int minutes = buf.readVarInt();
        double pass = buf.readDouble();
        int minVoters = buf.readVarInt();
        double turnout = buf.readDouble();
        int cooldown = buf.readVarInt(), retry = buf.readVarInt();
        count = Math.min(buf.readVarInt(), 32);
        List<Integer> durations = new ArrayList<>(count);
        for (int i = 0; i < count; i++) durations.add(buf.readVarInt());
        Rules rules = new Rules(enabled, voting, minutes, pass, minVoters, turnout, cooldown, retry, List.copyOf(durations), buf.readBoolean(),
                buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
        Me me = new Me(buf.readLong(), buf.readVarInt(), buf.readBoolean());
        Component notice = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
        return new BanState(now, List.copyOf(bans), List.copyOf(votes), List.copyOf(history), rules, me, notice, buf.readBoolean());
    }
}
