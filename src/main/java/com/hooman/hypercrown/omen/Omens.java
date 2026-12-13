package com.hooman.hypercrown.omen;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.config.HypercrownConfig;
import com.hooman.hypercrown.data.CrownPlayerData;
import com.hooman.hypercrown.event.CrownContest;
import com.hooman.hypercrown.event.CrownHold;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.GemVisuals;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.hypercrown.relic.Artifact;
import com.hooman.hypercrown.relic.Artifacts;
import com.hooman.hypercrown.relic.RegaliaItem;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Omens: now and then, while enough players are online, something comes over the server for a few minutes (see
 * {@link Omen}). Everyone is told with a title, and a bar shows what it is and how long it has left. When the next one
 * comes is saved, and its clock only runs while at least {@code minPlayers} are online, so omens don't pile up while the
 * server is empty and can't be timed to the minute.
 *
 * <p>Fallen stars (from Starfall) are artifacts lying in
 * the world under a beam, until someone finds them. Each player sees a bar pointing to the nearest one in their
 * dimension.</p>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID)
public final class Omens {
    private Omens() {}

    /** How long a fallen star stays on the bars (it stays in the world until found). */
    public static final long STAR_SHOWN_MS = 3L * 24 * 60 * 60 * 1000;
    private static @Nullable ServerBossEvent omenBar;
    private static final Map<UUID, ServerBossEvent> STAR_BARS = new HashMap<>();

    // ------------------------------------------------------------------ what other systems ask

    public static boolean active(@Nullable MinecraftServer server, Omen omen) {
        if (server == null || !HypercrownConfig.SPEC.isLoaded()) return false;
        return omen.id().equals(OmenData.get(server).active());
    }

    /** Multiplier on the deepslate gem chance. */
    public static double gemFactor(@Nullable MinecraftServer server) { return active(server, Omen.DEEP_STIRS) ? 4 : 1; }

    /** Multiplier on structure chests' gem chances. */
    public static double structureFactor(@Nullable MinecraftServer server) { return active(server, Omen.DEEP_STIRS) ? 2 : 1; }

    /** Multiplier on the length of cooldowns started now: crown abilities, gem abilities and ultimates. */
    public static double cooldownFactor(@Nullable Player player) {
        return player != null && active(player.getServer(), Omen.QUICKENING) ? 0.5 : 1;
    }

    /** How fast the crown's hold time counts. */
    public static long holdRate(MinecraftServer server) { return active(server, Omen.CORONATION) ? 2 : 1; }

    /** Whether the contest bar should show the holder's position as precisely as it ever does. */
    public static boolean preciseCrown(MinecraftServer server) { return active(server, Omen.CORONATION); }

    // ------------------------------------------------------------------ the clock

    private static long nextWait(RandomSource random) {
        long interval = HypercrownConfig.OMEN_INTERVAL_MINUTES.get() * 60L, jitter = HypercrownConfig.OMEN_JITTER_MINUTES.get() * 60L;
        return Math.max(60, interval + (jitter > 0 ? random.nextLong() % (jitter + 1) : 0));
    }

    private static List<ServerPlayer> present(MinecraftServer server) {
        return server.getPlayerList().getPlayers().stream().filter(p -> !p.isSpectator()).toList();
    }

