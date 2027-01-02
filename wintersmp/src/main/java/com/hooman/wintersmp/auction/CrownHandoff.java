package com.hooman.wintersmp.auction;

import com.hooman.hypercrown.gem.StarterGems;
import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.network.DivineFx;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class CrownHandoff {
    private static final int INTRO=DivineFx.DRAFT_TICKS;
    public record Flight(com.hooman.hypercrown.gem.CatastropheGem gem,int arrival) {}
    public static boolean begin(MinecraftServer server) {
        var data=WinterData.get(server);
        if(data.crownHandoff!=-1) return false;
        data.crownHandoff=INTRO;
        data.setDirty();
        return true;
    }

    static void tick(MinecraftServer server) {
        var data=WinterData.get(server);
        int left=CourtSession.rehearsing()?-1:data.crownHandoff;
        boolean auction=Auction.isOpen() && left<0;
        if(left<0 && !auction) return;
        int now=server.getTickCount();
        if(left<=0 && now%20!=0 && data.starterFlights.isEmpty()) return;
        data.starterFlights.entrySet().removeIf(entry->{
            var target=server.getPlayerList().getPlayer(entry.getKey());
            return target==null || target.distanceToSqr(Vec3.atCenterOf(server.overworld().getSharedSpawnPos()).add(0,3.5,0))>96*96 || !target.isAlive() || target.level()!=server.overworld();
        });
        var level=server.overworld();
        var origin=Vec3.atCenterOf(level.getSharedSpawnPos()).add(0,3.5,0);
        var wisp=CourtSession.wisp(origin);
        boolean pulse=auction || left>0 && left%20==0;
        int count=pulse?StarterGems.pool().size():0;
        for(var p:server.getPlayerList().getPlayers()) {
            if(p.level()!=level || p.distanceToSqr(origin)>96*96) continue;
            if(pulse && CourtSession.attending(p)) PacketDistributor.sendToPlayer(p,new DivineFx(count,DivineFx.AUCTION_WISP,wisp,wisp,left));
            var pending=data.starterFlights.get(p.getUUID());
            if(pending!=null) {
                if(now<pending.arrival()) continue;
                data.starterFlights.remove(p.getUUID());
                if(!p.isAlive() || p.isSpectator() || !StarterGems.owed(p)) continue;
                if(!p.getOffhandItem().isEmpty() && p.getInventory().getFreeSlot()<0) continue;
                if(StarterGems.grant(p,pending.gem())) {
                    p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,1f,1.4f);
                    p.playNotifySound(SoundEvents.PLAYER_LEVELUP,SoundSource.PLAYERS,.45f,1.2f);
                }
                continue;
            }
            if((left!=DivineFx.GEM_FLIGHT && (left!=0 || now%20!=0)) || !p.isAlive() || p.isSpectator() || !StarterGems.owed(p)) continue;
            if(!p.getOffhandItem().isEmpty() && p.getInventory().getFreeSlot()<0) {
                if(server.getTickCount()%80==0) p.displayClientMessage(Component.literal("Free a slot for your Catastrophe gem."),true);
                continue;
            }
            var pool=StarterGems.pool();
            var gem=pool.get(p.getRandom().nextInt(pool.size()));
            data.starterFlights.put(p.getUUID(),new Flight(gem,now+DivineFx.GEM_FLIGHT));
            var flight=new DivineFx(p.getId(),DivineFx.STARTER_FLIGHT,origin,p.position(),Item.getId(gem.stack().getItem()));
            PacketDistributor.sendToPlayersNear(level,null,origin.x,origin.y,origin.z,112,flight);
        }
        if(left>0) {
            data.crownHandoff--;
            data.setDirty();
        }
    }
}
