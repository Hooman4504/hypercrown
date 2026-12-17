package com.hooman.hypercrown.quest;

import com.hooman.hypercrown.forge.CrownWeaponKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Every player's weapon questline, and where the Forging Altar is. Stored in the overworld's data folder. */
public final class WeaponQuestData extends SavedData {
    private final Map<UUID, WeaponQuest.Progress> quests = new HashMap<>();
    private boolean altarPlaced;
    /** Which design of the altar the world has: 0 the single block of the first build, {@link #LAYOUT} the platform. */
    public static final int LAYOUT = 4;
    private int layout;
    private @Nullable BlockPos altar;
    /** Items a failed ritual owes players who were offline when it failed, given back when they are next on. */
    private final Map<UUID, java.util.List<net.minecraft.world.item.ItemStack>> owed = new HashMap<>();

    public static WeaponQuestData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(WeaponQuestData::new, WeaponQuestData::load, null), "hypercrown_weapon_quests");
    }

    private static WeaponQuestData load(CompoundTag tag, HolderLookup.Provider provider) {
        WeaponQuestData data = new WeaponQuestData();
        CompoundTag all = tag.getCompound("quests");
        for (String key : all.getAllKeys()) {
            CompoundTag one = all.getCompound(key);
            CrownWeaponKind kind = WeaponQuest.byId(one.getString("kind"));
            if (kind == null) continue;
            WeaponQuest.Progress progress = new WeaponQuest.Progress(kind);
            progress.journey = one.getBoolean("journey");
            progress.gathered = one.getInt("gathered");
            progress.deeds = one.getInt("deeds");
            CompoundTag visits = one.getCompound("visits");
            for (String dim : visits.getAllKeys()) progress.visits.put(dim, visits.getLong(dim));
            data.quests.put(UUID.fromString(key), progress);
        }
        data.altarPlaced = tag.getBoolean("altarPlaced");
        data.layout = tag.getInt("layout");
        if (tag.contains("altar")) data.altar = BlockPos.of(tag.getLong("altar"));
        CompoundTag owed = tag.getCompound("owed");
        for (String key : owed.getAllKeys()) {
            net.minecraft.nbt.ListTag list = owed.getList(key, net.minecraft.nbt.Tag.TAG_COMPOUND);
            java.util.List<net.minecraft.world.item.ItemStack> stacks = new java.util.ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                net.minecraft.world.item.ItemStack stack = net.minecraft.world.item.ItemStack.parseOptional(provider, list.getCompound(i));
                if (!stack.isEmpty()) stacks.add(stack);
            }
            if (!stacks.isEmpty()) data.owed.put(UUID.fromString(key), stacks);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag all = new CompoundTag();
        quests.forEach((player, progress) -> {
            CompoundTag one = new CompoundTag();
            one.putString("kind", progress.kind.id());
            one.putBoolean("journey", progress.journey);
            one.putInt("gathered", progress.gathered);
            one.putInt("deeds", progress.deeds);
            CompoundTag visits = new CompoundTag();
            progress.visits.forEach(visits::putLong);
            one.put("visits", visits);
            all.put(player.toString(), one);
        });
        tag.put("quests", all);
        tag.putBoolean("altarPlaced", altarPlaced);
        tag.putInt("layout", layout);
        if (altar != null) tag.putLong("altar", altar.asLong());
        CompoundTag owedTag = new CompoundTag();
        owed.forEach((player, stacks) -> {
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            for (net.minecraft.world.item.ItemStack stack : stacks) if (!stack.isEmpty()) list.add(stack.save(provider));
            owedTag.put(player.toString(), list);
        });
        tag.put("owed", owedTag);
        return tag;
    }

    public @Nullable WeaponQuest.Progress quest(UUID player) { return quests.get(player); }

    /** Starts a questline, dropping any other the player was on. */
    public WeaponQuest.Progress start(UUID player, CrownWeaponKind kind) {
        WeaponQuest.Progress progress = new WeaponQuest.Progress(kind);
        quests.put(player, progress);
        setDirty();
        return progress;
    }

    public void finish(UUID player) {
        if (quests.remove(player) != null) setDirty();
    }

    public void owe(UUID player, net.minecraft.world.item.ItemStack stack) {
        owed.computeIfAbsent(player, k -> new java.util.ArrayList<>()).add(stack);
        setDirty();
    }

    /** Takes everything owed to the player (empty if nothing is). */
    public java.util.List<net.minecraft.world.item.ItemStack> takeOwed(UUID player) {
        java.util.List<net.minecraft.world.item.ItemStack> stacks = owed.remove(player);
        if (stacks == null) return java.util.List.of();
        setDirty();
        return stacks;
    }

    /** Whether the world has its altar, of the current design (an older one is replaced on the next start). */
    public boolean altarPlaced() { return altarPlaced && layout >= LAYOUT; }
    public @Nullable BlockPos altar() { return altar; }

    public void setAltar(@Nullable BlockPos pos) {
        altar = pos;
        altarPlaced = true;
        layout = LAYOUT;
        setDirty();
    }
}
