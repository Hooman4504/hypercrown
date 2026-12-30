package com.hooman.wintersmp.honored;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** One record per world. Quest identity is independent of both the player's name and the gem item. */
final class DivineData extends SavedData {
    enum Phase { OPEN, READY, CEREMONY, HUNT, SURVIVED, FALLEN }
    static final class Entry {
        final UUID run;
        final ItemStack original;
        int trials, owed;
        boolean book=true; // Owed the book of the trials, once there is room.
        boolean explored;
        long lastDay=-1; // The real day the last trial was finished on (Trials.today).
        long touched=System.currentTimeMillis(); // When they last got anywhere, for giving up their place.
        Entry(UUID run, ItemStack original) { this.run = run; this.original = original; }
    }

    BlockPos shrine, altar;
    /** The altar the ruin was built round, if it was. */
    BlockPos ruin;
    final Map<UUID, Entry> quests = new HashMap<>();
    final Map<UUID, ItemStack> returns = new HashMap<>();
    /** The gem held over the shrine, if one is. Not saved as such: see {@link Vow}. */
    Vow vow;
    final Map<UUID,UUID> rewards = new HashMap<>();
    ReliquaryItem.Vault vault;
    boolean pendingKey;
    final Map<UUID,java.util.List<ItemStack>> leftovers=new HashMap<>();
    String chosenName="";
    /** The star a mace's carrier sees over the shrine: ticks of being online it has left, and when (real time) another may come. */
    static final class Star {
        int left;
        long again;
        Star(int left, long again) { this.left=left; this.again=again; }
    }
    final Map<UUID,Star> stars=new HashMap<>();
    /** Owed a choice of team, and of one piece of the gear; and who has the title for good. */
    final java.util.Set<UUID> teamless=new java.util.HashSet<>(), keepsakes=new java.util.HashSet<>(), titled=new java.util.HashSet<>();
    long playedMs;
    long previousSample;
    static long minPlayMs() { return com.hooman.wintersmp.WinterConfig.HUNT_ONLINE_HOURS.get()*3600_000L; }
    static long huntMs() { return com.hooman.wintersmp.WinterConfig.HUNT_HOURS.get()*3600_000L; }
    long playLeft() { return Math.max(0,minPlayMs()-playedMs); }
    // Zero breaks the interval on logout, death or spectator mode. Never persist the monotonic sample.
    void samplePlay(long sample) {
        if(sample>0 && previousSample>0 && playedMs<minPlayMs()) {
            playedMs=Math.min(minPlayMs(),playedMs+Math.clamp(sample-previousSample,0L,1000L));
            setDirty();
        }
        previousSample=sample;
    }

    boolean complete(long now) { return now>=until && playedMs>=minPlayMs(); }

    Phase phase = Phase.OPEN;
    UUID chosen;
    int season, tick;
    long until, pulseReady, packingUntil, chainReady, secondReady, wardReady;
    // Short combat windows expire on logout, death and restart. Cooldowns survive all three.
    int wardEnd, landingEnd, nextInput;
    int reboundEnd;
    boolean bouncing;
    double reboundY;
    net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> reboundLevel;
    boolean reboundRequested, airborne, slamming, usedSecond;
    net.minecraft.world.phys.Vec3 wardCenter;
    net.minecraft.world.phys.Vec3 lastGrapplePos,carry;
    void clearMoves() {
        lastGrapplePos=carry=null;
        wardEnd=landingEnd=nextInput=reboundEnd=0;
        airborne=slamming=false;
        wardCenter=null;
    }
    net.minecraft.world.phys.Vec3 liftFrom;
    boolean weakened, rearm;
    UUID fighter;
    int kills;
    long arenaDeadline;
    // Arena enemies are tagged and removed on the next reset, even across unloaded chunks.
    UUID wave;

