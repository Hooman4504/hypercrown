package com.hooman.wintersmp.honored;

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
        if(data.altar()!=null) {
            var altar=data.altar();
            var world=server.overworld();
            if(world.getBlockState(altar.above(22)).is(Blocks.LODESTONE)
                    && world.getBlockState(altar).getBlock() instanceof ForgingAltarBlock) {
                var state=DivineData.get(server);
                DivineShrine.connect(world,state,altar.above(22));
                if(!state.localWood) {
                    adaptCourt(world,altar.below(3),true);
                    state.localWood=true;
                    state.setDirty();
                }
                if(!state.courtRestyled) {
                    upgradeCourt(world,altar);
                    state.courtRestyled=true;
                    state.setDirty();
                }
            }
            var old=altar.offset(-3,-2,6);
            var dest=altar.offset(-2,22,0);
            if(world.getBlockState(altar.above(22)).is(Blocks.LODESTONE)
                    && world.getBlockEntity(old) instanceof LecternBlockEntity lectern
                    && world.isEmptyBlock(dest)) {
                var book=lectern.getBook();
                if(book.isEmpty() || ItemStack.isSameItemSameComponents(book,chronicle())) {
                    placeBook(world,dest);
                    lectern.clearContent();
                    world.removeBlock(old,false);
                }
            }
            return;
        }
        if(data.altarPlaced() || !ForgingQuests.enabled()) return;
        ServerLevel level=server.overworld();
        level.getChunkAt(BlockPos.ZERO);
        BlockPos floor=surface(level,BlockPos.ZERO);
        int height=Math.min(floor.getY(),level.getMaxBuildHeight()-39);
        build(level,new BlockPos(0,height,0));
    }

    static String wood(String biome) {
        if(biome.contains("cherry")) return "cherry";
        if(biome.contains("birch") || biome.contains("meadow")) return "birch";
        if(biome.contains("jungle")) return "jungle";
        if(biome.contains("swamp")) return "mangrove";
        if(biome.contains("savanna") || biome.contains("desert") || biome.contains("badlands")) return "acacia";
        if(biome.contains("dark") || biome.contains("mushroom")) return "dark_oak";
        if(biome.matches(".*(taiga|snow|frozen|ice_|grove|peak|windswept|cold).*")) return "spruce";
        return "oak";
    }

    private static void adaptCourt(ServerLevel level,BlockPos floor,boolean upgrade) {
        var template=level.getStructureManager().get(WinterSmp.id("pale_court")).orElseThrow();
        var registry=net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        String biome=level.getBiome(floor).unwrapKey().map(k->k.location().getPath()).orElse("forest");
        var species=wood(biome);
        Block ground=biome.contains("badlands")?Blocks.RED_SAND:
                biome.matches(".*(desert|beach).*")?Blocks.SAND:
                biome.matches(".*(snowy|frozen|ice_spikes).*")?Blocks.SNOW_BLOCK:
                biome.contains("mushroom")?Blocks.MYCELIUM:Blocks.GRASS_BLOCK;
        var origin=floor.offset(-16,0,-16);
        for(Block base:List.of(Blocks.OAK_LOG,Blocks.STRIPPED_OAK_LOG,Blocks.OAK_WOOD,
                Blocks.STRIPPED_OAK_WOOD,Blocks.OAK_STAIRS,Blocks.OAK_PLANKS,Blocks.BIRCH_WOOD,
                Blocks.CALCITE,Blocks.WHITE_CONCRETE,Blocks.QUARTZ_STAIRS,Blocks.WHITE_WOOL,Blocks.QUARTZ_PILLAR)) {
            String path=registry.getKey(base).getPath();
            var replacement=registry.get(ResourceLocation.withDefaultNamespace(path.replace("birch","oak").replace("oak",species)));
            for(var info:template.filterBlocks(origin,new StructurePlaceSettings(),base)) {
                var current=level.getBlockState(info.pos());
                // 1.21.1 read the original 1.21.4 pale oak palette as air.
                if(!current.is(base) && !(upgrade && current.isAir() && path.contains("oak"))) continue;
                int x=Math.abs(info.pos().getX()-floor.getX()), z=Math.abs(info.pos().getZ()-floor.getZ());
                if(info.pos().getY()==floor.getY() && x*x+z*z>=49) {
                    // Four three-wide approaches, a dark edging and a continuous local lawn.
                    int lane=Math.min(x,z), along=Math.max(x,z);
                    Block tile=ground;
                    if(lane==0) tile=along%5==0 ? Blocks.CHISELED_POLISHED_BLACKSTONE:Blocks.STONE_BRICKS;
                    if(lane==1) tile=Blocks.STONE_BRICKS;
                    if(lane==2) tile=along%5==0 ? Blocks.OCHRE_FROGLIGHT:Blocks.POLISHED_BLACKSTONE_BRICKS;
                    if(lane>2 && x*x+z*z<71) tile=Blocks.POLISHED_BLACKSTONE_BRICKS;
                    set(level,info.pos(),tile);
                } else if(path.contains("oak") || base==Blocks.BIRCH_WOOD)
                    level.setBlock(info.pos(),replacement.withPropertiesOf(info.state()),2);
            }
        }
    }

    static void upgradeCourt(ServerLevel level,BlockPos altar) {
        com.hooman.hypercrown.block.AltarStructure.upgradeCourt(level,altar);
        // Eight old starting pens. Never clear the stained glass in the tower.
        for(int side:new int[]{-13,13}) for(int offset:new int[]{-3,3})
            for(var center:List.of(altar.offset(side,-2,offset),altar.offset(offset,-2,side)))
                for(var dir:Direction.Plane.HORIZONTAL) {
                    var pos=center.relative(dir);
                    if(level.getBlockState(pos).is(Blocks.TINTED_GLASS)) level.removeBlock(pos,false);
                }
    }

    private static BlockPos surface(ServerLevel level,BlockPos pos) {
        var top=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos).below();
        while(top.getY()>level.getMinBuildHeight()+1 && level.getBlockState(top).is(net.minecraft.tags.BlockTags.LOGS))
            top=top.below();
        return top;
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
        boolean island=!level.getBlockState(floor).getFluidState().isEmpty();
        // Taper the courtyard into the local slope. Use the existing biome's surface.
        for(int x=-26;x<=26;x++) for(int z=-26;z<=26;z++) {
            double radius=Math.hypot(x,z);
            if(radius>=26) continue;
            var base=floor.offset(x,0,z);
            var natural=surface(level,base);
            var top=level.getBlockState(natural);
            if(!top.getFluidState().isEmpty() && (island || radius<=17)) {
                double angle=Math.atan2(z,x);
                double shore=23.5+Math.sin(angle*5)+.75*Math.cos(angle*9);
                if(radius>shore) continue;
                int bed=level.getHeight(Heightmap.Types.OCEAN_FLOOR,base.getX(),base.getZ());
                int beach=Math.max(floor.getY(),natural.getY());
                for(int fill=bed;fill<beach;fill++)
                    set(level,base.atY(fill),fill<beach-2?Blocks.STONE:Blocks.GRAVEL);
                set(level,base.atY(beach),radius>shore-3?Blocks.SAND:Blocks.STONE);
                continue;
            }
            double blend=Math.clamp((radius-17)/9,0,1);
            double weight=blend*blend*(3-2*blend);
            int y=(int)Math.round(floor.getY()+(natural.getY()-floor.getY())*weight);
            if(radius>17 && y==natural.getY()) continue;
            int ceiling=level.getHeight(Heightmap.Types.MOTION_BLOCKING,base.getX(),base.getZ());
            for(int clear=y+1;clear<ceiling;clear++) set(level,base.atY(clear),Blocks.AIR);
            for(int fill=natural.getY()+1;fill<y;fill++) set(level,base.atY(fill),Blocks.STONE);
            Block cover=top.is(Blocks.SAND) || top.is(Blocks.RED_SAND) || top.is(Blocks.SNOW_BLOCK)
                    || top.is(Blocks.STONE) ? top.getBlock() : Blocks.GRASS_BLOCK;
            if(!top.getFluidState().isEmpty()) cover=Blocks.STONE_BRICKS;
            set(level,base.atY(y),cover);
        }
        BlockPos corner=floor.offset(-16,0,-16);
        template.placeInWorld(level,corner,corner,new StructurePlaceSettings().setIgnoreEntities(true),level.random,2);
        adaptCourt(level,floor,false);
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
        placeBook(level,top.west(2));
        finishCourt(level,floor,altar,top);
    }

    private static void placeBook(ServerLevel level,BlockPos stand) {
        set(level,stand.below(),Blocks.CHISELED_POLISHED_BLACKSTONE);
        level.setBlock(stand,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,Direction.SOUTH)
                .setValue(LecternBlock.HAS_BOOK,true),2);
        if(level.getBlockEntity(stand) instanceof LecternBlockEntity book) book.setBook(chronicle());
    }

    private static void finishCourt(ServerLevel level,BlockPos floor,BlockPos altar,BlockPos top) {
        // The raised central altar occupies the first three blocks.
        level.setDefaultSpawnPos(floor.above(4),180f);
        var data=DivineData.get(level.getServer());
        data.localWood=true;
        data.courtRestyled=true;
        data.setDirty();
        DivineShrine.connect(level,data,top);
        WinterSmp.LOGGER.info("Pale Court at {} with upper shrine at {}",altar,top);
    }

    static void arrive(ServerPlayer player) {
        var level=player.server.overworld();
        if(player.level()!=level || player.getRespawnPosition()!=null) return;
        var altar=WeaponQuestData.get(player.server).altar();
        if(altar==null || altar.getX()!=0 || altar.getZ()!=0 || !altar.above().equals(level.getSharedSpawnPos())
                || !level.getBlockState(altar.above(22)).is(Blocks.LODESTONE)) return;
        var feet=altar.above();
        if(level.isEmptyBlock(feet) && level.isEmptyBlock(feet.above()) && !level.isEmptyBlock(altar))
            player.connection.teleport(.5,feet.getY(),.5,180,0);
    }

    static ItemStack chronicle() {
        ItemStack book=new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT,new WrittenBookContent(Filterable.passThrough("The Empty Throne"),
                "Keepers of the Crown",0,List.of(
                Filterable.passThrough(Component.literal("Kasen watched two banners rise beneath one Crown. Each swore to end the war. Each reached for the same throne.")),
                Filterable.passThrough(Component.literal("A mace may draw divine eyes. It promises no throne. A star guides the chosen to a shrine. Five trials measure the bearer.")),
                Filterable.passThrough(Component.literal("Surrender the old gem to awaken a new power. The shrine beside these pages answers to the chosen. One must walk alone."))),true));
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
        if(pos.equals(altar.offset(-2,22,0)) && p.level().getBlockState(pos).is(Blocks.LECTERN)) {
            if(p.level().getBlockEntity(pos) instanceof LecternBlockEntity lectern && lectern.getBook().isEmpty()) {
                lectern.setBook(chronicle());
                p.level().setBlockAndUpdate(pos,p.level().getBlockState(pos).setValue(LecternBlock.HAS_BOOK,true));
            }
            return false;
        }
        if(!(pos.equals(altar.above(22)) || pos.equals(altar.above(23))) || !atUpper(p,altar)) return false;
        var d=DivineData.get(p.server);
        if(d.phase==DivineData.Phase.OPEN && d.quests.containsKey(p.getUUID())) {
            if(p.isShiftKeyDown()) {
                var error=Trials.offer(p,d);
                if(error!=null) p.displayClientMessage(Honored.msg(error),true);
            } else Journal.act(p,0);
        } else if(!p.getUUID().equals(d.chosen) || !(d.live() || d.phase==DivineData.Phase.READY)) {
            p.sendSystemMessage(Component.literal(hint(p.getUUID(),p.server.overworld().getDayTime()/24000)).withColor(0xffda81));
        } else if(d.phase==DivineData.Phase.READY && p.isShiftKeyDown()) {
            String error=Honored.start(p,d);
            if(error!=null) p.sendSystemMessage(Honored.msg(error));
        } else Journal.act(p,0);
        return true;
    }
}
