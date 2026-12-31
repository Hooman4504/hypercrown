package com.hooman.wintersmp.events;

import com.hooman.wintersmp.WinterConfig;
import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.mace.MaceKind;
import com.hooman.wintersmp.mace.Maces;
import com.hooman.wintersmp.season.Season;
import com.hooman.wintersmp.team.Team;
import com.hooman.wintersmp.team.TeamId;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The big events operators schedule, one at a time, each kind once a season: king of the hill, the resource race and
 * the lost vault. Everyone is told when one is scheduled, an hour and ten minutes before, and when it begins, which is
 * only once half of each team is online. Prizes go to whoever took part on the winning team ({@link Prizes}).
 * <ul>
 * <li><b>King of the hill</b>: a ring at a spot the operator stood on. A team scores each second it has players in the
 * ring and the other has none; the first to {@code kothHoldSeconds} wins, or, after {@code kothLimitMinutes}, the one
 * that held it longer. Shown on a bar to everyone and in particles round the ring.
 * <li><b>The resource race</b>: the first team whose stash holds everything on the list at once wins (within
 * {@code raceLimitHours}).
 * <li><b>The lost vault</b>: a buried room with a chest, 1000 to 3000 blocks from spawn, shown on the tablet to the
 * nearest 128 blocks. Whoever opens the chest first takes what is in it.
 * </ul>
 */
@EventBusSubscriber(modid = WinterSmp.MODID)
public final class BigEvents {
    private BigEvents() {}

    private static @Nullable ServerBossEvent bar;

    // ------------------------------------------------------------------ scheduling

    /** Schedules an event (null if it was, or why not). King of the hill's ring is at {@code at}, in {@code dim}. */
    public static @Nullable Component schedule(MinecraftServer server, EventKind kind, long startsAt, ResourceKey<Level> dim, BlockPos at) {
        EventData data = EventData.get(server);
        if (data.event != null) return Component.translatable("message.wintersmp.event_busy", Component.translatable(data.event.kind.key()));
        if (data.done.contains(kind)) return Component.translatable("message.wintersmp.event_done", Component.translatable(kind.key()));
        EventData.Event event = new EventData.Event(kind);
        event.startsAt = startsAt;
        event.dim = dim.location().toString();
        event.x = at.getX();
        event.y = at.getY();
        event.z = at.getZ();
        data.event = event;
        data.setDirty();
        long now = System.currentTimeMillis();
        Prizes.announce(server, Component.translatable("message.wintersmp.event_scheduled." + kind.id, Season.left(startsAt - now), where(event),
                WinterConfig.VAULT_MIN_DISTANCE.get(), WinterConfig.VAULT_MAX_DISTANCE.get()).withStyle(ChatFormatting.AQUA));
        return null;
    }

    public static void cancel(MinecraftServer server) {
        EventData data = EventData.get(server);
        if (data.event == null) return;
        Prizes.announce(server, Component.translatable("message.wintersmp.event_cancelled", Component.translatable(data.event.kind.key())).withStyle(ChatFormatting.GRAY));
        data.event = null;
        data.setDirty();
        dropBar();
    }

    private static Component where(EventData.Event event) {
        return Component.literal(event.x + ", " + event.z);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post tick) {
        MinecraftServer server = tick.getServer();
        if (server.getTickCount() % 20 != 0) return;
        EventData data = EventData.get(server);
        EventData.Event event = data.event;
        if (event == null) {
            dropBar();
            return;
        }
        long now = System.currentTimeMillis();
        switch (event.state) {
            case SCHEDULED -> {
                long left = event.startsAt - now;
                if (left <= 60 * 60_000L && left > 10 * 60_000L && (event.reminded & 1) == 0) remind(server, event, 1, left);
                if (left <= 10 * 60_000L && left > 0 && (event.reminded & 2) == 0) remind(server, event, 2, left);
                if (left <= 0) tryStart(server, event, now, true);
            }
            case WAITING -> { if (server.getTickCount() % 200 == 0) tryStart(server, event, now, false); }
            case RUNNING -> running(server, event, now);
        }
    }

