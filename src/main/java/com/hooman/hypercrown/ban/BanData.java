package com.hooman.hypercrown.ban;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The world's bans (saved as {@code hypercrown_bans}): what is banned, the votes open, the history, when each player
 * last called a vote, and what can't be voted on again yet after a failed vote.
 */
public final class BanData extends SavedData {
    /** How many history lines are kept. */
    public static final int HISTORY = 24;

    final List<Ban> bans = new ArrayList<>();
    final List<BanVote> votes = new ArrayList<>();
    final List<BanRecord> history = new ArrayList<>();
    final Map<UUID, Long> lastProposal = new HashMap<>();
    /** Encoded target → when it can be voted on again (epoch ms). */
    final Map<String, Long> retryAfter = new HashMap<>();
    int nextVoteId = 1;

    public static BanData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(BanData::new, BanData::load, null), "hypercrown_bans");
    }

    public List<Ban> bans() { return List.copyOf(bans); }

    public List<BanVote> votes() { return List.copyOf(votes); }

    public List<BanRecord> history() { return List.copyOf(history); }

    public @Nullable Ban ban(BanTarget target) {
        for (Ban ban : bans) if (ban.target().equals(target)) return ban;
        return null;
    }

    public @Nullable BanVote vote(int id) {
        for (BanVote vote : votes) if (vote.id == id) return vote;
        return null;
    }

    public @Nullable BanVote voteOn(BanTarget target) {
        for (BanVote vote : votes) if (vote.target.equals(target)) return vote;
        return null;
    }

    public long lastProposal(UUID player) { return lastProposal.getOrDefault(player, 0L); }

    public long retryAfter(BanTarget target) { return retryAfter.getOrDefault(target.encode(), 0L); }

    void record(BanRecord record) {
        history.add(0, record);
        while (history.size() > HISTORY) history.remove(history.size() - 1);
        setDirty();
    }

    /** For operators and tests: forget when players called votes and what failed lately. */
    public void clearCooldowns() {
        lastProposal.clear();
        retryAfter.clear();
        setDirty();
    }

    private static BanData load(CompoundTag tag, HolderLookup.Provider provider) {
        BanData data = new BanData();
        ListTag bans = tag.getList("bans", Tag.TAG_COMPOUND);
        for (int i = 0; i < bans.size(); i++) {
            Ban ban = Ban.load(bans.getCompound(i));
            if (ban != null) data.bans.add(ban);
        }
        ListTag votes = tag.getList("votes", Tag.TAG_COMPOUND);
        for (int i = 0; i < votes.size(); i++) {
            BanVote vote = BanVote.load(votes.getCompound(i));
            if (vote != null) data.votes.add(vote);
        }
        ListTag history = tag.getList("history", Tag.TAG_COMPOUND);
        for (int i = 0; i < history.size(); i++) {
            BanRecord record = BanRecord.load(history.getCompound(i));
            if (record != null) data.history.add(record);
        }
        CompoundTag last = tag.getCompound("lastProposal");
        for (String key : last.getAllKeys()) {
            try {
                data.lastProposal.put(UUID.fromString(key), last.getLong(key));
            } catch (IllegalArgumentException ignored) {
            }
        }
        CompoundTag retry = tag.getCompound("retryAfter");
        for (String key : retry.getAllKeys()) data.retryAfter.put(key, retry.getLong(key));
        data.nextVoteId = Math.max(1, tag.getInt("nextVoteId"));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag bans = new ListTag();
        for (Ban ban : this.bans) bans.add(ban.save());
        tag.put("bans", bans);
        ListTag votes = new ListTag();
        for (BanVote vote : this.votes) votes.add(vote.save());
        tag.put("votes", votes);
        ListTag history = new ListTag();
        for (BanRecord record : this.history) history.add(record.save());
        tag.put("history", history);
        CompoundTag last = new CompoundTag();
        lastProposal.forEach((who, at) -> last.putLong(who.toString(), at));
        tag.put("lastProposal", last);
        CompoundTag retry = new CompoundTag();
        retryAfter.forEach(retry::putLong);
        tag.put("retryAfter", retry);
        tag.putInt("nextVoteId", nextVoteId);
        return tag;
    }
}
