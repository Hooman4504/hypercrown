package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.bot.SparringBots;
import com.hooman.wintersmp.WinterConfig;
import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterRegistries;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.combat.Combat;
import com.hooman.wintersmp.events.BigEvents;
import com.hooman.wintersmp.events.Prizes;
import com.hooman.wintersmp.team.Team;
import com.hooman.wintersmp.team.TeamId;
import com.hooman.wintersmp.team.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.hooman.wintersmp.honored.DivineData.Phase;
import static com.hooman.wintersmp.honored.Honored.broadcast;
import static com.hooman.wintersmp.honored.Honored.msg;

/**
 * How the hunt ends. Killed by a player, the Honored One loses the blessing and its gear, the killer and their teammates
 * nearby share the bounty, and the fallen picks a team. Having outlasted it, they keep one piece of the gear and a title
 * for good, and pick a team too. Also the Honored One's gold name while the hunt is on.
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class Aftermath {
    private Aftermath() {}

    private static final String GOLD_NAME = "wintersmp_honored";

    // ------------------------------------------------------------------ killed

    /**
     * Whose kill it is: whoever struck the blow, else whoever last hurt them, else (a fall, lava, the void, a freeze that
     * names no one) the last player they were in combat with. Null if no player had a hand in it.
     */
    static @Nullable UUID killer(ServerPlayer fallen, DamageSource source) {
        ServerPlayer by = Combat.attacker(source);
        if (counts(by, fallen)) return by.getUUID();
        if (fallen.getKillCredit() instanceof ServerPlayer credit && counts(credit, fallen)) return credit.getUUID();
        UUID last = Combat.lastOpponent(fallen);
        if (last == null || last.equals(fallen.getUUID())) return null;
        for (var level : fallen.server.getAllLevels()) if (SparringBots.isBot(level.getEntity(last))) return null;
        ServerPlayer online = fallen.server.getPlayerList().getPlayer(last);
        return online == null || counts(online, fallen) ? last : null;
    }

    private static boolean counts(@Nullable ServerPlayer by, ServerPlayer fallen) {
        return by != null && by != fallen && !by.isCreative() && !by.isSpectator() && !(by instanceof FakePlayer) && !SparringBots.isBot(by);
    }

    /** The Honored One has been killed by a player: the hunt is over. */
    static boolean fall(ServerPlayer fallen, UUID killer, DivineData d) {
        MinecraftServer server = fallen.server;
        if (d.phase != Phase.HUNT || !d.host(fallen.getUUID()) || killer.equals(fallen.getUUID())) return false;
        Team team = WinterData.get(server).teamOf(killer);
        Map<UUID, String> names = new HashMap<>();
        List<UUID> winners = new ArrayList<>();
        winners.add(killer);
        ServerPlayer online = server.getPlayerList().getPlayer(killer);
        names.put(killer, online != null ? online.getGameProfile().getName() : name(server, killer, team));
        int radius = WinterConfig.BOUNTY_RADIUS.get();
        if (team != null) for (UUID mate : team.members.keySet()) {
            ServerPlayer near = server.getPlayerList().getPlayer(mate);
            if (near == null || mate.equals(killer) || near.isSpectator() || near.level() != fallen.level()
                    || near.distanceToSqr(fallen) > (double) radius * radius) continue;
            winners.add(mate);
            names.put(mate, near.getGameProfile().getName());
        }
        close(server, d, Phase.FALLEN);
        broadcast(server, "fallen", fallen.getGameProfile().getName(), names.get(killer));
        Prizes.handOut(server, winners, names, bounty());
        return true;
    }

    private static String name(MinecraftServer server, UUID id, @Nullable Team team) {
        if (team != null && team.members.containsKey(id)) return team.members.get(id);
        var cache = server.getProfileCache();
        return cache == null ? "?" : cache.get(id).map(com.mojang.authlib.GameProfile::getName).orElse("?");
    }

    static List<ItemStack> bounty() {
        List<ItemStack> out = new ArrayList<>();
        for (BigEvents.Need need : BigEvents.items(WinterConfig.BOUNTY.get())) {
            for (int left = need.count(); left > 0; ) {
                int n = Math.min(left, need.item().getDefaultMaxStackSize());
                out.add(new ItemStack(need.item(), n));
                left -= n;
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ survived

    static void survive(MinecraftServer server, DivineData d) {
        if (d.phase != Phase.HUNT) return;
        UUID who = d.chosen;
        String name = d.chosenName;
        close(server, d, Phase.SURVIVED);
        d.titled.add(who);
        if (!d.keepsakes.contains(who)) d.keepsakes.add(who);
        d.setDirty();
        broadcast(server, "survived", name);
        ServerPlayer player = server.getPlayerList().getPlayer(who);
        if (player != null) {
            player.refreshDisplayName();
            player.refreshTabListName();
            remind(player, d);
        }
    }

    /** An operator ends the hunt with no winner: no bounty or title, the trials are free again, and a gem given up comes back. */
    static boolean callOff(MinecraftServer server, DivineData d) {
        if (d.phase != Phase.HUNT) return false;
        d.quests.forEach((id, q) -> Trials.refund(server, d, id, q));
        ServerPlayer player = server.getPlayerList().getPlayer(d.chosen);
        if (player != null && d.quests.containsKey(d.chosen)) TrialBook.strip(player, d.quests.get(d.chosen));
        close(server, d, Phase.OPEN);
        d.chosen = null;
        broadcast(server, "called_off");
        if (player != null) remind(player, d);
        return true;
    }

    /** What every ending does: the blessing, its gem and all its gear go, and a team is owed. */
    private static void close(MinecraftServer server, DivineData d, Phase to) {
        UUID who = d.chosen;
        ServerPlayer player = server.getPlayerList().getPlayer(who);
        Honored.closeVault(player);
        d.phase = to;
        d.vault = null;
        d.leftovers.remove(who);
        d.pendingKey = false;
        d.clearMoves();
        d.quests.clear();
        if (!d.teamless.contains(who)) d.teamless.add(who);
        d.setDirty();
        goldName(server, d);
        Honored.sync(d, Manifestation.CLEAR);
        if (player != null) Honored.reconcile(player, d);
    }

    // ------------------------------------------------------------------ what is owed to them: a team, and a keepsake

    /** Tells a player what they still have to choose. */
    static void remind(ServerPlayer player, DivineData d) {
        if (d.teamless.contains(player.getUUID())) {
            if (Teams.of(player) != null) {
                d.teamless.remove(player.getUUID());
                d.setDirty();
            } else {
                MutableComponent line = msg("choose_team").copy();
                for (TeamId id : TeamId.values()) line.append(" ").append(button(WinterData.get(player.server).team(id).label(), "/honored join " + id.id()));
                player.sendSystemMessage(line);
            }
        }
        if (d.keepsakes.contains(player.getUUID()))
            player.sendSystemMessage(msg("choose_keepsake").copy().append(" ").append(button(msg("choose"), "/honored keep")));
    }

    private static Component button(Component label, String command) {
        return Component.literal("[").append(label).append("]")
                .withStyle(style -> style.withBold(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
    }

    /** The once-only choice of team. Returns what's wrong, or null. */
    static @Nullable String join(ServerPlayer player, @Nullable TeamId team, DivineData d) {
        if (team == null || !d.teamless.contains(player.getUUID())) return "no_choice";
        d.teamless.remove(player.getUUID());
        d.setDirty();
        if (Teams.of(player) != null) return "no_choice"; // an operator has placed them since
        Teams.assign(player.server, player.getUUID(), player.getGameProfile().getName(), team);
        player.server.getPlayerList().broadcastSystemMessage(Component.translatable("divine.wintersmp.joined",
                player.getGameProfile().getName(), WinterData.get(player.server).team(team).label()).withStyle(ChatFormatting.GOLD), false);
        return null;
    }

    static @Nullable String openKeepsake(ServerPlayer player, DivineData d) {
        if (!d.keepsakes.contains(player.getUUID())) return "no_choice";
        SimpleContainer shelf = new SimpleContainer(9);
        List<ItemStack> gear = DivineKit.gear(player);
        for (int i = 0; i < gear.size(); i++) shelf.setItem(i, gear.get(i));
        player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new Keepsake(id, inventory, shelf), msg("keepsake")));
        return null;
    }

    /** Gives them the piece they picked, once. */
    static boolean keep(ServerPlayer player, ItemStack piece, DivineData d) {
        if (piece.isEmpty() || !d.keepsakes.contains(player.getUUID())) return false;
        int slot = player.getInventory().getFreeSlot();
        if (slot < 0) {
            player.displayClientMessage(msg("keepsake_space"), true);
            return false;
        }
        d.keepsakes.remove(player.getUUID());
        d.setDirty();
        player.getInventory().setItem(slot, piece.copy());
        player.sendSystemMessage(msg("kept", piece.getHoverName()),true);
        return true;
    }

    /** A shelf of the gear: a click takes that piece, and nothing can be put in or carried off. */
    private static final class Keepsake extends ChestMenu {
        Keepsake(int id, Inventory inventory, SimpleContainer shelf) {
            super(MenuType.GENERIC_9x1, id, inventory, shelf, 1);
        }

        @Override public void clicked(int slot, int button, ClickType type, Player player) {
            if (player instanceof ServerPlayer p && type == ClickType.PICKUP && slot >= 0 && slot < 9
                    && keep(p, getContainer().getItem(slot), DivineData.get(p.server))) p.closeContainer();
            else sendAllDataToRemote();
        }

        @Override public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) remind(player, DivineData.get(player.server));
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) remind(player, DivineData.get(player.server));
    }

    // ------------------------------------------------------------------ names

    /** The Honored One is on no team, so their name is coloured by a scoreboard team of their own. */
    static void goldName(MinecraftServer server, DivineData d) {
        var board = server.getScoreboard();
        PlayerTeam gold = board.getPlayerTeam(GOLD_NAME);
        String name = d.phase == Phase.HUNT ? d.chosenName : "";
        if (gold == null) {
            if (name.isEmpty()) return;
            gold = board.addPlayerTeam(GOLD_NAME);
            gold.setColor(ChatFormatting.GOLD);
        }
        for (String member : List.copyOf(gold.getPlayers())) if (!member.equals(name)) board.removePlayerFromTeam(member, gold);
        if (!name.isEmpty() && board.getPlayersTeam(name) != gold) board.addPlayerToTeam(name, gold);
    }

    private static boolean titled(Player player) {
        return player instanceof ServerPlayer p && p.server != null && DivineData.get(p.server).titled.contains(p.getUUID());
    }

    private static MutableComponent withTitle(Component name) {
        return Component.empty().append(name).append(Component.translatable("divine.wintersmp.title_mark").withStyle(ChatFormatting.GOLD));
    }

    @SubscribeEvent
    public static void onName(PlayerEvent.NameFormat event) {
        if (titled(event.getEntity())) event.setDisplayname(withTitle(event.getDisplayname()));
    }

    @SubscribeEvent
    public static void onTabName(PlayerEvent.TabListNameFormat event) {
        if (titled(event.getEntity())) event.setDisplayName(withTitle(event.getDisplayName() != null ? event.getDisplayName()
                : PlayerTeam.formatNameForTeam(event.getEntity().getTeam(), event.getEntity().getName())));
    }

    /** Whether they have a Honored One's gear on them that isn't theirs to hold (any more). */
    static boolean holdsGear(ServerPlayer player) {
        if (DivineRules.gear(player.containerMenu.getCarried())) return true;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) if (DivineRules.gear(player.getInventory().getItem(i))) return true;
        return player.getInventory().countItem(WinterRegistries.RELIQUARY.get()) > 0;
    }
}
