package com.hooman.wintersmp.honored;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

final class DivineShrine {
    private DivineShrine() {}

    static void find(ServerLevel level,DivineData d) {
        if(d.shrine!=null) return;
        var spawn=level.getSharedSpawnPos();
        for(int radius=28;radius<=64;radius+=6) for(int i=0;i<48;i++) {
            double angle=i*Math.PI/24;
            var b=spawn.offset((int)(radius*Math.cos(angle)),0,(int)(radius*Math.sin(angle)));
            if(!level.hasChunkAt(b)) continue;
            var center=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,b);
            if(!safe(level,center)) continue;
            place(level,d,center);
            return;
        }
    }

    /** Only on first court generation. Dense pale oak forests rarely have a flat, empty 5x5 clearing. */
    static void prepare(ServerLevel level,DivineData d) {
        find(level,d);
        if(d.shrine!=null) return;
        var spawn=level.getSharedSpawnPos();
        for(int i=0;i<16;i++) {
            double angle=i*Math.PI/8;
            var b=spawn.offset((int)(42*Math.cos(angle)),0,(int)(42*Math.sin(angle)));
            if(!level.getWorldBorder().isWithinBounds(b)) continue;
            level.getChunkAt(b);
            var floor=level.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR,b).below();
            while(floor.getY()>level.getMinBuildHeight()+1 &&
                    (level.getBlockState(floor).is(net.minecraft.tags.BlockTags.LOGS)
                    || level.getBlockState(floor).is(net.minecraft.tags.BlockTags.LEAVES))) floor=floor.below();
            if(!level.getBlockState(floor).is(net.minecraft.tags.BlockTags.DIRT)
                    || floor.getY()+7>=level.getMaxBuildHeight()) continue;
            boolean clear=true;
            for(var pos:BlockPos.betweenClosed(floor.offset(-2,-1,-2),floor.offset(2,5,2))) {
                if(!level.getWorldBorder().isWithinBounds(pos) || !level.getFluidState(pos).isEmpty()
                        || level.getBlockEntity(pos)!=null || (pos.getY()<floor.getY() && level.isEmptyBlock(pos))) {
                    clear=false;
                    break;
                }
            }
            if(!clear) continue;
            for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
                var foot=floor.offset(x,0,z);
                level.setBlock(foot,Blocks.GRASS_BLOCK.defaultBlockState(),2);
                for(int y=1;y<=5;y++) level.setBlock(foot.above(y),Blocks.AIR.defaultBlockState(),2);
            }
            place(level,d,floor.above());
            return;
        }
    }

    private static void place(ServerLevel level,DivineData d,BlockPos center) {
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

    private static boolean safe(ServerLevel level,BlockPos center) {
        if(center.getY()+5>=level.getMaxBuildHeight()) return false;
        for(var b:BlockPos.betweenClosed(center.offset(-2,0,-2),center.offset(2,0,2))) {
            if(!level.hasChunkAt(b) || !level.getWorldBorder().isWithinBounds(b)) return false;
            var floor=level.getBlockState(b.below());
            if(!floor.is(Blocks.GRASS_BLOCK) && !floor.is(Blocks.STONE) && !floor.is(Blocks.SAND)
                    && !floor.is(Blocks.DIRT) && !floor.is(Blocks.SNOW_BLOCK)) return false;
            for(int y=0;y<5;y++) if(!level.isEmptyBlock(b.above(y))) return false;
        }
        return true;
    }
}
