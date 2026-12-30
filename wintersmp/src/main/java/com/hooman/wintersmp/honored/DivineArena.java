package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.WinterSmp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import java.util.UUID;
import static com.hooman.wintersmp.honored.Honored.*;

/** One private instance. Every enemy belongs to a particular attempt, not merely a named mob. */
final class DivineArena {
    private DivineArena() {}
    static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION,WinterSmp.id("divine_arena"));
    private static final BlockPos FLOOR = new BlockPos(0,80,0);
    private static final String GUARD = "winter_divine_guard";

    private static void build(ServerLevel level) {
        for (int x=-13;x<=13;x++) for (int z=-13;z<=13;z++) {
            int r = x*x+z*z;
            if (r>169) continue;
            BlockPos pos = FLOOR.offset(x,0,z);
            boolean line = x==0 || z==0 || Math.abs(x)==Math.abs(z) || r>=58 && r<=70;
            boolean lamp = (x%5==0 && z%5==0) || r>=121 && r<=132;
            boolean pillar = r>=133 && (x==0 || z==0 || Math.abs(x)==Math.abs(z));
            var floor = lamp ? Blocks.OCHRE_FROGLIGHT : r<15 ? Blocks.SMOOTH_QUARTZ : line ?
                    (r>=58 && r<=70 ? Blocks.GOLD_BLOCK : Blocks.GILDED_BLACKSTONE) : Blocks.POLISHED_BLACKSTONE_BRICKS;
            level.setBlock(pos,floor.defaultBlockState(),2);
            for (int y=1;y<=7;y++) {
                var block = y==7 ? (lamp || r>=27 && r<=32 ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.TINTED_GLASS)
                        : pillar ? (y==1 || y==6 ? Blocks.GOLD_BLOCK : y==4 ? Blocks.OCHRE_FROGLIGHT : Blocks.QUARTZ_PILLAR)
                        : r>=142 ? (y==1 || y==6 ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.RED_STAINED_GLASS)
                        : Blocks.AIR;
                level.setBlock(pos.above(y),block.defaultBlockState(),2);
            }
        }
    }

    static String enter(ServerPlayer p, DivineData d) {
        var level = p.server.getLevel(KEY);
        if (level == null || level.getDifficulty()==Difficulty.PEACEFUL) return "arena_off";
        if (d.fighter != null) return "arena_busy";
        clean(level);
        build(level);
        p.stopRiding();
        p.teleportTo(level,.5,81,6.5f,180,0);
        if (p.level() != level) return "arena_off";
        d.fighter = p.getUUID();
        d.wave = UUID.randomUUID();
        d.kills = 0;
        d.arenaDeadline = System.currentTimeMillis()+10*60000;
        d.setDirty();
        if (!spawn(p,d)) {
            reset(p.server,d,true);
            return "arena_off";
        }
        return null;
    }

    private static boolean spawn(ServerPlayer p, DivineData d) {
        ServerLevel level = p.serverLevel();
        int phase = d.kills == 6 ? 2 : d.kills == 5 ? 1 : 0;
        for (int i=0;i<(phase==0 ? 5 : 1);i++) {
            Zombie mob = new Zombie(level);
            mob.moveTo((phase==0 ? (i-2)*3 : 0)+.5,81,-4.5,0,0);
            mob.addTag(GUARD);
            mob.addTag(d.wave.toString());
            mob.setPersistenceRequired();
            mob.setCanPickUpLoot(false);
            mob.setCustomName(msg("guard."+phase));
            mob.setCustomNameVisible(true);
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(new int[]{20,55,85}[phase]);
            mob.setHealth(mob.getMaxHealth());
            mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.23+phase*.035);
            mob.getAttribute(Attributes.SCALE).setBaseValue(1+phase*.15);
            mob.setItemSlot(EquipmentSlot.HEAD,new ItemStack(phase==2 ? Items.GOLDEN_HELMET : Items.IRON_HELMET));
            mob.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(phase==0 ? Items.STONE_SWORD : phase==1 ? Items.IRON_AXE : Items.DIAMOND_SWORD));
            mob.setItemSlot(EquipmentSlot.CHEST,new ItemStack(phase==0 ? Items.CHAINMAIL_CHESTPLATE :
                    phase==1 ? Items.IRON_CHESTPLATE : Items.GOLDEN_CHESTPLATE));
            mob.setDropChance(EquipmentSlot.CHEST,0);
            mob.setDropChance(EquipmentSlot.HEAD,0);
            mob.setDropChance(EquipmentSlot.MAINHAND,0);
            if (!p.isCreative()) mob.setTarget(p);
            if (!level.addFreshEntity(mob)) return false;
        }
        return true;
    }

    static boolean guard(Entity e) { return e.level().dimension()==KEY && e.getTags().contains(GUARD); }

    static void killed(LivingEntity e, Entity killer, DivineData d) {
        if (d.wave==null || !e.getTags().contains(d.wave.toString())) return;
        if (!(killer instanceof ServerPlayer p) || !p.getUUID().equals(d.fighter) || p.level()!=e.level()) {
            reset(e.getServer(),d,true);
            return;
        }
        d.kills++;
        d.setDirty();
        if (d.kills==7) {
            Trials.complete(p,d,d.quests.get(d.fighter));
            reset(p.server,d,true);
        } else if (d.kills>=5 && !spawn(p,d)) reset(p.server,d,true);
    }

    private static void clean(ServerLevel level) {
        for (Zombie z : level.getEntitiesOfClass(Zombie.class,new AABB(FLOOR).inflate(32), DivineArena::guard)) z.discard();
    }

    static void reset(MinecraftServer server, DivineData d, boolean leave) {
        if (d.fighter==null) return;
        var p = server.getPlayerList().getPlayer(d.fighter);
        d.fighter = null;
        d.wave = null;
        d.kills = 0;
        d.setDirty();
        var arena = server.getLevel(KEY);
        if (arena!=null) clean(arena);
        if (leave && p!=null && p.isAlive() && p.level().dimension()==KEY) exit(p,d);
    }

    static void exit(ServerPlayer p, DivineData d) {
        BlockPos dest = d.shrine!=null ? d.shrine : p.server.overworld().getSharedSpawnPos();
        if(p.server.overworld().getBlockState(dest).is(Blocks.LODESTONE)) dest=dest.south(2).below();
        p.teleportTo(p.server.overworld(),dest.getX()+.5,dest.getY()+1,dest.getZ()+.5,0,0);
        p.fallDistance = 0;
    }
}
