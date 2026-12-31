package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.block.AltarStructure;
import com.hooman.hypercrown.block.ForgingAltarBlock;
import com.hooman.hypercrown.block.ForgingAltarBlockEntity;
import com.hooman.hypercrown.item.CatastropheGemItem;
import com.hooman.hypercrown.quest.AltarProtection;
import com.hooman.hypercrown.quest.ForgingQuests;
import com.hooman.hypercrown.quest.WeaponQuestData;
import com.hooman.wintersmp.WinterConfig;
import com.hooman.wintersmp.WinterSmp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The ruin round the Forging Altar: a stone rotunda, half fallen in, whose ten columns stand behind the altar's ten
 * pillars. Its blocks are a structure file ({@code altar_ruin}, made by {@code tools/structures/altar_ruin.py}); what the
 * file has at a place is what is protected there. While the altar is at work the columns wake, each in its gem's colour.
 *
 * <p>Positions are from the centre of the altar's base at ground level, three below the altar itself.</p>
 */
@EventBusSubscriber(modid=WinterSmp.MODID)
public final class AltarRuin {
    private AltarRuin() {}

    public static final double RADIUS = 13.6;
    private static final int HALF = 14, LOW = -9, HIGH = 23, COLUMNS = 10;
    /** From the altar: the stone at the heart of the hidden room, and the lectern beyond it. */
    static final BlockPos HEART = new BlockPos(0,-10,0), LECTERN = new BlockPos(0,-10,3);
    /** The file's blocks (its air too: the hidden room's), by position. Read once; the file is part of the mod. */
    private static @Nullable Map<BlockPos,BlockState> blocks;
    /** How many columns were last lit, or -1 if that isn't known (a new start, or part of it wasn't loaded). */
    private static int awake = -1;

    /** Before Hypercrown builds the altar by itself. */
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void freshWorld(ServerStartedEvent event) {
        awake=-1;
        blocks=null;
        var server=event.getServer();
        if(net.neoforged.neoforge.gametest.GameTestHooks.isGametestServer()) return;
        var data=WeaponQuestData.get(server);
        if(data.altar()!=null && stands(server.overworld(),data.altar()))
            com.hooman.hypercrown.block.AltarStructure.upgradeCourt(server.overworld(),data.altar());
        if(data.altarPlaced() || data.altar()!=null || !ForgingQuests.enabled()) return;
        var level=server.overworld();
        var site=findSite(level);
        // Leave room below the floor for the heart chamber, even on superflat.
        int y=Math.clamp(site.getY(),level.getMinBuildHeight()-LOW+1,level.getMaxBuildHeight()-HIGH-1);
        ForgingAltarBlock.relocate(server,site.atY(y));
        String error=build(level);
        if(error!=null) WinterSmp.LOGGER.warn("No ruin round the Forging Altar: {}",Component.translatable("divine.wintersmp."+error).getString());
    }

    /** Protects the ruin as the altar is. Called once, during setup. */
    public static void protect() {
        AltarProtection.extend(new AltarProtection.Surroundings() {
            @Override public boolean isPart(ServerLevel level,BlockPos altar,BlockPos pos) {
                if(!stands(level,altar) || !near(altar,pos)) return false;
                var state=blocks(level).get(pos.subtract(base(altar)));
                return state!=null && !state.isAir();
            }
            @Override public boolean inZone(ServerLevel level,BlockPos altar,BlockPos pos) {
                if(!stands(level,altar) || !near(altar,pos)) return false;
                var at=pos.subtract(base(altar));
                return at.getY()>=1 && Math.hypot(at.getX(),at.getZ())<=RADIUS || blocks(level).containsKey(at);
            }
        });
    }

    /** Whether the ruin is round the altar at {@code altar} (an altar moved away leaves it behind, no longer protected). */
    static boolean stands(ServerLevel level,BlockPos altar) {
        return altar.equals(DivineData.get(level.getServer()).ruin);
    }

