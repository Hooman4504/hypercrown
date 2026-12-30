package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;

/**
 * The Divine Shrine. It is placed once, when the first star needs somewhere to hang, far enough out that no one comes
 * across it by chance. Land nobody has been to has to be made first, so that happens beside the game, one spot at a time.
 */
final class DivineShrine {
    private DivineShrine() {}

    /** From the world's spawn, give or take a little. */
    static final int DISTANCE=4000;
    private static final int SPREAD=200, STRICT_TRIES=60, WAIT=20*60;
    private static final TicketType<ChunkPos> TICKET=TicketType.create("wintersmp_shrine",Comparator.comparingLong(ChunkPos::toLong),WAIT+200);

    private static @Nullable ChunkPos trying;
    private static int tries, since;

    static void restart() {
        trying=null;
        tries=0;
    }

    /** Call now and then while the world has no shrine. */
    static void search(ServerLevel level,DivineData d) {
        if(d.shrine!=null) return;
        int now=level.getServer().getTickCount();
        if(trying==null) {
            trying=candidate(level,level.random);
            tries++;
            if(trying==null) return;
            since=now;
            level.getChunkSource().addRegionTicket(TICKET,trying,1,trying);
            return;
        }
        var chunk=level.getChunkSource().getChunkNow(trying.x,trying.z);
        if(chunk==null) {
            if(now-since>WAIT) trying=null;
            return;
        }
        var spot=spot(level,trying);
        if(spot==null && tries>STRICT_TRIES) spot=raise(level,trying); // Hardly any land that far out: make some.
        trying=null;
        if(spot==null) return;
        place(level,d,spot);
        WinterSmp.LOGGER.info("The Divine Shrine is at {}, after {} tries",spot.toShortString(),tries);
        tries=0;
    }

    /** Somewhere in a ring round the spawn that looks like land from the world's shape alone, without making it. */
    static @Nullable ChunkPos candidate(ServerLevel level,RandomSource random) {
        var spawn=level.getSharedSpawnPos();
        var source=level.getChunkSource();
        double reach=Math.min(DISTANCE,level.getWorldBorder().getSize()/2-SPREAD-32);
        ChunkPos last=null;
        for(int i=0;i<12;i++) {
            double angle=random.nextDouble()*2*Math.PI, r=Math.max(64,reach+(random.nextDouble()*2-1)*SPREAD);
            var at=new ChunkPos(spawn.offset((int)(Math.cos(angle)*r),0,(int)(Math.sin(angle)*r)));
            if(!level.getWorldBorder().isWithinBounds(at)) continue;
            last=at;
            int x=at.getMiddleBlockX(), z=at.getMiddleBlockZ();
            int floor=source.getGenerator().getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,level,source.randomState());
            int top=source.getGenerator().getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,level,source.randomState());
            if(floor==top && floor>=level.getSeaLevel()-1) return at;
        }
        return last;
    }

    /** Level, open ground inside one chunk, so that nothing beside it has to exist. */
    private static @Nullable BlockPos spot(ServerLevel level,ChunkPos chunk) {
        for(int x=2;x<=13;x++) for(int z=2;z<=13;z++) {
            var top=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,chunk.getBlockAt(x,0,z));
            if(safe(level,top)) return top;
        }
        return null;
    }

    private static boolean safe(ServerLevel level,BlockPos center) {
        if(center.getY()+5>=level.getMaxBuildHeight()) return false;
        for(var b:BlockPos.betweenClosed(center.offset(-2,0,-2),center.offset(2,0,2))) {
            if(!level.getWorldBorder().isWithinBounds(b)) return false;
            var floor=level.getBlockState(b.below());
            if(!floor.is(BlockTags.DIRT) && !floor.is(BlockTags.SAND) && !floor.is(BlockTags.BASE_STONE_OVERWORLD)
                    && !floor.is(BlockTags.TERRACOTTA) && !floor.is(Blocks.SNOW_BLOCK) && !floor.is(Blocks.GRAVEL)
                    || !floor.isFaceSturdy(level,b.below(),Direction.UP)) return false;
            for(int y=0;y<5;y++) {
                var state=level.getBlockState(b.above(y));
                if(!state.isAir() && (!state.canBeReplaced() || !state.getFluidState().isEmpty())) return false;
            }
        }
        return true;
    }

    /** A floor of its own on whatever is there, water included. */
    private static BlockPos raise(ServerLevel level,ChunkPos chunk) {
        var center=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,chunk.getMiddleBlockPosition(0));
        if(center.getY()+5>=level.getMaxBuildHeight()) center=center.atY(level.getMaxBuildHeight()-6);
        for(var b:BlockPos.betweenClosed(center.offset(-3,-1,-3),center.offset(3,-1,3)))
            level.setBlock(b,Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),2);
        return center;
    }

    static void place(ServerLevel level,DivineData d,BlockPos center) {
        for(var b:BlockPos.betweenClosed(center.offset(-2,0,-2),center.offset(2,4,2)))
            if(!level.getBlockState(b).isAir()) level.setBlock(b,Blocks.AIR.defaultBlockState(),2);
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
            var foot=center.offset(x,0,z);
            if(Math.abs(x*z)==4) {
                for(int y=0;y<3;y++) level.setBlockAndUpdate(foot.above(y),
                        (y==1?Blocks.QUARTZ_PILLAR:Blocks.CHISELED_QUARTZ_BLOCK).defaultBlockState());
                level.setBlockAndUpdate(foot.above(3),Blocks.SEA_LANTERN.defaultBlockState());
                level.setBlockAndUpdate(foot.above(4),Blocks.AMETHYST_CLUSTER.defaultBlockState());
            } else if(x*x+z*z==1) level.setBlockAndUpdate(foot,Blocks.QUARTZ_SLAB.defaultBlockState());
            else if(x*x+z*z==5) level.setBlockAndUpdate(foot,Blocks.POLISHED_BLACKSTONE_BRICK_SLAB.defaultBlockState());
        }
        level.setBlockAndUpdate(center,Blocks.CRYING_OBSIDIAN.defaultBlockState());
        d.shrine=center.immutable();
        d.setDirty();
    }

    /** Whether a block is part of the shrine, which survival players can't break. */
    static boolean part(DivineData d,BlockPos pos) {
        if(d.shrine==null) return false;
        var at=pos.subtract(d.shrine);
        return Math.abs(at.getX())<=2 && Math.abs(at.getZ())<=2 && at.getY()>=-1 && at.getY()<=4;
    }
}
