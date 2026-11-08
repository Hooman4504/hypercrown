package com.hooman.hypercrown.forge;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Which forged weapons this world has made. Each can be made once: the Crown Forge will not make a second while the first is
 * out there. A weapon that is destroyed (burned up, thrown into the void, despawned) is given back, and an operator can give
 * one back by command. Stored in the overworld's data folder.
 */
public final class ForgedWeaponRegistry extends SavedData {
    public record Entry(UUID forger, String name) {}

    private final Map<String, Entry> forged = new LinkedHashMap<>();

    public static ForgedWeaponRegistry get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ForgedWeaponRegistry::new, ForgedWeaponRegistry::load, null), "hypercrown_forged_weapons");
    }

    public static ForgedWeaponRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ForgedWeaponRegistry registry = new ForgedWeaponRegistry();
        CompoundTag all = tag.getCompound("forged");
        for (String id : all.getAllKeys()) {
            CompoundTag entry = all.getCompound(id);
            registry.forged.put(id, new Entry(entry.hasUUID("forger") ? entry.getUUID("forger") : new UUID(0, 0), entry.getString("name")));
        }
        return registry;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag all = new CompoundTag();
        forged.forEach((id, entry) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("forger", entry.forger());
            one.putString("name", entry.name());
            all.put(id, one);
        });
        tag.put("forged", all);
        return tag;
    }

    /** Who made it, or null if the world has not made one. */
    @Nullable
    public Entry forger(CrownWeaponKind kind) { return forged.get(kind.id()); }

    public boolean isForged(CrownWeaponKind kind) { return forged.containsKey(kind.id()); }

    /** Records the weapon as made. False, with nothing changed, if the world already has one. */
    public boolean claim(CrownWeaponKind kind, UUID forger, String name) {
        if (forged.containsKey(kind.id())) return false;
        forged.put(kind.id(), new Entry(forger, name));
        setDirty();
        return true;
    }

    /** Makes the weapon available again. False if the world had none recorded. */
    public boolean release(CrownWeaponKind kind) {
        if (forged.remove(kind.id()) == null) return false;
        setDirty();
        return true;
    }

    public Map<String, Entry> all() { return java.util.Collections.unmodifiableMap(forged); }
}
