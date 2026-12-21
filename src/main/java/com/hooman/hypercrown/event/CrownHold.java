package com.hooman.hypercrown.event;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.CrownHelper;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownWorldData;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.Level;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import com.hooman.hypercrown.block.CrownPedestalBlock;
import com.hooman.hypercrown.block.CrownPedestalBlockEntity;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Winning the contest: the crown's owner has to hold it for a set time. Time only counts while they are online and
 * wearing it, and while enough other players are online to come for it. It starts over whenever the crown changes
 * hands or falls (see {@link CrownContest}). A bar shows who holds it, how long they have left, and roughly where they
 * are, more precisely the closer they get to winning; a second bar shows where the Dragon Egg is. The bars are shown to
 * those holding a Tracker Tablet, and to the crown's holder (their own countdown); to everyone, with
 * {@code contestBarsForEveryone}. The tablet's screen shows the same.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class CrownHold {
    private CrownHold() {}

    /** Percentages of the hold time at which the whole server is told how the holder is doing. */
    static final int[] MILESTONES = {25, 50, 75, 90};
    private static final int UPDATE_TICKS = 20;
    private static @Nullable ServerBossEvent crownBar, eggBar;
    /** What the bars say (null: nothing to show), kept for the Tracker Tablet's screen; and who holds the crown. */
    private static @Nullable Component lastCrownText, lastEggText;
    private static @Nullable java.util.UUID holderId;
    /** How often who sees the bars is checked (a tablet taken in hand shows them within this many ticks). */
    private static final int VIEWER_TICKS = 4;

    public static long target() {
        return HypercrownConfig.HOLD_MINUTES_TO_WIN.get() * 60L * 20L;
    }

    private static void announce(MinecraftServer server, Component message) {
        server.getPlayerList().broadcastSystemMessage(message.copy().withStyle(ChatFormatting.GOLD), false);
    }

    /**
     * Adds {@code ticks} to the holder's time if at least the configured number of other players are online. Announces
     * milestones as they are passed, and the win when the time is reached. Returns whether the time counted.
     */
    public static boolean advance(ServerPlayer holder, int othersOnline, long ticks) {
        return advance(holder.getServer(), holder.getUUID(), holder.getGameProfile().getName(), holder.getDisplayName(), othersOnline, ticks);
    }

    /** As above, for an owner who may be offline, their crown resting on a pedestal. */
    public static boolean advance(MinecraftServer server, java.util.UUID owner, String ownerName, Component shownName, int othersOnline, long ticks) {
        CrownWorldData world = CrownWorldData.get(server);
        if (world.winnerId() != null || othersOnline < HypercrownConfig.MIN_OTHER_PLAYERS.get()) return false;
        long target = target();
        long held = Math.min(target, world.holdTicks() + ticks);
        int milestone = milestoneFor(held, target);
        if (milestone > world.holdMilestone()) announce(server, Component.translatable("message.hypercrown.hold.milestone",
                shownName, MILESTONES[milestone - 1], duration(target - held)));
        world.setHold(held, Math.max(milestone, world.holdMilestone()));
        if (held >= target) win(server, owner, ownerName, shownName);
        return true;
    }

    /** Pedestal time, in counted ticks, for a second on the pedestal. */
    static long pedestalTicks() {
        return Math.round(UPDATE_TICKS * HypercrownConfig.PEDESTAL_HOLD_RATE.get());
    }

    /** The pedestal the world's crown rests on, if its chunk is loaded and it really holds it; a stale record is cleared. */
    public static @Nullable CrownPedestalBlockEntity pedestal(MinecraftServer server) {
        CrownWorldData world = CrownWorldData.get(server);
        CrownWorldData.Spot spot = world.crownPedestal();
        if (spot == null) return null;
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(spot.dim())));
        BlockPos pos = BlockPos.of(spot.pos());
        if (level == null || !level.isLoaded(pos)) return null;
        if (level.getBlockEntity(pos) instanceof CrownPedestalBlockEntity pedestal && pedestal.holds()
                && CrownContest.isWorldCrown(server, pedestal.crown())) return pedestal;
        world.setCrownPedestal(null);
        return null;
    }

    /** Counts a second of pedestal time, if the sky is open above it. Returns whether it counted. */
    public static boolean tickPedestal(MinecraftServer server, CrownPedestalBlockEntity pedestal, int othersOnline) {
        CrownOwner owner = pedestal.crown().get(ModRegistries.OWNER.get());
        if (owner == null || pedestalTicks() <= 0 || !CrownPedestalBlock.openSky(pedestal.getLevel(), pedestal.getBlockPos())) return false;
        return advance(server, owner.id(), owner.name(), Component.literal(owner.name()), othersOnline, pedestalTicks());
    }

    /** How many milestones a hold of this length has passed. */
    static int milestoneFor(long held, long target) {
        int passed = 0;
        while (passed < MILESTONES.length && held * 100 >= target * MILESTONES[passed]) passed++;
        return passed;
    }

    private static void win(MinecraftServer server, java.util.UUID owner, String ownerName, Component shownName) {
        CrownWorldData.get(server).setWinner(owner, ownerName);
        announce(server, Component.translatable("message.hypercrown.hold.won", shownName));
        Component title = Component.translatable("title.hypercrown.won").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        Component subtitle = Component.translatable("title.hypercrown.won.subtitle", shownName).withStyle(ChatFormatting.YELLOW);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.connection.send(new ClientboundSetTitleTextPacket(title));
            player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 1f);
        }
        CrownSeasons.onWin(server, owner, shownName);
    }

    /** "3h 05m", or "12m" under an hour; never less than a minute. */
    public static String duration(long ticks) {
        long minutes = Math.max(1, (ticks + 1199) / 1200);
        return minutes >= 60 ? String.format("%dh %02dm", minutes / 60, minutes % 60) : minutes + "m";
    }

    /** The middle of the {@code grid}-block cell this coordinate falls in, so a position can be given only roughly. */
    public static long rough(double coordinate, int grid) {
        if (grid <= 1) return (long) Math.floor(coordinate);
        return Math.floorDiv((long) Math.floor(coordinate), grid) * grid + grid / 2;
    }

    /** How roughly the holder's position is given, from the start precision down to the end precision as they hold it. */
    public static int revealGrid(double progress) {
        double start = HypercrownConfig.REVEAL_START_BLOCKS.get(), end = HypercrownConfig.REVEAL_END_BLOCKS.get();
        return (int) Math.max(1, Math.round(start + (end - start) * Math.min(1, Math.max(0, progress))));
    }

    public static Component dimension(ResourceKey<Level> dim) {
        ResourceLocation id = dim.location();
        if (dim == com.hooman.hypercrown.pocket.PocketDimension.LEVEL) return Component.translatable("contest.hypercrown.dim.pocket");
        return id.getNamespace().equals("minecraft") && List.of("overworld", "the_nether", "the_end").contains(id.getPath())
                ? Component.translatable("contest.hypercrown.dim." + id.getPath()) : Component.literal(id.toString());
    }

    /** The place the last {@link #where} gave, for the tablet's radar. */
    private static com.hooman.hypercrown.network.TrackerPayload.@Nullable Spot lastWhere, lastCrownSpot, lastEggSpot;

    static Object[] where(ResourceKey<Level> dim, Vec3 pos, int grid) {
        lastWhere = new com.hooman.hypercrown.network.TrackerPayload.Spot(Component.empty(), dim.location().toString(),
                (int) rough(pos.x, grid), (int) rough(pos.z, grid), Math.max(1, grid));
        return new Object[]{rough(pos.x, grid), rough(pos.z, grid), dimension(dim)};
    }

    private static Object[] join(Object[] head, Object[] tail) {
        Object[] out = java.util.Arrays.copyOf(head, head.length + tail.length);
        System.arraycopy(tail, 0, out, head.length, tail.length);
        return out;
    }

    // ------------------------------------------------------------------ the tick

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long time = server.overworld().getGameTime();
        if (time % VIEWER_TICKS == 0 && time % UPDATE_TICKS != 0) refreshViewers(server);
        if (time % UPDATE_TICKS != 0) return;
        DragonEggTracker.update(server);
        if (!CrownContest.active()) {
            lastCrownText = lastEggText = null;
            lastCrownSpot = lastEggSpot = null;
            holderId = null;
            hide();
            return;
        }
        List<ServerPlayer> online = server.getPlayerList().getPlayers().stream().filter(p -> !p.isSpectator()).toList();
        ServerPlayer holder = online.stream().filter(p -> !p.isCreative() && CrownHelper.isCanonicalHypercrown(p)).findFirst().orElse(null);
        int others = holder == null ? online.size() : online.size() - 1;
        CrownPedestalBlockEntity pedestal = holder == null ? pedestal(server) : null;
        if (pedestal != null) others = othersThan(online, pedestal);
        long rate = com.hooman.hypercrown.omen.Omens.holdRate(server); // the Coronation omen
        if (holder != null) advance(holder, others, UPDATE_TICKS * rate);
        else if (pedestal != null && pedestalTicks() > 0) {
            CrownOwner owner = pedestal.crown().get(ModRegistries.OWNER.get());
            if (owner != null && CrownPedestalBlock.openSky(pedestal.getLevel(), pedestal.getBlockPos()))
                advance(server, owner.id(), owner.name(), Component.literal(owner.name()), others, pedestalTicks() * rate);
        }
        CrownWorldData world = CrownWorldData.get(server);
        lastWhere = null;
        lastCrownText = crownText(server, world, holder, pedestal, others);
        lastCrownSpot = lastCrownText == null ? null : lastWhere;
        lastWhere = null;
        lastEggText = DragonEggTracker.barText(world);
        lastEggSpot = lastEggText == null ? null : lastWhere;
        holderId = holder == null ? null : holder.getUUID();
        if (HypercrownConfig.CONTEST_BARS.get()) updateBars(server);
        else hide();
    }

    /** Players online other than the owner of the crown on the pedestal. */
    private static int othersThan(List<ServerPlayer> online, CrownPedestalBlockEntity pedestal) {
        CrownOwner owner = pedestal.crown().get(ModRegistries.OWNER.get());
        return (int) online.stream().filter(p -> owner == null || !p.getUUID().equals(owner.id())).count();
    }

    /** Whether a player sees the bars: holding a Tracker Tablet, holding the crown, or everyone does. */
    public static boolean seesBars(ServerPlayer player) {
        return HypercrownConfig.CONTEST_BARS_FOR_EVERYONE.get() || player.getUUID().equals(holderId)
                || player.getMainHandItem().is(ModRegistries.TRACKER_TABLET.get()) || player.getOffhandItem().is(ModRegistries.TRACKER_TABLET.get());
    }

    /** Shows the bars to those who see them now, and takes them from those who don't. */
    private static void refreshViewers(MinecraftServer server) {
        if (crownBar == null || eggBar == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (seesBars(player)) {
                crownBar.addPlayer(player);
                eggBar.addPlayer(player);
            } else {
                crownBar.removePlayer(player);
                eggBar.removePlayer(player);
            }
        }
    }

    /** What the Tracker Tablet shows: the crown's line and the egg's (either null if there is nothing to say). */
    public static @Nullable Component trackerCrown() { return lastCrownText; }
    public static @Nullable Component trackerEgg() { return lastEggText; }
    /** Where the crown and the egg are, as roughly as their lines give it (null: nowhere to show). */
    public static com.hooman.hypercrown.network.TrackerPayload.@Nullable Spot trackerCrownSpot() { return lastCrownSpot; }
    public static com.hooman.hypercrown.network.TrackerPayload.@Nullable Spot trackerEggSpot() { return lastEggSpot; }

    private static void updateBars(MinecraftServer server) {
        CrownWorldData world = CrownWorldData.get(server);
        ServerBossEvent crown = crownBar == null ? crownBar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10) : crownBar;
        ServerBossEvent egg = eggBar == null ? eggBar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS) : eggBar;
        refreshViewers(server);
        Component crownText = lastCrownText;
        crown.setVisible(crownText != null);
        if (crownText != null) {
            crown.setName(crownText);
            crown.setProgress(world.winnerId() != null ? 1f : (float) Math.min(1, (double) world.holdTicks() / target()));
        }
        Component eggText = lastEggText;
        egg.setVisible(eggText != null);
        if (eggText != null) {
            egg.setName(eggText);
            egg.setProgress(1f);
        }
    }

    private static @Nullable Component crownText(MinecraftServer server, CrownWorldData world, @Nullable ServerPlayer holder,
                                                 @Nullable CrownPedestalBlockEntity pedestal, int others) {
        if (world.winnerId() != null) {
            long left = world.ascensionEnds() - CrownSeasons.nowMillis();
            return left > 0 ? Component.translatable("bar.hypercrown.crown.ascended", world.winnerName(), duration(left / 50))
                    : Component.translatable("bar.hypercrown.crown.won", world.winnerName());
        }
        if (holder != null) {
            double progress = (double) world.holdTicks() / target();
            Object[] place = where(holder.level().dimension(), holder.position(),
                    com.hooman.hypercrown.omen.Omens.preciseCrown(server) ? HypercrownConfig.REVEAL_END_BLOCKS.get() : revealGrid(progress));
            int missing = HypercrownConfig.MIN_OTHER_PLAYERS.get() - others;
            return missing > 0
                    ? Component.translatable("bar.hypercrown.crown.paused", join(new Object[]{holder.getDisplayName(), missing}, place))
                    : Component.translatable("bar.hypercrown.crown.held", join(new Object[]{holder.getDisplayName(), duration(target() - world.holdTicks())}, place));
        }
        if (pedestal != null) {
            CrownOwner owner = pedestal.crown().get(ModRegistries.OWNER.get());
            Object[] place = where(pedestal.getLevel().dimension(), Vec3.atCenterOf(pedestal.getBlockPos()), HypercrownConfig.REVEAL_END_BLOCKS.get());
            String name = owner == null ? "?" : owner.name();
            if (!CrownPedestalBlock.openSky(pedestal.getLevel(), pedestal.getBlockPos()) || pedestalTicks() <= 0)
                return Component.translatable("bar.hypercrown.crown.pedestal_stopped", join(new Object[]{name}, place));
            int missing = HypercrownConfig.MIN_OTHER_PLAYERS.get() - others;
            if (missing > 0) return Component.translatable("bar.hypercrown.crown.pedestal_paused", join(new Object[]{name, missing}, place));
            // Shown in real time: at half speed, an hour of counted time takes two.
            long left = Math.round((target() - world.holdTicks()) / HypercrownConfig.PEDESTAL_HOLD_RATE.get());
            return Component.translatable("bar.hypercrown.crown.pedestal", join(new Object[]{name, duration(left)}, place));
        }
        CrownContest.Dropped dropped = CrownContest.dropped(server);
        if (dropped == null) return null;
        Object[] place = where(dropped.dimension(), dropped.position(), HypercrownConfig.REVEAL_END_BLOCKS.get());
        long left = dropped.hangUntil() - server.overworld().getGameTime();
        return left > 0
                ? Component.translatable("bar.hypercrown.crown.hanging", join(new Object[]{dropped.owner(), (left + 19) / 20}, place))
                : Component.translatable("bar.hypercrown.crown.ground", place);
    }

    private static void hide() {
        if (crownBar != null) crownBar.setVisible(false);
        if (eggBar != null) eggBar.setVisible(false);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (crownBar != null) crownBar.removePlayer(player);
        if (eggBar != null) eggBar.removePlayer(player);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        crownBar = null;
        eggBar = null;
    }

    // ------------------------------------------------------------------ admin

    /** /hypercrown contest status | sethold &lt;minutes&gt; | newseason */
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hypercrown").requires(s -> s.hasPermission(2))
                .then(Commands.literal("contest")
                        .then(Commands.literal("status").executes(ctx -> {
                            CrownWorldData world = CrownWorldData.get(ctx.getSource().getServer());
                            String owner = world.currentOwner() == null ? "nobody"
                                    : java.util.Optional.ofNullable(ctx.getSource().getServer().getProfileCache())
                                    .flatMap(cache -> cache.get(world.currentOwner())).map(p -> p.getName()).orElse(world.currentOwner().toString());
                            String text = "Season " + world.season() + ". " + (world.winnerId() != null ? "Won by " + world.winnerName() + "."
                                    : "Owner: " + owner + ". Held " + duration(world.holdTicks()) + " of " + duration(target()) + ".")
                                    + " Champions: " + (world.champions().isEmpty() ? "none" : world.champions().stream()
                                    .map(c -> c.name() + " (" + c.season() + ")").collect(java.util.stream.Collectors.joining(", "))) + ".";
                            ctx.getSource().sendSuccess(() -> Component.literal(text + " Dragon Egg: " + world.eggState().name().toLowerCase()
                                    + (world.eggState() == CrownWorldData.EggState.UNKNOWN ? "" : " at " + BlockPos.of(world.eggPos()).toShortString() + " in " + world.eggDim())), false);
                            return (int) (world.holdTicks() / 1200);
                        }))
                        .then(Commands.literal("sethold").then(Commands.argument("minutes", IntegerArgumentType.integer(0)).executes(ctx -> {
                            CrownWorldData world = CrownWorldData.get(ctx.getSource().getServer());
                            long ticks = Math.min(target(), IntegerArgumentType.getInteger(ctx, "minutes") * 1200L);
                            world.setHold(ticks, milestoneFor(ticks, target()));
                            ctx.getSource().sendSuccess(() -> Component.literal("Hold time set to " + duration(ticks) + "."), true);
                            return 1;
                        })))
                        .then(Commands.literal("newseason").executes(ctx -> {
                            CrownSeasons.endSeason(ctx.getSource().getServer());
                            ctx.getSource().sendSuccess(() -> Component.literal("The season was ended: the crown has shattered."), true);
                            return 1;
                        }))));
    }
}
