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
    static final long HUNT_MS = 48L*3600*1000;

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
        lines.add(msg("remaining",Math.max(0,(d.until-System.currentTimeMillis()+59999)/60000)));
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
        if (d.phase!=Phase.READY || !p.getUUID().equals(d.chosen)) return "not_ready";
        var server = p.server;
        if (!p.isAlive() || p.isSpectator() || p.isPassenger() || p.isSleeping() || Combat.inCombat(p)
                || p.level().dimension()!=Level.OVERWORLD || hasCrown(p) || Auction.isOpen()) return "busy";
        if (p.getInventory().getFreeSlot()<0) return "space";
        if (Trials.gemSlot(p.getInventory(),d.quests.get(d.chosen))<0) return "missing";
        BlockPos a = WeaponQuestData.get(server).altar();
        if (a==null || !(server.overworld().getBlockEntity(a) instanceof ForgingAltarBlockEntity altar)
                || altar.busy()) return "altar";
        if (!a.closerThan(p.blockPosition(),5)) return "approach";
        for (int y=1;y<=7;y++) if (!server.overworld().isEmptyBlock(a.above(y))) return "altar";
        p.closeContainer();
        p.stopUsingItem();
        p.stopFallFlying();
        d.altar = a;
        d.phase = Phase.CEREMONY;
        d.tick = 0;
        d.setDirty();
        d.packingUntil=0;
        d.liftFrom=null;
        broadcast(server,"summon",a.getX(),a.getZ());
        return null;
    }

    // Leave gravity and player abilities alone. An interrupted ceremony cannot leave a player invulnerable or flying.
    static void floatHost(ServerPlayer p, DivineData d) {
        BlockPos a = d.altar;
        if (d.tick<LIFT) return;
        if (d.liftFrom==null) d.liftFrom=p.position();
        double f = Math.min(1,(d.tick-LIFT)/78.0);
        f=f*f*(3-2*f);
        var target=d.liftFrom.lerp(net.minecraft.world.phys.Vec3.atBottomCenterOf(a)
                .add(0,3+.10*Math.sin(d.tick*.09),0),f);
        p.setDeltaMovement(0,0,0);
        p.fallDistance = 0;
        if (p.distanceToSqr(target)>.003 || d.tick%6==0)
            p.connection.teleport(target.x,target.y,target.z,p.getYRot(),p.getXRot());
    }

    static void lower(ServerPlayer p, DivineData d) {
        if (p==null || !p.isAlive() || p.level().dimension()!=Level.OVERWORLD) return;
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

    /** The only transition that spends the original gem, removes membership and starts the 48 hour clock. */
    static boolean awaken(ServerPlayer p, DivineData d, long now) {
        if (d.phase!=Phase.CEREMONY || d.tick<END || !p.getUUID().equals(d.chosen)) return false;
        var q = d.quests.get(d.chosen);
        int slot = Trials.gemSlot(p.getInventory(),q);
        if (slot<0 || hasCrown(p)) return false;
        int blade = p.getInventory().getFreeSlot();
        if (blade<0) return false;
        d.phase=Phase.HUNT;
        d.until=now+HUNT_MS;
        d.weakened=false;
        d.rearm=false;
        d.pulseReady=0;
        d.setDirty();
        GemDuplicates.spend(p.server,q.original);
        Teams.assign(p.server,d.chosen,p.getGameProfile().getName(),null);
        TeamChat.setTeamMode(p,false);
        p.getInventory().setItem(slot,Trials.token(q,3));
        var sword = Trials.mark(new ItemStack(WinterRegistries.MANDATE.get()),q);
        int selected = p.getInventory().selected;
        p.getInventory().setItem(blade,p.getInventory().getItem(selected));
        p.getInventory().setItem(selected,sword);
        p.getInventory().setChanged();
        sync(d,END);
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

    static void end(MinecraftServer server, DivineData d) {
        if (d.phase!=Phase.HUNT) return;
        d.phase=Phase.SURVIVED;
        d.rewards.put(d.chosen,d.quests.get(d.chosen).run);
        d.quests.clear();
        d.setDirty();
        sync(d,CLEAR);
        broadcast(server,"survived");
        var p = server.getPlayerList().getPlayer(d.chosen);
        if (p!=null) reconcile(p,d);
    }

    static void reconcile(ServerPlayer p, DivineData d) {
        UUID id=p.getUUID();
        Entry q=d.quests.get(id);
        var inv=p.getInventory();
        if (q!=null) Trials.deliver(p,q,d);
        boolean found=false;
        int form = d.host(id) ? form(d.tick) : 0;
        for (int i=0;i<inv.getContainerSize();i++) {
            ItemStack s=inv.getItem(i);
            if (s.getItem() instanceof DivinityItem) {
                if (found || !Trials.belongs(s,q)) inv.setItem(i,ItemStack.EMPTY);
                else {
                    found=true;
                    if (!s.is(WinterRegistries.DIVINITY.get(form).get())) inv.setItem(i,Trials.token(q,form));
                }
            }
            if (DivineRules.temporary(s) && !(d.phase==Phase.HUNT && Trials.belongs(s,q))) {
                if (d.rewards.containsKey(id) && d.rewards.get(id).equals(s.get(
                        net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag().getUUID("divineRun"))) {
                    s.remove(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
                    d.rewards.remove(id);
                    d.setDirty();
                }
                else inv.setItem(i,ItemStack.EMPTY);
            }
        }
        if (!found && q!=null && inv.getFreeSlot()>=0 && !Trials.belongs(p.containerMenu.getCarried(),q))
            inv.add(Trials.token(q,form));
        if (d.phase==Phase.HUNT && id.equals(d.chosen) && d.rearm) {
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
                p.sendSystemMessage(msg("returned"));
            }
        }
    }

    @SubscribeEvent public static void startup(ServerStartedEvent e) {
        DivineData d = DivineData.get(e.getServer());
        if (d.phase==Phase.CEREMONY) cancel(e.getServer(),d);
        DivineArena.reset(e.getServer(),d,false);
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        MinecraftServer server=event.getServer();
        DivineData d=DivineData.get(server);
        long now=System.currentTimeMillis();
        if (d.phase==Phase.HUNT && now>=d.until) end(server,d);
        if (d.phase==Phase.READY && d.packingUntil>0 && now>=d.packingUntil) {
            var chosen=server.getPlayerList().getPlayer(d.chosen);
            if (chosen!=null) {
                chosen.sendSystemMessage(msg("packing",0));
                d.packingUntil=0;
                d.setDirty();
            }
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
                if ((GATHER-d.tick)%1200==0) broadcast(server,"minutes",(GATHER-d.tick)/1200);
            } else if (!d.altar.closerThan(host.blockPosition(),6) || host.isPassenger() ||
                    host.isSpectator() || host.isSleeping() || hasCrown(host)) {
                cancel(server,d);
                return;
            }
            if (d.tick==GATHER || d.tick==LIFT) {
                for (int i=1;i<=7;i++) if (!server.overworld().isEmptyBlock(d.altar.above(i))) {
                    cancel(server,d);
                    return;
                }
                if (Combat.inCombat(host) || host.getInventory().getFreeSlot()<0 ||
                        Trials.gemSlot(host.getInventory(),d.quests.get(d.chosen))<0) {
                    cancel(server,d);
                    return;
                }
                host.closeContainer();
                host.stopFallFlying();
            }
            floatHost(host,d);
            if (d.tick==END) {
                lower(host,d);
                if (!awaken(host,d,now)) {
                    host.sendSystemMessage(msg("space"));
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
            d.setDirty();
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.isAlive()) continue;
            if (p.level().dimension()==DivineArena.KEY && !p.getUUID().equals(d.fighter)) DivineArena.exit(p,d);
            Entry q=d.quests.get(p.getUUID());
            if (q!=null && Trials.explore(p,d,q)) p.sendSystemMessage(msg("found"));
            if (q!=null || d.returns.containsKey(p.getUUID()) || d.rewards.containsKey(p.getUUID())) reconcile(p,d);
        }
    }
}