    private static boolean near(BlockPos altar,BlockPos pos) {
        int y=pos.getY()-altar.getY()+3;
        return Math.abs(pos.getX()-altar.getX())<=HALF && Math.abs(pos.getZ()-altar.getZ())<=HALF && y>=LOW && y<=HIGH;
    }

    private static BlockPos base(BlockPos altar) { return altar.below(3); }

    private static Map<BlockPos,BlockState> blocks(ServerLevel level) {
        if(blocks!=null) return blocks;
        var tag=template(level).save(new CompoundTag());
        var names=level.holderLookup(net.minecraft.core.registries.Registries.BLOCK);
        var palette=tag.getList("palette",Tag.TAG_COMPOUND).stream().map(t->NbtUtils.readBlockState(names,(CompoundTag)t)).toList();
        var read=new HashMap<BlockPos,BlockState>();
        for(var t:tag.getList("blocks",Tag.TAG_COMPOUND)) {
            var one=(CompoundTag)t;
            var pos=one.getList("pos",Tag.TAG_INT);
            read.put(new BlockPos(pos.getInt(0)-HALF,pos.getInt(1)+LOW,pos.getInt(2)-HALF),palette.get(one.getInt("state")));
        }
        return blocks=read;
    }

    private static net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate template(ServerLevel level) {
        return level.getStructureManager().get(WinterSmp.id("altar_ruin")).orElseThrow();
    }

    // ------------------------------------------------------------------ building

    /** Builds the ruin round the world's altar, which stays as it is. Null if done, else why not. */
    static @Nullable String build(ServerLevel level) {
        var altar=WeaponQuestData.get(level.getServer()).altar();
        if(altar==null) return "ruin.no_altar";
        var data=DivineData.get(level.getServer());
        if(level.getBlockEntity(altar) instanceof ForgingAltarBlockEntity be && be.busy() || data.phase==DivineData.Phase.CEREMONY) return "ruin.busy";
        var floor=base(altar);
        if(floor.getY()+HIGH>=level.getMaxBuildHeight() || floor.getY()+LOW<=level.getMinBuildHeight()) return "ruin.no_room";
        for(int x=(floor.getX()-24)>>4;x<=(floor.getX()+24)>>4;x++)
            for(int z=(floor.getZ()-24)>>4;z<=(floor.getZ()+24)>>4;z++) level.getChunk(x,z);
        ground(level,floor);
        var corner=floor.offset(-HALF,LOW,-HALF);
        // Placed as it is in the file: nothing there needs its neighbours' say, and strands would sprout new tips.
        template(level).placeInWorld(level,corner,corner,new StructurePlaceSettings().setKnownShape(true),level.random,2);
        var stand=altar.offset(LECTERN);
        shelve(level,stand);
        data.ruin=altar.immutable();
        data.setDirty();
        awake=-1;
        // Outside, looking in at the entrance, and clear of the dome (players appear on the highest block near the spot).
        level.setDefaultSpawnPos(approach(level,floor),180f);
        WinterSmp.LOGGER.info("Built the ruin round the Forging Altar at {}",altar.toShortString());
        return null;
    }

    /** Dry land outside to arrive on, as near to straight out from the entrance as there is; on an islet, the entrance itself. */
    private static BlockPos approach(ServerLevel level,BlockPos floor) {
        for(int turn=0;turn<=180;turn+=15) for(int side:new int[]{1,-1}) {
            double angle=Math.toRadians(90+turn*side);
            var top=land(level,floor.offset((int)Math.round(Math.cos(angle)*24),0,(int)Math.round(Math.sin(angle)*24)));
            if(level.getFluidState(top.above()).isEmpty() && Math.abs(top.getY()-floor.getY())<=8) return top.above();
        }
        return floor.offset(0,1,12);
    }

