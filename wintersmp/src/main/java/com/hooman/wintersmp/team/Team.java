package com.hooman.wintersmp.team;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** One team: its name and colour, its leader, the auction budget left, its members, and its stash. */
public final class Team {
    public static final int STASH_SIZE = 54;

    public final TeamId id;
    public String name;
    public ChatFormatting color;
    public @Nullable UUID leader;
    public String leaderName = "";
    public int budget;
    /** Everyone on the team, the leader included, by id, with the name they were last seen with. */
    public final Map<UUID, String> members = new LinkedHashMap<>();
    public final SimpleContainer stash = new SimpleContainer(STASH_SIZE) {
        @Override public boolean stillValid(net.minecraft.world.entity.player.Player player) {
            return player instanceof net.minecraft.server.level.ServerPlayer server && Teams.of(server) == Team.this;
        }
    };

    private Team(TeamId id) {
        this.id = id;
        this.name = id.defaultName;
        this.color = id.defaultColor;
    }

    /** A team whose stash marks the world's data changed whenever its items change. */
    public static Team create(TeamId id, Runnable changed) {
        Team team = new Team(id);
        team.stash.addListener(container -> changed.run());
        return team;
    }

    public MutableComponent label() {
        return Component.literal(name).withStyle(color);
    }

    public boolean has(UUID player) {
        return members.containsKey(player);
    }

    public CompoundTag save(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.putString("name", name);
        tag.putString("color", color.getName());
        if (leader != null) {
            tag.putUUID("leader", leader);
            tag.putString("leaderName", leaderName);
        }
        tag.putInt("budget", budget);
        ListTag list = new ListTag();
        members.forEach((uuid, playerName) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", uuid);
            one.putString("name", playerName);
            list.add(one);
        });
        tag.put("members", list);
        NonNullList<ItemStack> items = NonNullList.withSize(STASH_SIZE, ItemStack.EMPTY);
        for (int i = 0; i < STASH_SIZE; i++) items.set(i, stash.getItem(i));
        tag.put("stash", ContainerHelper.saveAllItems(new CompoundTag(), items, provider));
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider provider) {
        name = tag.getString("name");
        ChatFormatting saved = ChatFormatting.getByName(tag.getString("color"));
        if (saved != null && saved.isColor()) color = saved;
        leader = tag.hasUUID("leader") ? tag.getUUID("leader") : null;
        leaderName = tag.getString("leaderName");
        budget = tag.getInt("budget");
        for (Tag each : tag.getList("members", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) each;
            members.put(one.getUUID("id"), one.getString("name"));
        }
        NonNullList<ItemStack> items = NonNullList.withSize(STASH_SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag.getCompound("stash"), items, provider);
        for (int i = 0; i < STASH_SIZE; i++) stash.setItem(i, items.get(i));
    }
}
