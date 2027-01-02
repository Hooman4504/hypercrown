package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.quest.WeaponQuestData;
import com.hooman.wintersmp.WinterRegistries;
import com.hooman.wintersmp.network.JournalPage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;
import static com.hooman.wintersmp.honored.DivineData.*;

public final class Journal {
    private Journal() {}
    static final String[] TITLES={"The Call","Trial of the World","Trial of Strength","Trial of Sacrifice","Final Judgement"};
    private static final Map<ServerPlayer,Integer> last=new WeakHashMap<>();

    static String time(long end) {
        long seconds=Math.max(0,(end-System.currentTimeMillis()+999)/1000);
        return "%d:%02d".formatted(seconds/60,seconds%60);
    }

    static int distance(ServerPlayer p,BlockPos b) {
        return (int)Math.hypot(p.getX()-b.getX()-.5,p.getZ()-b.getZ()-.5);
    }

    static String route(ServerPlayer p,BlockPos b,String name) {
        if (b==null) return name+" missing. Ask the server owner to set its location.";
        return name+"  "+b.toShortString()+"  /  "+(p.level().dimension()==Level.OVERWORLD?
                distance(p,b)+" blocks":"Overworld");
    }

    static String count(String name,int have,int need) {
        return (have>=need?"+":"-")+Math.min(have,need)+"/"+need+"  "+name;
    }

    static JournalPage page(ServerPlayer p,DivineData d) {
        var q=d.quests.get(p.getUUID());
        var inv=p.getInventory();
        String route=route(p,d.shrine,"Shrine");
        if (d.phase==Phase.READY && p.getUUID().equals(d.chosen))
            return new JournalPage(5,"The Awakening","Pack up, then call everyone from the Forging Altar. Free one slot for the Reliquary. You will return to its center after five minutes.",
                    "+Packing   "+time(d.packingUntil),route(p,WeaponQuestData.get(p.server).altar(),"Forging Altar"),7);
        if (d.phase==Phase.CEREMONY)
            return new JournalPage(5,"The Assembly","Gather at the altar. The courtyard is protected throughout the gathering and speech.",
                    "+Begins in "+Math.max(0,(Manifestation.GATHER-d.tick+19)/20)+"s",route(p,d.altar,"Altar"),0);
        if (d.phase==Phase.HUNT)
            return new JournalPage(5,"The Hunt",q==null?"The Honored One has awakened.":DivineMoves.instructions(d),
                    "+Clock (min)  "+Math.max(0,(d.until-System.currentTimeMillis()+59999)/60000)+"\n+Play left (min)  "+((DivineData.MIN_PLAY_MS-d.playedMs+59999)/60000)
                            +(q==null?"":DivineMoves.timers(d)),q==null?"The balance hangs by a thread.":"Offhand + sneak for Haste II and melee pull.",0);
        if (d.phase!=Phase.OPEN) return new JournalPage(5,"The Honored One","The trials have closed.","","",0);
        if(q==null) {
            if(Vow.by(p,d)) return new JournalPage(-1,"The Oath","When the seven ask, hold Sneak for three seconds. Walk away to recover your gem.","","",0);
            if(!Trials.hasMace(p)) return new JournalPage(-1,"Journal","No entries yet.","","",0);
            boolean gem=p.getMainHandItem().getItem() instanceof com.hooman.hypercrown.item.CatastropheGemItem
                    && com.hooman.hypercrown.gem.GemBinding.ownedBy(p.getMainHandItem(),p);
            return new JournalPage(-1,"The Honored One","Five trials. One chance to stand against the Hypercrown. The first to finish Final Judgement becomes the Honored One.",
                    count("Carry a mace",1,1)+"\n"+count("Hold bound gem",gem?1:0,1),"Follow the star. Drop your gem at the shrine, then hold Sneak for three seconds.",1);
        }
        if (p.getUUID().equals(d.fighter)) return new JournalPage(2,"Trial of Strength","Defeat five sentinels, the guardian and the champion. Leaving resets this attempt.",
                "+Defeated  "+d.kills+"/7\n+Time   "+time(d.arenaDeadline),"Victory returns you to the shrine.",8);
        if(q.revealAt!=0) return new JournalPage(0,"The Oath","Your offering has been accepted.",
                "","Keep one slot free for Divinitas.",0);
        int t=q.trials;
        var tasks=new ArrayList<String>();
        String note="Bring these items to the shrine. Only items in your main inventory and hotbar count.";
        if(t==1) {
            note=q.explored?"Structure found. Return to the shrine with these offerings.":
                "Enter a structure at least 2,000 blocks from the shrine in the Overworld. Then offer these items.";
            tasks.add(q.explored?"+Structure found":"-Find a structure");
        }
        if(t==2) note="Enter from the shrine. Defeat five sentinels, a guardian and a champion in ten minutes. Bring gear and food.";
        if(t==4) {
            note="Hold your mace and present all four of your fragments at the shrine. The first to finish wins.";
            tasks.add(count("Divine fragments",inv.items.stream().filter(s->s.is(WinterRegistries.FRAGMENT.get())&&Trials.belongs(s,q)).mapToInt(ItemStack::getCount).sum(),4));
            tasks.add(count("Hold mace",p.getMainHandItem().getItem() instanceof MaceItem?1:0,1));
        }
        Map<Item,Integer> price=switch(t){case 0->Trials.CALL; case 1->Trials.WORLD; case 3->Trials.SACRIFICE; default->Map.of();};
        price.forEach((item,n)->tasks.add(count(item.getDescription().getString(),
                inv.items.stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum(),n)));
        if(q.owed>0) note="Free a slot to receive your fragment. "+note;
        if(!Trials.near(p,d) && d.shrine!=null)
            route+="\nStand within 4 blocks to "+(t==2?"enter the arena.":"make the offering.");
        return new JournalPage(t,(t+1)+" / 5    "+TITLES[t],note,String.join("\n",tasks),route,Trials.near(p,d)?2+t:0);
    }

    public static void act(ServerPlayer p,int action) {
        if(!p.isAlive() || p.containerMenu!=p.inventoryMenu || p.isSpectator()) return;
        int tick=p.server.getTickCount();
        int elapsed=tick-last.getOrDefault(p,-20);
        if(elapsed<(action==0?5:1)) return;
        last.put(p,tick);
        var d=DivineData.get(p.server);
        if(d.phase==Phase.CEREMONY && d.tick>=Manifestation.GATHER) return;
        if(d.phase==Phase.OPEN && !d.quests.containsKey(p.getUUID()) && !Trials.hasMace(p)) return;
        var view=page(p,d);
        if(action!=0 && action==view.action()) {
            String error=switch(action) {
                case 1 -> Vow.hold(p,d);
                case 7 -> Honored.start(p,d);
                case 8 -> { DivineArena.reset(p.server,d,true); yield null; }
                default -> Trials.offer(p,d);
            };
            if(error==null) return;
            view=new JournalPage(view.stage(),view.title(),Honored.msg(error).getString(),view.tasks(),view.route(),view.action());
        }
        PacketDistributor.sendToPlayer(p,view);
    }
}
