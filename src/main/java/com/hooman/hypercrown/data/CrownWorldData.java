package com.hooman.hypercrown.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** World-wide record of forged crowns (stored in the overworld's data folder). */
public class CrownWorldData extends SavedData {
    private int crownsForged;
    private final List<UUID> forgers = new ArrayList<>();
    private UUID currentOwner;
    private UUID crownId;
    /** Deepslate gem drops per gem id, for the deepslateWorldCapPerGem limit (structure loot is not counted). */
    private final java.util.Map<String, Integer> deepslateGemDrops = new java.util.HashMap<>();
    /** The crown left hanging by a holder who logged out: whose it is, and the item's entity and dimension. */
    private UUID hangingFor, hangingEntity;
    private String hangingDim;
    /** The chunk kept loaded around the dropped crown, so it is never out of reach of the world. */
    private String crownChunkDim;
    private long crownChunk;
    /** Ticks the current owner has held the crown in a way that counts, and the last progress milestone announced. */
    private long holdTicks;
    private int holdMilestone;
    /** Who won this season's contest, once someone has held the crown long enough. */
    private UUID winnerId;
    private String winnerName;
    /** Where the Dragon Egg was last seen, and how: see {@link EggState}. */
    private EggState eggState = EggState.UNKNOWN;
    private String eggDim, eggCarrier;
    private long eggPos;

    /** The pedestal the crown rests on, if it does; and each player's own pedestal, where their crown goes when they log out. */
    private String crownPedestalDim;
    private long crownPedestalPos;
    private final java.util.Map<UUID, Spot> pedestals = new java.util.HashMap<>();

    /** The season being played (from 1), when the winner's ascension ends (epoch millis, 0 if none), and who is owed a trophy. */
    private int season = 1;
    /** Someone has gone into the Nether in this world (see weakUntilNether). */
    private boolean netherOpened;
    private long ascensionEnds;
    private UUID trophyOwed;
    /** Crowns of past seasons, which shatter wherever they turn up. */
    private final java.util.Set<UUID> retiredCrowns = new java.util.HashSet<>();
    private final List<Champion> champions = new ArrayList<>();

    public record Champion(int season, UUID id, String name, long wonAt) {}

    /** Players who have had their starter gem; the world's record, so dying, reconnecting or a restart can't give another. */
    private final java.util.Set<UUID> starterGranted = new java.util.HashSet<>();
    /**
     * Bound gems on their way back to their owners: taken from a death, dropped, or found where they don't belong, and
     * kept here (saved with the world) until the owner is online with room for them. An item is in exactly one place:
     * it is removed from wherever it was before it is put here, and removed from here before it is given back.
     */
    private final java.util.Map<UUID, List<net.minecraft.world.item.ItemStack>> returningGems = new java.util.HashMap<>();

    /** A block in a dimension. */
    public record Spot(String dim, long pos) {}

    public enum EggState { UNKNOWN, CARRIED, DROPPED, PLACED }

    public static CrownWorldData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(CrownWorldData::new, CrownWorldData::load, null), "hypercrown_world");
    }

    private static CrownWorldData load(CompoundTag tag, HolderLookup.Provider provider) {
        CrownWorldData d = new CrownWorldData();
        d.crownsForged = tag.getInt("crownsForged");
        ListTag list = tag.getList("forgers", 11); // 11 = int array
        for (int i = 0; i < list.size(); i++) d.forgers.add(NbtUtils.loadUUID(list.get(i)));
        if (tag.hasUUID("currentOwner")) d.currentOwner = tag.getUUID("currentOwner");
        else if (!d.forgers.isEmpty()) d.currentOwner = d.forgers.get(d.forgers.size() - 1);
        if (tag.hasUUID("crownId")) d.crownId = tag.getUUID("crownId");
        CompoundTag drops = tag.getCompound("deepslateGemDrops");
        for (String key : drops.getAllKeys()) d.deepslateGemDrops.put(key, drops.getInt(key));
        if (tag.hasUUID("hangingFor") && tag.hasUUID("hangingEntity")) {
            d.hangingFor = tag.getUUID("hangingFor");
            d.hangingEntity = tag.getUUID("hangingEntity");
            d.hangingDim = tag.getString("hangingDim");
        }
        if (tag.contains("crownChunkDim")) {
            d.crownChunkDim = tag.getString("crownChunkDim");
            d.crownChunk = tag.getLong("crownChunk");
        }
        if (tag.contains("crownPedestalDim")) { d.crownPedestalDim = tag.getString("crownPedestalDim"); d.crownPedestalPos = tag.getLong("crownPedestalPos"); }
        CompoundTag pedestalTag = tag.getCompound("pedestals");
        for (String key : pedestalTag.getAllKeys()) {
            CompoundTag one = pedestalTag.getCompound(key);
            d.pedestals.put(UUID.fromString(key), new Spot(one.getString("dim"), one.getLong("pos")));
        }
        d.season = Math.max(1, tag.getInt("season"));
        d.netherOpened = tag.getBoolean("netherOpened");
        d.ascensionEnds = tag.getLong("ascensionEnds");
        if (tag.hasUUID("trophyOwed")) d.trophyOwed = tag.getUUID("trophyOwed");
        ListTag retired = tag.getList("retiredCrowns", 11);
        for (int i = 0; i < retired.size(); i++) d.retiredCrowns.add(NbtUtils.loadUUID(retired.get(i)));
        ListTag champs = tag.getList("champions", 10);
        for (int i = 0; i < champs.size(); i++) {
            CompoundTag c = champs.getCompound(i);
            d.champions.add(new Champion(c.getInt("season"), c.getUUID("id"), c.getString("name"), c.getLong("wonAt")));
        }
        ListTag starters = tag.getList("starterGranted", 11);
        for (int i = 0; i < starters.size(); i++) d.starterGranted.add(NbtUtils.loadUUID(starters.get(i)));
        CompoundTag returning = tag.getCompound("returningGems");
        for (String key : returning.getAllKeys()) {
            ListTag items = returning.getList(key, 10);
            List<net.minecraft.world.item.ItemStack> stacks = new ArrayList<>();
            for (int i = 0; i < items.size(); i++) net.minecraft.world.item.ItemStack.parse(provider, items.getCompound(i)).ifPresent(stacks::add);
            if (!stacks.isEmpty()) d.returningGems.put(UUID.fromString(key), stacks);
        }
        d.holdTicks = tag.getLong("holdTicks");
        d.holdMilestone = tag.getInt("holdMilestone");
        if (tag.hasUUID("winnerId")) { d.winnerId = tag.getUUID("winnerId"); d.winnerName = tag.getString("winnerName"); }
        if (tag.contains("eggState")) {
            d.eggState = EggState.values()[Math.max(0, Math.min(EggState.values().length - 1, tag.getInt("eggState")))];
            d.eggDim = tag.getString("eggDim");
            d.eggPos = tag.getLong("eggPos");
            d.eggCarrier = tag.getString("eggCarrier");
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("crownsForged", crownsForged);
        ListTag list = new ListTag();
        forgers.forEach(u -> list.add(NbtUtils.createUUID(u)));
        tag.put("forgers", list);
        if (currentOwner != null) tag.putUUID("currentOwner", currentOwner);
        if (crownId != null) tag.putUUID("crownId", crownId);
        CompoundTag drops = new CompoundTag();
        deepslateGemDrops.forEach(drops::putInt);
        tag.put("deepslateGemDrops", drops);
        if (hangingFor != null) {
            tag.putUUID("hangingFor", hangingFor);
            tag.putUUID("hangingEntity", hangingEntity);
            tag.putString("hangingDim", hangingDim);
        }
        if (crownChunkDim != null) {
            tag.putString("crownChunkDim", crownChunkDim);
            tag.putLong("crownChunk", crownChunk);
        }
        if (crownPedestalDim != null) { tag.putString("crownPedestalDim", crownPedestalDim); tag.putLong("crownPedestalPos", crownPedestalPos); }
        CompoundTag pedestalTag = new CompoundTag();
        pedestals.forEach((id, spot) -> {
            CompoundTag one = new CompoundTag();
            one.putString("dim", spot.dim());
            one.putLong("pos", spot.pos());
            pedestalTag.put(id.toString(), one);
        });
        tag.put("pedestals", pedestalTag);
        tag.putInt("season", season);
        tag.putBoolean("netherOpened", netherOpened);
        tag.putLong("ascensionEnds", ascensionEnds);
        if (trophyOwed != null) tag.putUUID("trophyOwed", trophyOwed);
        ListTag retired = new ListTag();
        retiredCrowns.forEach(u -> retired.add(NbtUtils.createUUID(u)));
        tag.put("retiredCrowns", retired);
        ListTag champs = new ListTag();
        for (Champion c : champions) {
            CompoundTag one = new CompoundTag();
            one.putInt("season", c.season());
            one.putUUID("id", c.id());
            one.putString("name", c.name());
            one.putLong("wonAt", c.wonAt());
            champs.add(one);
        }
        tag.put("champions", champs);
        ListTag starters = new ListTag();
        starterGranted.forEach(u -> starters.add(NbtUtils.createUUID(u)));
        tag.put("starterGranted", starters);
        CompoundTag returning = new CompoundTag();
        returningGems.forEach((owner, stacks) -> {
            ListTag items = new ListTag();
            for (net.minecraft.world.item.ItemStack stack : stacks) if (!stack.isEmpty()) items.add(stack.save(provider));
            if (!items.isEmpty()) returning.put(owner.toString(), items);
        });
        tag.put("returningGems", returning);
        tag.putLong("holdTicks", holdTicks);
        tag.putInt("holdMilestone", holdMilestone);
        if (winnerId != null) { tag.putUUID("winnerId", winnerId); tag.putString("winnerName", winnerName); }
        if (eggState != EggState.UNKNOWN) {
            tag.putInt("eggState", eggState.ordinal());
            tag.putString("eggDim", eggDim);
            tag.putLong("eggPos", eggPos);
            tag.putString("eggCarrier", eggCarrier == null ? "" : eggCarrier);
        }
        return tag;
    }

    public int crownsForged() { return crownsForged; }
    public UUID currentOwner() { return currentOwner; }
    public UUID crownId() { return crownId; }
    public void recordForge(UUID player, UUID id) { crownsForged++; forgers.add(player); currentOwner = player; crownId = id; resetHold(); setDirty(); }
    /** Makes a crown canonical without using up the world's forge limit (creative test rituals). */
    public void recordUncountedForge(UUID player, UUID id) { currentOwner = player; crownId = id; resetHold(); setDirty(); }
    public void claimLegacyCrownId(UUID id) { if (crownId == null) { crownId = id; setDirty(); } }
    public void transferOwnership(UUID player) { currentOwner = player; setDirty(); }
    public int deepslateGemDrops(String gemId) { return deepslateGemDrops.getOrDefault(gemId, 0); }
    public void recordDeepslateGemDrop(String gemId) { deepslateGemDrops.merge(gemId, 1, Integer::sum); setDirty(); }
    public UUID hangingFor() { return hangingFor; }
    public UUID hangingEntity() { return hangingEntity; }
    public String hangingDim() { return hangingDim; }
    public void setHanging(UUID player, String dim, UUID entity) { hangingFor = player; hangingDim = dim; hangingEntity = entity; setDirty(); }
    public void clearHanging() { if (hangingFor != null) { hangingFor = null; hangingEntity = null; hangingDim = null; setDirty(); } }
    public String crownChunkDim() { return crownChunkDim; }
    public long crownChunk() { return crownChunk; }
    public void setCrownChunk(String dim, long chunk) { crownChunkDim = dim; crownChunk = chunk; setDirty(); }
    public void clearCrownChunk() { if (crownChunkDim != null) { crownChunkDim = null; setDirty(); } }
    public Spot crownPedestal() { return crownPedestalDim == null ? null : new Spot(crownPedestalDim, crownPedestalPos); }
    public void setCrownPedestal(Spot spot) {
        crownPedestalDim = spot == null ? null : spot.dim();
        crownPedestalPos = spot == null ? 0 : spot.pos();
        setDirty();
    }
    public Spot pedestalOf(UUID player) { return pedestals.get(player); }
    public void setPedestal(UUID player, Spot spot) { pedestals.put(player, spot); setDirty(); }
    /** Forgets a pedestal that is gone, for whoever had it. */
    public void forgetPedestal(Spot spot) {
        if (pedestals.values().removeIf(spot::equals)) setDirty();
        if (spot.equals(crownPedestal())) setCrownPedestal(null);
    }
    public boolean starterGranted(UUID player) { return starterGranted.contains(player); }
    /** Records the grant; false if this player already had one. */
    public boolean recordStarter(UUID player) { boolean added = starterGranted.add(player); if (added) setDirty(); return added; }
    public void clearStarter(UUID player) { if (starterGranted.remove(player)) setDirty(); }
    /** The gems waiting for this player (live list: change it only through the methods below). */
    public List<net.minecraft.world.item.ItemStack> returningGems(UUID player) {
        return java.util.Collections.unmodifiableList(returningGems.getOrDefault(player, List.of()));
    }
    public void addReturningGem(UUID player, net.minecraft.world.item.ItemStack stack) {
        if (stack.isEmpty()) return;
        returningGems.computeIfAbsent(player, k -> new ArrayList<>()).add(stack);
        setDirty();
    }
    /** Takes a waiting gem off the list, to be given to its owner. */
    public net.minecraft.world.item.ItemStack takeReturningGem(UUID player, int index) {
        List<net.minecraft.world.item.ItemStack> stacks = returningGems.get(player);
        if (stacks == null || index < 0 || index >= stacks.size()) return net.minecraft.world.item.ItemStack.EMPTY;
        net.minecraft.world.item.ItemStack taken = stacks.remove(index);
        if (stacks.isEmpty()) returningGems.remove(player);
        setDirty();
        return taken;
    }
    /** Takes this exact waiting gem off the list (a duplicate, see GemDuplicates). False if it isn't there. */
    public boolean removeReturningGem(UUID player, net.minecraft.world.item.ItemStack stack) {
        List<net.minecraft.world.item.ItemStack> stacks = returningGems.get(player);
        if (stacks == null) return false;
        for (int i = 0; i < stacks.size(); i++)
            if (stacks.get(i) == stack) {
                takeReturningGem(player, i);
                return true;
            }
        return false;
    }
    /** For changes made to a waiting gem in place (its quality, on its owner's death). */
    public void markReturningChanged() { setDirty(); }
    /** For tests: the world record as it would be saved, read back. */
    public static CrownWorldData roundTrip(CrownWorldData data, HolderLookup.Provider provider) {
        return load(data.save(new CompoundTag(), provider), provider);
    }
    public int season() { return season; }
    public boolean netherOpened() { return netherOpened; }
    public void setNetherOpened(boolean opened) { if (netherOpened != opened) { netherOpened = opened; setDirty(); } }
    public long ascensionEnds() { return ascensionEnds; }
    public void setAscensionEnds(long millis) { ascensionEnds = millis; setDirty(); }
    public UUID trophyOwed() { return trophyOwed; }
    public void setTrophyOwed(UUID player) { trophyOwed = player; setDirty(); }
    public boolean isRetired(UUID crown) { return crown != null && retiredCrowns.contains(crown); }
    public List<Champion> champions() { return java.util.Collections.unmodifiableList(champions); }
    public boolean isChampion(UUID player) { return champions.stream().anyMatch(c -> c.id().equals(player)); }

    /**
     * Ends the season: the winner (if any) joins the champions, the crown is retired, and everything about it is
     * cleared so that a new one can be forged. Forged weapons, boss credits and the egg's record are left alone.
     */
    public void endSeason(long now) {
        if (winnerId != null) champions.add(new Champion(season, winnerId, winnerName, now));
        if (crownId != null) retiredCrowns.add(crownId);
        season++;
        crownsForged = 0;
        currentOwner = null;
        crownId = null;
        ascensionEnds = 0;
        crownPedestalDim = null;
        clearHanging();
        clearWinner();
        setDirty();
    }

    public long holdTicks() { return holdTicks; }
    public int holdMilestone() { return holdMilestone; }
    public void setHold(long ticks, int milestone) { holdTicks = ticks; holdMilestone = milestone; setDirty(); }
    public void resetHold() { if (holdTicks != 0 || holdMilestone != 0) { holdTicks = 0; holdMilestone = 0; setDirty(); } }
    public UUID winnerId() { return winnerId; }
    public String winnerName() { return winnerName; }
    public void setWinner(UUID id, String name) { winnerId = id; winnerName = name; setDirty(); }
    public void clearWinner() { winnerId = null; winnerName = null; resetHold(); setDirty(); }
    public EggState eggState() { return eggState; }
    public String eggDim() { return eggDim; }
    public long eggPos() { return eggPos; }
    public String eggCarrier() { return eggCarrier; }
    public void setEgg(EggState state, String dim, long pos, String carrier) {
        if (state == eggState && pos == eggPos && java.util.Objects.equals(dim, eggDim) && java.util.Objects.equals(carrier, eggCarrier)) return;
        eggState = state; eggDim = dim; eggPos = pos; eggCarrier = carrier; setDirty();
    }
    public void clearEgg() { setEgg(EggState.UNKNOWN, null, 0, null); }
    public void reset() { crownsForged = 0; forgers.clear(); currentOwner = null; crownId = null; clearHanging(); clearWinner(); crownPedestalDim = null; setDirty(); }
}
