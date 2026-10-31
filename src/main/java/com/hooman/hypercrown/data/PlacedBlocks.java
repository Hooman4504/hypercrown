package com.hooman.hypercrown.data;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.common.util.INBTSerializable;

/**
 * Chunk attachment: positions of deepslate-family blocks that a player placed in the gem layer (Y -60 to -40).
 * Breaking such a block never rolls for a gem, which closes the place-and-break farm.
 */
public final class PlacedBlocks implements INBTSerializable<CompoundTag> {
    private final LongOpenHashSet positions = new LongOpenHashSet();

    public void add(BlockPos pos) { positions.add(pos.asLong()); }
    /** Removes the position and reports whether it had been placed by a player. */
    public boolean remove(BlockPos pos) { return positions.remove(pos.asLong()); }
    public boolean isEmpty() { return positions.isEmpty(); }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.putLongArray("positions", positions.toLongArray());
        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        positions.clear();
        for (long pos : tag.getLongArray("positions")) positions.add(pos);
    }
}
