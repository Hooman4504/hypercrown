package com.hooman.hypercrown.ban;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * An open vote: to ban something for {@code hours} (0 = until lifted), from use or only from crafting ({@code craftOnly}),
 * or to lift a ban ({@code lift}). The player who
 * called it has voted yes; anyone may change their vote until it closes. Times are real time (epoch milliseconds).
 */
public final class BanVote {
    public final int id;
    public final BanTarget target;
    public final boolean lift, craftOnly;
    public final int hours;
    public final UUID proposer;
    public final String proposerName, reason;
    public final long opened, closes;
    final Map<UUID, Boolean> votes = new LinkedHashMap<>();

    public BanVote(int id, BanTarget target, boolean lift, int hours, UUID proposer, String proposerName, String reason, long opened, long closes) {
        this(id, target, lift, false, hours, proposer, proposerName, reason, opened, closes);
    }

    public BanVote(int id, BanTarget target, boolean lift, boolean craftOnly, int hours, UUID proposer, String proposerName, String reason,
                   long opened, long closes) {
        this.id = id;
        this.target = target;
        this.lift = lift;
        this.craftOnly = craftOnly && !lift;
        this.hours = hours;
        this.proposer = proposer;
        this.proposerName = proposerName;
        this.reason = reason;
        this.opened = opened;
        this.closes = closes;
    }

    public int yes() { return (int) votes.values().stream().filter(v -> v).count(); }

    public int no() { return votes.size() - yes(); }

    /** 1 yes, 0 no, -1 hasn't voted. */
    public int voteOf(UUID player) {
        Boolean vote = votes.get(player);
        return vote == null ? -1 : vote ? 1 : 0;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("id", id);
        tag.putString("target", target.encode());
        tag.putBoolean("lift", lift);
        if (craftOnly) tag.putBoolean("craftOnly", true);
        tag.putInt("hours", hours);
        tag.putUUID("proposer", proposer);
        tag.putString("proposerName", proposerName);
        tag.putString("reason", reason);
        tag.putLong("opened", opened);
        tag.putLong("closes", closes);
        ListTag list = new ListTag();
        votes.forEach((who, yes) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("who", who);
            entry.putBoolean("yes", yes);
            list.add(entry);
        });
        tag.put("votes", list);
        return tag;
    }

    static BanVote load(CompoundTag tag) {
        BanTarget target = BanTarget.decode(tag.getString("target"));
        if (target == null || !tag.hasUUID("proposer")) return null;
        BanVote vote = new BanVote(tag.getInt("id"), target, tag.getBoolean("lift"), tag.getBoolean("craftOnly"), tag.getInt("hours"), tag.getUUID("proposer"),
                tag.getString("proposerName"), tag.getString("reason"), tag.getLong("opened"), tag.getLong("closes"));
        ListTag list = tag.getList("votes", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            if (entry.hasUUID("who")) vote.votes.put(entry.getUUID("who"), entry.getBoolean("yes"));
        }
        return vote;
    }
}
