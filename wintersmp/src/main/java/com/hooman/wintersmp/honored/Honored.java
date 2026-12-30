package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.block.ForgingAltarBlockEntity;
import com.hooman.hypercrown.data.CrownWorldData;
import com.hooman.hypercrown.event.CrownSeasons;
import com.hooman.hypercrown.gem.GemDuplicates;
import com.hooman.hypercrown.quest.WeaponQuestData;
import com.hooman.hypercrown.registry.ModRegistries;
import com.hooman.wintersmp.WinterRegistries;
import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.auction.Auction;
import com.hooman.wintersmp.combat.Combat;
import com.hooman.wintersmp.network.ManifestPayload;
import com.hooman.wintersmp.team.TeamChat;
import com.hooman.wintersmp.team.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.UUID;

import static com.hooman.wintersmp.honored.DivineData.*;
import static com.hooman.wintersmp.honored.Manifestation.*;

@EventBusSubscriber(modid=WinterSmp.MODID)
public final class Honored {
    private Honored() {}

    public static boolean excluded(ServerPlayer p) {
        return DivineData.get(p.server).quests.containsKey(p.getUUID());
    }

    /** No quest or candidate information is ever added to another player's tablet before the public hunt. */
    public static void tracker(MinecraftServer server,java.util.List<com.hooman.hypercrown.network.TrackerPayload.Card> cards) {
        var d=DivineData.get(server);
        if (d.phase!=Phase.HUNT) return;
        var p=server.getPlayerList().getPlayer(d.chosen);
        var lines=new java.util.ArrayList<Component>();
        var spots=new java.util.ArrayList<com.hooman.hypercrown.network.TrackerPayload.Spot>();
        lines.add(msg("remaining",Math.max(0,(d.until-System.currentTimeMillis()+59999)/60000),(d.playLeft()+59999)/60000));
        if (p==null) lines.add(Component.translatable("tracker.wintersmp.offline"));
        else {
            int x=(int)com.hooman.hypercrown.event.CrownHold.rough(p.getX(),64);
            int z=(int)com.hooman.hypercrown.event.CrownHold.rough(p.getZ(),64);
            lines.add(p.getName());
            lines.add(Component.translatable("tracker.wintersmp.near",x,z,
                    com.hooman.hypercrown.event.CrownHold.dimension(p.level().dimension())));
            spots.add(new com.hooman.hypercrown.network.TrackerPayload.Spot(p.getName(),
                    p.level().dimension().location().toString(),x,z,64));
        }
        cards.add(new com.hooman.hypercrown.network.TrackerPayload.Card("honored",
                com.hooman.hypercrown.network.TrackerPayload.WORLD,msg("title"),0xffffd253,lines,spots));
    }

    /** Minutes and seconds until a moment in real time. */
    static String time(long end) {
        long seconds=Math.max(0,(end-System.currentTimeMillis()+999)/1000);
        return "%d:%02d".formatted(seconds/60,seconds%60);
    }

    static Component msg(String key,Object... args) {
        return Component.translatable("divine.wintersmp."+key,args).withStyle(ChatFormatting.GOLD);
    }

    static void broadcast(MinecraftServer server,String key,Object... args) {
        server.getPlayerList().broadcastSystemMessage(msg(key,args),false);
    }

    static boolean hasCrown(ServerPlayer p) {
        return p.getInventory().countItem(ModRegistries.HYPERCROWN.get())>0
                || p.containerMenu.getCarried().is(ModRegistries.HYPERCROWN.get())
                || CrownSeasons.isAscendedWinner(p);
    }

    static void sync(DivineData d, int tick) {
        PacketDistributor.sendToAllPlayers(new ManifestPayload(d.chosen,d.altar,tick));
    }

    static String start(ServerPlayer p, DivineData d) {
        String error=start(p,d,0);
        if (error==null) broadcast(p.server,"summon",d.altar.getX(),d.altar.getZ());
        return error;
    }

