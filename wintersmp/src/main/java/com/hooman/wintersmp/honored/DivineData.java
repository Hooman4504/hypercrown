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
    enum Phase { OPEN, READY, CEREMONY, HUNT, SURVIVED }
    Vow vow;
    static final class Star {
        int left;
        long again;
        Star(int left, long again) { this.left=left; this.again=again; }
    }
    final Map<UUID,Star> stars=new HashMap<>();
    static final class Entry {
        final UUID run;
        final ItemStack original;
        int trials, owed, oathUntil;
        long revealAt;
        int offeringSlot;
        boolean pendingGem; // Retry if the inventory was full at a safe recovery point.
        boolean book=true;
        boolean explored;
        Entry(UUID run, ItemStack original) { this.run = run; this.original = original; }
    }

    FallenRelics fallen;
    boolean localWood;
    boolean courtRestyled;
    BlockPos shrine, altar, ruin;
    final Map<UUID, Entry> quests = new HashMap<>();
    final Map<UUID, ItemStack> returns = new HashMap<>();
    final Map<UUID,UUID> rewards = new HashMap<>();
    ReliquaryItem.Vault vault;
    boolean pendingKey;
    final Map<UUID,java.util.List<ItemStack>> leftovers=new HashMap<>();
    long playedMs;
    long previousSample;
    static final long MIN_PLAY_MS=10L*3600_000;
    // Zero breaks the interval on logout, death or spectator mode. Never persist the monotonic sample.
    void samplePlay(long sample) {
        if(sample>0 && previousSample>0 && playedMs<MIN_PLAY_MS) {
            playedMs=Math.min(MIN_PLAY_MS,playedMs+Math.clamp(sample-previousSample,0L,1000L));
            setDirty();
        }
        previousSample=sample;
    }

    boolean complete(long now) { return now>=until && playedMs>=MIN_PLAY_MS; }

    boolean testHunt;
    Phase phase = Phase.OPEN;
    UUID chosen, previousHolder;
    int returnOfferUntil;
    int season, tick;
    long until, packingUntil, chainReady, secondReady, wardReady;
    // Short combat windows expire on logout, death and restart. Cooldowns survive all three.
    net.minecraft.world.entity.LivingEntity wardTarget, counteredBy;
    boolean groundWard, firstAfterWard;
    net.minecraft.world.entity.LivingEntity pullTarget;
    int pullEnd;
    // Each new move session invalidates pending effects on other entities.
    Object moveSession=new Object();
    int anchorEnd;
    net.minecraft.world.phys.Vec3 anchor;
    net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> anchorLevel;
    int linkDue;
    double linkDistance;
    double grapplePeak;
    long refundA,refundB;
    int wardEnd, landingEnd, nextInput;
    int reboundEnd;
    boolean bouncing;
    double reboundY;
    net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> reboundLevel;
    boolean airborne, slamming, usedSecond, reboundQueued;
    net.minecraft.world.phys.Vec3 wardCenter,wardNormal;
    net.minecraft.world.phys.Vec3 lastGrapplePos,carry;
    void clearMoves() {
        moveSession=new Object();
        clearInputs();
    }
    // A hotbar swap ends local movement controls, not a cast already on another entity.
    void clearInputs() {
        lastGrapplePos=carry=null;
        linkDue=wardEnd=landingEnd=nextInput=reboundEnd=0;
        airborne=slamming=reboundQueued=false;
        wardTarget=counteredBy=null;
        groundWard=firstAfterWard=false;
        pullTarget=null;
        pullEnd=0;
        anchorEnd=0;
        anchor=null;
        wardCenter=wardNormal=null;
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
    boolean host(UUID id) { return fallen==null && live() && id.equals(chosen); }
    boolean finished() { return phase == Phase.SURVIVED; }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        if (shrine != null) tag.putLong("shrine",shrine.asLong());
        if(ruin!=null) tag.putLong("ruin",ruin.asLong());
        if (altar != null) tag.putLong("altar",altar.asLong());
        if (chosen != null) tag.putUUID("chosen",chosen);
        if (previousHolder != null) tag.putUUID("previousHolder",previousHolder);
        tag.putBoolean("testHunt",testHunt);
        tag.putString("phase",phase.name());
        tag.putInt("season",season);
        tag.putLong("packing",packingUntil);
        tag.putLong("until",until);
        tag.putLong("playedMs",playedMs);
        ReliquaryItem.save(this,tag,provider);
        tag.putLong("chain",chainReady);
        tag.putLong("second",secondReady);
        tag.putLong("ward",wardReady);
        tag.putBoolean("courtRestyled",courtRestyled);
        tag.putBoolean("localWood",localWood);
        if(fallen!=null) fallen.save(tag);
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
            one.putLong("revealAt",q.revealAt);
            one.putInt("offeringSlot",q.offeringSlot);
            one.putInt("owed",q.owed);
            one.putBoolean("book",q.book);
            one.putBoolean("explored",q.explored);
            one.put("original",q.original.saveOptional(provider));
            entries.add(one);
        });
        tag.put("entries",entries);
        var sky=new CompoundTag();
        stars.forEach((id,star) -> {
            var one=new CompoundTag();
            one.putInt("left",star.left);
            one.putLong("again",star.again);
            sky.put(id.toString(),one);
        });
        tag.put("stars",sky);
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
        d.courtRestyled=tag.getBoolean("courtRestyled");
        d.localWood=tag.getBoolean("localWood");
        d.testHunt=tag.getBoolean("testHunt");
        d.fallen=FallenRelics.load(tag);
        if (tag.contains("shrine")) d.shrine = BlockPos.of(tag.getLong("shrine"));
        if(tag.contains("ruin")) d.ruin=BlockPos.of(tag.getLong("ruin"));
        if (tag.contains("altar")) d.altar = BlockPos.of(tag.getLong("altar"));
        if (tag.hasUUID("chosen")) d.chosen = tag.getUUID("chosen");
        if (tag.hasUUID("previousHolder")) d.previousHolder = tag.getUUID("previousHolder");
        if (tag.contains("phase")) d.phase = Phase.valueOf(tag.getString("phase"));
        d.season = tag.getInt("season");
        d.packingUntil = tag.getLong("packing");
        d.until = tag.getLong("until");
        d.playedMs = Math.clamp(tag.getLong("playedMs"),0L,MIN_PLAY_MS);
        ReliquaryItem.load(d,tag,provider);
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
            q.revealAt=one.getLong("revealAt");
            q.offeringSlot=Math.clamp(one.getInt("offeringSlot"),0,8);
            q.owed = one.getInt("owed");
            q.book=one.getBoolean("book");
            q.explored = one.getBoolean("explored");
            d.quests.put(one.getUUID("id"),q);
        }
        var sky=tag.getCompound("stars");
        for (String id : sky.getAllKeys()) d.stars.put(UUID.fromString(id),new Star(sky.getCompound(id).getInt("left"),sky.getCompound(id).getLong("again")));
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
