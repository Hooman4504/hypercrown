package com.hooman.hypercrown.client.map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.hooman.hypercrown.HypercrownMod;
import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.jetbrains.annotations.Nullable;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The crown's map: what this game has seen of each world, remembered on this computer between sessions. As chunks come
 * in, the top of each column is read as a vanilla map would read it (its map colour, shaded by the slope or, for water,
 * the depth), a pixel a block, into regions {@value #REGION} blocks square. They are saved gzipped under
 * {@code hypercrown_map/<world>/<dimension>/} in the game folder, with the marks the player has put on the map.
 *
 * <p>In a dimension with a roof (the Nether) the map shows the highest floor under it. Places never seen stay blank;
 * they can still be picked on the map.</p>
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class CrownMap {
    private CrownMap() {}

    public static final int REGION = 512, SMALL = 64;
    static final int SHIFT = 9, STEP = REGION / SMALL;
    private static final int MAGIC = 0x48434D31; // "HCM1"
    /** Chunks read a tick, regions with their full colours kept, full-size pictures kept. */
    private static final int CHUNKS_PER_TICK = 16, KEEP_COLORS = 48, KEEP_TEXTURES = 28;

    /** One region: a byte a block (a map colour and shade; 0 for never seen), and a picture of it an eighth the size. */
    static final class Region {
        final int rx, rz;
        byte @Nullable [] colors;
        final byte[] small = new byte[SMALL * SMALL];
        boolean dirty, stale = true, smallStale = true, smallReady, smallDirtyPicture;
        @Nullable DynamicTexture texture, smallTexture;
        @Nullable ResourceLocation id, smallId;
        long used;

        Region(int rx, int rz) { this.rx = rx; this.rz = rz; }
    }

    /** A mark the player put on the map. */
    public record Mark(int x, int z, String name) {}

    private static @Nullable String world;
    private static @Nullable ResourceKey<Level> dimension;
    private static final Map<Long, Region> REGIONS = new HashMap<>();
    private static final Set<Long> ON_DISK = new HashSet<>();
    private static final ArrayDeque<ChunkPos> QUEUE = new ArrayDeque<>();
    private static final LongOpenHashSet QUEUED = new LongOpenHashSet();
    private static final List<Mark> MARKS = new ArrayList<>();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static int ticks;
    /** Regions that may still be read from disk, and pictures uploaded, this frame (the map screen resets these). */
    static int loadBudget, uploadBudget;

    static long key(int rx, int rz) { return ChunkPos.asLong(rx, rz); }

    // ------------------------------------------------------------------ which world

    private static String clean(String name) {
        String s = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return s.isEmpty() ? "unnamed" : s.length() > 80 ? s.substring(0, 80) : s;
    }

    /** This world's folder name: the save's own for one played here, the address for a server. */
    private static String worldName() {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer local = mc.getSingleplayerServer();
        if (local != null) {
            Path root = local.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            return "local_" + clean(root.getFileName() == null ? local.getWorldData().getLevelName() : root.getFileName().toString());
        }
        ServerData server = mc.getCurrentServer();
        return server != null ? "server_" + clean(server.ip) : "unknown";
    }

    private static @Nullable Path folder() {
        if (world == null || dimension == null) return null;
        ResourceLocation dim = dimension.location();
        return Minecraft.getInstance().gameDirectory.toPath().resolve("hypercrown_map").resolve(world)
                .resolve(clean(dim.getNamespace() + "_" + dim.getPath()));
    }

    /** Moves to the map of the world and dimension the player is in now, saving the last. */
    private static void follow(ClientLevel level) {
        String name = worldName();
        if (name.equals(world) && level.dimension() == dimension) return;
        leave();
        world = name;
        dimension = level.dimension();
        Path folder = folder();
        if (folder != null && Files.isDirectory(folder)) {
            try (Stream<Path> files = Files.list(folder)) {
                files.forEach(file -> {
                    String n = file.getFileName().toString();
                    if (!n.startsWith("r.") || !n.endsWith(".map")) return;
                    String[] parts = n.substring(2, n.length() - 4).split("\\.");
                    if (parts.length != 2) return;
                    try {
                        ON_DISK.add(key(Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
                    } catch (NumberFormatException ignored) {}
                });
            } catch (IOException e) {
                HypercrownMod.LOGGER.warn("Couldn't list the crown map's regions", e);
            }
        }
        loadMarks();
    }

    /** Saves everything and lets it all go. */
    private static void leave() {
        for (Region region : REGIONS.values()) {
            save(region);
            release(region);
        }
        REGIONS.clear();
        ON_DISK.clear();
        QUEUE.clear();
        QUEUED.clear();
        MARKS.clear();
        world = null;
        dimension = null;
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        leave();
    }

    // ------------------------------------------------------------------ reading what comes in

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ClientLevel && event.getChunk() instanceof LevelChunk chunk) queue(chunk.getPos());
    }

    private static void queue(ChunkPos pos) {
        if (QUEUED.add(pos.toLong())) QUEUE.add(pos);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;
        follow(level);
        ticks++;
        for (int i = 0; i < CHUNKS_PER_TICK && !QUEUE.isEmpty(); i++) {
            ChunkPos pos = QUEUE.poll();
            QUEUED.remove(pos.toLong());
            LevelChunk chunk = level.getChunkSource().getChunk(pos.x, pos.z, ChunkStatus.FULL, false);
            if (chunk != null) read(level, chunk);
        }
        // What is near the player changes as they build and dig: read it again every few seconds.
        if (ticks % 100 == 0) {
            ChunkPos at = mc.player.chunkPosition();
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) queue(new ChunkPos(at.x + dx, at.z + dz));
        }
        if (ticks % 1200 == 0) {
            for (Region region : REGIONS.values()) save(region);
            trim();
        }
    }

    /** Reads a chunk's columns into the map. */
    static void read(ClientLevel level, LevelChunk chunk) {
        int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
        Region region = region(bx >> SHIFT, bz >> SHIFT, true);
        if (region == null || region.colors == null) return;
        boolean roof = level.dimensionType().hasCeiling();
        int min = level.getMinBuildHeight();
        int roofTop = min + level.dimensionType().logicalHeight() - 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        LevelChunk north = level.getChunkSource().getChunk(chunk.getPos().x, chunk.getPos().z - 1, ChunkStatus.FULL, false);
        boolean changed = false;
        for (int lx = 0; lx < 16; lx++) {
            // The slope is shaded against the block to the north, as on a vanilla map.
            int previous = north != null ? top(level, north, lx, 15, roof, roofTop, min, pos)[0] : Integer.MIN_VALUE;
            for (int lz = 0; lz < 16; lz++) {
                int[] column = top(level, chunk, lx, lz, roof, roofTop, min, pos);
                int height = column[0], depth = column[1];
                MapColor color = MapColor.byId(column[2]);
                int x = bx + lx, z = bz + lz;
                byte packed = 0;
                if (color != MapColor.NONE) {
                    MapColor.Brightness shade;
                    if (color == MapColor.WATER) {
                        double d = depth * 0.1 + ((x + z) & 1) * 0.2;
                        shade = d < 0.5 ? MapColor.Brightness.HIGH : d > 0.9 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
                    } else {
                        double d = (previous == Integer.MIN_VALUE ? 0 : (height - previous) * 0.8) + (((x + z) & 1) - 0.5) * 0.4;
                        shade = d > 0.6 ? MapColor.Brightness.HIGH : d < -0.6 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
                    }
                    packed = color.getPackedId(shade);
                }
                previous = height;
                int index = (z & (REGION - 1)) * REGION + (x & (REGION - 1));
                if (region.colors[index] != packed) {
                    region.colors[index] = packed;
                    changed = true;
                }
            }
        }
        if (changed) {
            region.dirty = region.stale = region.smallStale = true;
            region.used = System.currentTimeMillis();
        }
    }

    /** A column's top: its height, the depth of water over it, and its map colour id. */
    private static int[] top(ClientLevel level, LevelChunk chunk, int lx, int lz, boolean roof, int roofTop, int min, BlockPos.MutableBlockPos pos) {
        int x = chunk.getPos().getMinBlockX() + lx, z = chunk.getPos().getMinBlockZ() + lz;
        int y;
        if (roof) {
            // Under the roof: through it, and through the air beneath it, to the first floor.
            y = roofTop;
            while (y > min && !chunk.getBlockState(pos.set(x, y, z)).isAir()) y--;
            while (y > min && chunk.getBlockState(pos.set(x, y, z)).isAir()) y--;
            y++;
        } else y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz) + 1;
        BlockState state;
        do {
            y--;
            state = chunk.getBlockState(pos.set(x, y, z));
        } while (y > min && state.getMapColor(level, pos) == MapColor.NONE);
        int depth = 0;
        if (!state.getFluidState().isEmpty()) {
            int wy = y;
            BlockState under;
            do {
                wy--;
                depth++;
                under = chunk.getBlockState(pos.set(x, wy, z));
            } while (wy > min && depth < 16 && !under.getFluidState().isEmpty());
            state = state.getFluidState().createLegacyBlock();
            pos.set(x, y, z);
        }
        return new int[]{y, depth, state.getMapColor(level, pos.set(x, y, z)).id};
    }

    // ------------------------------------------------------------------ regions

    /** A region with its full colours, loaded or made; null where nothing has been seen (unless {@code create}). */
    static @Nullable Region region(int rx, int rz, boolean create) {
        long key = key(rx, rz);
        Region region = REGIONS.get(key);
        if (region == null) {
            if (!create && !ON_DISK.contains(key)) return null;
            region = new Region(rx, rz);
            REGIONS.put(key, region);
        }
        if (region.colors == null) {
            region.colors = ON_DISK.contains(key) ? load(rx, rz) : null;
            if (region.colors == null) region.colors = new byte[REGION * REGION];
            region.stale = region.smallStale = true;
        }
        region.used = System.currentTimeMillis();
        return region;
    }

    /** A region whose small picture is ready, loading it from disk if there is room this frame; null if not (yet). */
    static @Nullable Region overview(int rx, int rz) {
        long key = key(rx, rz);
        Region region = REGIONS.get(key);
        if (region != null && (region.smallReady || region.colors != null)) return region;
        if (!ON_DISK.contains(key) || loadBudget <= 0) return null;
        loadBudget--;
        return region(rx, rz, false);
    }

    /** Every region known to have something in it: seen this session, or saved before. */
    static Collection<Long> known() {
        Set<Long> all = new HashSet<>(ON_DISK);
        all.addAll(REGIONS.keySet());
        return all;
    }

    private static @Nullable Path file(int rx, int rz) {
        Path folder = folder();
        return folder == null ? null : folder.resolve("r." + rx + "." + rz + ".map");
    }

    private static byte @Nullable [] load(int rx, int rz) {
        Path file = file(rx, rz);
        if (file == null || !Files.isRegularFile(file)) return null;
        try (InputStream raw = Files.newInputStream(file); DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {
            if (in.readInt() != MAGIC) return null;
            byte[] colors = new byte[REGION * REGION];
            in.readFully(colors);
            return colors;
        } catch (IOException e) {
            HypercrownMod.LOGGER.warn("Couldn't read the crown map's region {} {}", rx, rz, e);
            return null;
        }
    }

    private static void save(Region region) {
        if (!region.dirty || region.colors == null) return;
        Path file = file(region.rx, region.rz);
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (OutputStream raw = Files.newOutputStream(temp); DataOutputStream out = new DataOutputStream(new GZIPOutputStream(raw))) {
                out.writeInt(MAGIC);
                out.write(region.colors);
            }
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            ON_DISK.add(key(region.rx, region.rz));
            region.dirty = false;
        } catch (IOException e) {
            HypercrownMod.LOGGER.warn("Couldn't save the crown map's region {} {}", region.rx, region.rz, e);
        }
    }

    /** Lets go of what hasn't been used for a while: full colours (saved first) and full-size pictures. */
    private static void trim() {
        List<Region> byUse = new ArrayList<>(REGIONS.values());
        byUse.sort((a, b) -> Long.compare(b.used, a.used));
        int kept = 0, pictures = 0;
        for (Region region : byUse) {
            if (region.colors != null && ++kept > KEEP_COLORS) {
                save(region);
                small(region);
                region.colors = null;
            }
            if (region.texture != null && ++pictures > KEEP_TEXTURES) {
                Minecraft.getInstance().getTextureManager().release(region.id);
                region.texture = null;
                region.id = null;
            }
        }
    }

    private static void release(Region region) {
        var textures = Minecraft.getInstance().getTextureManager();
        if (region.id != null) textures.release(region.id);
        if (region.smallId != null) textures.release(region.smallId);
        region.texture = region.smallTexture = null;
        region.id = region.smallId = null;
    }

    // ------------------------------------------------------------------ pictures

    /** Works out the small picture from the full colours: each pixel the middle of its 8 x 8 (or any of it seen). */
    private static void small(Region region) {
        byte[] colors = region.colors;
        if (colors == null || !region.smallStale && region.smallReady) return;
        for (int sz = 0; sz < SMALL; sz++)
            for (int sx = 0; sx < SMALL; sx++) {
                int x0 = sx * STEP, z0 = sz * STEP;
                byte pick = colors[(z0 + STEP / 2) * REGION + x0 + STEP / 2];
                for (int i = 0; pick == 0 && i < STEP * STEP; i += 3) pick = colors[(z0 + i / STEP) * REGION + x0 + i % STEP];
                region.small[sz * SMALL + sx] = pick;
            }
        region.smallStale = false;
        region.smallReady = true;
        region.smallDirtyPicture = true;
    }

    /** The full-size picture of a region, made or brought up to date if there is room this frame; null if not. */
    static @Nullable ResourceLocation picture(Region region) {
        if (region.colors == null) return region.id;
        if (region.texture == null || region.stale) {
            if (uploadBudget <= 0) return region.id;
            uploadBudget--;
            if (region.texture == null) {
                region.texture = new DynamicTexture(REGION, REGION, false);
                region.id = HypercrownMod.id("crown_map/" + Integer.toHexString(System.identityHashCode(region)) + "_" + region.rx + "_" + region.rz);
                Minecraft.getInstance().getTextureManager().register(region.id, region.texture);
            }
            paint(region.texture.getPixels(), region.colors, REGION);
            region.texture.upload();
            region.stale = false;
        }
        region.used = System.currentTimeMillis();
        return region.id;
    }

    /** The small picture of a region, made or brought up to date. */
    static @Nullable ResourceLocation smallPicture(Region region) {
        if (region.colors != null && (region.smallStale || !region.smallReady)) small(region);
        if (!region.smallReady) return null;
        if (region.smallTexture == null) {
            region.smallTexture = new DynamicTexture(SMALL, SMALL, false);
            region.smallId = HypercrownMod.id("crown_map/small_" + Integer.toHexString(System.identityHashCode(region)) + "_" + region.rx + "_" + region.rz);
            Minecraft.getInstance().getTextureManager().register(region.smallId, region.smallTexture);
            region.smallDirtyPicture = true;
        }
        if (region.smallDirtyPicture) {
            paint(region.smallTexture.getPixels(), region.small, SMALL);
            region.smallTexture.upload();
            region.smallDirtyPicture = false;
        }
        return region.smallId;
    }

    private static void paint(@Nullable NativeImage image, byte[] colors, int size) {
        if (image == null) return;
        for (int z = 0; z < size; z++)
            for (int x = 0; x < size; x++) image.setPixelRGBA(x, z, MapColor.getColorFromPackedId(colors[z * size + x] & 0xFF));
    }

    /** The map colour seen at a block (0 for never seen), from what is loaded. */
    static int colorAt(int x, int z) {
        Region region = REGIONS.get(key(x >> SHIFT, z >> SHIFT));
        if (region == null || region.colors == null) return 0;
        return region.colors[(z & (REGION - 1)) * REGION + (x & (REGION - 1))] & 0xFF;
    }

    // ------------------------------------------------------------------ marks

    public static List<Mark> marks() {
        return MARKS;
    }

    public static void addMark(int x, int z) {
        int n = 1;
        Set<String> names = new HashSet<>();
        for (Mark mark : MARKS) names.add(mark.name());
        while (names.contains("Mark " + n)) n++;
        MARKS.add(new Mark(x, z, "Mark " + n));
        saveMarks();
    }

    public static void removeMark(Mark mark) {
        MARKS.remove(mark);
        saveMarks();
    }

    private static void loadMarks() {
        MARKS.clear();
        Path folder = folder();
        if (folder == null || !Files.isRegularFile(folder.resolve("marks.json"))) return;
        try (Reader in = Files.newBufferedReader(folder.resolve("marks.json"), StandardCharsets.UTF_8)) {
            List<Mark> marks = GSON.fromJson(in, new TypeToken<List<Mark>>() {}.getType());
            if (marks != null) for (Mark mark : marks) if (mark != null && mark.name() != null) MARKS.add(mark);
        } catch (Exception e) {
            HypercrownMod.LOGGER.warn("Couldn't read the crown map's marks", e);
        }
    }

    private static void saveMarks() {
        Path folder = folder();
        if (folder == null) return;
        try {
            Files.createDirectories(folder);
            try (Writer out = Files.newBufferedWriter(folder.resolve("marks.json"), StandardCharsets.UTF_8)) {
                GSON.toJson(MARKS, out);
            }
        } catch (IOException e) {
            HypercrownMod.LOGGER.warn("Couldn't save the crown map's marks", e);
        }
    }

    /** For the screen: makes sure the map is following the world the player is in. */
    static void ready() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) follow(mc.level);
    }

    /** For the screenshots: reads every chunk the client has around the player now, at once. */
    public static void readAround(Player player, int radius) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        follow(mc.level);
        ChunkPos at = player.chunkPosition();
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunk(at.x + dx, at.z + dz, ChunkStatus.FULL, false);
                if (chunk != null) read(mc.level, chunk);
            }
    }
}
