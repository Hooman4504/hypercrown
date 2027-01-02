package com.hooman.wintersmp.auction;

import com.hooman.wintersmp.WinterData;
import com.hooman.wintersmp.team.TeamId;
import net.minecraft.network.chat.Component;
import java.util.*;

/** An election and its draft are provisional until every lot has been settled. */
public final class CourtDraft {
    public static final int PRICE=50, BUDGET=1000, LIVE_TICKS=120*20, PRACTICE_TICKS=8*20;
    final WinterData roster=WinterData.practiceRoster();
    final Map<UUID,String> names=new LinkedHashMap<>();
    final Map<UUID,UUID> ballots=new HashMap<>();
    final Queue<UUID> waiting=new ArrayDeque<>();
    Auction.Lot lot;

    public CourtDraft(Map<UUID,String> names) { this.names.putAll(names); }

    public boolean vote(UUID voter,UUID candidate) {
        if(!names.containsKey(voter) || !names.containsKey(candidate) || voter.equals(candidate)) return false;
        ballots.put(voter,candidate);
        return true;
    }

    public List<UUID> leaders(Set<UUID> online) {
        Map<UUID,Integer> counts=new HashMap<>();
        for(UUID id:ballots.values()) if(online.contains(id)) counts.merge(id,1,Integer::sum);
        var ids=new ArrayList<>(counts.keySet());
        Collections.shuffle(ids);
        ids.sort(Comparator.comparingInt(counts::get).reversed());
        return ids.stream().limit(2).toList();
    }

    public void elect(UUID red,UUID blue) {
        for(TeamId id:TeamId.values()) {
            var t=roster.team(id);
            t.leader=id==TeamId.RED?red:blue;
            t.leaderName=names.get(t.leader);
            t.budget=BUDGET;
        }
        var order=new ArrayList<>(names.keySet());
        order.remove(red);
        order.remove(blue);
        Collections.shuffle(order);
        for(var player:order) {
            waiting.add(player);
            roster.picks.put(player,new WinterData.Pick(names.get(player),PRICE));
        }
    }

    public UUID next() { return waiting.peek(); }

    public void call(boolean practice) {
        int ticks=practice?PRACTICE_TICKS:LIVE_TICKS;
        var id=waiting.remove();
        lot=new Auction.Lot(id,names.get(id),PRICE,ticks);
    }

    public Component bid(UUID leader,int amount,boolean practice) {
        return Auction.accept(roster,lot,leader,amount,practice?50:0);
    }

    public WinterData.Pick settle() {
        var pick=roster.picks.get(lot.player);
        Auction.settle(roster,lot,pick);
        lot=null;
        return pick;
    }

    public int ticksLeft() { return lot==null?0:lot.ticksLeft; }

    public int budget(TeamId team) { return roster.team(team).budget; }

    public static TeamId lateTeam(int red,int blue,boolean tieRed) {
        return red<blue || red==blue && tieRed?TeamId.RED:TeamId.BLUE;
    }
}
