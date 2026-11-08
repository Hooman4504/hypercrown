package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.block.CrownPedestalBlockEntity;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.EndPodiumFeature;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;
import java.util.UUID;

/**
 * How a season ends. The player who holds the crown long enough ascends: for a set number of real hours, while they wear
 * the crown, they can't be hurt, its ward doesn't apply, and its cooldowns are shorter. Their crown can't be taken from
 * them, and it stays with them when they log out. When the ascension is over, the crown shatters wherever it is, a new
 * Dragon Egg is set on the End's exit portal, and the next season's race begins in the same world. Winners are
 * remembered: they get a Champion's Circlet, and a crown before their name from then on.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class CrownSeasons {
    private CrownSeasons() {}

    private static final String CHAMPION_MARK = "♔ ";
    private static final int AURA_TICKS = 10;

    static long nowMillis() {
        return System.currentTimeMillis();
    }

    private static void announce(MinecraftServer server, Component message) {
        server.getPlayerList().broadcastSystemMessage(message.copy().withStyle(ChatFormatting.GOLD), false);
    }

    /** Whether the season's winner is in their ascension. */
    public static boolean ascending(MinecraftServer server) {
        CrownWorldData world = CrownWorldData.get(server);
        return world.winnerId() != null && world.ascensionEnds() > nowMillis();
    }

    /** Whether this player is the ascended winner. Their crown stays theirs, whether or not they are wearing it. */
    public static boolean isAscendedWinner(Player player) {
        return player instanceof ServerPlayer sp && ascending(sp.getServer()) && sp.getUUID().equals(CrownWorldData.get(sp.getServer()).winnerId());
    }

    /** Whether this player has the ascension's powers: they are the ascended winner, wearing the world's crown. */
    public static boolean ascended(Player player) {
        return CrownContest.active() && isAscendedWinner(player) && CrownHelper.isCanonicalHypercrown((ServerPlayer) player);
    }

    /** Cooldowns are shorter for an ascended wearer. */
    public static int cooldown(Player player, int ticks) {
        return ascended(player) ? (int) Math.round(ticks * HypercrownConfig.ASCENSION_COOLDOWN_SCALE.get()) : ticks;
    }

    /** Called when the crown is won: the winner ascends, or with no ascension time, the season ends at once. */
    public static void onWin(MinecraftServer server, UUID winner, Component shownName) {
        CrownWorldData world = CrownWorldData.get(server);
        world.setTrophyOwed(winner);
        ServerPlayer online = server.getPlayerList().getPlayer(winner);
        if (online != null) giveOwedTrophy(online);
        refreshNames(server);
        int hours = HypercrownConfig.ASCENSION_HOURS.get();
        if (hours <= 0) {
            endSeason(server);
            return;
        }
        world.setAscensionEnds(nowMillis() + hours * 3_600_000L);
        announce(server, Component.translatable("message.hypercrown.season.ascended", shownName, hours));
    }

    /** The crown shatters, a new egg is set, and the next season begins. */
    public static void endSeason(MinecraftServer server) {
        CrownWorldData world = CrownWorldData.get(server);
        int ended = world.season();
        String winner = world.winnerName();
        CrownPedestalBlockEntity pedestal = CrownHold.pedestal(server);
        if (pedestal != null) pedestal.setCrown(ItemStack.EMPTY);
        world.endSeason(nowMillis());
        CrownContest.releaseChunk(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) shatterHeld(player);
        if (HypercrownConfig.NEW_EGG_EACH_SEASON.get()) placeEgg(server);
        refreshNames(server);
        announce(server, winner == null ? Component.translatable("message.hypercrown.season.ended_unwon", ended)
                : Component.translatable("message.hypercrown.season.ended", ended, winner));
        Component title = Component.translatable("title.hypercrown.season", world.season()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        Component subtitle = Component.translatable("title.hypercrown.season.subtitle").withStyle(ChatFormatting.YELLOW);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.connection.send(new ClientboundSetTitleTextPacket(title));
            player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            player.playNotifySound(SoundEvents.END_PORTAL_SPAWN, SoundSource.MASTER, 0.6f, 1.2f);
        }
    }

    /** Whether this is a crown from a past season. */
    public static boolean retired(MinecraftServer server, ItemStack stack) {
        return stack.is(ModRegistries.HYPERCROWN.get()) && CrownWorldData.get(server).isRetired(stack.get(ModRegistries.CROWN_ID.get()));
    }

    /** Takes any past season's crown out of this player's inventory. */
    public static void shatterHeld(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        boolean shattered = false;
        for (var list : List.of(inventory.armor, inventory.items, inventory.offhand))
            for (int i = 0; i < list.size(); i++)
                if (retired(player.getServer(), list.get(i))) {
                    list.set(i, ItemStack.EMPTY);
                    shattered = true;
                }
        if (!shattered) return;
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.5f, 0.5f);
        player.displayClientMessage(Component.translatable("message.hypercrown.season.shattered").withStyle(ChatFormatting.LIGHT_PURPLE), false);
    }

    /** Sets a Dragon Egg on top of the End's exit portal, unless one is already there. */
    public static void placeEgg(MinecraftServer server) {
        ServerLevel end = server.getLevel(Level.END);
        if (end == null) return;
        BlockPos podium = EndPodiumFeature.getLocation(BlockPos.ZERO);
        end.getChunk(podium); // load it, so the heightmap is real
        BlockPos top = end.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, podium);
        if (end.getBlockState(top.below()).is(Blocks.DRAGON_EGG)) return;
        end.setBlockAndUpdate(top, Blocks.DRAGON_EGG.defaultBlockState());
        CrownWorldData.get(server).setEgg(CrownWorldData.EggState.PLACED, end.dimension().location().toString(), top.asLong(), null);
    }

    /** A golden circlet that can be worn, never breaks, and says which season it was won in. */
    public static ItemStack trophy(int season) {
        ItemStack circlet = new ItemStack(Items.GOLDEN_HELMET);
        circlet.set(DataComponents.ITEM_NAME, Component.translatable("item.hypercrown.champion_circlet").withStyle(ChatFormatting.GOLD));
        circlet.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("tooltip.hypercrown.champion_circlet", season)
                .withStyle(ChatFormatting.YELLOW, ChatFormatting.ITALIC))));
        circlet.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
        circlet.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        circlet.set(DataComponents.RARITY, net.minecraft.world.item.Rarity.EPIC);
        return circlet;
    }

    private static void giveOwedTrophy(ServerPlayer player) {
        CrownWorldData world = CrownWorldData.get(player.getServer());
        if (!player.getUUID().equals(world.trophyOwed())) return;
        int season = player.getUUID().equals(world.winnerId()) ? world.season()
                : world.champions().stream().filter(c -> c.id().equals(player.getUUID())).mapToInt(CrownWorldData.Champion::season).max().orElse(world.season());
        ItemStack circlet = trophy(season);
        if (!player.getInventory().add(circlet)) player.drop(circlet, false);
        world.setTrophyOwed(null);
    }

    private static void refreshNames(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.refreshDisplayName();
            player.refreshTabListName();
        }
    }

    private static boolean champion(Player player) {
        if (!HypercrownConfig.SPEC.isLoaded() || !HypercrownConfig.CHAMPION_TITLES.get() || player.getServer() == null) return false;
        CrownWorldData world = CrownWorldData.get(player.getServer());
        return world.isChampion(player.getUUID()) || player.getUUID().equals(world.winnerId());
    }

    private static MutableComponent marked(Component name) {
        return Component.literal(CHAMPION_MARK).withStyle(ChatFormatting.GOLD).append(name);
    }

    @SubscribeEvent
    public static void onNameFormat(PlayerEvent.NameFormat event) {
        if (champion(event.getEntity())) event.setDisplayname(marked(event.getDisplayname()));
    }

    @SubscribeEvent
    public static void onTabListName(PlayerEvent.TabListNameFormat event) {
        if (champion(event.getEntity())) event.setDisplayName(marked(event.getDisplayName() != null ? event.getDisplayName() : event.getEntity().getName()));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        shatterHeld(player);
        giveOwedTrophy(player);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long tick = server.overworld().getGameTime();
        if (tick % AURA_TICKS != 0 || !CrownContest.active()) return;
        CrownWorldData world = CrownWorldData.get(server);
        if (world.winnerId() != null && world.ascensionEnds() > 0 && nowMillis() >= world.ascensionEnds()) {
            endSeason(server);
            return;
        }
        ServerPlayer winner = world.winnerId() == null ? null : server.getPlayerList().getPlayer(world.winnerId());
        if (winner != null && ascended(winner)) winner.serverLevel().sendParticles(ParticleTypes.END_ROD,
                winner.getX(), winner.getY() + 1, winner.getZ(), 6, 0.5, 0.9, 0.5, 0.02);
    }
}
