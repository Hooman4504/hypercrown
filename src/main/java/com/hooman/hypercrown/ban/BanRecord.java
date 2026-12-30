package com.hooman.hypercrown.ban;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

/**
 * One line of the ban history: what happened to what, and when (epoch milliseconds). {@code hours} is the length of a
 * ban made (0 = until lifted), {@code yes}/{@code no} a vote's tally, {@code who} the operator or the vote's caller,
 * {@code craftOnly} whether it was (or was to be) a crafting ban.
 */
public record BanRecord(long at, BanTarget target, Outcome outcome, int hours, int yes, int no, String who, boolean craftOnly) {
    public BanRecord(long at, BanTarget target, Outcome outcome, int hours, int yes, int no, String who) {
        this(at, target, outcome, hours, yes, no, who, false);
    }

    public enum Outcome {
        /** A vote passed and banned it. */
        BANNED,
        /** A vote passed and lifted its ban. */
        LIFTED,
        /** A vote to ban it failed. */
        KEPT,
        /** A vote to lift its ban failed. */
        STAYS,
        /** Its ban ran out. */
        EXPIRED,
        /** An operator banned it. */
        ADMIN_BANNED,
        /** An operator lifted its ban. */
        ADMIN_LIFTED,
        /** An operator called off the vote on it. */
        CANCELLED;

        public String langKey() {
            return "ban.hypercrown.history." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("at", at);
        tag.putString("target", target.encode());
        tag.putString("outcome", outcome.name());
        tag.putInt("hours", hours);
        tag.putInt("yes", yes);
        tag.putInt("no", no);
        tag.putString("who", who);
        if (craftOnly) tag.putBoolean("craftOnly", true);
        return tag;
    }

    static BanRecord load(CompoundTag tag) {
        BanTarget target = BanTarget.decode(tag.getString("target"));
        Outcome outcome;
        try {
            outcome = Outcome.valueOf(tag.getString("outcome"));
        } catch (IllegalArgumentException e) {
            return null;
        }
        return target == null ? null : new BanRecord(tag.getLong("at"), target, outcome, tag.getInt("hours"), tag.getInt("yes"), tag.getInt("no"), tag.getString("who"), tag.getBoolean("craftOnly"));
    }

    void write(FriendlyByteBuf buf) {
        buf.writeLong(at);
        target.write(buf);
        buf.writeEnum(outcome);
        buf.writeVarInt(hours);
        buf.writeVarInt(yes);
        buf.writeVarInt(no);
        buf.writeUtf(who, 64);
        buf.writeBoolean(craftOnly);
    }

    static BanRecord read(FriendlyByteBuf buf) {
        return new BanRecord(buf.readLong(), BanTarget.read(buf), buf.readEnum(Outcome.class), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(64), buf.readBoolean());
    }
}