    private static void remind(MinecraftServer server, EventData.Event event, int bit, long left) {
        event.reminded |= bit;
        EventData.get(server).setDirty();
        Prizes.announce(server, Component.translatable("message.wintersmp.event_soon", Component.translatable(event.kind.key()), Season.left(left))
                .withStyle(ChatFormatting.AQUA));
    }

    /** Starts it if half of each team is online; otherwise waits (saying so once). */
    public static void tryStart(MinecraftServer server, EventData.Event event, long now, boolean first) {
        if (!Prizes.halfOnline(server)) {
            if (event.state != EventData.State.WAITING) {
                event.state = EventData.State.WAITING;
                EventData.get(server).setDirty();
                Prizes.announce(server, Component.translatable("message.wintersmp.event_waiting", Component.translatable(event.kind.key())).withStyle(ChatFormatting.GRAY));
            }
            return;
        }
        start(server, event, now);
    }

    /** Starts it now. */
    public static void start(MinecraftServer server, EventData.Event event, long now) {
        event.state = EventData.State.RUNNING;
        event.startedAt = now;
        EventData.get(server).setDirty();
        switch (event.kind) {
            case KOTH -> Prizes.announce(server, Component.translatable("message.wintersmp.koth_begun", where(event),
                    Season.left(WinterConfig.KOTH_HOLD_SECONDS.get() * 1000L)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            case RACE -> {
                Prizes.announce(server, Component.translatable("message.wintersmp.race_begun").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                for (Need need : raceList()) server.getPlayerList().broadcastSystemMessage(Component.literal(" • ").append(need.label()).withStyle(ChatFormatting.YELLOW), false);
            }
            case VAULT -> {
                ServerLevel level = server.overworld();
                BlockPos at = vaultSpot(level, RandomSource.create());
                buildVault(level, at, prizes(server, EventKind.VAULT), level.getRandom().nextLong());
                event.dim = Level.OVERWORLD.location().toString();
                event.x = at.getX();
                event.y = at.getY();
                event.z = at.getZ();
                int grid = WinterConfig.VAULT_GRID.get();
                Prizes.announce(server, Component.translatable("message.wintersmp.vault_begun", Mth.floor(event.x / (double) grid) * grid + grid / 2,
                        Mth.floor(event.z / (double) grid) * grid + grid / 2, grid).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            }
        }
    }

    private static void running(MinecraftServer server, EventData.Event event, long now) {
        switch (event.kind) {
            case KOTH -> {
                ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(event.dim));
                ServerLevel level = server.getLevel(dim);
                if (level == null) {
                    cancel(server);
                    return;
                }
                kothSecond(server, level, level.players(), now);
            }
            case RACE -> { if (server.getTickCount() % 100 == 0) raceCheck(server, event, now); }
            case VAULT -> {
                ServerLevel level = server.overworld();
                BlockPos at = new BlockPos(event.x, event.y, event.z);
                if (server.getTickCount() % 100 == 0 && level.isLoaded(at) && !level.getBlockState(at).is(Blocks.CHEST)) {
                    Prizes.announce(server, Component.translatable("message.wintersmp.vault_lost").withStyle(ChatFormatting.GRAY));
                    finish(server, event);
                }
            }
        }
    }

    /** Ends the event: it's been held this season. */
    private static void finish(MinecraftServer server, EventData.Event event) {
        EventData data = EventData.get(server);
        data.done.add(event.kind);
        if (data.event == event) data.event = null;
        data.setDirty();
        dropBar();
    }

    /**
     * The prizes set for a kind; if none are, its named mace while the world hasn't had one: king of the hill the Wind
     * Burst mace (early in the season), the race the Density mace and the vault the Breach mace (later on).
     */
    public static List<ItemStack> prizes(MinecraftServer server, EventKind kind) {
        List<ItemStack> set = EventData.get(server).prizes.getOrDefault(kind, List.of());
        MaceKind mace = defaultMace(kind);
        if (set.isEmpty() && !Maces.made(server, mace)) return List.of(Maces.stack(mace, server.registryAccess()));
        return set;
    }

    public static MaceKind defaultMace(EventKind kind) {
        return switch (kind) {
            case KOTH -> MaceKind.WIND_BURST;
            case RACE -> MaceKind.DENSITY;
            case VAULT -> MaceKind.BREACH;
        };
    }

    /** The winning team's players who took part, the one who did most first. */
    private static List<UUID> winners(MinecraftServer server, EventData.Event event, Team team) {
        List<UUID> winners = new ArrayList<>();
        for (var e : event.part.entrySet()) if (e.getValue() > 0 && team.has(e.getKey())) winners.add(e.getKey());
        winners.sort(Comparator.comparingInt((UUID id) -> event.part.get(id)).reversed());
        return winners;
    }

    private static void won(MinecraftServer server, EventData.Event event, Team team) {
        Prizes.announce(server, Component.translatable("message.wintersmp.event_won", team.label(), Component.translatable(event.kind.key()))
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        java.util.Map<UUID, String> names = new java.util.HashMap<>(event.names);
        names.putAll(team.members);
        Prizes.handOut(server, winners(server, event, team), names, prizes(server, event.kind));
        finish(server, event);
    }

    // ------------------------------------------------------------------ king of the hill

    /** Whether a player stands in the ring. */
    public static boolean inRing(EventData.Event event, ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isCreative()) return false;
        double dx = player.getX() - (event.x + 0.5), dz = player.getZ() - (event.z + 0.5);
        int r = WinterConfig.KOTH_RADIUS.get();
        return dx * dx + dz * dz <= r * r && Math.abs(player.getY() - event.y) <= 8;
    }

    /** One second of king of the hill: who holds the ring, the bar, the ring's particles, and whether it's won. */
    public static void kothSecond(MinecraftServer server, ServerLevel level, List<? extends ServerPlayer> players, long now) {
        EventData data = EventData.get(server);
        EventData.Event event = data.event;
        if (event == null || event.kind != EventKind.KOTH || event.state != EventData.State.RUNNING) return;
        WinterData teams = WinterData.get(server);
        java.util.Set<TeamId> present = java.util.EnumSet.noneOf(TeamId.class);
        List<ServerPlayer> inside = new ArrayList<>();
        for (ServerPlayer player : players) {
            if (!inRing(event, player)) continue;
            Team team = teams.teamOf(player.getUUID());
            if (team == null) continue;
            present.add(team.id);
            inside.add(player);
        }
        TeamId holding = present.size() == 1 ? present.iterator().next() : null;
        if (holding != null) {
            event.scores.merge(holding, 1, Integer::sum);
            for (ServerPlayer player : inside) {
                event.part.merge(player.getUUID(), 1, Integer::sum);
                event.names.put(player.getUUID(), player.getGameProfile().getName());
            }
            data.setDirty();
        }
        ring(level, event, holding == null ? null : teams.team(holding), present.size() > 1);
        updateBar(server, event, holding);
        int need = WinterConfig.KOTH_HOLD_SECONDS.get();
        if (holding != null && event.score(holding) >= need) {
            won(server, event, teams.team(holding));
            return;
        }
        if (now - event.startedAt >= WinterConfig.KOTH_LIMIT_MINUTES.get() * 60_000L) {
            TeamId best = null;
            int top = 0;
            boolean tie = false;
            for (TeamId id : TeamId.values()) {
                int score = event.score(id);
                if (score > top) { top = score; best = id; tie = false; }
                else if (score == top && score > 0) tie = true;
            }
            if (best != null && !tie) won(server, event, teams.team(best));
            else {
                Prizes.announce(server, Component.translatable("message.wintersmp.koth_draw").withStyle(ChatFormatting.GRAY));
                finish(server, event);
            }
        }
    }

    private static void ring(ServerLevel level, EventData.Event event, @Nullable Team holder, boolean contested) {
        int r = WinterConfig.KOTH_RADIUS.get();
        int color = holder != null && holder.color.getColor() != null ? holder.color.getColor() : contested ? 0xFFFFFF : 0xAAAAAA;
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f), 1.6f);
        int points = r * 8;
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            double x = event.x + 0.5 + Math.cos(a) * r, z = event.z + 0.5 + Math.sin(a) * r;
            level.sendParticles(dust, x, event.y + 0.3, z, 1, 0, 0.2, 0, 0);
        }
        level.sendParticles(ParticleTypes.END_ROD, event.x + 0.5, event.y + 1, event.z + 0.5, 4, 0.2, 2, 0.2, 0.01);
    }

