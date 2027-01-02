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
    private static final int INTRO=80;
    public static boolean begin(MinecraftServer server) {
        var data=WinterData.get(server);
        if(data.crownHandoff!=-1) return false;
        data.crownHandoff=INTRO;
        data.setDirty();
        return true;
    }

    static void tick(MinecraftServer server) {
        var data=WinterData.get(server);
        int left=data.crownHandoff;
        boolean auction=Auction.isOpen() && left<0;
        if(left<0 && !auction) return;
        if(left<=0 && server.getTickCount()%20!=0) return;
        var level=server.overworld();
        var origin=Vec3.atCenterOf(level.getSharedSpawnPos()).add(0,3.5,0);
        boolean pulse=auction || left>0 && left%20==0;
        for(var p:server.getPlayerList().getPlayers()) {
            if(p.level()!=level || p.distanceToSqr(origin)>96*96) continue;
            if(pulse) PacketDistributor.sendToPlayer(p,new DivineFx(0,DivineFx.AUCTION_WISP,origin,origin,left));
            if(left==INTRO-5) {
                p.displayClientMessage(Component.literal("Teams are settled. Let’s see what you get.").withColor(0xffbf46),true);
                p.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE,SoundSource.PLAYERS,1f,.6f);
            }
            if(left>1 || auction || !p.isAlive() || p.isSpectator() || !StarterGems.owed(p)) continue;
            if(!p.getOffhandItem().isEmpty() && p.getInventory().getFreeSlot()<0) {
                if(server.getTickCount()%80==0) p.displayClientMessage(Component.literal("Free a slot for your Catastrophe gem."),true);
                continue;
            }
            var pool=StarterGems.pool();
            var gem=pool.get(p.getRandom().nextInt(pool.size()));
            if(StarterGems.grant(p,gem)) {
                var flight=new DivineFx(p.getId(),DivineFx.STARTER_FLIGHT,origin,p.position(),Item.getId(gem.stack().getItem()));
                PacketDistributor.sendToPlayersNear(level,null,origin.x,origin.y,origin.z,112,flight);
                p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,1f,1.4f);
            }
        }
        if(left>0) {
            data.crownHandoff--;
            data.setDirty();
        }
    }
}
