package com.hooman.wintersmp;

import com.hooman.wintersmp.combat.CombatLog;
import com.hooman.wintersmp.fairplay.FairPlay;
import com.hooman.wintersmp.team.Team;
import com.hooman.wintersmp.team.TeamId;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everything Winter SMP keeps with the world: the teams, the auction's players, the season, the combat log. */
public final class WinterData extends SavedData {
    /** A player in the auction: their value, and once drafted, their team and price. */
    public static final class Pick {
        public String name;
        public int value;
        public @Nullable TeamId team;
        public int price;

        public Pick(String name, int value) {
            this.name = name;
            this.value = value;
        }

        public boolean sold() {
            return team != null;
        }
    }

    public final EnumMap<TeamId, Team> teams = new EnumMap<>(TeamId.class);
    public final Map<UUID, Pick> picks = new LinkedHashMap<>();
    /** Drafted while offline: told on their next join. */
    public final Map<UUID, Pick> notices = new LinkedHashMap<>();
    /** When the season started (epoch ms), 0 if it hasn't. */
    public long seasonStart;
    public boolean courtCompleted;
    public net.minecraft.core.BlockPos courtFloor;
    // -1 waits for the auction, positive counts down the reveal, zero admits late arrivals.
    public int crownHandoff = -1;
    // Cosmetic flights are retried after a restart. Only Hypercrown records actual grants.
    public final Map<UUID,com.hooman.wintersmp.auction.CrownHandoff.Flight> starterFlights=new LinkedHashMap<>();
    public int netherDay = WinterConfig.NETHER_DAY.getDefault(), endDay = WinterConfig.END_DAY.getDefault();
    public final Map<UUID, List<CombatLog.Entry>> combatLog = new LinkedHashMap<>();
    public final Map<UUID, List<FairPlay.Entry>> cheatLog = new LinkedHashMap<>();

    /** Detached practice roster, never registered with world storage. */
    public static WinterData practiceRoster() { return new WinterData(); }

    private WinterData() {
        for (TeamId id : TeamId.values()) teams.put(id, Team.create(id, this::setDirty));
    }

    public static WinterData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(WinterData::new, WinterData::load, null), "wintersmp");
    }

    public Team team(TeamId id) {
        return teams.get(id);
    }

    public @Nullable Team teamOf(UUID player) {
        for (Team team : teams.values()) if (team.has(player)) return team;
        return null;
    }

    public @Nullable Team ledBy(UUID player) {
        for (Team team : teams.values()) if (player.equals(team.leader)) return team;
        return null;
    }

    /** Back to a fresh world's (tests). */
    public void reset() {
        for (TeamId id : TeamId.values()) {
            Team fresh = Team.create(id, this::setDirty);
            teams.put(id, fresh);
        }
        picks.clear();
        notices.clear();
        seasonStart = 0;
        courtCompleted=false;
        courtFloor=null;
        crownHandoff = -1;
        starterFlights.clear();
        netherDay = WinterConfig.NETHER_DAY.get();
        endDay = WinterConfig.END_DAY.get();
        combatLog.clear();
        cheatLog.clear();
        setDirty();
    }

    public static WinterData load(CompoundTag tag, HolderLookup.Provider provider) {
        WinterData data = new WinterData();
        CompoundTag teams = tag.getCompound("teams");
        for (TeamId id : TeamId.values()) if (teams.contains(id.id())) data.team(id).load(teams.getCompound(id.id()), provider);
        for (Tag each : tag.getList("picks", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) each;
            Pick pick = new Pick(one.getString("name"), one.getInt("value"));
            pick.team = TeamId.byId(one.getString("team"));
            pick.price = one.getInt("price");
            data.picks.put(one.getUUID("id"), pick);
        }
        for (Tag each : tag.getList("notices", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) each;
            Pick pick = data.picks.get(one.getUUID("id"));
            if (pick != null) data.notices.put(one.getUUID("id"), pick);
        }
        data.seasonStart = tag.getLong("seasonStart");
        data.courtCompleted=tag.getBoolean("courtCompleted");
        if(tag.contains("courtFloor")) data.courtFloor=net.minecraft.core.BlockPos.of(tag.getLong("courtFloor"));
        data.crownHandoff = tag.contains("crownHandoff") ? tag.getInt("crownHandoff") : (data.seasonStart>0 ? 0 : -1);
        if (tag.contains("netherDay")) data.netherDay = tag.getInt("netherDay");
        if (tag.contains("endDay")) data.endDay = tag.getInt("endDay");
        CompoundTag log = tag.getCompound("combatLog");
        for (String key : log.getAllKeys()) {
            List<CombatLog.Entry> entries = new ArrayList<>();
            for (Tag each : log.getList(key, Tag.TAG_COMPOUND)) entries.add(CombatLog.Entry.load((CompoundTag) each));
            data.combatLog.put(UUID.fromString(key), entries);
        }
        CompoundTag cheats = tag.getCompound("cheatLog");
        for (String key : cheats.getAllKeys()) {
            List<FairPlay.Entry> entries = new ArrayList<>();
            for (Tag each : cheats.getList(key, Tag.TAG_COMPOUND)) entries.add(FairPlay.Entry.load((CompoundTag) each));
            data.cheatLog.put(UUID.fromString(key), entries);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag teams = new CompoundTag();
        this.teams.forEach((id, team) -> teams.put(id.id(), team.save(provider)));
        tag.put("teams", teams);
        ListTag picks = new ListTag();
        this.picks.forEach((uuid, pick) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", uuid);
            one.putString("name", pick.name);
            one.putInt("value", pick.value);
            if (pick.team != null) one.putString("team", pick.team.id());
            one.putInt("price", pick.price);
            picks.add(one);
        });
        tag.put("picks", picks);
        ListTag notices = new ListTag();
        this.notices.keySet().forEach(uuid -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", uuid);
            notices.add(one);
        });
        tag.put("notices", notices);
        tag.putLong("seasonStart", seasonStart);
        tag.putBoolean("courtCompleted",courtCompleted);
        if(courtFloor!=null) tag.putLong("courtFloor",courtFloor.asLong());
        else tag.remove("courtFloor");
        tag.putInt("crownHandoff",crownHandoff);
        tag.putInt("netherDay", netherDay);
        tag.putInt("endDay", endDay);
        CompoundTag log = new CompoundTag();
        combatLog.forEach((uuid, entries) -> {
            ListTag list = new ListTag();
            for (CombatLog.Entry entry : entries) list.add(entry.save());
            log.put(uuid.toString(), list);
        });
        tag.put("combatLog", log);
        CompoundTag cheats = new CompoundTag();
        cheatLog.forEach((uuid, entries) -> {
            ListTag list = new ListTag();
            for (FairPlay.Entry entry : entries) list.add(entry.save());
            cheats.put(uuid.toString(), list);
        });
        tag.put("cheatLog", cheats);
        return tag;
    }
}
