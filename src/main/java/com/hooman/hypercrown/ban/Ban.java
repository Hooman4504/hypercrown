package com.hooman.hypercrown.ban;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

/**
 * One thing banned: what, since when and until when (real time, epoch milliseconds; {@code until} 0 = until lifted),
 * how it came about (a vote's tally, or the operator who made it) and the reason given. {@code craftOnly}: it can't be
 * crafted but can still be used (a crafting ban), rather than not used at all.
 */
public record Ban(BanTarget target, long since, long until, int yes, int no, String admin, String reason, boolean craftOnly) {
    /** A ban on using it. */
    public Ban(BanTarget target, long since, long until, int yes, int no, String admin, String reason) {
        this(target, since, until, yes, no, admin, reason, false);
    }

    public boolean byVote() { return admin.isEmpty(); }

    public boolean lasting() { return until <= 0; }

    public boolean over(long now) { return until > 0 && now >= until; }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("target", target.encode());
        tag.putLong("since", since);
        tag.putLong("until", until);
        tag.putInt("yes", yes);
        tag.putInt("no", no);
        tag.putString("admin", admin);
        tag.putString("reason", reason);
        if (craftOnly) tag.putBoolean("craftOnly", true);
        return tag;
    }

    static Ban load(CompoundTag tag) {
        BanTarget target = BanTarget.decode(tag.getString("target"));
        if (target == null) return null;
        return new Ban(target, tag.getLong("since"), tag.getLong("until"), tag.getInt("yes"), tag.getInt("no"),
                tag.getString("admin"), tag.getString("reason"), tag.getBoolean("craftOnly"));
    }

    void write(FriendlyByteBuf buf) {
        target.write(buf);
        buf.writeLong(since);
        buf.writeLong(until);
        buf.writeVarInt(yes);
        buf.writeVarInt(no);
        buf.writeUtf(admin, 64);
        buf.writeUtf(reason, 200);
        buf.writeBoolean(craftOnly);
    }

    static Ban read(FriendlyByteBuf buf) {
        return new Ban(BanTarget.read(buf), buf.readLong(), buf.readLong(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(64), buf.readUtf(200), buf.readBoolean());
    }
}