    /** Whether nothing is in the way of a ceremony at the altar. */
    private static boolean altarFree(MinecraftServer server, BlockPos a) {
        if (a==null || !(server.overworld().getBlockEntity(a) instanceof ForgingAltarBlockEntity altar) || altar.busy()) return false;
        for (int y=1;y<=7;y++) if (!server.overworld().isEmptyBlock(a.above(y))) return false;
        return true;
    }

    /** How long before the awakening itself an operator's shortcut starts, in ticks. */
    static final int SOON=200;

    /**
     * For operators testing: straight to the awakening. They are taken to the altar, and the ceremony begins ten seconds
     * later, with no trials, gem, warning or gathering. Null if done, else why not, with nothing changed.
     */
    static String hurry(ServerPlayer p, DivineData d) {
        if (d.live()) return "already";
        UUID id=p.getUUID();
        if (d.quests.keySet().stream().anyMatch(other -> !other.equals(id))) return "taken";
        BlockPos a=WeaponQuestData.get(p.server).altar();
        if (!altarFree(p.server,a)) return "altar";
        if (!p.isAlive() || p.isSpectator() || Combat.inCombat(p) || hasCrown(p) || Auction.isOpen()) return "busy";
        if (p.getInventory().getFreeSlot()<0) return "space";
        DivineArena.reset(p.server,d,true);
        p.stopRiding();
        if (p.isSleeping()) p.stopSleeping();
        p.teleportTo(p.server.overworld(),a.getX()+.5,a.getY()+1.05,a.getZ()+.5,p.getYRot(),0);
        var phase=d.phase;
        var chosen=d.chosen;
        var q=d.quests.get(id);
        boolean fresh=q==null;
        if (fresh) d.quests.put(id,q=new Entry(UUID.randomUUID(),ItemStack.EMPTY));
        d.phase=Phase.READY;
        d.chosen=id;
        String error=start(p,d,GATHER-SOON);
        if (error!=null) {
            d.phase=phase;
            d.chosen=chosen;
            if (fresh) d.quests.remove(id);
            return error;
        }
        q.trials=5;
        q.owed=0;
        for (var s:p.getInventory().items) if (s.is(WinterRegistries.FRAGMENT.get()) && Trials.belongs(s,q)) s.setCount(0);
        d.season=CrownWorldData.get(p.server).season();
        d.chosenName=p.getGameProfile().getName();
        // Only counts if the ceremony is stopped.
        d.packingUntil=System.currentTimeMillis()+com.hooman.wintersmp.WinterConfig.WARNING_MINUTES.get()*60_000L;
        d.setDirty();
        return null;
    }

    private static String start(ServerPlayer p, DivineData d, int tick) {
        if (d.phase!=Phase.READY || !p.getUUID().equals(d.chosen)) return "not_ready";
        var server = p.server;
        if (!p.isAlive() || p.isSpectator() || p.isPassenger() || p.isSleeping() || Combat.inCombat(p)
                || p.level().dimension()!=Level.OVERWORLD || hasCrown(p) || Auction.isOpen()) return "busy";
        if (p.getInventory().getFreeSlot()<0) return "space";
        BlockPos a = WeaponQuestData.get(server).altar();
        if (a!=null && !a.closerThan(p.blockPosition(),5) && !AltarRuin.atHeart(p,a)) return "approach";
        if (!altarFree(server,a)) return "altar";
        p.closeContainer();
        p.stopUsingItem();
        p.stopFallFlying();
        d.altar = a;
        d.phase = Phase.CEREMONY;
        d.tick = tick;
        d.setDirty();
        d.liftFrom=null;
        return null;
    }

