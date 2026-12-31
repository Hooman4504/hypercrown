package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.network.DivineGuide;
import com.hooman.wintersmp.network.DivineSay;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.hooman.wintersmp.honored.DivineData.*;

/**
 * What leads a player to the trials. Whoever gets a mace sees a star over the Divine Shrine that no one else does; it
 * fades over seven Minecraft days of being online. At the shrine the Divine Powers come out to meet them, ask for their
 * gem and set each trial. They are there whenever the player is, and away from it only watch, now and then, from afar.
 */
final class Guide {
    private Guide() {}

    /** How long a star lasts, in ticks of being online, and how long until another, in real milliseconds. */
    static final int STAR_TICKS=7*24000;
    static final long STAR_AGAIN=3*86_400_000L;
    /** How far from the shrine the Divine Powers show themselves, and how near they speak. Having come, they stay a little further than that. */
    private static final int SEEN=26, LEFT=40, HEARD=13;
    /** How long they must have been heard before a dropped gem counts, so no one gives one up unwarned. */
    static final int WARNED=100;
    /** Coming back within this time isn't greeted again. */
    private static final int GREET_AGAIN=20*60*5;

    private static final Map<UUID,DivineGuide> sent=new HashMap<>();
    private static final Map<UUID,Integer> greeted=new HashMap<>();

    static void restart() {
        sent.clear();
        greeted.clear();
    }

    static void left(ServerPlayer p) {
        sent.remove(p.getUUID());
        greeted.remove(p.getUUID());
    }

    /** Whether the trials could be this player's to start: they are free, and nothing about the player forbids it. */
    private static boolean free(ServerPlayer p,DivineData d) {
        return !d.quests.containsKey(p.getUUID()) && Trials.open(d) && !d.returns.containsKey(p.getUUID()) && !Honored.hasCrown(p);
    }

    /** Whether the Divine Powers would speak to them at the shrine. */
    static boolean welcome(ServerPlayer p,DivineData d) {
        return free(p,d) && d.shrine!=null && Trials.hasMace(p) && !p.isSpectator() && p.level().dimension()==Level.OVERWORLD;
    }

    /** Gives a mace's carrier their star, the first time or once enough time has passed since the last one went out. */
    static void appear(ServerPlayer p,DivineData d,long now) {
        if(!free(p,d) || !Trials.hasMace(p)) return;
        var star=d.stars.get(p.getUUID());
        if(star!=null && (star.left>0 || now<star.again)) return;
        d.stars.put(p.getUUID(),new Star(STAR_TICKS,0));
        d.setDirty();
    }

    /** Time passes for their star; it waits while it can't be seen. */
    static void fade(ServerPlayer p,DivineData d,int ticks,long now) {
        var star=d.stars.get(p.getUUID());
        if(star==null || star.left<=0 || d.shrine==null || !free(p,d)) return;
        star.left=Math.max(0,star.left-ticks);
        if(star.left==0) star.again=now+STAR_AGAIN;
        d.setDirty();
    }

    /** How brightly they see the star: steady while they are on the trials, since it is their way back to the shrine. */
    static float light(ServerPlayer p,DivineData d) {
        if(d.shrine==null) return 0;
        if(d.quests.containsKey(p.getUUID())) return d.phase==Phase.OPEN?1:0;
        var star=d.stars.get(p.getUUID());
        if(star==null || star.left<=0 || !free(p,d)) return 0;
        return Math.min(1,star.left/2400f)*(.35f+.65f*star.left/STAR_TICKS);
    }

    private static boolean onTrials(ServerPlayer p,DivineData d) {
        return d.quests.containsKey(p.getUUID()) && (d.phase==Phase.OPEN || d.phase==Phase.READY);
    }

    /** Whether the Divine Powers are with them: at the shrine, for someone on the trials or who could start them. */
    static boolean present(ServerPlayer p,DivineData d) {
        if(d.shrine==null || p.level().dimension()!=Level.OVERWORLD || !onTrials(p,d) && !welcome(p,d) && !Vow.by(p,d)) return false;
        return d.shrine.closerThan(p.blockPosition(),sent.getOrDefault(p.getUUID(),DivineGuide.NONE).powers()?LEFT:SEEN);
    }

    /** Whether they may be glimpsed far off: during the trials, away from the shrine, and not in the middle of a fight. */
    static boolean watched(ServerPlayer p,DivineData d) {
        return d.shrine!=null && onTrials(p,d) && !present(p,d) && p.level().dimension()!=DivineArena.KEY && !com.hooman.wintersmp.combat.Combat.inCombat(p);
    }

    static boolean warned(ServerPlayer p) {
        Integer at=greeted.get(p.getUUID());
        return at!=null && p.server.getTickCount()-at>=WARNED;
    }

    /** As if they had been spoken to. */
    static void warn(ServerPlayer p) { greeted.put(p.getUUID(),p.server.getTickCount()-WARNED); }

    /** Every 10 ticks, for each player. */
    static void tick(ServerPlayer p,DivineData d,long now) {
        int tick=p.server.getTickCount();
        if(tick%100==0) appear(p,d,now);
        fade(p,d,10,now);
        show(p,d);
        if(d.quests.containsKey(p.getUUID()) || !welcome(p,d) || !d.shrine.closerThan(p.blockPosition(),HEARD)) return;
        Integer last=greeted.get(p.getUUID());
        if(last!=null && tick-last<GREET_AGAIN) return;
        greeted.put(p.getUUID(),tick);
        say(p,20,"hail.1","hail.2","hail.3","hail.4");
    }

    /** Sends what they see if it has changed. */
    static void show(ServerPlayer p,DivineData d) {
        if(p.connection==null) return;
        float light=light(p,d);
        boolean powers=present(p,d), watching=watched(p,d);
        var now=light==0 && !powers && !watching?DivineGuide.NONE:new DivineGuide(d.shrine,light,powers,watching);
        var before=sent.getOrDefault(p.getUUID(),DivineGuide.NONE);
        if(now.powers()==before.powers() && now.watching()==before.watching() && now.shrine().equals(before.shrine())
                && (now.light()==0)==(before.light()==0) && Math.abs(now.light()-before.light())<.01) return;
        sent.put(p.getUUID(),now);
        PacketDistributor.sendToPlayer(p,now);
    }

    static void say(ServerPlayer p,int delay,String... lines) {
        say(p,delay,Arrays.stream(lines).map(key->(Component)Component.translatable("divine.wintersmp."+key)).toList());
    }

    static void say(ServerPlayer p,int delay,java.util.List<Component> lines) {
        if(p.connection!=null) PacketDistributor.sendToPlayer(p,new DivineSay(delay,true,lines));
    }
}