    /** Levels the ground under the ruin and eases the land round it up or down to meet it, a block a step. */
    private static void ground(ServerLevel level,BlockPos floor) {
        for(int x=-22;x<=22;x++) for(int z=-22;z<=22;z++) {
            double r=Math.hypot(x,z);
            if(r<=5.5 || r>22) continue; // The altar's platform sees to its own.
            var column=floor.offset(x,0,z);
            var top=land(level,column);
            var skin=level.getBlockState(top);
            if(!skin.is(BlockTags.DIRT) && !skin.is(BlockTags.SAND) && !skin.is(BlockTags.BASE_STONE_OVERWORLD)) skin=Blocks.GRASS_BLOCK.defaultBlockState();
            int give=r<=14.5?0:(int)Math.ceil(r-14.5);
            int want=Math.clamp(top.getY(),floor.getY()-give,floor.getY()+give);
            boolean wet=!level.getFluidState(top.above()).isEmpty();
            if(want<top.getY() || give==0) {
                // Cut down to the level, and take what grew there with it.
                int high=Math.max(level.getHeight(Heightmap.Types.WORLD_SURFACE,column.getX(),column.getZ()),want+1);
                for(int y=high;y>want;y--) {
                    var at=column.atY(y);
                    if(!level.getBlockState(at).isAir()) level.setBlock(at,Blocks.AIR.defaultBlockState(),2);
                }
            } else if(wet && r>16) continue; // Leave the water's edge alone, past the footings.
            for(int y=top.getY()+1;y<want;y++)
                level.setBlock(column.atY(y),(y<want-3?Blocks.STONE:Blocks.DIRT).defaultBlockState(),2);
            if(want!=top.getY()) level.setBlock(column.atY(want),skin,2);
        }
    }

    /** The highest block of the land itself here: under any trees, plants, snow and water. */
    private static BlockPos land(ServerLevel level,BlockPos column) {
        var at=new BlockPos.MutableBlockPos(column.getX(),level.getHeight(Heightmap.Types.WORLD_SURFACE,column.getX(),column.getZ())-1,column.getZ());
        while(at.getY()>level.getMinBuildHeight()+1) {
            var state=level.getBlockState(at);
            if(!state.canBeReplaced() && state.getFluidState().isEmpty() && state.isCollisionShapeFullBlock(level,at)
                    && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !state.is(Blocks.BROWN_MUSHROOM_BLOCK)
                    && !state.is(Blocks.RED_MUSHROOM_BLOCK) && !state.is(Blocks.MUSHROOM_STEM) && !state.is(Blocks.BEE_NEST)) break;
            at.move(0,-1,0);
        }
        return at.immutable();
    }

    /**
     * The nearest dry, fairly level land to (0, 0) that the whole ruin fits on, looking outwards every 8 blocks to 192,
     * less strict the further out; where there is none, wherever the altar alone would go.
     */
    private static BlockPos findSite(ServerLevel level) {
        for(int ring=0;ring<=24;ring++) for(int i=-ring;i<=ring;i++) for(int j=-ring;j<=ring;j++) {
            if(Math.max(Math.abs(i),Math.abs(j))!=ring) continue;
            var site=site(level,i*8,j*8,5+ring/4);
            if(site!=null) return site;
        }
        return AltarStructure.findSite(level);
    }

    private static @Nullable BlockPos site(ServerLevel level,int x,int z,int spread) {
        var heights=new java.util.ArrayList<Integer>();
        int low=Integer.MAX_VALUE, high=Integer.MIN_VALUE;
        for(int dx=-14;dx<=14;dx+=4) for(int dz=-14;dz<=14;dz+=4) {
            if(Math.hypot(dx,dz)>15) continue;
            var column=new BlockPos(x+dx,0,z+dz);
            level.getChunk(column.getX()>>4,column.getZ()>>4);
            var top=land(level,column);
            if(!level.getFluidState(top.above()).isEmpty() || !level.getWorldBorder().isWithinBounds(top)) return null;
            low=Math.min(low,top.getY());
            high=Math.max(high,top.getY());
            if(high-low>spread) return null;
            heights.add(top.getY());
        }
        heights.sort(null);
        for(int out=18;out<=26;out+=4) { // The way in, from the south.
            var column=new BlockPos(x,0,z+out);
            level.getChunk(column.getX()>>4,column.getZ()>>4);
            var top=land(level,column);
            if(!level.getFluidState(top.above()).isEmpty() || Math.abs(top.getY()-heights.get(heights.size()/2))>spread+2) return null;
        }
        return new BlockPos(x,heights.get(heights.size()/2),z);
    }