    // Synced, transient and scoped to this lift. Never grant flight or persist a gravity override.
    static final net.minecraft.resources.ResourceLocation LIFT_ID=WinterSmp.id("ritual_lift");
    static void suspend(ServerPlayer p) {
        var gravity=p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY);
        if (!gravity.hasModifier(LIFT_ID)) gravity.addTransientModifier(
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(LIFT_ID,-1,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    static double ease(double t) {
        double u=Math.clamp(t,0,1);
        return u*u*(3-2*u);
    }

    static net.minecraft.world.phys.Vec3 liftTarget(DivineData d) {
        var center=net.minecraft.world.phys.Vec3.atBottomCenterOf(d.altar);
        double rise=ease((d.tick-LIFT)/78.);
        double land=ease((d.tick-(END-38))/38.);
        return d.liftFrom.lerp(center.add(0,3,0),rise).lerp(center.add(0,1.05,0),land);
    }

    static void floatHost(ServerPlayer p, DivineData d) {
        if (d.tick<GATHER) return;
        if (d.liftFrom==null) {
            d.liftFrom=net.minecraft.world.phys.Vec3.atBottomCenterOf(d.altar).add(0,1.05,0);
            p.stopUsingItem();
            p.setXRot(-42);
            suspend(p);
            p.setDeltaMovement(0,0,0);
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(p));
        }
        var target=liftTarget(d);
        p.setDeltaMovement(0,0,0);
        p.fallDistance=0;
        if (p.distanceToSqr(target)>1.e-7)
            p.connection.teleport(target.x,target.y,target.z,p.getYRot(),p.getXRot());
    }

    private static void effect(ServerPlayer host, DivineData d, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        host.serverLevel().playSound(null,d.altar.above(2),sound,net.minecraft.sounds.SoundSource.BLOCKS,volume,pitch);
    }

    static void lower(ServerPlayer p, DivineData d) {
        if (p==null) return;
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY).removeModifier(LIFT_ID);
        if (!p.isAlive() || p.level().dimension()!=Level.OVERWORLD) return;
        p.connection.teleport(d.altar.getX()+.5,d.altar.getY()+1.05,d.altar.getZ()+.5,p.getYRot(),0);
        p.fallDistance = 0;
        p.setDeltaMovement(0,0,0);
    }

    static void cancel(MinecraftServer server, DivineData d) {
        if (d.phase!=Phase.CEREMONY) return;
        d.phase = Phase.READY;
        d.tick = 0;
        d.setDirty();
        var p = server.getPlayerList().getPlayer(d.chosen);
        if (d.liftFrom!=null) lower(p,d);
        d.liftFrom=null;
        if (p!=null) reconcile(p,d);
        sync(d,CLEAR);
        broadcast(server,"paused");
    }

    /** Finalize the winner and start the 48 hour clock. Older saves may still have an unspent original. */
    static boolean awaken(ServerPlayer p, DivineData d, long now) {
        if (d.phase!=Phase.CEREMONY || d.tick<END || !p.getUUID().equals(d.chosen)) return false;
        var q = d.quests.get(d.chosen);
        if (hasCrown(p)) return false;
        int blade = p.getInventory().getFreeSlot();
        if (blade<0) return false;
        bestow(p,d,now);
        int selected = p.getInventory().selected;
        p.getInventory().setItem(blade,p.getInventory().getItem(selected));
        p.getInventory().setItem(selected,ReliquaryItem.key(q));
        p.getInventory().setChanged();
        sync(d,END);
        effect(p,d,net.minecraft.sounds.SoundEvents.WARDEN_SONIC_BOOM,.85f,.92f);
        var origin=net.minecraft.world.phys.Vec3.atBottomCenterOf(d.altar);
        for (var witness:p.serverLevel().players()) {
            if (witness==p || witness.isSpectator() || witness.distanceToSqr(origin)>81) continue;
            var away=witness.position().subtract(origin).multiply(1,0,1).normalize();
            witness.push(away.x*.78,.28,away.z*.78);
            witness.hurtMarked=true;
        }
        p.server.getPlayerList().broadcastSystemMessage(Manifestation.awakening(),false);
        return true;
    }

