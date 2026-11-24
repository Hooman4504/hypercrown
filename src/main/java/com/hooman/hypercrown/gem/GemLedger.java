package com.hooman.hypercrown.gem;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The world's record of every bound gem (see {@link GemIdentity}): whose it is, the seal of its genuine copy, and whether
 * it has been used up (enhanced, socketed, spent recharging another). Also the copies {@link GemDuplicates} took away,
 * kept per owner so an operator can give one back if it was taken by mistake.
 */
public final class GemLedger extends SavedData {
    /** One bound gem. */
    public record Entry(UUID owner, long seal, boolean spent) {}

    /** A copy that was taken away: what it was, why, and when (game time). */
    public record SetAside(ItemStack stack, String reason, long when) {}

    /** How many taken copies are kept per owner; the oldest go first past this. */
    public static final int SET_ASIDE_LIMIT = 54;

    private final Map<UUID, Entry> gems = new HashMap<>();
    private final Map<UUID, List<SetAside>> setAside = new HashMap<>();

    public static GemLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(GemLedger::new, GemLedger::load, null), "hypercrown_gem_ledger");
    }

    public @Nullable Entry entry(UUID id) { return gems.get(id); }

    /** This gem's genuine copy now has this seal (and the gem is not used up). */
    public void record(UUID id, UUID owner, long seal) {
        gems.put(id, new Entry(owner, seal, false));
        setDirty();
    }

    /** This gem has been used up: no copy of it is genuine any more. */
    public void spend(UUID id) {
        Entry entry = gems.get(id);
        if (entry == null || entry.spent()) return;
        gems.put(id, new Entry(entry.owner(), entry.seal(), true));
        setDirty();
    }

    public List<SetAside> setAside(UUID owner) {
        return Collections.unmodifiableList(setAside.getOrDefault(owner, List.of()));
    }

    public void setAside(UUID owner, ItemStack stack, String reason, long when) {
        List<SetAside> list = setAside.computeIfAbsent(owner, k -> new ArrayList<>());
        list.add(new SetAside(stack.copy(), reason, when));
        while (list.size() > SET_ASIDE_LIMIT) list.remove(0);
        setDirty();
    }

    /** Takes a set-aside copy out of the record (to give it back). Null if there is none at that index. */
    public @Nullable SetAside release(UUID owner, int index) {
        List<SetAside> list = setAside.get(owner);
        if (list == null || index < 0 || index >= list.size()) return null;
        SetAside taken = list.remove(index);
        if (list.isEmpty()) setAside.remove(owner);
        setDirty();
        return taken;
    }

    private static GemLedger load(CompoundTag tag, HolderLookup.Provider provider) {
        GemLedger ledger = new GemLedger();
        CompoundTag gems = tag.getCompound("gems");
        for (String key : gems.getAllKeys()) {
            CompoundTag one = gems.getCompound(key);
            if (!one.hasUUID("owner")) continue;
            ledger.gems.put(UUID.fromString(key), new Entry(one.getUUID("owner"), one.getLong("seal"), one.getBoolean("spent")));
        }
        CompoundTag aside = tag.getCompound("setAside");
        for (String key : aside.getAllKeys()) {
            ListTag list = aside.getList(key, Tag.TAG_COMPOUND);
            List<SetAside> copies = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                CompoundTag one = list.getCompound(i);
                ItemStack.parse(provider, one.getCompound("item"))
                        .ifPresent(stack -> copies.add(new SetAside(stack, one.getString("reason"), one.getLong("when"))));
            }
            if (!copies.isEmpty()) ledger.setAside.put(UUID.fromString(key), copies);
        }
        return ledger;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag gems = new CompoundTag();
        this.gems.forEach((id, entry) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("owner", entry.owner());
            one.putLong("seal", entry.seal());
            if (entry.spent()) one.putBoolean("spent", true);
            gems.put(id.toString(), one);
        });
        tag.put("gems", gems);
        CompoundTag aside = new CompoundTag();
        setAside.forEach((owner, copies) -> {
            ListTag list = new ListTag();
            for (SetAside copy : copies) {
                if (copy.stack().isEmpty()) continue;
                CompoundTag one = new CompoundTag();
                one.put("item", copy.stack().save(provider));
                one.putString("reason", copy.reason());
                one.putLong("when", copy.when());
                list.add(one);
            }
            if (!list.isEmpty()) aside.put(owner.toString(), list);
        });
        tag.put("setAside", aside);
        return tag;
    }

    /** For tests: the ledger as it would be after a save and a load. */
    public static GemLedger roundTrip(GemLedger ledger, HolderLookup.Provider provider) {
        return load(ledger.save(new CompoundTag(), provider), provider);
    }
}
