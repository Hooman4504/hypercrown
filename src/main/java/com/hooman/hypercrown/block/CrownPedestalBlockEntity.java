package com.hooman.hypercrown.block;

import com.hooman.hypercrown.event.CrownContest;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds the crown on a {@link CrownPedestalBlock}. It is not a container, so hoppers and storage mods can't reach it. */
public class CrownPedestalBlockEntity extends BlockEntity {
    private ItemStack crown = ItemStack.EMPTY;

    public CrownPedestalBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistries.CROWN_PEDESTAL_ENTITY.get(), pos, state);
    }

    public ItemStack crown() {
        return crown;
    }

    public boolean holds() {
        return !crown.isEmpty();
    }

    public void setCrown(ItemStack stack) {
        crown = stack;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /** While it holds the world's crown, the pedestal keeps its chunk loaded, so the crown is always in the world. */
    public static void serverTick(Level level, BlockPos pos, BlockState state, CrownPedestalBlockEntity pedestal) {
        if (level.getGameTime() % 20 != 0 || !(level instanceof ServerLevel server) || !pedestal.holds()) return;
        if (com.hooman.hypercrown.event.CrownSeasons.retired(server.getServer(), pedestal.crown)) pedestal.setCrown(ItemStack.EMPTY);
        else if (CrownContest.isWorldCrown(server.getServer(), pedestal.crown)) CrownContest.keepLoaded(server, new ChunkPos(pos));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!crown.isEmpty()) tag.put("crown", crown.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        crown = tag.contains("crown") ? ItemStack.parseOptional(registries, tag.getCompound("crown")) : ItemStack.EMPTY;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
