package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.WinterRegistries;
import com.hooman.wintersmp.WinterSmp;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import java.util.UUID;

/** Dev-only setup in the screenshot tool's temporary world. No gameplay command skips the trials. */
public final class DivineIntegration {
    private DivineIntegration() {}
    private static DivineData data(ServerPlayer p) {
        if (!"honored".equals(System.getProperty("hypercrown.uiShotsOnly")) || !p.server.isSingleplayer())
            throw new IllegalStateException("Screenshot fixture only");
        return DivineData.get(p.server);
    }

    public static void visit(ServerPlayer p) {
        var d=data(p);
        DivineShrine.find(p.serverLevel(),d);
        var b=d.shrine;
        var q=new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY);
        d.quests.put(p.getUUID(),q);
        p.getInventory().setItem(0,Trials.token(q,0));
        p.getInventory().setItem(1,new ItemStack(net.minecraft.world.item.Items.GOLD_INGOT,8));
        p.connection.teleport(b.getX()+.5,b.getY()+1.5,b.getZ()+8.5,180,12);
    }

    public static void enter(ServerPlayer p) {
        var d=data(p);
        p.server.setDifficulty(Difficulty.NORMAL,true);
        d.shrine=p.blockPosition().below();
        var q=new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY);
        q.trials=2;
        d.quests.put(p.getUUID(),q);
        p.getInventory().setItem(1,Trials.token(q,0));
        Journal.act(p,4);
        if (p.level().dimension()!=DivineArena.KEY) throw new IllegalStateException("Journal arena entry failed");
        p.connection.teleport(.5,82.5,5.5,180,15);
    }

    public static void wave(ServerPlayer p) {
        data(p);
        var mobs=p.serverLevel().getEntitiesOfClass(Zombie.class,p.getBoundingBox().inflate(32),
                z -> DivineArena.guard(z) && z.isAlive());
        if (mobs.isEmpty()) throw new IllegalStateException("No arena enemies");
        WinterSmp.LOGGER.info("Divine trial, {} enemies",mobs.size());
        for (var mob:mobs) mob.hurt(p.damageSources().playerAttack(p),500);
    }

    public static void ready(ServerPlayer p) {
        var d=data(p);
        var q=d.quests.get(p.getUUID());
        if (p.level().dimension()!=Level.OVERWORLD || q.trials!=3 || d.fighter!=null)
            throw new IllegalStateException("Arena return failed");
        d.chosen=p.getUUID();
        d.phase=DivineData.Phase.READY;
        q.trials=5;
        var inv=p.getInventory();
        inv.armor.set(0,new ItemStack(net.minecraft.world.item.Items.NETHERITE_BOOTS));
        inv.armor.set(1,new ItemStack(net.minecraft.world.item.Items.NETHERITE_LEGGINGS));
        inv.armor.set(2,new ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE));
        inv.armor.set(3,new ItemStack(net.minecraft.world.item.Items.NETHERITE_HELMET));
        String error=Honored.start(p,d);
        if (error!=null) throw new IllegalStateException("Starting awakening: "+error);
        WinterSmp.LOGGER.info("Arena cleared, altar ceremony started");
    }

    public static void cue(ServerPlayer p,int tick) {
        var d=data(p);
        d.tick=tick;
        Honored.sync(d,tick);
    }

    public static void check(ServerPlayer p) {
        var d=data(p);
        if (d.phase!=DivineData.Phase.HUNT || !p.getMainHandItem().is(WinterRegistries.MANDATE.get()))
            throw new IllegalStateException("Awakening did not complete");
        WinterSmp.LOGGER.info("Honored One hunt started with Heaven's Mandate");
    }
}