    /** Players an omen can choose: alive, in survival or adventure. */
    private static List<ServerPlayer> eligible(MinecraftServer server) {
        return server.getPlayerList().getPlayers().stream().filter(p -> !p.isSpectator() && !p.isCreative() && p.isAlive()).toList();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!HypercrownConfig.SPEC.isLoaded() || server.overworld().getGameTime() % 20 != 0) return;
        OmenData data = OmenData.get(server);
        Omen active = Omen.byId(data.active());
        if (active != null) {
            data.tickActive();
            during(server, data, active);
            if (data.activeSecondsLeft() <= 0) end(server);
        } else if (HypercrownConfig.OMENS.get()) {
            if (data.secondsToNext() < 0) data.setSecondsToNext(nextWait(server.overworld().getRandom()));
            if (present(server).size() >= HypercrownConfig.OMEN_MIN_PLAYERS.get()) {
                data.setSecondsToNext(data.secondsToNext() - 1);
                if (data.secondsToNext() <= 0) {
                    Omen omen = pick(server);
                    data.setSecondsToNext(nextWait(server.overworld().getRandom()));
                    if (omen != null) start(server, omen);
                }
            }
        }
        updateBars(server, data);
    }

    /** Whether this omen can come now. */
    public static boolean eligible(MinecraftServer server, Omen omen) {
        if (HypercrownConfig.DISABLED_OMENS.get().contains(omen.id())) return false;
        if (omen.bad() && !HypercrownConfig.BAD_OMENS.get()) return false;
        return switch (omen) {
            case CORONATION -> CrownContest.active() && CrownWorldData.get(server).crownId() != null && CrownWorldData.get(server).winnerId() == null;
            case KINGS_BEQUEST -> bequestCanCome(OmenData.get(server), eligible(server));
            case THE_MARKED -> eligible(server).size() >= 2;
            case STARFALL -> eligible(server).stream().anyMatch(p -> p.level().dimension() == Level.OVERWORLD);
            default -> true;
        };
    }

    private static @Nullable Omen pick(MinecraftServer server) {
        List<Omen> pool = new ArrayList<>();
        int total = 0;
        for (Omen omen : Omen.values()) if (eligible(server, omen)) { pool.add(omen); total += omen.weight(); }
        if (total <= 0) return null;
        int roll = server.overworld().getRandom().nextInt(total);
        for (Omen omen : pool) if ((roll -= omen.weight()) < 0) return omen;
        return pool.get(pool.size() - 1);
    }

    // ------------------------------------------------------------------ starting and ending

    /** Starts an omen now (an operator may force one that isn't eligible). Ends any omen already under way. */
    public static void start(MinecraftServer server, Omen omen) {
        OmenData data = OmenData.get(server);
        if (data.active() != null) end(server);
        tell(server, omen);
        switch (omen) {
            case QUICKENING -> {
                long now = server.overworld().getGameTime();
                for (ServerPlayer player : server.getPlayerList().getPlayers())
                    player.getData(ModRegistries.PLAYER_DATA.get()).scaleCooldowns(now, 0.5);
            }
            case THE_MARKED -> {
                List<ServerPlayer> candidates = new ArrayList<>(eligible(server));
                Collections.shuffle(candidates, new java.util.Random(server.overworld().getRandom().nextLong()));
                int count = candidates.size() >= 6 ? 2 : 1;
                for (ServerPlayer player : candidates.subList(0, Math.min(count, candidates.size()))) {
                    data.mark(player.getUUID(), player.getGameProfile().getName());
                    player.displayClientMessage(Component.translatable("message.hypercrown.omen.you_are_marked").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
                }
            }
            case STARFALL -> starfall(server);
            case KINGS_BEQUEST -> bequest(server, eligible(server));
            default -> { }
        }
        if (omen.minutes() > 0) data.start(omen.id(), omen.minutes() * 60L);
        if (omen == Omen.THE_MARKED && data.marked().isEmpty()) end(server);
        BadOmens.refresh(server);
    }

    private static void tell(MinecraftServer server, Omen omen) {
        Component title = omen.title().copy().withStyle(ChatFormatting.BOLD);
        Component subtitle = omen.description().copy().withStyle(ChatFormatting.GRAY);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.connection.send(new ClientboundSetTitleTextPacket(title));
            player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            player.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.MASTER, 0.35f, 1.6f);
        }
        server.getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.omen.begins", omen.title(), omen.description())
                .withStyle(ChatFormatting.GRAY), false);
    }

    /** Ends the omen under way: the marked who lasted are rewarded, and everyone is told. */
    public static void end(MinecraftServer server) {
        OmenData data = OmenData.get(server);
        Omen omen = Omen.byId(data.active());
        if (omen == null) return;
        if (omen == Omen.THE_MARKED)
            for (OmenData.Mark mark : List.copyOf(data.marked())) {
                ServerPlayer survivor = server.getPlayerList().getPlayer(mark.id());
                if (survivor != null) Artifacts.give(survivor, Artifacts.random(server, server.overworld().getRandom()), "marked_survived");
            }
        data.end();
        BadOmens.refresh(server);
        server.getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.omen.ends", omen.title()).withStyle(ChatFormatting.GRAY), false);
    }

    /** Each second of an omen under way. */
    private static void during(MinecraftServer server, OmenData data, Omen omen) {
        switch (omen) {
            case GRAVITY_LAPSE -> {
                for (ServerPlayer player : present(server)) {
                    player.addEffect(new MobEffectInstance(MobEffects.JUMP, 40, 1, true, false, true));
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, true, false, true));
                }
            }
            case THE_MARKED -> {
                for (OmenData.Mark mark : data.marked()) {
                    ServerPlayer player = server.getPlayerList().getPlayer(mark.id());
                    if (player != null) player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, true, false, true));
                }
                if (data.marked().isEmpty()) data.start(omen.id(), 0); // no one left to hunt
            }
            default -> {
                if (omen.bad()) BadOmens.during(server, omen);
            }
        }
    }

    // ------------------------------------------------------------------ Starfall, the Bequest, and fallen stars

    private static void starfall(MinecraftServer server) {
        List<ServerPlayer> players = eligible(server);
        RandomSource random = server.overworld().getRandom();
        int stars = Math.max(2, Math.min(5, 1 + players.size() / 2));
        List<String> where = new ArrayList<>();
        for (int i = 0; i < stars; i++) {
            OmenData.Cache cache = fall(server, Artifacts.stack(Artifacts.random(server, random)));
            if (cache != null) where.add(CrownHold.rough(cache.x(), 50) + ", " + CrownHold.rough(cache.z(), 50));
        }
        if (!where.isEmpty()) server.getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.omen.stars_fell",
                String.join("; ", where)).withStyle(ChatFormatting.LIGHT_PURPLE), false);
        if (!players.isEmpty()) {
            ServerPlayer chosen = players.get(random.nextInt(players.size()));
            Artifacts.give(chosen, Artifacts.random(server, random), "starfall");
        }
    }

    /** The pieces of the Regalia not yet bequeathed. */
    public static List<RegaliaItem.Piece> regaliaLeft(OmenData data) {
        return java.util.Arrays.stream(RegaliaItem.Piece.values()).filter(p -> (data.regaliaGiven() & (1 << p.ordinal())) == 0).toList();
    }

    /** Of these players, those who could inherit a piece: never an heir before, and carrying no piece now. */
    public static List<ServerPlayer> heirs(OmenData data, List<ServerPlayer> players) {
        return players.stream().filter(p -> !data.regaliaHeir(p.getUUID())
                && !p.getInventory().hasAnyMatching(stack -> stack.getItem() instanceof RegaliaItem)).toList();
    }

    /** Whether the Bequest can come: pieces are left, and at least {@code bequestMinPlayers} of these players could inherit. */
    public static boolean bequestCanCome(OmenData data, List<ServerPlayer> players) {
        return !regaliaLeft(data).isEmpty() && heirs(data, players).size() >= HypercrownConfig.BEQUEST_MIN_PLAYERS.get();
    }

    /**
     * The King's Bequest among these players: each piece not yet given goes, broken, to a different player who could
     * inherit, chosen at random. Each player inherits one piece at most, ever, so a small server can't gather the set this
     * way. Pieces with no heir stay with the old king, for a later Bequest that finds new heirs.
     */
    public static void bequest(MinecraftServer server, List<ServerPlayer> players) {
        OmenData data = OmenData.get(server);
        List<ServerPlayer> heirs = new ArrayList<>(heirs(data, players));
        Collections.shuffle(heirs, new java.util.Random(server.overworld().getRandom().nextLong()));
        int next = 0, waiting = 0;
        for (RegaliaItem.Piece piece : regaliaLeft(data)) {
            if (next >= heirs.size()) { waiting++; continue; }
            ItemStack stack = RegaliaItem.create(piece, server.registryAccess(), true);
            Component name = stack.getHoverName();
            ServerPlayer heir = heirs.get(next++);
            if (!heir.getInventory().add(stack)) heir.drop(stack, false);
            data.addRegaliaHeir(heir.getUUID());
            data.giveRegalia(piece.ordinal());
            server.getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.omen.bequeathed", heir.getDisplayName(), name)
                    .withStyle(ChatFormatting.DARK_PURPLE), false);
        }
        if (waiting > 0) server.getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.omen.bequest_waits", waiting)
                .withStyle(ChatFormatting.DARK_PURPLE), false);
    }

    /**
     * Drops an item from the sky somewhere in the overworld, 150 to 500 blocks from a random player there: it hangs
     * glowing over the ground under a beam until someone takes it. Returns where it fell, or null if it found nowhere.
     */
    public static @Nullable OmenData.Cache fall(MinecraftServer server, ItemStack item) {
        ServerLevel level = server.overworld();
        List<ServerPlayer> players = eligible(server).stream().filter(p -> p.level() == level).toList();
        RandomSource random = level.getRandom();
        Vec3 near = players.isEmpty() ? Vec3.atCenterOf(level.getSharedSpawnPos()) : players.get(random.nextInt(players.size())).position();
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2, distance = 150 + random.nextDouble() * 350;
            int x = (int) Math.floor(near.x + Math.cos(angle) * distance), z = (int) Math.floor(near.z + Math.sin(angle) * distance);
            if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, 0, z))) continue;
            level.getChunk(x >> 4, z >> 4); // generate or load it: the star needs ground to hang over
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (y <= level.getMinBuildHeight() + 1) continue;
            return place(level, new Vec3(x + 0.5, y + 1.2, z + 0.5), item);
        }
        return null;
    }

    /** Puts a fallen star at a spot, records it and shows it falling. */
    public static OmenData.Cache place(ServerLevel level, Vec3 at, ItemStack item) {
        UUID id = UUID.randomUUID();
        ItemStack stack = item.copy();
        stack.set(ModRegistries.STARFALL_CACHE.get(), id);
        ItemEntity entity = new ItemEntity(level, at.x, at.y, at.z, stack, 0, 0, 0);
        entity.setNoGravity(true);
        entity.setInvulnerable(true);
        entity.setUnlimitedLifetime();
        entity.setGlowingTag(true);
        entity.setNoPickUpDelay();
        level.addFreshEntity(entity);
        GemVisuals.channel(level, CatastropheGem.CELESTIAL_SAPPHIRE, at, Vec3.ZERO, 2f, 1f, 40, false);
        OmenData.Cache cache = new OmenData.Cache(id, level.dimension().location().toString(), at.x, at.y, at.z,
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), System.currentTimeMillis());
        OmenData.get(level.getServer()).addCache(cache);
        return cache;
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Post event) {
        UUID id = event.getOriginalStack().get(ModRegistries.STARFALL_CACHE.get());
        if (id == null || !(event.getPlayer() instanceof ServerPlayer player)) return;
        OmenData.Cache cache = OmenData.get(player.getServer()).removeCache(id);
        // It is an ordinary artifact now: the mark that made it a fallen star comes off.
        for (var list : List.of(player.getInventory().items, player.getInventory().offhand))
            for (ItemStack stack : list) if (id.equals(stack.get(ModRegistries.STARFALL_CACHE.get()))) stack.remove(ModRegistries.STARFALL_CACHE.get());
        if (cache != null) player.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.omen.star_found",
                player.getDisplayName(), event.getOriginalStack().getHoverName()).withStyle(ChatFormatting.LIGHT_PURPLE), false);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.5f, 1.2f);
    }

    // ------------------------------------------------------------------ the marked, and the omens' rules

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer victim)) return;
        MinecraftServer server = victim.getServer();
        OmenData data = OmenData.get(server);
        if (!data.unmark(victim.getUUID())) return;
        Player killer = event.getSource().getEntity() instanceof Player p ? p : victim.getKillCredit() instanceof Player p ? p : null;
        if (killer instanceof ServerPlayer hunter && hunter != victim)
            Artifacts.give(hunter, Artifacts.random(server, server.overworld().getRandom()), "marked_kill");
        else server.getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.omen.mark_lost", victim.getDisplayName())
                .withStyle(ChatFormatting.GRAY), false);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ServerBossEvent bar = STAR_BARS.remove(event.getEntity().getUUID());
        if (bar != null) bar.removeAllPlayers();
        if (omenBar != null && event.getEntity() instanceof ServerPlayer player) omenBar.removePlayer(player);
        if (!(event.getEntity() instanceof ServerPlayer player) || !OmenData.get(player.getServer()).unmark(player.getUUID())) return;
        player.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("message.hypercrown.omen.mark_fled", player.getDisplayName())
                .withStyle(ChatFormatting.GRAY), false);
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (active(player.getServer(), Omen.GRAVITY_LAPSE)) event.setDamageMultiplier(0);
        else if (active(player.getServer(), Omen.LEADEN_HOUR)) event.setDamageMultiplier(event.getDamageMultiplier() * 2);
    }

    /** Golden Hour: ores drop twice what they would. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onBlockDrops(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof Player) || !event.getState().is(Tags.Blocks.ORES) || !active(event.getLevel().getServer(), Omen.GOLDEN_HOUR)) return;
        List<ItemEntity> copies = new ArrayList<>();
        for (ItemEntity drop : event.getDrops())
            copies.add(new ItemEntity(event.getLevel(), drop.getX(), drop.getY(), drop.getZ(), drop.getItem().copy()));
        event.getDrops().addAll(copies);
        event.setDroppedExperience(event.getDroppedExperience() * 2);
    }

    /** Golden Hour: experience is worth double. */
    @SubscribeEvent
    public static void onXp(PlayerXpEvent.XpChange event) {
        if (event.getAmount() > 0 && active(event.getEntity().getServer(), Omen.GOLDEN_HOUR)) event.setAmount(event.getAmount() * 2);
    }

    // ------------------------------------------------------------------ bars

    private static void updateBars(MinecraftServer server, OmenData data) {
        Omen omen = Omen.byId(data.active());
        if (omen == null) {
            if (omenBar != null) omenBar.setVisible(false);
        } else {
            if (omenBar == null || omenBar.getColor() != omen.bar()) {
                if (omenBar != null) omenBar.removeAllPlayers();
                omenBar = new ServerBossEvent(Component.empty(), omen.bar(), BossEvent.BossBarOverlay.NOTCHED_10);
            }
            for (ServerPlayer player : server.getPlayerList().getPlayers()) omenBar.addPlayer(player);
            omenBar.setVisible(true);
            omenBar.setProgress(data.activeSeconds() <= 0 ? 0 : Math.max(0, Math.min(1, data.activeSecondsLeft() / (float) data.activeSeconds())));
            String left = CrownHold.duration(data.activeSecondsLeft() * 20);
            if (omen == Omen.THE_MARKED) {
                List<String> who = new ArrayList<>();
                for (OmenData.Mark mark : data.marked()) {
                    ServerPlayer player = server.getPlayerList().getPlayer(mark.id());
                    if (player != null) who.add(mark.name() + " (~" + CrownHold.rough(player.getX(), 32) + ", " + CrownHold.rough(player.getZ(), 32) + ")");
                }
                omenBar.setName(Component.translatable("bar.hypercrown.omen.marked", omen.title(), String.join(", ", who), left));
            } else omenBar.setName(Component.translatable("bar.hypercrown.omen", omen.title(), left));
        }
        // Each player's nearest fallen star in their dimension, for three days after it fell.
        long now = System.currentTimeMillis();
        data.caches().removeIf(cache -> now - cache.fellAt() > STAR_SHOWN_MS);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            OmenData.Cache nearest = null;
            double best = Double.MAX_VALUE;
            String dim = player.level().dimension().location().toString();
            for (OmenData.Cache cache : data.caches()) {
                if (!cache.dim().equals(dim)) continue;
                double d = player.position().distanceToSqr(cache.x(), cache.y(), cache.z());
                if (d < best) { best = d; nearest = cache; }
            }
            ServerBossEvent bar = STAR_BARS.get(player.getUUID());
            if (nearest == null) {
                if (bar != null) bar.setVisible(false);
                continue;
            }
            if (bar == null) {
                bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
                bar.addPlayer(player);
                STAR_BARS.put(player.getUUID(), bar);
            }
            bar.setVisible(true);
            long distance = Math.max(10, Math.round(Math.sqrt(best) / 10.0) * 10);
            bar.setProgress((float) Math.max(0.02, 1 - Math.sqrt(best) / 600.0));
            bar.setName(Component.translatable("bar.hypercrown.star", CrownHold.rough(nearest.x(), 16), CrownHold.rough(nearest.z(), 16), distance,
                    data.caches().size()));
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        if (omenBar != null) omenBar.removeAllPlayers();
        omenBar = null;
        STAR_BARS.values().forEach(ServerBossEvent::removeAllPlayers);
        STAR_BARS.clear();
    }

    // ------------------------------------------------------------------ commands

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hypercrown").requires(s -> s.hasPermission(2))
                .then(Commands.literal("omen")
                        .then(Commands.literal("status").executes(ctx -> status(ctx.getSource())))
                        .then(Commands.literal("stop").executes(ctx -> {
                            end(ctx.getSource().getServer());
                            return 1;
                        }))
                        .then(Commands.literal("next").then(Commands.argument("minutes", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 100_000))
                                .executes(ctx -> {
                                    int minutes = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "minutes");
                                    OmenData.get(ctx.getSource().getServer()).setSecondsToNext(minutes * 60L);
                                    ctx.getSource().sendSuccess(() -> Component.literal("The next omen comes in " + minutes + " counted minutes."), true);
                                    return 1;
                                })))
                        .then(Commands.literal("start").then(Commands.argument("omen", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(Omen.values()).map(Omen::id), builder))
                                .executes(ctx -> {
                                    Omen omen = Omen.byId(com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "omen"));
                                    if (omen == null) {
                                        ctx.getSource().sendFailure(Component.literal("Unknown omen."));
                                        return 0;
                                    }
                                    start(ctx.getSource().getServer(), omen);
                                    return 1;
                                }))))
                .then(Commands.literal("artifact").then(Commands.argument("artifact", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(Artifact.values()).map(Artifact::id), builder))
                        .then(Commands.argument("players", EntityArgument.players()).executes(ctx -> {
                            Artifact artifact = Artifact.byId(com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "artifact"));
                            if (artifact == null) {
                                ctx.getSource().sendFailure(Component.literal("Unknown artifact."));
                                return 0;
                            }
                            var players = EntityArgument.getPlayers(ctx, "players");
                            for (ServerPlayer player : players) Artifacts.give(player, artifact, "command");
                            return players.size();
                        }))))
                .then(Commands.literal("regalia").then(Commands.literal("reset").executes(ctx -> {
                    OmenData.get(ctx.getSource().getServer()).resetRegalia();
                    ctx.getSource().sendSuccess(() -> Component.literal("The Old King's Regalia can be bequeathed again, and its heirs are forgotten. Pieces already out stay where they are."), true);
                    return 1;
                }))));
    }

    private static int status(CommandSourceStack source) {
        OmenData data = OmenData.get(source.getServer());
        Omen omen = Omen.byId(data.active());
        source.sendSuccess(() -> omen == null
                ? Component.literal("No omen. The next comes in about " + Math.max(0, data.secondsToNext() / 60) + " counted minutes.")
                : Component.literal("Omen: ").append(omen.title()).append(", " + CrownHold.duration(data.activeSecondsLeft() * 20) + " left."), false);
        source.sendSuccess(() -> Component.literal("Fallen stars unclaimed: " + data.caches().size() + ". Regalia pieces out: "
                + Integer.bitCount(data.regaliaGiven()) + "/4."), false);
        return 1;
    }

    /** For game tests: a dimension key from a cache record. */
    public static ResourceKey<Level> dimension(OmenData.Cache cache) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(cache.dim()));
    }
}