    // ------------------------------------------------------------------ waking

    /** How many columns should be lit: with the altar's pillars in a ritual, and one by one while a ceremony gathers. */
    private static int wanted(ServerLevel level,BlockPos altar,DivineData d) {
        if(d.phase==DivineData.Phase.CEREMONY) return Math.min(COLUMNS,d.tick*COLUMNS/Manifestation.GATHER+1);
        return level.getBlockEntity(altar) instanceof ForgingAltarBlockEntity be && be.busy()
                ? ForgingAltarBlockEntity.litBraziers(be.ticks()) : 0;
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        var server=event.getServer();
        if(server.getTickCount()%5!=0) return;
        var d=DivineData.get(server);
        var level=server.overworld();
        if(d.ruin==null || !d.ruin.equals(WeaponQuestData.get(server).altar()) || !level.isLoaded(d.ruin)) return;
        int want=wanted(level,d.ruin,d);
        if(want!=awake && light(level,d.ruin,want)) awake=want;
        for(int i=0;i<want;i++) {
            var at=Vec3.atCenterOf(base(d.ruin).offset(column(i))).add(0,2+(server.getTickCount()/5+i*3)%10,0);
            level.sendParticles(dust(i),at.x,at.y,at.z,4,.8,.6,.8,0);
        }
    }

    /** Lights the first {@code count} columns and darkens the rest. False if some of them aren't loaded. */
    static boolean light(ServerLevel level,BlockPos altar,int count) {
        var base=base(altar);
        for(int i=0;i<COLUMNS;i++) if(!level.isLoaded(base.offset(column(i)))) return false;
        for(var one:blocks(level).entrySet()) {
            if(!one.getValue().is(Blocks.CHISELED_TUFF)) continue;
            var at=one.getKey();
            int i=Math.floorMod(Math.round(Math.toDegrees(Math.atan2(at.getZ(),at.getX()))/(360/COLUMNS)),COLUMNS);
            boolean lit=i<count;
            var core=column(i).atY(at.getY());
            level.setBlock(base.offset(core),lit?Blocks.SEA_LANTERN.defaultBlockState():blocks(level).get(core),3);
            level.setBlock(base.offset(at),lit?glass(AltarStructure.color(i)).defaultBlockState():one.getValue(),3);
        }
        if(count>Math.max(0,awake)) {
            var at=base.offset(column(count-1)).above(5);
            level.playSound(null,at,SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,1.2f,.7f+count*.06f);
        } else if(count==0 && awake>0) level.playSound(null,altar,SoundEvents.BEACON_DEACTIVATE,SoundSource.BLOCKS,2,.7f);
        return true;
    }

    /** The foot of the i-th column, which stands behind the i-th gem's pillar. */
    static BlockPos column(int i) {
        double angle=Math.toRadians(i*360./COLUMNS);
        return new BlockPos((int)Math.round(Math.cos(angle)*10),0,(int)Math.round(Math.sin(angle)*10));
    }

    private static DustParticleOptions dust(int i) {
        int c=AltarStructure.color(i);
        return new DustParticleOptions(new Vector3f((c>>16&255)/255f,(c>>8&255)/255f,(c&255)/255f),1.6f);
    }

