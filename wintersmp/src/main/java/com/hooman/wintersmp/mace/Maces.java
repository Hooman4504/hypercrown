package com.hooman.wintersmp.mace;

import com.hooman.hypercrown.event.Trackables;
import com.hooman.wintersmp.WinterRegistries;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.events.EventData;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The named maces: making one (each only once a world), whether a mace may smash now (a named one on its cooldown
 * hits as a plain mace), and who carries each, for the Tracker Tablet (Hypercrown's record of who carries what, under
 * {@code mace:<id>}). Ordinary maces can't be enchanted at all ({@code mixin/MaceItemMixin}).
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class Maces {
    private Maces() {}

    /** A named mace with its enchantments. */
    public static ItemStack stack(MaceKind kind, HolderLookup.Provider registries) {
        ItemStack stack = new ItemStack(WinterRegistries.mace(kind).get());
        stack.set(DataComponents.ENCHANTMENTS, kind.enchantments(registries));
        return stack;
    }

    public static boolean made(MinecraftServer server, MaceKind kind) {
        return EventData.get(server).macesMade.contains(kind.id);
    }

    /** Makes one, if this world hasn't had it yet (null if it has). */
    public static ItemStack make(MinecraftServer server, MaceKind kind) {
        EventData data = EventData.get(server);
        if (!data.macesMade.add(kind.id)) return ItemStack.EMPTY;
        data.setDirty();
        return stack(kind, server.registryAccess());
    }

    /** Lets this world make it again (an operator's fix). */
    public static void forget(MinecraftServer server, MaceKind kind) {
        EventData data = EventData.get(server);
        if (data.macesMade.remove(kind.id)) data.setDirty();
        Trackables.Seen.get(server).forget(key(kind));
    }

    /** Whether this mace smashes now: not a named mace on its cooldown. */
    public static boolean canSmash(LivingEntity wielder) {
        return !(wielder instanceof Player player && wielder.getMainHandItem().getItem() instanceof NamedMaceItem mace
                && player.getCooldowns().isOnCooldown(mace));
    }

    public static String key(MaceKind kind) {
        return "mace:" + kind.id;
    }

    /** Every five seconds, who carries each named mace. */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 100 != 40) return;
        long now = System.currentTimeMillis();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) look(player, now);
    }

    public static void look(ServerPlayer player, long now) {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).getItem() instanceof NamedMaceItem mace)
                Trackables.Seen.get(player.server).saw(key(mace.kind()), player.getGameProfile().getName(), now);
        }
    }
}