    /** The warning has run out without a ceremony: the blessing comes to them wherever they are, and the hunt begins. */
    static boolean blessAnywhere(ServerPlayer p, DivineData d, long now) {
        if (d.phase!=Phase.READY || !p.getUUID().equals(d.chosen) || d.packingUntil==0 || now<d.packingUntil
                || !p.isAlive() || p.isSpectator()) return false;
        BlockPos a=WeaponQuestData.get(p.server).altar();
        d.altar=a!=null?a:p.server.overworld().getSharedSpawnPos();
        bestow(p,d,now);
        d.pendingKey=true; // Handed over now, or as soon as there is a slot free.
        reconcile(p,d);
        sync(d,END+100);
        p.serverLevel().playSound(null,p.blockPosition(),net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE,
                net.minecraft.sounds.SoundSource.PLAYERS,1,1.2f);
        return true;
    }

    /** What both ways into the hunt do: they leave their team, everyone is told, and the clocks start. */
    private static void bestow(ServerPlayer p, DivineData d, long now) {
        var q=d.quests.get(d.chosen);
        d.phase=Phase.HUNT;
        d.packingUntil=0;
        d.chosenName=p.getGameProfile().getName();
        d.until=now+DivineData.huntMs();
        d.weakened=false;
        d.rearm=false;
        d.pulseReady=d.chainReady=d.secondReady=d.wardReady=0;
        DivineMoves.status(p,d);
        d.clearMoves();
        d.setDirty();
        GemDuplicates.spend(p.server,q.original);
        Teams.assign(p.server,d.chosen,p.getGameProfile().getName(),null);
        TeamChat.setTeamMode(p,false);
        d.vault=new ReliquaryItem.Vault(d);
        DivineKit.fill(p,d.vault,q);
        d.playedMs=d.previousSample=0;
        d.pendingKey=false;
        Aftermath.goldName(p.server,d);
        com.hooman.wintersmp.events.Prizes.announce(p.server,msg("blessed",com.hooman.wintersmp.WinterConfig.HUNT_HOURS.get()));
    }

    static void closeVault(ServerPlayer player) {
        if(player!=null && player.containerMenu instanceof net.minecraft.world.inventory.ChestMenu menu
                && menu.getContainer() instanceof ReliquaryItem.Vault) player.closeContainer();
    }

    /**
     * Takes away what is left of Divinitas, the gem the trials used to give for the one given up. It is still an item, but
     * the Divine Powers' strength is in the player now. One without a run (from the creative menu) is only a keepsake.
     */
    static void clearTokens(ServerPlayer p) {
        var inv=p.getInventory();
        if(DivineRules.token(p.containerMenu.getCarried())) p.containerMenu.setCarried(ItemStack.EMPTY);
        for(int i=0;i<inv.getContainerSize();i++) if(DivineRules.token(inv.getItem(i))) inv.setItem(i,ItemStack.EMPTY);
        var chest=p.getEnderChestInventory();
        for(int i=0;i<chest.getContainerSize();i++) if(DivineRules.token(chest.getItem(i))) chest.setItem(i,ItemStack.EMPTY);
    }