    /** The stained glass nearest a colour. */
    private static Block glass(int color) {
        DyeColor best=DyeColor.WHITE;
        int least=Integer.MAX_VALUE;
        for(var dye:DyeColor.values()) {
            int c=dye.getTextureDiffuseColor(), r=(c>>16&255)-(color>>16&255), g=(c>>8&255)-(color>>8&255), b=(c&255)-(color&255);
            int far=r*r+g*g+b*b;
            if(far<least) { least=far; best=dye; }
        }
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                net.minecraft.resources.ResourceLocation.withDefaultNamespace(best.getName()+"_stained_glass"));
    }

    // ------------------------------------------------------------------ the book and the hidden room

    /** The book's text, a page each. A page holds about 230 letters. */
    private static final String[] PAGES={
        "In the beginning, there was a realm belonging to The Host, and he found much joy in it. This realm soon became wearisome to him, though. He unmade it, and fashioned another from its remnants.",
        "When its pleasures faded, he began anew. Thus were realms made and lost, not from wrath, but from an ever-changing desire.",
        "Yet each realm the Host unmade left something behind. Its memories, its griefs and joys, and traces of all that lived within it had gathered in a place the Host couldn\u2019t see. With time, these remnants became the Divine Powers.",
        "Much later, a mortal learned of the powers and the Host\u2019s making and unmaking. He sought to bend the powers to his vision of perfection, but they resisted.",
        "By force, he bound their power into one instrument: the Hypercrown. Thus, he became known as THE CREATOR."
    };

    private static void shelve(ServerLevel level,BlockPos stand) {
        if(!(level.getBlockEntity(stand) instanceof LecternBlockEntity lectern)) return;
        // Also where an older version of the text stands.
        if(!ItemStack.isSameItemSameComponents(lectern.getBook(),chronicle())) lectern.setBook(chronicle());
        // Building the ruin again keeps the book but resets the block, which would then look empty.
        var state=level.getBlockState(stand);
        if(!state.getValue(LecternBlock.HAS_BOOK)) level.setBlockAndUpdate(stand,state.setValue(LecternBlock.HAS_BOOK,true));
    }

    static ItemStack chronicle() {
        ItemStack book=new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT,new WrittenBookContent(Filterable.passThrough("The Beginning"),
                "A Remnant",0,java.util.Arrays.stream(PAGES).map(page->Filterable.passThrough((Component)Component.literal(page))).toList(),true));
        return book;
    }

    /** Whether the player is in the hidden room, by its stone. */
    static boolean atHeart(ServerPlayer p,BlockPos altar) {
        return altar.offset(HEART).closerThan(p.blockPosition(),5) && p.level().getBlockState(altar.offset(HEART)).is(Blocks.LODESTONE);
    }

    /** What the stone says: the same to everyone, and one thing more to whoever carries a gem, whose power it calls to. */
    static List<String> speech(ServerPlayer p) {
        boolean gem=p.getInventory().contains(s->s.getItem() instanceof CatastropheGemItem);
        return gem?List.of("divine.wintersmp.stone.hum","divine.wintersmp.stone.pull"):List.of("divine.wintersmp.stone.hum");
    }

    static boolean interact(ServerPlayer p,BlockPos pos) {
        var altar=WeaponQuestData.get(p.server).altar();
        if(altar==null || !stands(p.serverLevel(),altar)) return false;
        if(pos.equals(altar.offset(LECTERN))) {
            shelve(p.serverLevel(),pos);
            return false;
        }
        var heart=altar.offset(HEART);
        if(!(pos.equals(heart) || pos.equals(heart.above())) || !atHeart(p,altar)) return false;
        var d=DivineData.get(p.server);
        if(p.getUUID().equals(d.chosen) && d.phase==DivineData.Phase.READY && p.isShiftKeyDown()) {
            String error=Honored.start(p,d);
            if(error!=null) p.sendSystemMessage(Honored.msg(error),true);
        } else if(p.connection!=null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p,new com.hooman.wintersmp.network.DivineSay(0,false,
                speech(p).stream().map(line->(Component)Component.translatable(line).withColor(0xffda81)).toList()));
        return true;
    }
}
