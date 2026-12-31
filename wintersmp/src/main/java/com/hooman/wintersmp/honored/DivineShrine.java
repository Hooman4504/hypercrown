package com.hooman.wintersmp.honored;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import com.hooman.hypercrown.quest.WeaponQuestData;

final class DivineShrine {
    private DivineShrine() {}

    static void find(ServerLevel level,DivineData d) {
        var altar=WeaponQuestData.get(level.getServer()).altar();
        if(altar!=null && altar.above(22).equals(d.shrine) && d.quests.isEmpty() && d.vow==null && d.phase==DivineData.Phase.OPEN) {
            d.shrine=null;
            d.setDirty();
        }
    }

    static void connect(ServerLevel level,DivineData d,BlockPos top) {
        if(top.equals(d.shrine) || !level.getBlockState(top).is(Blocks.LODESTONE)) return;
        if(d.shrine!=null) removeLegacy(level,d.shrine);
        d.shrine=top.immutable();
        d.setDirty();
    }

    // Only retire the exact generated footprint. Never clear the ground or surrounding builds.
    private static void removeLegacy(ServerLevel level,BlockPos center) {
        var shape=new java.util.LinkedHashMap<BlockPos,net.minecraft.world.level.block.Block>();
        shape.put(center,Blocks.CRYING_OBSIDIAN);
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
            var foot=center.offset(x,0,z);
            if(Math.abs(x*z)==4) {
                shape.put(foot.above(4),Blocks.AMETHYST_CLUSTER);
                shape.put(foot.above(3),Blocks.SEA_LANTERN);
                shape.put(foot.above(2),Blocks.CHISELED_QUARTZ_BLOCK);
                shape.put(foot.above(),Blocks.QUARTZ_PILLAR);
                shape.put(foot,Blocks.CHISELED_QUARTZ_BLOCK);
            } else if(x*x+z*z==1) shape.put(foot,Blocks.QUARTZ_SLAB);
            else if(x*x+z*z==5) shape.put(foot,Blocks.POLISHED_BLACKSTONE_BRICK_SLAB);
        }
        for(var e:shape.entrySet())
            if(!level.getBlockState(e.getKey()).equals(e.getValue().defaultBlockState())) return;
        for(var pos:shape.keySet()) level.removeBlock(pos,false);
    }
}