    private static void updateBar(MinecraftServer server, EventData.Event event, @Nullable TeamId holding) {
        if (bar == null) bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);
        WinterData teams = WinterData.get(server);
        int need = WinterConfig.KOTH_HOLD_SECONDS.get();
        MutableComponent text = Component.translatable(event.kind.key()).append(": ");
        int best = 0;
        boolean first = true;
        for (TeamId id : TeamId.values()) {
            Team team = teams.team(id);
            if (!first) text.append(Component.literal(" · ").withStyle(ChatFormatting.GRAY));
            first = false;
            text.append(team.label()).append(" " + com.hooman.wintersmp.combat.Combat.clock(event.score(id) * 20));
            best = Math.max(best, event.score(id));
        }
        text.append(Component.literal(" / " + com.hooman.wintersmp.combat.Combat.clock(need * 20)).withStyle(ChatFormatting.GRAY));
        bar.setName(text);
        bar.setProgress(Mth.clamp(best / (float) need, 0, 1));
        bar.setColor(holding == null ? BossEvent.BossBarColor.WHITE : colorOf(teams.team(holding).color));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) bar.addPlayer(player);
    }

    private static BossEvent.BossBarColor colorOf(ChatFormatting color) {
        return switch (color) {
            case RED, DARK_RED -> BossEvent.BossBarColor.RED;
            case BLUE, DARK_BLUE, AQUA, DARK_AQUA -> BossEvent.BossBarColor.BLUE;
            case GREEN, DARK_GREEN -> BossEvent.BossBarColor.GREEN;
            case YELLOW, GOLD -> BossEvent.BossBarColor.YELLOW;
            case LIGHT_PURPLE -> BossEvent.BossBarColor.PINK;
            case DARK_PURPLE -> BossEvent.BossBarColor.PURPLE;
            default -> BossEvent.BossBarColor.WHITE;
        };
    }

    private static void dropBar() {
        if (bar == null) return;
        bar.removeAllPlayers();
        bar = null;
    }

    // ------------------------------------------------------------------ the resource race

    /** One thing on the race's list. */
    public record Need(Item item, int count) {
        public Component label() {
            return Component.literal(count + " × ").append(new ItemStack(item).getHoverName());
        }
    }

    public static List<Need> raceList() {
        return items(WinterConfig.RACE_ITEMS.get());
    }

    /** A setting's list of "item count" lines; ones that name no item are left out. */
    public static List<Need> items(List<? extends String> lines) {
        List<Need> list = new ArrayList<>();
        for (String line : lines) {
            String[] parts = line.trim().split("\\s+");
            ResourceLocation id = ResourceLocation.tryParse(parts[0]);
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) continue;
            int count = 1;
            if (parts.length > 1) try { count = Math.max(1, Integer.parseInt(parts[1])); } catch (NumberFormatException ignored) {}
            list.add(new Need(BuiltInRegistries.ITEM.get(id), count));
        }
        return list;
    }

    /** How many of the list's lines this team's stash has enough of. */
    public static int raceProgress(Team team) {
        int have = 0;
        for (Need need : raceList()) if (team.stash.countItem(need.item()) >= need.count()) have++;
        return have;
    }

    /** Every five seconds: who is online (taking part), and whether a team's stash holds the whole list. */
    public static void raceCheck(MinecraftServer server, EventData.Event event, long now) {
        WinterData teams = WinterData.get(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (teams.teamOf(player.getUUID()) == null) continue;
            event.part.merge(player.getUUID(), 5, Integer::sum);
            event.names.put(player.getUUID(), player.getGameProfile().getName());
        }
        EventData.get(server).setDirty();
        int need = raceList().size();
        for (Team team : teams.teams.values()) {
            if (team.members.isEmpty() || need == 0 || raceProgress(team) < need) continue;
            won(server, event, team);
            return;
        }
        if (now - event.startedAt >= WinterConfig.RACE_LIMIT_HOURS.get() * 3_600_000L) {
            Prizes.announce(server, Component.translatable("message.wintersmp.race_over").withStyle(ChatFormatting.GRAY));
            finish(server, event);
        }
    }

    // ------------------------------------------------------------------ the lost vault

    /** A spot 1000 to 3000 blocks from spawn, a dozen blocks under the surface. */
    public static BlockPos vaultSpot(ServerLevel level, RandomSource random) {
        BlockPos spawn = level.getSharedSpawnPos();
        int min = WinterConfig.VAULT_MIN_DISTANCE.get(), max = Math.max(min, WinterConfig.VAULT_MAX_DISTANCE.get());
        double angle = random.nextDouble() * Math.PI * 2, distance = min + random.nextDouble() * (max - min);
        int x = spawn.getX() + (int) Math.round(Math.cos(angle) * distance), z = spawn.getZ() + (int) Math.round(Math.sin(angle) * distance);
        level.getChunk(x >> 4, z >> 4);
        int surface = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
        return new BlockPos(x, Math.max(level.getMinBuildHeight() + 6, surface - 12), z);
    }

    /** A small room of deepslate bricks round a chest with the prizes and some buried treasure. */
    public static void buildVault(ServerLevel level, BlockPos chest, List<ItemStack> prizes, long seed) {
        for (BlockPos pos : BlockPos.betweenClosed(chest.offset(-3, -1, -3), chest.offset(3, 3, 3))) {
            int dx = Math.abs(pos.getX() - chest.getX()), dz = Math.abs(pos.getZ() - chest.getZ()), dy = pos.getY() - chest.getY();
            boolean shell = dx == 3 || dz == 3 || dy == -1 || dy == 3;
            level.setBlock(pos, shell ? ((pos.getX() + pos.getY() * 3 + pos.getZ()) % 5 == 0 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_BRICKS).defaultBlockState()
                    : Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(chest.offset(2, 0, 2), Blocks.LANTERN.defaultBlockState(), 2);
        level.setBlock(chest.offset(-2, 0, -2), Blocks.LANTERN.defaultBlockState(), 2);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 2);
        if (level.getBlockEntity(chest) instanceof ChestBlockEntity box) {
            // Named first: setting its components empties it.
            box.applyComponents(DataComponentMap.builder().set(DataComponents.CUSTOM_NAME, Component.translatable("block.wintersmp.lost_vault")).build(),
                    DataComponentPatch.EMPTY);
            for (int i = 0; i < prizes.size() && i < box.getContainerSize(); i++) {
                ItemStack prize = prizes.get(i).copy();
                if (prize.getItem() instanceof com.hooman.wintersmp.mace.NamedMaceItem mace) {
                    prize = Maces.make(level.getServer(), mace.kind());
                    if (prize.isEmpty()) continue;
                }
                box.setItem(i * 3 % box.getContainerSize(), prize);
            }
            box.setLootTable(BuiltInLootTables.BURIED_TREASURE, seed);
            box.setChanged();
        }
    }

    /** Whoever opens (or breaks) the vault's chest first has found it. */
    public static void vaultOpened(ServerPlayer player, BlockPos pos) {
        MinecraftServer server = player.server;
        EventData.Event event = EventData.get(server).event;
        if (event == null || event.kind != EventKind.VAULT || event.state != EventData.State.RUNNING) return;
        if (player.level() != server.overworld() || !pos.equals(new BlockPos(event.x, event.y, event.z))) return;
        Team team = WinterData.get(server).teamOf(player.getUUID());
        Prizes.announce(server, Component.translatable("message.wintersmp.vault_found", player.getDisplayName(), Prizes.teamName(team))
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        finish(server, event);
    }

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.isCanceled()) vaultOpened(player, event.getPos());
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player) vaultOpened(player, event.getPos());
    }

    /** For the tablet: the vault's spot, rounded. */
    public static int vaultGrid() {
        return WinterConfig.VAULT_GRID.get();
    }

}
