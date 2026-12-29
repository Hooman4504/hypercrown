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
        p.getInventory().setItem(0,Trials.token(q));
        p.getInventory().setItem(1,new ItemStack(net.minecraft.world.item.Items.GOLD_INGOT,8));
        p.connection.teleport(b.getX()+.5,b.getY()+1.5,b.getZ()+8.5,180,12);
    }

    public static void enter(ServerPlayer p) {
        var d=data(p);
        p.server.setDifficulty(Difficulty.NORMAL,true);
        d.shrine=p.blockPosition().below();
        d.quests.get(p.getUUID()).trials=2;
        p.getInventory().selected=2;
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
        checkGem(p);
        d.tick=tick;
        Honored.sync(d,tick);
    }

    public static void checkMoving(ServerPlayer p) {
        data(p);
        if(p.getInventory().countItem(WinterRegistries.DIVINITAS.get())!=0)
            throw new IllegalStateException("Gem duplicated during creative drag");
        WinterSmp.LOGGER.info("No duplicate during extended creative drag");
    }

    public static void checkGem(ServerPlayer p) {
        if(p.getInventory().countItem(WinterRegistries.DIVINITAS.get())!=1
                || Trials.gemSlot(p.getInventory(),data(p).quests.get(p.getUUID()))<0)
            throw new IllegalStateException("Expected one bound Divinitas");
    }

    public static void openKit(ServerPlayer p) {
        var d=data(p);
        var stack=p.getMainHandItem();
        stack.use(p.level(),p,net.minecraft.world.InteractionHand.MAIN_HAND);
        if(!(p.containerMenu instanceof net.minecraft.world.inventory.ChestMenu menu)
                || menu.getContainer()!=d.vault || !d.vault.getItem(4).is(net.minecraft.world.item.Items.NETHERITE_SWORD)
                || !d.vault.getItem(11).is(net.minecraft.world.item.Items.MAGENTA_SHULKER_BOX))
            throw new IllegalStateException("Solar Reliquary did not open with its nested kit");
        WinterSmp.LOGGER.info("Solar Reliquary opened with sword and nested kit");
    }

    public static void aim(ServerPlayer p) {
        var d=data(p);
        var inv=p.getInventory();
        var gem=inv.getItem(0);
        inv.setItem(0,ItemStack.EMPTY);
        inv.setItem(40,gem);
        var a=d.altar;
        p.connection.teleport(a.getX()+.5,a.getY()+2,a.getZ()+.5,0,0);
        p.setDeltaMovement(0,0,0);
        var zombie=new Zombie(p.serverLevel());
        zombie.setCustomName(net.minecraft.network.chat.Component.literal("Sunline test"));
        zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
        zombie.setNoGravity(true);
        zombie.moveTo(p.getX(),p.getY(),p.getZ()+7);
        p.serverLevel().addFreshEntity(zombie);
        if(!DivineMoves.equipped(p,d)) throw new IllegalStateException("Gem not equipped");
    }

    public static void checkMoves(ServerPlayer p) {
        var d=data(p);
        var zombie=p.serverLevel().getEntitiesOfClass(Zombie.class,p.getBoundingBox().inflate(12),z->z.hasCustomName() && z.getName().getString().equals("Sunline test")).getFirst();
        if(zombie.getZ()>=p.getZ()+6.95 || d.chainReady<=System.currentTimeMillis())
            throw new IllegalStateException("No Sunline pull, distance "+(zombie.getZ()-p.getZ())+", cooldown "+d.chainReady);
        long ready=d.chainReady;
        zombie.moveTo(p.getX(),p.getY(),p.getZ()+6);
        d.nextInput=0;
        DivineMoves.cast(p,false);
        long second=d.secondReady;
        if(d.chainReady!=ready || second<=System.currentTimeMillis()) throw new IllegalStateException("Second chain not independent");
        d.nextInput=0;
        DivineMoves.cast(p,false);
        if(d.chainReady!=ready || d.secondReady!=second) throw new IllegalStateException("Third chain bypassed cooldown");
        d.nextInput=0;
        DivineMoves.cast(p,true);
        if(d.wardEnd<=p.server.getTickCount()) throw new IllegalStateException("No ward");
        zombie.moveTo(p.getX(),p.getY(),p.getZ()-2);
        if(blocked(p,zombie)) throw new IllegalStateException("Rear hit parried");
        zombie.moveTo(p.getX(),p.getY(),p.getZ()+2);
        if(!blocked(p,zombie) || blocked(p,zombie) || d.chainReady!=ready-4000)
            throw new IllegalStateException("Parry did not consume exactly one hit");
        zombie.discard();
        d.chainReady=d.nextInput=0;
        p.setXRot(-90);
        DivineMoves.cast(p,false);
        if(d.chainReady!=0) throw new IllegalStateException("Miss spent cooldown");
        p.setXRot(35);
        d.nextInput=0;
        DivineMoves.cast(p,false);
        if(d.chainReady==0 || p.getDeltaMovement().z<=0) throw new IllegalStateException("No terrain grapple");
        d.airborne=true;
        p.setOnGround(true);
        p.setShiftKeyDown(true);
        DivineMoves.tick(p,d);
        p.setShiftKeyDown(false);
        if(d.landingEnd!=0 || d.pulseReady<=System.currentTimeMillis() || p.getDeltaMovement().y<=0 || d.chainReady!=0 || d.secondReady!=second) throw new IllegalStateException("Landing combo failed");
        WinterSmp.LOGGER.info("Divinitas passed enemy pull, cooldown, parry direction, single hit, miss, grapple and landing combo");
    }

    private static boolean blocked(ServerPlayer p,Zombie zombie) {
        var damage=new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().mobAttack(zombie),4);
        var e=new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(p,damage);
        DivineMoves.parry(e);
        return e.isCanceled();
    }

    public static void check(ServerPlayer p) {
        checkGem(p);
        var d=data(p);
        if (d.phase!=DivineData.Phase.HUNT || !p.getMainHandItem().is(WinterRegistries.RELIQUARY.get()))
            throw new IllegalStateException("Awakening did not complete");
        WinterSmp.LOGGER.info("Honored One hunt started with the Solar Reliquary");
    }
}
