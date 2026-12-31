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
        lines.add(msg("remaining",Math.max(0,(d.until-System.currentTimeMillis()+59999)/60000),(DivineData.MIN_PLAY_MS-d.playedMs+59999)/60000));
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
        if (Trials.gemSlot(p.getInventory(),d.quests.get(d.chosen))<0) return "missing";
        BlockPos a = WeaponQuestData.get(server).altar();
        if (a==null || !(server.overworld().getBlockEntity(a) instanceof ForgingAltarBlockEntity altar)
                || altar.busy()) return "altar";
        if (!a.closerThan(p.blockPosition(),5) && !CrownSpawn.atUpper(p,a) && !(AltarRuin.stands(p.serverLevel(),a) && AltarRuin.atHeart(p,a))) return "approach";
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
        int slot = Trials.gemSlot(p.getInventory(),q);
        if (slot<0 || hasCrown(p)) return false;
        p.closeContainer();
        slot=Trials.gemSlot(p.getInventory(),q);
        if(slot<0) return false;
        d.phase=Phase.HUNT;
        d.until=now+HUNT_MS;
        d.weakened=false;
        d.rearm=false;
        d.chainReady=d.secondReady=d.wardReady=0;
        DivineMoves.status(p,d);
        d.clearMoves();
        d.setDirty();
        GemDuplicates.spend(p.server,q.original);
        Teams.assign(p.server,d.chosen,p.getGameProfile().getName(),null);
        TeamChat.setTeamMode(p,false);
        d.vault=new ReliquaryItem.Vault(d);
        DivineKit.fill(p,d.vault);
        d.playedMs=d.previousSample=0;
        d.pendingKey=false;
        DivineKit.equip(p,d,slot,ReliquaryItem.key(q));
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

    static boolean pass(ServerPlayer fallen, ServerPlayer killer, DivineData d,long now) {
        if(d.phase!=Phase.HUNT || !d.host(fallen.getUUID()) || d.complete(now)
                || killer==fallen || hasCrown(killer)) return false;
        return transfer(fallen,killer,d);
    }

    static boolean transfer(ServerPlayer fallen,ServerPlayer killer,DivineData d) {
        closeVault(fallen);
        DivineKit.reclaim(d);
        d.quests.remove(d.chosen);
        d.previousHolder=d.chosen;
        d.returnOfferUntil=0;
        d.chosen=killer.getUUID();
        var q=new Entry(UUID.randomUUID(),ItemStack.EMPTY);
        q.trials=5;
        q.pendingGem=true;
        d.quests.put(d.chosen,q);
        d.playedMs=d.previousSample=0;
        d.pendingKey=d.vault!=null;
        d.weakened=false;
        d.rearm=d.vault==null;
        d.clearMoves();
        d.setDirty();
        com.hooman.hypercrown.gem.GemActivationHandler.cancel(killer);
        Teams.assign(killer.server,d.chosen,killer.getGameProfile().getName(),null);
        TeamChat.setTeamMode(killer,false);
        if(fallen!=null) {
            reconcileGem(fallen,null,false);
            ReliquaryItem.reconcile(fallen,d,false);
        }
        reconcile(killer,d);
        sync(d,END+100);
        DivineMoves.status(killer,d);
        broadcast(killer.server,"inherited",killer.getName());
        return true;
    }

    private static void closeVault(ServerPlayer player) {
        if(player!=null && player.containerMenu instanceof net.minecraft.world.inventory.ChestMenu menu
                && menu.getContainer() instanceof ReliquaryItem.Vault) player.closeContainer();
    }

    static void end(MinecraftServer server, DivineData d) {
        if (d.phase!=Phase.HUNT) return;
        d.testHunt=false;
        d.phase=Phase.SURVIVED;
        closeVault(server.getPlayerList().getPlayer(d.chosen));
        if(d.vault!=null) ReliquaryItem.retire(d);
        else d.rewards.put(d.chosen,d.quests.get(d.chosen).run);
        d.quests.clear();
        d.setDirty();
        sync(d,CLEAR);
        broadcast(server,"survived");
        var p = server.getPlayerList().getPlayer(d.chosen);
        if (p!=null) reconcile(p,d);
    }

    // Creative's cursor lives only on the client. An empty slot during a drag is not a lost gem.
    // Only recover there after the inventory closes, on login or on respawn, never on a timer.
    static void reconcileGem(ServerPlayer p,Entry q,boolean recover) {
        if(q!=null && (q.revealAt!=0 || DivineData.get(p.server).fallen!=null)) q=null;
        var inv=p.getInventory();
        var cursor=p.containerMenu.getCarried();
        boolean found=false;
        if(cursor.getItem() instanceof DivinityItem) {
            found=Trials.belongs(cursor,q);
            if(!found) p.containerMenu.setCarried(ItemStack.EMPTY);
            else if(cursor.getCount()!=1) p.containerMenu.setCarried(cursor.copyWithCount(1));
        }
        for(int i=0;i<inv.getContainerSize();i++) {
            var stack=inv.getItem(i);
            if(!(stack.getItem() instanceof DivinityItem)) continue;
            if(found || !Trials.belongs(stack,q)) inv.setItem(i,ItemStack.EMPTY);
            else {
                found=true;
                if(stack.getCount()!=1) inv.setItem(i,stack.copyWithCount(1));
            }
        }
        // A stale copy in private storage must never be counted as a second grant.
        var chest=p.getEnderChestInventory();
        for(int i=0;i<chest.getContainerSize();i++)
            if(chest.getItem(i).getItem() instanceof DivinityItem) chest.setItem(i,ItemStack.EMPTY);
        if(q==null) return;
        if(found) q.pendingGem=false;
        else if(recover || q.pendingGem) {
            int slot=inv.getFreeSlot();
            q.pendingGem=slot<0;
            if(slot>=0) inv.setItem(slot,Trials.token(q));
        }
    }

    static void reconcile(ServerPlayer p, DivineData d) {
        UUID id=p.getUUID();
        Entry q=d.quests.get(id);
        var inv=p.getInventory();
        if (q!=null) {
            Trials.deliver(p,q,d);
            if(q.revealAt!=0 && p.isAlive()) Trials.reveal(p,d,q,p.server.overworld().getGameTime());
        }
        reconcileGem(p,q,!p.isCreative());
        ReliquaryItem.reconcile(p,d,!p.isCreative());
        for (int i=0;i<inv.getContainerSize();i++) {
            ItemStack s=inv.getItem(i);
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
        Vow.tick(server,d);
        if(server.getTickCount()%10==0 && d.shrine==null && Trials.open(d) && !d.stars.isEmpty()) RemoteShrine.search(server.overworld(),d);
        if(d.fallen!=null) d.fallen.tick(server,d);
        if (d.phase==Phase.HUNT && d.fallen==null) {
            var holder=server.getPlayerList().getPlayer(d.chosen);
            long sample=holder!=null && holder.isAlive() && !holder.isSpectator()?net.minecraft.Util.getMillis():0;
            d.samplePlay(sample);
            if(d.complete(now)) end(server,d);
        }
        if(d.phase==Phase.HUNT && d.fallen==null && server.getTickCount()%20==0) {
            var player=server.getPlayerList().getPlayer(d.chosen);
            if(player!=null) DivineMoves.status(player,d);
        }
        if(d.phase==Phase.HUNT && d.reboundEnd!=0)
            DivineMoves.rebound(server.getPlayerList().getPlayer(d.chosen),d);
        if (d.phase==Phase.HUNT && (d.wardEnd!=0 || d.linkDue!=0 || d.landingEnd!=0 || d.anchorEnd!=0 || d.pullTarget!=null))
            DivineMoves.tick(server.getPlayerList().getPlayer(d.chosen),d);
        if (d.phase==Phase.READY && d.packingUntil>0 && now>=d.packingUntil) {
            var chosen=server.getPlayerList().getPlayer(d.chosen);
            if (chosen!=null) {
                chosen.displayClientMessage(msg("packing",0),true);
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
                    host.sendSystemMessage(msg("altar"));
                    cancel(server,d);
                    return;
                }
                if (Combat.inCombat(host) ||
                        Trials.gemSlot(host.getInventory(),d.quests.get(d.chosen))<0) {
                    host.sendSystemMessage(msg(Combat.inCombat(host)?"busy":"missing"));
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
            d.previousHolder=null; d.returnOfferUntil=0;
            d.chosen=null;
            d.setDirty();
        }
        Restoration.tick(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.isAlive()) continue;
            if (p.level().dimension()==DivineArena.KEY && !p.getUUID().equals(d.fighter)) DivineArena.exit(p,d);
            Entry q=d.quests.get(p.getUUID());
            Guide.tick(p,d,now);
            if(q!=null && q.revealAt==0 && (d.phase==Phase.OPEN || d.phase==Phase.READY || d.phase==Phase.HUNT)) {
                if(d.phase==Phase.OPEN) TrialBook.deliver(p,d,q);
                if(server.getTickCount()%20==0) TrialBook.sync(p,d,q);
            }
            if (q==null && server.getTickCount()%10==0 && Trials.discover(p,d))
                p.displayClientMessage(net.minecraft.network.chat.Component.literal("The Honored One  •  Press ")
                        .append(net.minecraft.network.chat.Component.keybind("key.wintersmp.journal"))
                        .append(" to follow the five divine trials.").withStyle(net.minecraft.ChatFormatting.GOLD),true);
            if (server.getTickCount()%20==0 && q!=null && server.getTickCount()>=q.oathUntil && d.phase==Phase.OPEN) {
                String hint=null;
                if(p.getUUID().equals(d.fighter)) hint="Trial of Strength   "+d.kills+"/7   "+Journal.time(d.arenaDeadline);
                else if(p.getMainHandItem().getItem() instanceof DivinityItem || p.getOffhandItem().getItem() instanceof DivinityItem)
                    hint=Journal.TITLES[q.trials]+"   /   "+(Trials.near(p,d)?"Use gem for next step":Journal.route(p,d.shrine,"Shrine"));
                if(q.revealAt!=0) hint="Free one slot to receive Divinitas.";
                else if(d.shrine!=null && d.fighter==null && p.level().dimension()==Level.OVERWORLD && !Trials.near(p,d)) {
                    var direction=net.minecraft.world.phys.Vec3.atCenterOf(d.shrine).subtract(p.position()).multiply(1,0,1).normalize();
                    var star=p.getEyePosition().add(direction.scale(2.6)).add(0,.25,0);
                    p.serverLevel().sendParticles(p,net.minecraft.core.particles.ParticleTypes.END_ROD,false,
                            star.x,star.y,star.z,4,.04,.04,.04,.006);
                }
                if(hint!=null) p.displayClientMessage(Component.literal(hint).withStyle(ChatFormatting.GOLD),true);
            }
            if (q!=null && Trials.explore(p,d,q)) p.displayClientMessage(msg("found"),true);
            if (q!=null || d.leftovers.containsKey(p.getUUID()) || p.getInventory().countItem(WinterRegistries.RELIQUARY.get())>0
                    || p.containerMenu.getCarried().getItem() instanceof ReliquaryItem || d.returns.containsKey(p.getUUID()) || d.rewards.containsKey(p.getUUID())) reconcile(p,d);
            else if(p.getInventory().countItem(WinterRegistries.DIVINITAS.get())>0
                    || p.containerMenu.getCarried().getItem() instanceof DivinityItem) reconcileGem(p,null,false);
        }
    }
}
