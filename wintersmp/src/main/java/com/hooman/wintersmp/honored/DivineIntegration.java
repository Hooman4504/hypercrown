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
        if (!java.util.Set.of("honored","trials","vow","watch","dialogue","ruin").contains(System.getProperty("hypercrown.uiShotsOnly")) || !p.server.isSingleplayer())
            throw new IllegalStateException("Screenshot fixture only");
        return DivineData.get(p.server);
    }

    public static void court(ServerPlayer p) {
        data(p);
        // Off unless a server turns it on; the scenario checks it all the same.
        com.hooman.wintersmp.WinterConfig.GEMS_BREAK.set(true);
        // A flat world is too shallow for the hidden room, so the altar is raised first.
        var raised=com.hooman.hypercrown.quest.WeaponQuestData.get(p.server).altar().above(4);
        com.hooman.hypercrown.block.ForgingAltarBlock.relocate(p.server,raised);
        String error=AltarRuin.build(p.serverLevel());
        if(error!=null) throw new IllegalStateException(error);
        look(p,8,8,33,0,8,0);
    }

    /** Puts the camera (the player, flying) at one place looking at another, both from the ground under the altar. */
    public static void look(ServerPlayer p,double x,double y,double z,double tx,double ty,double tz) {
        var a=com.hooman.hypercrown.quest.WeaponQuestData.get(p.server).altar();
        double dx=tx-x, dy=ty-y, dz=tz-z;
        p.setNoGravity(true);
        p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        p.connection.teleport(a.getX()+.5+x,a.getY()-3+y-p.getEyeHeight(),a.getZ()+.5+z,(float)Math.toDegrees(Math.atan2(-dx,dz)),
                (float)-Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz))));
    }

    public static ItemStack book() { return AltarRuin.chronicle(); }

    /** Touches the hidden room's stone, carrying a gem. */
    public static void touch(ServerPlayer p) {
        p.getInventory().setItem(8,new ItemStack(com.hooman.hypercrown.registry.ModRegistries.CATASTROPHE_GEMS.values().iterator().next().get()));
        var altar=com.hooman.hypercrown.quest.WeaponQuestData.get(p.server).altar();
        if(!AltarRuin.interact(p,altar.offset(AltarRuin.HEART))) throw new IllegalStateException("The stone is silent");
        p.getInventory().setItem(8,ItemStack.EMPTY);
    }

    public static void wake(ServerPlayer p,boolean on) {
        var d=data(p);
        d.chosen=on?p.getUUID():null;
        d.altar=com.hooman.hypercrown.quest.WeaponQuestData.get(p.server).altar();
        d.quests.clear();
        if(on) d.quests.put(p.getUUID(),new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY));
        d.phase=on?DivineData.Phase.CEREMONY:DivineData.Phase.OPEN;
        d.tick=on?Manifestation.GATHER-60:0;
    }

    /** A mace, and nothing said: the star comes by itself, and with it the search for the shrine's place. */
    public static void mace(ServerPlayer p) {
        var d=data(p);
        d.quests.clear();
        d.shrine=null;
        p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        p.getInventory().clearContent();
        p.getInventory().setItem(1,new ItemStack(net.minecraft.world.item.Items.MACE));
        p.getInventory().selected=2;
    }

    /** In the air this far from the shrine (0 for where they are), looking at the star or a little under it. */
    public static void gaze(ServerPlayer p,double blocks,float under) {
        var d=data(p);
        if(d.shrine==null) throw new IllegalStateException("No shrine found");
        if(Guide.light(p,d)<.9) throw new IllegalStateException("No star: "+Guide.light(p,d));
        double dx=d.shrine.getX()+.5-p.getX(), dz=d.shrine.getZ()+.5-p.getZ(), far=Math.hypot(dx,dz);
        if(blocks==0) {
            if(far<3000) throw new IllegalStateException("The shrine is only "+far+" blocks away");
            WinterSmp.LOGGER.info("Star over the shrine at {}, {} blocks away",d.shrine.toShortString(),(int)far);
            blocks=far;
        }
        float pitch=(float)-Math.max(13,Math.toDegrees(Math.atan2(900,blocks)));
        p.getAbilities().flying=true;
        p.onUpdateAbilities();
        p.connection.teleport(d.shrine.getX()+.5-dx/far*blocks,d.shrine.getY()+4,d.shrine.getZ()+.5-dz/far*blocks,
                (float)Math.toDegrees(Math.atan2(-dx,dz)),pitch+under);
    }

    /** Above the shrine the search found, looking down at it. */
    public static void overlook(ServerPlayer p) {
        var d=data(p);
        if(d.shrine==null) throw new IllegalStateException("No shrine found");
        var spawn=p.serverLevel().getSharedSpawnPos();
        WinterSmp.LOGGER.info("Shrine on real land at {}, {} blocks from spawn",d.shrine.toShortString(),(int)Math.hypot(d.shrine.getX()-spawn.getX(),d.shrine.getZ()-spawn.getZ()));
        p.serverLevel().setDayTime(3000);
        p.getAbilities().flying=true;
        p.onUpdateAbilities();
        p.connection.teleport(d.shrine.getX()+.5,d.shrine.getY()+9,d.shrine.getZ()+15.5,180,30);
    }

    /** At the shrine, a gem in hand. */
    public static void visit(ServerPlayer p) {
        var d=data(p);
        var b=d.shrine;
        var gem=com.hooman.hypercrown.gem.CatastropheGem.FROST_TOPAZ.stack();
        gem.set(com.hooman.hypercrown.registry.ModRegistries.OWNER.get(),
                new com.hooman.hypercrown.item.CrownOwner(p.getUUID(),p.getGameProfile().getName()));
        com.hooman.hypercrown.gem.GemDuplicates.stamp(p.server,gem);
        p.getInventory().setItem(0,gem);
        p.getInventory().selected=0;
        p.getAbilities().flying=false;
        p.onUpdateAbilities();
        p.connection.teleport(b.getX()+.5,b.getY(),b.getZ()+4.6,180,4);
    }

    /** On the trials, at a shrine where they stand. */
    public static void begun(ServerPlayer p) {
        var d=data(p);
        d.shrine=p.blockPosition().offset(3,0,0);
        d.quests.clear();
        d.quests.put(p.getUUID(),new DivineData.Entry(UUID.randomUUID(),ItemStack.EMPTY));
    }

    /** Far enough from the shrine that the Divine Powers leave. */
    public static void depart(ServerPlayer p) {
        var b=data(p).shrine;
        p.connection.teleport(b.getX()+.5,b.getY(),b.getZ()+95.5,0,-8);
    }

    /** The operator commands themselves: the wait, then straight to the awakening, with everything it should leave in place. */
    public static void hurry(ServerPlayer p) {
        var d=data(p);
        d.quests.get(p.getUUID()).lastDay=Trials.today();
        command(p,"nextday");
        if(!Trials.rested(d.quests.get(p.getUUID()))) throw new IllegalStateException("The wait was not skipped");
        command(p,"awaken");
        if(d.phase!=DivineData.Phase.CEREMONY || !p.blockPosition().closerThan(d.altar,5)) throw new IllegalStateException("No awakening: "+d.phase);
    }

    public static void end(ServerPlayer p) {
        check(p);
        command(p,"end");
        var d=data(p);
        if(d.phase!=DivineData.Phase.OPEN || p.getInventory().countItem(WinterRegistries.RELIQUARY.get())!=0) throw new IllegalStateException("The hunt did not end");
        if(p.getInventory().countItem(net.minecraft.world.item.Items.WRITTEN_BOOK)!=0) throw new IllegalStateException("The book stayed");
        WinterSmp.LOGGER.info("Commands passed: wait skipped, awakened, hunt called off");
    }

    /** From nothing at all, and stopped again. */
    public static void hurryFresh(ServerPlayer p) {
        var d=data(p);
        command(p,"awaken");
        if(d.phase!=DivineData.Phase.CEREMONY) throw new IllegalStateException("No awakening from nothing");
        command(p,"cancel");
        command(p,"release");
        if(d.phase!=DivineData.Phase.OPEN || !d.quests.isEmpty()) throw new IllegalStateException("Not free again");
        WinterSmp.LOGGER.info("Commands passed: awakened from nothing, cancelled, freed");
    }

    private static void command(ServerPlayer p,String what) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4),"winter honored "+what);
    }

    /** The Divine Powers speak, wherever this is. */
    public static void speak(ServerPlayer p) {
        data(p);
        Guide.say(p,0,"hail.1","hail.2","hail.4");
    }

    /** A shrine close by, with a mace in the pack and the greeting already heard. */
    public static void shrine(ServerPlayer p) {
        var d=data(p);
        DivineShrine.place(p.serverLevel(),d,p.serverLevel().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,p.blockPosition().offset(0,0,24)));
        p.serverLevel().setDayTime(1000);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.getInventory().clearContent();
        p.getInventory().setItem(1,new ItemStack(net.minecraft.world.item.Items.MACE));
        Guide.warn(p);
    }

    /** Gives up the gem in hand without the ceremony. */
    public static void swear(ServerPlayer p) {
        Guide.warn(p);
        String error=Trials.begin(p,data(p),p.getMainHandItem());
        if(error!=null) throw new IllegalStateException("Trials not begun: "+error);
        p.getInventory().setItem(0,ItemStack.EMPTY);
        TrialBook.deliver(p,data(p),data(p).quests.get(p.getUUID()));
        sworn(p);
        Guide.say(p,10,"oath.1","oath.2","set.0","oath.3");
    }

    /** Walking away from a gem held over the shrine, and back. */
    public static void away(ServerPlayer p) {
        var d=data(p);
        if(d.vow==null || !d.quests.isEmpty()) throw new IllegalStateException("The gem is not held");
        p.connection.teleport(d.shrine.getX()+.5,d.shrine.getY(),d.shrine.getZ()+9.5,180,-2);
    }

    public static void kept(ServerPlayer p) {
        var d=data(p);
        var gem=p.getInventory().getItem(0);
        if(d.vow!=null || !d.quests.isEmpty() || !(gem.getItem() instanceof com.hooman.hypercrown.item.CatastropheGemItem))
            throw new IllegalStateException("The gem did not come back");
        p.connection.teleport(d.shrine.getX()+.5,d.shrine.getY(),d.shrine.getZ()+4.6,180,4);
        WinterSmp.LOGGER.info("Gem taken back by walking away");
    }

    public static void sworn(ServerPlayer p) {
        var d=data(p);
        var q=d.quests.get(p.getUUID());
        if(q==null || !q.original.is(com.hooman.hypercrown.gem.CatastropheGem.FROST_TOPAZ.stack().getItem())
                || p.getInventory().countItem(q.original.getItem())!=0 || !TrialBook.carries(p,q))
            throw new IllegalStateException("Dropping the gem did not begin the trials: "+(q==null?"none":"owed "+q.book)+", at "+p.position()+", vow "+(d.vow!=null)+", books at "
                    +p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,p.getBoundingBox().inflate(16)).stream().map(item -> item.position()+" "+item.getItem()).toList());
        WinterSmp.LOGGER.info("Gem dropped at the shrine, book received");
    }

    /** The book as it is on a given trial, with some of what it asks for carried. */
    public static ItemStack page(ServerPlayer p,int trials) {
        var d=data(p);
        var q=d.quests.get(p.getUUID());
        int before=q.trials;
        q.trials=trials;
        var book=TrialBook.make(p,d,q);
        q.trials=before;
        return book;
    }

    public static void enter(ServerPlayer p) {
        var d=data(p);
        p.server.setDifficulty(Difficulty.NORMAL,true);
        // The trials scenario drops a gem for real; here one is given up only to get to the arena.
        d.quests.clear();
        p.getInventory().clearContent();
        d.shrine=p.blockPosition().below();
        p.getInventory().setItem(1,new ItemStack(net.minecraft.world.item.Items.MACE));
        var gem=com.hooman.hypercrown.gem.CatastropheGem.FROST_TOPAZ.stack();
        gem.set(com.hooman.hypercrown.registry.ModRegistries.OWNER.get(),
                new com.hooman.hypercrown.item.CrownOwner(p.getUUID(),p.getGameProfile().getName()));
        com.hooman.hypercrown.gem.GemDuplicates.stamp(p.server,gem);
        Guide.warn(p);
        String begun=Trials.begin(p,d,gem);
        if(begun!=null) throw new IllegalStateException("Trials not begun: "+begun);
        d.quests.get(p.getUUID()).trials=2;
        p.getInventory().selected=2;
        String error=Trials.offer(p,d);
        if (error!=null || p.level().dimension()!=DivineArena.KEY) throw new IllegalStateException("Arena entry failed: "+error);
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

    public static void openKit(ServerPlayer p) {
        var d=data(p);
        var stack=p.getMainHandItem();
        stack.use(p.level(),p,net.minecraft.world.InteractionHand.MAIN_HAND);
        if(!(p.containerMenu instanceof net.minecraft.world.inventory.ChestMenu menu)
                || menu.getContainer()!=d.vault || !d.vault.getItem(4).is(net.minecraft.world.item.Items.NETHERITE_SWORD)
                || !DivineRules.gear(d.vault.getItem(4)))
            throw new IllegalStateException("Solar Reliquary did not open with its gear");
        WinterSmp.LOGGER.info("Solar Reliquary opened with its gear");
    }

    public static void aim(ServerPlayer p) {
        var d=data(p);
        var a=d.altar;
        p.connection.teleport(a.getX()+.5,a.getY()+2,a.getZ()+.5,0,0);
        p.setDeltaMovement(0,0,0);
        var zombie=new Zombie(p.serverLevel());
        zombie.setCustomName(net.minecraft.network.chat.Component.literal("Sunline test"));
        zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
        zombie.setNoGravity(true);
        zombie.moveTo(p.getX(),p.getY(),p.getZ()+7);
        p.serverLevel().addFreshEntity(zombie);
        if(!DivineMoves.able(p,d)) throw new IllegalStateException("No powers");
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
        // Clear of the dome.
        p.connection.teleport(p.getX(),d.altar.getY()+37,p.getZ(),0,-90);
        p.setXRot(-90);
        DivineMoves.cast(p,false);
        if(d.chainReady!=0) throw new IllegalStateException("Miss spent cooldown");
        p.connection.teleport(d.altar.getX()+.5,d.altar.getY()+2,d.altar.getZ()+.5,0,35);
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
        WinterSmp.LOGGER.info("The powers passed enemy pull, cooldown, parry direction, single hit, miss, grapple and landing combo");
    }

    private static boolean blocked(ServerPlayer p,Zombie zombie) {
        var damage=new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().mobAttack(zombie),4);
        var e=new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(p,damage);
        DivineMoves.parry(e);
        return e.isCanceled();
    }

    public static void showShield(ServerPlayer p) {
        var d=data(p);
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
            throw new IllegalStateException("Fallback respawn failed: alive "+p.isAlive()+", at "+p.position()+", altar "+d.altar+", spawn "+p.serverLevel().getSharedSpawnPos());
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

    public static void survive(ServerPlayer p) {
        var d=data(p);
        d.phase=DivineData.Phase.HUNT;
        d.chosen=p.getUUID();
        d.chosenName=p.getGameProfile().getName();
        Aftermath.goldName(p.server,d);
        if(p.getTeam()==null || p.getTeam().getColor()!=net.minecraft.ChatFormatting.GOLD) throw new IllegalStateException("Name not gold");
        Aftermath.survive(p.server,d);
        if(p.getTeam()!=null || !p.getDisplayName().getString().endsWith("Honored One")) throw new IllegalStateException("No title: "+p.getDisplayName().getString());
        WinterSmp.LOGGER.info("Hunt survived, titled {}",p.getDisplayName().getString());
    }

    public static void keepsake(ServerPlayer p) {
        if(Aftermath.openKeepsake(p,data(p))!=null) throw new IllegalStateException("No keepsake");
    }

    public static void checkKept(ServerPlayer p) {
        var d=data(p);
        if(!d.keepsakes.isEmpty() || p.containerMenu!=p.inventoryMenu || p.getInventory().countItem(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE)!=1)
            throw new IllegalStateException("Keepsake click failed");
        WinterSmp.LOGGER.info("Keepsake taken with a real click");
    }

    public static void check(ServerPlayer p) {
        var d=data(p);
        if (d.phase!=DivineData.Phase.HUNT || !p.getMainHandItem().is(WinterRegistries.RELIQUARY.get()))
            throw new IllegalStateException("Awakening did not complete");
        WinterSmp.LOGGER.info("Honored One hunt started with the Solar Reliquary");
    }
}
