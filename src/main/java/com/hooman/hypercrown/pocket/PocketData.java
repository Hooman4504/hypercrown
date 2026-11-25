package com.hooman.hypercrown.pocket;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Which pocket is whose: each player who opens a gateway is given the next cell along (see {@link PocketDimension}),
 * and keeps it for good. Saved with the world.
 */
public final class PocketData extends SavedData {
    private final Map<UUID, Integer> cells = new HashMap<>();
    /** Pockets start one cell out, leaving the dimension's middle empty. */
    private int next = 1;

    public static PocketData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(PocketData::new, PocketData::load, null),
                "hypercrown_pockets");
    }

    /** A player's pocket, given to them now if they have none yet. */
    public int cellFor(UUID owner) {
        Integer cell = cells.get(owner);
        if (cell == null) {
            cell = next++;
            cells.put(owner, cell);
            setDirty();
        }
        return cell;
    }

    /** A player's pocket, or -1 if they have none. */
    public int cellOf(UUID owner) {
        return cells.getOrDefault(owner, -1);
    }

    public @Nullable UUID ownerOf(int cell) {
        for (Map.Entry<UUID, Integer> entry : cells.entrySet()) if (entry.getValue() == cell) return entry.getKey();
        return null;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("next", next);
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Integer> entry : cells.entrySet()) {
            CompoundTag pocket = new CompoundTag();
            pocket.putUUID("owner", entry.getKey());
            pocket.putInt("cell", entry.getValue());
            list.add(pocket);
        }
        tag.put("pockets", list);
        return tag;
    }

    private static PocketData load(CompoundTag tag, HolderLookup.Provider provider) {
        PocketData data = new PocketData();
        data.next = Math.max(1, tag.getInt("next"));
        for (Tag t : tag.getList("pockets", Tag.TAG_COMPOUND)) {
            CompoundTag pocket = (CompoundTag) t;
            if (!pocket.hasUUID("owner")) continue;
            int cell = pocket.getInt("cell");
            data.cells.put(pocket.getUUID("owner"), cell);
            data.next = Math.max(data.next, cell + 1);
        }
        return data;
    }
}
