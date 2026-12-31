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

    public static void court(ServerPlayer p) {
        data(p);
        var a=com.hooman.hypercrown.quest.WeaponQuestData.get(p.server).altar();
        if(a==null || !p.level().getBlockState(a.above(22)).is(net.minecraft.world.level.block.Blocks.LODESTONE))
            throw new IllegalStateException("Pale Court missing");
        var spawn=p.serverLevel().getSharedSpawnPos();
        if(!CourtProtection.inside(p.serverLevel(),spawn.east(40)) || CourtProtection.inside(p.serverLevel(),spawn.east(41))
                || !(p.level().getBlockEntity(a.offset(-2,22,0)) instanceof net.minecraft.world.level.block.entity.LecternBlockEntity book)
                || book.getBook().isEmpty()) throw new IllegalStateException("Spawn boundary or chronicle missing");
        if(p.serverLevel().setBlockAndUpdate(spawn.above(36),net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState()))
            throw new IllegalStateException("Lava entered protected spawn");
        p.connection.teleport(a.getX()+.5,a.getY()+14,a.getZ()+36,180,4);
    }

    public static void visit(ServerPlayer p) {
        var d=data(p);
        DivineShrine.find(p.serverLevel(),d);
        var b=d.shrine;
        if(!b.equals(com.hooman.hypercrown.quest.WeaponQuestData.get(p.server).altar().above(22)))
            throw new IllegalStateException("Quest shrine not on tower");
        var q=new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY);
        d.quests.put(p.getUUID(),q);
        p.getInventory().setItem(0,Trials.token(q));
        p.getInventory().setItem(1,new ItemStack(net.minecraft.world.item.Items.GOLD_INGOT,8));
        p.connection.teleport(b.getX()+.5,b.getY()+.05,b.getZ()+3.5,180,16);
    }

    public static void enter(ServerPlayer p) {
        var d=data(p);
        p.server.setDifficulty(Difficulty.NORMAL,true);
        if(!Trials.near(p,d)) throw new IllegalStateException("Not at upper shrine");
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
        p.getInventory().selected=8;
        var stack=p.getMainHandItem();
        stack.use(p.level(),p,net.minecraft.world.InteractionHand.MAIN_HAND);
        if(!(p.containerMenu instanceof net.minecraft.world.inventory.ChestMenu menu)
                || menu.getContainer()!=d.vault || !p.getInventory().getItem(0).is(net.minecraft.world.item.Items.NETHERITE_SWORD)
                || !d.vault.getItem(11).is(net.minecraft.world.item.Items.MAGENTA_SHULKER_BOX))
            throw new IllegalStateException("Solar Reliquary did not open with its nested kit");
        WinterSmp.LOGGER.info("Solar Reliquary opened with sword and nested kit");
    }

    public static void aim(ServerPlayer p) {
        var d=data(p);
        var inv=p.getInventory();
        inv.selected=0;
        var a=d.altar;
        p.connection.teleport(a.getX()+.5,a.getY()+2,a.getZ()+.5,0,0);
        p.setDeltaMovement(0,0,0);
        // Prevent daylight burning from contaminating the exact damage assertion.
        p.serverLevel().setDayTime(13900);
        var zombie=new Zombie(p.serverLevel());
        zombie.setCustomName(net.minecraft.network.chat.Component.literal("Sunline test"));
        zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
        zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(80);
        zombie.setHealth(80);
        zombie.setNoGravity(true);
        zombie.moveTo(p.getX(),p.getY(),p.getZ()+2.5);
        p.serverLevel().addFreshEntity(zombie);
        if(!DivineMoves.equipped(p,d)) throw new IllegalStateException("Gem not equipped");
    }

    public static void checkTargetParry(ServerPlayer p) {
        var d=data(p);
        var target=p.serverLevel().getEntitiesOfClass(Zombie.class,p.getBoundingBox().inflate(5),
                z->z.getName().getString().equals("Sunline test")).getFirst();
        if(d.wardEnd<=p.server.getTickCount() || target.getHealth()!=target.getMaxHealth())
            throw new IllegalStateException("Targeted offhand parry failed or swung sword");
        WinterSmp.LOGGER.info("Targeted offhand parry raised without sword damage");
        d.wardEnd=d.nextInput=0;
        d.wardReady=0;
        DivineMoves.status(p,d);
        // Clear, level lane above the tower, away from the court's stone arches.
        var a=d.altar.above(37);
        for(int z=0;z<=8;z++)
            p.serverLevel().setBlockAndUpdate(a.offset(0,-1,z),net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState());
        p.connection.teleport(a.getX()+.5,a.getY(),a.getZ()+.5,0,0);
        p.setDeltaMovement(0,0,0);
        target.setDeltaMovement(0,0,0);
        target.moveTo(a.getX()+.5,a.getY(),a.getZ()+7.5);
    }

    public static void checkMoves(ServerPlayer p) {
        var d=data(p);
        var zombie=p.serverLevel().getEntitiesOfClass(Zombie.class,p.getBoundingBox().inflate(12),z->z.hasCustomName() && z.getName().getString().equals("Sunline test")).getFirst();
        if(zombie.getZ()>=p.getZ()+6.95 || d.chainReady<=System.currentTimeMillis())
            throw new IllegalStateException("No Sunline pull, distance "+(zombie.getZ()-p.getZ())+", cooldown "+d.chainReady);
        float loss=zombie.getMaxHealth()-zombie.getHealth();
        if(loss<11.1 || loss>11.6)
            throw new IllegalStateException("Short chain damage outside expected range: "+loss);
        if(d.secondReady>System.currentTimeMillis()) throw new IllegalStateException("Holding use spent both chains");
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
        if(d.nextInput!=p.server.getTickCount()+2) throw new IllegalStateException("Shared cast delay missing");
        if(d.wardEnd<=p.server.getTickCount()) throw new IllegalStateException("No ward");
        zombie.moveTo(p.getX(),p.getY(),p.getZ()-2);
        if(blocked(p,zombie)) throw new IllegalStateException("Rear hit parried");
        zombie.moveTo(p.getX(),p.getY(),p.getZ()+2);
        if(!blocked(p,zombie) || blocked(p,zombie) || d.chainReady!=ready || d.wardReady<=System.currentTimeMillis())
            throw new IllegalStateException("Parry did not consume exactly one hit");
        if(d.anchor==null || !p.hasEffect(net.minecraft.world.effect.MobEffects.WEAVING))
            throw new IllegalStateException("Missing parry reward");
        zombie.discard();
        for(int z=0;z<=8;z++) p.serverLevel().removeBlock(d.altar.offset(0,36,z),false);
        d.chainReady=d.nextInput=0;
        p.setXRot(-90);
        DivineMoves.cast(p,false);
        if(d.anchor!=null || p.getDeltaMovement().y<1 || d.chainReady==0)
            throw new IllegalStateException("Anchor grapple failed");
        WinterSmp.LOGGER.info("Parry anchor consumed with upward launch");
        d.chainReady=d.nextInput=0;
        // An open-sky cast needs no solid block or parry anchor.
        p.connection.teleport(p.getX(),d.altar.getY()+37,p.getZ(),0,-90);
        p.setXRot(-90);
        DivineMoves.cast(p,false);
        if(d.chainReady==0 || p.getDeltaMovement().y<1) throw new IllegalStateException("Open-air launch failed");
        d.chainReady=0;
        p.connection.teleport(d.altar.getX()+.5,d.altar.getY()+2,d.altar.getZ()+.5,0,35);
        p.setXRot(35);
        d.nextInput=0;
        DivineMoves.cast(p,false);
        if(d.chainReady==0 || p.getDeltaMovement().z<=0) throw new IllegalStateException("No terrain grapple");
        d.grapplePeak=p.getY()+8;
        d.airborne=true;
        p.setOnGround(true);
        p.setShiftKeyDown(true);
        DivineMoves.tick(p,d);
        p.setShiftKeyDown(false);
        if(d.landingEnd!=0 || p.getDeltaMovement().y<=0 || p.getDeltaMovement().z<1.5 || d.chainReady!=0 || d.secondReady!=second) throw new IllegalStateException("Landing combo failed");
        WinterSmp.LOGGER.info("Divinitas passed enemy pull, cooldown, parry direction, single hit, open air, grapple and landing combo");
    }

    private static boolean blocked(ServerPlayer p,Zombie zombie) {
        var damage=new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().mobAttack(zombie),4);
        var e=new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(p,damage);
        DivineMoves.parry(e);
        return e.isCanceled();
    }

    public static void previewCombo(ServerPlayer p,boolean pin) {
        var pad=data(p).altar.offset(42,4,10);
        p.connection.teleport(pad.getX()+.5,pad.getY(),pad.getZ()-5.5,0,0);
        p.setDeltaMovement(0,0,0);
        var enemy=new Zombie(p.serverLevel());
        enemy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
        enemy.moveTo(pad.getX()+.5,pad.getY(),pad.getZ()+.5,180,0);
        p.serverLevel().addFreshEntity(enemy);
        preview=enemy;
        var d=data(p);
        d.clearMoves();
        d.chainReady=d.secondReady=d.wardReady=0;
        DivineMoves.status(p,d);
        var inv=p.getInventory();
        inv.selected=0;
        previewWeapon=inv.removeItemNoUpdate(0);
        // The offhand combo must beat an ordinary usable item in the main hand.
        if(pin) inv.setItem(0,new ItemStack(net.minecraft.world.item.Items.SHIELD));
        else {
            inv.setItem(0,inv.removeItemNoUpdate(40));
            inv.setItem(40,new ItemStack(net.minecraft.world.item.Items.TOTEM_OF_UNDYING));
        }
        previewPin=pin;
    }
    public static void bindPreview(ServerPlayer p,boolean pin) {
        var d=data(p);
        if(d.wardTarget!=preview || d.groundWard!=pin || d.chainReady==0 || d.secondReady!=0 || d.wardReady==0 || p.isUsingItem())
            throw new IllegalStateException("Combo input failed pin="+pin+" ward="+d.wardReady+" chain="+d.chainReady);
        if(d.linkDue<=p.server.getTickCount()) throw new IllegalStateException("Missing chain travel time");
        WinterSmp.LOGGER.info("Mouse combo accepted pin={}",pin);
    }
    private static Zombie preview;
    private static boolean previewPin;
    private static ItemStack previewWeapon;
    public static void clearPreview(ServerPlayer p) {
        WinterSmp.LOGGER.info("Combo preview height {}",preview.getY()-data(p).altar.getY()-4);
        if(previewPin && preview.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH)>0)
            throw new IllegalStateException("Target can still jump after hook arrived");
        if(!previewPin && preview.getY()<data(p).altar.getY()+8) throw new IllegalStateException("No lift on main-hand link");
        var inv=p.getInventory();
        if(!previewPin) inv.setItem(40,inv.removeItemNoUpdate(0));
        inv.setItem(0,previewWeapon);
        previewWeapon=null;
        if(preview!=null) preview.discard();
        preview=null;
    }

    public static void previewSlam(ServerPlayer p) {
        var pad=data(p).altar.offset(42,4,10);
        for(int x=-6;x<=6;x++) for(int z=-9;z<=6;z++)
            p.serverLevel().setBlockAndUpdate(pad.offset(x,-1,z),net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
        p.connection.teleport(pad.getX()+.5,pad.getY()+4,pad.getZ()-7.5,0,34);
        p.setDeltaMovement(0,0,0);
        var center=net.minecraft.world.phys.Vec3.atBottomCenterOf(pad);
        com.hooman.wintersmp.network.DivineFx.send(p,com.hooman.wintersmp.network.DivineFx.SLAM,center,center);
    }

    public static void dropPreview(ServerPlayer p) {
        var pad=data(p).altar.offset(42,4,10);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.connection.teleport(pad.getX()+.5,pad.getY(),pad.getZ()+.5,0,0);
        p.serverLevel().setDayTime(1000);
        FallenRelics.drop(p,data(p));
        p.connection.teleport(pad.getX()+.5,pad.getY(),pad.getZ()-3.5,0,16);
    }

    public static void collectPreview(ServerPlayer p) {
        var d=data(p);
        if(d.fallen==null || p.getInventory().countItem(WinterRegistries.DIVINITAS.get())!=0
                || p.getInventory().countItem(WinterRegistries.RELIQUARY.get())!=0)
            throw new IllegalStateException("Regenerated relics before pickup");
        var pos=d.fallen.pos;
        p.connection.teleport(pos.x,pos.y,pos.z,0,0);
    }

    public static void showShield(ServerPlayer p) {
        var d=data(p);
        checkGem(p);
        if(d.fallen!=null || p.getInventory().countItem(WinterRegistries.RELIQUARY.get())!=1)
            throw new IllegalStateException("Pair failed to return on pickup");
        WinterSmp.LOGGER.info("Ground pair and single pickup verified");
        p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,d.vault.removeItemNoUpdate(5));
        p.connection.teleport(d.altar.getX()+.5,d.altar.getY()+2,d.altar.getZ()+.5,0,0);
    }

    public static void testBed(ServerPlayer p) {
        var head=data(p).altar.offset(42,3,0);
        var level=p.serverLevel();
        for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++) {
            var pos=head.offset(x,0,z);
            level.setBlockAndUpdate(pos.below(),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            for(int i=0;i<3;i++) level.removeBlock(pos.above(i),false);
        }
        var bed=net.minecraft.world.level.block.Blocks.WHITE_BED.defaultBlockState()
                .setValue(net.minecraft.world.level.block.BedBlock.FACING,net.minecraft.core.Direction.NORTH);
        level.setBlock(head.south(),bed.setValue(net.minecraft.world.level.block.BedBlock.PART,
                net.minecraft.world.level.block.state.properties.BedPart.FOOT),2);
        level.setBlock(head,bed.setValue(net.minecraft.world.level.block.BedBlock.PART,
                net.minecraft.world.level.block.state.properties.BedPart.HEAD),2);
        p.setRespawnPosition(Level.OVERWORLD,head,0,false,false);
        testReturn(p);
    }

    public static void checkBed(ServerPlayer p) {
        if(!p.isAlive() || !data(p).altar.offset(42,3,0).closerThan(p.blockPosition(),4))
            throw new IllegalStateException("Bed respawn failed");
        WinterSmp.LOGGER.info("PvP bed respawn passed");
    }

    public static void testReturn(ServerPlayer p) {
        var d=data(p);
        var killer=net.neoforged.neoforge.common.util.FakePlayerFactory.get(p.serverLevel(),
                new com.mojang.authlib.GameProfile(UUID.randomUUID(),"oath_attacker"));
        d.quests.clear();
        d.chosen=killer.getUUID();
        d.quests.put(d.chosen,new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY));
        d.clearMoves();
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.getInventory().clearContent();
        var gem=com.hooman.hypercrown.gem.CatastropheGem.FROST_TOPAZ.stack();
        gem.set(com.hooman.hypercrown.registry.ModRegistries.OWNER.get(),
                new com.hooman.hypercrown.item.CrownOwner(p.getUUID(),p.getGameProfile().getName()));
        com.hooman.hypercrown.gem.GemDuplicates.stamp(p.server,gem);
        com.hooman.hypercrown.gem.GemQuality.set(gem,com.hooman.hypercrown.gem.GemQuality.DORMANT);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,gem);
        p.invulnerableTime=0;
        p.hurt(p.damageSources().playerAttack(killer),1000);
        if(p.isAlive()) throw new IllegalStateException("PvP fixture did not eliminate player");
    }

    public static void testRestore(ServerPlayer p) {
        var d=data(p);
        if(!p.isAlive() || p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(d.altar))>32*32)
            throw new IllegalStateException("Fallback respawn failed");
        var inv=p.getInventory();
        int slot=-1;
        for(int i=0;i<inv.getContainerSize();i++)
            if(com.hooman.hypercrown.gem.GemQuality.broken(inv.getItem(i))) slot=i;
        if(slot<0) throw new IllegalStateException("Dormant gem did not fracture");
        var gem=inv.removeItemNoUpdate(slot);
        p.connection.teleport(d.altar.getX()+.5,d.altar.getY()+1,d.altar.getZ()+.5,0,0);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,gem);
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new ItemStack(net.minecraft.world.item.Items.BEACON));
        p.setShiftKeyDown(true);
        if(!Restoration.begin(p,d.altar)) throw new IllegalStateException("Restoration failed to start");
        p.setShiftKeyDown(false);
        WinterSmp.LOGGER.info("PvP fallback respawn with fractured gem passed");
    }

    public static void checkRestore(ServerPlayer p) {
        data(p);
        if(!p.getOffhandItem().isEmpty() || !(p.getMainHandItem().getItem() instanceof com.hooman.hypercrown.item.CatastropheGemItem)
                || com.hooman.hypercrown.gem.GemQuality.broken(p.getMainHandItem())
                || com.hooman.hypercrown.gem.GemQuality.of(p.getMainHandItem())!=com.hooman.hypercrown.gem.GemQuality.PRISTINE)
            throw new IllegalStateException("Beacon restoration did not finish");
        WinterSmp.LOGGER.info("Beacon restoration passed");
    }

    public static void check(ServerPlayer p) {
        checkGem(p);
        var d=data(p);
        if (d.phase!=DivineData.Phase.HUNT || !p.getInventory().getItem(8).is(WinterRegistries.RELIQUARY.get()))
            throw new IllegalStateException("Awakening did not complete");
        WinterSmp.LOGGER.info("Honored One hunt started with the Solar Reliquary");
    }
}