    static DivineData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(DivineData::new, DivineData::load, null), "wintersmp_divinity");
    }

    boolean live() { return phase == Phase.CEREMONY || phase == Phase.HUNT; }
    boolean host(UUID id) { return live() && id.equals(chosen); }
    boolean finished() { return phase == Phase.SURVIVED || phase == Phase.FALLEN; }

    private static void saveIds(CompoundTag tag, String key, java.util.Set<UUID> ids) {
        ListTag list = new ListTag();
        for (UUID id : ids) list.add(net.minecraft.nbt.NbtUtils.createUUID(id));
        tag.put(key,list);
    }

    private static void loadIds(CompoundTag tag, String key, java.util.Set<UUID> ids) {
        for (Tag id : tag.getList(key,Tag.TAG_INT_ARRAY)) ids.add(net.minecraft.nbt.NbtUtils.loadUUID(id));
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        if (ruin != null) tag.putLong("ruin",ruin.asLong());
        if (shrine != null) tag.putLong("shrine",shrine.asLong());
        if (altar != null) tag.putLong("altar",altar.asLong());
        if (chosen != null) tag.putUUID("chosen",chosen);
        tag.putString("chosenName",chosenName);
        var sky=new CompoundTag();
        stars.forEach((id,star) -> {
            var one=new CompoundTag();
            one.putInt("left",star.left);
            one.putLong("again",star.again);
            sky.put(id.toString(),one);
        });
        tag.put("stars",sky);
        saveIds(tag,"teamless",teamless);
        saveIds(tag,"keepsakes",keepsakes);
        saveIds(tag,"titled",titled);
        tag.putString("phase",phase.name());
        tag.putInt("season",season);
        tag.putLong("packing",packingUntil);
        tag.putLong("until",until);
        tag.putLong("playedMs",playedMs);
        ReliquaryItem.save(this,tag,provider);
        tag.putLong("pulse",pulseReady);
        tag.putLong("chain",chainReady);
        tag.putLong("second",secondReady);
        tag.putLong("ward",wardReady);
        tag.putBoolean("weakened",weakened);
        tag.putBoolean("rearm",rearm);
        tag.putInt("tick",tick);
        if (fighter != null) {
            tag.putUUID("fighter",fighter);
            tag.putUUID("wave",wave);
            tag.putInt("kills",kills);
            tag.putLong("deadline",arenaDeadline);
        }
        ListTag entries = new ListTag();
        quests.forEach((id,q) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id",id);
            one.putUUID("run",q.run);
            one.putInt("trials",q.trials);
            one.putBoolean("book",q.book);
            one.putInt("owed",q.owed);
            one.putBoolean("explored",q.explored);
            one.putLong("lastDay",q.lastDay);
            one.putLong("touched",q.touched);
            one.put("original",q.original.saveOptional(provider));
            entries.add(one);
        });
        tag.put("entries",entries);
        ListTag refunds = new ListTag();
        var owed=new HashMap<>(returns);
        if(vow!=null && !vow.broken()) owed.put(vow.owner,vow.gem);
        owed.forEach((id,stack) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id",id);
            one.put("gem",stack.save(provider));
            refunds.add(one);
        });
        tag.put("returns",refunds);
        CompoundTag grants=new CompoundTag();
        rewards.forEach((id,run) -> grants.putUUID(id.toString(),run));
        tag.put("grants",grants);
        return tag;
    }

    static DivineData load(CompoundTag tag, HolderLookup.Provider provider) {
        DivineData d = new DivineData();
        if (tag.contains("ruin")) d.ruin = BlockPos.of(tag.getLong("ruin"));
        if (tag.contains("shrine")) d.shrine = BlockPos.of(tag.getLong("shrine"));
        if (tag.contains("altar")) d.altar = BlockPos.of(tag.getLong("altar"));
        if (tag.hasUUID("chosen")) d.chosen = tag.getUUID("chosen");
        d.chosenName = tag.getString("chosenName");
        var sky=tag.getCompound("stars");
        for (String id : sky.getAllKeys()) d.stars.put(UUID.fromString(id),new Star(sky.getCompound(id).getInt("left"),sky.getCompound(id).getLong("again")));
        loadIds(tag,"teamless",d.teamless);
        loadIds(tag,"keepsakes",d.keepsakes);
        loadIds(tag,"titled",d.titled);
        if (tag.contains("phase")) d.phase = Phase.valueOf(tag.getString("phase"));
        d.season = tag.getInt("season");
        d.packingUntil = tag.getLong("packing");
        d.until = tag.getLong("until");
        d.playedMs = Math.max(0L,tag.getLong("playedMs"));
        ReliquaryItem.load(d,tag,provider);
        d.pulseReady = tag.getLong("pulse");
        d.chainReady=tag.getLong("chain");
        d.secondReady=tag.getLong("second");
        d.wardReady=tag.getLong("ward");
        d.weakened = tag.getBoolean("weakened");
        d.rearm = tag.getBoolean("rearm");
        d.tick = tag.getInt("tick");
        if (tag.hasUUID("fighter")) {
            d.fighter = tag.getUUID("fighter");
            d.wave = tag.getUUID("wave");
            d.kills = tag.getInt("kills");
            d.arenaDeadline = tag.getLong("deadline");
        }
        for (Tag row : tag.getList("entries",Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag)row;
            Entry q = new Entry(one.getUUID("run"),ItemStack.parseOptional(provider,one.getCompound("original")));
            q.trials = one.getInt("trials");
            if (one.contains("book")) q.book = one.getBoolean("book"); // Trials from before there was a book are owed one.
            q.owed = one.getInt("owed");
            q.explored = one.getBoolean("explored");
            if (one.contains("lastDay")) q.lastDay = one.getLong("lastDay");
            if (one.contains("touched")) q.touched = one.getLong("touched");
            d.quests.put(one.getUUID("id"),q);
        }
        for (Tag row : tag.getList("returns",Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag)row;
            ItemStack stack = ItemStack.parseOptional(provider,one.getCompound("gem"));
            if (!stack.isEmpty()) d.returns.put(one.getUUID("id"),stack);
        }
        CompoundTag grants=tag.getCompound("grants");
        for (String id:grants.getAllKeys()) d.rewards.put(UUID.fromString(id),grants.getUUID(id));
        return d;
    }
}
