package com.hooman.wintersmp.auction;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import java.util.LinkedHashMap;
import java.util.Map;

/** Built entirely in air. The same plan is used to remove only our blocks after a restart. */
final class SkyCourt {
    private final Map<BlockPos,Block> plan=new LinkedHashMap<>();
    private final BlockPos floor;
    private void at(int x,int y,int z,Block block) { plan.put(floor.offset(x,y,z),block); }

    SkyCourt(BlockPos floor) {
        this.floor=floor;
        for(int x=-14;x<=14;x++) for(int z=-14;z<=14;z++) {
            int a=Math.abs(x), b=Math.abs(z);
            double r=Math.hypot(x,z);
            if(r>14.5) continue;
            int depth=(int)((14.5-r)*.53)+Math.floorMod(x*17+z*7,3);
            for(int i=1;i<=depth;i++) at(x,-i,z,i==1?Blocks.DEEPSLATE_BRICKS:
                    (x+z+i)%3==0?Blocks.BASALT:Blocks.COBBLED_DEEPSLATE);
            Block tile=Blocks.POLISHED_TUFF;
            if(r>12) tile=Blocks.DEEPSLATE_TILES;
            if(r>=11.6 && r<=12.3 || r>=3.7 && r<=4.3) tile=Blocks.CUT_COPPER;
            if(r<3.7) tile=Blocks.SMOOTH_QUARTZ;
            if(z>=3 && z<=12 && a<=2) tile=a==2?Blocks.STRIPPED_DARK_OAK_WOOD:Blocks.RED_WOOL;
            if(a>=6 && a<=10 && b<=3) tile=x<0?Blocks.RED_CONCRETE:Blocks.BLUE_CONCRETE;
            if(a+b<=2) tile=a+b==2?Blocks.GOLD_BLOCK:Blocks.OCHRE_FROGLIGHT;
            at(x,0,z,tile);
            if(r>=13.35) at(x,1,z,Blocks.POLISHED_DEEPSLATE);
        }
        // Raised benches, matching lecterns and two bidding pads on each side.
        for(int side:new int[]{-1,1}) {
            for(int x=4;x<=8;x++) for(int z:new int[]{6,9}) {
                if(x==8 && z==9) continue;
                at(side*x,1,z,Blocks.DARK_OAK_PLANKS);
                at(side*x,1,z+1,Blocks.STRIPPED_DARK_OAK_WOOD);
                at(side*x,2,z+1,Blocks.DARK_OAK_SLAB);
            }
            for(int z=-2;z<=2;z++) {
                at(6*side,1,z,Blocks.POLISHED_BLACKSTONE_BRICKS);
                if(z==-2) at(6*side,2,z,Blocks.OCHRE_FROGLIGHT);
            }
            at(6*side,1,0,Blocks.GOLD_BLOCK);
            at(6*side,1,2,Blocks.EMERALD_BLOCK);
            for(int[] pair:new int[][]{{11,5},{11,-5},{5,-11},{5,11}}) {
                int x=side*pair[0],z=pair[1];
                for(int y=1;y<=7;y++) at(x,y,z,y==1||y==6?Blocks.CHISELED_DEEPSLATE:y==7?Blocks.OCHRE_FROGLIGHT:Blocks.QUARTZ_PILLAR);
                for(int y=3;y<=6;y++) at(x-side,y,z,side<0?Blocks.RED_WOOL:Blocks.BLUE_WOOL);
                at(x-side,2,z,Blocks.GOLD_BLOCK);
            }
        }
        for(int x=-5;x<=5;x++) {
            at(x,7,-11,Blocks.DEEPSLATE_TILES);
            at(x,8,-11,Blocks.POLISHED_BLACKSTONE_SLAB);
            if(Math.abs(x)<=3) {
                at(x,9,-11,Blocks.GOLD_BLOCK);
                if(x%2==0) at(x,10,-11,Blocks.GOLD_BLOCK);
                if(x==0) at(x,11,-11,Blocks.OCHRE_FROGLIGHT);
            }
        }
    }

    boolean clear(ServerLevel level) {
        if(floor.getY()+12>=level.getMaxBuildHeight() || floor.getY()-10<=level.getMinBuildHeight()) return false;
        for(var p:BlockPos.betweenClosed(floor.offset(-14,-10,-14),floor.offset(14,12,14)))
            if(!level.isEmptyBlock(p) || !level.getWorldBorder().isWithinBounds(p)) return false;
        return true;
    }

    void place(ServerLevel level) {
        plan.forEach((pos,block)->level.setBlock(pos,block.defaultBlockState(),2));
    }

    void remove(ServerLevel level) {
        plan.forEach((pos,block)->{
            if(level.getBlockState(pos).is(block)) level.setBlock(pos,Blocks.AIR.defaultBlockState(),2);
        });
    }
}
