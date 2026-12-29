package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.block.AltarStructure;
import com.hooman.hypercrown.block.ForgingAltarBlock;
import com.hooman.hypercrown.quest.ForgingQuests;
import com.hooman.hypercrown.quest.WeaponQuestData;
import com.hooman.wintersmp.WinterSmp;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import java.util.List;

@EventBusSubscriber(modid=WinterSmp.MODID)
public final class CrownSpawn {
    private CrownSpawn() {}
    private static final String[] HINTS={
        "This path leads away from those beside you.",
        "A heavy weapon waits where trials lie.",
        "To rise, surrender what you hold dear.",
        "Only one may walk this path.",
        "The divine is not freely given.",
        "What is lost opens the way."
    };

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void freshWorld(ServerStartedEvent event) {
        if(net.neoforged.neoforge.gametest.GameTestHooks.isGametestServer()) return;
        var server=event.getServer();
        var data=WeaponQuestData.get(server);
        if(data.altarPlaced() || data.altar()!=null || !ForgingQuests.enabled()) return;
        ServerLevel level=server.overworld();
        if(!net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(
                ResourceLocation.withDefaultNamespace("pale_oak_log"))) return;
        var garden=ResourceLocation.withDefaultNamespace("pale_garden");
        var match=level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes().stream().noneMatch(b->b.is(garden)) ? null : level.findClosestBiome3d(b->b.is(garden),new BlockPos(0,95,0),4096,32,64);
        // A biome search can return a distant, ungenerated chunk. Height queries there
        // report the minimum build height until the terrain is actually available.
        if(match!=null) level.getChunkAt(match.getFirst());
        BlockPos floor=match==null?AltarStructure.findSite(level):
                level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,match.getFirst()).below();
        if(floor.getY()<level.getMinBuildHeight()) return;
        while(floor.getY()>level.getMinBuildHeight()+1 && (level.getBlockState(floor).is(net.minecraft.tags.BlockTags.LOGS)
                || level.getBlockState(floor).canBeReplaced())) floor=floor.below();
        if(floor.getY()+38>=level.getMaxBuildHeight() || !level.getWorldBorder().isWithinBounds(floor)) return;
        build(level,floor);
    }

    private static void set(ServerLevel level,BlockPos pos,Block block) {
        level.setBlock(pos,block.defaultBlockState(),2);
    }

    // Adapted from Trex.x's Spawn for hunger games on Abfielder, supplied as a Litematic.
    static void build(ServerLevel level,BlockPos floor) {
        // Include the tree border in the heightmap reads, even across chunk boundaries.
        for(int x=(floor.getX()-26)>>4;x<=((floor.getX()+26)>>4);x++)
            for(int z=(floor.getZ()-26)>>4;z<=((floor.getZ()+26)>>4);z++)
                level.getChunk(x,z);
        var template=level.getStructureManager().get(WinterSmp.id("pale_court")).orElseThrow();
        for(int x=-16;x<=16;x++) for(int z=-16;z<=16;z++) {
            if(Math.hypot(x,z)>17) continue;
            var ground=floor.offset(x,0,z);
            int surface=level.getHeight(Heightmap.Types.MOTION_BLOCKING,x+floor.getX(),z+floor.getZ());
            for(int y=ground.getY()+1;y<Math.min(surface,ground.getY()+37);y++)
                set(level,ground.atY(y),Blocks.AIR);
            for(int y=surface;y<ground.getY();y++)
                set(level,ground.atY(y),y<ground.getY()-2?Blocks.STONE:Blocks.DIRT);
            set(level,ground,Blocks.GRASS_BLOCK);
        }
        plantBorder(level,floor);
        BlockPos corner=floor.offset(-16,0,-16);
        template.placeInWorld(level,corner,corner,new StructurePlaceSettings().setIgnoreEntities(true),level.random,2);
        var altar=ForgingAltarBlock.relocate(level.getServer(),floor);
        for(int x=-7;x<=7;x++) for(int z=-7;z<=7;z++) {
            double r=Math.hypot(x,z);
            if(r>=5.6 && r<6.6) set(level,floor.offset(x,0,z),
                    x==0 || z==0?Blocks.OCHRE_FROGLIGHT:Blocks.CHISELED_POLISHED_BLACKSTONE);
        }
        for(int sign:new int[]{-1,1}) {
            for(int z:new int[]{-1,1}) {
                var pillar=floor.offset(sign*6,1,z*5);
                set(level,pillar,Blocks.CHISELED_DEEPSLATE);
                set(level,pillar.above(),Blocks.QUARTZ_PILLAR);
                set(level,pillar.above(2),Blocks.OCHRE_FROGLIGHT);
            }
        }
        var top=altar.above(22);
        for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++) {
            var pos=top.offset(x,-1,z);
            int r=Math.abs(x)+Math.abs(z);
            set(level,pos,r==2?Blocks.GILDED_BLACKSTONE:r==3?Blocks.CALCITE:Blocks.POLISHED_BLACKSTONE_BRICKS);
            for(int y=1;y<=4;y++) set(level,pos.above(y),Blocks.AIR);
            if(Math.abs(x)==2 && Math.abs(z)==2) {
                set(level,pos.above(),Blocks.CHISELED_POLISHED_BLACKSTONE);
                set(level,pos.above(2),Blocks.END_ROD);
            }
        }
        set(level,top,Blocks.LODESTONE);
        set(level,top.above(),Blocks.AMETHYST_CLUSTER);
        for(int y=1;y<=24;y++) {
            var rung=floor.offset(5,y,-4);
            set(level,rung.north(),Blocks.CHISELED_POLISHED_BLACKSTONE);
            level.setBlock(rung,Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.SOUTH),2);
            set(level,rung.south(),Blocks.AIR);
        }
        for(int y=25;y<=27;y++) {
            set(level,floor.offset(5,y,-4),Blocks.AIR);
            set(level,floor.offset(5,y,-3),Blocks.AIR);
        }
        set(level,floor.offset(5,24,-3),Blocks.CALCITE);
        set(level,floor.offset(4,24,-3),Blocks.CALCITE);
        var stand=floor.offset(-3,1,6);
        set(level,stand.below(),Blocks.CHISELED_POLISHED_BLACKSTONE);
        level.setBlock(stand,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,Direction.SOUTH)
                .setValue(LecternBlock.HAS_BOOK,true),2);
        if(level.getBlockEntity(stand) instanceof LecternBlockEntity book) book.setBook(chronicle());
        // Face the entrance from the approach instead of centering the spawn radius on the roof.
        level.setDefaultSpawnPos(floor.offset(0,1,13),180f);
        DivineShrine.prepare(level,DivineData.get(level.getServer()));
        WinterSmp.LOGGER.info("Pale Court at {} with upper shrine at {}",altar,top);
    }

    private static void plantBorder(ServerLevel level,BlockPos floor) {
        var registry=net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        var log=registry.get(ResourceLocation.withDefaultNamespace("pale_oak_log"));
        var leaves=registry.get(ResourceLocation.withDefaultNamespace("pale_oak_leaves"));
        if(log==Blocks.AIR || !(leaves instanceof LeavesBlock)) return;
        var canopy=leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
        for(int i=0;i<24;i++) {
            if(i%6==0) continue;
            double a=Math.PI*i/12;
            int radius=20+i%3;
            var pos=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    floor.offset((int)Math.round(radius*Math.cos(a)),0,(int)Math.round(radius*Math.sin(a))));
            if(!level.getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.DIRT)) continue;
            int height=6+i%4;
            for(int y=0;y<height;y++) for(int x=0;x<=1;x++) for(int z=0;z<=1;z++) {
                var b=pos.offset(x,y,z);
                if(level.getBlockState(b).canBeReplaced()) set(level,b,log);
            }
            for(int y=-2;y<=1;y++) for(int x=-3;x<=4;x++) for(int z=-3;z<=4;z++) {
                var b=pos.offset(x,height+y,z);
                if(Math.hypot(x-.5,z-.5)<(y==1?2.7:4) && level.isEmptyBlock(b)) level.setBlock(b,canopy,2);
            }
        }
    }

    static ItemStack chronicle() {
        ItemStack book=new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT,new WrittenBookContent(Filterable.passThrough("The Empty Throne"),
                "Keepers of the Crown",0,List.of(
                Filterable.passThrough(Component.literal("Kasen watched two banners rise beneath one Crown. Each swore to end the war. Each reached for the same throne.")),
                Filterable.passThrough(Component.literal("A mace may draw divine eyes. It promises no throne. A star guides the chosen to a shrine. Five trials measure the bearer.")),
                Filterable.passThrough(Component.literal("Surrender the old gem to awaken a new power. Above the court, follow the pale stones behind the pillars. One must walk alone."))),true));
        return book;
    }

    static boolean atUpper(ServerPlayer p,BlockPos altar) {
        return altar.above(22).closerThan(p.blockPosition(),5) && p.level().getBlockState(altar.above(22)).is(Blocks.LODESTONE);
    }

    static String hint(java.util.UUID id,long day) {
        return HINTS[Math.floorMod((long)id.hashCode()+day,HINTS.length)];
    }

    static boolean interact(ServerPlayer p,BlockPos pos) {
        var altar=WeaponQuestData.get(p.server).altar();
        if(altar==null) return false;
        if(pos.equals(altar.offset(-3,-2,6)) && p.level().getBlockState(pos).is(Blocks.LECTERN)) {
            if(p.level().getBlockEntity(pos) instanceof LecternBlockEntity lectern && lectern.getBook().isEmpty()) {
                lectern.setBook(chronicle());
                p.level().setBlockAndUpdate(pos,p.level().getBlockState(pos).setValue(LecternBlock.HAS_BOOK,true));
            }
            return false;
        }
        if(!(pos.equals(altar.above(22)) || pos.equals(altar.above(23))) || !atUpper(p,altar)) return false;
        var d=DivineData.get(p.server);
        if(!p.getUUID().equals(d.chosen) || !(d.live() || d.phase==DivineData.Phase.READY)) {
            p.sendSystemMessage(Component.literal(hint(p.getUUID(),p.server.overworld().getDayTime()/24000)).withColor(0xffda81));
        } else if(d.phase==DivineData.Phase.READY && p.isShiftKeyDown()) {
            String error=Honored.start(p,d);
            if(error!=null) p.sendSystemMessage(Honored.msg(error));
        } else Journal.act(p,0);
        return true;
    }
}