    static void reconcile(ServerPlayer p, DivineData d) {
        UUID id=p.getUUID();
        Entry q=d.quests.get(id);
        var inv=p.getInventory();
        if (q!=null) {
            Trials.deliver(p,q,d);
            TrialBook.deliver(p,d,q);
        }
        var held=p.containerMenu.getCarried();
        if (DivineRules.gear(held) && !(d.host(id) && d.phase==Phase.HUNT && Trials.belongs(held,q))) p.containerMenu.setCarried(ItemStack.EMPTY);
        clearTokens(p);
        ReliquaryItem.reconcile(p,d,!p.isCreative());
        for (int i=0;i<inv.getContainerSize();i++) {
            ItemStack s=inv.getItem(i);
            if (DivineRules.gear(s)) {
                if (!(d.host(id) && d.phase==Phase.HUNT && Trials.belongs(s,q))) inv.setItem(i,ItemStack.EMPTY);
            } else if (DivineRules.temporary(s) && !(d.phase==Phase.HUNT && Trials.belongs(s,q))) {
                if (d.rewards.containsKey(id) && d.rewards.get(id).equals(s.get(
                        net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag().getUUID("divineRun"))) {
                    s.remove(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
                    d.rewards.remove(id);
                    d.setDirty();
                }
                else inv.setItem(i,ItemStack.EMPTY);
            }
        }
        if (d.phase==Phase.HUNT && id.equals(d.chosen) && d.vault==null && d.rearm) {
            boolean armed = false;
            for (int i=0;i<inv.getContainerSize();i++) if (DivineRules.temporary(inv.getItem(i))) armed=true;
            if (armed || (inv.getFreeSlot()>=0 && inv.add(Trials.mark(new ItemStack(WinterRegistries.MANDATE.get()),q)))) {
                d.rearm=false;
                d.setDirty();
            }
        }
        if (d.rewards.containsKey(id) && inv.getFreeSlot()>=0 && !DivineRules.temporary(p.containerMenu.getCarried())) {
            if (inv.add(new ItemStack(WinterRegistries.MANDATE.get()))) {
                d.rewards.remove(id);
                d.setDirty();
            }
        }
        if (d.returns.containsKey(id) && inv.getFreeSlot()>=0) {
            if (inv.add(d.returns.get(id))) {
                d.returns.remove(id);
                d.setDirty();
                p.sendSystemMessage(msg("returned"),true);
            }
        }
    }

    @SubscribeEvent public static void startup(ServerStartedEvent e) {
        DivineData d = DivineData.get(e.getServer());
        if (d.phase==Phase.CEREMONY) cancel(e.getServer(),d);
        DivineArena.reset(e.getServer(),d,false);
        Guide.restart();
        DivineShrine.restart();
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        MinecraftServer server=event.getServer();
        DivineData d=DivineData.get(server);
        long now=System.currentTimeMillis();
        Vow.tick(server,d);
        if (d.phase==Phase.HUNT) {
            var holder=server.getPlayerList().getPlayer(d.chosen);
            long sample=holder!=null && holder.isAlive() && !holder.isSpectator()?net.minecraft.Util.getMillis():0;
            d.samplePlay(sample);
            if(d.complete(now)) Aftermath.survive(server,d);
        }
        if(d.phase==Phase.HUNT && server.getTickCount()%20==0) {
            var player=server.getPlayerList().getPlayer(d.chosen);
            if(player!=null) DivineMoves.status(player,d);
        }
        if(d.phase==Phase.HUNT && d.reboundEnd!=0)
            DivineMoves.rebound(server.getPlayerList().getPlayer(d.chosen),d);
        if (d.phase==Phase.HUNT && (d.wardEnd!=0 || d.landingEnd!=0))
            DivineMoves.tick(server.getPlayerList().getPlayer(d.chosen),d);
        if (d.phase==Phase.READY && d.packingUntil>0 && now>=d.packingUntil) {
            var chosen=server.getPlayerList().getPlayer(d.chosen);
            // Someone who logs off to wait it out is blessed the moment they are back.
            if (chosen!=null) blessAnywhere(chosen,d,now);
        }
        if (d.phase==Phase.CEREMONY) {
            var host=server.getPlayerList().getPlayer(d.chosen);
            if (host==null || !host.isAlive() || host.level().dimension()!=Level.OVERWORLD
                    || !d.altar.equals(WeaponQuestData.get(server).altar())
                    || !(server.overworld().getBlockEntity(d.altar) instanceof ForgingAltarBlockEntity a) || a.busy()) {
                cancel(server,d);
                return;
            }
            d.tick++;
            if (d.tick<GATHER) {
                if (d.tick%20==0) {
                    int seconds=(GATHER-d.tick)/20;
                    for(var viewer:server.getPlayerList().getPlayers())
                        if(viewer==host || (viewer.level()==server.overworld() && d.altar.closerThan(viewer.blockPosition(),24)))
                            viewer.displayClientMessage(msg("gather",seconds),true);
                }
                if ((GATHER-d.tick)%1200==0) broadcast(server,"minutes",(GATHER-d.tick)/1200);
            } else if (host.isPassenger() ||
                    host.isSpectator() || host.isSleeping() || hasCrown(host)) {
                cancel(server,d);
                return;
            }
            if (d.tick==GATHER || d.tick==LIFT) {
                for (int i=1;i<=7;i++) if (!server.overworld().isEmptyBlock(d.altar.above(i))) {
                    host.sendSystemMessage(msg("altar"),true);
                    cancel(server,d);
                    return;
                }
                if (Combat.inCombat(host) || host.getInventory().getFreeSlot()<0) {
                    host.sendSystemMessage(msg(Combat.inCombat(host)?"busy":"space"),true);
                    cancel(server,d);
                    return;
                }
                host.closeContainer();
                host.stopFallFlying();
            }
            switch (d.tick) {
                case GATHER -> effect(host,d,net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE,.65f,1.1f);
                case LIFT -> effect(host,d,net.minecraft.sounds.SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),.72f,.8f);
                case LIFT+40 -> effect(host,d,net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE,.53f,1.35f);
                case TRIGGER, TRIGGER+15, TRIGGER+30 -> effect(host,d,net.minecraft.sounds.SoundEvents.TRIDENT_RETURN,.55f,.9f+(d.tick-TRIGGER)*.016f);
            }
            floatHost(host,d);
            if (d.tick==END) {
                lower(host,d);
                if (!awaken(host,d,now)) {
                    host.sendSystemMessage(msg("space"),true);
                    cancel(server,d);
                }
            } else if (d.tick>=GATHER && d.tick%10==0) sync(d,d.tick);
        }
        if (server.getTickCount()%10!=0) return;
        if (d.shrine!=null && d.phase==Phase.OPEN && server.overworld().hasChunkAt(d.shrine)) {
            var a=d.shrine;
            server.overworld().sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                    a.getX()+.5,a.getY()+1.3,a.getZ()+.5,3,.26,.14,.26,.01);
        }
        if (d.fighter!=null) {
            ServerPlayer fighter=server.getPlayerList().getPlayer(d.fighter);
            if (fighter==null || fighter.level().dimension()!=DivineArena.KEY || now>=d.arenaDeadline
                    || fighter.distanceToSqr(.5,81,.5)>225) DivineArena.reset(server,d,true);
        }
        if (d.finished() && d.season!=CrownWorldData.get(server).season()) {
            d.phase=Phase.OPEN;
            d.chosen=null;
            d.stars.clear();
            d.setDirty();
        }
        if ((d.phase==Phase.OPEN || d.phase==Phase.READY) && !d.quests.isEmpty() && server.getTickCount()%200==0) {
            long idle=com.hooman.wintersmp.WinterConfig.TRIAL_IDLE_DAYS.get()*86_400_000L;
            if (idle>0 && d.quests.values().stream().allMatch(q -> now-q.touched>idle)) Trials.release(server,d,false);
        }
        if (d.shrine==null && Trials.open(d) && !d.stars.isEmpty()) DivineShrine.search(server.overworld(),d);
        Restoration.tick(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.isAlive()) continue;
            if (p.level().dimension()==DivineArena.KEY && !p.getUUID().equals(d.fighter)) DivineArena.exit(p,d);
            Entry q=d.quests.get(p.getUUID());
            if (server.getTickCount()%20==0 && q!=null) {
                TrialBook.sync(p,d,q);
                if(p.getUUID().equals(d.fighter)) p.displayClientMessage(msg("fight",d.kills,7,time(d.arenaDeadline)),true);
            }
            if (q!=null && Trials.explore(p,d,q)) p.sendSystemMessage(msg("found"),true);
            if (q!=null || d.leftovers.containsKey(p.getUUID()) || Aftermath.holdsGear(p)
                    || p.containerMenu.getCarried().getItem() instanceof ReliquaryItem || d.returns.containsKey(p.getUUID()) || d.rewards.containsKey(p.getUUID())) reconcile(p,d);
            else if(p.getInventory().countItem(WinterRegistries.DIVINITAS.get())>0
                    || p.containerMenu.getCarried().getItem() instanceof DivinityItem) clearTokens(p);
            Guide.tick(p,d,now);
        }
    }
}
