package com.hooman.hypercrown.block;

import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The Forging Altar's platform: a stone brick dais 11 blocks across, one block above the ground with a bevel of slabs
 * round its edge, a compass rose of calcite and gold (a ring, and arms pointing north, east, south and west), ten pillars
 * round the edge (one per catastrophe gem, in the gem order), stone walls capped with chiseled bricks (during a ritual each
 * burns with its gem's ghost), and the altar on a raised step in the middle.
 *
 * <p>Positions are given from the centre of the base, at ground level {@code f}: the floor is at {@code f + 1}, the
 * pillars' caps and the altar block at {@code f + 3}. The altar's position is what the world records ({@link #floorOf}).</p>
 */
public final class AltarStructure {
    private AltarStructure() {}

    public static final double RADIUS = 5.5;
    /** The margin cleared and levelled round the disc. */
    public static final double MARGIN = 6.5;
    /** How high above the floor nothing may be placed on the platform. */
    public static final int ZONE_HEIGHT = 6;
    /** The ten pillars (x, z from the centre), in gem order, on a circle of radius 4.75 every 36 degrees. */
    private static final int[][] PILLARS = new int[CatastropheGem.values().length][];

    static {
        for (int i = 0; i < PILLARS.length; i++) {
            double angle = Math.toRadians(i * 360.0 / PILLARS.length);
            PILLARS[i] = new int[]{(int) Math.round(Math.cos(angle) * 4.75), (int) Math.round(Math.sin(angle) * 4.75)};
        }
    }

    /** The structure's base (ground) level, for the altar at {@code altar}: the platform's floor is one above it. */
    public static int floorOf(BlockPos altar) {
        return altar.getY() - 3;
    }

    private static double dist(int dx, int dz) {
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static int pillar(int dx, int dz) {
        for (int i = 0; i < PILLARS.length; i++) if (PILLARS[i][0] == dx && PILLARS[i][1] == dz) return i;
        return -1;
    }

    /** The brazier on the pillar of the i-th gem. */
    public static BlockPos brazier(BlockPos altar, int i) {
        return new BlockPos(altar.getX() + PILLARS[i][0], floorOf(altar) + 3, altar.getZ() + PILLARS[i][1]);
    }

    public static int braziers() {
        return PILLARS.length;
    }

    /** The i-th gem's colour (the hue its text and effects use), for its pillar's fire and beam. */
    public static int color(int i) {
        return com.hooman.hypercrown.crown.CrownGems.tint(CatastropheGem.values()[i % PILLARS.length]);
    }

    /** The structure's block at (dx, dy, dz) from the centre of its base (the ground level), or null where it has none. */
    public static @Nullable BlockState stateAt(int dx, int dy, int dz) {
        return legacyStateAt(dx,dy,dz);
    }

    private static @Nullable BlockState blackstoneAt(int dx,int dy,int dz) {
        var old=legacyStateAt(dx,dy,dz);
        if(old==null || dy==0 || (dy==3 && dx==0 && dz==0)) return old;
        int x=Math.abs(dx), z=Math.abs(dz);
        if(pillar(dx,dz)>=0) return switch(dy) {
            case 1 -> Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
            case 2 -> Blocks.POLISHED_BASALT.defaultBlockState();
            default -> Blocks.GILDED_BLACKSTONE.defaultBlockState();
        };
        if(dy==2) {
            if(x+z==0) return Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
            return (x==z?Blocks.POLISHED_BLACKSTONE_SLAB:Blocks.SMOOTH_QUARTZ_SLAB).defaultBlockState();
        }
        if(old.is(Blocks.STONE_BRICK_SLAB)) return Blocks.POLISHED_BLACKSTONE_BRICK_SLAB.defaultBlockState();
        if(x+z==4 && x*z==0 || x==2 && z==2) return Blocks.OCHRE_FROGLIGHT.defaultBlockState();
        if(x+z==3) return Blocks.CALCITE.defaultBlockState();
        if(x==0 || z==0 || x==z) return Blocks.GILDED_BLACKSTONE.defaultBlockState();
        return Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
    }

    /** Restyle only original stones. The live altar and every modified position stay in place. */
    public static void upgradeCourt(ServerLevel level,BlockPos altar) {
        var base=altar.below(3);
        for(int x=-5;x<=5;x++) for(int z=-5;z<=5;z++) for(int y=1;y<=3;y++) {
            var old=blackstoneAt(x,y,z);
            if(old==null || (x==0 && z==0 && y==3)) continue;
            var pos=base.offset(x,y,z);
            var actual=level.getBlockState(pos);
            if(actual==old || (old.is(Blocks.STONE_BRICK_WALL) && actual.is(Blocks.STONE_BRICK_WALL) && actual.getFluidState().isEmpty()))
                level.setBlock(pos,stateAt(x,y,z),2);
        }
    }

    private static @Nullable BlockState legacyStateAt(int dx, int dy, int dz) {
        double d = dist(dx, dz);
        if (d > RADIUS) return null;
        int pillar = pillar(dx, dz);
        boolean centre3 = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
        switch (dy) {
            case 0 -> {
                return variant(dx, dz);
            }
            case 1 -> {
                if (pillar >= 0 || centre3) return Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
                if (d > 4.5) return Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
                int along = Math.max(Math.abs(dx), Math.abs(dz));
                if ((dx == 0 || dz == 0) && along >= 2 && along <= 4) return Blocks.POLISHED_ANDESITE.defaultBlockState();
                if (d > 2.5 && d <= 3.5) return Blocks.POLISHED_ANDESITE.defaultBlockState();
                return variant(dx, dz);
            }
            case 2 -> {
                if (dx == 0 && dz == 0) return Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
                if (centre3) return Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
                if (pillar >= 0) return Blocks.STONE_BRICK_WALL.defaultBlockState();
                return null;
            }
            case 3 -> {
                if (dx == 0 && dz == 0) return ModRegistries.FORGING_ALTAR_BLOCK.get().defaultBlockState();
                if (pillar >= 0) return Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
                return null;
            }
            default -> {
                return null;
            }
        }
    }

    /** Stone bricks, here and there cracked or mossy (the same pattern every time). */
    private static BlockState variant(int dx, int dz) {
        int hash = Math.floorMod(dx * 73 + dz * 151 + dx * dz * 17, 23);
        if (hash < 3) return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        if (hash < 5) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        return Blocks.STONE_BRICKS.defaultBlockState();
    }

    /** Whether {@code pos} is one of the structure's blocks, for the altar at {@code altar}. */
    public static boolean isPart(BlockPos altar, BlockPos pos) {
        int dy = pos.getY() - floorOf(altar);
        if (dy < 0 || dy > 3) return false;
        return stateAt(pos.getX() - altar.getX(), dy, pos.getZ() - altar.getZ()) != null;
    }

    /** Whether {@code pos} is in the space over the platform where nothing may be placed. */
    public static boolean inZone(BlockPos altar, BlockPos pos) {
        int dy = pos.getY() - floorOf(altar);
        return dy >= 1 && dy <= ZONE_HEIGHT + 1 && dist(pos.getX() - altar.getX(), pos.getZ() - altar.getZ()) <= RADIUS;
    }

    /**
     * Builds the structure with its base at {@code floor} (x, z the centre; the ground level): the margin is levelled to the floor (filled
     * with dirt and grass, or cleared), the space above is cleared, and the disc gets a stone foundation down to the ground.
     * Returns the altar's position.
     */
    public static BlockPos build(ServerLevel level, BlockPos floor) {
        int f = floor.getY();
        int r = (int) Math.ceil(MARGIN);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = dist(dx, dz);
                if (d > MARGIN) continue;
                int x = floor.getX() + dx, z = floor.getZ() + dz;
                for (int y = f + 1; y <= f + 10; y++) {
                    BlockPos at = new BlockPos(x, y, z);
                    if (!level.getBlockState(at).isAir()) level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
                }
                if (d > RADIUS) {
                    BlockPos top = new BlockPos(x, f, z);
                    fillDown(level, top.below(), Blocks.DIRT.defaultBlockState());
                    level.setBlock(top, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                    continue;
                }
                fillDown(level, new BlockPos(x, f - 1, z), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 3; dy++) {
                    BlockState state = stateAt(dx, dy, dz);
                    if (state != null) level.setBlock(new BlockPos(x, f + dy, z), state, 3);
                }
            }
        }
        return new BlockPos(floor.getX(), f + 3, floor.getZ());
    }

    /** Fills from {@code pos} down while the blocks there can be replaced (air, water, plants), at most 24 deep. */
    private static void fillDown(ServerLevel level, BlockPos pos, BlockState with) {
        BlockPos at = pos;
        for (int i = 0; i < 24 && at.getY() > level.getMinBuildHeight(); i++) {
            BlockState there = level.getBlockState(at);
            if (!there.canBeReplaced() && !there.is(BlockTags.LEAVES) && there.getFluidState().isEmpty()) return;
            level.setBlock(at, with, 2);
            at = at.below();
        }
    }

    /**
     * The nearest place to (0, 0) where the whole platform and its margin stand on dry land that is fairly level: checked
     * outwards in rings every 8 blocks, up to 192 blocks away. Returns the floor's centre (the floor at the surface's
     * middle height), or (0, 0) at the surface if nowhere is dry.
     */
    public static BlockPos findSite(ServerLevel level) {
        for (int ring = 0; ring <= 24; ring++) {
            List<int[]> candidates = new ArrayList<>();
            if (ring == 0) candidates.add(new int[]{0, 0});
            else for (int i = -ring; i <= ring; i++) {
                candidates.add(new int[]{i, -ring});
                candidates.add(new int[]{i, ring});
                if (i != -ring && i != ring) {
                    candidates.add(new int[]{-ring, i});
                    candidates.add(new int[]{ring, i});
                }
            }
            candidates.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
            for (int[] c : candidates) {
                BlockPos site = site(level, c[0] * 8, c[1] * 8);
                if (site != null) return site;
            }
        }
        return new BlockPos(0, Math.max(level.getSeaLevel(), surface(level, 0, 0)), 0);
    }

    private static int surface(ServerLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
    }

    private static boolean dry(ServerLevel level, int x, int z, int y) {
        return level.getFluidState(new BlockPos(x, y, z)).isEmpty() && level.getFluidState(new BlockPos(x, y + 1, z)).isEmpty();
    }

    private static @Nullable BlockPos site(ServerLevel level, int x, int z) {
        int centre = surface(level, x, z);
        if (!dry(level, x, z, centre)) return null;
        int r = (int) Math.ceil(MARGIN);
        List<Integer> heights = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dist(dx, dz) > MARGIN) continue;
                int y = surface(level, x + dx, z + dz);
                if (!dry(level, x + dx, z + dz, y)) return null;
                heights.add(y);
            }
        }
        int[] sorted = heights.stream().mapToInt(Integer::intValue).toArray();
        Arrays.sort(sorted);
        if (sorted[sorted.length - 1] - sorted[0] > 6) return null;
        return new BlockPos(x, sorted[sorted.length / 2], z);
    }
}
