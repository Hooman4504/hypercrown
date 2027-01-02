package com.hooman.wintersmp.auction;

import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.network.AuctionStatePayload;
import com.hooman.wintersmp.team.TeamId;
import net.minecraft.network.chat.Component;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** A single screen owns this draft. No server, scoreboard, world storage or packets. */
public final class PracticeDraft {
    private static final String[] NAMES={"Frostbyte","Kestrel","Tallow","Spruce","Quartz","Corvid","Moonwick","Ashgrove"};
    private static final int[] PRICES={150,100,80,120,90,70,110,100};
    private static final int ROUND=160;
    private final WinterData data=WinterData.practiceRoster();
    private final UUID red=UUID.randomUUID(), blue=UUID.randomUUID();
    private Auction.Lot lot;
    private int reply, ceiling;
    private String notice="Pick a player. Glacier will bid against you.";

    public PracticeDraft() {
        for(var id:TeamId.values()) {
            var team=data.team(id);
            team.leader=id==TeamId.RED?red:blue;
            team.leaderName=id==TeamId.RED?"You":"Glacier (bot)";
            team.budget=1000;
        }
        for(int i=0;i<NAMES.length;i++)
            data.picks.put(UUID.nameUUIDFromBytes(("winter:practice:"+NAMES[i]).getBytes(StandardCharsets.UTF_8)),
                    new WinterData.Pick(NAMES[i],PRICES[i]));
    }

    public AuctionStatePayload view() { return Auction.view(data,red,false,true,lot,ROUND); }
    public String notice() { return notice; }

    public void select(UUID id) {
        var pick=data.picks.get(id);
        if(lot!=null || pick==null || pick.sold()) return;
        lot=new Auction.Lot(id,pick.name,pick.value,ROUND);
        ceiling=pick.value+30+Math.floorMod(id.hashCode(),100);
        reply=30;
        notice="Glacier is considering "+pick.name;
    }

    public void bid(UUID target,int amount) {
        if(lot==null || !lot.player.equals(target)) return;
        Component error=Auction.accept(data,lot,red,amount,50);
        if(error!=null) { notice=error.getString(); return; }
        notice="You lead at $"+amount;
        reply=24;
    }

    public boolean tick() {
        if(lot==null) return false;
        if(--lot.ticksLeft<=0) { finish(); return true; }
        if(reply>0 && --reply==0) {
            int amount=Auction.minimumBid(lot);
            if(amount<=ceiling && Auction.accept(data,lot,blue,amount,50)==null)
                notice="Glacier bids $"+amount;
            else notice="Glacier passes";
            return true;
        }
        return false;
    }

    public void finish() {
        if(lot==null) return;
        var pick=data.picks.get(lot.player);
        Auction.settle(data,lot,pick);
        notice=pick.name+" joins "+data.team(pick.team).name+" for $"+pick.price;
        lot=null;
    }
}
